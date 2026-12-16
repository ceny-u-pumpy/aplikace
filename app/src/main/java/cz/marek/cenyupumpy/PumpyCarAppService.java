package cz.marek.cenyupumpy;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.car.app.CarAppService;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.Session;
import androidx.car.app.model.Action;
import androidx.car.app.model.CarLocation;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.Metadata;
import androidx.car.app.model.MessageTemplate;
import androidx.car.app.model.Pane;
import androidx.car.app.model.PaneTemplate;
import androidx.car.app.model.Place;
import androidx.car.app.model.PlaceListMapTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import androidx.car.app.validation.HostValidator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * Android Auto (v0.10.4): kategorie POI – nejbližší čerpací stanice
 * s cenami a navigací. Za jízdy jen prohlížení: žádné zadávání cen,
 * focení totemu ani nastavení (to zůstává v telefonu).
 * Data: offline databáze stanic, místní záznamy, cache komunitních
 * cen a čerstvé stažení komunitních cen pro okolí (když je komunita
 * v Nastavení zapnutá). Primární palivo a filtry z Nastavení telefonu.
 */
public class PumpyCarAppService extends CarAppService {

    @Override
    public HostValidator createHostValidator() {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR;
    }

    @Override
    public Session onCreateSession() {
        return new Session() {
            @Override
            public Screen onCreateScreen(Intent intent) {
                return new NearbyScreen(getCarContext());
            }
        };
    }

    // ------------------------------------------------------------ data

    static class CarStation {
        String id, name, brand, address, openingHours, fuels, services;
        double lat, lon, distanceM = -1;
    }

    static class CarPrice {
        double price;
        String currency;
        long timestamp;
        boolean community, stale, unverified;
        int localStatus = CommunityLogic.LOCAL_UNKNOWN;
    }

    static class CarData {
        final List<CarStation> stations = new ArrayList<>();
        final Map<String, CarPrice> local = new HashMap<>();
        // Ověřené a zvlášť neověřené komunitní ceny (v0.10.21):
        // aktuální vybírá přednost ověřené jako v telefonu.
        final Map<String, CarPrice> community = new HashMap<>();
        final Map<String, CarPrice> communityUnverified = new HashMap<>();
        String primaryFuel = PriceParser.KEY_95;
        boolean communityOn = true;
        boolean onlyOpen = false;
        int sort = 0;
        final Set<String> operators = new HashSet<>();
        volatile boolean loaded = false;
        String error = null;

        CarPrice priceFor(CarStation st, String fuel) {
            java.util.Set<String> offered = Fuels.parseCsv(st.fuels);
            if (!CommunityLogic.priceVisible(!offered.isEmpty(),
                    offered.contains(fuel))) {
                return null;
            }
            CarPrice loc = local.get(st.id + "|" + fuel);
            if (!communityOn) return loc;
            // Stejný výběr jako v telefonu (v0.10.22): čerstvá
            // ověřená vyhrává i nad novější vlastní cenou, kterou
            // komunita neověřila / odmítla.
            CarPrice verified;
            CarPrice unverified;
            synchronized (community) {
                verified = community.get(st.id + "|" + fuel);
                unverified = communityUnverified.get(
                        st.id + "|" + fuel);
            }
            long nowMs = System.currentTimeMillis();
            CommunityLogic.Price locLogic = toLogic(loc, fuel, nowMs);
            CommunityLogic.Price verifiedLogic =
                    toLogic(verified, fuel, nowMs);
            CommunityLogic.Price unverifiedLogic =
                    toLogic(unverified, fuel, nowMs);
            CommunityLogic.Price chosen =
                    CommunityLogic.chooseDisplayPrice(locLogic,
                            verifiedLogic, unverifiedLogic, fuel, nowMs);
            if (chosen == null) return null;
            if (chosen == locLogic) return loc;
            return chosen == verifiedLogic ? verified : unverified;
        }

