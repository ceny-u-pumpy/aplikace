package cz.marek.cenyupumpy;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Icon;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Upozornění na ověření ceny (v0.10.21): když je v Nastavení
 * zapnuté „Upozornění na ověření ceny“ a zároveň Komunitní
 * ceny, aplikace zhruba každých 6 hodin na pozadí (JobScheduler,
 * jen při připojení k síti, přežije restart telefonu) a při
 * otevření zkontroluje GET /v1/my-reports s anonymním tokenem
 * zařízení a ukáže místní oznámení v telefonu, když se vlastní
 * dřív neověřená cena mezitím ověřila. Žádné push oznámení
 * ze serveru – kontrola běží v telefonu, takže používá mobilní
 * data / Wi-Fi i na pozadí a trochu baterie (popis v Nastavení
 * to říká). Při vypnutých Komunitních cenách se server
 * nekontaktuje vůbec a úloha na pozadí se zruší.
 *
 * Stav (která hlášení už byla viděna neověřená / oznámená)
 * je v soukromých preferencích „verified_notifications“;
 * rozhodnutí samotné je čistá logika v CommunityLogic.
 */
public final class VerifiedPriceNotifier {

    static final int JOB_ID = 10021;
    private static final long PERIOD_MS = 6L * 60 * 60 * 1000;
    private static final long FLEX_MS = 60L * 60 * 1000;
    /** Kontrola při otevření nejvýš jednou za minutu (restart
     *  aplikace kvůli motivu apod. nemá pokaždé volat server). */
    private static final long OPEN_THROTTLE_MS = 60_000L;
    private static final String CHANNEL_ID = "overeni_ceny";
    private static final String PREFS_STATE = "verified_notifications";
    private static final AtomicBoolean checking = new AtomicBoolean(false);

    private VerifiedPriceNotifier() {
    }

    public static boolean isEnabled(Context ctx) {
        return ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
                .getBoolean("verifiedNotifications", false);
    }

    private static boolean communityEnabled(Context ctx) {
        return ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
                .getBoolean("community", true);
    }

    /** Jde oznámení vůbec zobrazit? (povolení Android 13+ a
     *  kanál nezablokovaný uživatelem). Když ne, kontrola se
     *  přeskočí celá, aby přechod na ověřenou zůstal „čekající“
     *  a oznámení přišlo po opětovném povolení. */
    public static boolean canNotify(Context ctx) {
        if (Build.VERSION.SDK_INT >= 33
                && ctx.checkSelfPermission(
                        Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        NotificationManager nm = (NotificationManager)
                ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || !nm.areNotificationsEnabled()) return false;
        NotificationChannel channel =
                nm.getNotificationChannel(CHANNEL_ID);
        return channel == null
                || channel.getImportance()
                        != NotificationManager.IMPORTANCE_NONE;
    }

    /** Start aplikace: srovnej úlohu na pozadí s nastavením
     *  a při zapnutém upozornění zkontroluj (s minutovou
     *  prodlevou proti opakovaným restartům aplikace). */
    public static void onAppStart(Context ctx) {
        if (isEnabled(ctx) && communityEnabled(ctx)) {
            schedule(ctx);
            checkAsync(ctx, false);
        } else {
            cancelJob(ctx);
        }
    }

    /** Zapnutí přepínače (nebo opětovné zapnutí Komunitních
     *  cen při zapnutém přepínači): naplánuj úlohu a hned
     *  zkontroluj – první kontrola zapamatuje dosud neověřené
     *  ceny, už ověřené oznámení nevyvolají. */
    public static void onEnabled(Context ctx) {
        if (communityEnabled(ctx)) {
            schedule(ctx);
            checkAsync(ctx, true);
        } else {
            cancelJob(ctx);
        }
    }

    /** Vypnutí přepínače: zruš úlohu a zapomeň viděné
     *  neověřené ceny, aby po opětovném zapnutí nechodila
     *  oznámení za ceny ověřené mezitím. Už oznámené si
     *  pamatuj dál (žádné opakování). */
    public static void onDisabled(Context ctx) {
        cancelJob(ctx);
        statePrefs(ctx).edit()
                .remove("seen_unverified")
                .putLong("last_check_ms", 0)
                .apply();
    }

    public static void schedule(Context ctx) {
        JobScheduler scheduler = (JobScheduler)
                ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler == null) return;
        JobInfo job = new JobInfo.Builder(JOB_ID,
                new ComponentName(ctx, VerifiedPriceJobService.class))
                .setPeriodic(PERIOD_MS, FLEX_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                // Přežije restart telefonu (vyžaduje
                // RECEIVE_BOOT_COMPLETED v manifestu).
                .setPersisted(true)
                .build();
        try {
            scheduler.schedule(job);
        } catch (Exception ignored) {
            // Bez úlohy na pozadí pořád funguje kontrola
            // při otevření aplikace.
        }
    }

    public static void cancelJob(Context ctx) {
        JobScheduler scheduler = (JobScheduler)
                ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler != null) scheduler.cancel(JOB_ID);
    }