        private static CommunityLogic.Price toLogic(CarPrice cp,
                                                    String fuel,
                                                    long nowMs) {
            if (cp == null) return null;
            CommunityLogic.Price p = new CommunityLogic.Price(
                    cp.price, cp.currency, cp.timestamp, cp.community);
            p.stale = cp.stale || (cp.community
                    && CommunityLogic.isStalePrice(fuel, cp.timestamp,
                            nowMs));
            p.unverified = cp.unverified;
            p.localStatus = cp.localStatus;
            return p;
        }

        /** Aktuální komunitní cena: čerstvá ověřená má přednost
         *  před novější neověřenou (v0.10.21). */
        CarPrice preferredCommunity(CarStation st, String fuel) {
            CarPrice verified;
            CarPrice unverified;
            synchronized (community) {
                verified = community.get(st.id + "|" + fuel);
                unverified = communityUnverified.get(st.id + "|" + fuel);
            }
            CommunityLogic.Price v = verified == null ? null
                    : new CommunityLogic.Price(verified.price,
                            verified.currency, verified.timestamp, true);
            if (v != null) v.stale = verified.stale;
            CommunityLogic.Price u = unverified == null ? null
                    : new CommunityLogic.Price(unverified.price,
                            unverified.currency, unverified.timestamp,
                            true);
            if (u != null) {
                u.stale = unverified.stale;
                u.unverified = true;
            }
            CommunityLogic.Price preferred =
                    CommunityLogic.preferredPrice(v, u, fuel,
                            System.currentTimeMillis());
            if (preferred == null) return null;
            return preferred == v ? verified : unverified;
        }
    }

    private static final String[][] SERVICE_LABELS = {
            {"WC", "WC"}, {"VAC", "Vysavač"}, {"AIR", "Kompresor"},
            {"WASH", "Mycí linka"}, {"SHOP", "Obchod"},
            {"FOOD", "Občerstvení"}, {"CARD", "Platba kartou"},
            {"CASH", "Platba penězi"}, {"ADBLUE", "AdBlue"},
            {"WIFI", "Wi-Fi"}, {"WHEELCHAIR", "Bezbariérové"},
            {"SELF", "Samoobsluha"}, {"EV", "Dobíjení EV"},
    };