    /**
     * Právě odeslaná vlastní cena (odpověď serveru na
     * POST /v1/reports): zapamatuj si ji rovnou, aby ověření
     * před příští kontrolou oznámení vyvolalo. Jen při
     * zapnutém upozornění – při vypnutém se nic nesleduje
     * a po zapnutí platí pravidlo „poprvé viděná ověřená
     * neoznamuje“.
     */
    public static void markReportState(Context ctx, long reportId,
                                       boolean unverified) {
        if (reportId <= 0 || !isEnabled(ctx)) return;
        SharedPreferences p = statePrefs(ctx);
        Set<String> seen = new HashSet<>(
                p.getStringSet("seen_unverified", new HashSet<>()));
        Set<String> notified = new HashSet<>(
                p.getStringSet("notified", new HashSet<>()));
        if (unverified) {
            if (!notified.contains(String.valueOf(reportId))) {
                seen.add(String.valueOf(reportId));
            }
        } else {
            seen.remove(String.valueOf(reportId));
            notified.add(String.valueOf(reportId));
        }
        p.edit().putStringSet("seen_unverified", seen)
                .putStringSet("notified", notified).apply();
    }

    private static void checkAsync(Context ctx, boolean force) {
        final Context app = ctx.getApplicationContext();
        if (!force) {
            long last = statePrefs(app).getLong("last_check_ms", 0);
            if (System.currentTimeMillis() - last < OPEN_THROTTLE_MS) {
                return;
            }
        }
        new Thread(() -> checkNow(app)).start();
    }

    /**
     * Jedna kontrola (volá úloha na pozadí i vlákno při
     * otevření/zapnutí). Bez zapnutého upozornění, bez
     * Komunitních cen, bez povolení oznámení nebo bez tokenu
     * zařízení se server vůbec nekontaktuje. Chyba sítě,
     * 401 (neplatný token – znovu se neregistruje, historie
     * hlášení by se ztratila) ani jiná odpověď než 200 stav
     * nemění; zkusí se to při příští kontrole.
     */
    public static void checkNow(Context ctx) {
        if (!checking.compareAndSet(false, true)) return;
        try {
            if (!isEnabled(ctx) || !communityEnabled(ctx)) {
                cancelJob(ctx);
                return;
            }
            if (!canNotify(ctx)) return;
            String token = ctx.getSharedPreferences("community",
                    Context.MODE_PRIVATE).getString("token", "");
            if (token == null || token.isEmpty()) return;
            statePrefs(ctx).edit()
                    .putLong("last_check_ms", System.currentTimeMillis())
                    .apply();
            List<CommunityLogic.MyReport> reports =
                    fetchMyReports(ctx, token);
            if (reports == null) return;
            SharedPreferences p = statePrefs(ctx);
            CommunityLogic.VerifiedDecision decision =
                    CommunityLogic.decideVerifiedNotifications(reports,
                            parseIds(p.getStringSet("seen_unverified",
                                    new HashSet<>())),
                            parseIds(p.getStringSet("notified",
                                    new HashSet<>())));
            // Stav ulož před oznámeními: kdyby oznámení selhalo,
            // nesmí se při příští kontrole opakovat.
            p.edit()
                    .putStringSet("seen_unverified",
                            formatIds(decision.seenUnverified))
                    .putStringSet("notified",
                            formatIds(decision.notified))
                    .apply();
            for (CommunityLogic.MyReport report : decision.toNotify) {
                showNotification(ctx, report);
            }
        } catch (Exception ignored) {
            // Kontrola na pozadí nikdy nesmí shodit aplikaci.
        } finally {
            checking.set(false);
        }
    }