    static String servicesText(String csv) {
        if (csv == null || csv.isEmpty()) return "";
        Set<String> have = new HashSet<>();
        for (String c : csv.split(",")) have.add(c.trim());
        StringBuilder sb = new StringBuilder();
        for (String[] def : SERVICE_LABELS) {
            if (have.contains(def[0])) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(def[1]);
            }
        }
        return sb.toString();
    }

    static String statusText(String openingHours) {
        OpeningHours.Result r = OpeningHours.evaluateNow(openingHours);
        switch (r.state) {
            case OPEN:
                return r.nonstop ? "Otevřeno 24 h"
                        : "Otevřeno do " + OpeningHours.fmtMin(r.closesAtMin);
            case CLOSED:
                return r.opensAtMin >= 0
                        ? "Otevírá v " + OpeningHours.fmtMin(r.opensAtMin)
                        : "Zavřeno";
            default:
                return "doba neznámá";
        }
    }

    static String ageLabel(long timestamp) {
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(timestamp);
        Calendar now = Calendar.getInstance();
        long days = (startOfDay(now) - startOfDay(then))
                / (24L * 60 * 60 * 1000);
        if (days <= 0) return "dnes";
        if (days == 1) return "včera";
        return "před " + days + " dny";
    }

    private static long startOfDay(Calendar c) {
        Calendar copy = (Calendar) c.clone();
        copy.set(Calendar.HOUR_OF_DAY, 0);
        copy.set(Calendar.MINUTE, 0);
        copy.set(Calendar.SECOND, 0);
        copy.set(Calendar.MILLISECOND, 0);
        return copy.getTimeInMillis();
    }

    static String priceText(CarPrice lp) {
        if (lp == null) return "cena neznámá";
        String cur = "EUR".equals(lp.currency) ? "€" : "Kč";
        CommunityLogic.Price p = new CommunityLogic.Price(
                lp.price, lp.currency, lp.timestamp, lp.community);
        p.unverified = lp.unverified;
        p.localStatus = lp.localStatus;
        String status = CommunityLogic.priceStatusLabel(p);
        return String.format(Locale.forLanguageTag("cs-CZ"), "%.2f %s",
                lp.price, cur) + " · " + ageLabel(lp.timestamp)
                + (lp.community ? " · komunita" : "")
                + (status.isEmpty() ? "" : " · " + status);
    }

    static double haversineM(double lat1, double lon1,
                             double lat2, double lon2) {
        double r = 6371000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    static String formatDistance(double m) {
        if (m < 1000) return Math.round(m) + " m";
        return String.format(Locale.forLanguageTag("cs-CZ"),
                "%.1f km", m / 1000.0);
    }

    // ------------------------------------------------- načtení dat

    static void loadData(CarContext ctx, CarData data, Runnable done) {
        new Thread(() -> {
            try {
                SharedPreferences p = ctx.getSharedPreferences(
                        "settings", MODE_PRIVATE);
                data.primaryFuel = Fuels.normalizeCode(
                        p.getString("primaryFuel", PriceParser.KEY_95));
                if (!Fuels.isKnown(data.primaryFuel)) {
                    data.primaryFuel = PriceParser.KEY_95;
                }
                data.communityOn = p.getBoolean("community", true);
                data.onlyOpen = p.getBoolean("onlyOpen", false);
                data.sort = p.getInt("sort", 0);
                String ops = p.getString("operators", null);
                if (ops != null) {
                    for (String n : ops.split("\n")) {
                        if (Operators.isCatalogue(n.trim())) {
                            data.operators.add(n.trim());
                        }
                    }
                }
                // Offline databáze stanic (stejný asset jako telefon).
                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(new GZIPInputStream(
                                ctx.getAssets().open("stations_cz.json.gz")),
                                StandardCharsets.UTF_8))) {
                    char[] buf = new char[16384];
                    int n;
                    while ((n = reader.read(buf)) > 0) sb.append(buf, 0, n);
                }
                JSONArray arr = new JSONObject(sb.toString())
                        .getJSONArray("stations");
                for (int i = 0; i < arr.length(); i++) {
                    JSONArray r = arr.getJSONArray(i);
                    CarStation st = new CarStation();
                    st.id = r.optString(0);
                    st.name = r.optString(1);
                    st.brand = r.optString(2);
                    st.lat = r.optDouble(3);
                    st.lon = r.optDouble(4);
                    st.address = r.optString(5);
                    st.openingHours = r.optString(6);
                    st.fuels = Fuels.normalizeCsv(r.optString(7));
                    st.services = r.optString(8);
                    data.stations.add(st);
                }
                // Fronta odeslání: stav vlastních cen vůči
                // komunitě (v0.10.22), jako v telefonu.
                JSONArray queue = new JSONArray();
                String queueJson = readFile(new File(
                        ctx.getFilesDir(), "upload_queue.json"));
                if (queueJson != null) {
                    try {
                        queue = new JSONArray(queueJson);
                    } catch (Exception ignored) {
                    }
                }
                // Místní záznamy cen z telefonu (records.json).
                String recJson = readFile(new File(
                        ctx.getFilesDir(), "records.json"));
                if (recJson != null) {
                    JSONArray records = new JSONArray(recJson);
                    for (int i = 0; i < records.length(); i++) {
                        JSONObject rec = records.optJSONObject(i);
                        if (rec == null) continue;
                        String sid = rec.optString("stationId");
                        if (sid.isEmpty()) continue;
                        for (String fuel : Fuels.codes()) {
                            if (!rec.has(fuel)) continue;
                            String key = sid + "|" + fuel;
                            if (data.local.containsKey(key)) continue;
                            CarPrice lp = new CarPrice();
                            lp.price = rec.optDouble(fuel);
                            lp.currency = rec.optString("currency", "CZK");
                            lp.timestamp = rec.optLong("timestamp");
                            for (int q = 0; q < queue.length(); q++) {
                                JSONObject item =
                                        queue.optJSONObject(q);
                                if (item == null
                                        || item.optLong("clientTs")
                                                != lp.timestamp
                                        || !fuel.equals(item.optString(
                                                "fuel"))
                                        || !sid.equals(item.optString(
                                                "stationId"))
                                        || Math.abs(item.optDouble(
                                                "price") - lp.price)
                                                > 0.001) {
                                    continue;
                                }
                                lp.localStatus = CommunityLogic
                                        .localStatusFromQueue(
                                                item.optString("status"),
                                                item.optBoolean(
                                                        "unverified"),
                                                item.optBoolean(
                                                        "awaitingConfirmation"));
                                lp.unverified = lp.localStatus
                                        == CommunityLogic
                                                .LOCAL_SENT_UNVERIFIED;
                                break;
                            }
                            data.local.put(key, lp);
                        }
                    }
                }
                // Cache komunitních cen z telefonu.
                String cacheJson = readFile(new File(
                        ctx.getFilesDir(), "community_cache.json"));
                if (cacheJson != null) {
                    parseCommunity(data, new JSONObject(cacheJson)
                            .optJSONArray("prices"));
                }
                data.loaded = true;
            } catch (Exception e) {
                data.error = e.getMessage();
                data.loaded = true;
            }
            new Handler(Looper.getMainLooper()).post(done);
        }).start();
    }

    private static String readFile(File f) {
        try {
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(f),
                            StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    static void parseCommunity(CarData data, JSONArray arr) {
        if (arr == null) return;
        synchronized (data.community) {
            java.util.Set<String> touched = new java.util.HashSet<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String sid = o.optString("station_id");
                String fuel = Fuels.normalizeCode(o.optString("fuel"));
                if (sid.isEmpty() || !Fuels.isKnown(fuel)) continue;
                String currency = o.optString("currency", "CZK");
                if (o.has("verified_price") || o.has("unverified_price")) {
                    if (o.has("verified_price")) {
                        putCarCandidate(data, sid, fuel,
                                o.optDouble("verified_price"), currency,
                                o.optLong("verified_reported_at",
                                        o.optLong("reported_at")),
                                false, o.has("verified_stale")
                                        ? o.optBoolean("verified_stale")
                                        : o.optBoolean("stale"));
                        touched.add(sid + "|" + fuel);
                    }
                    if (o.has("unverified_price")) {
                        putCarCandidate(data, sid, fuel,
                                o.optDouble("unverified_price"), currency,
                                o.optLong("unverified_reported_at",
                                        o.optLong("reported_at")),
                                true, o.has("unverified_stale")
                                        ? o.optBoolean("unverified_stale")
                                        : o.optBoolean("stale"));
                        touched.add(sid + "|" + fuel);
                    }
                } else {
                    boolean unverified = o.has("unverified")
                            ? o.optBoolean("unverified")
                            : o.has("verified")
                                    && !o.optBoolean("verified");
                    putCarCandidate(data, sid, fuel,
                            o.optDouble("price"), currency,
                            o.optLong("reported_at"), unverified,
                            o.optBoolean("stale"));
                    touched.add(sid + "|" + fuel);
                }
            }
            // Překonaná neověřená se zahodí jako v telefonu.
            for (String key : touched) {
                CarPrice verified = data.community.get(key);
                CarPrice unverified = data.communityUnverified.get(key);
                if (verified != null && unverified != null
                        && verified.timestamp >= unverified.timestamp) {
                    data.communityUnverified.remove(key);
                }
            }
        }
    }

    private static void putCarCandidate(CarData data, String sid,
            String fuel, double price, String currency,
            long reportedAtSec, boolean unverified, boolean stale) {
        if (!CommunityLogic.validUploadPrice(price, currency)) return;
        CarPrice lp = new CarPrice();
        lp.price = price;
        lp.currency = currency;
        lp.timestamp = reportedAtSec * 1000L;
        lp.community = true;
        lp.stale = stale;
        lp.unverified = unverified;
        Map<String, CarPrice> map = unverified
                ? data.communityUnverified : data.community;
        String key = sid + "|" + fuel;
        CarPrice old = map.get(key);
        if (old == null || lp.timestamp >= old.timestamp) {
            map.put(key, lp);
        }
    }

    /** Čerstvé komunitní ceny pro okolí (jen při zapnuté komunitě).
     *  Adresu (starou, po přechodu subdomény novou) vybírá
     *  CommunityHttp stejně jako v telefonu. */
    static void fetchCommunityAround(CarContext ctx, CarData data,
                                     double lat, double lon,
                                     Runnable done) {
        if (!data.communityOn) return;
        new Thread(() -> {
            try {
                double[] bbox = CommunityLogic.bboxAround(lat, lon, 25);
                String path = "/v1/prices?bbox="
                        + URLEncoder.encode(
                                CommunityLogic.bboxParam(bbox), "UTF-8");
                CommunityHttp.Result res = CommunityHttp.request(ctx,
                        "GET", path, null, null,
                        "CenyUPumpy-AndroidAuto/0.10.4");
                if (res.code == 200) {
                    parseCommunity(data, new JSONObject(res.body)
                            .optJSONArray("prices"));
                    new Handler(Looper.getMainLooper()).post(done);
                }
            } catch (Exception ignored) {
                // Offline: zůstanou ceny z cache a telefonu.
            }
        }).start();
    }

    // ------------------------------------------------- obrazovky

    static class NearbyScreen extends Screen implements LocationListener {
        private final CarData data = new CarData();
        private Location location;
        private boolean listening = false;
        private double lastFetchLat, lastFetchLon;
        private long lastFetchMs = 0;

        NearbyScreen(CarContext ctx) {
            super(ctx);
            loadData(ctx, data, this::invalidate);
            startLocation();
        }

        private boolean hasPermission() {
            return getCarContext().checkSelfPermission(
                    Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED
                    || getCarContext().checkSelfPermission(
                    Manifest.permission.ACCESS_COARSE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
        }

        private void startLocation() {
            if (!hasPermission() || listening) return;
            try {
                LocationManager lm = (LocationManager) getCarContext()
                        .getSystemService(LOCATION_SERVICE);
                if (lm == null) return;
                for (String provider : new String[]{
                        LocationManager.GPS_PROVIDER,
                        LocationManager.NETWORK_PROVIDER}) {
                    try {
                        Location last = lm.getLastKnownLocation(provider);
                        if (last != null && (location == null
                                || last.getTime() > location.getTime())) {
                            location = last;
                        }
                        lm.requestLocationUpdates(provider, 30000, 100, this,
                                Looper.getMainLooper());
                    } catch (Exception ignored) {
                    }
                }
                listening = true;
                maybeFetch();
            } catch (SecurityException ignored) {
            }
        }

        private void maybeFetch() {
            if (location == null || !data.loaded) return;
            long now = System.currentTimeMillis();
            if (now - lastFetchMs < 10 * 60 * 1000L
                    && haversineM(location.getLatitude(),
                            location.getLongitude(),
                            lastFetchLat, lastFetchLon) < 10000) {
                return;
            }
            lastFetchMs = now;
            lastFetchLat = location.getLatitude();
            lastFetchLon = location.getLongitude();
            fetchCommunityAround(getCarContext(), data,
                    lastFetchLat, lastFetchLon, this::invalidate);
        }

        @Override
        public void onLocationChanged(Location loc) {
            boolean moved = location == null || haversineM(
                    loc.getLatitude(), loc.getLongitude(),
                    location.getLatitude(), location.getLongitude()) > 200;
            location = loc;
            if (moved) {
                maybeFetch();
                invalidate();
            }
        }

        @Override
        public void onStatusChanged(String provider, int status,
                                    Bundle extras) {
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onProviderDisabled(String provider) {
        }

        @Override
        public Template onGetTemplate() {
            String fuelName = Fuels.name(data.primaryFuel);
            if (!hasPermission()) {
                return new MessageTemplate.Builder(
                        "Pro zobrazení nejbližších stanic povol polohu. "
                                + "Ceny zadávej v telefonu, v autě jde "
                                + "jen prohlížet a navigovat.")
                        .setTitle("Ceny u pumpy")
                        .setHeaderAction(Action.APP_ICON)
                        .addAction(new Action.Builder()
                                .setTitle("Povolit polohu")
                                .setFlags(Action.FLAG_PRIMARY)
                                .setOnClickListener(() -> {
                                    List<String> perms = new ArrayList<>();
                                    perms.add(Manifest.permission
                                            .ACCESS_FINE_LOCATION);
                                    perms.add(Manifest.permission
                                            .ACCESS_COARSE_LOCATION);
                                    getCarContext().requestPermissions(
                                            perms, (approved, rejected) -> {
                                                startLocation();
                                                invalidate();
                                            });
                                })
                                .build())
                        .build();
            }
            if (!data.loaded) {
                return new PlaceListMapTemplate.Builder()
                        .setTitle("Stanice · " + fuelName)
                        .setHeaderAction(Action.APP_ICON)
                        .setCurrentLocationEnabled(true)
                        .setLoading(true)
                        .build();
            }
            if (data.error != null) {
                return new MessageTemplate.Builder(
                        "Stanice se nepodařilo načíst: " + data.error)
                        .setTitle("Ceny u pumpy")
                        .setHeaderAction(Action.APP_ICON)
                        .build();
            }
            if (location == null) {
                startLocation();
                return new PlaceListMapTemplate.Builder()
                        .setTitle("Stanice · " + fuelName)
                        .setHeaderAction(Action.APP_ICON)
                        .setCurrentLocationEnabled(true)
                        .setLoading(true)
                        .build();
            }
            maybeFetch();
            double lat = location.getLatitude();
            double lon = location.getLongitude();
            List<CarStation> near = new ArrayList<>();
            for (CarStation st : data.stations) {
                st.distanceM = haversineM(lat, lon, st.lat, st.lon);
                if (st.distanceM > 50000) continue;
                if (!data.operators.isEmpty() && !data.operators.contains(
                        Operators.operatorFor(st.brand, st.name))) continue;
                if (data.onlyOpen && OpeningHours.evaluateNow(
                        st.openingHours).state
                        != OpeningHours.State.OPEN) continue;
                near.add(st);
            }
            if (data.sort == 1) {
                Collections.sort(near, (a, b) -> {
                    CarPrice pa = data.priceFor(a, data.primaryFuel);
                    CarPrice pb = data.priceFor(b, data.primaryFuel);
                    if (pa == null && pb == null) {
                        return Double.compare(a.distanceM, b.distanceM);
                    }
                    if (pa == null) return 1;
                    if (pb == null) return -1;
                    int c = Double.compare(pa.price, pb.price);
                    return c != 0 ? c
                            : Double.compare(a.distanceM, b.distanceM);
                });
            } else {
                Collections.sort(near, (a, b) ->
                        Double.compare(a.distanceM, b.distanceM));
            }
            ItemList.Builder list = new ItemList.Builder()
                    .setNoItemsMessage("V okolí 50 km není žádná stanice "
                            + "podle filtrů z Nastavení telefonu.");
            int count = 0;
            for (CarStation st : near) {
                if (count++ >= 12) break;
                CarPrice lp = data.priceFor(st, data.primaryFuel);
                final CarStation chosen = st;
                list.addItem(new Row.Builder()
                        .setTitle(st.name)
                        .addText(formatDistance(st.distanceM) + " · "
                                + priceText(lp) + " · "
                                + statusText(st.openingHours))
                        .setBrowsable(true)
                        .setMetadata(new Metadata.Builder()
                                .setPlace(new Place.Builder(
                                        CarLocation.create(st.lat, st.lon))
                                        .build())
                                .build())
                        .setOnClickListener(() -> getScreenManager().push(
                                new DetailScreen(getCarContext(), data,
                                        chosen)))
                        .build());
            }
            return new PlaceListMapTemplate.Builder()
                    .setTitle("Stanice · " + fuelName)
                    .setHeaderAction(Action.APP_ICON)
                    .setCurrentLocationEnabled(true)
                    .setAnchor(new Place.Builder(
                            CarLocation.create(lat, lon)).build())
                    .setItemList(list.build())
                    .setOnContentRefreshListener(() -> {
                        lastFetchMs = 0;
                        maybeFetch();
                        invalidate();
                    })
                    .build();
        }
    }

    static class DetailScreen extends Screen {
        private final CarData data;
        private final CarStation st;

        DetailScreen(CarContext ctx, CarData data, CarStation st) {
            super(ctx);
            this.data = data;
            this.st = st;
        }

        @Override
        public Template onGetTemplate() {
            Pane.Builder pane = new Pane.Builder();
            // Adresa + vzdálenost + stav.
            StringBuilder first = new StringBuilder();
            if (st.address != null && !st.address.isEmpty()) {
                first.append(st.address);
            }
            if (st.distanceM >= 0) {
                if (first.length() > 0) first.append(" · ");
                first.append(formatDistance(st.distanceM));
            }
            first.append(" · ").append(statusText(st.openingHours));
            pane.addRow(new Row.Builder()
                    .setTitle("Adresa")
                    .addText(first.toString())
                    .build());
            // Ceny: primární palivo první, pak ostatní známé.
            List<String> fuels = new ArrayList<>();
            fuels.add(data.primaryFuel);
            for (String f : Fuels.codes()) {
                if (!f.equals(data.primaryFuel)) fuels.add(f);
            }
            StringBuilder prices = new StringBuilder();
            for (String f : fuels) {
                CarPrice lp = data.priceFor(st, f);
                if (lp == null) continue;
                if (prices.length() > 0) prices.append("\n");
                prices.append(Fuels.name(f)).append(": ")
                        .append(priceText(lp));
                if (prices.length() > 400) break;
            }
            pane.addRow(new Row.Builder()
                    .setTitle("Ceny")
                    .addText(prices.length() > 0 ? prices.toString()
                            : "Cena zatím není známá. Zadáš ji v telefonu "
                                    + "přímo u stanice.")
                    .build());
            String services = servicesText(st.services);
            if (!services.isEmpty()) {
                pane.addRow(new Row.Builder()
                        .setTitle("Služby")
                        .addText(services)
                        .build());
            }
            pane.addAction(new Action.Builder()
                    .setTitle("Navigovat")
                    .setFlags(Action.FLAG_PRIMARY)
                    .setOnClickListener(() -> {
                        Uri uri = Uri.parse("geo:" + st.lat + "," + st.lon
                                + "?q=" + st.lat + "," + st.lon + "("
                                + Uri.encode(st.name) + ")");
                        getCarContext().startCarApp(new Intent(
                                CarContext.ACTION_NAVIGATE, uri));
                    })
                    .build());
            return new PaneTemplate.Builder(pane.build())
                    .setTitle(st.name)
                    .setHeaderAction(Action.BACK)
                    .build();
        }
    }
}