    /** GET /v1/my-reports; null = nepodařilo se (síť, 401…).
     *  Adresu (starou, po přechodu subdomény novou) vybírá
     *  CommunityHttp; token na novou adresu jde až po ověření
     *  /v1/health. */
    private static List<CommunityLogic.MyReport> fetchMyReports(
            Context ctx, String token) {
        try {
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("Authorization", "Bearer " + token);
            CommunityHttp.Result res = CommunityHttp.request(ctx,
                    "GET", "/v1/my-reports", null, headers,
                    "CenyUPumpy/0.10.21 Android");
            if (res.code != 200) return null;
            JSONArray arr = new JSONObject(res.body)
                    .optJSONArray("reports");
            if (arr == null) return null;
            List<CommunityLogic.MyReport> out = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject r = arr.optJSONObject(i);
                if (r == null) continue;
                CommunityLogic.MyReport report =
                        new CommunityLogic.MyReport(
                                r.optLong("id"),
                                r.optString("station_name"),
                                r.optString("fuel"),
                                r.optDouble("price"),
                                r.optString("currency", "CZK"),
                                r.optBoolean("verified"),
                                r.optBoolean("hidden"));
                report.stationId = r.optString("station_id");
                out.add(report);
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private static void showNotification(
            Context ctx, CommunityLogic.MyReport report) {
        NotificationManager nm = (NotificationManager)
                ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Ověření ceny",
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Upozornění, když komunitní server "
                + "ověří tvoji zadanou cenu paliva.");
        nm.createNotificationChannel(channel);

        Intent open = new Intent(ctx, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int notificationId =
                CommunityLogic.verifiedNotificationId(report.id);
        PendingIntent tap = PendingIntent.getActivity(ctx,
                notificationId, open,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
        String text = CommunityLogic.verifiedNotificationText(
                report.stationName, Fuels.name(report.fuel),
                report.price, report.currency);
        Notification notification = new Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(Icon.createWithBitmap(checkBitmap()))
                .setContentTitle("Cena byla ověřena")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(0xFF2E7D32)
                .build();
        try {
            nm.notify(notificationId, notification);
        } catch (SecurityException ignored) {
            // Povolení mezitím odebrané – oznámení se prostě
            // neukáže, stav už je uložený.
        }
    }

    /** Bílá fajfka v kruhu jako ikona oznámení (systém si
     *  z průhledného pozadí vezme tvar); bez zdroje R, který
     *  skriptovaný build pro aplikaci negeneruje. */
    private static Bitmap checkBitmap() {
        int size = 96;
        Bitmap bmp = Bitmap.createBitmap(size, size,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(7f);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 6f, paint);
        paint.setStrokeWidth(11f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        Path check = new Path();
        check.moveTo(size * 0.30f, size * 0.52f);
        check.lineTo(size * 0.44f, size * 0.66f);
        check.lineTo(size * 0.72f, size * 0.34f);
        canvas.drawPath(check, paint);
        return bmp;
    }

    private static SharedPreferences statePrefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_STATE, Context.MODE_PRIVATE);
    }

    private static Set<Long> parseIds(Set<String> raw) {
        Set<Long> out = new HashSet<>();
        if (raw != null) {
            for (String s : raw) {
                try {
                    out.add(Long.parseLong(s));
                } catch (Exception ignored) {
                }
            }
        }
        return out;
    }

    private static Set<String> formatIds(Set<Long> ids) {
        Set<String> out = new HashSet<>();
        for (Long id : ids) out.add(String.valueOf(id));
        return out;
    }
}
