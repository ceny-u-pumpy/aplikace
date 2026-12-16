package cz.marek.cenyupumpy;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.window.OnBackInvokedDispatcher;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

/**
 * Ceny u pumpy – komunitní ceny paliv.
 * Seznam stanic v okolí (offline databáze ČR), oblíbené, hledání.
 * V seznamu je vidět, zda je stanice právě otevřená, a známé služby
 * (WC, kompresor, myčka…). Klepnutím na stanici se otevře jen
 * zadání ceny, podržením detail/editace stanice s mapou
 * (dlaždice OpenStreetMap), mřížkou služeb,
 * úpravami a zadáním cen / focením totemu.
 * Ceny z tohoto telefonu a (při zapnuté komunitě) komunitní ceny
 * ze serveru cenyupumpy.aplikacemarek.workers.dev (do
 * dokončení přechodu záložně polakmarek75, viz CommunityHttp);
 * sloučí se
 * nejnovější cena pro stanici+palivo se zdrojem a stářím.
 * Ikona mapy v horním pruhu otevře celoobrazovkovou mapu stanic
 * (odznaky, ceny, shluky při oddálení, naplánovaná trasa).
 */
public class MainActivity extends Activity {

    private static final int REQ_CAMERA = 1001;
    private static final int REQ_LOCATION = 1002;
    private static final int REQ_INTRO_LOCATION = 1003;
    private static final int REQ_NOTIFICATIONS = 1004;
    private static final String[] CURRENCIES = {"CZK", "EUR"};
    private static final String STATIONS_ASSET = "stations_cz.json.gz";
    private static final Locale CS = Locale.forLanguageTag("cs-CZ");

    private static final int TAB_NEARBY = 0;
    private static final int TAB_FAVOURITES = 1;
    private static final int TAB_ROUTE = 2;

    // Barvy podle motivu (v0.10.3: světlý / tmavý / podle systému).
    // Paleta se nastaví v applyPalette() před sestavením UI; výchozí
    // hodnoty níže jsou tmavý motiv jako dosud.
    private static int C_TOP = 0xFF3949AB;
    private static int C_BG = 0xFF2B2B2B;
    private static int C_HEADER = 0xFF1F1F1F;
    private static int C_TEXT = 0xFFFFFFFF;
    private static int C_GREY = 0xFFBDBDBD;
    private static int C_DIM = 0xFF9E9E9E;
    private static int C_GREEN = 0xFF69F0AE;
    private static int C_RED = 0xFFFF8A80;
    private static int C_ORANGE = 0xFFFF9800;
    private static int C_FIELD = 0xFF424242;
    private static int C_DIALOG = 0xFF303030;
    private static int C_DIVIDER = 0xFF424242;
    private static int C_INACTIVE = 0xFF424242;
    private static int C_BANNER = 0xFF37474F;
    private static int C_SECTION = 0xFFFF5722;
    private static int C_LINK = 0xFF90CAF9;
    private static int C_TAB_DIM = 0xFFC5CAE9;
    private static int C_TOP_DIM = 0xFF9FA8DA;
    private static int C_WARN_BG = 0xFF4E342E;
    private static int C_OK_BG = 0xFF1B3A24;
    private static int C_DAY_CLOSED = 0xFF333333;
    private static int C_DAY_OPEN = 0xFF2E4A2E;
    private static int C_NOTICE_BG = 0xF2303030;
    private static boolean lightTheme = false;
    // Čára trasy na mapě: výrazná purpurová s bílým lemem, viditelná
    // na dlaždicích v obou motivech a odlišná od oranžové nejlevnější
    // stanice i zelených rámečků koridoru (Marek 13. 12. 2026).
    private static final int C_ROUTE = 0xFFD500F9;

    private final List<Station> allStations = new ArrayList<>();
    private final List<Station> displayedStations = new ArrayList<>();
    private volatile boolean stationsLoaded = false;
    private String stationsError = null;
    private final Set<String> favourites = new HashSet<>();
    private final Map<String, LocalPrice> priceByStationId = new HashMap<>();
    private final Map<String, LocalPrice> priceByStationName = new HashMap<>();
    // Komunitní ceny (v0.9.0): klíč stationId|fuel, cache na disku,
    // fronta k odeslání; token zařízení je v SharedPreferences
    // "community" a nikdy se nezobrazuje.
    // Ověřené komunitní ceny (klíč stationId|fuel) a zvlášť
    // nejnovější neověřené (v0.10.21): server posílá obě
    // a aktuální vybírá CommunityLogic.preferredPrice –
    // čerstvá ověřená má přednost před novější neověřenou,
    // ta se navíc ukazuje jen v detailu jako čekající.
    private final Map<String, LocalPrice> communityPrices = new HashMap<>();
    private final Map<String, LocalPrice> communityUnverifiedPrices =
            new HashMap<>();
    private long communityFetchedAt = 0;
    private JSONArray uploadQueue = new JSONArray();
    private final Object queueLock = new Object();
    private volatile boolean uploading = false;
    private boolean plausibilityDialogOpen = false;
    private volatile boolean downloading = false;
    private String lastDownloadKey = "";
    private long lastDownloadMs = 0;
    private double lastAroundLat = 0;
    private double lastAroundLon = 0;
    private long lastAroundMs = 0;
    private String lastRouteDownloadKey = "";
    private final Map<String, Long> stationDownloadMs = new HashMap<>();
    // Komunitní úpravy a nové stanice (v0.9.8): nejnovější úprava
    // na stanici z cache, fronty k odeslání úprav a nových stanic.
    private final Map<String, JSONObject> communityEdits = new HashMap<>();
    private JSONArray editQueue = new JSONArray();
    private JSONArray stationQueue = new JSONArray();
    // Hlášení obsahu (v0.10.16): fronta jako u cen/úprav, aby
    // hlášení bez sítě počkalo na příští synchronizaci.
    private JSONArray contentReportQueue = new JSONArray();
    private volatile boolean uploadingContentReports = false;
    private volatile boolean uploadingEdits = false;
    private volatile boolean downloadingEdits = false;
    private String lastEditDownloadKey = "";
    private long lastEditDownloadMs = 0;

    // Nastavení (SharedPreferences "settings")
    // Katalog paliv (v0.8.2): kódy i názvy z Fuels, v pořadí
    // podle Markových screenshotů + NATURAL 100.
    private static final String[] FUEL_KEYS = Fuels.codes();
    private static final String[] FUEL_LABELS = Fuels.names();
    private int setSort = 0;                 // 0 vzdálenost, 1 cena, 2 název
    private String setPrimaryFuel = PriceParser.KEY_95;
    private boolean setSecondaryEnabled = false;
    private String setSecondaryFuel = PriceParser.KEY_98;
    private int setNearbyLimit = 20;
    // Filtr provozovatelů (katalog Operators); prázdná množina =
    // Všechny. Platí pro Moje okolí, hledání a Trasu, ne pro Oblíbené.
    private final Set<String> setOperators = new LinkedHashSet<>();
    private int setPriceFilter = 0;          // 0 všechny, 1 jen s cenou, 2 dnešní, 3 do 7 dnů
    private boolean setOnlyOpen = false;     // jen právě otevřené stanice
    private int setRowInfo = 0;              // pod názvem: 0 služby, 1 paliva,
                                             // 2 služby i paliva, 3 nic
    // Které služby se smí ukázat pod názvem v seznamu (kódy z SERVICES).
    // Výchozí všechny; detail stanice tím není dotčený.
    private final Set<String> setRowServices = new HashSet<>();
    // Pořadí ikon služeb pod názvem v seznamu (Marek si je v Nastavení
    // může přeskládat šipkami); výchozí je ROW_SERVICE_PRIORITY.
    private final List<String> setRowServiceOrder = new ArrayList<>();
    private String setNavApp = "Ostatní";
    private int setCorridorKm = 2;           // šířka koridoru trasy: 1/2/5 km
    private int setMapIcons = 1;             // ikony na mapě: 0 odznaky,
                                             // 1 odznaky + ceny
    private boolean setGpsAtStart = true;
    private String setPriceUpdate = "start"; // start / manual
    private boolean setCommunity = true;     // komunitní ceny (v0.9.0)
    // Upozornění na ověření ceny (v0.10.21): výchozí vypnuto,
    // kontrola na pozadí používá data (viz popis v Nastavení).
    private boolean setVerifiedNotifications = false;
    private int setTheme = 1;                // motiv: 0 světlý, 1 tmavý
                                             // (výchozí), 2 podle systému
    private boolean pricesLoaded = false;
    private boolean settingsOpen = false;
    private LinearLayout settingsRoot;
    // Správa hlášení (v0.10.17): administrace nahlášeného obsahu
    // v aplikaci. Token je jen v soukromých preferencích "admin"
    // (vyloučených ze zálohy), nikdy se neloguje.
    private boolean adminOpen = false;
    private boolean adminBusy = false;
    private boolean adminTokenVisible = false;
    private EditText adminTokenField;
    private LinearLayout adminTokenEntryBox;
    private Button adminRemoveTokenButton;
    private TextView adminStatusView;
    private LinearLayout adminListBox;
    private Button adminLoadButton;
    private int adminUnlockTaps = 0; // klepnutí na verzi (v0.10.19)
    // Moje hlášení (v0.10.26): vlastní nahlášené ceny ze serveru
    // i z telefonu, se stavem a smazáním po jednom.
    private boolean myReportsOpen = false;
    private boolean myReportsBusy = false;
    private boolean myReportsFromSettings = true;
    private TextView myReportsStatusView;
    private LinearLayout myReportsListBox;
    private Button myReportsLoadButton;

    private View mainRoot;
    // Úvodní animace + oprávnění jen při prvním spuštění (v0.10.7).
    private boolean introOpen = false;
    private int introPermissionIndex = -1; // -1 = animace/průvodce
    private int introGuideIndex = -1; // -1 = animace, 0..2 průvodce
    private Runnable introAdvance;
    private Station detailStation;
    private boolean detailDirty = false;
    private TextView detailSend;
    // Snímek stanice a její uložené úpravy při otevření detailu
    // (resp. po ODESLAT). Úpravy se sice ukládají hned místně, ale
    // Marek 13. 12. 2026 chce při zpět bez ODESLAT upozornění a
    // možnost změny skutečně zahodit – proto snímek pro návrat.
    private JSONObject detailSnapshot;
    private String detailSnapshotOverride;
    private String detailSnapshotId;
    private JSONObject stationOverrides = new JSONObject();

    private int currentTab = TAB_NEARBY;
    private boolean searchMode = false;
    private String searchQuery = "";

    private TextView headerView;
    private TextView hintView;
    private LinearLayout searchBar;
    private EditText searchField;
    private ListView stationList;
    private StationAdapter stationAdapter;
    private LinearLayout messagePanel;
    private TextView messageText;
    private Button messageButton;
    private LinearLayout routePanel;
    private TextView[] tabLabels = new TextView[3];

    // ------------------------------------------------- trasa (v0.8.2)
    // Místo startu/cíle: obec nebo stanice z offline databáze, případně
    // výsledek online hledání (Nominatim). routeStart == null znamená
    // "Moje poloha" (aktuální fix v okamžiku hledání trasy).
    private static class Place {
        String name;
        double lat;
        double lon;
        String source = "";   // obec / stanice / online / oblíbený cíl

        Place(String name, double lat, double lon) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
        }
    }

    private Place routeStart;                // null = Moje poloha
    private Place routeDest;
    private int routeSort = 0;               // 0 cena, 1 km na trase, 2 zajížďka
    private boolean routeLoading = false;
    private boolean routePendingLocation = false;
    private String routeStatus = "";
    private String routeSummary = "";
    private List<RoutePlanner.Pt> routePolyline;   // zjednodušená trasa
    private double routeDistanceM = -1;
    private double routeDurationS = -1;
    private int routeComputedCorridorKm = -1;
    private final List<Station> routeStations = new ArrayList<>();
    private final Map<String, RoutePlanner.Hit> routeHits = new HashMap<>();
    private TextView routeStartView;
    private TextView routeDestView;
    private TextView routeStartStar;
    private TextView routeDestStar;
    private LinearLayout routeFavBox;
    private TextView routeSummaryView;
    private TextView routeStatusView;
    private Button routeSearchButton;
    private final TextView[] routeSortChips = new TextView[3];
    private final Map<String, List<Place>> nominatimCache = new HashMap<>();
    private View[] tabUnderlines = new View[3];

    // ------------------------------------------------- mapa stanic (v0.8.2)
    private boolean mapOpen = false;
    private StationsMapView mapView;
    private LinearLayout mapCardBox;
    private TextView mapStatusChip;
    private Station mapSelected;
    private boolean mapShowRoute = true;
    private boolean mapCenteredOnce = false;
    private boolean mapPendingRecenter = false;
    private double mapCenterLat = 49.8;
    private double mapCenterLon = 15.5;
    private double mapZoom = 7;
    private MapIndex mapIndex;
    private boolean detailReturnToMap = false;

    // ---------------------------------- výběr místa trasy z mapy (v0.8.2)
    private boolean mapPickerOpen = false;
    private boolean mapPickerIsStart = false;
    private boolean mapPickerPendingRecenter = false;
    private PlacePickerMapView pickerMapView;
    private TextView pickerNameView;
    private TextView pickerCoordView;
    private TextView pickerStarView;
    private String pickerName = "";
    private String pickerSource = "bod na mapě";
    private Station pickerStation;
    private Runnable pickerReverseRunnable;
    private int pickerReverseSeq = 0;
    private final Map<String, String> reverseGeocodeCache = new HashMap<>();
    // Sdílená cache dlaždic OSM pro detail i mapu stanic.
    private static final Map<String, Bitmap> tileCache = new HashMap<>();
    private static final Set<String> tileLoading = new HashSet<>();
    private static final ExecutorService tileExecutor =
            Executors.newFixedThreadPool(4);
    private static boolean oldTileCachePurged = false;

    private Location currentLocation;
    private boolean locationFeedbackPending = false;
    private LocationManager locationManager;
    private LocationListener pendingListener;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private JSONArray records = new JSONArray();
    private final List<String> historyLabels = new ArrayList<>();
    private ArrayAdapter<String> historyAdapter;
    private AlertDialog historyDialog;

    // Okno pro zadání cen (klepnutí na stanici)
    private AlertDialog entryDialog;
    private Station entryStation;
    private boolean entrySaved = false;
    private EditText eName, eAddress;
    // Pole cen v okně zadání podle nabízených paliv stanice
    // (kód paliva -> pole); OCR může přidat další palivo.
    private final java.util.LinkedHashMap<String, EditText> ePriceFields =
            new java.util.LinkedHashMap<>();
    // Předvyplněné poslední známé ceny (v0.10.15): kód -> cena
    // a měna, ve které platí. Uloží/odešlou se jen ceny, které
    // uživatel proti předvyplnění změní (ručně, +/− nebo OCR).
    private final java.util.HashMap<String, Double> ePrefillPrices =
            new java.util.HashMap<>();
    // Věrohodné poslední známé ceny stanice (v0.10.24): zjevné
    // chyby OCR z dřívějška (Natural 91 95,35, 95 plus 6,90 na
    // Globusu) se nepředvyplní jako „poslední známá“.
    private final java.util.HashMap<String, Double> eKnownPrices =
            new java.util.HashMap<>();
    private String ePrefillCurrency = "CZK";
    private final java.util.HashMap<String, Button[]> eStepButtons =
            new java.util.HashMap<>();
    private final java.util.HashMap<String, TextView> eChangedBadges =
            new java.util.HashMap<>();
    private TextView eEntryHint;
    private LinearLayout ePriceBox;
    private Spinner eCurrency;
    private TextView eGate, eOcr, eDist, eStar;
    private Button eSave, eLocBtn, ePhotoBtn;
    private ImageView ePhoto;
    private File currentPhotoFile;
    private Map<String, Double> pendingOcrPrices;
    // Paliva rozpoznaná na totemu (v0.10.5): po potvrzení cen se
    // ta, která stanice ještě nemá uložená, přidají k jejím
    // nabízeným palivům (místně i do komunity).
    private final java.util.LinkedHashSet<String> ocrRecognizedFuels =
            new java.util.LinkedHashSet<>();
    // Krátký souhrn OCR řádků + rozbalitelný detail (v0.10.6).
    private String ocrSummaryText, ocrDetailText;
    private boolean ocrExpanded;

    /** Varianta fotky pro OCR + převod souřadnic na původní fotku. */
    private static final class OcrVariant {
        final Bitmap bmp;
        final float offsetX, offsetY, scaleX, scaleY;
        // Váha hlasu varianty: originál a málo upravené varianty
        // váží víc než silně prahované (v0.10.9, LED 7 vs 1).
        final double weight;
        OcrVariant(Bitmap bmp, float ox, float oy, float sx, float sy,
                   double weight) {
            this.bmp = bmp; offsetX = ox; offsetY = oy;
            scaleX = sx; scaleY = sy;
            this.weight = weight;
        }
    }

    // Oznámení o odeslání (v0.9.3): velký banner bez potvrzovacího
    // tlačítka, sám zmizí; fronta, aby se zprávy nepřekrývaly.
    private final java.util.ArrayDeque<Object[]> sendNoticeQueue =
            new java.util.ArrayDeque<>();
    private View sendNoticeView;
    private Runnable sendNoticeDismiss;
    // Malé toasty (přidáno/odebráno, oblíbené) se nesmí překrývat
    // s velkým bannerem (v0.9.9): když banner běží nebo čeká,
    // toast počká ve frontě; když banner přijde, běžící toast se
    // zruší, aby byl banner vždy celý čitelný.
    private Toast currentToast;
    private final java.util.ArrayDeque<String> pendingToasts =
            new java.util.ArrayDeque<>();
    private boolean toastFlushScheduled = false;

    // ------------------------------------------------------------------ UI

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        records = loadRecords();
        deleteStoredPhotos();
        loadFavourites();
        loadSettings();
        applyPalette();
        loadOverrides();
        loadCommunityCache();
        loadUploadQueue();
        loadStationEditsCache();
        loadEditQueues();
        loadContentReportQueue();
        if ("start".equals(setPriceUpdate)) {
            rebuildPriceMaps();
            pricesLoaded = true;
        }
        refreshHistoryLabels();
        Window w = getWindow();
        w.setStatusBarColor(C_TOP);
        w.setNavigationBarColor(C_HEADER);
        if (lightTheme) {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        mainRoot = buildUi();
        setContentView(mainRoot);
        setupEdgeToEdgeInsets();
        registerPredictiveBack();
        // Po změně motivu se aplikace restartuje (recreate) a
        // Nastavení se znovu otevře, ať Marek nemusí zpět do menu.
        if (getSharedPreferences("settings", MODE_PRIVATE)
                .getBoolean("reopenSettings", false)) {
            settingsEditor().putBoolean("reopenSettings", false).apply();
            mainRoot.post(this::showSettings);
        }
        loadStationsAsync();
        if (setCommunity) syncCommunity(false);
        // Upozornění na ověření ceny: srovnej úlohu na pozadí
        // s nastavením a při zapnutí zkontroluj i při otevření.
        VerifiedPriceNotifier.onAppStart(this);
        // První spuštění (v0.10.27, pořadí podle Marka):
        // animace, průvodce funkcemi, oprávnění a nakonec
        // podmínky používání. Kdo už úvod prošel, ale podmínky
        // ještě nepotvrdil (aktualizace), uvidí jen podmínky.
        if (!getSharedPreferences("settings", MODE_PRIVATE)
                .getBoolean("introDone", false)) {
            showIntro();
        } else if (!getSharedPreferences("settings", MODE_PRIVATE)
                .getBoolean("termsAccepted", false)) {
            showTerms(true, this::continueAfterTerms);
        } else {
            continueAfterTerms();
        }
    }

    /** Nastaví paletu barev podle zvoleného motivu. Volá se
     *  v onCreate před sestavením UI; změna motivu v Nastavení
     *  aplikaci restartuje, takže se všechny obrazovky, dialogy
     *  i detail překreslí v novém motivu. */
    private void applyPalette() {
        boolean light;
        if (setTheme == 0) {
            light = true;
        } else if (setTheme == 2) {
            int night = getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            light = night != android.content.res.Configuration
                    .UI_MODE_NIGHT_YES;
        } else {
            light = false;
        }
        lightTheme = light;
        if (light) {
            C_TOP = C_TOP_DIM;
            C_BG = 0xFFFAFAFA;
            C_HEADER = 0xFFEEEEEE;
            C_TEXT = 0xFF212121;
            C_GREY = 0xFF424242;
            C_DIM = 0xFF616161;
            C_GREEN = 0xFF1B7A43;
            C_RED = 0xFFC62828;
            C_ORANGE = 0xFFE65100;
            C_FIELD = 0xFFE0E0E0;
            C_DIALOG = 0xFFFFFFFF;
            C_DIVIDER = 0xFFBDBDBD;
            C_INACTIVE = 0xFFE0E0E0;
            C_BANNER = 0xFFECEFF1;
            C_SECTION = 0xFFD84315;
            C_LINK = 0xFF1565C0;
            C_TAB_DIM = 0xFF3949AB;
            C_TOP_DIM = 0xFF5C6BC0;
            C_WARN_BG = 0xFFFFE0B2;
            C_OK_BG = 0xFFC8E6C9;
            C_DAY_CLOSED = 0xFFE0E0E0;
            C_DAY_OPEN = 0xFFC8E6C9;
            C_NOTICE_BG = 0xF2FFFFFF;
        } else {
            C_TOP = 0xFF3949AB;
            C_BG = 0xFF2B2B2B;
            C_HEADER = 0xFF1F1F1F;
            C_TEXT = 0xFFFFFFFF;
            C_GREY = 0xFFBDBDBD;
            C_DIM = 0xFF9E9E9E;
            C_GREEN = 0xFF69F0AE;
            C_RED = 0xFFFF8A80;
            C_ORANGE = 0xFFFF9800;
            C_FIELD = 0xFF424242;
            C_DIALOG = 0xFF303030;
            C_DIVIDER = 0xFF424242;
            C_INACTIVE = 0xFF424242;
            C_BANNER = 0xFF37474F;
            C_SECTION = 0xFFFF5722;
            C_LINK = 0xFF90CAF9;
            C_TAB_DIM = 0xFFC5CAE9;
            C_TOP_DIM = 0xFF9FA8DA;
            C_WARN_BG = 0xFF4E342E;
            C_OK_BG = 0xFF1B3A24;
            C_DAY_CLOSED = 0xFF333333;
            C_DAY_OPEN = 0xFF2E4A2E;
            C_NOTICE_BG = 0xF2303030;
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private Button actionButton(String label, int bgColor) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(16);
        // Text podle světlosti pozadí: na zelené/modré bílý,
        // na světlém poli (světlý motiv) tmavý.
        double lum = (0.299 * Color.red(bgColor)
                + 0.587 * Color.green(bgColor)
                + 0.114 * Color.blue(bgColor)) / 255.0;
        b.setTextColor(lum > 0.62 ? 0xFF212121 : 0xFFFFFFFF);
        b.setAllCaps(false);
        b.setBackground(rounded(bgColor, 8));
        b.setMinHeight(dp(52));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private EditText darkField(String hint, boolean decimal) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(C_DIM);
        et.setTextColor(C_TEXT);
        et.setTextSize(17);
        et.setMinHeight(dp(52));
        et.setPadding(dp(12), dp(8), dp(12), dp(8));
        et.setBackground(rounded(C_FIELD, 8));
        et.setSingleLine(true);
        if (decimal) {
            et.setInputType(InputType.TYPE_CLASS_NUMBER
                    | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        et.setLayoutParams(lp);
        return et;
    }

    /** Bílé ikony horního pruhu kreslené programově (žádné emoji). */
    private ImageView iconButton(String kind, String description) {
        int size = dp(24);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(C_TEXT);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2));
        paint.setStrokeCap(Paint.Cap.ROUND);
        float u = size / 24f;
        if ("menu".equals(kind)) {
            canvas.drawLine(4 * u, 7 * u, 20 * u, 7 * u, paint);
            canvas.drawLine(4 * u, 12 * u, 20 * u, 12 * u, paint);
            canvas.drawLine(4 * u, 17 * u, 20 * u, 17 * u, paint);
        } else if ("search".equals(kind)) {
            canvas.drawCircle(10.5f * u, 10.5f * u, 6 * u, paint);
            canvas.drawLine(15 * u, 15 * u, 20.5f * u, 20.5f * u, paint);
        } else if ("pin".equals(kind)) {
            Path pin = new Path();
            pin.moveTo(12 * u, 21.5f * u);
            pin.cubicTo(12 * u, 21.5f * u, 5 * u, 14.5f * u, 5 * u, 9.5f * u);
            pin.cubicTo(5 * u, 5.6f * u, 8.1f * u, 2.5f * u, 12 * u, 2.5f * u);
            pin.cubicTo(15.9f * u, 2.5f * u, 19 * u, 5.6f * u, 19 * u, 9.5f * u);
            pin.cubicTo(19 * u, 14.5f * u, 12 * u, 21.5f * u, 12 * u, 21.5f * u);
            pin.close();
            paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(pin, paint);
            paint.setColor(C_TOP);
            canvas.drawCircle(12 * u, 9.5f * u, 2.6f * u, paint);
        } else if ("map".equals(kind)) {
            // Složená mapa: tři panely, prostřední posunutý.
            Path map = new Path();
            map.moveTo(3 * u, 6 * u);
            map.lineTo(9 * u, 4 * u);
            map.lineTo(15 * u, 6 * u);
            map.lineTo(21 * u, 4 * u);
            map.lineTo(21 * u, 18 * u);
            map.lineTo(15 * u, 20 * u);
            map.lineTo(9 * u, 18 * u);
            map.lineTo(3 * u, 20 * u);
            map.close();
            canvas.drawPath(map, paint);
            canvas.drawLine(9 * u, 4 * u, 9 * u, 18 * u, paint);
            canvas.drawLine(15 * u, 6 * u, 15 * u, 20 * u, paint);
        } else { // close
            canvas.drawLine(6 * u, 6 * u, 18 * u, 18 * u, paint);
            canvas.drawLine(18 * u, 6 * u, 6 * u, 18 * u, paint);
        }
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bmp);
        iv.setPadding(dp(10), dp(10), dp(10), dp(10));
        iv.setContentDescription(description);
        return iv;
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);

        // Horní pruh
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(C_TOP);
        top.setPadding(dp(4), dp(2), dp(4), dp(2));
        ImageView menuBtn = iconButton("menu", "Nabídka");
        menuBtn.setOnClickListener(v -> showMenu());
        top.addView(menuBtn);
        TextView title = text("Ceny u pumpy", 18, C_TEXT, false);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(title);
        ImageView searchBtn = iconButton("search", "Hledat stanici");
        searchBtn.setOnClickListener(v -> toggleSearch());
        top.addView(searchBtn);
        ImageView mapBtn = iconButton("map", "Mapa stanic");
        mapBtn.setOnClickListener(v -> showMap());
        top.addView(mapBtn);
        ImageView locBtn = iconButton("pin", "Zjistit polohu");
        locBtn.setOnClickListener(v -> showCurrentLocation());
        top.addView(locBtn);
        root.addView(top);

        // Záložky
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackgroundColor(C_TOP);
        String[] names = {"MOJE OKOLÍ", "OBLÍBENÉ", "TRASA"};
        for (int i = 0; i < 3; i++) {
            final int tab = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView label = text(names[i], 13, C_TEXT, false);
            label.setGravity(Gravity.CENTER);
            label.setPadding(dp(4), dp(9), dp(4), dp(7));
            cell.addView(label);
            View underline = new View(this);
            underline.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));
            underline.setBackgroundColor(C_ORANGE);
            cell.addView(underline);
            cell.setOnClickListener(v -> selectTab(tab));
            tabLabels[i] = label;
            tabUnderlines[i] = underline;
            tabs.addView(cell);
        }
        root.addView(tabs);

        // Hledání (skryté, dokud se neklepne na lupu)
        searchBar = new LinearLayout(this);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setBackgroundColor(C_HEADER);
        searchBar.setPadding(dp(12), dp(6), dp(12), dp(6));
        searchBar.setVisibility(View.GONE);
        searchField = darkField("Město, ulice, značka nebo název", false);
        searchField.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                searchQuery = s.toString();
                searchMode = !searchQuery.trim().isEmpty();
                refreshList();
            }
        });
        searchBar.addView(searchField);
        ImageView closeSearch = iconButton("close", "Zavřít hledání");
        closeSearch.setOnClickListener(v -> toggleSearch());
        searchBar.addView(closeSearch);
        root.addView(searchBar);

        // Hlavička seznamu + nápověda
        headerView = text("", 13, C_TEXT, true);
        headerView.setGravity(Gravity.CENTER);
        headerView.setSingleLine(true);
        headerView.setEllipsize(TextUtils.TruncateAt.END);
        headerView.setBackgroundColor(C_HEADER);
        headerView.setPadding(dp(8), dp(6), dp(8), 0);
        root.addView(headerView);
        hintView = text("Klepnutím zadáte ceny, podržením menu stanice.", 11, C_DIM, false);
        hintView.setGravity(Gravity.CENTER);
        hintView.setSingleLine(true);
        hintView.setBackgroundColor(C_HEADER);
        hintView.setPadding(dp(8), 0, dp(8), dp(5));
        root.addView(hintView);

        // Obsah: nahoře případný panel Trasy (formulář), pod ním seznam
        // stanic (společný pro všechny záložky včetně výsledků trasy).
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        routePanel = buildRoutePanel();
        routePanel.setVisibility(View.GONE);
        content.addView(routePanel);
        FrameLayout listFrame = new FrameLayout(this);
        listFrame.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        content.addView(listFrame);

        stationList = new ListView(this);
        stationList.setBackgroundColor(C_BG);
        stationList.setDivider(new ColorDrawable(C_DIVIDER));
        stationList.setDividerHeight(1);
        stationAdapter = new StationAdapter();
        stationList.setAdapter(stationAdapter);
        // Krátké klepnutí = jen zadání ceny, dlouhé podržení = menu
        // stanice jako v Pumpdroidu (v0.9.4). Hvězdička má vlastní
        // klepnutí.
        stationList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < displayedStations.size()) {
                openEntryWindow(displayedStations.get(position));
            }
        });
        stationList.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position < displayedStations.size()) {
                showStationMenu(displayedStations.get(position));
                return true;
            }
            return false;
        });
        listFrame.addView(stationList);

        messagePanel = new LinearLayout(this);
        messagePanel.setOrientation(LinearLayout.VERTICAL);
        messagePanel.setGravity(Gravity.CENTER);
        messagePanel.setPadding(dp(24), dp(24), dp(24), dp(24));
        messagePanel.setVisibility(View.GONE);
        messageText = text("", 16, C_GREY, false);
        messageText.setGravity(Gravity.CENTER);
        messagePanel.addView(messageText);
        messageButton = actionButton("Zjistit polohu", C_TOP);
        messagePanel.addView(messageButton);
        listFrame.addView(messagePanel);
        root.addView(content);

        // Atribuce dat je v nabídce v „O aplikaci a datech“; pevná patička
        // by překrývala seznam, proto tu žádná není a seznam má celou výšku.
        return root;
    }

    /** Panel záložky Trasa: start, cíl, prohození, hledání, souhrn a
     *  řazení výsledků. Výsledky se ukazují ve společném seznamu pod ním. */
    private LinearLayout buildRoutePanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(C_HEADER);
        panel.setPadding(dp(12), dp(8), dp(12), dp(8));

        LinearLayout startRow = new LinearLayout(this);
        startRow.setOrientation(LinearLayout.HORIZONTAL);
        startRow.setGravity(Gravity.CENTER_VERTICAL);
        startRow.addView(circleIcon("◎", "#43A047", 36));
        LinearLayout startTexts = new LinearLayout(this);
        startTexts.setOrientation(LinearLayout.VERTICAL);
        startTexts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        startTexts.addView(text("Start", 11, C_DIM, false));
        routeStartView = text("Moje poloha", 16, C_TEXT, true);
        routeStartView.setSingleLine(true);
        routeStartView.setEllipsize(TextUtils.TruncateAt.END);
        startTexts.addView(routeStartView);
        startRow.addView(startTexts);
        routeStartStar = text("☆", 24, C_GREY, true);
        routeStartStar.setPadding(dp(10), dp(6), dp(6), dp(6));
        routeStartStar.setContentDescription("Uložit start jako oblíbený cíl");
        routeStartStar.setVisibility(View.GONE);
        routeStartStar.setOnClickListener(v -> {
            if (routeStart != null) toggleFavouritePlace(routeStart);
        });
        startRow.addView(routeStartStar);
        startRow.setOnClickListener(v -> placePicker(true));
        panel.addView(startRow);

        LinearLayout destRow = new LinearLayout(this);
        destRow.setOrientation(LinearLayout.HORIZONTAL);
        destRow.setGravity(Gravity.CENTER_VERTICAL);
        destRow.setPadding(0, dp(6), 0, 0);
        destRow.addView(circleIcon("⚑", "#C62828", 36));
        LinearLayout destTexts = new LinearLayout(this);
        destTexts.setOrientation(LinearLayout.VERTICAL);
        destTexts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        destTexts.addView(text("Cíl", 11, C_DIM, false));
        routeDestView = text("Vyber cíl trasy…", 16, C_DIM, true);
        routeDestView.setSingleLine(true);
        routeDestView.setEllipsize(TextUtils.TruncateAt.END);
        destTexts.addView(routeDestView);
        destRow.addView(destTexts);
        routeDestStar = text("☆", 24, C_GREY, true);
        routeDestStar.setPadding(dp(10), dp(6), dp(2), dp(6));
        routeDestStar.setContentDescription("Uložit cíl jako oblíbený");
        routeDestStar.setVisibility(View.GONE);
        routeDestStar.setOnClickListener(v -> {
            if (routeDest != null) toggleFavouritePlace(routeDest);
        });
        destRow.addView(routeDestStar);
        TextView swap = text("⇅", 22, C_ORANGE, true);
        swap.setPadding(dp(12), dp(6), dp(4), dp(6));
        swap.setContentDescription("Prohodit start a cíl");
        swap.setOnClickListener(v -> swapRoutePlaces());
        destRow.addView(swap);
        destRow.setOnClickListener(v -> placePicker(false));
        panel.addView(destRow);

        routeFavBox = new LinearLayout(this);
        routeFavBox.setOrientation(LinearLayout.VERTICAL);
        routeFavBox.setPadding(0, dp(8), 0, 0);
        routeFavBox.setVisibility(View.GONE);
        panel.addView(routeFavBox);

        routeSearchButton = actionButton("Hledat ceny na trase", C_TOP);
        routeSearchButton.setOnClickListener(v -> startRouteSearch());
        panel.addView(routeSearchButton);

        routeSummaryView = text("", 14, C_TEXT, true);
        routeSummaryView.setPadding(0, dp(8), 0, 0);
        routeSummaryView.setVisibility(View.GONE);
        panel.addView(routeSummaryView);
        routeStatusView = text("", 13, C_GREY, false);
        routeStatusView.setPadding(0, dp(4), 0, 0);
        panel.addView(routeStatusView);

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, dp(8), 0, 0);
        String[] chipLabels = {"Podle ceny", "Podle trasy", "Podle zajížďky"};
        for (int i = 0; i < chipLabels.length; i++) {
            final int sort = i;
            TextView chip = text(chipLabels[i], 13, C_TEXT, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(8), dp(7), dp(8), dp(7));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) clp.leftMargin = dp(6);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                routeSort = sort;
                updateRoutePanel();
                refreshList();
            });
            routeSortChips[i] = chip;
            chips.addView(chip);
        }
        panel.addView(chips);
        updateRoutePanel();
        return panel;
    }

    /** Texty a zvýraznění v panelu Trasy podle aktuálního stavu. */
    private void updateRoutePanel() {
        if (routeStartView == null) return;
        routeStartView.setText(routeStart == null
                ? "Moje poloha" : routeStart.name);
        routeDestView.setText(routeDest == null
                ? "Vyber cíl trasy…" : routeDest.name);
        routeDestView.setTextColor(routeDest == null ? C_DIM : C_TEXT);
        if (routeStartStar != null) {
            boolean fav = routeStart != null && isFavouritePlace(routeStart);
            routeStartStar.setVisibility(routeStart == null
                    ? View.GONE : View.VISIBLE);
            routeStartStar.setText(fav ? "★" : "☆");
            routeStartStar.setTextColor(fav ? C_ORANGE : C_GREY);
        }
        if (routeDestStar != null) {
            boolean fav = routeDest != null && isFavouritePlace(routeDest);
            routeDestStar.setVisibility(routeDest == null
                    ? View.GONE : View.VISIBLE);
            routeDestStar.setText(fav ? "★" : "☆");
            routeDestStar.setTextColor(fav ? C_ORANGE : C_GREY);
        }
        rebuildRouteFavouriteChips();
        routeSearchButton.setEnabled(!routeLoading);
        routeSearchButton.setText(routeLoading
                ? "Hledám trasu…" : "Hledat ceny na trase");
        routeSummaryView.setText(routeSummary);
        routeSummaryView.setVisibility(routeSummary.isEmpty()
                ? View.GONE : View.VISIBLE);
        routeStatusView.setText(routeStatus);
        routeStatusView.setVisibility(routeStatus.isEmpty()
                ? View.GONE : View.VISIBLE);
        for (int i = 0; i < routeSortChips.length; i++) {
            boolean selected = i == routeSort;
            routeSortChips[i].setBackground(
                    rounded(selected ? C_ORANGE : C_FIELD, 16));
            routeSortChips[i].setTextColor(selected ? 0xFF000000 : C_TEXT);
        }
    }

    private void swapRoutePlaces() {
        if (routeDest == null) {
            toast("Nejdřív vyber cíl trasy.");
            return;
        }
        Place oldStart = routeStart;
        if (oldStart == null) {
            if (currentLocation == null) {
                toast("Pro prohození potřebuji tvou polohu.");
                requestLocation();
                return;
            }
            oldStart = new Place("Moje poloha",
                    currentLocation.getLatitude(),
                    currentLocation.getLongitude());
        }
        routeStart = routeDest;
        routeDest = oldStart;
        updateRoutePanel();
        startRouteSearch();
    }

    // ------------------------------------------------ výběr místa trasy

    /** Obce z offline databáze: název -> [součet lat, součet lon, počet]. */
    private Map<String, double[]> townIndex;
    private final Map<String, String> townDisplay = new HashMap<>();

    private void buildTownIndex() {
        if (townIndex != null || !stationsLoaded) return;
        townIndex = new HashMap<>();
        java.util.regex.Pattern postcode =
                java.util.regex.Pattern.compile("(\\d{3})\\s?(\\d{2})\\s+(.+)");
        for (Station st : allStations) {
            if (st.address == null) continue;
            java.util.regex.Matcher m = postcode.matcher(st.address);
            if (!m.find()) continue;
            String town = m.group(3).trim();
            int dash = town.indexOf(" – ");
            if (dash > 0) town = town.substring(0, dash).trim();
            if (town.isEmpty()) continue;
            String key = normalize(town);
            double[] agg = townIndex.get(key);
            if (agg == null) {
                agg = new double[3];
                townIndex.put(key, agg);
                townDisplay.put(key, town);
            }
            agg[0] += st.lat;
            agg[1] += st.lon;
            agg[2] += 1;
        }
    }

    private List<Place> searchTowns(String query) {
        buildTownIndex();
        List<Place> out = new ArrayList<>();
        if (townIndex == null) return out;
        String q = normalize(query);
        if (q.isEmpty()) return out;
        List<String> keys = new ArrayList<>();
        for (String key : townIndex.keySet()) {
            if (key.contains(q)) keys.add(key);
        }
        // Obce začínající hledaným textem a s více stanicemi mají přednost.
        Collections.sort(keys, (a, b) -> {
            boolean as = a.startsWith(q), bs = b.startsWith(q);
            if (as != bs) return as ? -1 : 1;
            return Double.compare(townIndex.get(b)[2], townIndex.get(a)[2]);
        });
        for (int i = 0; i < Math.min(8, keys.size()); i++) {
            double[] agg = townIndex.get(keys.get(i));
            out.add(new Place(townDisplay.get(keys.get(i)),
                    agg[0] / agg[2], agg[1] / agg[2]));
        }
        return out;
    }

    private List<Place> recentDestinations() {
        List<Place> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(getSharedPreferences("route",
                    MODE_PRIVATE).getString("recent", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) {
                    out.add(new Place(o.optString("name"),
                            o.optDouble("lat"), o.optDouble("lon")));
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void saveRecentDestination(Place place) {
        try {
            JSONArray arr = new JSONArray();
            JSONObject first = new JSONObject();
            first.put("name", place.name);
            first.put("lat", place.lat);
            first.put("lon", place.lon);
            arr.put(first);
            for (Place p : recentDestinations()) {
                if (arr.length() >= 5) break;
                if (normalize(p.name).equals(normalize(place.name))) continue;
                JSONObject o = new JSONObject();
                o.put("name", p.name);
                o.put("lat", p.lat);
                o.put("lon", p.lon);
                arr.put(o);
            }
            getSharedPreferences("route", MODE_PRIVATE).edit()
                    .putString("recent", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }


    // -------------------------------------- oblíbené cíle trasy (v0.8.2)

    /** Oblíbené cíle/místa trasy (název, souřadnice, zdroj), uložené
     *  v telefonu. Oddělené od posledních cílů. */
    private List<Place> favouriteDestinations() {
        List<Place> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(getSharedPreferences("route",
                    MODE_PRIVATE).getString("favouriteDests", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) {
                    Place p = new Place(o.optString("name"),
                            o.optDouble("lat"), o.optDouble("lon"));
                    p.source = o.optString("source");
                    out.add(p);
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void saveFavouriteDestinations(List<Place> places) {
        try {
            JSONArray arr = new JSONArray();
            for (Place p : places) {
                JSONObject o = new JSONObject();
                o.put("name", p.name);
                o.put("lat", p.lat);
                o.put("lon", p.lon);
                o.put("source", p.source == null ? "" : p.source);
                arr.put(o);
            }
            getSharedPreferences("route", MODE_PRIVATE).edit()
                    .putString("favouriteDests", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private static boolean samePlace(Place a, Place b) {
        return a != null && b != null
                && Math.abs(a.lat - b.lat) < 0.0005
                && Math.abs(a.lon - b.lon) < 0.0005;
    }

    private boolean isFavouritePlace(Place place) {
        if (place == null) return false;
        for (Place p : favouriteDestinations()) {
            if (samePlace(p, place)) return true;
        }
        return false;
    }

    /** Přidá/odebere místo z oblíbených cílů; vrací nový stav. */
    private boolean toggleFavouritePlace(Place place) {
        List<Place> places = favouriteDestinations();
        for (int i = 0; i < places.size(); i++) {
            if (samePlace(places.get(i), place)) {
                places.remove(i);
                saveFavouriteDestinations(places);
                toast("Odebráno z oblíbených cílů: " + place.name);
                updateRoutePanel();
                return false;
            }
        }
        Place copy = new Place(place.name, place.lat, place.lon);
        copy.source = place.source == null ? "" : place.source;
        places.add(copy);
        saveFavouriteDestinations(places);
        toast("Přidáno do oblíbených cílů: " + place.name);
        updateRoutePanel();
        return true;
    }

    /** Přejmenování / smazání oblíbeného cíle (podržení čipu). */
    private void editFavouriteDestination(final Place place) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(8));
        box.addView(text("Oblíbený cíl", 18, C_TEXT, true));
        EditText nameField = darkField("Název cíle", false);
        nameField.setText(place.name);
        nameField.setSelection(nameField.getText().length());
        box.addView(nameField);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(box)
                .setPositiveButton("Uložit název", (d, w) -> {
                    String name = nameField.getText().toString().trim();
                    if (name.isEmpty()) {
                        toast("Název cíle nesmí být prázdný.");
                        return;
                    }
                    List<Place> places = favouriteDestinations();
                    for (Place p : places) {
                        if (samePlace(p, place)) p.name = name;
                    }
                    saveFavouriteDestinations(places);
                    if (samePlace(routeDest, place)) routeDest.name = name;
                    if (samePlace(routeStart, place)) routeStart.name = name;
                    toast("Cíl přejmenován na " + name + ".");
                    updateRoutePanel();
                })
                .setNeutralButton("Smazat", (d, w) -> {
                    AlertDialog del = new AlertDialog.Builder(this)
                                .setTitle("Smazat oblíbený cíl?")
                                .setMessage("„" + place.name
                                        + "“ se odebere z oblíbených cílů.")
                                .setPositiveButton("Smazat", (d2, w2) -> {
                                    List<Place> places =
                                            favouriteDestinations();
                                    places.removeIf(p -> samePlace(p, place));
                                    saveFavouriteDestinations(places);
                                    toast("Oblíbený cíl smazán: "
                                            + place.name);
                                    updateRoutePanel();
                                })
                                .setNegativeButton("Zrušit", null)
                                .create();
                        del.show();
                        styleDialog(del);
                    })
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    /** Čipy oblíbených cílů v panelu Trasy. */
    private void rebuildRouteFavouriteChips() {
        if (routeFavBox == null) return;
        routeFavBox.removeAllViews();
        List<Place> places = favouriteDestinations();
        if (places.isEmpty()) {
            routeFavBox.setVisibility(View.GONE);
            return;
        }
        routeFavBox.setVisibility(View.VISIBLE);
        routeFavBox.addView(text("Oblíbené cíle", 11, C_DIM, false));
        android.widget.HorizontalScrollView scroll =
                new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(5), 0, dp(2));
        for (Place place : places) {
            final Place fav = place;
            TextView chip = text("★ " + fav.name, 13, C_TEXT, true);
            chip.setSingleLine(true);
            chip.setPadding(dp(12), dp(8), dp(12), dp(8));
            boolean selected = samePlace(routeDest, fav);
            chip.setBackground(rounded(selected ? C_ORANGE : C_FIELD, 16));
            chip.setTextColor(selected ? 0xFF000000 : C_TEXT);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(8);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                routeDest = new Place(fav.name, fav.lat, fav.lon);
                routeDest.source = fav.source;
                saveRecentDestination(routeDest);
                updateRoutePanel();
                startRouteSearch();
            });
            chip.setOnLongClickListener(v -> {
                editFavouriteDestination(fav);
                return true;
            });
            row.addView(chip);
        }
        scroll.addView(row);
        routeFavBox.addView(scroll);
    }

    /** Dialog výběru startu/cíle: offline obce a stanice, online Nominatim. */
    private void placePicker(final boolean isStart) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.addView(text(isStart ? "Start trasy" : "Cíl trasy",
                18, C_TEXT, true));
        EditText field = darkField("Obec, ulice nebo stanice", false);
        box.addView(field);
        TextView note = text("Offline z databáze stanic; při psaní se "
                + "dohledá i online (OpenStreetMap Nominatim).",
                12, C_DIM, false);
        box.addView(note);
        final AlertDialog dialog =
                new AlertDialog.Builder(this).setView(box).create();
        Button fromMap = actionButton("🗺  Vybrat z mapy", C_ORANGE);
        fromMap.setTextColor(0xFF000000);
        fromMap.setOnClickListener(v -> {
            dialog.dismiss();
            showMapPicker(isStart);
        });
        box.addView(fromMap);
        ListView list = new ListView(this);
        list.setDivider(new ColorDrawable(C_DIVIDER));
        list.setDividerHeight(1);
        list.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));
        box.addView(list);

        final List<Place> results = new ArrayList<>();
        final List<String> subtitles = new ArrayList<>();
        final ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this, 0, new ArrayList<>()) {
            @Override
            public View getView(int position, View convertView,
                                ViewGroup parent) {
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(6), dp(7), dp(6), dp(7));
                String sub = position < subtitles.size()
                        ? subtitles.get(position) : "";
                boolean online = sub.startsWith("online");
                row.addView(circleIcon(online ? "⌖" : "◎",
                        online ? "#00838F" : "#43A047", 38));
                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                texts.addView(text(results.get(position).name, 16, C_TEXT,
                        false));
                if (!sub.isEmpty()) {
                    texts.addView(text(sub, 12.5f, C_GREY, false));
                }
                row.addView(texts);
                // Hvězdička oblíbeného cíle (kromě „Moje poloha“).
                final Place place = results.get(position);
                boolean myLocation = isStart && position == 0;
                if (!myLocation) {
                    if (place.source == null || place.source.isEmpty()) {
                        place.source = sub;
                    }
                    boolean fav = isFavouritePlace(place);
                    TextView star = text(fav ? "★" : "☆", 24,
                            fav ? C_ORANGE : C_GREY, true);
                    star.setPadding(dp(12), dp(6), dp(6), dp(6));
                    star.setContentDescription(
                            "Uložit jako oblíbený cíl");
                    star.setOnClickListener(v -> {
                        boolean now = toggleFavouritePlace(place);
                        star.setText(now ? "★" : "☆");
                        star.setTextColor(now ? C_ORANGE : C_GREY);
                    });
                    row.addView(star);
                }
                return row;
            }
        };
        list.setAdapter(adapter);

        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            String query = field.getText().toString().trim();
            results.clear();
            subtitles.clear();
            if (isStart) {
                results.add(new Place("Moje poloha", 0, 0));
                subtitles.add("aktuální poloha telefonu");
            }
            if (query.isEmpty()) {
                for (Place p : favouriteDestinations()) {
                    results.add(p);
                    subtitles.add("oblíbený cíl");
                }
                if (!isStart) {
                    for (Place p : recentDestinations()) {
                        boolean dup = false;
                        for (Place r : results) {
                            if (samePlace(r, p)) { dup = true; break; }
                        }
                        if (!dup) {
                            results.add(p);
                            subtitles.add("poslední cíl");
                        }
                    }
                }
                if (results.size() <= (isStart ? 1 : 0)) {
                    for (String example : new String[]{"Praha", "Brno",
                            "Liberec", "Mladá Boleslav"}) {
                        List<Place> towns = searchTowns(example);
                        if (!towns.isEmpty()) {
                            results.add(towns.get(0));
                            subtitles.add("obec");
                        }
                    }
                }
            } else {
                for (Place town : searchTowns(query)) {
                    results.add(town);
                    subtitles.add("obec");
                }
                if (stationsLoaded) {
                    List<Station> found = searchStations(query, false);
                    sortByDistanceOrName(found);
                    for (int i = 0; i < Math.min(10, found.size()); i++) {
                        Station st = found.get(i);
                        results.add(new Place(st.name, st.lat, st.lon));
                        subtitles.add("stanice · " + st.address);
                    }
                }
                List<Place> online = nominatimCache.get(normalize(query));
                if (online != null) {
                    for (Place p : online) {
                        results.add(p);
                        subtitles.add("online · OpenStreetMap");
                    }
                }
            }
            adapter.clear();
            for (Place p : results) adapter.add(p.name);
            adapter.notifyDataSetChanged();
        };
        rebuild[0].run();

        final Runnable[] pendingOnline = new Runnable[1];
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a,
                    int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a,
                    int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                rebuild[0].run();
                if (pendingOnline[0] != null) {
                    handler.removeCallbacks(pendingOnline[0]);
                }
                final String query = s.toString().trim();
                if (query.length() < 3
                        || nominatimCache.containsKey(normalize(query))) {
                    return;
                }
                // Debounce: Nominatim se ptáme až po pauze v psaní.
                pendingOnline[0] = () -> nominatimSearch(query, places -> {
                    nominatimCache.put(normalize(query), places);
                    if (dialog.isShowing()
                            && field.getText().toString().trim()
                                    .equals(query)) {
                        rebuild[0].run();
                    }
                });
                handler.postDelayed(pendingOnline[0], 700);
            }
        });

        list.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= results.size()) return;
            Place chosen = results.get(position);
            dialog.dismiss();
            if (isStart) {
                routeStart = "Moje poloha".equals(chosen.name)
                        && position == 0 ? null : chosen;
            } else {
                routeDest = chosen;
                saveRecentDestination(chosen);
            }
            updateRoutePanel();
            if (routeDest != null) startRouteSearch();
        });
        dialog.show();
        styleDialog(dialog);
        field.requestFocus();
    }

    private interface PlacesCallback {
        void onPlaces(List<Place> places);
    }

    /** Online geokódování přes Nominatim (jen ČR, s atribucí v UI). */
    private void nominatimSearch(String query, PlacesCallback callback) {
        new Thread(() -> {
            List<Place> out = new ArrayList<>();
            try {
                String url = "https://nominatim.openstreetmap.org/search?q="
                        + URLEncoder.encode(query, "UTF-8")
                        + "&format=jsonv2&limit=5&countrycodes=cz"
                        + "&accept-language=cs";
                String body = httpGet(url);
                JSONArray arr = new JSONArray(body);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String name = o.optString("display_name");
                    if (name.length() > 60) {
                        name = name.substring(0, 60).trim() + "…";
                    }
                    out.add(new Place(name,
                            o.optDouble("lat"), o.optDouble("lon")));
                }
            } catch (Exception ignored) {
                // Offline / chyba sítě: zůstanou jen offline výsledky.
            }
            final List<Place> result = out;
            runOnUiThread(() -> callback.onPlaces(result));
        }).start();
    }

    private String httpGet(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(url).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("User-Agent",
                "CenyUPumpy/0.9.0 (Android test app; route prices)");
        conn.setRequestProperty("Accept", "application/json");
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[16384];
            int n;
            while ((n = reader.read(buf)) > 0) sb.append(buf, 0, n);
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }


    // ---------------------------------- výběr místa trasy z mapy (v0.8.2)

    private static String fallbackPointName(double lat, double lon) {
        return String.format(Locale.US, "Bod na mapě %.3f, %.3f", lat, lon);
    }

    /** Celoobrazovková mapa pro výběr startu/cíle trasy: špendlík
     *  uprostřed, posun/přiblížení, klepnutí přesune bod, klepnutí
     *  na odznak stanice vybere stanici. Dole název bodu (online
     *  reverzní geokódování Nominatim, offline souřadnice),
     *  hvězdička pro oblíbené cíle a potvrzení. */
    private void showMapPicker(final boolean isStart) {
        mapPickerOpen = true;
        mapPickerIsStart = isStart;
        mapPickerPendingRecenter = false;
        pickerStation = null;
        Place chosen = isStart ? routeStart : routeDest;
        double centerLat;
        double centerLon;
        double zoom;
        if (chosen != null) {
            centerLat = chosen.lat;
            centerLon = chosen.lon;
            zoom = 14;
            pickerName = chosen.name;
            pickerSource = chosen.source == null || chosen.source.isEmpty()
                    ? "bod na mapě" : chosen.source;
        } else if (currentLocation != null) {
            centerLat = currentLocation.getLatitude();
            centerLon = currentLocation.getLongitude();
            zoom = 14;
            pickerName = fallbackPointName(centerLat, centerLon);
            pickerSource = "bod na mapě";
        } else {
            Place other = isStart ? routeDest : routeStart;
            if (other != null) {
                centerLat = other.lat;
                centerLon = other.lon;
                zoom = 12;
            } else {
                centerLat = 49.8;
                centerLon = 15.5;
                zoom = 7;
            }
            pickerName = fallbackPointName(centerLat, centerLon);
            pickerSource = "bod na mapě";
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);

        root.addView(topBar(isStart ? "Vybrat start z mapy"
                : "Vybrat cíl z mapy", 18, v -> closeMapPicker(), null));

        FrameLayout mapWrap = new FrameLayout(this);
        mapWrap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        pickerMapView = new PlacePickerMapView(centerLat, centerLon, zoom);
        mapWrap.addView(pickerMapView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        TextView hint = text("Posuň mapu nebo klepni – oranžový špendlík "
                + "je vybraný bod. Klepnutím na odznak vybereš stanici.",
                12, C_TEXT, true);
        hint.setPadding(dp(10), dp(6), dp(10), dp(6));
        hint.setBackground(rounded(0xCC1F1F1F, 14));
        FrameLayout.LayoutParams hintLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.TOP);
        hintLp.leftMargin = dp(10);
        hintLp.topMargin = dp(10);
        hintLp.rightMargin = dp(64);
        hint.setLayoutParams(hintLp);
        mapWrap.addView(hint);
        LinearLayout zoomCol = new LinearLayout(this);
        zoomCol.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams zlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL);
        zlp.rightMargin = dp(8);
        zoomCol.setLayoutParams(zlp);
        zoomCol.addView(mapButton("◎", v -> pickerLocate()));
        zoomCol.addView(mapButton("+", v -> pickerMapView.zoomBy(1)));
        zoomCol.addView(mapButton("−", v -> pickerMapView.zoomBy(-1)));
        mapWrap.addView(zoomCol);
        root.addView(mapWrap);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(C_HEADER);
        bottom.setPadding(dp(14), dp(10), dp(14), dp(12));
        pickerNameView = text(pickerName, 17, C_TEXT, true);
        pickerNameView.setSingleLine(true);
        pickerNameView.setEllipsize(TextUtils.TruncateAt.END);
        bottom.addView(pickerNameView);
        pickerCoordView = text("", 12.5f, C_GREY, false);
        pickerCoordView.setSingleLine(true);
        pickerCoordView.setEllipsize(TextUtils.TruncateAt.END);
        bottom.addView(pickerCoordView);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        buttons.setPadding(0, dp(6), 0, 0);
        pickerStarView = text("☆", 28, C_GREY, true);
        pickerStarView.setPadding(dp(6), dp(4), dp(12), dp(4));
        pickerStarView.setContentDescription(
                "Uložit bod jako oblíbený cíl");
        pickerStarView.setOnClickListener(v -> savePickerFavourite());
        buttons.addView(pickerStarView);
        Button confirm = actionButton("Použít tento bod", 0xFF2E7D32);
        confirm.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        confirm.setOnClickListener(v -> confirmPickerPoint());
        buttons.addView(confirm);
        Button cancel = actionButton("Zrušit", C_FIELD);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0.55f);
        clp.leftMargin = dp(8);
        cancel.setLayoutParams(clp);
        cancel.setOnClickListener(v -> closeMapPicker());
        buttons.addView(cancel);
        bottom.addView(buttons);
        root.addView(bottom);

        setContentView(root);
        updatePickerBottom();
        if (chosen == null && zoom >= 9) schedulePickerReverse();
    }

    private void closeMapPicker() {
        mapPickerOpen = false;
        mapPickerPendingRecenter = false;
        pickerReverseSeq++;
        if (pickerReverseRunnable != null) {
            handler.removeCallbacks(pickerReverseRunnable);
            pickerReverseRunnable = null;
        }
        pickerMapView = null;
        pickerNameView = null;
        pickerCoordView = null;
        pickerStarView = null;
        setContentView(mainRoot);
        updateRoutePanel();
        refreshList();
    }

    private void pickerLocate() {
        if (currentLocation != null && pickerMapView != null) {
            pickerMapView.setCenter(currentLocation.getLatitude(),
                    currentLocation.getLongitude(),
                    Math.max(pickerMapView.zoom, 14));
            pickerPointChanged();
        } else {
            mapPickerPendingRecenter = true;
            toast("Zjišťuji polohu…");
            requestLocation();
        }
    }

    /** Bod se změnil posunem/klepnutím/lokalizací (ne výběrem stanice). */
    private void pickerPointChanged() {
        if (!mapPickerOpen || pickerMapView == null) return;
        // Samotné přiblížení na vybrané stanici její název neruší.
        if (pickerStation != null
                && Math.abs(pickerMapView.centerLat - pickerStation.lat)
                        < 0.0005
                && Math.abs(pickerMapView.centerLon - pickerStation.lon)
                        < 0.0005) {
            updatePickerBottom();
            return;
        }
        pickerStation = null;
        pickerName = fallbackPointName(pickerMapView.centerLat,
                pickerMapView.centerLon);
        pickerSource = "bod na mapě";
        updatePickerBottom();
        schedulePickerReverse();
    }

    private void selectPickerStation(Station st) {
        pickerStation = st;
        pickerReverseSeq++;
        if (pickerReverseRunnable != null) {
            handler.removeCallbacks(pickerReverseRunnable);
            pickerReverseRunnable = null;
        }
        pickerName = st.name.isEmpty() ? "Čerpací stanice" : st.name;
        pickerSource = "stanice";
        if (pickerMapView != null) {
            pickerMapView.setCenter(st.lat, st.lon,
                    Math.max(pickerMapView.zoom, 14));
        }
        updatePickerBottom();
    }

    private void updatePickerBottom() {
        if (pickerMapView == null || pickerNameView == null) return;
        pickerNameView.setText(pickerName);
        pickerCoordView.setText(String.format(CS, "%.5f, %.5f · %s",
                pickerMapView.centerLat, pickerMapView.centerLon,
                pickerSource));
        Place center = new Place(pickerName, pickerMapView.centerLat,
                pickerMapView.centerLon);
        boolean fav = isFavouritePlace(center);
        pickerStarView.setText(fav ? "★" : "☆");
        pickerStarView.setTextColor(fav ? C_ORANGE : C_GREY);
    }

    /** Reverzní geokódování středu mapy přes Nominatim, s debounce
     *  a cache; offline zůstane název se souřadnicemi. */
    private void schedulePickerReverse() {
        if (pickerMapView == null || pickerMapView.zoom < 9) return;
        final double lat = pickerMapView.centerLat;
        final double lon = pickerMapView.centerLon;
        String key = String.format(Locale.US, "%.4f,%.4f", lat, lon);
        String cached = reverseGeocodeCache.get(key);
        if (cached != null) {
            pickerName = cached;
            pickerSource = "online · OpenStreetMap";
            updatePickerBottom();
            return;
        }
        if (pickerReverseRunnable != null) {
            handler.removeCallbacks(pickerReverseRunnable);
        }
        final int seq = ++pickerReverseSeq;
        pickerReverseRunnable = () -> new Thread(() -> {
            String name = null;
            try {
                String url = String.format(Locale.US,
                        "https://nominatim.openstreetmap.org/reverse"
                                + "?format=jsonv2&lat=%.6f&lon=%.6f"
                                + "&zoom=16&addressdetails=1"
                                + "&accept-language=cs", lat, lon);
                name = parseReverseName(new JSONObject(httpGet(url)));
            } catch (Exception ignored) {
                // Offline / chyba sítě: zůstane bod se souřadnicemi.
            }
            final String result = name;
            runOnUiThread(() -> {
                if (result == null || result.isEmpty()) return;
                reverseGeocodeCache.put(key, result);
                if (!mapPickerOpen || seq != pickerReverseSeq
                        || pickerMapView == null || pickerStation != null) {
                    return;
                }
                if (Math.abs(pickerMapView.centerLat - lat) > 0.001
                        || Math.abs(pickerMapView.centerLon - lon) > 0.001) {
                    return;
                }
                pickerName = result;
                pickerSource = "online · OpenStreetMap";
                updatePickerBottom();
            });
        }).start();
        handler.postDelayed(pickerReverseRunnable, 700);
    }

    /** Krátký název z odpovědi Nominatim reverse (ulice + obec). */
    private static String parseReverseName(JSONObject root) {
        JSONObject addr = root.optJSONObject("address");
        if (addr != null) {
            String road = addr.optString("road");
            if (road.isEmpty()) road = addr.optString("pedestrian");
            if (road.isEmpty()) road = addr.optString("path");
            String house = addr.optString("house_number");
            String city = addr.optString("city");
            if (city.isEmpty()) city = addr.optString("town");
            if (city.isEmpty()) city = addr.optString("village");
            if (city.isEmpty()) city = addr.optString("municipality");
            String suburb = addr.optString("suburb");
            StringBuilder sb = new StringBuilder();
            if (!road.isEmpty()) {
                sb.append(road);
                if (!house.isEmpty()) sb.append(' ').append(house);
            } else if (!suburb.isEmpty()) {
                sb.append(suburb);
            }
            if (!city.isEmpty() && !city.equals(sb.toString())) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(city);
            }
            if (sb.length() > 0) return sb.toString();
        }
        String display = root.optString("display_name");
        if (display.length() > 60) {
            display = display.substring(0, 60).trim() + "…";
        }
        return display;
    }

    private void confirmPickerPoint() {
        if (pickerMapView == null) return;
        Place place = new Place(pickerName, pickerMapView.centerLat,
                pickerMapView.centerLon);
        place.source = pickerSource;
        boolean isStart = mapPickerIsStart;
        closeMapPicker();
        if (isStart) {
            routeStart = place;
        } else {
            routeDest = place;
            saveRecentDestination(place);
        }
        updateRoutePanel();
        if (routeDest != null) startRouteSearch();
    }

    /** Hvězdička v pickeru: uloží bod jako oblíbený cíl s názvem,
     *  který jde upravit (stejné místo se jen přejmenuje). */
    private void savePickerFavourite() {
        if (pickerMapView == null) return;
        final double lat = pickerMapView.centerLat;
        final double lon = pickerMapView.centerLon;
        final String source = pickerSource;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(8));
        box.addView(text("Oblíbený cíl", 18, C_TEXT, true));
        EditText nameField = darkField("Název cíle", false);
        nameField.setText(pickerName);
        nameField.setSelection(nameField.getText().length());
        box.addView(nameField);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(box)
                .setPositiveButton("Uložit", (d, w) -> {
                    String name = nameField.getText().toString().trim();
                    if (name.isEmpty()) {
                        toast("Název cíle nesmí být prázdný.");
                        return;
                    }
                    Place place = new Place(name, lat, lon);
                    place.source = source;
                    List<Place> places = favouriteDestinations();
                    boolean replaced = false;
                    for (Place p : places) {
                        if (samePlace(p, place)) {
                            p.name = name;
                            p.source = source;
                            replaced = true;
                        }
                    }
                    if (!replaced) places.add(place);
                    saveFavouriteDestinations(places);
                    pickerName = name;
                    toast("Přidáno do oblíbených cílů: " + name);
                    updatePickerBottom();
                    updateRoutePanel();
                })
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    /**
     * Mapa výběru bodu trasy: stejné dlaždice/cache jako mapa stanic,
     * odznaky stanic pro orientaci (shluky při oddálení), oranžový
     * špendlík uprostřed. Posun prstem, přiblížení dvěma prsty nebo
     * tlačítky, klepnutí přesune bod, klepnutí na odznak vybere
     * stanici, klepnutí na shluk přiblíží.
     */
    private class PlacePickerMapView extends View {
        double centerLat;
        double centerLon;
        double zoom;
        private final List<MapPin> pins = new ArrayList<>();
        private String pinsKey = "";
        private final ScaleGestureDetector scaler;
        private float lastX;
        private float lastY;
        private float downX;
        private float downY;
        private long downTime;
        private boolean scaling = false;
        private boolean panned = false;

        PlacePickerMapView(double lat, double lon, double zoom) {
            super(MainActivity.this);
            centerLat = lat;
            centerLon = lon;
            this.zoom = clampZoom(zoom);
            setBackgroundColor(C_BANNER);
            scaler = new ScaleGestureDetector(MainActivity.this,
                    new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        @Override
                        public boolean onScaleBegin(ScaleGestureDetector d) {
                            scaling = true;
                            return true;
                        }

                        @Override
                        public boolean onScale(ScaleGestureDetector d) {
                            double oldZoom = PlacePickerMapView.this.zoom;
                            PlacePickerMapView.this.zoom = clampZoom(oldZoom
                                    + Math.log(d.getScaleFactor())
                                            / Math.log(2.0));
                            double ratio = Math.pow(2.0,
                                    PlacePickerMapView.this.zoom - oldZoom);
                            double cx = MapIndex.lonToX(centerLon, oldZoom);
                            double cy = MapIndex.latToY(centerLat, oldZoom);
                            double ox = d.getFocusX() - getWidth() / 2.0;
                            double oy = d.getFocusY() - getHeight() / 2.0;
                            double ncx = (cx + ox) * ratio - ox;
                            double ncy = (cy + oy) * ratio - oy;
                            centerLon = MapIndex.xToLon(ncx,
                                    PlacePickerMapView.this.zoom);
                            centerLat = MapIndex.yToLat(ncy,
                                    PlacePickerMapView.this.zoom);
                            invalidate();
                            return true;
                        }

                        @Override
                        public void onScaleEnd(ScaleGestureDetector d) {
                            scaling = false;
                            pickerPointChanged();
                            invalidate();
                        }
                    });
        }

        private double clampZoom(double z) {
            return Math.max(6, Math.min(18, z));
        }

        void setCenter(double lat, double lon, double newZoom) {
            centerLat = lat;
            centerLon = lon;
            zoom = clampZoom(newZoom);
            invalidate();
        }

        void zoomBy(int delta) {
            zoom = clampZoom(Math.round(zoom) + delta);
            invalidate();
            pickerPointChanged();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            scaler.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = downX = event.getX();
                    lastY = downY = event.getY();
                    downTime = System.currentTimeMillis();
                    panned = false;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    scaling = true;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (scaling || event.getPointerCount() > 1) return true;
                    double dx = event.getX() - lastX;
                    double dy = event.getY() - lastY;
                    lastX = event.getX();
                    lastY = event.getY();
                    if (Math.abs(event.getX() - downX) > dp(8)
                            || Math.abs(event.getY() - downY) > dp(8)) {
                        panned = true;
                    }
                    double cx = MapIndex.lonToX(centerLon, zoom) - dx;
                    double cy = MapIndex.latToY(centerLat, zoom) - dy;
                    centerLon = MapIndex.xToLon(cx, zoom);
                    centerLat = MapIndex.yToLat(cy, zoom);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP: {
                    getParent().requestDisallowInterceptTouchEvent(false);
                    float moved = Math.max(Math.abs(event.getX() - downX),
                            Math.abs(event.getY() - downY));
                    if (!scaling && moved < dp(12)
                            && System.currentTimeMillis() - downTime < 400) {
                        onTap(event.getX(), event.getY());
                    } else if (panned && !scaling) {
                        pickerPointChanged();
                    }
                    scaling = false;
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    scaling = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        private void onTap(float x, float y) {
            MapPin best = null;
            double bestDist = dp(34);
            for (MapPin pin : pins) {
                double d = Math.hypot(pin.x - x, pin.y - y);
                if (d < bestDist) {
                    bestDist = d;
                    best = pin;
                }
            }
            if (best != null && best.station != null) {
                selectPickerStation(best.station);
                return;
            }
            if (best != null) {
                setCenter(best.lat, best.lon,
                        Math.floor(zoom) + 2);
                pickerPointChanged();
                return;
            }
            // Klepnutí jinam přesune vybraný bod tam.
            double left = MapIndex.lonToX(centerLon, zoom) - getWidth() / 2.0;
            double top = MapIndex.latToY(centerLat, zoom) - getHeight() / 2.0;
            centerLon = MapIndex.xToLon(left + x, zoom);
            centerLat = MapIndex.yToLat(top + y, zoom);
            invalidate();
            pickerPointChanged();
        }

        private void recomputePins(int w, int h) {
            String key = Math.round(centerLat * 20000) + ":"
                    + Math.round(centerLon * 20000) + ":"
                    + Math.round(zoom * 4) + ":" + w + "x" + h + ":"
                    + (stationsLoaded ? 1 : 0);
            if (key.equals(pinsKey)) {
                positionPins(w, h);
                return;
            }
            pinsKey = key;
            pins.clear();
            MapIndex index = mapIndex();
            if (index == null || w == 0 || h == 0) return;
            double[] box = MapIndex.viewport(centerLat, centerLon,
                    zoom, w, h, dp(60));
            List<Integer> candidates = index.query(box[0], box[1],
                    box[2], box[3]);
            double[] xs = new double[candidates.size()];
            double[] ys = new double[candidates.size()];
            double left = MapIndex.lonToX(centerLon, zoom) - w / 2.0;
            double top = MapIndex.latToY(centerLat, zoom) - h / 2.0;
            for (int k = 0; k < candidates.size(); k++) {
                Station st = allStations.get(candidates.get(k));
                xs[k] = MapIndex.lonToX(st.lon, zoom) - left;
                ys[k] = MapIndex.latToY(st.lat, zoom) - top;
            }
            List<MapIndex.Cluster> clusters;
            if (candidates.size() > 140 || zoom < 11) {
                double cell = zoom < 11 ? dp(64) : dp(52);
                clusters = index.cluster(candidates, xs, ys, cell);
                while (clusters.size() > 220 && cell < dp(220)) {
                    cell *= 1.5;
                    clusters = index.cluster(candidates, xs, ys, cell);
                }
            } else {
                clusters = new ArrayList<>();
                for (int i : candidates) {
                    MapIndex.Cluster c = new MapIndex.Cluster();
                    c.members.add(i);
                    c.lat = allStations.get(i).lat;
                    c.lon = allStations.get(i).lon;
                    clusters.add(c);
                }
            }
            for (MapIndex.Cluster c : clusters) {
                MapPin pin = new MapPin();
                pin.count = c.members.size();
                pin.lat = c.lat;
                pin.lon = c.lon;
                if (c.members.size() == 1) {
                    pin.station = allStations.get(c.members.get(0));
                }
                pins.add(pin);
            }
            positionPins(w, h);
        }

        private void positionPins(int w, int h) {
            double left = MapIndex.lonToX(centerLon, zoom) - w / 2.0;
            double top = MapIndex.latToY(centerLat, zoom) - h / 2.0;
            for (MapPin pin : pins) {
                pin.x = (float) (MapIndex.lonToX(pin.lon, zoom) - left);
                pin.y = (float) (MapIndex.latToY(pin.lat, zoom) - top);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w == 0 || h == 0) return;
            recomputePins(w, h);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            double left = MapIndex.lonToX(centerLon, zoom) - w / 2.0;
            double top = MapIndex.latToY(centerLat, zoom) - h / 2.0;

            int tileZoom = (int) Math.floor(zoom);
            double scale = Math.pow(2.0, zoom - tileZoom);
            double tilePx = 256.0 * scale;
            double tLeft = MapIndex.lonToX(centerLon, tileZoom)
                    - w / 2.0 / scale;
            double tTop = MapIndex.latToY(centerLat, tileZoom)
                    - h / 2.0 / scale;
            int maxTile = (1 << tileZoom) - 1;
            int x0 = (int) Math.floor(tLeft / 256.0);
            int x1 = (int) Math.floor((tLeft + w / scale) / 256.0);
            int y0 = (int) Math.floor(tTop / 256.0);
            int y1 = (int) Math.floor((tTop + h / scale) / 256.0);
            boolean drewTile = false;
            for (int tx = x0; tx <= x1; tx++) {
                for (int ty = y0; ty <= y1; ty++) {
                    if (ty < 0 || ty > maxTile) continue;
                    int wrappedX = ((tx % (maxTile + 1)) + maxTile + 1)
                            % (maxTile + 1);
                    String key = tileZoom + "/" + wrappedX + "/" + ty;
                    Bitmap bmp;
                    synchronized (tileCache) {
                        bmp = tileCache.get(key);
                    }
                    float dx = (float) ((tx * 256.0 - tLeft) * scale);
                    float dy = (float) ((ty * 256.0 - tTop) * scale);
                    if (bmp != null) {
                        canvas.drawBitmap(bmp, null,
                                new Rect((int) dx, (int) dy,
                                        (int) (dx + tilePx) + 1,
                                        (int) (dy + tilePx) + 1), paint);
                        drewTile = true;
                    } else {
                        requestTileShared(this, tileZoom, wrappedX, ty);
                    }
                }
            }
            if (!drewTile) {
                paint.setColor(C_GREY);
                paint.setTextSize(dp(15));
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("Mapa se načítá… (bez internetu se dlaždice "
                        + "nezobrazí)", w / 2f, h / 2f - dp(28), paint);
                canvas.drawText(String.format(Locale.US, "%.5f, %.5f",
                        centerLat, centerLon),
                        w / 2f, h / 2f - dp(4), paint);
            }

            for (MapPin pin : pins) {
                if (pin.x < -dp(70) || pin.x > w + dp(70)
                        || pin.y < -dp(70) || pin.y > h + dp(70)) continue;
                if (pin.station == null) {
                    drawPickerCluster(canvas, paint, pin);
                } else {
                    drawPickerBadge(canvas, paint, pin);
                }
            }

            if (currentLocation != null) {
                float mx = (float) (MapIndex.lonToX(
                        currentLocation.getLongitude(), zoom) - left);
                float my = (float) (MapIndex.latToY(
                        currentLocation.getLatitude(), zoom) - top);
                if (mx >= -20 && mx <= w + 20 && my >= -20 && my <= h + 20) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFFFFFFFF);
                    canvas.drawCircle(mx, my, dp(9), paint);
                    paint.setColor(0xFF1E88E5);
                    canvas.drawCircle(mx, my, dp(7), paint);
                }
            }

            // Oranžový špendlík uprostřed = vybraný bod.
            float cx = w / 2f;
            float cy = h / 2f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x66000000);
            canvas.drawOval(new RectF(cx - dp(10), cy - dp(3),
                    cx + dp(10), cy + dp(3)), paint);
            Path pinPath = new Path();
            pinPath.moveTo(cx - dp(13), cy - dp(30));
            pinPath.lineTo(cx + dp(13), cy - dp(30));
            pinPath.lineTo(cx, cy);
            pinPath.close();
            paint.setColor(0xFFFFFFFF);
            canvas.drawPath(pinPath, paint);
            canvas.drawCircle(cx, cy - dp(34), dp(17), paint);
            paint.setColor(C_ORANGE);
            Path pinInner = new Path();
            pinInner.moveTo(cx - dp(10), cy - dp(30));
            pinInner.lineTo(cx + dp(10), cy - dp(30));
            pinInner.lineTo(cx, cy - dp(3));
            pinInner.close();
            canvas.drawPath(pinInner, paint);
            canvas.drawCircle(cx, cy - dp(34), dp(14), paint);
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(cx, cy - dp(34), dp(6), paint);

            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(dp(10));
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(0xCC000000);
            String attrib = "Powered by Geoapify | © OpenStreetMap contributors";
            float tw = paint.measureText(attrib);
            canvas.drawRect(0, h - dp(16), tw + dp(8), h, paint);
            paint.setColor(0xFFFFFFFF);
            canvas.drawText(attrib, dp(4), h - dp(5), paint);
        }

        private void drawPickerCluster(Canvas canvas, Paint paint,
                                       MapPin pin) {
            float r = pin.count >= 100 ? dp(24)
                    : pin.count >= 10 ? dp(21) : dp(18);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(pin.x, pin.y, r + dp(2), paint);
            paint.setColor(C_TOP);
            canvas.drawCircle(pin.x, pin.y, r, paint);
            paint.setColor(C_TEXT);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(dp(14));
            paint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = paint.getFontMetrics();
            canvas.drawText(String.valueOf(pin.count), pin.x,
                    pin.y - (fm.ascent + fm.descent) / 2, paint);
        }

        private void drawPickerBadge(Canvas canvas, Paint paint,
                                     MapPin pin) {
            Station st = pin.station;
            String[] badge = badgeForStation(st);
            boolean selected = pickerStation != null
                    && st.id.equals(pickerStation.id);
            float bw = dp(48);
            float bh = dp(30);
            RectF bubble = new RectF(pin.x - bw / 2, pin.y - bh - dp(10),
                    pin.x + bw / 2, pin.y - dp(10));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            canvas.drawRoundRect(bubble, dp(6), dp(6), paint);
            Path tri = new Path();
            tri.moveTo(pin.x - dp(7), pin.y - dp(11));
            tri.lineTo(pin.x + dp(7), pin.y - dp(11));
            tri.lineTo(pin.x, pin.y);
            tri.close();
            canvas.drawPath(tri, paint);
            paint.setColor(Color.parseColor(badge[1]));
            RectF inner = new RectF(bubble.left + dp(3), bubble.top + dp(3),
                    bubble.right - dp(3), bubble.bottom - dp(3));
            canvas.drawRoundRect(inner, dp(4), dp(4), paint);
            if (badge.length > 3) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                paint.setColor(Color.parseColor(badge[3]));
                canvas.drawRoundRect(inner, dp(4), dp(4), paint);
                paint.setStyle(Paint.Style.FILL);
            }
            paint.setColor(Color.parseColor(badge[2]));
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            float textSize = dp(11);
            paint.setTextSize(textSize);
            float labelW = paint.measureText(badge[0]);
            if (labelW > inner.width() - dp(4) && labelW > 0) {
                paint.setTextSize(Math.max(dp(7),
                        textSize * (inner.width() - dp(4)) / labelW));
            }
            paint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = paint.getFontMetrics();
            canvas.drawText(badge[0], pin.x,
                    inner.centerY() - (fm.ascent + fm.descent) / 2, paint);
            if (selected) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(3));
                paint.setColor(0xFF1E88E5);
                RectF ring = new RectF(bubble.left - dp(2),
                        bubble.top - dp(2), bubble.right + dp(2),
                        bubble.bottom + dp(2));
                canvas.drawRoundRect(ring, dp(7), dp(7), paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
    }

    // ------------------------------------------------- hledání trasy

    private void startRouteSearch() {
        if (routeDest == null) {
            routeStatus = "Nejdřív vyber cíl trasy, třeba Praha.";
            updateRoutePanel();
            placePicker(false);
            return;
        }
        final Place start;
        if (routeStart != null) {
            start = routeStart;
        } else if (currentLocation != null) {
            start = new Place("Moje poloha", currentLocation.getLatitude(),
                    currentLocation.getLongitude());
        } else {
            routePendingLocation = true;
            routeStatus = "Zjišťuji tvoji polohu pro start trasy…";
            updateRoutePanel();
            requestLocation();
            return;
        }
        if (!stationsLoaded) {
            routeStatus = "Načítám offline databázi stanic…";
            updateRoutePanel();
            return;
        }
        routeLoading = true;
        routeStatus = "Hledám trasu " + start.name + " → "
                + routeDest.name + "…";
        updateRoutePanel();
        final Place dest = routeDest;
        new Thread(() -> {
            try {
                String url = String.format(Locale.ROOT,
                        "https://router.project-osrm.org/route/v1/driving/"
                                + "%.6f,%.6f;%.6f,%.6f"
                                + "?overview=full&geometries=geojson",
                        start.lon, start.lat, dest.lon, dest.lat);
                JSONObject root = new JSONObject(httpGet(url));
                if (!"Ok".equals(root.optString("code"))
                        || root.optJSONArray("routes") == null
                        || root.getJSONArray("routes").length() == 0) {
                    throw new IOException("no route");
                }
                JSONObject route = root.getJSONArray("routes")
                        .getJSONObject(0);
                double distance = route.optDouble("distance");
                double duration = route.optDouble("duration");
                JSONArray coords = route.getJSONObject("geometry")
                        .getJSONArray("coordinates");
                List<RoutePlanner.Pt> points = new ArrayList<>(coords.length());
                for (int i = 0; i < coords.length(); i++) {
                    JSONArray c = coords.getJSONArray(i);
                    points.add(new RoutePlanner.Pt(
                            c.getDouble(1), c.getDouble(0)));
                }
                // Zjednodušení na ~25 m: koridor i km na trase zůstanou
                // přesné na desítky metrů a výpočet je rychlý.
                List<RoutePlanner.Pt> simplified =
                        RoutePlanner.simplify(points, 25);
                runOnUiThread(() -> {
                    routeLoading = false;
                    routePolyline = simplified;
                    routeDistanceM = distance;
                    routeDurationS = duration;
                    routeComputedCorridorKm = -1;
                    routeSummary = start.name + " → " + dest.name + " · "
                            + String.format(CS, "%.0f km", distance / 1000.0)
                            + " · " + formatDuration(duration);
                    computeRouteCorridor();
                    saveRouteCache(start, dest);
                    refreshList();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    routeLoading = false;
                    routeStatus = "Trasu se nepodařilo najít. Zkontroluj "
                            + "připojení k internetu a zkus to znovu; "
                            + "stanice v okolí a hledání fungují i offline.";
                    updateRoutePanel();
                    refreshList();
                });
            }
        }).start();
    }

    private static String formatDuration(double seconds) {
        long min = Math.round(seconds / 60.0);
        if (min < 60) return min + " min";
        return (min / 60) + " h " + String.format(CS, "%02d", min % 60)
                + " min";
    }

    /** Stanice v koridoru aktuální trasy podle nastavené šířky. */
    private void computeRouteCorridor() {
        routeStations.clear();
        routeHits.clear();
        routeComputedCorridorKm = setCorridorKm;
        if (routePolyline == null || routePolyline.size() < 2) return;
        RoutePlanner.Corridor corridor = new RoutePlanner.Corridor(
                routePolyline, setCorridorKm * 1000.0);
        for (Station st : allStations) {
            RoutePlanner.Hit hit = corridor.query(st.lat, st.lon);
            if (hit != null) {
                routeStations.add(st);
                routeHits.put(st.id, hit);
            }
        }
    }

    private void sortRouteStations(List<Station> list) {
        Collections.sort(list, (a, b) -> {
            RoutePlanner.Hit ha = routeHits.get(a.id);
            RoutePlanner.Hit hb = routeHits.get(b.id);
            double alongA = ha == null ? 0 : ha.alongM;
            double alongB = hb == null ? 0 : hb.alongM;
            if (routeSort == 1) {
                int c = Double.compare(alongA, alongB);
                return c != 0 ? c : a.name.compareToIgnoreCase(b.name);
            }
            if (routeSort == 2) {
                double detA = ha == null ? 0 : ha.detourM();
                double detB = hb == null ? 0 : hb.detourM();
                int c = Double.compare(detA, detB);
                return c != 0 ? c : Double.compare(alongA, alongB);
            }
            // Podle ceny: s cenou primárního paliva první, od nejlevnější;
            // bez ceny podle kilometru na trase.
            LocalPrice pa = priceFor(a);
            LocalPrice pb = priceFor(b);
            if (pa == null && pb == null) {
                return Double.compare(alongA, alongB);
            }
            if (pa == null) return 1;
            if (pb == null) return -1;
            int c = Double.compare(pa.price, pb.price);
            return c != 0 ? c : Double.compare(alongA, alongB);
        });
    }

    /** Poslední trasa se ukládá, aby po návratu na záložku nezmizela. */
    private void saveRouteCache(Place start, Place dest) {
        try {
            JSONObject o = new JSONObject();
            o.put("startName", start.name);
            o.put("startLat", start.lat);
            o.put("startLon", start.lon);
            o.put("startIsMine", routeStart == null);
            o.put("destName", dest.name);
            o.put("destLat", dest.lat);
            o.put("destLon", dest.lon);
            o.put("distance", routeDistanceM);
            o.put("duration", routeDurationS);
            o.put("summary", routeSummary);
            JSONArray pts = new JSONArray();
            for (RoutePlanner.Pt p : routePolyline) {
                JSONArray pair = new JSONArray();
                pair.put(Math.round(p.lat * 1e5) / 1e5);
                pair.put(Math.round(p.lon * 1e5) / 1e5);
                pts.put(pair);
            }
            o.put("points", pts);
            try (FileOutputStream fos = new FileOutputStream(
                    new File(getCacheDir(), "route_cache.json"))) {
                fos.write(o.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
    }

    private void loadRouteCache() {
        if (routePolyline != null) return;
        try {
            File f = new File(getCacheDir(), "route_cache.json");
            if (!f.exists()) return;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(f),
                            StandardCharsets.UTF_8))) {
                char[] buf = new char[16384];
                int n;
                while ((n = reader.read(buf)) > 0) sb.append(buf, 0, n);
            }
            JSONObject o = new JSONObject(sb.toString());
            JSONArray pts = o.getJSONArray("points");
            List<RoutePlanner.Pt> points = new ArrayList<>(pts.length());
            for (int i = 0; i < pts.length(); i++) {
                JSONArray pair = pts.getJSONArray(i);
                points.add(new RoutePlanner.Pt(
                        pair.getDouble(0), pair.getDouble(1)));
            }
            if (points.size() < 2) return;
            routePolyline = points;
            routeDistanceM = o.optDouble("distance", -1);
            routeDurationS = o.optDouble("duration", -1);
            routeSummary = o.optString("summary", "");
            routeDest = new Place(o.optString("destName"),
                    o.optDouble("destLat"), o.optDouble("destLon"));
            routeStart = o.optBoolean("startIsMine", true) ? null
                    : new Place(o.optString("startName"),
                            o.optDouble("startLat"), o.optDouble("startLon"));
            routeComputedCorridorKm = -1;
        } catch (Exception ignored) {
            // Poškozená cache se prostě nepoužije.
        }
    }

    private void toggleSearch() {
        if (searchBar.getVisibility() == View.VISIBLE) {
            searchBar.setVisibility(View.GONE);
            searchField.setText("");
            searchMode = false;
            refreshList();
        } else {
            searchBar.setVisibility(View.VISIBLE);
            searchField.requestFocus();
        }
    }

    private void selectTab(int tab) {
        currentTab = tab;
        refreshList();
    }

    /**
     * Predictive back (targetSdk 36, Android 16): systém už
     * nevolá onBackPressed, ale registrovaný callback; manifest
     * má enableOnBackInvokedCallback=true. Na API 33+ se proto
     * stejná logika registruje jako OnBackInvokedCallback,
     * starší Android dál používá onBackPressed níže.
     */
    private void registerPredictiveBack() {
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher()
                    .registerOnBackInvokedCallback(
                            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                            this::handleBackPressed);
        }
    }

    /**
     * Edge-to-edge (targetSdk 35+, od 36 bez možnosti vypnutí):
     * na Androidu 15+ obsah kreslí pod systémové pruhy, takže
     * rodič obsahu dostane padding podle jejich insetů. Platí
     * pro všechny obrazovky (seznam/detail/nastavení/mapa)
     * i banner, protože setContentView mění jen dítě tohoto
     * rodiče. Na starším Androidu (Marek: 13) se nic nemění,
     * okno tam pruhy respektuje samo.
     */
    private void setupEdgeToEdgeInsets() {
        if (Build.VERSION.SDK_INT < 35) return;
        View content = findViewById(android.R.id.content);
        if (content == null) return;
        content.setBackgroundColor(C_BG);
        getWindow().setBackgroundDrawable(new ColorDrawable(C_BG));
        content.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        });
        content.requestApplyInsets();
        WindowInsetsController controller =
                getWindow().getInsetsController();
        if (controller != null) {
            int mask = WindowInsetsController
                    .APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController
                            .APPEARANCE_LIGHT_NAVIGATION_BARS;
            controller.setSystemBarsAppearance(
                    lightTheme ? mask : 0, mask);
        }
    }

    @Override
    public void onBackPressed() {
        handleBackPressed();
    }

    private void handleBackPressed() {
        if (introOpen) {
            if (introPermissionIndex > 0) {
                showIntroPermission(introPermissionIndex - 1);
            } else if (introPermissionIndex == 0) {
                showIntroGuide(2);
            } else if (introGuideIndex > 0) {
                showIntroGuide(introGuideIndex - 1);
            } else if (introGuideIndex == 0) {
                showIntro();
            } else {
                showIntroGuide(0);
            }
            return;
        }
        if (mapPickerOpen) {
            closeMapPicker();
            return;
        }
        if (detailStation != null) {
            requestCloseDetail();
            return;
        }
        if (mapOpen) {
            closeMap();
            return;
        }
        if (adminOpen) {
            closeAdminReports();
            return;
        }
        if (myReportsOpen) {
            closeMyReports();
            return;
        }
        if (settingsOpen) {
            closeSettings();
            return;
        }
        if (searchMode || searchBar.getVisibility() == View.VISIBLE) {
            toggleSearch();
            return;
        }
        finish();
    }

    /** Barevný kruh s krátkým symbolem – ikony menu a Nastavení
     *  ve stejném stylu jako služby/paliva (Marek 13. 12. 2026). */
    private TextView circleIcon(String symbol, String bgHex, int sizeDp) {
        TextView icon = text(symbol, symbol.length() > 2 ? 11 : 15,
                0xFFFFFFFF, true);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor(bgHex));
        icon.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                dp(sizeDp), dp(sizeDp));
        lp.rightMargin = dp(12);
        icon.setLayoutParams(lp);
        return icon;
    }

    /** Ikona podle názvu položky Nastavení/menu: [symbol, barva]. */
    private static String[] menuIcon(String title) {
        switch (title) {
            case "Nastavení": return new String[]{"⚙", "#3949AB"};
            case "Historie záznamů": return new String[]{"◷", "#00838F"};
            case "Sdílet / exportovat CSV": return new String[]{"CSV", "#2E7D32"};
            case "Zadat stanici ručně": return new String[]{"+", "#EF6C00"};
            case "O aplikaci a datech": return new String[]{"i", "#455A64"};
            case "Třídění": return new String[]{"⇅", "#5E35B1"};
            case "Typ paliva": return new String[]{"95", "#2E9E4F"};
            case "Povolit sekundární palivo": return new String[]{"2.", "#1B7A43"};
            case "Typ paliva (sekundární)": return new String[]{"98", "#1B7A43"};
            case "Okolí": return new String[]{"◎", "#0277BD"};
            case "Provozovatel": return new String[]{"PHM", "#C62828"};
            case "Pouze s certifikátem kvality": return new String[]{"✓", "#6A1B9A"};
            case "Pouze DFC": return new String[]{"DFC", "#4527A0"};
            case "Filtr cen": return new String[]{"Kč", "#2E7D32"};
            case "Jen otevřené stanice": return new String[]{"◷", "#43A047"};
            case "Pod názvem stanice zobrazovat": return new String[]{"☰", "#EF6C00"};
            case "Zobrazované služby": return new String[]{"✦", "#1565C0"};
            case "Motiv": return new String[]{"◐", "#5E35B1"};
            case "Šířka koridoru trasy": return new String[]{"↔", "#00897B"};
            case "Navigace": return new String[]{"➤", "#00838F"};
            case "Ikony na mapě": return new String[]{"⌖", "#0277BD"};
            case "Kontrola GPS při startu": return new String[]{"GPS", "#283593"};
            case "Aktualizace cen": return new String[]{"↻", "#00897B"};
            case "Komunitní ceny": return new String[]{"👥", "#2E7D32"};
            case "Upozornění na ověření ceny":
                return new String[]{"🔔", "#2E7D32"};
            case "Odeslání do komunity": return new String[]{"⇪", "#00897B"};
            case "Statistika cen paliv": return new String[]{"%", "#AD1457"};
            case "Jazyk": return new String[]{"CZ", "#455A64"};
            case "Změň cenu": return new String[]{"Kč", "#2E7D32"};
            case "Street View": return new String[]{"◎", "#0277BD"};
            case "Upravit stanici": return new String[]{"✎", "#EF6C00"};
            case "Nahlásit": return new String[]{"⚑", "#C62828"};
            case "Správa hlášení": return new String[]{"⚑", "#AD1457"};
            case "Moje hlášení": return new String[]{"Kč", "#00838F"};
            case "Podmínky používání": return new String[]{"§", "#455A64"};
            case "Zásady ochrany osobních údajů": return new String[]{"🔒", "#2E7D32"};
            case "Kontaktovat autora (podpora)": return new String[]{"✉", "#1565C0"};
            case "Smazat všechny moje údaje":
                return new String[]{"🗑", "#C62828"};
            case "Přidat do oblíbených": return new String[]{"★", "#F9A825"};
            case "Odebrat z oblíbených": return new String[]{"★", "#616161"};
            default: return new String[]{"•", "#455A64"};
        }
    }

    /** Verze aplikace z balíčku (nikdy natvrdo v textu). */
    private String appVersion() {
        try {
            String v = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
            return v == null ? "" : v;
        } catch (Exception e) {
            return "";
        }
    }

    private void showMenu() {
        // Podmínky a zásady jsou jen v O aplikaci a datech
        // (Marek 16. 12. 2026), v menu zůstává podpora.
        String[] items = {"Nastavení", "Zadat stanici ručně",
                "Moje hlášení", "Sdílet / exportovat CSV",
                "Historie záznamů",
                "Kontaktovat autora (podpora)",
                "O aplikaci a datech"};
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(8), dp(12), dp(8), dp(12));
        // Bez nadpisu a verze (Marek 13. 12. 2026); verze zůstává
        // v „O aplikaci a datech“.
        ScrollView menuScroll = new ScrollView(this);
        menuScroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(menuScroll).create();
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            String[] icon = menuIcon(items[i]);
            row.addView(circleIcon(icon[0], icon[1], 42));
            row.addView(text(items[i], 17, C_TEXT, false));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                if (which == 0) showSettings();
                else if (which == 1) showManualStationForm();
                else if (which == 2) showMyReports(false);
                else if (which == 3) exportCsv();
                else if (which == 4) showHistory();
                else if (which == 5) contactSupport();
                else showAbout();
            });
            box.addView(row);
        }
        dialog.show();
        styleDialog(dialog);
    }

    private Station manualStation() {
        Station st = new Station();
        st.id = "";
        st.source = "manual";
        st.name = "";
        st.brand = "";
        st.address = "";
        st.openingHours = "";
        st.fuels = "";
        st.lat = 0;
        st.lon = 0;
        st.distanceM = -1;
        return st;
    }

    private void showAbout() {
        // Verze je vlastní klikatelný řádek: 10 klepnutí odemkne
        // skrytou Správu hlášení v Nastavení (v0.10.19, přání
        // Marka). Po odemčení už klepat netřeba, příznak se
        // ukládá natrvalo.
        adminUnlockTaps = 0;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        TextView versionView = text("Ceny u pumpy " + appVersion()
                + " – testovací verze.", 16, C_TEXT, true);
        versionView.setPadding(0, dp(8), 0, dp(8));
        versionView.setOnClickListener(v -> onVersionTap());
        box.addView(versionView);
        box.addView(text("Offline databáze " + allStations.size() + " čerpacích stanic "
                        + "v ČR (stav 13. 12. 2026). Data © OpenStreetMap contributors "
                        + "(licence ODbL), adresy doplněné z RÚIAN/ČÚZK (CC BY 4.0) "
                        + "podle nejbližšího adresního místa, takže číslo popisné může "
                        + "výjimečně patřit sousednímu objektu. Paliva a služby "
                        + "stanic jsou z OpenStreetMap a ověřených údajů "
                        + "provozovatelů (EuroOil, KM-Prona, stav 13. 12. 2026); "
                        + "chybějící údaje jdou doplnit v detailu stanice.\n\n"
                        + "Odznaky značek jsou vlastní, žádná převzatá loga.\n\n"
                        + "Komunita (Nastavení, lze vypnout): uložená cena, "
                        + "úprava stanice i nově přidaná stanice se anonymně "
                        + "odešlou na server "
                        + "cenyupumpy.aplikacemarek.workers.dev – posílá se jen "
                        + "stanice a její údaje, palivo, cena, měna, čas "
                        + "a poloha hlášení pro kontrolu, že jsi do 300 m "
                        + "od stanice. Žádné jméno, e-mail ani fotka se "
                        + "neposílají. Zařízení má náhodný anonymní "
                        + "identifikátor uložený jen v aplikaci. Úpravy "
                        + "i nové stanice ostatních se stahují a ukazují "
                        + "v seznamu, na mapě i na trase. Při vypnuté "
                        + "komunitě se se serverem nekomunikuje a ceny "
                        + "i úpravy zůstávají jen v tomto telefonu. "
                        + "Falešnou cenu, urážlivý název nebo spam "
                        + "lze nahlásit tlačítkem Nahlásit v menu "
                        + "při podržení stanice a u konkrétní "
                        + "komunitní ceny.\n\n"
                        + "Fotka totemu slouží jen k přečtení cen (OCR) "
                        + "v telefonu. Po potvrzení cen se smaže, "
                        + "k záznamu se neukládá a na server se "
                        + "neposílá.\n\n"
                        + "Mapové dlaždice: Powered by Geoapify, "
                        + "data © OpenStreetMap contributors. Dlaždice "
                        + "se stahují přes server "
                        + "cenyupumpy.aplikacemarek.workers.dev.\n\n"
                        + "Trasa se hledá online přes OSRM a místa přes "
                        + "OpenStreetMap Nominatim.", 15, C_TEXT, false));
        Button termsButton = actionButton("Podmínky používání", C_FIELD);
        termsButton.setOnClickListener(v -> showTerms(false, null));
        box.addView(termsButton);
        Button privacyButton = actionButton(
                "Zásady ochrany osobních údajů", C_FIELD);
        privacyButton.setOnClickListener(v -> openPrivacyPolicy());
        box.addView(privacyButton);
        Button deleteDataButton = actionButton(
                "Smazat všechny moje údaje", 0xFF8E2424);
        deleteDataButton.setOnClickListener(
                v -> confirmDeleteAllMyData());
        box.addView(deleteDataButton);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("O aplikaci a datech")
                .setView(scroll)
                .setPositiveButton("Zavřít", null)
                .setNeutralButton("Zobrazit úvod znovu",
                        (d, w) -> showIntro())
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    /** Zásady ochrany osobních údajů na serveru (v0.10.31). */
    private void openPrivacyPolicy() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                    "https://cenyupumpy.aplikacemarek.workers.dev/privacy")));
        } catch (Exception e) {
            toast("Nepodařilo se otevřít prohlížeč. Adresa: "
                    + "cenyupumpy.aplikacemarek.workers.dev/privacy");
        }
    }

    /** Podpora: e-mail autorovi (v0.10.31). */
    private void contactSupport() {
        Intent intent = new Intent(Intent.ACTION_SENDTO,
                Uri.parse("mailto:aplikace.marek@gmail.com"));
        intent.putExtra(Intent.EXTRA_SUBJECT,
                "Ceny u pumpy – podpora");
        intent.putExtra(Intent.EXTRA_TEXT,
                "Verze aplikace: " + appVersion() + "\n\n");
        try {
            startActivity(intent);
        } catch (Exception e) {
            toast("Není nainstalovaná e-mailová aplikace. "
                    + "Napiš na aplikace.marek@gmail.com");
        }
    }


    // ----------------------- smazání všech údajů (v0.10.32)
    // Server: POST /v1/my-data/delete (server 0.4.4) smaže vše
    // spojené s tokenem zařízení. V telefonu se po úspěchu
    // smažou místní záznamy, fronty, cache komunitních dat,
    // místní úpravy stanic a token; nastavení a oblíbené
    // zůstávají. Při vypnuté komunitě se server nekontaktuje,
    // takže aplikace vysvětlí, že je potřeba ji zapnout.

    private void confirmDeleteAllMyData() {
        if (!setCommunity) {
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle("Smazat všechny moje údaje")
                    .setMessage("Komunitní ceny jsou vypnuté, "
                            + "takže aplikace se serverem "
                            + "nekomunikuje a údaje na serveru "
                            + "by zůstaly. Zapni nejdřív "
                            + "Komunitní ceny v Nastavení "
                            + "a pak smazání zopakuj.")
                    .setPositiveButton("Rozumím", null)
                    .create();
            dialog.show();
            styleDialog(dialog);
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Smazat všechny moje údaje?")
                .setMessage("Ze serveru se smažou všechny tvoje "
                        + "nahlášené ceny, úpravy stanic, tebou "
                        + "přidané stanice, hlášení obsahu "
                        + "i anonymní označení zařízení. "
                        + "V tomto telefonu se smažou místní "
                        + "záznamy cen, fronty k odeslání "
                        + "a místní úpravy stanic. Nastavení "
                        + "a oblíbené stanice zůstanou.\n\n"
                        + "Tuto akci nelze vrátit.")
                .setPositiveButton("Pokračovat",
                        (d, w) -> confirmDeleteAllMyDataFinal())
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    /** Druhé, konečné potvrzení smazání všech údajů. */
    private void confirmDeleteAllMyDataFinal() {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Opravdu smazat vše?")
                .setMessage("Všechny tvoje údaje na serveru "
                        + "i v tomto telefonu budou trvale "
                        + "smazány.")
                .setPositiveButton("Smazat vše",
                        (d, w) -> deleteAllMyData())
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    private void deleteAllMyData() {
        toast("Mažu všechny tvoje údaje…");
        new Thread(() -> {
            String token = getSharedPreferences("community",
                    MODE_PRIVATE).getString("token", "");
            int code = 200;
            JSONObject counts = new JSONObject();
            String error = "";
            if (token != null && !token.isEmpty()) {
                Object[] res = httpJson("POST", "/v1/my-data/delete",
                        new JSONObject(), token);
                code = (Integer) res[0];
                JSONObject resp = (JSONObject) res[1];
                counts = resp.optJSONObject("counts");
                if (counts == null) counts = new JSONObject();
                error = resp.optString("error");
            }
            final int codeFinal = code;
            final JSONObject countsFinal = counts;
            final String errorFinal = error;
            handler.post(() -> {
                // 401 = zařízení na serveru už není, místní
                // data se smažou stejně.
                if (codeFinal == 200 || codeFinal == 401) {
                    clearLocalMyData();
                    String detail = "Smazáno cen: "
                            + countsFinal.optInt("reports")
                            + ", úprav stanic: "
                            + countsFinal.optInt("station_edits")
                            + ", přidaných stanic: "
                            + countsFinal.optInt(
                                    "community_stations")
                            + ", hlášení obsahu: "
                            + countsFinal.optInt(
                                    "content_reports") + ".";
                    sendNotice("Všechny tvoje údaje smazány",
                            detail + " Místní záznamy a fronty "
                                    + "v telefonu jsou také pryč.",
                            0xFF66BB6A, 9000);
                    refreshList();
                    if (settingsOpen) showSettings();
                    if (myReportsOpen) loadMyReports(
                            "Všechny tvoje údaje byly smazány.");
                } else {
                    sendNotice("Smazání se nepodařilo",
                            codeFinal == 0
                                    ? "Server se nepodařilo "
                                            + "kontaktovat (síť). "
                                            + "Údaje zůstávají, "
                                            + "zkus to znovu."
                                    : CommunityLogic.czechError(
                                            errorFinal, 0)
                                            + ". Údaje zůstávají.",
                            0xFFFF8A65, 9000);
                }
            });
        }).start();
    }

    /** Smaže místní data uživatele po úspěšném smazání
     *  na serveru: záznamy, fronty, cache, místní úpravy
     *  stanic, ručně přidané stanice a token zařízení. */
    private void clearLocalMyData() {
        records = new JSONArray();
        persistRecords();
        synchronized (queueLock) {
            uploadQueue = new JSONArray();
            editQueue = new JSONArray();
            stationQueue = new JSONArray();
            contentReportQueue = new JSONArray();
            persistUploadQueueLocked();
            persistEditQueuesLocked();
            persistContentReportQueueLocked();
        }
        synchronized (communityPrices) {
            communityPrices.clear();
            communityUnverifiedPrices.clear();
        }
        communityFetchedAt = 0;
        communityCacheFile().delete();
        synchronized (communityEdits) {
            communityEdits.clear();
        }
        stationEditsCacheFile().delete();
        communityStationsCacheFile().delete();
        stationOverrides = new JSONObject();
        getSharedPreferences("station_overrides", MODE_PRIVATE)
                .edit().clear().apply();
        manualStationsFile().delete();
        // Ručně/komunitně přidané stanice pryč ze seznamu,
        // úpravy ostatních se vrátí na offline databázi.
        allStations.removeIf(st -> st.id != null
                && (st.id.startsWith("local:")
                        || st.id.startsWith("community:")));
        for (Station st : allStations) applyOverride(st);
        getSharedPreferences("community", MODE_PRIVATE)
                .edit().clear().apply();
        getSharedPreferences("verified_notifications",
                MODE_PRIVATE).edit().clear().apply();
        rebuildPriceMaps();
        refreshHistoryLabels();
    }

    /** 10 klepnutí na verzi v O aplikaci odemkne Správu hlášení. */
    private void onVersionTap() {
        if (adminUnlocked()) {
            toast("Správa hlášení je odemčená – najdeš ji "
                    + "na konci Nastavení.");
            return;
        }
        adminUnlockTaps++;
        int remaining = 10 - adminUnlockTaps;
        if (remaining <= 0) {
            adminPrefs().edit().putBoolean("unlocked", true).apply();
            adminUnlockTaps = 0;
            toast("Správa hlášení odemčena – najdeš ji "
                    + "na konci Nastavení.");
        } else if (remaining <= 5) {
            toast("Ještě " + remaining + " klepnutí…");
        }
    }

    /** Po podmínkách rovnou hlavní obrazovka. Úvod běží před
     *  podmínkami (onCreate / finishIntro), znovu jde spustit
     *  z O aplikaci. */
    private void continueAfterTerms() {
        if (setGpsAtStart && hasLocationPermission()) {
            locate();
        } else {
            refreshList();
        }
    }

    /** Podmínky používání (v0.10.26): vlastní znění, ceny
     *  zadávají uživatelé a provozovatel neodpovídá za jejich
     *  přesnost. OK podmínky potvrdí / zavře, Odmítnout je
     *  vidět vždy (i při opětovném otevření z menu / O aplikaci,
     *  v0.10.30) a aplikaci ukončí. Obsah roluje, tlačítka
     *  jsou pevně dole pod sebou (velké písmo). */
    private void showTerms(boolean firstRun, Runnable after) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(8));
        TextView title = text(CommunityLogic.TERMS_TITLE, 21,
                C_TEXT, true);
        title.setPadding(0, 0, 0, dp(10));
        box.addView(title);
        TextView body = text(CommunityLogic.TERMS_TEXT, 16,
                C_TEXT, false);
        body.setLineSpacing(dp(4), 1.2f);
        box.addView(body);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(scroll);
        Button ok = actionButton("OK", C_TOP);
        ok.setTextSize(18);
        ok.setMinHeight(dp(56));
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(20), 0, dp(20), dp(16));
        bottom.addView(ok);
        // Odmítnout vždy (v0.10.30, Marek: chybělo při
        // opětovném otevření): aplikace se ukončí.
        Button decline = actionButton("Odmítnout", 0xFFC62828);
        decline.setTextSize(18);
        decline.setMinHeight(dp(56));
        bottom.addView(decline);
        root.addView(bottom);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root).create();
        dialog.setCancelable(!firstRun);
        dialog.setCanceledOnTouchOutside(!firstRun);
        ok.setOnClickListener(v -> {
            settingsEditor().putBoolean("termsAccepted", true).apply();
            dialog.dismiss();
            if (after != null) after.run();
        });
        decline.setOnClickListener(v -> {
            dialog.dismiss();
            finishAndRemoveTask();
        });
        dialog.show();
        styleDialog(dialog);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    (int) (getResources().getDisplayMetrics()
                            .heightPixels * 0.92));
        }
    }

    // ------------------------------------------ úvod při prvním spuštění

    private void showIntro() {
        introOpen = true;
        introPermissionIndex = -1;
        introGuideIndex = -1;
        if (introAdvance != null) handler.removeCallbacks(introAdvance);
        IntroAnimationView anim = new IntroAnimationView();
        anim.setContentDescription("Animace: auta jedou z obou stran "
                + "k čerpací stanici. Klepnutím přeskočíš "
                + "na průvodce funkcemi.");
        anim.setOnClickListener(v -> showIntroGuide(0));
        setContentView(anim);
        introAdvance = () -> {
            if (introOpen && introPermissionIndex < 0
                    && introGuideIndex < 0) {
                showIntroGuide(0);
            }
        };
        handler.postDelayed(introAdvance, 3800);
    }

    /** Jednoduchý průvodce funkcemi po animaci (v0.10.27):
     *  tři stránky, pak oprávnění a nakonec podmínky. */
    private void showIntroGuide(int index) {
        if (introAdvance != null) handler.removeCallbacks(introAdvance);
        introOpen = true;
        introPermissionIndex = -1;
        introGuideIndex = index;
        String[] symbols = {"◎", "Kč", "👥"};
        String[] colors = {"#1565C0", "#2E7D32", "#00838F"};
        String[] titles = {"Ceny v okolí i na trase",
                "Zadání ceny u pumpy", "Komunita a moje hlášení"};
        String[] bodies = {
                "Aplikace ukáže nejbližší čerpací stanice "
                + "s cenami, oblíbené stanice i ceny podél "
                + "naplánované trasy.\n\n"
                + "Klepnutím na stanici zadáš ceny, podržením "
                + "otevřeš menu stanice – navigaci, úpravu "
                + "stanice, oblíbené i nahlášení špatného "
                + "obsahu.",
                "Cenu lze zadat jen do 300 m od stanice, "
                + "přímo u pumpy, a nikdy nesmí být 0. "
                + "Ceny můžeš napsat ručně, posunout tlačítky "
                + "+/−, nebo vyfotit cenový totem.\n\n"
                + "Focení totemu je experimentální funkce: "
                + "rozpoznané ceny nemusí vždy odpovídat "
                + "skutečnosti, před uložením je vždy "
                + "zkontroluj. Fotka se nenahrává a po "
                + "potvrzení cen se smaže.",
                "Zadané ceny, úpravy stanic i nové stanice "
                + "se anonymně sdílejí s ostatními řidiči. "
                + "Cena, která se moc liší od běžné, zůstane "
                + "neověřená, dokud ji někdo nepotvrdí; "
                + "ověřená cena má přednost.\n\n"
                + "Svoje nahlášené ceny najdeš v menu "
                + "v Mojich hlášeních, kde je můžeš i smazat. "
                + "Komunitu jde kdykoliv vypnout v Nastavení."};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.setPadding(dp(20), dp(16), dp(20), dp(16));
        root.addView(text("Průvodce " + (index + 1) + " / 3",
                15, C_DIM, true));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        barLp.topMargin = dp(8);
        barLp.bottomMargin = dp(8);
        bar.setLayoutParams(barLp);
        for (int i = 0; i < 3; i++) {
            View seg = new View(this);
            seg.setBackground(rounded(i <= index ? C_ORANGE : C_FIELD, 3));
            LinearLayout.LayoutParams segLp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) segLp.leftMargin = dp(6);
            seg.setLayoutParams(segLp);
            bar.addView(seg);
        }
        root.addView(bar);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(12), 0, dp(16));
        TextView icon = circleIcon(symbols[index], colors[index], 72);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                dp(72), dp(72));
        iconLp.gravity = Gravity.CENTER_HORIZONTAL;
        icon.setLayoutParams(iconLp);
        icon.setTextSize(symbols[index].length() > 1 ? 24 : 34);
        content.addView(icon);
        TextView title = text(titles[index], 27, C_TEXT, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(14), 0, dp(8));
        content.addView(title);
        TextView body = text(bodies[index], 18, C_TEXT, false);
        body.setLineSpacing(dp(4), 1.15f);
        body.setPadding(0, dp(10), 0, 0);
        content.addView(body);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        boolean last = index == 2;
        Button primary = actionButton(last
                ? "Pokračovat na oprávnění" : "Pokračovat",
                0xFF2E7D32);
        primary.setMinHeight(dp(56));
        primary.setOnClickListener(v -> {
            if (last) showIntroPermission(0);
            else showIntroGuide(index + 1);
        });
        root.addView(primary);
        Button skip = actionButton("Přeskočit průvodce", C_FIELD);
        skip.setMinHeight(dp(56));
        skip.setOnClickListener(v -> showIntroPermission(0));
        root.addView(skip);
        setContentView(root);
    }

    /** Po oprávněních přijdou podmínky (v0.10.27); teprve po
     *  jejich potvrzení je úvod hotový. Odmítnutí podmínek
     *  aplikaci ukončí a příště úvod běží znovu. */
    private void finishIntro() {
        if (introAdvance != null) handler.removeCallbacks(introAdvance);
        if (!getSharedPreferences("settings", MODE_PRIVATE)
                .getBoolean("termsAccepted", false)) {
            setContentView(mainRoot);
            showTerms(true, this::completeIntro);
            return;
        }
        completeIntro();
    }

    private void completeIntro() {
        introOpen = false;
        introPermissionIndex = -1;
        introGuideIndex = -1;
        settingsEditor().putBoolean("introDone", true).apply();
        setContentView(mainRoot);
        if (setGpsAtStart && hasLocationPermission()) {
            locate();
        } else {
            refreshList();
        }
    }

    /** Stránky oprávnění jedna po druhé. V manifestu jsou jen INTERNET
     *  (normální, uděluje se automaticky) a poloha (runtime); fotoaparát
     *  se nepovoluje, fotí systémová aplikace fotoaparátu, a oznámení
     *  aplikace nepoužívá – proto se nic z toho falešně nežádá. */
    private void showIntroPermission(int index) {
        if (introAdvance != null) handler.removeCallbacks(introAdvance);
        introOpen = true;
        introPermissionIndex = index;
        introGuideIndex = -1;
        String[] symbols = {"◎", "◉", "◐"};
        String[] titles = {"Poloha", "Fotoaparát", "Internet a komunita"};
        boolean locationGranted = hasLocationPermission();
        String[] states = {
                locationGranted ? "✓ Povoleno" : "✕ Zatím nepovoleno",
                "✓ Není potřeba povolovat",
                "✓ Povoleno automaticky"};
        boolean[] stateOk = {locationGranted, true, true};
        String[] bodies = {
                "Poloha je potřeba, aby aplikace ukázala nejbližší "
                + "čerpací stanice a vzdálenost k nim.\n\n"
                + "Hlavní důvod: cenu lze zadat (ručně i focením "
                + "totemu) jen do 300 m od stanice, přímo u pumpy. "
                + "Bez povolené a zjištěné polohy zadání ceny "
                + "nefunguje vůbec – tak jsou ceny věrohodné.\n\n"
                + "Poloha hlášení se při zapnuté komunitě posílá "
                + "na server jen pro kontrolu vzdálenosti do 300 m. "
                + "Žádné jméno ani e-mail se neposílají.",
                "Cenový totem fotí systémová aplikace fotoaparátu, "
                + "proto aplikace žádné oprávnění fotoaparátu "
                + "nepotřebuje a nežádá.\n\n"
                + "Fotka slouží jen k přečtení cen (OCR) v tomto "
                + "telefonu. Po potvrzení cen se smaže, k záznamu "
                + "se neukládá a na server se nikdy neposílá.",
                "Internet je potřeba pro komunitní ceny: stažení "
                + "cen ostatních řidičů a odeslání tvých cen, úprav "
                + "stanic a nových stanic. Dál pro mapové dlaždice, "
                + "výpočet trasy a hledání míst.\n\n"
                + "Bez internetu aplikace funguje dál z offline "
                + "databáze stanic a zadané ceny počkají ve frontě, "
                + "odešlou se samy po připojení. Komunitu jde "
                + "kdykoliv vypnout v Nastavení, pak se se serverem "
                + "nekomunikuje.\n\n"
                + "Oznámení aplikace nepoužívá, žádné oprávnění "
                + "k nim proto nežádá."};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.setPadding(dp(20), dp(16), dp(20), dp(16));

        TextView progress = text("Oprávnění " + (index + 1) + " / 3",
                15, C_DIM, true);
        root.addView(progress);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        barLp.topMargin = dp(8);
        barLp.bottomMargin = dp(8);
        bar.setLayoutParams(barLp);
        for (int i = 0; i < 3; i++) {
            View seg = new View(this);
            seg.setBackground(rounded(i <= index ? C_ORANGE : C_FIELD, 3));
            LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) segLp.leftMargin = dp(6);
            seg.setLayoutParams(segLp);
            bar.addView(seg);
        }
        root.addView(bar);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(12), 0, dp(16));
        TextView icon = circleIcon(symbols[index],
                index == 0 ? "#1565C0" : index == 1 ? "#6A1B9A" : "#2E7D32",
                72);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                dp(72), dp(72));
        iconLp.gravity = Gravity.CENTER_HORIZONTAL;
        icon.setLayoutParams(iconLp);
        icon.setTextSize(34);
        content.addView(icon);
        TextView title = text(titles[index], 28, C_TEXT, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(14), 0, dp(8));
        content.addView(title);
        TextView state = text(states[index], 17,
                stateOk[index] ? 0xFFFFFFFF : 0xFFFFFFFF, true);
        state.setGravity(Gravity.CENTER);
        state.setPadding(dp(14), dp(7), dp(14), dp(7));
        state.setBackground(rounded(
                stateOk[index] ? 0xFF2E7D32 : 0xFFC62828, 16));
        LinearLayout.LayoutParams stateLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        stateLp.gravity = Gravity.CENTER_HORIZONTAL;
        state.setLayoutParams(stateLp);
        content.addView(state);
        TextView body = text(bodies[index], 18, C_TEXT, false);
        body.setLineSpacing(dp(4), 1.15f);
        body.setPadding(0, dp(18), 0, 0);
        content.addView(body);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Pevná tlačítka dole, viditelná i při velkém písmu.
        boolean last = index == 2;
        String primaryLabel;
        if (index == 0 && !locationGranted) primaryLabel = "Povolit polohu";
        else if (last) primaryLabel = "Dokončit";
        else primaryLabel = "Pokračovat";
        Button primary = actionButton(primaryLabel, 0xFF2E7D32);
        primary.setMinHeight(dp(56));
        primary.setOnClickListener(v -> {
            if (index == 0 && !hasLocationPermission()) {
                requestPermissions(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION},
                        REQ_INTRO_LOCATION);
            } else if (last) {
                finishIntro();
            } else {
                showIntroPermission(index + 1);
            }
        });
        root.addView(primary);
        Button skip = actionButton(last ? "Přeskočit a dokončit"
                : "Přeskočit", C_FIELD);
        skip.setMinHeight(dp(56));
        skip.setOnClickListener(v -> {
            if (last) finishIntro();
            else showIntroPermission(index + 1);
        });
        root.addView(skip);
        if (!last) {
            Button skipAll = actionButton("Přeskočit vše", C_BG);
            skipAll.setTextColor(C_DIM);
            skipAll.setMinHeight(dp(48));
            skipAll.setOnClickListener(v -> finishIntro());
            root.addView(skipAll);
        }
        setContentView(root);
    }

    /** Vlastní kreslená animace: auto jede po silnici k pumpě s totemem. */
    private class IntroAnimationView extends View {
        private final long startMs = System.currentTimeMillis();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        IntroAnimationView() {
            super(MainActivity.this);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float t = Math.min(1f,
                    (System.currentTimeMillis() - startMs) / 3400f);
            float eased = 1f - (1f - t) * (1f - t) * (1f - t);
            float horizon = h * 0.62f;

            // Obloha a slunce/měsíc podle motivu.
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(lightTheme ? 0xFFBBDEFB : 0xFF16213E);
            canvas.drawRect(0, 0, w, horizon, paint);
            paint.setColor(lightTheme ? 0xFFFFF59D : 0xFFECEFF1);
            canvas.drawCircle(w * 0.82f, h * 0.14f, dp(26), paint);
            paint.setColor(lightTheme ? 0xFFFFFFFF : 0xFF37474F);
            float cloudShift = (t * w * 0.05f) % (w * 0.4f);
            drawCloud(canvas, w * 0.18f + cloudShift, h * 0.16f, dp(18));
            drawCloud(canvas, w * 0.55f + cloudShift * 0.6f, h * 0.10f,
                    dp(13));
            // Kopce a zem.
            paint.setColor(lightTheme ? 0xFFA5D6A7 : 0xFF1B3A2A);
            Path hills = new Path();
            hills.moveTo(0, horizon);
            hills.quadTo(w * 0.25f, horizon - dp(46), w * 0.5f, horizon);
            hills.quadTo(w * 0.75f, horizon - dp(34), w, horizon);
            hills.lineTo(w, horizon);
            hills.close();
            canvas.drawPath(hills, paint);
            paint.setColor(lightTheme ? 0xFFC8E6C9 : 0xFF21352A);
            canvas.drawRect(0, horizon, w, h, paint);

            // Silnice s pohyblivou přerušovanou čárou.
            float roadTop = horizon + dp(26);
            paint.setColor(lightTheme ? 0xFF616161 : 0xFF37474F);
            canvas.drawRect(0, roadTop, w, h * 0.86f, paint);
            paint.setColor(0xFFFFFFFF);
            float dashY = (roadTop + h * 0.86f) / 2f;
            float offset = (eased * w * 1.6f) % dp(64);
            for (float x = -offset; x < w; x += dp(64)) {
                canvas.drawRoundRect(new RectF(x, dashY - dp(3),
                        x + dp(36), dashY + dp(3)), dp(3), dp(3), paint);
            }

            drawPumpStation(canvas, w, horizon);
            drawCarFromRight(canvas, w, roadTop, eased, t);
            drawCar(canvas, w, roadTop, eased, t);

            // Název a podtitul.
            paint.setColor(C_TEXT);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(dp(34));
            canvas.drawText("Ceny u pumpy", w / 2f, h * 0.24f, paint);
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(dp(16));
            paint.setColor(C_GREY);
            canvas.drawText("Ceny paliv od řidičů pro řidiče",
                    w / 2f, h * 0.24f + dp(30), paint);
            paint.setTextSize(dp(14));
            paint.setColor(C_DIM);
            canvas.drawText("Klepnutím přeskočíš", w / 2f, h - dp(22),
                    paint);
            paint.setTextAlign(Paint.Align.LEFT);
            if (t < 1f) postInvalidateDelayed(16);
        }

        private void drawCloud(Canvas canvas, float cx, float cy, float r) {
            canvas.drawCircle(cx, cy, r, paint);
            canvas.drawCircle(cx + r * 0.9f, cy + r * 0.15f, r * 0.75f,
                    paint);
            canvas.drawCircle(cx - r * 0.9f, cy + r * 0.2f, r * 0.65f,
                    paint);
        }

        private void drawPumpStation(Canvas canvas, float w,
                                     float horizon) {
            float px = w - dp(136);
            float ground = horizon + dp(26);
            // Totem s cenami.
            paint.setColor(0xFF263238);
            canvas.drawRoundRect(new RectF(px + dp(58), ground - dp(178),
                    px + dp(118), ground - dp(58)), dp(8), dp(8), paint);
            paint.setColor(0xFFFF9800);
            canvas.drawRoundRect(new RectF(px + dp(58), ground - dp(178),
                    px + dp(118), ground - dp(146)), dp(8), dp(8), paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(dp(13));
            canvas.drawText("95", px + dp(88), ground - dp(154), paint);
            paint.setTextSize(dp(16));
            paint.setColor(0xFF69F0AE);
            canvas.drawText("36,50", px + dp(88), ground - dp(122), paint);
            paint.setColor(0xFFFFCC80);
            canvas.drawText("38,90", px + dp(88), ground - dp(94), paint);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(0xFF455A64);
            canvas.drawRect(px + dp(82), ground - dp(58), px + dp(94),
                    ground, paint);
            // Střecha a stojan pumpy.
            paint.setColor(0xFFE65100);
            canvas.drawRoundRect(new RectF(px - dp(12), ground - dp(132),
                    px + dp(58), ground - dp(114)), dp(7), dp(7), paint);
            paint.setColor(0xFF78909C);
            canvas.drawRect(px + dp(2), ground - dp(114), px + dp(8),
                    ground, paint);
            paint.setColor(0xFFECEFF1);
            canvas.drawRoundRect(new RectF(px + dp(14), ground - dp(92),
                    px + dp(48), ground), dp(6), dp(6), paint);
            paint.setColor(0xFF263238);
            canvas.drawRoundRect(new RectF(px + dp(19), ground - dp(86),
                    px + dp(43), ground - dp(62)), dp(3), dp(3), paint);
            paint.setColor(0xFF69F0AE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(11));
            canvas.drawText("36,50", px + dp(31), ground - dp(68), paint);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(0xFFE65100);
            canvas.drawRoundRect(new RectF(px + dp(19), ground - dp(54),
                    px + dp(43), ground - dp(38)), dp(3), dp(3), paint);
            // Hadice.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(4));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0xFF263238);
            Path hose = new Path();
            hose.moveTo(px + dp(48), ground - dp(70));
            hose.quadTo(px + dp(66), ground - dp(52), px + dp(52),
                    ground - dp(24));
            canvas.drawPath(hose, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawCar(Canvas canvas, float w, float roadTop,
                             float eased, float t) {
            float carW = dp(150), carH = dp(58);
            float stopX = w - dp(136) - carW - dp(20);
            float x = -carW + (stopX + carW) * eased;
            float bob = t < 1f
                    ? (float) Math.sin(t * 40) * dp(2) * 0.75f : 0;
            float ground = roadTop + dp(58);
            float y = ground - carH + bob;
            // Výfukové obláčky.
            if (t > 0.05f && t < 0.95f) {
                paint.setColor(lightTheme ? 0xFFB0BEC5 : 0xFF607D8B);
                for (int i = 0; i < 3; i++) {
                    float px = x - dp(10 + i * 16)
                            - (t * dp(30) % dp(16));
                    canvas.drawCircle(px, ground - dp(12) - i * dp(3),
                            dp(5 + i * 2), paint);
                }
            }
            // Karoserie a kabina.
            paint.setColor(0xFF1565C0);
            canvas.drawRoundRect(new RectF(x, y + dp(22), x + carW,
                    ground - dp(14)), dp(16), dp(16), paint);
            Path cabin = new Path();
            cabin.moveTo(x + dp(28), y + dp(24));
            cabin.lineTo(x + dp(48), y);
            cabin.lineTo(x + dp(102), y);
            cabin.lineTo(x + dp(122), y + dp(24));
            cabin.close();
            canvas.drawPath(cabin, paint);
            paint.setColor(lightTheme ? 0xFFBBDEFB : 0xFF90CAF9);
            canvas.drawRoundRect(new RectF(x + dp(52), y + dp(5),
                    x + dp(72), y + dp(21)), dp(4), dp(4), paint);
            canvas.drawRoundRect(new RectF(x + dp(77), y + dp(5),
                    x + dp(99), y + dp(21)), dp(4), dp(4), paint);
            // Světlomet a kliky.
            paint.setColor(0xFFFFF59D);
            canvas.drawCircle(x + carW - dp(7), y + dp(34), dp(6), paint);
            paint.setColor(0xFF0D47A1);
            canvas.drawRoundRect(new RectF(x + dp(58), y + dp(30),
                    x + dp(74), y + dp(35)), dp(2), dp(2), paint);
            canvas.drawRoundRect(new RectF(x + dp(86), y + dp(30),
                    x + dp(102), y + dp(35)), dp(2), dp(2), paint);
            drawWheel(canvas, x + dp(34), ground - dp(14), eased);
            drawWheel(canvas, x + carW - dp(34), ground - dp(14), eased);
        }

        /** Druhé auto přijíždí zprava v protisměru (v0.10.27:
         *  auto z každé strany), menší a výš na silnici. */
        private void drawCarFromRight(Canvas canvas, float w,
                                      float roadTop, float eased,
                                      float t) {
            float carW = dp(104), carH = dp(42);
            float stopX = w - dp(136) - carW + dp(150);
            float x = w + (stopX - w) * eased;
            float ground = roadTop + dp(40);
            float y = ground - carH;
            paint.setColor(0xFFEF6C00);
            canvas.drawRoundRect(new RectF(x, y + dp(16), x + carW,
                    ground - dp(10)), dp(12), dp(12), paint);
            Path cabin = new Path();
            cabin.moveTo(x + dp(20), y + dp(18));
            cabin.lineTo(x + dp(34), y);
            cabin.lineTo(x + dp(72), y);
            cabin.lineTo(x + dp(86), y + dp(18));
            cabin.close();
            canvas.drawPath(cabin, paint);
            paint.setColor(lightTheme ? 0xFFBBDEFB : 0xFF90CAF9);
            canvas.drawRoundRect(new RectF(x + dp(38), y + dp(4),
                    x + dp(50), y + dp(15)), dp(3), dp(3), paint);
            canvas.drawRoundRect(new RectF(x + dp(55), y + dp(4),
                    x + dp(68), y + dp(15)), dp(3), dp(3), paint);
            // Světlomet vlevo – auto jede doleva.
            paint.setColor(0xFFFFF59D);
            canvas.drawCircle(x + dp(6), y + dp(24), dp(5), paint);
            drawWheel(canvas, x + dp(24), ground - dp(10), -eased);
            drawWheel(canvas, x + carW - dp(24), ground - dp(10),
                    -eased);
        }

        private void drawWheel(Canvas canvas, float cx, float cy,
                               float eased) {
            paint.setColor(0xFF212121);
            canvas.drawCircle(cx, cy, dp(17), paint);
            paint.setColor(0xFFB0BEC5);
            canvas.drawCircle(cx, cy, dp(8), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(3));
            paint.setColor(0xFF455A64);
            double angle = eased * 14;
            for (int i = 0; i < 3; i++) {
                double a = angle + i * Math.PI * 2 / 3;
                canvas.drawLine(cx, cy,
                        cx + (float) Math.cos(a) * dp(14),
                        cy + (float) Math.sin(a) * dp(14), paint);
            }
            paint.setStyle(Paint.Style.FILL);
        }
    }

    // ------------------------------------------------------------ seznam

    private void refreshList() {
        for (int i = 0; i < 3; i++) {
            boolean selected = i == currentTab && !searchMode;
            tabLabels[i].setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            tabLabels[i].setTextColor(selected ? C_TEXT : C_TAB_DIM);
            tabUnderlines[i].setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        }
        boolean route = currentTab == TAB_ROUTE && !searchMode;
        routePanel.setVisibility(route ? View.VISIBLE : View.GONE);
        hintView.setVisibility(View.VISIBLE);
        stationList.setVisibility(View.VISIBLE);
        if (route) {
            headerView.setText("Ceny na trase · " + pricesSourceLabel());
            if (!stationsLoaded) {
                displayedStations.clear();
                stationAdapter.notifyDataSetChanged();
                routeStatus = stationsError != null
                        ? "Offline databázi stanic se nepodařilo načíst."
                        : "Načítám offline databázi stanic…";
                updateRoutePanel();
                hideMessage();
                return;
            }
            loadRouteCache();
            if (routePolyline != null
                    && routeComputedCorridorKm != setCorridorKm) {
                computeRouteCorridor();
            }
            List<Station> result = new ArrayList<>();
            for (Station st : routeStations) {
                if (operatorMatches(st) && priceFilterMatches(st)
                        && openMatches(st)) {
                    result.add(st);
                }
            }
            sortRouteStations(result);
            downloadCommunityRoute();
            displayedStations.clear();
            displayedStations.addAll(result);
            stationAdapter.notifyDataSetChanged();
            hideMessage();
            if (!routeLoading) {
                if (routeDest == null) {
                    routeStatus = "Vyber cíl, třeba Praha, a klepni na "
                            + "Hledat ceny na trase. Stanice se hledají "
                            + "do " + setCorridorKm + " km od trasy.";
                } else if (routePolyline == null) {
                    routeStatus = "Klepni na Hledat ceny na trase. "
                            + "Trasa se hledá online (OSRM), stanice "
                            + "z offline databáze, ceny "
                            + (setCommunity ? "komunitní i z telefonu."
                                    : "z tohoto telefonu.");
                } else if (routeStations.isEmpty()) {
                    routeStatus = "V koridoru " + setCorridorKm
                            + " km od trasy není žádná stanice z databáze. "
                            + "Zkus širší koridor v Nastavení.";
                } else if (result.isEmpty()) {
                    routeStatus = "V koridoru je " + routeStations.size()
                            + " stanic, ale žádná neodpovídá filtrování "
                            + "v Nastavení.";
                } else {
                    routeStatus = result.size() + " stanic do "
                            + setCorridorKm + " km od trasy. "
                            + pricesSourceLabel()
                            + ", zajížďka je odhad tam a zpět od trasy.";
                }
            }
            updateRoutePanel();
            return;
        }

        if (!stationsLoaded) {
            displayedStations.clear();
            stationAdapter.notifyDataSetChanged();
            headerView.setText(pricesSourceLabel());
            showMessage(stationsError != null
                    ? "Offline databázi stanic se nepodařilo načíst (" + stationsError
                            + "). Stanici můžeš zadat ručně přes nabídku."
                    : "Načítám offline databázi stanic…", null, null);
            return;
        }

        List<Station> result;
        if (searchMode) {
            result = applyFiltersAndSort(searchStations(searchQuery, false), true);
            headerView.setText("Výsledky hledání: " + result.size()
                    + (result.size() >= 50 ? " (zobrazeno 50)" : ""));
            if (result.isEmpty()) {
                showMessage("Nic jsem nenašel. Zkus jiné město, ulici nebo značku.",
                        null, null);
            } else {
                hideMessage();
            }
        } else if (currentTab == TAB_FAVOURITES) {
            result = new ArrayList<>();
            for (Station st : allStations) {
                if (favourites.contains(st.id)) result.add(st);
            }
            sortStations(result);
            headerView.setText("Oblíbené stanice (" + result.size() + ")");
            if (result.isEmpty()) {
                showMessage("Zatím nemáš žádné oblíbené stanice. "
                        + "Přidáš je klepnutím na hvězdičku u stanice v okolí.",
                        null, null);
            } else {
                hideMessage();
            }
        } else {
            headerView.setText(pricesLoaded
                    ? pricesSourceLabel() + " · dnes "
                            + new SimpleDateFormat("HH:mm", CS).format(new Date())
                    : pricesSourceLabel() + " · ruční aktualizace");
            if (currentLocation == null) {
                result = new ArrayList<>();
                showMessage("Pro stanice v okolí potřebuji tvou polohu. "
                        + "Bez polohy nelze zadat cenu; hledání a oblíbené "
                        + "ale fungují i bez ní.",
                        "Zjistit polohu", v -> { manualRefreshPrices(); requestLocation(); });
            } else {
                List<Station> candidates = new ArrayList<>();
                for (Station st : allStations) {
                    if (operatorMatches(st) && openMatches(st)) candidates.add(st);
                }
                Collections.sort(candidates,
                        (a, b) -> Double.compare(a.distanceM, b.distanceM));
                result = new ArrayList<>(candidates.subList(0,
                        Math.min(setNearbyLimit, candidates.size())));
                result = applyFiltersAndSort(result, false);
                if (result.isEmpty()) {
                    showMessage("V okolí žádná stanice neodpovídá nastavenému "
                            + "filtrování. Změň filtr v Nastavení.", null, null);
                } else {
                    hideMessage();
                }
            }
        }
        displayedStations.clear();
        displayedStations.addAll(result);
        stationAdapter.notifyDataSetChanged();
    }

    private void showMessage(String msg, String buttonLabel, View.OnClickListener action) {
        messageText.setText(msg);
        if (buttonLabel != null) {
            messageButton.setText(buttonLabel);
            messageButton.setVisibility(View.VISIBLE);
            messageButton.setOnClickListener(action);
        } else {
            messageButton.setVisibility(View.GONE);
        }
        messagePanel.setVisibility(View.VISIBLE);
    }

    private void hideMessage() {
        messagePanel.setVisibility(View.GONE);
    }

    private void sortByDistanceOrName(List<Station> list) {
        if (currentLocation != null) {
            Collections.sort(list, (a, b) -> Double.compare(a.distanceM, b.distanceM));
        } else {
            Collections.sort(list, (a, b) -> a.name.compareToIgnoreCase(b.name));
        }
    }

    private List<Station> searchStations(String query, boolean cap) {
        String[] tokens = normalize(query).split(" ");
        List<Station> found = new ArrayList<>();
        for (Station st : allStations) {
            boolean ok = true;
            for (String tok : tokens) {
                if (!tok.isEmpty() && !st.searchKey.contains(tok)) { ok = false; break; }
            }
            if (ok) found.add(st);
        }
        if (cap && found.size() > 50) found = new ArrayList<>(found.subList(0, 50));
        return found;
    }

    private void updateDistances() {
        if (currentLocation == null) return;
        double lat = currentLocation.getLatitude();
        double lon = currentLocation.getLongitude();
        for (Station st : allStations) {
            st.distanceM = haversineM(lat, lon, st.lat, st.lon);
        }
    }

    // --------------------------------------------------------- oblíbené

    private void loadFavourites() {
        SharedPreferences prefs = getSharedPreferences("favourites", MODE_PRIVATE);
        favourites.clear();
        favourites.addAll(prefs.getStringSet("station_ids", new HashSet<>()));
    }

    private void toggleFavourite(Station st) {
        if (st.id == null || st.id.isEmpty()) {
            toast("Ručně zadanou stanici nelze přidat do oblíbených.");
            return;
        }
        if (favourites.contains(st.id)) {
            favourites.remove(st.id);
            toast("Odebráno z oblíbených: " + st.name);
        } else {
            favourites.add(st.id);
            toast("Přidáno do oblíbených: " + st.name);
        }
        getSharedPreferences("favourites", MODE_PRIVATE).edit()
                .putStringSet("station_ids", new HashSet<>(favourites)).apply();
        refreshList();
    }

    // --------------------------------------------------- místní ceny

    private static class LocalPrice {
        double price;
        String label;
        String currency;
        long timestamp;
        // Komunitní cena (v0.9.0); u místní zůstává community=false.
        boolean community;
        long reportId;
        int confirms;
        int flags;
        double confidence;
        boolean stale;
        boolean unverified; // server 0.3.0: čeká na potvrzení
        // Stav vlastní ceny vůči komunitě (v0.10.22, z fronty
        // odeslání); u komunitní ceny LOCAL_UNKNOWN.
        int localStatus = CommunityLogic.LOCAL_UNKNOWN;
    }

    private void rebuildPriceMaps() {
        priceByStationId.clear();
        priceByStationName.clear();
        // Stav vlastních cen vůči komunitě (v0.10.22) je ve
        // frontě odeslání: status + unverified + reportId.
        // Bez něj novější místní cena, kterou komunita nepřijala
        // nebo ještě neověřila, přebíjela ověřenou komunitní
        // cenu bez jakéhokoli popisku.
        List<JSONObject> queueSnapshot = new ArrayList<>();
        synchronized (queueLock) {
            for (int i = 0; i < uploadQueue.length(); i++) {
                JSONObject q = uploadQueue.optJSONObject(i);
                if (q != null) queueSnapshot.add(q);
            }
        }
        // Záznamy jsou od nejnovějšího; pro každé palivo zvlášť platí
        // první (nejnovější) cena, kterou pro stanici najdeme.
        for (int i = 0; i < records.length(); i++) {
            JSONObject rec = records.optJSONObject(i);
            if (rec == null) continue;
            for (int f = 0; f < FUEL_KEYS.length; f++) {
                if (!rec.has(FUEL_KEYS[f])) continue;
                LocalPrice lp = new LocalPrice();
                lp.price = rec.optDouble(FUEL_KEYS[f]);
                lp.label = FUEL_LABELS[f];
                lp.currency = rec.optString("currency", "CZK");
                lp.timestamp = rec.optLong("timestamp");
                String sid = rec.optString("stationId");
                // Položka fronty pro tutéž cenu: stanice (nebo
                // název) + palivo + čas záznamu + částka.
                for (JSONObject q : queueSnapshot) {
                    if (q.optLong("clientTs") != lp.timestamp) continue;
                    if (!FUEL_KEYS[f].equals(q.optString("fuel"))) {
                        continue;
                    }
                    if (Math.abs(q.optDouble("price") - lp.price)
                            > 0.001) {
                        continue;
                    }
                    boolean sameStation = !sid.isEmpty()
                            ? sid.equals(q.optString("stationId"))
                            : rec.optString("station").equals(
                                    q.optString("stationName"));
                    if (!sameStation) continue;
                    lp.localStatus = CommunityLogic
                            .localStatusFromQueue(
                                    q.optString("status"),
                                    q.optBoolean("unverified"),
                                    q.optBoolean(
                                            "awaitingConfirmation"));
                    lp.unverified = lp.localStatus
                            == CommunityLogic.LOCAL_SENT_UNVERIFIED;
                    lp.reportId = q.optLong("reportId");
                    break;
                }
                if (!sid.isEmpty()) {
                    String key = sid + "|" + FUEL_KEYS[f];
                    if (!priceByStationId.containsKey(key)) {
                        priceByStationId.put(key, lp);
                    }
                }
                String name = rec.optString("station").toLowerCase(Locale.ROOT);
                if (!name.isEmpty()) {
                    String key = name + "|" + FUEL_KEYS[f];
                    if (!priceByStationName.containsKey(key)) {
                        priceByStationName.put(key, lp);
                    }
                }
            }
        }
    }

    private LocalPrice localPriceFor(Station st, String fuelKey) {
        LocalPrice lp = priceByStationId.get(st.id + "|" + fuelKey);
        if (lp != null) return lp;
        return priceByStationName.get(
                st.name.toLowerCase(Locale.ROOT) + "|" + fuelKey);
    }

    private LocalPrice localPriceFor(Station st) {
        return localPriceFor(st, setPrimaryFuel);
    }

    /** Oba komunitní kandidáti pro stanici+palivo:
     *  [ověřená, neověřená], kterýkoli může být null. */
    private LocalPrice[] communityCandidates(String stationId,
                                             String fuelKey) {
        synchronized (communityPrices) {
            return new LocalPrice[]{
                    communityPrices.get(stationId + "|" + fuelKey),
                    communityUnverifiedPrices.get(
                            stationId + "|" + fuelKey)};
        }
    }

    private static CommunityLogic.Price toLogicPrice(LocalPrice lp,
                                                     String fuelKey) {
        if (lp == null) return null;
        CommunityLogic.Price p = new CommunityLogic.Price(
                lp.price, lp.currency, lp.timestamp, lp.community);
        p.stale = lp.stale;
        p.unverified = lp.unverified;
        p.reportId = lp.reportId;
        p.localStatus = lp.localStatus;
        return p;
    }

    /** Aktuální komunitní cena podle přednosti ověřené
     *  (v0.10.21), nebo null. */
    private LocalPrice preferredCommunityPrice(Station st,
                                               String fuelKey) {
        LocalPrice[] cand = communityCandidates(st.id, fuelKey);
        CommunityLogic.Price verified = toLogicPrice(cand[0], fuelKey);
        CommunityLogic.Price unverified = toLogicPrice(cand[1], fuelKey);
        CommunityLogic.Price preferred = CommunityLogic.preferredPrice(
                verified, unverified, fuelKey,
                System.currentTimeMillis());
        if (preferred == null) return null;
        return preferred == verified ? cand[0] : cand[1];
    }

    /**
     * Cena pro zobrazení (seznam, mapa, trasa, detail): vybírá
     * se ze všech kandidátů podle přednosti ověřené ceny
     * (v0.10.22). Čerstvá ověřená (komunitní, nebo vlastní
     * odeslaná ověřená) vyhrává i nad novější vlastní cenou,
     * kterou komunita ještě neověřila, čeká ve frontě, nebo
     * ji odmítla – ta se pak ukazuje jen v detailu stanice
     * s popiskem stavu. Bez čerstvé ověřené je aktuální
     * neověřená a sourceAgeLabel ji popíše („neověřená“,
     * „nepřijatá komunitou“, „čeká na odeslání“). Při vypnuté
     * komunitě jen místní, jako před v0.9.0.
     */
    private LocalPrice priceFor(Station st, String fuelKey) {
        // Cena paliva, které stanice nenabízí (zbylá chybná OCR
        // cena), se jako aktuální nezobrazuje v seznamu, detailu
        // ani na mapě. V detailu je v oddělené sekci ke smazání.
        java.util.LinkedHashSet<String> offered = offeredFuelCodes(st);
        if (!CommunityLogic.priceVisible(!offered.isEmpty(),
                offered.contains(Fuels.normalizeCode(fuelKey)))) {
            return null;
        }
        LocalPrice local = localPriceFor(st, fuelKey);
        if (!setCommunity) return local;
        LocalPrice[] cand = communityCandidates(st.id, fuelKey);
        long nowMs = System.currentTimeMillis();
        CommunityLogic.Price localLogic = toLogicPrice(local, fuelKey);
        CommunityLogic.Price verifiedLogic = toLogicPrice(cand[0],
                fuelKey);
        CommunityLogic.Price unverifiedLogic = toLogicPrice(cand[1],
                fuelKey);
        // Stáří dopočítej i z cache, ať stará komunitní cena
        // nepřebije čerstvou jen proto, že příznak chybí.
        if (verifiedLogic != null) {
            verifiedLogic.stale = cand[0].stale
                    || CommunityLogic.isStalePrice(fuelKey,
                            cand[0].timestamp, nowMs);
        }
        if (unverifiedLogic != null) {
            unverifiedLogic.stale = cand[1].stale
                    || CommunityLogic.isStalePrice(fuelKey,
                            cand[1].timestamp, nowMs);
        }
        CommunityLogic.Price chosen = CommunityLogic.chooseDisplayPrice(
                localLogic, verifiedLogic, unverifiedLogic, fuelKey,
                nowMs);
        if (chosen == null) return null;
        if (chosen == localLogic) return local;
        return chosen == verifiedLogic ? cand[0] : cand[1];
    }

    private LocalPrice priceFor(Station st) {
        return priceFor(st, setPrimaryFuel);
    }

    private static String fuelLabel(String fuelKey) {
        return Fuels.name(fuelKey);
    }

    private static long ageDays(long timestamp) {
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(timestamp);
        return (startOfDay(Calendar.getInstance()) - startOfDay(then))
                / (24L * 60 * 60 * 1000);
    }

    /** Provozovatel stanice podle katalogu Operators. */
    private static String operatorOf(Station st) {
        return Operators.operatorFor(effectiveBrand(st), st.name);
    }

    private boolean operatorMatches(Station st) {
        return setOperators.isEmpty() || setOperators.contains(operatorOf(st));
    }

    private boolean priceFilterMatches(Station st) {
        if (setPriceFilter == 0) return true;
        LocalPrice lp = priceFor(st);
        if (lp == null) return false;
        if (setPriceFilter == 1) return true;
        long days = ageDays(lp.timestamp);
        if (setPriceFilter == 2) return days <= 0;
        return days <= 7;
    }

    private boolean openMatches(Station st) {
        return !setOnlyOpen
                || openStatus(st).state == OpeningHours.State.OPEN;
    }

    /** Filtr provozovatele, cen a otevřeno + třídění podle nastavení. */
    private List<Station> applyFiltersAndSort(List<Station> list, boolean cap50) {
        List<Station> out = new ArrayList<>();
        for (Station st : list) {
            if (operatorMatches(st) && priceFilterMatches(st)
                    && openMatches(st)) out.add(st);
        }
        sortStations(out);
        if (cap50 && out.size() > 50) out = new ArrayList<>(out.subList(0, 50));
        return out;
    }

    private void sortStations(List<Station> list) {
        if (setSort == 2) {
            Collections.sort(list, (a, b) -> a.name.compareToIgnoreCase(b.name));
        } else if (setSort == 1) {
            Collections.sort(list, (a, b) -> {
                LocalPrice pa = priceFor(a);
                LocalPrice pb = priceFor(b);
                if (pa == null && pb == null) return compareDistance(a, b);
                if (pa == null) return 1;
                if (pb == null) return -1;
                int c = Double.compare(pa.price, pb.price);
                return c != 0 ? c : compareDistance(a, b);
            });
        } else {
            sortByDistanceOrName(list);
        }
    }

    private int compareDistance(Station a, Station b) {
        if (currentLocation != null) {
            return Double.compare(a.distanceM, b.distanceM);
        }
        return a.name.compareToIgnoreCase(b.name);
    }

    /** Ikona bodu v horním pruhu (v0.9.4): ukázat současnou polohu.
     *  Dřív tiše obnovila ceny a při čerstvé známé poloze se viditelně
     *  nestalo nic. Teď: přepne na Moje okolí, vyžádá čerstvou polohu
     *  a po zjištění ukáže velké hlášení + seznam od nejbližší. */
    private void showCurrentLocation() {
        locationFeedbackPending = true;
        currentTab = TAB_NEARBY;
        searchMode = false;
        searchQuery = "";
        if (searchField != null) searchField.setText("");
        if (searchBar != null) searchBar.setVisibility(View.GONE);
        manualRefreshPrices();
        if (!hasLocationPermission()) {
            sendNotice("Současná poloha",
                    "Poloha není povolená. Povol ji v následujícím "
                            + "dotazu, jinak okolí ani zadání ceny "
                            + "nefungují.", C_ORANGE, 8000);
            requestLocation();
            return;
        }
        sendNotice("Současná poloha", "Zjišťuji tvou polohu…",
                C_ORANGE, 4000);
        requestLocation();
    }

    private void manualRefreshPrices() {
        rebuildPriceMaps();
        pricesLoaded = true;
        if (setCommunity) syncCommunity(true);
        refreshList();
    }

    private static String ageLabel(long timestamp) {
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(timestamp);
        Calendar now = Calendar.getInstance();
        long days = (startOfDay(now) - startOfDay(then)) / (24L * 60 * 60 * 1000);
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

    private static String formatDistance(double m) {
        if (m < 0) return "";
        if (m < 1000) return Math.round(m) + " m";
        return String.format(CS, "%.2f km", m / 1000.0);
    }

    private static String simplifyHours(String oh) {
        if (oh == null || oh.trim().isEmpty()) return "";
        String s = oh.trim();
        if (s.equals("24/7")) return "Nonstop";
        if (s.contains(";")) s = s.split(";")[0].trim();
        s = s.replace("Mo-Su ", "").replace("Mo-Fr", "Po–Pá")
                .replace("Sa-Su", "So–Ne").replace("Sa", "So").replace("Su", "Ne")
                .replace("Mo", "Po").replace("Tu", "Út").replace("We", "St")
                .replace("Th", "Čt").replace("Fr", "Pá");
        return s;
    }

    /** Adresa do řádku seznamu: přednost má ulice a číslo, PSČ a obec
     *  se vynechají (celá adresa je v detailu a v okně zadání). */
    private static String shortAddress(String address) {
        if (address == null || address.trim().isEmpty()) return "";
        String first = address.split(",")[0].trim();
        boolean hasLetter = false;
        for (int i = 0; i < first.length(); i++) {
            if (Character.isLetter(first.charAt(i))) { hasLetter = true; break; }
        }
        return hasLetter ? first : address.trim();
    }

    // ------------------------------------------------------------ řádky

    private static class Station {
        String id;
        String source;
        String name;
        String brand = "";
        String address = "";
        String openingHours = "";
        String fuels = "";
        String services = "";       // kódy služeb z databáze, čárkou oddělené
        boolean servicesEdited = false;
        boolean fuelsEdited = false;
        String note = "";
        String searchKey = "";
        // Původní údaje z offline databáze (nebo z komunitní stanice),
        // nad které se skládá komunitní a místní úprava (v0.9.8).
        String baseName = "";
        String baseBrand = "";
        String baseAddress = "";
        String baseOpeningHours = "";
        String baseFuels = "";
        String baseServices = "";
        String editSource = "";  // "", "komunita" nebo "telefon"
        double lat;
        double lon;
        double distanceM = -1;
        OpeningHours.Result statusCache;
        long statusCacheMinute = -1;
    }

    // Služby stanice: kód, krátký popisek, název, barva kruhu, barva textu.
    // Pořadí = pořadí v mřížce detailu. Známá služba je barevná, neznámá
    // šedá – chybějící údaj v datech neznamená, že službu stanice nemá.
    private static final String[][] SERVICES = {
            {"WC", "WC", "WC", "#1565C0", "#FFFFFF"},
            {"VAC", "VYS", "Vysavač", "#6A1B9A", "#FFFFFF"},
            {"AIR", "AIR", "Kompresor", "#00838F", "#FFFFFF"},
            {"WASH", "MYČ", "Mycí linka", "#0277BD", "#FFFFFF"},
            {"SHOP", "OBCH", "Obchod", "#EF6C00", "#FFFFFF"},
            {"FOOD", "JÍDLO", "Občerstvení", "#C62828", "#FFFFFF"},
            {"CARD", "KARTA", "Platba kartou", "#283593", "#FFFFFF"},
            {"CASH", "Kč", "Platba penězi", "#00695C", "#FFFFFF"},
            {"ADBLUE", "ADB", "AdBlue", "#0D47A1", "#FFFFFF"},
            {"WIFI", "WiFi", "Wi-Fi", "#43A047", "#FFFFFF"},
            {"WHEELCHAIR", "♿", "Bezbariérové", "#3949AB", "#FFFFFF"},
            {"SELF", "SELF", "Samoobsluha", "#F9A825", "#000000"},
            {"EV", "EV", "Dobíjení EV", "#2E7D32", "#FFFFFF"},
    };
    // Priorita odznaků v řádku seznamu (WC a kompresor Marek výslovně chtěl).
    private static final String[] ROW_SERVICE_PRIORITY =
            {"WC", "VAC", "AIR", "ADBLUE", "WASH", "SHOP", "FOOD", "CARD",
                    "CASH", "WIFI", "WHEELCHAIR", "SELF", "EV"};

    private static boolean hasService(Station st, String code) {
        return ("," + st.services + ",").contains("," + code + ",");
    }

    /** Pracovní stanice ve formuláři přidání (ještě neexistuje). */
    private static boolean isDraftStation(Station st) {
        return st.id != null && st.id.startsWith("draft:");
    }

    private static String serviceDefLabel(String shortLabel) {
        for (String[] def : SERVICES) {
            if (def[1].equals(shortLabel)) return def[2];
        }
        return shortLabel;
    }

    private static String[] serviceDef(String code) {
        for (String[] def : SERVICES) {
            if (def[0].equals(code)) return def;
        }
        return new String[]{code, code, code, "#455A64", "#FFFFFF"};
    }

    /** Stav otevřeno/zavřeno právě teď (s minutovou cache pro seznam). */
    private static OpeningHours.Result openStatus(Station st) {
        long minute = System.currentTimeMillis() / 60000L;
        if (st.statusCache == null || st.statusCacheMinute != minute) {
            st.statusCache = OpeningHours.evaluateNow(st.openingHours);
            st.statusCacheMinute = minute;
        }
        return st.statusCache;
    }

    /** Krátký stav do řádku seznamu: [text, barva]. */
    private static String[] rowStatus(OpeningHours.Result r) {
        switch (r.state) {
            case OPEN:
                if (r.nonstop) return new String[]{"Otevřeno 24 h", lightTheme ? "#1B7A43" : "#69F0AE"};
                return new String[]{"Otevřeno do " + OpeningHours.fmtMin(r.closesAtMin),
                        lightTheme ? "#1B7A43" : "#69F0AE"};
            case CLOSED:
                if (r.opensAtMin >= 0) {
                    return new String[]{"Otevírá v " + OpeningHours.fmtMin(r.opensAtMin),
                            lightTheme ? "#C62828" : "#FF8A80"};
                }
                return new String[]{"Zavřeno", lightTheme ? "#C62828" : "#FF8A80"};
            default:
                return new String[]{"doba neznámá", lightTheme ? "#616161" : "#9E9E9E"};
        }
    }

    /** Stav do detailu stanice: [text, barva]. */
    private static String[] detailStatus(OpeningHours.Result r) {
        switch (r.state) {
            case OPEN:
                if (r.nonstop) return new String[]{"Otevřeno 24 h", lightTheme ? "#1B7A43" : "#69F0AE"};
                return new String[]{"Otevřeno do "
                        + OpeningHours.fmtMin(r.closesAtMin), lightTheme ? "#1B7A43" : "#69F0AE"};
            case CLOSED:
                if (r.opensAtMin >= 0) {
                    return new String[]{"Zavřeno, otevírá v "
                            + OpeningHours.fmtMin(r.opensAtMin), lightTheme ? "#C62828" : "#FF8A80"};
                }
                return new String[]{"Zavřeno", lightTheme ? "#C62828" : "#FF8A80"};
            default:
                return new String[]{"Otevírací doba není v datech", "#9E9E9E"};
        }
    }

    /** Vlastní barevný odznak značky (žádná převzatá loga). */
    /** Zmenší písmo, aby se jednořádkový text vešel do šířky sloupce. */
    private void fitTextSize(TextView tv, float baseSp, int widthPx) {
        float scaled = getResources().getDisplayMetrics().scaledDensity;
        android.graphics.Paint paint = new android.graphics.Paint();
        paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        float size = baseSp;
        paint.setTextSize(size * scaled);
        float w = paint.measureText(tv.getText().toString());
        if (w > widthPx && w > 0) {
            size = Math.max(8f, baseSp * widthPx / w);
        }
        tv.setTextSize(size);
    }

    private static String[] badgeFor(String brand) {
        String b = brand == null ? "" : brand;
        switch (b) {
            case "ORLEN": return new String[]{"ORLEN", "#D71920", "#FFFFFF"};
            case "MOL": return new String[]{"MOL", "#D71920", "#FFFFFF", "#009444"};
            case "Shell": return new String[]{"Shell", "#FFD500", "#DD1D21"};
            case "OMV": return new String[]{"OMV", "#003DA5", "#FFFFFF"};
            case "EuroOil": return new String[]{"EuroOil", "#00539B", "#FFFFFF"};
            case "Tank ONO": return new String[]{"ONO", "#F26522", "#FFFFFF"};
            case "Robin Oil": return new String[]{"Robin", "#E30613", "#FFFFFF"};
            case "Avia": return new String[]{"AVIA", "#E2001A", "#FFFFFF"};
            case "KM-Prona": return new String[]{"KM", "#004B8D", "#FFFFFF"};
            case "Prim": return new String[]{"PRIM", "#009FE3", "#FFFFFF"};
            case "Innogy": return new String[]{"innogy", "#E4002B", "#FFFFFF"};
            case "Eurobit": return new String[]{"Eurobit", "#005A9C", "#FFFFFF"};
            case "Kralupol": return new String[]{"KRALUPOL", "#0072BC", "#FFFFFF"};
            case "Tesco": return new String[]{"Tesco", "#00539F", "#FFFFFF"};
            case "Globus": return new String[]{"Globus", "#E30613", "#FFFFFF"};
            case "Slovnaft": return new String[]{"Slovnaft", "#009A44", "#FFFFFF"};
            case "BP": return new String[]{"BP", "#009900", "#FFFFFF"};
            case "Eni": return new String[]{"Eni", "#FFD200", "#000000"};
            case "Makro": return new String[]{"makro", "#E2001A", "#FFFFFF"};
            case "Top Tank": return new String[]{"TopTank", "#F39200", "#FFFFFF"};
            case "PETRA": return new String[]{"PETRA", "#7B1FA2", "#FFFFFF"};
            case "Zaris": return new String[]{"Zaris", "#00838F", "#FFFFFF"};
            case "Tomegas": return new String[]{"Tomegas", "#EF6C00", "#FFFFFF"};
            case "Hunsgas": return new String[]{"Hunsgas", "#2E7D32", "#FFFFFF"};
            case "Kontakt": return new String[]{"Kontakt", "#1565C0", "#FFFFFF"};
            case "Free1 GAS": return new String[]{"Free1", "#00897B", "#FFFFFF"};
            case "G.A.S.": return new String[]{"G.A.S.", "#C62828", "#FFFFFF"};
            case "Unicorn": return new String[]{"Unicorn", "#5E35B1", "#FFFFFF"};
            case "Bonett": return new String[]{"Bonett", "#00695C", "#FFFFFF"};
            case "Coop": return new String[]{"COOP", "#F9A825", "#000000"};
            // Značky odvozené z názvu stanice (data nemají brand):
            case "Vendys": return new String[]{"Vendys", "#F26522", "#FFFFFF"};
            case "ARMEX": return new String[]{"ARMEX", "#003DA5", "#FFFFFF"};
            case "VENA": return new String[]{"VENA", "#AD1457", "#FFFFFF"};
            case "Silmet": return new String[]{"Silmet", "#00695C", "#FFFFFF"};
            case "Pasoil": return new String[]{"Pasoil", "#4527A0", "#FFFFFF"};
            case "Alitron": return new String[]{"Alitron", "#0277BD", "#FFFFFF"};
            case "W8": return new String[]{"W8", "#37474F", "#FFFFFF"};
            case "VS Petrol": return new String[]{"VS", "#6A1B9A", "#FFFFFF"};
            case "Limitoo": return new String[]{"Limitoo", "#00838F", "#FFFFFF"};
            case "Chemis": return new String[]{"Chemis", "#558B2F", "#FFFFFF"};
            case "AGP": return new String[]{"AGP", "#283593", "#FFFFFF"};
            case "EuroWAG": return new String[]{"EuroWAG", "#C62828", "#FFFFFF"};
            case "Oktan": return new String[]{"Oktan", "#EF6C00", "#FFFFFF"};
            case "Zerogas": return new String[]{"Zerogas", "#2E7D32", "#FFFFFF"};
            case "HOS": return new String[]{"HOS", "#4E342E", "#FFFFFF"};
            case "ČSAD": return new String[]{"ČSAD", "#1565C0", "#FFFFFF"};
            case "F1": return new String[]{"F1", "#B71C1C", "#FFFFFF"};
            case "HDB": return new String[]{"HDB", "#006064", "#FFFFFF"};
            case "ICOM": return new String[]{"ICOM", "#283593", "#FFFFFF"};
            case "Koloc": return new String[]{"Koloc", "#6D4C41", "#FFFFFF"};
            case "Medos": return new String[]{"Medos", "#33691E", "#FFFFFF"};
            case "Oil Team": return new String[]{"OilTeam", "#AD1457", "#FFFFFF"};
            case "Acter": return new String[]{"Acter", "#0277BD", "#FFFFFF"};
            case "Cobalt": return new String[]{"Cobalt", "#1A237E", "#FFFFFF"};
            case "D-Oil": return new String[]{"D-Oil", "#00838F", "#FFFFFF"};
            case "Flaga": return new String[]{"Flaga", "#D84315", "#FFFFFF"};
            case "Herst": return new String[]{"Herst", "#4527A0", "#FFFFFF"};
            case "Nikey": return new String[]{"Nikey", "#00695C", "#FFFFFF"};
            case "Velta": return new String[]{"Velta", "#7B1FA2", "#FFFFFF"};
            case "CS Point": return new String[]{"CS Point", "#37474F", "#FFFFFF"};
            default:
                // Provozovatel z katalogu (včetně ručně nastaveného
                // v detailu) má vlastní odznak z Operators.
                if (Operators.isCatalogue(b)) return Operators.badge(b);
                if (!b.isEmpty()) {
                    String shortName = b.length() > 8 ? b.substring(0, 8) : b;
                    return new String[]{shortName, "#455A64", "#FFFFFF"};
                }
                return new String[]{"PHM", "#78909C", "#FFFFFF"};
        }
    }

    /** Odznak stanice: značka z dat, jinak provozovatel odvozený
     *  z názvu (třeba FILL), jinak obecný PHM. */
    private static String[] badgeForStation(Station st) {
        String brand = effectiveBrand(st);
        if (!brand.isEmpty()) return badgeFor(brand);
        String op = operatorOf(st);
        if (!Operators.UNKNOWN.equals(op) && !Operators.OSTATNI.equals(op)) {
            return Operators.badge(op);
        }
        return badgeFor("");
    }

    /**
     * Značka pro odznak: z dat, nebo odvozená z názvu u častých místních
     * sítí, které v OpenStreetMap nemají brand (Vendys, ARMEX apod.).
     * Vrací "" jen pro skutečně neznámé stanice (obecný odznak PHM).
     */
    private static String effectiveBrand(Station st) {
        if (st.brand != null && !st.brand.trim().isEmpty()) return st.brand;
        return Operators.derivedBrand(st.name);
    }

    private static float badgeTextSize(String label, float baseSp) {
        int len = label.length();
        if (len <= 3) return baseSp;
        if (len <= 5) return baseSp - 1f;
        if (len <= 7) return baseSp - 2.5f;
        return Math.max(9f, baseSp - 3.5f);
    }

    private GradientDrawable badgeBackground(String[] badge) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(badge[1]));
        bg.setCornerRadius(dp(8));
        if (badge.length > 3) {
            // např. MOL: červený odznak se zeleným okrajem (vlastní odznak)
            bg.setStroke(dp(3), Color.parseColor(badge[3]));
        }
        return bg;
    }

    private TextView badgeView(Station st, int widthDp, int heightDp, float sizeSp) {
        String[] badge = badgeForStation(st);
        TextView tv = text(badge[0], badgeTextSize(badge[0], sizeSp),
                Color.parseColor(badge[2]), true);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(3), dp(5), dp(3), 0);
        tv.setBackground(badgeBackground(badge));
        tv.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), dp(heightDp)));
        return tv;
    }

    private static class RowHolder {
        TextView badge;
        TextView star;
        TextView name;
        TextView address;
        TextView distance;
        LinearLayout fuelBadges;
        TextView routeInfo;
        TextView hours;
        TextView age;
        TextView price;
        TextView priceLabel;
        TextView price2;
    }

    private class StationAdapter extends ArrayAdapter<Station> {
        StationAdapter() {
            super(MainActivity.this, 0, displayedStations);
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Station st = displayedStations.get(position);
            RowHolder h;
            LinearLayout row;
            if (convertView != null && convertView.getTag() instanceof RowHolder) {
                row = (LinearLayout) convertView;
                h = (RowHolder) convertView.getTag();
            } else {
                row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(8), dp(5), dp(8), dp(5));
                row.setMinimumHeight(dp(66));
                h = new RowHolder();

                FrameLayout badgeWrap = new FrameLayout(MainActivity.this);
                LinearLayout.LayoutParams bwp = new LinearLayout.LayoutParams(
                        dp(58), dp(46));
                bwp.rightMargin = dp(8);
                badgeWrap.setLayoutParams(bwp);
                h.badge = badgeView(st, 58, 46, 13);
                badgeWrap.addView(h.badge);
                // Malá hvězdička jen v rohu odznaku, nepřekrývá jeho text.
                h.star = text("☆", 14, C_GREY, true);
                h.star.setPadding(dp(5), dp(3), dp(7), dp(6));
                h.star.setContentDescription("Oblíbená stanice");
                FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
                slp.leftMargin = -dp(5);
                slp.topMargin = -dp(5);
                h.star.setLayoutParams(slp);
                badgeWrap.addView(h.star);
                row.addView(badgeWrap);

                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                h.name = text("", 15, C_TEXT, true);
                h.name.setSingleLine(true);
                h.name.setEllipsize(TextUtils.TruncateAt.END);
                texts.addView(h.name);
                h.address = text("", 12.5f, C_GREY, false);
                h.address.setSingleLine(true);
                h.address.setEllipsize(TextUtils.TruncateAt.END);
                texts.addView(h.address);
                LinearLayout meta = new LinearLayout(MainActivity.this);
                meta.setOrientation(LinearLayout.HORIZONTAL);
                meta.setGravity(Gravity.CENTER_VERTICAL);
                h.distance = text("", 12.5f, C_TEXT, false);
                meta.addView(h.distance);
                h.fuelBadges = new LinearLayout(MainActivity.this);
                h.fuelBadges.setOrientation(LinearLayout.HORIZONTAL);
                meta.addView(h.fuelBadges);
                texts.addView(meta);
                h.routeInfo = text("", 12, C_ORANGE, false);
                h.routeInfo.setSingleLine(true);
                h.routeInfo.setEllipsize(TextUtils.TruncateAt.END);
                h.routeInfo.setVisibility(View.GONE);
                texts.addView(h.routeInfo);
                row.addView(texts);

                LinearLayout priceCol = new LinearLayout(MainActivity.this);
                priceCol.setOrientation(LinearLayout.VERTICAL);
                priceCol.setGravity(Gravity.END);
                // Pevná šířka sloupce ceny, aby se nic neořezávalo u okraje.
                LinearLayout.LayoutParams pcp = new LinearLayout.LayoutParams(
                        dp(112), ViewGroup.LayoutParams.WRAP_CONTENT);
                pcp.leftMargin = dp(6);
                priceCol.setLayoutParams(pcp);
                h.age = text("", 11, C_GREY, false);
                h.age.setGravity(Gravity.END);
                h.age.setSingleLine(true);
                priceCol.addView(h.age);
                h.price = text("", 21, C_GREEN, true);
                h.price.setGravity(Gravity.END);
                h.price.setSingleLine(true);
                priceCol.addView(h.price);
                h.priceLabel = text("", 9.5f, C_GREY, false);
                h.priceLabel.setGravity(Gravity.END);
                h.priceLabel.setSingleLine(true);
                priceCol.addView(h.priceLabel);
                h.price2 = text("", 12, C_GREEN, false);
                h.price2.setGravity(Gravity.END);
                h.price2.setSingleLine(true);
                h.price2.setVisibility(View.GONE);
                priceCol.addView(h.price2);
                h.hours = text("", 10, C_GREY, true);
                h.hours.setGravity(Gravity.END);
                h.hours.setSingleLine(true);
                priceCol.addView(h.hours);
                row.addView(priceCol);
                row.setTag(h);
            }

            String[] badge = badgeForStation(st);
            h.badge.setText(badge[0]);
            h.badge.setTextSize(badgeTextSize(badge[0], 13));
            h.badge.setTextColor(Color.parseColor(badge[2]));
            h.badge.setBackground(badgeBackground(badge));

            boolean fav = favourites.contains(st.id);
            h.star.setText(fav ? "★" : "☆");
            h.star.setTextColor(fav ? C_ORANGE : C_GREY);
            h.star.setOnClickListener(v -> toggleFavourite(st));

            h.name.setText(st.name);
            h.address.setText(shortAddress(st.address));
            h.address.setVisibility(st.address.isEmpty() ? View.GONE : View.VISIBLE);
            h.distance.setText(formatDistance(st.distanceM));
            RoutePlanner.Hit routeHit = currentTab == TAB_ROUTE && !searchMode
                    ? routeHits.get(st.id) : null;
            if (routeHit != null) {
                h.routeInfo.setText("na trase "
                        + String.format(CS, "%.0f km", routeHit.alongM / 1000.0)
                        + " · zajížďka cca "
                        + String.format(CS, "%.1f km", routeHit.detourM() / 1000.0));
                h.routeInfo.setVisibility(View.VISIBLE);
            } else {
                h.routeInfo.setVisibility(View.GONE);
            }

            // Pod názvem stanice (nastavení "Pod názvem stanice
            // zobrazovat"): výchozí jsou ikony známých služeb (WC,
            // vysavač, kompresor, AdBlue…), volitelně typy paliv, obojí,
            // nebo nic. Chybějící služba = neznámá, ne "nemá" – když
            // žádná známá není, neukazuje se nic (žádné falešné ikony).
            // Kolik ikon se vejde, se počítá ze šířky displeje: řádek
            // má odznak značky 58 dp + mezery, sloupec ceny 112 dp a
            // text vzdálenosti; na telefonu ~360 dp zbývá na ikony
            // zhruba 110–130 dp, tedy typicky 3–4 ikony po ~30 dp.
            // Strop je 6 ikon (širší displej / kratší vzdálenost).
            h.fuelBadges.removeAllViews();
            // [popisek, barva pozadí nebo null pro palivo, barva textu]
            List<String[]> badges = new ArrayList<>();
            if (setRowInfo == 0 || setRowInfo == 2) {
                for (String code : setRowServiceOrder) {
                    if (setRowServices.contains(code) && hasService(st, code)) {
                        String[] def = serviceDef(code);
                        badges.add(new String[]{def[1], def[3], def[4],
                                def[2], def[0]});
                    }
                }
            }
            if (setRowInfo == 1 || setRowInfo == 2) {
                for (String code : offeredFuelCodes(st)) {
                    Fuels.Fuel fuel = Fuels.byCode(code);
                    if (fuel != null) {
                        badges.add(new String[]{fuel.shortLabel, fuel.bg,
                                fuel.fg, "Palivo " + fuel.name});
                    }
                }
            }
            float scaled = getResources().getDisplayMetrics().scaledDensity;
            android.graphics.Paint measure = new android.graphics.Paint();
            measure.setTextSize(12.5f * scaled);
            measure.setTypeface(android.graphics.Typeface.DEFAULT);
            float distW = measure.measureText(h.distance.getText().toString());
            float availPx = getResources().getDisplayMetrics().widthPixels
                    - dp(8 + 58 + 8 + 6 + 112 + 8) - distW;
            measure.setTextSize(9.5f * scaled);
            measure.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            float usedPx = 0;
            int shown = 0;
            for (String[] b : badges) {
                if (shown >= 6) break;
                boolean service = b.length > 4;
                // Ikona služby má pevnou šířku pilulky, palivo text.
                float w = service ? dp(34)
                        : measure.measureText(b[0]) + dp(14);
                if (shown > 0 && usedPx + w > availPx) break;
                usedPx += w;
                shown++;
                View fb;
                if (service) {
                    fb = serviceBadgeView(serviceDef(b[4]));
                } else {
                    TextView tv = text(b[0], 9.5f,
                            Color.parseColor(b[2]), true);
                    tv.setGravity(Gravity.CENTER);
                    tv.setSingleLine(true);
                    tv.setPadding(dp(5), dp(1), dp(5), dp(1));
                    GradientDrawable fbg = new GradientDrawable();
                    fbg.setColor(Color.parseColor(b[1]));
                    fbg.setCornerRadius(dp(9));
                    tv.setBackground(fbg);
                    tv.setContentDescription(b.length > 3 ? b[3] : b[0]);
                    fb = tv;
                }
                LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                        service ? dp(30)
                                : ViewGroup.LayoutParams.WRAP_CONTENT,
                        service ? dp(21)
                                : ViewGroup.LayoutParams.WRAP_CONTENT);
                flp.leftMargin = dp(4);
                fb.setLayoutParams(flp);
                h.fuelBadges.addView(fb);
            }
            String[] status = rowStatus(openStatus(st));
            h.hours.setText(status[0]);
            h.hours.setTextColor(Color.parseColor(status[1]));
            h.hours.setVisibility(View.VISIBLE);
            // Stav se nesmí oříznout zleva ("evřeno do 20:00"): když je
            // text při Markově měřítku písma širší než sloupec, zmenši ho.
            fitTextSize(h.hours, 10f, dp(112));

            LocalPrice lp = priceFor(st);
            if (lp != null) {
                h.age.setText(sourceAgeLabel(lp));
                h.price.setText(PriceParser.formatPrice(lp.price));
                h.price.setTextColor(C_GREEN);
                h.priceLabel.setText(lp.label
                        + ("EUR".equals(lp.currency) ? " €" : ""));
            } else {
                h.age.setText("");
                h.price.setText("--.--");
                h.price.setTextColor(C_DIM);
                h.priceLabel.setText(fuelLabel(setPrimaryFuel));
            }
            if (setSecondaryEnabled) {
                LocalPrice lp2 = priceFor(st, setSecondaryFuel);
                h.price2.setVisibility(View.VISIBLE);
                if (lp2 != null) {
                    String status2 = priceStatusLabel(lp2);
                    h.price2.setText(PriceParser.formatPrice(lp2.price)
                            + " · " + lp2.label
                            + ("EUR".equals(lp2.currency) ? " €" : "")
                            + (lp2.community ? " · komunita" : "")
                            + (status2.isEmpty()
                                    ? "" : " · " + status2));
                    h.price2.setTextColor(C_GREEN);
                } else {
                    h.price2.setText("--.-- · " + fuelLabel(setSecondaryFuel));
                    h.price2.setTextColor(C_DIM);
                }
            } else {
                h.price2.setVisibility(View.GONE);
            }
            return row;
        }
    }

    // ------------------------------------------- detail stanice (v0.5.0)
    // Podržení stanice v seznamu otevře detail/editaci ve stylu, jaký
    // si Marek přál: mapa nahoře, sekce upravitelné klepnutím,
    // paliva s cenami. Úpravy se ukládají místně ke stanici (override),
    // původní offline databáze se nemění.

    private void loadOverrides() {
        try {
            String json = getSharedPreferences("station_overrides", MODE_PRIVATE)
                    .getString("json", "{}");
            stationOverrides = new JSONObject(json);
        } catch (Exception e) {
            stationOverrides = new JSONObject();
        }
    }

    private void persistOverrides() {
        getSharedPreferences("station_overrides", MODE_PRIVATE).edit()
                .putString("json", stationOverrides.toString()).apply();
    }

    private void captureBase(Station st) {
        st.baseName = st.name;
        st.baseBrand = st.brand;
        st.baseAddress = st.address;
        st.baseOpeningHours = st.openingHours;
        st.baseFuels = st.fuels;
        st.baseServices = st.services;
    }

    private static String csvFromJsonArray(JSONArray arr) {
        if (arr == null) return "";
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            String v = arr.optString(i);
            if (!v.isEmpty()) parts.add(v);
        }
        return String.join(",", parts);
    }

    private void applyEditFields(Station st, JSONObject fields) {
        if (fields == null) return;
        if (fields.has("name")) st.name = fields.optString("name");
        if (fields.has("brand")) st.brand = fields.optString("brand");
        if (fields.has("address")) st.address = fields.optString("address");
        if (fields.has("opening_hours")) {
            st.openingHours = fields.optString("opening_hours");
        }
        if (fields.has("fuels")) {
            st.fuels = Fuels.normalizeCsv(
                    csvFromJsonArray(fields.optJSONArray("fuels")));
            st.fuelsEdited = true;
        }
        if (fields.has("services")) {
            st.services = csvFromJsonArray(
                    fields.optJSONArray("services"));
            st.servicesEdited = true;
        }
    }

    private boolean hasPendingEdit(String stationId) {
        synchronized (queueLock) {
            for (int i = 0; i < editQueue.length(); i++) {
                JSONObject q = editQueue.optJSONObject(i);
                if (q != null && stationId != null
                        && stationId.equals(q.optString("stationId"))
                        && "pending".equals(q.optString("status"))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Složí údaje stanice: offline databáze -> komunitní úprava ->
     * místní úprava. Přednost: neodeslaná místní úprava vyhrává
     * vždy, jinak novější z místní a komunitní (CommunityLogic).
     * Při vypnuté komunitě se komunitní úpravy neuplatní.
     */
    private void applyOverride(Station st) {
        st.name = st.baseName;
        st.brand = st.baseBrand;
        st.address = st.baseAddress;
        st.openingHours = st.baseOpeningHours;
        st.fuels = st.baseFuels;
        st.services = st.baseServices;
        st.fuelsEdited = false;
        st.servicesEdited = false;
        st.editSource = "";
        JSONObject ov = st.id == null ? null
                : stationOverrides.optJSONObject(st.id);
        JSONObject comm = null;
        long commTs = 0;
        if (setCommunity && st.id != null) {
            synchronized (communityEdits) {
                comm = communityEdits.get(st.id);
            }
            if (comm != null) commTs = comm.optLong("editedAt") * 1000L;
        }
        long localTs = ov == null ? 0 : ov.optLong("ts");
        boolean localPending = hasPendingEdit(st.id)
                || (detailDirty && detailStation == st);
        boolean localWins = CommunityLogic.localEditWins(
                localTs, commTs, localPending);
        if (comm != null) {
            applyEditFields(st, comm.optJSONObject("fields"));
            st.editSource = "komunita";
        }
        if (ov != null && (localWins || comm == null)) {
            if (ov.has("name")) st.name = ov.optString("name");
            if (ov.has("brand")) st.brand = ov.optString("brand");
            if (ov.has("address")) st.address = ov.optString("address");
            if (ov.has("oh")) st.openingHours = ov.optString("oh");
            if (ov.has("fuels")) {
                st.fuels = Fuels.normalizeCsv(ov.optString("fuels"));
                st.fuelsEdited = true;
            }
            if (ov.has("services")) {
                st.services = ov.optString("services");
                st.servicesEdited = true;
            }
            if (localTs > 0 || localPending) st.editSource = "telefon";
        } else if (ov != null) {
            // Komunitní úprava je novější; místní doplní jen to,
            // co v komunitní není (paliva/služby po ruční úpravě).
            JSONObject fields = comm == null ? null
                    : comm.optJSONObject("fields");
            if (ov.has("fuels") && (fields == null
                    || !fields.has("fuels"))) {
                st.fuels = Fuels.normalizeCsv(ov.optString("fuels"));
                st.fuelsEdited = true;
            }
            if (ov.has("services") && (fields == null
                    || !fields.has("services"))) {
                st.services = ov.optString("services");
                st.servicesEdited = true;
            }
        }
        if (ov != null) {
            if (ov.has("note")) st.note = ov.optString("note");
            if (ov.has("lat")) st.lat = ov.optDouble("lat", st.lat);
            if (ov.has("lon")) st.lon = ov.optDouble("lon", st.lon);
        }
        st.statusCache = null;
        st.searchKey = normalize(st.name + " " + st.brand + " "
                + operatorOf(st) + " " + st.address);
    }

    private void saveOverride(Station st) {
        saveOverride(st, false);
    }

    private void saveOverride(Station st, boolean stampEdit) {
        if (st.id == null || st.id.isEmpty()) return;
        try {
            JSONObject ov = new JSONObject();
            JSONObject old = stationOverrides.optJSONObject(st.id);
            if (stampEdit) ov.put("ts", System.currentTimeMillis());
            else if (old != null && old.has("ts")) {
                ov.put("ts", old.optLong("ts"));
            }
            ov.put("name", st.name);
            ov.put("brand", st.brand);
            ov.put("address", st.address);
            ov.put("oh", st.openingHours);
            // Paliva ukládej jen po ruční úpravě, aby se AdBlue mohlo
            // dál odvozovat ze služeb v databázi.
            if (st.fuelsEdited) ov.put("fuels", Fuels.normalizeCsv(st.fuels));
            // Služby ukládej jen po ruční úpravě, aby budoucí aktualizace
            // databáze mohla doplnit nové údaje z OSM.
            if (st.servicesEdited) ov.put("services", st.services);
            ov.put("note", st.note);
            ov.put("lat", st.lat);
            ov.put("lon", st.lon);
            stationOverrides.put(st.id, ov);
            persistOverrides();
        } catch (JSONException ignored) {
        }
        st.searchKey = normalize(st.name + " " + st.brand + " "
                + operatorOf(st) + " " + st.address);
        updateDistances();
        refreshList();
    }

    private void markDetailDirty() {
        detailDirty = true;
        if (detailSend != null) detailSend.setTextColor(
                lightTheme ? 0xFFBF360C : C_ORANGE);
    }

    /** Uloží snímek aktuálního (odeslaného) stavu stanice. */
    private void captureDetailSnapshot(Station st) {
        try {
            JSONObject snap = new JSONObject();
            snap.put("name", st.name);
            snap.put("brand", st.brand);
            snap.put("address", st.address);
            snap.put("oh", st.openingHours);
            snap.put("fuels", st.fuels);
            snap.put("fuelsEdited", st.fuelsEdited);
            snap.put("services", st.services);
            snap.put("servicesEdited", st.servicesEdited);
            snap.put("note", st.note);
            snap.put("lat", st.lat);
            snap.put("lon", st.lon);
            detailSnapshot = snap;
        } catch (JSONException ignored) {
            detailSnapshot = null;
        }
        JSONObject ov = st.id == null ? null
                : stationOverrides.optJSONObject(st.id);
        detailSnapshotOverride = ov == null ? null : ov.toString();
        detailSnapshotId = st.id;
    }

    /** Zahodí neodeslané změny: vrátí stanici i uloženou úpravu
     *  do stavu ze snímku při otevření detailu / po ODESLAT. */
    private void discardDetailChanges(Station st) {
        if (detailSnapshot != null && st.id != null
                && st.id.equals(detailSnapshotId)) {
            st.name = detailSnapshot.optString("name");
            st.brand = detailSnapshot.optString("brand");
            st.address = detailSnapshot.optString("address");
            st.openingHours = detailSnapshot.optString("oh");
            st.fuels = detailSnapshot.optString("fuels");
            st.fuelsEdited = detailSnapshot.optBoolean("fuelsEdited");
            st.services = detailSnapshot.optString("services");
            st.servicesEdited =
                    detailSnapshot.optBoolean("servicesEdited");
            st.note = detailSnapshot.optString("note");
            st.lat = detailSnapshot.optDouble("lat", st.lat);
            st.lon = detailSnapshot.optDouble("lon", st.lon);
            st.statusCache = null;
            try {
                if (detailSnapshotOverride == null) {
                    stationOverrides.remove(st.id);
                } else {
                    stationOverrides.put(st.id,
                            new JSONObject(detailSnapshotOverride));
                }
                persistOverrides();
            } catch (JSONException ignored) {
            }
            applyOverride(st);
            updateDistances();
        }
        detailDirty = false;
    }

    /** Zpět z detailu: bez změn rovnou zavře, s neodeslanými
     *  změnami se nejdřív zeptá (Marek 13. 12. 2026). */
    private void requestCloseDetail() {
        final Station st = detailStation;
        if (st == null || !detailDirty) {
            closeDetail();
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Neuložené změny")
                .setMessage("Změny stanice nejsou odeslané tlačítkem "
                        + "ODESLAT. Uložit a odeslat je do komunity, "
                        + "nebo zahodit?")
                .setPositiveButton("Uložit", (d, w) -> {
                    detailDirty = false;
                    closeDetail();
                    confirmStationEdit(st);
                })
                .setNegativeButton("Zahodit změny", (d, w) -> {
                    discardDetailChanges(st);
                    closeDetail();
                    sendNotice("Změny zahozeny",
                            "Neodeslané změny stanice byly zahozeny.",
                            C_ORANGE, 5000);
                })
                .setNeutralButton("Zůstat", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    private void closeDetail() {
        detailStation = null;
        detailDirty = false;
        detailSend = null;
        detailSnapshot = null;
        detailSnapshotOverride = null;
        detailSnapshotId = null;
        if (detailReturnToMap && mapOpen) {
            detailReturnToMap = false;
            showMap();
            return;
        }
        detailReturnToMap = false;
        setContentView(mainRoot);
        refreshList();
    }

    private static String dms(double value, boolean lat) {
        String hemi = lat ? (value >= 0 ? "N" : "S") : (value >= 0 ? "E" : "W");
        double a = Math.abs(value);
        int deg = (int) a;
        double minFull = (a - deg) * 60;
        int min = (int) minFull;
        double sec = (minFull - min) * 60;
        return String.format(CS, "%d° %d' %.3f\" %s", deg, min, sec, hemi);
    }

    /** Tlačítko Zpět místo šipky (Marek 15. 12. 2026): zaoblené,
     *  viditelné, velká dotyková plocha, text roste s písmem. */
    private TextView backButton(View.OnClickListener listener) {
        TextView back = text("Zpět", 16, C_TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setMinWidth(dp(88));
        back.setMinHeight(dp(48));
        back.setPadding(dp(16), dp(10), dp(16), dp(10));
        GradientDrawable bg = rounded(
                lightTheme ? 0x26000000 : 0x33FFFFFF, 24);
        bg.setStroke(dp(1), lightTheme ? 0x66000000 : 0x66FFFFFF);
        back.setBackground(bg);
        back.setClickable(true);
        back.setFocusable(true);
        back.setContentDescription("Zpět");
        back.setOnClickListener(listener);
        return back;
    }

    /** Horní pruh: tlačítko Zpět vlevo, nadpis uprostřed, akce vpravo.
     *  Bez pravých akcí drží stejně široká mezera nadpis přesně
     *  uprostřed; s akcemi je nadpis uprostřed volného místa. */
    private LinearLayout topBar(String title, float titleSizeSp,
            View.OnClickListener backListener, View right) {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(C_TOP);
        top.setPadding(dp(8), 0, dp(8), 0);
        // Pevná výška 64 dp: pruh se nikdy nesmí roztáhnout přes
        // obrazovku (chyba v0.10.11/v0.10.12, Marek 15. 12. 2026).
        // WRAP_CONTENT nestačilo v celoobrazovkovém dialogu
        // Nastavení, proto má pruh výšku danou číslem.
        top.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));
        TextView back = backButton(backListener);
        back.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        top.addView(back);
        TextView titleView = text(title, titleSizeSp, C_TEXT, false);
        titleView.setGravity(Gravity.CENTER);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setPadding(dp(6), 0, dp(6), 0);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(titleView);
        if (right != null) {
            right.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
            top.addView(right);
        } else {
            View spacer = new View(this);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(dp(88),
                    dp(48)));
            top.addView(spacer);
        }
        return top;
    }

    private void showStationDetail(final Station st) {
        // Snímek jen při čerstvém otevření jiné stanice; překreslení
        // téhož detailu po úpravě snímek nesmí přepsat.
        if (st.id == null || !st.id.equals(detailSnapshotId)) {
            detailDirty = false;
            captureDetailSnapshot(st);
        }
        detailStation = st;
        downloadStationPrices(st);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);

        // Horní pruh: tlačítko Zpět, název stanice uprostřed,
        // ODESLAT a hvězdička vpravo.
        LinearLayout topRight = new LinearLayout(this);
        topRight.setOrientation(LinearLayout.HORIZONTAL);
        topRight.setGravity(Gravity.CENTER_VERTICAL);
        detailSend = text("ODESLAT", 14, detailDirty
                ? (lightTheme ? 0xFFBF360C : C_ORANGE) : C_TOP_DIM, true);
        detailSend.setPadding(dp(10), dp(10), dp(6), dp(10));
        detailSend.setOnClickListener(v -> {
            boolean wasDirty = detailDirty;
            detailDirty = false;
            detailSend.setTextColor(C_TOP_DIM);
            if (wasDirty) {
                confirmStationEdit(st);
                captureDetailSnapshot(st);
            } else {
                sendNotice("Úpravy stanice",
                        "Není co odesílat – nic se nezměnilo.",
                        C_ORANGE, 5000);
            }
        });
        topRight.addView(detailSend);
        final TextView star = text(favourites.contains(st.id) ? "★" : "☆", 24,
                favourites.contains(st.id) ? C_ORANGE : C_TEXT, true);
        star.setPadding(dp(8), dp(6), dp(4), dp(6));
        star.setContentDescription("Oblíbená stanice");
        star.setOnClickListener(v -> {
            toggleFavourite(st);
            boolean fav = favourites.contains(st.id);
            star.setText(fav ? "★" : "☆");
            star.setTextColor(fav ? C_ORANGE : C_TEXT);
        });
        topRight.addView(star);
        root.addView(topBar(st.name.isEmpty() ? "Čerpací stanice" : st.name,
                18, v -> requestCloseDetail(), topRight));

        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(12), dp(14), dp(20));

        // Mapa (vlastní, dlaždice OpenStreetMap)
        FrameLayout mapWrap = new FrameLayout(this);
        mapWrap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(250)));
        final OsmMapView map = new OsmMapView(st);
        mapWrap.addView(map, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout zoomCol = new LinearLayout(this);
        zoomCol.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams zlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL);
        zlp.rightMargin = dp(8);
        zoomCol.setLayoutParams(zlp);
        zoomCol.addView(mapButton("◎", v -> map.recenter()));
        zoomCol.addView(mapButton("+", v -> map.zoomBy(1)));
        zoomCol.addView(mapButton("−", v -> map.zoomBy(-1)));
        mapWrap.addView(zoomCol);
        box.addView(mapWrap);

        // Stav otevřeno/zavřeno právě teď
        OpeningHours.Result status = openStatus(st);
        String[] statusLine = detailStatus(status);
        TextView statusView = text(statusLine[0], 17,
                Color.parseColor(statusLine[1]), true);
        statusView.setPadding(0, dp(12), 0, 0);
        box.addView(statusView);

        // Sekce upravitelné klepnutím na hodnotu (bez tužek). GPS
        // souřadnice a Poznámka v detailu nejsou
        // (Marek je 13. 12. 2026 nechal zrušit); uložená data úprav
        // zůstávají v telefonu beze změny, jen se nezobrazují.
        String addrLine = st.address.isEmpty() ? "Adresa není v datech" : st.address;
        String operator = operatorOf(st);
        String addrSub = "Provozovatel: " + (Operators.UNKNOWN.equals(operator)
                ? "neznámý" : operator)
                + (st.name.isEmpty() ? "" : " · " + st.name);
        box.addView(detailSection("Adresa/Provozovatel", addrLine, addrSub,
                v -> editAddress(st)));

        // Otevírací doba jako ikony dnů Po–Ne (Marek 13. 12. 2026:
        // "u otevírací doby to dej do ikon"). Klepnutí na den otevře
        // ikonový editor s tímto dnem vybraným.
        box.addView(hoursSection(st, null));

        // Paliva jako ikony (Marek 13. 12. 2026: "ty paliva na
        // stanici dej taky do ikon"): barevné kruhy 95/98/100/D/
        // LPG/CNG, klepnutí palivo rovnou přidá/odebere. Pod ikonou
        // je poslední místní cena se stářím.
        LinearLayout fuelsHead = new LinearLayout(this);
        fuelsHead.setOrientation(LinearLayout.HORIZONTAL);
        fuelsHead.setGravity(Gravity.CENTER_VERTICAL);
        fuelsHead.setPadding(0, dp(16), 0, dp(2));
        TextView fuelsLabel = text("Paliva", 13, C_DIM, false);
        fuelsLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        fuelsHead.addView(fuelsLabel);
        box.addView(fuelsHead);
        TextView fuelsHint = text(offeredFuelCodes(st).isEmpty()
                ? "Paliva nejsou v datech – klepnutím na ikonu je doplníš."
                : "Klepnutím na ikonu palivo přidáš nebo odebereš.",
                13, C_DIM, false);
        fuelsHint.setPadding(0, dp(2), 0, dp(4));
        box.addView(fuelsHint);
        // Celý katalog paliv (35) jako ikony; detail je v ScrollView,
        // takže mřížka roluje spolu s ním.
        for (int rowStart = 0; rowStart < Fuels.ALL.length; rowStart += 3) {
            LinearLayout gridRow = new LinearLayout(this);
            gridRow.setOrientation(LinearLayout.HORIZONTAL);
            gridRow.setPadding(0, dp(6), 0, dp(2));
            for (int i = rowStart;
                    i < Math.min(rowStart + 3, Fuels.ALL.length); i++) {
                gridRow.addView(fuelCell(st, Fuels.ALL[i].code));
            }
            box.addView(gridRow);
        }

        // Komunitní ceny stanice s hodnocením (v0.9.0).
        box.addView(communitySection(st));

        // Nahlášení obsahu v úpravě stanice není (v0.10.27,
        // přání Marka); zůstává v menu při podržení stanice
        // a u konkrétní komunitní ceny výše.

        // Služby – mřížka barevných kruhů jako na Markově fotce.
        // Barevné = v datech (nebo ručně doplněné), šedé = neznámé.
        LinearLayout svcHead = new LinearLayout(this);
        svcHead.setOrientation(LinearLayout.HORIZONTAL);
        svcHead.setGravity(Gravity.CENTER_VERTICAL);
        svcHead.setPadding(0, dp(18), 0, dp(2));
        TextView svcLabel = text("Služby", 13, C_DIM, false);
        svcLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        svcHead.addView(svcLabel);
        box.addView(svcHead);
        TextView svcHint = text("Klepnutím na ikonu službu přidáš nebo "
                + "odebereš.", 13, C_DIM, false);
        svcHint.setPadding(0, dp(2), 0, dp(4));
        box.addView(svcHint);
        boolean anyService = false;
        for (String[] def : SERVICES) {
            if (hasService(st, def[0])) { anyService = true; break; }
        }
        if (!anyService) {
            TextView noneSvc = text("Služby nejsou v datech – šedé ikony "
                    + "neznamenají, že je stanice nemá.", 13, C_DIM, false);
            noneSvc.setPadding(0, dp(2), 0, dp(6));
            box.addView(noneSvc);
        }
        for (int rowStart = 0; rowStart < SERVICES.length; rowStart += 4) {
            LinearLayout gridRow = new LinearLayout(this);
            gridRow.setOrientation(LinearLayout.HORIZONTAL);
            gridRow.setPadding(0, dp(6), 0, dp(2));
            for (int i = rowStart; i < Math.min(rowStart + 4, SERVICES.length); i++) {
                gridRow.addView(serviceCell(st, SERVICES[i]));
            }
            box.addView(gridRow);
        }

        // v0.9.4 (Marek): v editaci stanice nejsou tlačítka Zadat
        // ceny / Vyfotit totem / Navigovat. Ceny se zadávají
        // klepnutím na stanici v seznamu, navigace je na mapě.
        String editSrc = "komunita".equals(st.editSource)
                ? "Úpravy: komunita. "
                : "telefon".equals(st.editSource)
                        ? "Úpravy: tento telefon. " : "";
        String commStation = st.id != null
                && st.id.startsWith("community:")
                ? "Stanici přidal uživatel komunity. " : "";
        TextView attrib = text("Mapa: Powered by Geoapify | © OpenStreetMap contributors. "
                + commStation + editSrc
                + (setCommunity
                        ? "Úpravy stanice i ceny se odesílají "
                                + "na komunitní server."
                        : "Komunita je vypnutá; úpravy i ceny zůstávají "
                                + "jen v tomto telefonu."),
                11, C_DIM, false);
        attrib.setPadding(0, dp(14), 0, 0);
        box.addView(attrib);

        scroll.addView(box);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private TextView mapButton(String label, View.OnClickListener action) {
        TextView b = text(label, 20, Color.BLACK, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(0xE6FFFFFF, 6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(42));
        lp.topMargin = dp(6);
        b.setLayoutParams(lp);
        b.setOnClickListener(action);
        return b;
    }

    /** Šipka naznačující, že klepnutím na sekci se otevře úprava. */
    private TextView chevron() {
        TextView p = text("›", 26, C_DIM, false);
        p.setPadding(dp(14), dp(2), dp(4), dp(2));
        p.setContentDescription("Upravit klepnutím");
        return p;
    }

    private View detailSection(String label, String value, String sub,
                               View.OnClickListener edit) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(14), 0, dp(2));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        texts.addView(text(label, 13, C_DIM, false));
        TextView val = text(value, 17, C_TEXT, true);
        val.setPadding(0, dp(1), 0, 0);
        texts.addView(val);
        if (sub != null && !sub.isEmpty()) {
            texts.addView(text(sub, 13, C_GREY, false));
        }
        row.addView(texts);
        row.addView(chevron());
        row.setOnClickListener(edit);
        return row;
    }

    /** Nabízená paliva stanice (kódy katalogu): z databáze/úpravy,
     *  AdBlue se odvozuje i ze služby, dokud uživatel paliva ručně
     *  neupraví. */
    private static java.util.LinkedHashSet<String> offeredFuelCodes(Station st) {
        java.util.LinkedHashSet<String> set =
                new java.util.LinkedHashSet<>(Fuels.parseCsv(st.fuels));
        if (!st.fuelsEdited && hasService(st, "ADBLUE")) set.add("adblue");
        java.util.LinkedHashSet<String> ordered =
                new java.util.LinkedHashSet<>();
        for (Fuels.Fuel fuel : Fuels.ALL) {
            if (set.contains(fuel.code)) ordered.add(fuel.code);
        }
        return ordered;
    }

    private static boolean hasFuel(Station st, String code) {
        return offeredFuelCodes(st).contains(Fuels.normalizeCode(code));
    }

    /** Buňka mřížky paliv: barevný kruh + název + cena; šedá =
     *  palivo se nenabízí. Klepnutí palivo rovnou přidá/odebere. */
    private View fuelCell(final Station st, final String code) {
        final Fuels.Fuel fuel = Fuels.byCode(code);
        boolean offered = hasFuel(st, code);
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView circle = text(fuel.shortLabel,
                fuel.shortLabel.length() > 3 ? 11
                        : fuel.shortLabel.length() > 2 ? 13 : 16,
                offered ? Color.parseColor(fuel.fg) : C_DIM, true);
        circle.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(offered ? Color.parseColor(fuel.bg) : C_INACTIVE);
        if (offered && "#212121".equals(fuel.bg)) bg.setStroke(dp(1), C_GREY);
        circle.setBackground(bg);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(54), dp(54));
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        circle.setLayoutParams(clp);
        circle.setContentDescription(fuel.name
                + (offered ? "" : " – nenabízí se"));
        cell.addView(circle);
        final TextView label = text(fuel.name, 11,
                offered ? C_TEXT : C_DIM, false);
        label.setGravity(Gravity.CENTER);
        label.setPadding(dp(2), dp(3), dp(2), 0);
        cell.addView(label);
        LocalPrice lp = priceFor(st, code);
        TextView price = text(lp != null
                ? PriceParser.formatPrice(lp.price)
                        + ("EUR".equals(lp.currency) ? " €" : "")
                : "--.--", 14, lp != null ? C_GREEN : C_DIM, true);
        price.setGravity(Gravity.CENTER);
        cell.addView(price);
        if (lp != null) {
            TextView age = text(sourceAgeLabel(lp), 11, C_GREY, false);
            age.setGravity(Gravity.CENTER);
            cell.addView(age);
        }
        cell.setOnClickListener(v -> {
            java.util.LinkedHashSet<String> set = offeredFuelCodes(st);
            boolean now = !set.contains(code);
            if (now) set.add(code); else set.remove(code);
            st.fuels = Fuels.toCsv(set);
            st.fuelsEdited = true;
            // Pracovní stanice z formuláře přidání (draft:) se
            // ukládá až tlačítkem Přidat stanici, ne jako override.
            if (!isDraftStation(st)) {
                saveOverride(st);
                markDetailDirty();
            }
            GradientDrawable nbg = new GradientDrawable();
            nbg.setShape(GradientDrawable.OVAL);
            nbg.setColor(now ? Color.parseColor(fuel.bg) : C_INACTIVE);
            if (now && "#212121".equals(fuel.bg)) nbg.setStroke(dp(1), C_GREY);
            circle.setBackground(nbg);
            circle.setTextColor(now ? Color.parseColor(fuel.fg) : C_DIM);
            label.setTextColor(now ? C_TEXT : C_DIM);
            toast(fuel.name + (now ? " – přidáno" : " – odebráno"));
        });
        return cell;
    }

    // ---- úpravy detailu (místní override) ----

    private LinearLayout dialogBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(16));
        return box;
    }

    private void editDialog(String title, LinearLayout box, Runnable onSave) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title).setView(box)
                .setPositiveButton("Uložit", (d, w) -> onSave.run())
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    private void afterEdit(Station st) {
        saveOverride(st);
        markDetailDirty();
        showStationDetail(st);
        sendNotice("Změna čeká na odeslání",
                "Změna je zatím jen v tomto telefonu. "
                        + "Potvrď ji tlačítkem ODESLAT nahoře.",
                C_ORANGE, 6000);
    }

    private void editCoords(final Station st) {
        LinearLayout box = dialogBox();
        box.addView(text("Zeměpisná šířka (např. 50.73402)", 14, C_GREY, false));
        final EditText latF = darkField("50.73402", true);
        latF.setText(String.format(Locale.US, "%.5f", st.lat));
        box.addView(latF);
        box.addView(text("Zeměpisná délka (např. 15.18363)", 14, C_GREY, false));
        final EditText lonF = darkField("15.18363", true);
        lonF.setText(String.format(Locale.US, "%.5f", st.lon));
        box.addView(lonF);
        editDialog("GPS Souřadnice", box, () -> {
            try {
                double lat = Double.parseDouble(
                        latF.getText().toString().trim().replace(',', '.'));
                double lon = Double.parseDouble(
                        lonF.getText().toString().trim().replace(',', '.'));
                if (lat < -90 || lat > 90 || lon < -180 || lon > 180
                        || (lat == 0 && lon == 0)) {
                    toast("Souřadnice nejsou platné.");
                    return;
                }
                st.lat = lat;
                st.lon = lon;
                afterEdit(st);
            } catch (NumberFormatException e) {
                toast("Souřadnice nejsou platné číslo.");
            }
        });
    }

    /** Počty stanic v databázi podle provozovatele z katalogu. */
    private Map<String, Integer> operatorCounts() {
        Map<String, Integer> counts = new HashMap<>();
        for (Station st : allStations) {
            String op = operatorOf(st);
            counts.put(op, counts.containsKey(op) ? counts.get(op) + 1 : 1);
        }
        return counts;
    }

    /** Odznak provozovatele do dialogů (vlastní, žádná loga). */
    private TextView operatorBadgeView(String operator) {
        String[] badge = badgeFor(operator);
        TextView b = text(badge[0], badge[0].length() > 4 ? 10 : 12,
                Color.parseColor(badge[2]), true);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        GradientDrawable bg = rounded(Color.parseColor(badge[1]), 8);
        if (badge.length > 3 && !badge[3].isEmpty()) {
            bg.setStroke(dp(2), Color.parseColor(badge[3]));
        }
        b.setBackground(bg);
        LinearLayout.LayoutParams blp =
                new LinearLayout.LayoutParams(dp(52), dp(40));
        blp.rightMargin = dp(12);
        b.setLayoutParams(blp);
        b.setContentDescription(operator);
        return b;
    }

    private interface OperatorCallback {
        void onOperator(String operator);
    }

    /** Výběr provozovatele z katalogu: hledání + odznaky + počty. */
    private void operatorPickerDialog(String current, OperatorCallback cb) {
        Map<String, Integer> counts = operatorCounts();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.addView(text("Provozovatel", 18, C_TEXT, true));
        final EditText search = darkField("Hledat provozovatele", false);
        box.addView(search);
        ScrollView scroll = new ScrollView(this);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));
        box.addView(scroll);
        AlertDialog dialog = new AlertDialog.Builder(this).setView(box)
                .setNegativeButton("Zrušit", null).create();
        final Map<String, View> rows = new HashMap<>();
        for (String op : Operators.ALL) {
            final String operator = op;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(7), dp(8), dp(7));
            row.addView(operatorBadgeView(operator));
            int count = counts.containsKey(operator) ? counts.get(operator) : 0;
            TextView label = text((operator.equals(current) ? "●  " : "○  ")
                    + operator + " (" + count + ")", 16,
                    operator.equals(current) ? C_ORANGE
                            : count == 0 ? C_DIM : C_TEXT, false);
            label.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(label);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                cb.onOperator(operator);
            });
            rows.put(operator, row);
            list.addView(row);
        }
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a,
                    int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a,
                    int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                String q = normalize(e.toString());
                for (String op : Operators.ALL) {
                    rows.get(op).setVisibility(q.isEmpty()
                            || normalize(op).contains(q)
                            ? View.VISIBLE : View.GONE);
                }
            }
        });
        dialog.show();
        styleDialog(dialog);
    }

    private void editAddress(final Station st) {
        LinearLayout box = dialogBox();
        box.addView(text("Název stanice", 14, C_GREY, false));
        final EditText nameF = darkField("Název", false);
        nameF.setText(st.name);
        box.addView(nameF);
        box.addView(text("Provozovatel", 14, C_GREY, false));
        // Provozovatel se vybírá z katalogu (klepnutím), ne volným
        // textem; uloží se jako značka do místní úpravy stanice.
        final String[] pendingOperator = {operatorOf(st)};
        final LinearLayout operatorRow = new LinearLayout(this);
        operatorRow.setOrientation(LinearLayout.HORIZONTAL);
        operatorRow.setGravity(Gravity.CENTER_VERTICAL);
        operatorRow.setPadding(dp(8), dp(8), dp(8), dp(8));
        operatorRow.setBackground(rounded(C_FIELD, 8));
        final Runnable[] refreshOperatorRow = new Runnable[1];
        refreshOperatorRow[0] = () -> {
            operatorRow.removeAllViews();
            operatorRow.addView(operatorBadgeView(pendingOperator[0]));
            TextView label = text(Operators.UNKNOWN.equals(pendingOperator[0])
                    ? "UNKNOWN (neznámý)" : pendingOperator[0],
                    16, C_TEXT, false);
            label.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            operatorRow.addView(label);
            operatorRow.addView(chevron());
        };
        refreshOperatorRow[0].run();
        operatorRow.setOnClickListener(v -> operatorPickerDialog(
                pendingOperator[0], operator -> {
                    pendingOperator[0] = operator;
                    refreshOperatorRow[0].run();
                }));
        box.addView(operatorRow);
        box.addView(text("Adresa", 14, C_GREY, false));
        final EditText addrF = darkField("Ulice a číslo, PSČ město", false);
        addrF.setText(st.address);
        box.addView(addrF);
        editDialog("Adresa/Provozovatel", box, () -> {
            st.name = nameF.getText().toString().trim();
            st.brand = pendingOperator[0];
            st.address = addrF.getText().toString().trim();
            afterEdit(st);
        });
    }

    private void editNote(final Station st) {
        LinearLayout box = dialogBox();
        final EditText noteF = darkField("např. Mycí linka, vysavač, kompresor.", false);
        noteF.setSingleLine(false);
        noteF.setMinLines(2);
        noteF.setText(st.note);
        box.addView(noteF);
        editDialog("Poznámka", box, () -> {
            st.note = noteF.getText().toString().trim();
            afterEdit(st);
        });
    }

    private static final String[] DAY_LABELS =
            {"Po", "Út", "St", "Čt", "Pá", "So", "Ne"};

    private static int todayIndex() {
        int dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
        return dow == Calendar.SUNDAY ? 6 : dow - 2;
    }

    private static String chipMin(int minute) {
        if (minute == 1440) return "24";
        int m = ((minute % 1440) + 1440) % 1440;
        return m % 60 == 0 ? String.valueOf(m / 60)
                : String.format(Locale.ROOT, "%d:%02d", m / 60, m % 60);
    }

    private static String chipHoursText(java.util.List<int[]> intervals) {
        if (intervals == null || intervals.isEmpty()) return "Zavřeno";
        StringBuilder sb = new StringBuilder();
        for (int[] iv : intervals) {
            if (sb.length() > 0) sb.append("\n");
            if (iv[0] == 0 && iv[1] >= 1440) sb.append("Nonstop");
            else sb.append(chipMin(iv[0])).append("–").append(chipMin(iv[1]));
        }
        return sb.toString();
    }

    /** Čip jednoho dne: zkratka + hodiny; dnešek oranžově zvýrazněný. */
    private View dayChip(int day, String hoursText, boolean today,
                         boolean closed, View.OnClickListener click) {
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.VERTICAL);
        chip.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        chip.setLayoutParams(lp);
        chip.setPadding(dp(2), dp(7), dp(2), dp(7));
        GradientDrawable bg = rounded(today ? C_WARN_BG
                : (closed ? C_DAY_CLOSED : C_DAY_OPEN), 10);
        if (today) bg.setStroke(dp(2), C_ORANGE);
        chip.setBackground(bg);
        TextView d = text(DAY_LABELS[day], 14,
                today ? C_ORANGE : C_TEXT, true);
        d.setGravity(Gravity.CENTER);
        chip.addView(d);
        TextView h = text(hoursText, 11.5f, closed ? C_DIM : C_GREEN, false);
        h.setGravity(Gravity.CENTER);
        h.setPadding(0, dp(2), 0, 0);
        chip.addView(h);
        chip.setContentDescription(DAY_LABELS[day] + " " + hoursText);
        if (click != null) chip.setOnClickListener(click);
        return chip;
    }

    /** Sekce Otevírací doba v detailu: ikony dnů místo prostého textu. */
    private View hoursSection(final Station st,
                              final Runnable onHoursChanged) {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setPadding(0, dp(14), 0, dp(2));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text("Otevírací doba", 13, C_DIM, false);
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(label);
        head.addView(chevron());
        head.setOnClickListener(v -> editHours(st, todayIndex(),
                onHoursChanged));
        section.addView(head);

        OpeningHours.Week week = OpeningHours.parseWeek(st.openingHours);
        if (!week.known) {
            String shown = st.openingHours.isEmpty()
                    ? "Otevírací doba není v datech"
                    : simplifyHours(st.openingHours);
            TextView val = text(shown, 17, C_TEXT, true);
            val.setPadding(0, dp(1), 0, 0);
            val.setOnClickListener(v -> editHours(st, todayIndex(),
                    onHoursChanged));
            section.addView(val);
            TextView note = text("Dobu se nepodařilo rozdělit na dny – "
                    + "klepnutím ji nastavíš ikonami.", 13, C_GREY, false);
            section.addView(note);
            return section;
        }
        int today = todayIndex();
        for (int rowStart = 0; rowStart < 7; rowStart += 4) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int d = rowStart; d < Math.min(rowStart + 4, 7); d++) {
                final int day = d;
                boolean closed = week.days[d].isEmpty();
                row.addView(dayChip(d, chipHoursText(week.days[d]),
                        d == today, closed, v -> editHours(st, day,
                                onHoursChanged)));
            }
            if (rowStart == 4) {
                // prázdná buňka, aby čipy So/Ne měly stejnou šířku
                View spacer = new View(this);
                spacer.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(spacer);
            }
            section.addView(row);
        }
        TextView hint = text("Klepnutím na den dobu upravíš.", 12, C_DIM, false);
        hint.setPadding(0, dp(3), 0, 0);
        section.addView(hint);
        return section;
    }

    /**
     * Ikonový editor otevírací doby s posuvníky (Marek 13. 12. 2026):
     * časy se nastavují posuvníky Otevírá/Zavírá po 15 minutách a
     * klepnutí na den (nebo Po–Pá / So–Ne / Celý týden) nastavení
     * rovnou použije a uloží – žádné tlačítko Uložit. Posunutí
     * posuvníku po klepnutí na den uloží nový čas pro tentýž den
     * (při puštění posuvníku). Zavře se tlačítkem Zavřít / zpět.
     */
    private void editHours(final Station st, int preselectDay,
                           final Runnable onHoursChanged) {
        OpeningHours.Week week = OpeningHours.parseWeek(st.openingHours);
        // ranges[d] = null zavřeno, jinak [otevření, zavření]
        final int[][] ranges = new int[7][];
        for (int d = 0; d < 7; d++) {
            if (week.known && !week.days[d].isEmpty()) {
                int[] iv = week.days[d].get(0);
                ranges[d] = new int[]{iv[0], iv[1]};
            } else if (!week.known) {
                ranges[d] = new int[]{6 * 60, 21 * 60};
            }
        }
        final boolean[] nonstop = {week.nonstop};
        final boolean[] closedMode = {false};
        final boolean[] changed = {false};
        // Den, na který se naposledy kleplo; posuvníky ho pak dolaďují.
        final int[] activeDay = {-1};

        LinearLayout box = dialogBox();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);

        if (week.complex) {
            TextView warn = text("Současná doba je složitější (dělený den, "
                    + "sezóna nebo svátky). Ikonová úprava ji může "
                    + "zjednodušit – přesný text jde upravit tlačítkem "
                    + "„Upravit jako text“.", 13, C_ORANGE, false);
            warn.setPadding(0, 0, 0, dp(8));
            box.addView(warn);
        }

        TextView howto = text(onHoursChanged != null
                ? "Nastav časy posuvníky a klepni na den. Doba se "
                        + "uloží s novou stanicí tlačítkem Přidat stanici."
                : "Nastav časy posuvníky a klepni na den. "
                        + "Změnu pak potvrď tlačítkem ODESLAT v detailu.",
                13, C_DIM, false);
        howto.setPadding(0, 0, 0, dp(8));
        box.addView(howto);

        // Náhled týdne čipy
        final LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.VERTICAL);
        box.addView(preview);
        final Runnable[] refreshPreview = new Runnable[1];
        refreshPreview[0] = () -> {
            preview.removeAllViews();
            int today = todayIndex();
            for (int rowStart = 0; rowStart < 7; rowStart += 4) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                for (int d = rowStart; d < Math.min(rowStart + 4, 7); d++) {
                    java.util.List<int[]> one = new java.util.ArrayList<>();
                    if (nonstop[0]) one.add(new int[]{0, 1440});
                    else if (ranges[d] != null) one.add(ranges[d]);
                    row.addView(dayChip(d, chipHoursText(one), d == today,
                            one.isEmpty(), null));
                }
                if (rowStart == 4) {
                    View spacer = new View(this);
                    spacer.setLayoutParams(new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    row.addView(spacer);
                }
                preview.addView(row);
            }
        };
        refreshPreview[0].run();

        final TextView feedback = text("", 13, C_GREEN, true);
        feedback.setPadding(0, dp(6), 0, 0);

        // Okamžité uložení po každé změně (žádné tlačítko Uložit).
        final java.util.function.Consumer<String> saveNow = what -> {
            st.openingHours = nonstop[0] ? "24/7"
                    : OpeningHours.buildOsm(ranges);
            st.statusCache = null;
            changed[0] = true;
            if (onHoursChanged == null) {
                saveOverride(st);
                markDetailDirty();
            }
            refreshPreview[0].run();
            feedback.setText("Připraveno: " + what);
        };

        // Posuvníky Otevírá / Zavírá (0:00–24:00 po 15 minutách)
        int[] pre = ranges[Math.max(0, Math.min(6, preselectDay))];
        final int[] openMin = {pre != null ? pre[0] % 1440 : 6 * 60};
        final int[] closeMin = {pre != null
                ? Math.min(pre[1], 1440) : 21 * 60};
        final TextView openLabel = text("", 20, C_TEXT, true);
        final TextView closeLabel = text("", 20, C_TEXT, true);
        final Runnable[] refreshLabels = new Runnable[1];
        refreshLabels[0] = () -> {
            openLabel.setText("Otevírá  " + OpeningHours.fmtMin(openMin[0]));
            String close = "Zavírá  " + OpeningHours.fmtMin(closeMin[0]);
            if (!closedMode[0] && closeMin[0] <= openMin[0]) {
                close += "  (přes půlnoc)";
            }
            closeLabel.setText(close);
        };
        final java.util.function.IntConsumer applyToDay = day -> {
            if (closedMode[0]) {
                ranges[day] = null;
                nonstop[0] = false;
                saveNow.accept(DAY_LABELS[day] + " zavřeno");
                return;
            }
            int open = openMin[0];
            int close = closeMin[0];
            if (open == close) {
                feedback.setTextColor(C_RED);
                feedback.setText("Otevření a zavření nesmí být stejné.");
                return;
            }
            if (close <= open) close += 1440; // noční provoz přes půlnoc
            ranges[day] = new int[]{open, close};
            nonstop[0] = false;
            feedback.setTextColor(C_GREEN);
            saveNow.accept(DAY_LABELS[day] + " "
                    + OpeningHours.fmtMin(open) + "–"
                    + OpeningHours.fmtMin(close));
        };

        box.addView(sliderBlock(openLabel, openMin, 95, refreshLabels[0],
                () -> {
                    if (activeDay[0] >= 0 && !nonstop[0]) {
                        applyToDay.accept(activeDay[0]);
                    }
                }));
        box.addView(sliderBlock(closeLabel, closeMin, 96, refreshLabels[0],
                () -> {
                    if (activeDay[0] >= 0 && !nonstop[0]) {
                        applyToDay.accept(activeDay[0]);
                    }
                }));
        refreshLabels[0].run();

        // Dny: klepnutí = použít a hned uložit
        TextView selLabel = text("Klepni na den:", 14, C_GREY, false);
        selLabel.setPadding(0, dp(12), 0, dp(2));
        box.addView(selLabel);
        LinearLayout dayRow = new LinearLayout(this);
        dayRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int d = 0; d < 7; d++) {
            final int day = d;
            TextView b = text(DAY_LABELS[d], 15, C_TEXT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(10), 0, dp(10));
            b.setBackground(rounded(C_FIELD, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                activeDay[0] = day;
                applyToDay.accept(day);
            });
            dayRow.addView(b);
        }
        box.addView(dayRow);

        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        String[][] quickDefs = {{"Po–Pá", "0-4"}, {"So–Ne", "5-6"},
                {"Celý týden", "0-6"}};
        for (String[] q : quickDefs) {
            Button qb = new Button(this);
            qb.setText(q[0]);
            qb.setAllCaps(false);
            qb.setTextColor(C_TEXT);
            qb.setBackground(rounded(C_FIELD, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(2), dp(6), dp(2), 0);
            qb.setLayoutParams(lp);
            final String range = q[1];
            final String label = q[0];
            qb.setOnClickListener(v -> {
                int a = range.charAt(0) - '0';
                int b = range.charAt(2) - '0';
                activeDay[0] = -1;
                for (int d = a; d <= b; d++) {
                    if (closedMode[0]) {
                        ranges[d] = null;
                    } else {
                        int open = openMin[0];
                        int close = closeMin[0];
                        if (open == close) {
                            feedback.setTextColor(C_RED);
                            feedback.setText(
                                    "Otevření a zavření nesmí být stejné.");
                            return;
                        }
                        if (close <= open) close += 1440;
                        ranges[d] = new int[]{open, close};
                    }
                }
                nonstop[0] = false;
                feedback.setTextColor(C_GREEN);
                saveNow.accept(label + (closedMode[0] ? " zavřeno"
                        : " " + OpeningHours.fmtMin(openMin[0]) + "–"
                        + OpeningHours.fmtMin(closeMin[0] <= openMin[0]
                                ? closeMin[0] + 1440 : closeMin[0])));
            });
            quick.addView(qb);
        }
        box.addView(quick);

        // Nonstop a Zavřeno – taky se ukládají hned
        final CheckBox nonstopBox = new CheckBox(this);
        nonstopBox.setText("Nonstop (24/7)");
        nonstopBox.setTextColor(C_TEXT);
        nonstopBox.setTextSize(16);
        nonstopBox.setChecked(nonstop[0]);
        nonstopBox.setPadding(0, dp(10), 0, 0);
        nonstopBox.setOnCheckedChangeListener((b, checked) -> {
            nonstop[0] = checked;
            feedback.setTextColor(C_GREEN);
            saveNow.accept(checked ? "Nonstop (24/7)"
                    : "podle dnů výše");
        });
        box.addView(nonstopBox);

        final CheckBox closedBox = new CheckBox(this);
        closedBox.setText("Ve vybrané dny zavřeno");
        closedBox.setTextColor(C_TEXT);
        closedBox.setTextSize(16);
        closedBox.setOnCheckedChangeListener((b, checked) -> {
            closedMode[0] = checked;
            refreshLabels[0].run();
        });
        box.addView(closedBox);
        box.addView(feedback);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Otevírací doba")
                .setView(scroll)
                .setNeutralButton("Upravit jako text",
                        (d, w) -> editHoursText(st, onHoursChanged))
                .setNegativeButton("Zavřít", null)
                .create();
        dialog.setOnDismissListener(d -> {
            if (!changed[0]) return;
            if (onHoursChanged != null) onHoursChanged.run();
            else showStationDetail(st);
        });
        dialog.show();
        styleDialog(dialog);
    }

    /** Posuvník času 0:00–24:00 po 15 minutách s velkým popiskem. */
    private View sliderBlock(TextView label, final int[] valueMin,
                             int maxSteps, final Runnable onSlide,
                             final Runnable onRelease) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(10), 0, 0);
        col.addView(label);
        SeekBar bar = new SeekBar(this);
        bar.setMax(maxSteps);
        bar.setProgress(Math.max(0, Math.min(maxSteps,
                Math.round(valueMin[0] / 15f))));
        bar.setProgressTintList(ColorStateList.valueOf(C_ORANGE));
        bar.setThumbTintList(ColorStateList.valueOf(C_ORANGE));
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress,
                                          boolean fromUser) {
                valueMin[0] = progress * 15;
                onSlide.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                onRelease.run();
            }
        });
        col.addView(bar);
        LinearLayout scale = new LinearLayout(this);
        scale.setOrientation(LinearLayout.HORIZONTAL);
        for (String h : new String[]{"0", "6", "12", "18", "24"}) {
            TextView t = text(h, 11, C_DIM, false);
            t.setGravity(Gravity.CENTER);
            t.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            scale.addView(t);
        }
        col.addView(scale);
        return col;
    }

    /** Záložní úprava doby jako text (složitá doba se neztratí). */
    private void editHoursText(final Station st,
                               final Runnable onHoursChanged) {
        LinearLayout box = dialogBox();
        box.addView(text("např. 24/7, 06:00-22:00, Po–Pá 06:00–21:00", 14, C_GREY, false));
        final EditText hoursF = darkField("Otevírací doba", false);
        hoursF.setText(st.openingHours);
        box.addView(hoursF);
        editDialog("Otevírací doba", box, () -> {
            st.openingHours = hoursF.getText().toString().trim();
            st.statusCache = null;
            if (onHoursChanged != null) onHoursChanged.run();
            else afterEdit(st);
        });
    }


    /** Piktogram služby kreslený vlastním kódem (žádné převzaté
     *  ikony ani zkratky; Marek 13. 12. 2026). Souřadnice v rastru
     *  24×24 se středem cx,cy a velikostí size px. */
    private void drawServiceGlyph(Canvas canvas, String code,
                                  float cx, float cy, float size,
                                  int color) {
        float u = size / 24f;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(Math.max(1.6f, 2.1f * u));
        paint.setStyle(Paint.Style.STROKE);
        switch (code) {
            case "WC": {
                // Dvě postavičky (muž a žena).
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx - 4.2f * u, cy - 6.5f * u, 2.1f * u, paint);
                canvas.drawCircle(cx + 4.2f * u, cy - 6.5f * u, 2.1f * u, paint);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(cx - 4.2f * u, cy - 3.8f * u,
                        cx - 4.2f * u, cy + 2.5f * u, paint);
                canvas.drawLine(cx - 6.8f * u, cy - 1.5f * u,
                        cx - 1.6f * u, cy - 1.5f * u, paint);
                canvas.drawLine(cx - 4.2f * u, cy + 2.5f * u,
                        cx - 6.2f * u, cy + 8.5f * u, paint);
                canvas.drawLine(cx - 4.2f * u, cy + 2.5f * u,
                        cx - 2.2f * u, cy + 8.5f * u, paint);
                Path dress = new Path();
                dress.moveTo(cx + 4.2f * u, cy - 3.8f * u);
                dress.lineTo(cx + 1.4f * u, cy + 3.2f * u);
                dress.lineTo(cx + 7.0f * u, cy + 3.2f * u);
                dress.close();
                paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(dress, paint);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(cx + 3.2f * u, cy + 3.2f * u,
                        cx + 2.8f * u, cy + 8.5f * u, paint);
                canvas.drawLine(cx + 5.2f * u, cy + 3.2f * u,
                        cx + 5.6f * u, cy + 8.5f * u, paint);
                break;
            }
            case "VAC": {
                // Vysavač: tělo s kolečky, hadice a hubice.
                canvas.drawRoundRect(new RectF(cx - 8 * u, cy + 1 * u,
                        cx + 1 * u, cy + 7 * u), 2.5f * u, 2.5f * u, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx - 5.5f * u, cy + 8.6f * u, 1.7f * u, paint);
                canvas.drawCircle(cx - 1.5f * u, cy + 8.6f * u, 1.7f * u, paint);
                paint.setStyle(Paint.Style.STROKE);
                Path hose = new Path();
                hose.moveTo(cx + 1 * u, cy + 3 * u);
                hose.cubicTo(cx + 6 * u, cy + 2 * u, cx + 5 * u,
                        cy - 6 * u, cx + 8.5f * u, cy - 7.5f * u);
                canvas.drawPath(hose, paint);
                canvas.drawLine(cx + 8.5f * u, cy - 7.5f * u,
                        cx + 10 * u, cy - 4.5f * u, paint);
                canvas.drawLine(cx - 8 * u, cy - 2 * u,
                        cx - 3 * u, cy - 2 * u, paint);
                break;
            }
            case "AIR": {
                // Pneumatika s ventilkem a proudem vzduchu.
                paint.setStrokeWidth(Math.max(2f, 3f * u));
                canvas.drawCircle(cx - 2.5f * u, cy + 1 * u, 6.2f * u, paint);
                paint.setStrokeWidth(Math.max(1.6f, 2.1f * u));
                canvas.drawCircle(cx - 2.5f * u, cy + 1 * u, 2.4f * u, paint);
                canvas.drawLine(cx - 2.5f * u, cy - 5.2f * u,
                        cx - 2.5f * u, cy - 8.5f * u, paint);
                canvas.drawArc(new RectF(cx + 3 * u, cy - 7 * u,
                        cx + 11 * u, cy + 1 * u), -60, 110, false, paint);
                canvas.drawArc(new RectF(cx + 5 * u, cy - 4 * u,
                        cx + 11 * u, cy + 4 * u), -60, 110, false, paint);
                break;
            }
            case "WASH": {
                // Auto a kapky vody nad ním.
                Path car = new Path();
                car.moveTo(cx - 9 * u, cy + 6 * u);
                car.lineTo(cx - 9 * u, cy + 1.5f * u);
                car.lineTo(cx - 5.5f * u, cy + 0.5f * u);
                car.lineTo(cx - 3 * u, cy - 3.5f * u);
                car.lineTo(cx + 3.5f * u, cy - 3.5f * u);
                car.lineTo(cx + 6 * u, cy + 0.5f * u);
                car.lineTo(cx + 9 * u, cy + 1.5f * u);
                car.lineTo(cx + 9 * u, cy + 6 * u);
                canvas.drawPath(car, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx - 5.5f * u, cy + 6.8f * u, 1.9f * u, paint);
                canvas.drawCircle(cx + 5.5f * u, cy + 6.8f * u, 1.9f * u, paint);
                for (float dx : new float[]{-6, 0, 6}) {
                    Path drop = new Path();
                    drop.moveTo(cx + dx * u, cy - 9.5f * u);
                    drop.quadTo(cx + (dx + 1.6f) * u, cy - 6.8f * u,
                            cx + dx * u, cy - 5.6f * u);
                    drop.quadTo(cx + (dx - 1.6f) * u, cy - 6.8f * u,
                            cx + dx * u, cy - 9.5f * u);
                    canvas.drawPath(drop, paint);
                }
                break;
            }
            case "SHOP": {
                // Obchod: markýza a dveře.
                Path awning = new Path();
                awning.moveTo(cx - 8.5f * u, cy - 2 * u);
                awning.lineTo(cx - 6.5f * u, cy - 7.5f * u);
                awning.lineTo(cx + 6.5f * u, cy - 7.5f * u);
                awning.lineTo(cx + 8.5f * u, cy - 2 * u);
                canvas.drawPath(awning, paint);
                for (int i = 0; i < 4; i++) {
                    float ax = cx + (-6.4f + i * 4.25f) * u;
                    canvas.drawArc(new RectF(ax, cy - 3.4f * u,
                            ax + 4.25f * u, cy - 0.2f * u),
                            0, 180, false, paint);
                }
                canvas.drawRect(cx - 7 * u, cy - 0.5f * u,
                        cx + 7 * u, cy + 8.5f * u, paint);
                canvas.drawRect(cx - 2.2f * u, cy + 2.5f * u,
                        cx + 2.2f * u, cy + 8.5f * u, paint);
                break;
            }
            case "FOOD": {
                // Hamburger.
                canvas.drawArc(new RectF(cx - 8 * u, cy - 8 * u,
                        cx + 8 * u, cy + 2 * u), 180, 180, false, paint);
                Path lettuce = new Path();
                lettuce.moveTo(cx - 8.5f * u, cy - 0.5f * u);
                for (int i = 0; i < 4; i++) {
                    lettuce.quadTo(cx + (-6.4f + i * 4.25f) * u,
                            cy + 1.6f * u,
                            cx + (-4.25f + i * 4.25f) * u, cy - 0.5f * u);
                }
                canvas.drawPath(lettuce, paint);
                canvas.drawLine(cx - 7.5f * u, cy + 3.2f * u,
                        cx + 7.5f * u, cy + 3.2f * u, paint);
                canvas.drawArc(new RectF(cx - 8 * u, cy + 1.5f * u,
                        cx + 8 * u, cy + 9.5f * u), 0, 180, false, paint);
                break;
            }
            case "CARD": {
                // Platební karta s proužkem a čipem.
                canvas.drawRoundRect(new RectF(cx - 9 * u, cy - 6 * u,
                        cx + 9 * u, cy + 6 * u), 2 * u, 2 * u, paint);
                canvas.drawLine(cx - 9 * u, cy - 2.5f * u,
                        cx + 9 * u, cy - 2.5f * u, paint);
                canvas.drawRoundRect(new RectF(cx - 6.5f * u, cy + 0.5f * u,
                        cx - 2.5f * u, cy + 4 * u), 1 * u, 1 * u, paint);
                break;
            }
            case "CASH": {
                // Bankovka s kruhem uprostřed.
                canvas.drawRoundRect(new RectF(cx - 9.5f * u, cy - 5.5f * u,
                        cx + 9.5f * u, cy + 5.5f * u), 1.5f * u, 1.5f * u,
                        paint);
                canvas.drawCircle(cx, cy, 3.2f * u, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx - 7 * u, cy - 3 * u, 1.1f * u, paint);
                canvas.drawCircle(cx + 7 * u, cy + 3 * u, 1.1f * u, paint);
                break;
            }
            case "ADBLUE": {
                // Kapka AdBlue.
                Path drop = new Path();
                drop.moveTo(cx, cy - 9 * u);
                drop.cubicTo(cx + 5.5f * u, cy - 2 * u, cx + 6.5f * u,
                        cy + 2 * u, cx + 6.5f * u, cy + 4 * u);
                drop.arcTo(new RectF(cx - 6.5f * u, cy - 2.5f * u,
                        cx + 6.5f * u, cy + 9.5f * u), 0, 180);
                drop.cubicTo(cx - 6.5f * u, cy + 2 * u, cx - 5.5f * u,
                        cy - 2 * u, cx, cy - 9 * u);
                canvas.drawPath(drop, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx - 2.2f * u, cy + 3.5f * u, 1.4f * u, paint);
                break;
            }
            case "WIFI": {
                // Oblouky Wi-Fi s tečkou.
                for (float r : new float[]{4.5f, 7.5f, 10.5f}) {
                    canvas.drawArc(new RectF(cx - r * u, cy + 6 * u - r * u,
                            cx + r * u, cy + 6 * u + r * u),
                            -140, 100, false, paint);
                }
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy + 6 * u, 1.9f * u, paint);
                break;
            }
            case "WHEELCHAIR": {
                paint.setStyle(Paint.Style.FILL);
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(size * 0.92f);
                Paint.FontMetrics fm = paint.getFontMetrics();
                canvas.drawText("♿", cx,
                        cy - (fm.ascent + fm.descent) / 2, paint);
                break;
            }
            case "SELF": {
                // Samoobslužný stojan s hadicí.
                canvas.drawRoundRect(new RectF(cx - 7.5f * u, cy - 9 * u,
                        cx + 2.5f * u, cy + 9 * u), 1.8f * u, 1.8f * u, paint);
                canvas.drawRect(cx - 5.5f * u, cy - 6.5f * u,
                        cx + 0.5f * u, cy - 2.5f * u, paint);
                canvas.drawCircle(cx - 2.5f * u, cy + 2.5f * u, 2.2f * u, paint);
                Path hose = new Path();
                hose.moveTo(cx + 2.5f * u, cy - 5 * u);
                hose.cubicTo(cx + 8 * u, cy - 4 * u, cx + 8 * u,
                        cy + 3 * u, cx + 5.5f * u, cy + 6.5f * u);
                canvas.drawPath(hose, paint);
                canvas.drawLine(cx + 5.5f * u, cy + 6.5f * u,
                        cx + 8.5f * u, cy + 8.5f * u, paint);
                break;
            }
            case "EV": {
                // Blesk dobíjení.
                Path bolt = new Path();
                bolt.moveTo(cx + 2.5f * u, cy - 10 * u);
                bolt.lineTo(cx - 4.5f * u, cy + 1.5f * u);
                bolt.lineTo(cx - 0.5f * u, cy + 1.5f * u);
                bolt.lineTo(cx - 2.5f * u, cy + 10 * u);
                bolt.lineTo(cx + 4.5f * u, cy - 1.5f * u);
                bolt.lineTo(cx + 0.5f * u, cy - 1.5f * u);
                bolt.close();
                paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(bolt, paint);
                break;
            }
            default: {
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 3.5f * u, paint);
                break;
            }
        }
    }

    /** Bitmapa ikony služby: barevný kruh (pill=false) nebo
     *  pilulka do řádku seznamu (pill=true) s piktogramem.
     *  Neznámá služba je šedá jako dosud. */
    private Bitmap serviceIconBitmap(String[] def, boolean known,
                                     int wDp, int hDp, boolean pill) {
        int w = dp(wDp);
        int h = dp(hDp);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(known ? Color.parseColor(def[3]) : C_INACTIVE);
        if (pill) {
            canvas.drawRoundRect(new RectF(0, 0, w, h), h / 2f, h / 2f, bg);
        } else {
            canvas.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, bg);
        }
        drawServiceGlyph(canvas, def[0], w / 2f, h / 2f,
                Math.min(w, h) * 0.8f,
                known ? Color.parseColor(def[4]) : C_DIM);
        return bmp;
    }

    /** Kulatá ikona služby (mřížka detailu/přidání stanice). */
    private ImageView serviceIconView(String[] def, boolean known,
                                      int sizeDp) {
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(serviceIconBitmap(def, known, sizeDp, sizeDp,
                false));
        iv.setContentDescription(def[2] + (known ? "" : " – neznámé"));
        return iv;
    }

    /** Buňka mřížky služeb: barevný kruh + popisek; šedá = neznámé.
     *  Klepnutí na ikonu službu rovnou přidá/odebere a uloží. */
    private View serviceCell(final Station st, final String[] def) {
        boolean known = hasService(st, def[0]);
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView circle = serviceIconView(def, known, 54);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(54), dp(54));
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        circle.setLayoutParams(clp);
        cell.addView(circle);
        final TextView label = text(def[2], 11, known ? C_TEXT : C_DIM, false);
        label.setGravity(Gravity.CENTER);
        label.setPadding(dp(2), dp(3), dp(2), 0);
        cell.addView(label);
        final ImageView circleRef = circle;
        cell.setOnClickListener(v -> {
            boolean now = !hasService(st, def[0]);
            java.util.LinkedHashSet<String> set =
                    new java.util.LinkedHashSet<>();
            if (!st.services.isEmpty()) {
                for (String c : st.services.split(",")) {
                    if (!c.trim().isEmpty()) set.add(c.trim());
                }
            }
            if (now) set.add(def[0]); else set.remove(def[0]);
            st.services = String.join(",", set);
            st.servicesEdited = true;
            if (!isDraftStation(st)) {
                saveOverride(st);
                markDetailDirty();
            }
            circleRef.setImageBitmap(serviceIconBitmap(def, now, 54, 54,
                    false));
            circleRef.setContentDescription(def[2]
                    + (now ? "" : " – neznámé"));
            label.setTextColor(now ? C_TEXT : C_DIM);
            toast(def[2] + (now ? " – přidáno." : " – odebráno."));
        });
        return cell;
    }

    // ------------------------------------------- mapa stanic (v0.8.2)

    /** Sdílené stahování dlaždic (detail stanice i mapa stanic).
     *  Zdroj: Geoapify (styl osm-carto) přes vlastní server
     *  /tiles/{z}/{x}/{y}.png – API klíč je jen v Secretu
     *  GEOAPIFY_API_KEY na serveru, aplikace žádný klíč neobsahuje.
     *  Při selhání serveru záloha tile.openstreetmap.de.
     *  Cache cache/map_tiles_v3, staré cache se mažou.
     *  Max 4 souběžná stahování, chyby se necachují. */
    private void requestTileShared(final View view, final int z,
                                   final int x, final int y) {
        final String key = z + "/" + x + "/" + y;
        synchronized (tileCache) {
            if (tileCache.containsKey(key) || tileLoading.contains(key)) return;
            tileLoading.add(key);
        }
        tileExecutor.execute(() -> {
            Bitmap bmp = null;
            try {
                synchronized (tileCache) {
                    if (!oldTileCachePurged) {
                        oldTileCachePurged = true;
                        deleteRecursive(new File(getCacheDir(), "osm_tiles"));
                        deleteRecursive(new File(getCacheDir(),
                                "map_tiles_v2"));
                    }
                }
                File dir = new File(getCacheDir(),
                        "map_tiles_v3/" + z + "/" + x);
                File file = new File(dir, y + ".png");
                if (file.exists() && file.length() > 0) {
                    bmp = BitmapFactory.decodeFile(file.getAbsolutePath());
                    if (bmp == null) file.delete();
                }
                if (bmp == null) {
                    bmp = downloadTile(
                            "https://cenyupumpy.aplikacemarek.workers.dev"
                            + "/tiles/" + key + ".png", file, dir);
                }
                if (bmp == null) {
                    bmp = downloadTile(
                            "https://tile.openstreetmap.de/" + key + ".png",
                            file, dir);
                }
                if (false) {
                    HttpURLConnection conn = (HttpURLConnection) new URL(
                            "https://tile.openstreetmap.de/" + key + ".png")
                            .openConnection();
                    conn.setRequestProperty("User-Agent",
                            "CenyUPumpy/0.9.0 (Android test app; station map)");
                    conn.setConnectTimeout(6000);
                    conn.setReadTimeout(6000);
                    try {
                        int code = conn.getResponseCode();
                        String type = conn.getContentType();
                        if (code == 200 && type != null
                                && type.startsWith("image/")) {
                            try (InputStream in = conn.getInputStream()) {
                                ByteArrayOutputStream baos =
                                        new ByteArrayOutputStream();
                                byte[] buf = new byte[8192];
                                int n;
                                while ((n = in.read(buf)) > 0) {
                                    baos.write(buf, 0, n);
                                }
                                byte[] data = baos.toByteArray();
                                // Jen platný PNG obrázek se cachuje;
                                // chybové/403 odpovědi nikdy.
                                if (data.length > 8
                                        && (data[0] & 0xFF) == 0x89
                                        && data[1] == 'P' && data[2] == 'N'
                                        && data[3] == 'G') {
                                    bmp = BitmapFactory.decodeByteArray(
                                            data, 0, data.length);
                                    if (bmp != null) {
                                        dir.mkdirs();
                                        try (OutputStream out =
                                                new FileOutputStream(file)) {
                                            out.write(data);
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        conn.disconnect();
                    }
                }
            } catch (Exception ignored) {
                bmp = null;
            }
            final Bitmap result = bmp;
            synchronized (tileCache) {
                tileLoading.remove(key);
                if (result != null) {
                    if (tileCache.size() > 400) tileCache.clear();
                    tileCache.put(key, result);
                }
            }
            if (result != null) view.postInvalidate();
        });
    }

    /** Stáhne jednu dlaždici; cachuje jen platné PNG po úspěšném
     *  dekódování. Vrací null při jakékoli chybě. */
    private Bitmap downloadTile(String url, File file, File dir) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(url)
                    .openConnection();
            conn.setRequestProperty("User-Agent",
                    "CenyUPumpy/0.10.34 (Android; station map)");
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            try {
                int code = conn.getResponseCode();
                String type = conn.getContentType();
                if (code != 200 || type == null
                        || !type.startsWith("image/")) return null;
                try (InputStream in = conn.getInputStream()) {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) baos.write(buf, 0, n);
                    byte[] data = baos.toByteArray();
                    if (data.length <= 8 || (data[0] & 0xFF) != 0x89
                            || data[1] != 'P' || data[2] != 'N'
                            || data[3] != 'G') return null;
                    Bitmap bmp = BitmapFactory.decodeByteArray(
                            data, 0, data.length);
                    if (bmp != null) {
                        dir.mkdirs();
                        try (OutputStream out = new FileOutputStream(file)) {
                            out.write(data);
                        }
                    }
                    return bmp;
                }
            } finally {
                conn.disconnect();
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRecursive(k);
        f.delete();
    }

    private MapIndex mapIndex() {
        if (mapIndex == null && stationsLoaded) {
            double[] lats = new double[allStations.size()];
            double[] lons = new double[allStations.size()];
            for (int i = 0; i < allStations.size(); i++) {
                lats[i] = allStations.get(i).lat;
                lons[i] = allStations.get(i).lon;
            }
            mapIndex = new MapIndex(lats, lons);
        }
        return mapIndex;
    }

    /** Celoobrazovková mapa stanic: odznaky, ceny, shluky, trasa. */
    private void showMap() {
        mapOpen = true;
        if (setCommunity) downloadCommunityPrices(null, false);
        loadRouteCache();
        if (routePolyline != null
                && routeComputedCorridorKm != setCorridorKm) {
            computeRouteCorridor();
        }
        if (!mapCenteredOnce) {
            mapCenteredOnce = true;
            if (currentLocation != null) {
                mapCenterLat = currentLocation.getLatitude();
                mapCenterLon = currentLocation.getLongitude();
                mapZoom = 13;
            } else if (routePolyline != null && !routePolyline.isEmpty()) {
                double minLat = 90, maxLat = -90, minLon = 180, maxLon = -180;
                for (RoutePlanner.Pt p : routePolyline) {
                    minLat = Math.min(minLat, p.lat);
                    maxLat = Math.max(maxLat, p.lat);
                    minLon = Math.min(minLon, p.lon);
                    maxLon = Math.max(maxLon, p.lon);
                }
                mapCenterLat = (minLat + maxLat) / 2;
                mapCenterLon = (minLon + maxLon) / 2;
                double span = Math.max(maxLat - minLat, maxLon - minLon);
                mapZoom = span > 2 ? 7 : span > 1 ? 8 : span > 0.4 ? 9
                        : span > 0.15 ? 10 : 11;
            } else {
                mapCenterLat = 49.8;
                mapCenterLon = 15.5;
                mapZoom = 7;
            }
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);

        View mapTopRight = null;
        if (routePolyline != null) {
            final TextView routeChip = text("Zobrazit trasu", 13,
                    mapShowRoute ? 0xFF000000 : C_TEXT, true);
            routeChip.setGravity(Gravity.CENTER);
            routeChip.setPadding(dp(10), dp(7), dp(10), dp(7));
            routeChip.setBackground(rounded(
                    mapShowRoute ? C_ORANGE : C_FIELD, 16));
            routeChip.setOnClickListener(v -> {
                mapShowRoute = !mapShowRoute;
                routeChip.setBackground(rounded(
                        mapShowRoute ? C_ORANGE : C_FIELD, 16));
                routeChip.setTextColor(mapShowRoute ? 0xFF000000 : C_TEXT);
                if (mapView != null) mapView.invalidate();
            });
            mapTopRight = routeChip;
        }
        root.addView(topBar("Mapa stanic", 18, v -> closeMap(), mapTopRight));

        FrameLayout mapWrap = new FrameLayout(this);
        mapWrap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        mapView = new StationsMapView();
        mapWrap.addView(mapView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        mapStatusChip = text("", 12, C_TEXT, true);
        mapStatusChip.setPadding(dp(10), dp(6), dp(10), dp(6));
        mapStatusChip.setBackground(rounded(0xCC1F1F1F, 14));
        FrameLayout.LayoutParams chipLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.TOP);
        chipLp.leftMargin = dp(10);
        chipLp.topMargin = dp(10);
        mapStatusChip.setLayoutParams(chipLp);
        mapWrap.addView(mapStatusChip);
        LinearLayout zoomCol = new LinearLayout(this);
        zoomCol.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams zlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL);
        zlp.rightMargin = dp(8);
        zoomCol.setLayoutParams(zlp);
        zoomCol.addView(mapButton("◎", v -> mapLocate()));
        zoomCol.addView(mapButton("+", v -> mapView.zoomBy(1)));
        zoomCol.addView(mapButton("−", v -> mapView.zoomBy(-1)));
        mapWrap.addView(zoomCol);
        root.addView(mapWrap);

        mapCardBox = new LinearLayout(this);
        mapCardBox.setOrientation(LinearLayout.VERTICAL);
        mapCardBox.setBackgroundColor(C_HEADER);
        mapCardBox.setPadding(dp(14), dp(10), dp(14), dp(12));
        root.addView(mapCardBox);
        updateMapCard();
        setContentView(root);
    }

    private void closeMap() {
        mapOpen = false;
        mapView = null;
        mapCardBox = null;
        mapStatusChip = null;
        setContentView(mainRoot);
        refreshList();
    }

    private void mapLocate() {
        if (currentLocation != null) {
            mapCenterLat = currentLocation.getLatitude();
            mapCenterLon = currentLocation.getLongitude();
            if (mapZoom < 12) mapZoom = 13;
            if (mapView != null) mapView.invalidate();
        } else {
            mapPendingRecenter = true;
            toast("Zjišťuji polohu…");
            requestLocation();
        }
    }

    /** Spodní karta mapy: vybraná stanice, nebo nápověda. */
    private void updateMapCard() {
        if (mapCardBox == null) return;
        mapCardBox.removeAllViews();
        Station st = mapSelected;
        if (st == null) {
            mapCardBox.addView(text(stationsLoaded
                    ? "Klepni na odznak stanice. Oranžově je nejlevnější "
                            + fuelLabel(setPrimaryFuel) + " ve výřezu; "
                            + pricesSourceLabel().toLowerCase(CS) + "."
                    : "Načítám offline databázi stanic…", 13, C_GREY, false));
            return;
        }
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(badgeView(st, 62, 46, 13));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, 0, 0);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = text(st.name.isEmpty() ? "Čerpací stanice" : st.name,
                17, C_TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(name);
        StringBuilder sub = new StringBuilder();
        if (!st.address.isEmpty()) sub.append(st.address);
        if (currentLocation != null) {
            if (sub.length() > 0) sub.append(" · ");
            sub.append(formatDistance(haversineM(
                    currentLocation.getLatitude(),
                    currentLocation.getLongitude(), st.lat, st.lon)));
        }
        TextView addr = text(sub.toString(), 13, C_GREY, false);
        addr.setSingleLine(true);
        addr.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(addr);
        String[] status = detailStatus(openStatus(st));
        texts.addView(text(status[0], 13,
                Color.parseColor(status[1]), true));
        head.addView(texts);
        TextView close = text("✕", 18, C_GREY, true);
        close.setPadding(dp(10), dp(6), dp(2), dp(6));
        close.setContentDescription("Zavřít kartu stanice");
        close.setOnClickListener(v -> {
            mapSelected = null;
            updateMapCard();
            if (mapView != null) mapView.invalidate();
        });
        head.addView(close);
        mapCardBox.addView(head);

        StringBuilder priceLine = new StringBuilder();
        LocalPrice lp = priceFor(st);
        priceLine.append(fuelLabel(setPrimaryFuel)).append(": ");
        if (lp != null) {
            priceLine.append(PriceParser.formatPrice(lp.price))
                    .append(" ").append(lp.currency)
                    .append(" · ").append(sourceAgeLabel(lp));
        } else {
            priceLine.append("--.--");
        }
        if (setSecondaryEnabled) {
            LocalPrice lp2 = priceFor(st, setSecondaryFuel);
            priceLine.append("   ").append(fuelLabel(setSecondaryFuel))
                    .append(": ");
            if (lp2 != null) {
                priceLine.append(PriceParser.formatPrice(lp2.price))
                        .append(" ").append(lp2.currency)
                        .append(" · ").append(sourceAgeLabel(lp2));
            } else {
                priceLine.append("--.--");
            }
        }
        TextView price = text(priceLine.toString(), 15, C_GREEN, true);
        price.setPadding(0, dp(8), 0, 0);
        mapCardBox.addView(price);

        LinearLayout svcRow = new LinearLayout(this);
        svcRow.setOrientation(LinearLayout.HORIZONTAL);
        svcRow.setPadding(0, dp(8), 0, 0);
        int svcShown = 0;
        for (String code : setRowServiceOrder) {
            if (svcShown >= 6) break;
            if (!hasService(st, code)) continue;
            ImageView badge = serviceBadgeView(serviceDef(code));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (svcShown > 0) blp.leftMargin = dp(6);
            badge.setLayoutParams(blp);
            svcRow.addView(badge);
            svcShown++;
        }
        if (svcShown > 0) mapCardBox.addView(svcRow);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(4), 0, 0);
        Button enter = actionButton("Zadat ceny", 0xFF2E7D32);
        enter.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        enter.setOnClickListener(v -> openEntryWindow(st));
        buttons.addView(enter);
        Button detail = actionButton("Detail", C_TOP);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dlp.leftMargin = dp(8);
        detail.setLayoutParams(dlp);
        detail.setOnClickListener(v -> {
            detailReturnToMap = true;
            showStationDetail(st);
        });
        buttons.addView(detail);
        Button nav = actionButton("Navigovat", C_FIELD);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nlp.leftMargin = dp(8);
        nav.setLayoutParams(nlp);
        nav.setOnClickListener(v -> navigateTo(st));
        buttons.addView(nav);
        mapCardBox.addView(buttons);
    }

    /** Jeden nakreslený prvek mapy stanic (stanice nebo shluk). */
    private static class MapPin {
        Station station;          // null u shluku
        int count = 1;
        double lat;
        double lon;
        float x;
        float y;
        LocalPrice price;
        boolean cheapest;
        boolean corridor;
    }

    /**
     * Mapa všech stanic z offline databáze: dlaždice OSM, odznaky
     * značek, ceny primárního paliva, shluky při oddálení, modrá
     * tečka polohy a naplánovaná trasa. Posouvání prstem, přiblížení
     * dvěma prsty nebo tlačítky, klepnutí na odznak/shluk.
     */
    private class StationsMapView extends View {
        private final List<MapPin> pins = new ArrayList<>();
        private String pinsKey = "";
        private int visibleCount = 0;
        private String statusText = "";
        private final ScaleGestureDetector scaler;
        private float lastX;
        private float lastY;
        private float downX;
        private float downY;
        private long downTime;
        private boolean scaling = false;

        StationsMapView() {
            super(MainActivity.this);
            setBackgroundColor(C_BANNER);
            scaler = new ScaleGestureDetector(MainActivity.this,
                    new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        @Override
                        public boolean onScaleBegin(ScaleGestureDetector d) {
                            scaling = true;
                            return true;
                        }

                        @Override
                        public boolean onScale(ScaleGestureDetector d) {
                            double oldZoom = mapZoom;
                            mapZoom = clampZoom(mapZoom
                                    + Math.log(d.getScaleFactor())
                                            / Math.log(2.0));
                            // Bod pod prsty zůstane na místě.
                            double ratio = Math.pow(2.0, mapZoom - oldZoom);
                            double cx = MapIndex.lonToX(mapCenterLon, oldZoom);
                            double cy = MapIndex.latToY(mapCenterLat, oldZoom);
                            double ox = d.getFocusX() - getWidth() / 2.0;
                            double oy = d.getFocusY() - getHeight() / 2.0;
                            // Bod pod prsty má po zoomu zůstat na stejném
                            // místě obrazovky: C' = (C + offset) * ratio
                            // - offset, vše v souřadnicích světa.
                            double ncx = (cx + ox) * ratio - ox;
                            double ncy = (cy + oy) * ratio - oy;
                            mapCenterLon = MapIndex.xToLon(ncx, mapZoom);
                            mapCenterLat = MapIndex.yToLat(ncy, mapZoom);
                            invalidate();
                            return true;
                        }

                        @Override
                        public void onScaleEnd(ScaleGestureDetector d) {
                            scaling = false;
                            invalidate();
                        }
                    });
        }

        private double clampZoom(double z) {
            return Math.max(6, Math.min(18, z));
        }

        void zoomBy(int delta) {
            mapZoom = clampZoom(Math.round(mapZoom) + delta);
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            scaler.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = downX = event.getX();
                    lastY = downY = event.getY();
                    downTime = System.currentTimeMillis();
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    scaling = true;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (scaling || event.getPointerCount() > 1) return true;
                    double dx = event.getX() - lastX;
                    double dy = event.getY() - lastY;
                    lastX = event.getX();
                    lastY = event.getY();
                    double cx = MapIndex.lonToX(mapCenterLon, mapZoom) - dx;
                    double cy = MapIndex.latToY(mapCenterLat, mapZoom) - dy;
                    mapCenterLon = MapIndex.xToLon(cx, mapZoom);
                    mapCenterLat = MapIndex.yToLat(cy, mapZoom);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP: {
                    getParent().requestDisallowInterceptTouchEvent(false);
                    float moved = Math.max(Math.abs(event.getX() - downX),
                            Math.abs(event.getY() - downY));
                    if (!scaling && moved < dp(12)
                            && System.currentTimeMillis() - downTime < 400) {
                        onTap(event.getX(), event.getY());
                    }
                    scaling = false;
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    scaling = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        private void onTap(float x, float y) {
            MapPin best = null;
            double bestDist = dp(34);
            for (MapPin pin : pins) {
                double d = Math.hypot(pin.x - x, pin.y - y);
                if (d < bestDist) {
                    bestDist = d;
                    best = pin;
                }
            }
            if (best == null) return;
            if (best.station != null) {
                mapSelected = best.station;
                updateMapCard();
                invalidate();
            } else {
                // Klepnutí na shluk přiblíží na jeho střed.
                mapCenterLat = best.lat;
                mapCenterLon = best.lon;
                mapZoom = clampZoom(Math.floor(mapZoom) + 2);
                invalidate();
            }
        }

        /** Přepočítá špendlíky pro aktuální výřez (filtr, shluky, ceny). */
        private void recomputePins(int w, int h) {
            String key = Math.round(mapCenterLat * 20000) + ":"
                    + Math.round(mapCenterLon * 20000) + ":"
                    + Math.round(mapZoom * 4) + ":" + w + "x" + h + ":"
                    + setPrimaryFuel + ":" + setOperators.hashCode() + ":"
                    + setPriceFilter + ":" + setOnlyOpen + ":"
                    + (mapShowRoute ? 1 : 0) + ":"
                    + routeStations.size() + ":"
                    + (stationsLoaded ? 1 : 0) + ":"
                    + priceByStationId.size();
            if (key.equals(pinsKey)) {
                // Jen přepočítej obrazovkové souřadnice při posunu.
                positionPins(w, h);
                return;
            }
            pinsKey = key;
            pins.clear();
            visibleCount = 0;
            MapIndex index = mapIndex();
            if (index == null || w == 0 || h == 0) {
                statusText = "Načítám stanice…";
                return;
            }
            double[] box = MapIndex.viewport(mapCenterLat, mapCenterLon,
                    mapZoom, w, h, dp(60));
            List<Integer> candidates = index.query(box[0], box[1],
                    box[2], box[3]);
            List<Integer> filtered = new ArrayList<>();
            Map<String, Double> cheapestByCurrency = new HashMap<>();
            for (int i : candidates) {
                Station st = allStations.get(i);
                if (!operatorMatches(st) || !priceFilterMatches(st)
                        || !openMatches(st)) continue;
                filtered.add(i);
                LocalPrice lp = priceFor(st);
                if (lp != null) {
                    Double cur = cheapestByCurrency.get(lp.currency);
                    if (cur == null || lp.price < cur) {
                        cheapestByCurrency.put(lp.currency, lp.price);
                    }
                }
            }
            visibleCount = filtered.size();
            double[] xs = new double[filtered.size()];
            double[] ys = new double[filtered.size()];
            double left = MapIndex.lonToX(mapCenterLon, mapZoom) - w / 2.0;
            double top = MapIndex.latToY(mapCenterLat, mapZoom) - h / 2.0;
            for (int k = 0; k < filtered.size(); k++) {
                Station st = allStations.get(filtered.get(k));
                xs[k] = MapIndex.lonToX(st.lon, mapZoom) - left;
                ys[k] = MapIndex.latToY(st.lat, mapZoom) - top;
            }
            // Při oddálení nebo velkém počtu shlukuj do buněk, ať se
            // odznaky nepřekrývají a kreslení je rychlé.
            double cell = mapZoom < 11 ? dp(64)
                    : mapZoom < 12.5 ? dp(52) : dp(40);
            List<MapIndex.Cluster> clusters =
                    index.cluster(filtered, xs, ys, cell);
            while (clusters.size() > 260 && cell < dp(220)) {
                cell *= 1.5;
                clusters = index.cluster(filtered, xs, ys, cell);
            }
            Set<String> corridorIds = new HashSet<>();
            if (mapShowRoute) {
                for (Station st : routeStations) corridorIds.add(st.id);
            }
            for (MapIndex.Cluster c : clusters) {
                MapPin pin = new MapPin();
                pin.count = c.members.size();
                pin.lat = c.lat;
                pin.lon = c.lon;
                if (c.members.size() == 1) {
                    pin.station = allStations.get(c.members.get(0));
                    pin.price = priceFor(pin.station);
                    pin.corridor = corridorIds.contains(pin.station.id);
                    if (pin.price != null) {
                        Double min = cheapestByCurrency.get(pin.price.currency);
                        pin.cheapest = min != null
                                && pin.price.price <= min + 0.0001;
                    }
                }
                pins.add(pin);
            }
            StringBuilder sb = new StringBuilder();
            sb.append(visibleCount).append(visibleCount == 1
                    ? " stanice" : visibleCount <= 4
                            ? " stanice" : " stanic");
            sb.append(" · ").append(fuelLabel(setPrimaryFuel));
            Double minCzk = cheapestByCurrency.get("CZK");
            if (minCzk != null) {
                sb.append(" od ").append(PriceParser.formatPrice(minCzk));
            }
            statusText = sb.toString();
            positionPins(w, h);
        }

        private void positionPins(int w, int h) {
            double left = MapIndex.lonToX(mapCenterLon, mapZoom) - w / 2.0;
            double top = MapIndex.latToY(mapCenterLat, mapZoom) - h / 2.0;
            for (MapPin pin : pins) {
                pin.x = (float) (MapIndex.lonToX(pin.lon, mapZoom) - left);
                pin.y = (float) (MapIndex.latToY(pin.lat, mapZoom) - top);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w == 0 || h == 0) return;
            recomputePins(w, h);
            if (mapStatusChip != null
                    && !statusText.equals(mapStatusChip.getText().toString())) {
                final String text = statusText;
                post(() -> {
                    if (mapStatusChip != null) mapStatusChip.setText(text);
                });
            }
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            double left = MapIndex.lonToX(mapCenterLon, mapZoom) - w / 2.0;
            double top = MapIndex.latToY(mapCenterLat, mapZoom) - h / 2.0;

            // Dlaždice: při necelém zoomu se kreslí zvětšené/zmenšené.
            int tileZoom = (int) Math.floor(mapZoom);
            double scale = Math.pow(2.0, mapZoom - tileZoom);
            double tilePx = 256.0 * scale;
            double tLeft = MapIndex.lonToX(mapCenterLon, tileZoom)
                    - w / 2.0 / scale;
            double tTop = MapIndex.latToY(mapCenterLat, tileZoom)
                    - h / 2.0 / scale;
            int maxTile = (1 << tileZoom) - 1;
            int x0 = (int) Math.floor(tLeft / 256.0);
            int x1 = (int) Math.floor((tLeft + w / scale) / 256.0);
            int y0 = (int) Math.floor(tTop / 256.0);
            int y1 = (int) Math.floor((tTop + h / scale) / 256.0);
            boolean drewTile = false;
            for (int tx = x0; tx <= x1; tx++) {
                for (int ty = y0; ty <= y1; ty++) {
                    if (ty < 0 || ty > maxTile) continue;
                    int wrappedX = ((tx % (maxTile + 1)) + maxTile + 1)
                            % (maxTile + 1);
                    String key = tileZoom + "/" + wrappedX + "/" + ty;
                    Bitmap bmp;
                    synchronized (tileCache) {
                        bmp = tileCache.get(key);
                    }
                    float dx = (float) ((tx * 256.0 - tLeft) * scale);
                    float dy = (float) ((ty * 256.0 - tTop) * scale);
                    if (bmp != null) {
                        canvas.drawBitmap(bmp, null,
                                new Rect((int) dx, (int) dy,
                                        (int) (dx + tilePx) + 1,
                                        (int) (dy + tilePx) + 1), paint);
                        drewTile = true;
                    } else {
                        requestTileShared(this, tileZoom, wrappedX, ty);
                    }
                }
            }
            if (!drewTile) {
                paint.setColor(C_GREY);
                paint.setTextSize(dp(15));
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("Mapa se načítá… (bez internetu se dlaždice "
                        + "nezobrazí)", w / 2f, h / 2f - dp(10), paint);
                canvas.drawText(String.format(Locale.US, "%.5f, %.5f",
                        mapCenterLat, mapCenterLon),
                        w / 2f, h / 2f + dp(16), paint);
            }

            // Naplánovaná trasa.
            if (mapShowRoute && routePolyline != null
                    && routePolyline.size() >= 2) {
                Path path = new Path();
                boolean started = false;
                for (RoutePlanner.Pt p : routePolyline) {
                    float px = (float) (MapIndex.lonToX(p.lon, mapZoom) - left);
                    float py = (float) (MapIndex.latToY(p.lat, mapZoom) - top);
                    if (!started) {
                        path.moveTo(px, py);
                        started = true;
                    } else {
                        path.lineTo(px, py);
                    }
                }
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setColor(0xE6FFFFFF);
                paint.setStrokeWidth(dp(7));
                canvas.drawPath(path, paint);
                paint.setColor(C_ROUTE);
                paint.setStrokeWidth(dp(4));
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
            }

            // Shluky a odznaky stanic; cenové pilulky až nakonec,
            // aby je nepřekrývaly sousední odznaky.
            for (MapPin pin : pins) {
                if (pin.x < -dp(70) || pin.x > w + dp(70)
                        || pin.y < -dp(70) || pin.y > h + dp(70)) continue;
                if (pin.station == null) {
                    drawCluster(canvas, paint, pin);
                } else {
                    drawStationPin(canvas, paint, pin);
                }
            }
            for (MapPin pin : pins) {
                if (pin.station != null && pin.x >= -dp(70)
                        && pin.x <= w + dp(70) && pin.y >= -dp(70)
                        && pin.y <= h + dp(70)) {
                    drawPricePill(canvas, paint, pin);
                }
            }

            // Moje poloha – modrá tečka.
            if (currentLocation != null) {
                float mx = (float) (MapIndex.lonToX(
                        currentLocation.getLongitude(), mapZoom) - left);
                float my = (float) (MapIndex.latToY(
                        currentLocation.getLatitude(), mapZoom) - top);
                if (mx >= -20 && mx <= w + 20 && my >= -20 && my <= h + 20) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFFFFFFFF);
                    canvas.drawCircle(mx, my, dp(9), paint);
                    paint.setColor(0xFF1E88E5);
                    canvas.drawCircle(mx, my, dp(7), paint);
                }
            }

            // Atribuce.
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(dp(10));
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(0xCC000000);
            String attrib = "Powered by Geoapify | © OpenStreetMap contributors";
            float tw = paint.measureText(attrib);
            canvas.drawRect(0, h - dp(16), tw + dp(8), h, paint);
            paint.setColor(0xFFFFFFFF);
            canvas.drawText(attrib, dp(4), h - dp(5), paint);
        }

        private void drawCluster(Canvas canvas, Paint paint, MapPin pin) {
            float r = pin.count >= 100 ? dp(24)
                    : pin.count >= 10 ? dp(21) : dp(18);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(pin.x, pin.y, r + dp(2), paint);
            paint.setColor(C_TOP);
            canvas.drawCircle(pin.x, pin.y, r, paint);
            paint.setColor(C_TEXT);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(dp(14));
            paint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = paint.getFontMetrics();
            canvas.drawText(String.valueOf(pin.count), pin.x,
                    pin.y - (fm.ascent + fm.descent) / 2, paint);
        }

        private void drawStationPin(Canvas canvas, Paint paint, MapPin pin) {
            Station st = pin.station;
            String[] badge = badgeForStation(st);
            boolean selected = mapSelected != null
                    && st.id.equals(mapSelected.id);
            float bw = dp(48);
            float bh = dp(30);
            RectF bubble = new RectF(pin.x - bw / 2, pin.y - bh - dp(10),
                    pin.x + bw / 2, pin.y - dp(10));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            canvas.drawRoundRect(bubble, dp(6), dp(6), paint);
            Path tri = new Path();
            tri.moveTo(pin.x - dp(7), pin.y - dp(11));
            tri.lineTo(pin.x + dp(7), pin.y - dp(11));
            tri.lineTo(pin.x, pin.y);
            tri.close();
            canvas.drawPath(tri, paint);
            paint.setColor(Color.parseColor(badge[1]));
            RectF inner = new RectF(bubble.left + dp(3), bubble.top + dp(3),
                    bubble.right - dp(3), bubble.bottom - dp(3));
            canvas.drawRoundRect(inner, dp(4), dp(4), paint);
            if (badge.length > 3) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                paint.setColor(Color.parseColor(badge[3]));
                canvas.drawRoundRect(inner, dp(4), dp(4), paint);
                paint.setStyle(Paint.Style.FILL);
            }
            paint.setColor(Color.parseColor(badge[2]));
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            float textSize = dp(11);
            paint.setTextSize(textSize);
            float labelW = paint.measureText(badge[0]);
            if (labelW > inner.width() - dp(4) && labelW > 0) {
                paint.setTextSize(Math.max(dp(7),
                        textSize * (inner.width() - dp(4)) / labelW));
            }
            paint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = paint.getFontMetrics();
            canvas.drawText(badge[0], pin.x,
                    inner.centerY() - (fm.ascent + fm.descent) / 2, paint);
            // Zvýraznění: vybraná / nejlevnější / na trase.
            if (selected || pin.cheapest || pin.corridor) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(selected ? 3 : 2));
                paint.setColor(selected ? 0xFF1E88E5
                        : pin.cheapest ? C_ORANGE : 0xFF2E7D32);
                RectF ring = new RectF(bubble.left - dp(2),
                        bubble.top - dp(2), bubble.right + dp(2),
                        bubble.bottom + dp(2));
                canvas.drawRoundRect(ring, dp(7), dp(7), paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }

        /** Cenová pilulka vystředěná pod odznakem stanice. */
        private void drawPricePill(Canvas canvas, Paint paint,
                                   MapPin pin) {
        if (setMapIcons == 1 && pin.price != null) {
            String label = PriceParser.formatPrice(pin.price.price)
                    + ("EUR".equals(pin.price.currency) ? " €" : "");
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(dp(12));
            float pw = paint.measureText(label) + dp(12);
            float ph = dp(20);
            RectF pill = new RectF(pin.x - pw / 2, pin.y + dp(3),
                    pin.x + pw / 2, pin.y + dp(3) + ph);
            paint.setColor(0xFFFFFFFF);
            RectF pillOutline = new RectF(pill.left - dp(2),
                    pill.top - dp(2), pill.right + dp(2),
                    pill.bottom + dp(2));
            canvas.drawRoundRect(pillOutline, dp(11), dp(11), paint);
            paint.setColor(pin.cheapest ? C_ORANGE : 0xE61F1F1F);
            canvas.drawRoundRect(pill, dp(10), dp(10), paint);
            paint.setColor(pin.cheapest ? 0xFF000000 : 0xFF69F0AE);
            Paint.FontMetrics pfm = paint.getFontMetrics();
            canvas.drawText(label, pin.x,
                    pill.centerY() - (pfm.ascent + pfm.descent) / 2,
                    paint);
        }
        }
    }

    // ---- vlastní mapa z dlaždic OpenStreetMap (bez Google klíče) ----

    private class OsmMapView extends View {
        private final Station station;
        private double centerLat;
        private double centerLon;
        private int zoom = 15;
        private float lastX;
        private float lastY;
        private boolean dragging = false;

        OsmMapView(Station st) {
            super(MainActivity.this);
            station = st;
            centerLat = st.lat;
            centerLon = st.lon;
            setBackgroundColor(C_BANNER);
        }

        void zoomBy(int delta) {
            zoom = Math.max(12, Math.min(18, zoom + delta));
            invalidate();
        }

        void recenter() {
            centerLat = station.lat;
            centerLon = station.lon;
            zoom = 15;
            invalidate();
        }

        private double worldSize() {
            return 256.0 * (1 << zoom);
        }

        private double lonToX(double lon) {
            return (lon + 180.0) / 360.0 * worldSize();
        }

        private double latToY(double lat) {
            double rad = Math.toRadians(Math.max(-85.05, Math.min(85.05, lat)));
            return (1.0 - Math.log(Math.tan(rad) + 1.0 / Math.cos(rad)) / Math.PI)
                    / 2.0 * worldSize();
        }

        private double xToLon(double x) {
            return x / worldSize() * 360.0 - 180.0;
        }

        private double yToLat(double y) {
            double n = Math.PI - 2.0 * Math.PI * y / worldSize();
            return Math.toDegrees(Math.atan(Math.sinh(n)));
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = event.getX();
                    lastY = event.getY();
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging) return true;
                    double dx = event.getX() - lastX;
                    double dy = event.getY() - lastY;
                    lastX = event.getX();
                    lastY = event.getY();
                    double cx = lonToX(centerLon) - dx;
                    double cy = latToY(centerLat) - dy;
                    centerLon = xToLon(cx);
                    centerLat = yToLat(cy);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        private void requestTile(final int z, final int x, final int y) {
            requestTileShared(this, z, x, y);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (station.lat == 0 && station.lon == 0) {
                paint.setColor(C_GREY);
                paint.setTextSize(dp(15));
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("Stanice nemá souřadnice, mapa se nezobrazí.",
                        w / 2f, h / 2f, paint);
                return;
            }
            double cx = lonToX(centerLon);
            double cy = latToY(centerLat);
            double left = cx - w / 2.0;
            double top = cy - h / 2.0;
            int maxTile = (1 << zoom) - 1;
            int x0 = (int) Math.floor(left / 256.0);
            int x1 = (int) Math.floor((left + w) / 256.0);
            int y0 = (int) Math.floor(top / 256.0);
            int y1 = (int) Math.floor((top + h) / 256.0);
            boolean drewTile = false;
            for (int tx = x0; tx <= x1; tx++) {
                for (int ty = y0; ty <= y1; ty++) {
                    if (ty < 0 || ty > maxTile) continue;
                    int wrappedX = ((tx % (maxTile + 1)) + maxTile + 1) % (maxTile + 1);
                    String key = zoom + "/" + wrappedX + "/" + ty;
                    Bitmap bmp;
                    synchronized (tileCache) {
                        bmp = tileCache.get(key);
                    }
                    float dx = (float) (tx * 256.0 - left);
                    float dy = (float) (ty * 256.0 - top);
                    if (bmp != null) {
                        canvas.drawBitmap(bmp, null,
                                new Rect((int) dx, (int) dy,
                                        (int) dx + 256, (int) dy + 256), paint);
                        drewTile = true;
                    } else {
                        requestTile(zoom, wrappedX, ty);
                    }
                }
            }
            if (!drewTile) {
                paint.setColor(C_GREY);
                paint.setTextSize(dp(15));
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("Mapa se načítá… (bez internetu se dlaždice "
                        + "nezobrazí)", w / 2f, h / 2f - dp(10), paint);
                canvas.drawText(String.format(Locale.US, "%.5f, %.5f",
                        station.lat, station.lon), w / 2f, h / 2f + dp(16), paint);
            }
            // Moje poloha – modrá tečka
            if (currentLocation != null) {
                float mx = (float) (lonToX(currentLocation.getLongitude()) - left);
                float my = (float) (latToY(currentLocation.getLatitude()) - top);
                if (mx >= -20 && mx <= w + 20 && my >= -20 && my <= h + 20) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFFFFFFFF);
                    canvas.drawCircle(mx, my, dp(9), paint);
                    paint.setColor(0xFF1E88E5);
                    canvas.drawCircle(mx, my, dp(7), paint);
                }
            }
            // Špendlík stanice s odznakem značky
            float sx = (float) (lonToX(station.lon) - left);
            float sy = (float) (latToY(station.lat) - top);
            String[] badge = badgeForStation(station);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            float bw = dp(64);
            float bh = dp(40);
            RectF bubble = new RectF(sx - bw / 2, sy - bh - dp(14),
                    sx + bw / 2, sy - dp(14));
            canvas.drawRoundRect(bubble, dp(6), dp(6), paint);
            Path tri = new Path();
            tri.moveTo(sx - dp(8), sy - dp(15));
            tri.lineTo(sx + dp(8), sy - dp(15));
            tri.lineTo(sx, sy);
            tri.close();
            canvas.drawPath(tri, paint);
            paint.setColor(Color.parseColor(badge[1]));
            RectF inner = new RectF(bubble.left + dp(4), bubble.top + dp(4),
                    bubble.right - dp(4), bubble.bottom - dp(4));
            canvas.drawRoundRect(inner, dp(4), dp(4), paint);
            paint.setColor(Color.parseColor(badge[2]));
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(dp(13));
            paint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = paint.getFontMetrics();
            canvas.drawText(badge[0], sx,
                    inner.centerY() - (fm.ascent + fm.descent) / 2, paint);
            // Atribuce
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(dp(10));
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(0xCC000000);
            String attrib = "Powered by Geoapify | © OpenStreetMap contributors";
            float tw = paint.measureText(attrib);
            canvas.drawRect(0, h - dp(16), tw + dp(8), h, paint);
            paint.setColor(0xFFFFFFFF);
            canvas.drawText(attrib, dp(4), h - dp(5), paint);
        }
    }


    // --------------------------------------------------------- nastavení

    private void loadSettings() {
        SharedPreferences p = getSharedPreferences("settings", MODE_PRIVATE);
        setSort = p.getInt("sort", 0);
        // Migrace: staré hodnoty (natural95/diesel/…) jsou zároveň
        // kódy katalogu; neznámá hodnota spadne na výchozí palivo.
        setPrimaryFuel = Fuels.normalizeCode(
                p.getString("primaryFuel", PriceParser.KEY_95));
        if (!Fuels.isKnown(setPrimaryFuel)) setPrimaryFuel = PriceParser.KEY_95;
        setSecondaryEnabled = p.getBoolean("secondaryEnabled", false);
        setSecondaryFuel = Fuels.normalizeCode(
                p.getString("secondaryFuel", PriceParser.KEY_98));
        if (!Fuels.isKnown(setSecondaryFuel)) {
            setSecondaryFuel = PriceParser.KEY_98;
        }
        setNearbyLimit = p.getInt("nearbyLimit", 20);
        // Filtr provozovatelů: nový klíč "operators" (jména katalogu
        // oddělená novým řádkem, prázdné = Všechny). Migrace ze
        // starého jednoho provozovatele "operator" (značka z dat,
        // třeba EuroOil nebo ARMEX) na katalog.
        setOperators.clear();
        String savedOperators = p.getString("operators", null);
        if (savedOperators != null) {
            for (String name : savedOperators.split("\n")) {
                if (Operators.isCatalogue(name.trim())) {
                    setOperators.add(name.trim());
                }
            }
        } else {
            String oldOperator = p.getString("operator", "");
            if (oldOperator != null && !oldOperator.trim().isEmpty()) {
                String mapped = Operators.mapBrand(oldOperator);
                setOperators.add(mapped != null ? mapped : Operators.OSTATNI);
                saveOperators();
            }
        }
        setPriceFilter = p.getInt("priceFilter", 0);
        setOnlyOpen = p.getBoolean("onlyOpen", false);
        setRowInfo = p.getInt("rowInfo", 0);
        if (setRowInfo < 0 || setRowInfo > 3) setRowInfo = 0;
        setRowServices.clear();
        String savedServices = p.getString("rowServices", null);
        if (savedServices == null) {
            for (String[] def : SERVICES) setRowServices.add(def[0]);
        } else if (!savedServices.isEmpty()) {
            for (String code : savedServices.split(",")) {
                for (String[] def : SERVICES) {
                    if (def[0].equals(code.trim())) setRowServices.add(def[0]);
                }
            }
        }
        setRowServiceOrder.clear();
        String savedOrder = p.getString("rowServiceOrder", null);
        if (savedOrder != null && !savedOrder.isEmpty()) {
            for (String code : savedOrder.split(",")) {
                String c = code.trim();
                for (String[] def : SERVICES) {
                    if (def[0].equals(c) && !setRowServiceOrder.contains(c)) {
                        setRowServiceOrder.add(c);
                    }
                }
            }
        }
        for (String code : ROW_SERVICE_PRIORITY) {
            if (!setRowServiceOrder.contains(code)) {
                setRowServiceOrder.add(code);
            }
        }
        // Nová služba Platba penězi (v0.10.3): jednou ji přidej
        // do zobrazovaných služeb i těm, kdo už mají uložený výběr.
        if (!p.getBoolean("cashRowDefault", false)) {
            setRowServices.add("CASH");
            p.edit().putBoolean("cashRowDefault", true).apply();
        }
        setTheme = p.getInt("theme", 1);
        if (setTheme < 0 || setTheme > 2) setTheme = 1;
        setCorridorKm = p.getInt("corridorKm", 2);
        if (setCorridorKm != 1 && setCorridorKm != 2 && setCorridorKm != 5) {
            setCorridorKm = 2;
        }
        setMapIcons = p.getInt("mapIcons", 1);
        if (setMapIcons != 0 && setMapIcons != 1) setMapIcons = 1;
        setNavApp = p.getString("navApp", "Ostatní");
        setGpsAtStart = p.getBoolean("gpsAtStart", true);
        setPriceUpdate = p.getString("priceUpdate", "start");
        setCommunity = p.getBoolean("community", true);
        setVerifiedNotifications =
                p.getBoolean("verifiedNotifications", false);
    }

    private SharedPreferences.Editor settingsEditor() {
        return getSharedPreferences("settings", MODE_PRIVATE).edit();
    }

    private interface ChoiceCallback {
        void onChoice(int index);
    }

    /** Nastavení jako celoobrazovková obrazovka (ne dialog):
     *  v0.10.11/v0.10.12 se v celoobrazovkovém AlertDialogu horní
     *  pruh roztáhl přes celou obrazovku a řádky zmizely (Marek
     *  15. 12. 2026, "Stále stejné"). Detail, mapa i výběr z mapy
     *  jedou přes setContentView a fungují, takže Nastavení teď
     *  taky: kořen svislý MATCH_PARENT, pruh pevných 64 dp,
     *  ScrollView zbytek výšky (váha 1), řádky sestavené ještě
     *  před zobrazením. */
    private void showSettings() {
        adminOpen = false;
        myReportsOpen = false;
        settingsOpen = true;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Tlačítko Zpět místo šipky a nadpis uprostřed
        // (Marek 15. 12. 2026).
        root.addView(topBar("Nastavení", 20, v -> closeSettings(), null));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        settingsRoot = new LinearLayout(this);
        settingsRoot.setOrientation(LinearLayout.VERTICAL);
        // Spodní odsazení, aby šel seznam Nastavení odrolovat
        // až na poslední řádek i při velkém písmu.
        settingsRoot.setPadding(0, 0, 0, dp(32));
        settingsRoot.setLayoutParams(new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setClipToPadding(false);
        scroll.addView(settingsRoot);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(scroll);

        buildSettingsRows();
        setContentView(root);
    }

    private void closeSettings() {
        settingsOpen = false;
        settingsRoot = null;
        setContentView(mainRoot);
        refreshList();
    }

    /** Přepínač „Upozornění na ověření ceny“ (v0.10.21).
     *  Zapnutí na Androidu 13+ nejdřív vyžádá povolení
     *  oznámení; dokud není povolené, přepínač zůstává
     *  poctivě vypnutý (řádek se překreslí) a zapne se až
     *  po povolení v onRequestPermissionsResult. */
    private void onVerifiedNotificationsToggle(boolean checked) {
        if (!checked) {
            setVerifiedNotifications = false;
            settingsEditor().putBoolean("verifiedNotifications", false)
                    .apply();
            VerifiedPriceNotifier.onDisabled(this);
            afterSettingChange();
            toast("Upozornění na ověření ceny vypnuto.");
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(
                        Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            // Zaškrtávátko se překreslením vrátí na vypnuto;
            // zapnutí dokončí výsledek povolení.
            afterSettingChange();
            requestPermissions(new String[]{
                    Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATIONS);
            return;
        }
        enableVerifiedNotifications();
    }

    private void enableVerifiedNotifications() {
        setVerifiedNotifications = true;
        settingsEditor().putBoolean("verifiedNotifications", true).apply();
        VerifiedPriceNotifier.onEnabled(this);
        afterSettingChange();
        toast(setCommunity
                ? "Upozornění na ověření ceny zapnuto. Aplikace teď "
                        + "zkontroluje tvoje ceny a pak zhruba každých "
                        + "6 hodin na pozadí."
                : "Upozornění zapnuto, ale kontrola poběží až po "
                        + "zapnutí Komunitních cen – bez nich se "
                        + "server nekontaktuje.");
    }

    private void buildSettingsRows() {
        if (settingsRoot == null) return;
        settingsRoot.removeAllViews();

        settingsRoot.addView(settingsSection("Vzhled"));
        String[] themeLabels = {"Světlý", "Tmavý", "Podle systému"};
        settingsRoot.addView(settingRow("Motiv", themeLabels[setTheme], true,
                v -> choiceDialog("Motiv", themeLabels, setTheme, i -> {
                    if (i == setTheme) return;
                    setTheme = i;
                    // Restart aplikace překreslí všechny obrazovky
                    // v novém motivu; Nastavení se znovu otevře.
                    settingsEditor().putInt("theme", i)
                            .putBoolean("reopenSettings", true).apply();
                    recreate();
                })));
        settingsRoot.addView(settingNote(
                "Světlý, tmavý, nebo podle nastavení telefonu. "
                        + "Po změně se aplikace krátce restartuje."));

        settingsRoot.addView(settingsSection("Filtrování/Třídění"));
        String[] sortLabels = {"Vzdálenost", "Cena", "Název"};
        settingsRoot.addView(settingRow("Třídění", sortLabels[setSort], true,
                v -> choiceDialog("Třídění", sortLabels, setSort, i -> {
                    setSort = i;
                    settingsEditor().putInt("sort", i).apply();
                    afterSettingChange();
                })));
        settingsRoot.addView(settingRow("Typ paliva", fuelLabel(setPrimaryFuel), true,
                v -> choiceDialog("Typ paliva", FUEL_LABELS,
                        fuelIndex(setPrimaryFuel), i -> {
                            setPrimaryFuel = FUEL_KEYS[i];
                            settingsEditor().putString("primaryFuel", setPrimaryFuel).apply();
                            afterSettingChange();
                        })));
        settingsRoot.addView(settingCheckRow("Povolit sekundární palivo",
                setSecondaryEnabled, checked -> {
                    setSecondaryEnabled = checked;
                    settingsEditor().putBoolean("secondaryEnabled", checked).apply();
                    afterSettingChange();
                }));
        settingsRoot.addView(settingRow("Typ paliva (sekundární)",
                fuelLabel(setSecondaryFuel), setSecondaryEnabled,
                v -> choiceDialog("Typ paliva (sekundární)", FUEL_LABELS,
                        fuelIndex(setSecondaryFuel), i -> {
                            setSecondaryFuel = FUEL_KEYS[i];
                            settingsEditor().putString("secondaryFuel", setSecondaryFuel).apply();
                            afterSettingChange();
                        })));
        settingsRoot.addView(settingRow("Okolí", "Nejbližších " + setNearbyLimit, true,
                v -> {
                    String[] opts = {"Nejbližších 10", "Nejbližších 20", "Nejbližších 50"};
                    int[] vals = {10, 20, 50};
                    int cur = setNearbyLimit == 10 ? 0 : setNearbyLimit == 50 ? 2 : 1;
                    choiceDialog("Okolí", opts, cur, i -> {
                        setNearbyLimit = vals[i];
                        settingsEditor().putInt("nearbyLimit", setNearbyLimit).apply();
                        afterSettingChange();
                    });
                }));
        settingsRoot.addView(settingRow("Provozovatel",
                operatorsSummary(), true,
                v -> operatorDialog()));
        settingsRoot.addView(settingNote(
                "Filtr platí pro Moje okolí, hledání a Trasu; "
                        + "Oblíbené stanice se zobrazují vždy."));
        settingsRoot.addView(settingCheckRow("Pouze s certifikátem kvality",
                false, null));
        settingsRoot.addView(settingNote("Data o certifikátu kvality zatím nemáme."));
        settingsRoot.addView(settingCheckRow("Pouze DFC", false, null));
        settingsRoot.addView(settingNote("Data o DFC zatím nemáme."));
        String[] priceFilterLabels = {"Všechny ceny", "Jen s cenou",
                "Jen dnešní ceny", "Ceny do 7 dnů"};
        settingsRoot.addView(settingRow("Filtr cen", priceFilterLabels[setPriceFilter],
                true, v -> choiceDialog("Filtr cen", priceFilterLabels, setPriceFilter,
                        i -> {
                            setPriceFilter = i;
                            settingsEditor().putInt("priceFilter", i).apply();
                            afterSettingChange();
                        })));

        settingsRoot.addView(settingCheckRow("Jen otevřené stanice",
                setOnlyOpen, checked -> {
                    setOnlyOpen = checked;
                    settingsEditor().putBoolean("onlyOpen", checked).apply();
                    afterSettingChange();
                }));
        settingsRoot.addView(settingNote(
                "V okolí a hledání zůstanou jen právě otevřené stanice; "
                        + "stanice bez známé otevírací doby se skryjí."));
        String[] rowInfoLabels = {"Služby (WC, kompresor, AdBlue…)",
                "Typy paliv", "Služby i paliva", "Nic"};
        settingsRoot.addView(settingRow("Pod názvem stanice zobrazovat",
                rowInfoLabels[setRowInfo], true,
                v -> choiceDialog("Pod názvem stanice zobrazovat",
                        rowInfoLabels, setRowInfo, i -> {
                            setRowInfo = i;
                            settingsEditor().putInt("rowInfo", i).apply();
                            afterSettingChange();
                        })));
        settingsRoot.addView(settingNote(
                "Ikony pod názvem v seznamu stanic. Vejde se jich tolik, "
                        + "kolik dovolí šířka displeje, nejvýš 6; známé "
                        + "služby mají přednost WC, vysavač, kompresor, "
                        + "AdBlue. Chybějící ikona znamená, že službu "
                        + "z dat neznáme."));
        settingsRoot.addView(settingRow("Zobrazované služby",
                rowServicesSummary(), true,
                v -> rowServicesDialog()));
        settingsRoot.addView(settingNote(
                "Které služby se smí ukázat pod názvem stanice v seznamu "
                        + "(třeba jen WC, nebo i kompresor). V detailu "
                        + "stanice zůstávají všechny služby."));

        settingsRoot.addView(settingsSection("Mapa/Navigace/Poloha"));
        String[] corridorLabels = {"1 km", "2 km", "5 km"};
        int[] corridorVals = {1, 2, 5};
        int corridorCur = setCorridorKm == 1 ? 0 : setCorridorKm == 5 ? 2 : 1;
        settingsRoot.addView(settingRow("Šířka koridoru trasy",
                setCorridorKm + " km od trasy", true,
                v -> choiceDialog("Šířka koridoru trasy", corridorLabels,
                        corridorCur, i -> {
                            setCorridorKm = corridorVals[i];
                            settingsEditor().putInt("corridorKm",
                                    setCorridorKm).apply();
                            afterSettingChange();
                        })));
        settingsRoot.addView(settingNote(
                "V záložce Trasa se hledají stanice do této vzdálenosti "
                        + "od čáry trasy. Zajížďka se počítá přibližně "
                        + "tam a zpět."));
        String[] navLabels = {"Zeptat se", "Ostatní", "Mapy.com",
                "Google Maps", "Waze"};
        int navCur = 0;
        for (int i = 0; i < navLabels.length; i++) {
            if (navLabels[i].equals(setNavApp)) navCur = i;
        }
        final int navCurrent = navCur;
        settingsRoot.addView(settingRow("Navigace", setNavApp, true,
                v -> choiceDialog("Navigace", navLabels, navCurrent, i -> {
                    setNavApp = navLabels[i];
                    settingsEditor().putString("navApp", setNavApp).apply();
                    afterSettingChange();
                })));
        settingsRoot.addView(settingNote(
                "Zeptat se = při každém klepnutí na Navigovat si "
                        + "vybereš navigační aplikaci (Mapy.com, "
                        + "Google Maps, Waze, nebo jinou)."));
        String[] mapIconLabels = {"Odznaky", "Odznaky + ceny"};
        settingsRoot.addView(settingRow("Ikony na mapě",
                mapIconLabels[setMapIcons], true,
                v -> choiceDialog("Ikony na mapě", mapIconLabels,
                        setMapIcons, i -> {
                            setMapIcons = i;
                            settingsEditor().putInt("mapIcons", i).apply();
                            afterSettingChange();
                        })));
        settingsRoot.addView(settingNote(
                "Mapa stanic se otevírá ikonou mapy v horním pruhu. "
                        + "Cena pod odznakem je pro primární palivo; "
                        + "nejlevnější stanice ve výřezu je zvýrazněná."));
        settingsRoot.addView(settingCheckRow("Kontrola GPS při startu",
                setGpsAtStart, checked -> {
                    setGpsAtStart = checked;
                    settingsEditor().putBoolean("gpsAtStart", checked).apply();
                    afterSettingChange();
                }));

        settingsRoot.addView(settingsSection("Komunita"));
        settingsRoot.addView(settingCheckRow("Komunitní ceny",
                setCommunity, checked -> {
                    setCommunity = checked;
                    settingsEditor().putBoolean("community", checked).apply();
                    for (Station st : allStations) applyOverride(st);
                    if (checked) {
                        syncCommunity(true);
                        // Upozornění na ověření ceny smí server
                        // kontaktovat jen při zapnuté komunitě.
                        if (setVerifiedNotifications) {
                            VerifiedPriceNotifier.onEnabled(this);
                        }
                    } else {
                        VerifiedPriceNotifier.cancelJob(this);
                    }
                    afterSettingChange();
                }));
        settingsRoot.addView(settingNote(
                "Zapnuto: uložené ceny, úpravy stanic a nově přidané "
                        + "stanice se anonymně odesílají na komunitní "
                        + "server (stanice, palivo, cena, čas a poloha "
                        + "hlášení pro kontrolu vzdálenosti do 300 m; "
                        + "bez jména a e-mailu) a stahují se ceny, úpravy "
                        + "i nové stanice ostatních. "
                        + "Vypnuto: žádná komunikace se serverem, ceny "
                        + "i úpravy jen z tohoto telefonu jako dřív "
                        + "a hlášení obsahu (Nahlásit) nelze odeslat."));
        settingsRoot.addView(settingCheckRow(
                "Upozornění na ověření ceny",
                setVerifiedNotifications,
                checked -> onVerifiedNotificationsToggle(checked)));
        settingsRoot.addView(settingNote(
                "Zapnuto: aplikace zhruba každých 6 hodin na pozadí "
                        + "(a při otevření) zkontroluje na komunitním "
                        + "serveru, jestli tvoje dosud neověřená cena "
                        + "už byla ověřena, a ukáže oznámení "
                        + "v telefonu. Kontrola používá mobilní data "
                        + "nebo Wi-Fi i na pozadí a trochu baterie. "
                        + "Funguje jen při zapnutých Komunitních "
                        + "cenách; při jejich vypnutí se server "
                        + "nekontaktuje. Ceny ověřené už dřív "
                        + "oznámení nevyvolají – jen ty, které "
                        + "aplikace nejdřív viděla jako neověřené."));
        if (setVerifiedNotifications && Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(
                        Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            settingsRoot.addView(settingNote(
                    "⚠ Oznámení nejsou v telefonu povolená, takže se "
                            + "upozornění nezobrazí. Povol je "
                            + "v nastavení telefonu: Nastavení → "
                            + "Aplikace → Ceny u pumpy → Oznámení."));
        }
        settingsRoot.addView(settingRow("Moje hlášení",
                "Tvoje nahlášené ceny a jejich stav", true,
                v -> showMyReports(true)));
        settingsRoot.addView(settingNote(
                "Všechny ceny, které jsi nahlásil: stanice, palivo, "
                        + "cena, čas a stav (ověřená, neověřená, "
                        + "čeká na odeslání, nepřijatá komunitou, "
                        + "jen v telefonu), seskupené podle stanic. "
                        + "Smazat jde všechna hlášení stanice, "
                        + "nebo jen určitá cena."));
        settingsRoot.addView(settingRow("Smazat všechny moje údaje",
                "Ceny, úpravy a hlášení ze serveru i z telefonu",
                true, v -> confirmDeleteAllMyData()));
        settingsRoot.addView(settingNote(
                "Smaže ze serveru všechny tvoje nahlášené ceny, "
                        + "úpravy stanic, tebou přidané stanice, "
                        + "hlášení obsahu i anonymní označení "
                        + "zařízení a v telefonu místní záznamy "
                        + "a fronty k odeslání. Akci nelze vrátit."));
        settingsRoot.addView(settingsSection("Další"));
        String[] updateLabels = {"Při startu", "Ručně"};
        settingsRoot.addView(settingRow("Aktualizace cen",
                "start".equals(setPriceUpdate) ? "Při startu" : "Ručně", true,
                v -> choiceDialog("Aktualizace cen", updateLabels,
                        "start".equals(setPriceUpdate) ? 0 : 1, i -> {
                            setPriceUpdate = i == 0 ? "start" : "manual";
                            settingsEditor().putString("priceUpdate", setPriceUpdate).apply();
                            if (i == 0) manualRefreshPrices();
                            afterSettingChange();
                        })));
        settingsRoot.addView(settingNote(
                "Ručně = místní ceny se načtou až klepnutím na ikonu polohy; "
                        + "klepnutí zároveň synchronizuje komunitní ceny."));
        settingsRoot.addView(settingRow("Statistika cen paliv",
                "NATURAL 95, DIESEL…", true, v -> showPriceStats()));
        settingsRoot.addView(settingRow("Jazyk", "Čeština", false, null));

        // Odeslání do komunity a správa hlášení až na konci
        // seznamu (v0.10.18, přání Marka).
        settingsRoot.addView(settingsSection("Komunita – odeslání a správa"));
        settingsRoot.addView(settingRow("Odeslání do komunity",
                queueSummary(), setCommunity, v -> {
                    syncCommunity(true);
                    toast("Synchronizuji komunitu…");
                }));
        // Správa hlášení (v0.10.17, skrytá od v0.10.19): řádek
        // se ukazuje až po odemčení 10 klepnutími na verzi
        // v O aplikaci; uložený token sám neodemyká.
        // token se zadává až na obrazovce správy a zůstává
        // v tomto telefonu. Funguje i při vypnutých komunitních
        // cenách – jde o výslovnou akci správce.
        if (adminUnlocked()) {
        settingsRoot.addView(settingRow("Správa hlášení",
                adminTokenSaved()
                        ? "Otevřená hlášení obsahu · token uložen"
                                + " v tomto telefonu"
                        : "Otevřená hlášení obsahu · jen pro správce",
                true, v -> showAdminReports()));
        settingsRoot.addView(settingNote(
                "Vyřízení hlášení obsahu (falešná cena, urážlivý "
                        + "název, spam) přímo v aplikaci místo "
                        + "webové administrace. Vyžaduje token "
                        + "administrace ze serveru."));
        }

    }

    // -------------------------------------- moje hlášení (v0.10.26)
    // Vlastní nahlášené ceny: server (GET /v1/my-reports, jen při
    // zapnutých Komunitních cenách) sloučený s místními záznamy
    // a frontou odeslání, takže jsou vidět i čekající, odmítnutá
    // a čistě místní hlášení. Smazání maže serverové hlášení
    // (POST /v1/reports/{id}/delete) i místní záznam a položku
    // fronty, aby se znovu neodeslalo. Obrazovka jako Správa
    // hlášení: celoobrazovková, obsah roluje, tlačítko obnovení
    // pevně dole (velké písmo).

    private void showMyReports(boolean fromSettings) {
        myReportsOpen = true;
        myReportsFromSettings = fromSettings;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(topBar("Moje hlášení", 20,
                v -> closeMyReports(), null));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(32));
        box.setLayoutParams(new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setClipToPadding(false);
        scroll.addView(box);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(scroll);

        box.addView(text(
                "Stanice, u kterých jsi nahlásil ceny, "
                        + "od nejnovějšího hlášení. Klepnutím na "
                        + "stanici můžeš smazat všechna její "
                        + "hlášení, nebo jen určitou cenu.",
                14, C_GREY, false));
        myReportsStatusView = text("", 15, C_GREY, false);
        myReportsStatusView.setPadding(0, dp(12), 0, 0);
        box.addView(myReportsStatusView);
        myReportsListBox = new LinearLayout(this);
        myReportsListBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(myReportsListBox);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(C_HEADER);
        bottom.setPadding(dp(16), dp(4), dp(16), dp(12));
        myReportsLoadButton = actionButton(
                "Obnovit moje hlášení", 0xFF3949AB);
        myReportsLoadButton.setOnClickListener(
                v -> loadMyReports(null));
        bottom.addView(myReportsLoadButton);
        root.addView(bottom);

        setContentView(root);
        loadMyReports(null);
    }

    private void closeMyReports() {
        myReportsOpen = false;
        myReportsStatusView = null;
        myReportsListBox = null;
        myReportsLoadButton = null;
        if (myReportsFromSettings) {
            showSettings();
        } else {
            setContentView(mainRoot);
            refreshList();
        }
    }

    private void setMyReportsStatus(String message, boolean error) {
        if (myReportsStatusView == null) return;
        myReportsStatusView.setText(message);
        myReportsStatusView.setTextColor(error ? C_RED : C_GREY);
    }

    private void setMyReportsBusy(boolean busy) {
        myReportsBusy = busy;
        if (myReportsLoadButton != null) {
            myReportsLoadButton.setEnabled(!busy);
            myReportsLoadButton.setText(busy
                    ? "Načítám…" : "Obnovit moje hlášení");
        }
    }

    /** Místní vlastní hlášení ze záznamů + fronty odeslání. */
    private List<CommunityLogic.MyReport> localOwnReports() {
        List<CommunityLogic.MyReport> out = new ArrayList<>();
        synchronized (queueLock) {
            for (int i = 0; i < records.length(); i++) {
                JSONObject rec = records.optJSONObject(i);
                if (rec == null) continue;
                long ts = rec.optLong("timestamp");
                String stationId = rec.isNull("stationId")
                        ? "" : rec.optString("stationId");
                for (String code : FUEL_KEYS) {
                    if (!rec.has(code)) continue;
                    JSONObject queueItem = null;
                    for (int j = 0; j < uploadQueue.length(); j++) {
                        JSONObject q = uploadQueue.optJSONObject(j);
                        if (q != null && q.optLong("clientTs") == ts
                                && code.equals(q.optString("fuel"))) {
                            queueItem = q;
                            break;
                        }
                    }
                    CommunityLogic.MyReport r =
                            new CommunityLogic.MyReport(0,
                                    rec.optString("station"), code,
                                    rec.optDouble(code),
                                    rec.optString("currency", "CZK"),
                                    false, false);
                    r.stationId = stationId;
                    r.stationAddress = rec.optString("address");
                    r.timestampMs = ts;
                    r.localRecordTs = ts;
                    if (queueItem != null) {
                        r.id = queueItem.optLong("reportId");
                        r.queueKey = queueItem.optString("key");
                        if (r.stationId.isEmpty()) {
                            r.stationId =
                                    queueItem.optString("stationId");
                        }
                        r.status = CommunityLogic.ownStatusFromQueue(
                                queueItem.optString("status"),
                                queueItem.optBoolean("unverified"),
                                queueItem.optBoolean(
                                        "awaitingConfirmation"));
                    } else {
                        r.status = CommunityLogic.ownStatusFromQueue(
                                null, false, false);
                    }
                    r.verified = r.status
                            == CommunityLogic.OWN_VERIFIED;
                    out.add(r);
                }
            }
        }
        return out;
    }

    /** Načte moje hlášení: místní hned, serverová (při zapnuté
     *  komunitě) doplní a sloučí. overrideMessage zůstane vidět
     *  nad obnoveným seznamem (po smazání). */
    private void loadMyReports(String overrideMessage) {
        if (myReportsBusy) return;
        List<CommunityLogic.MyReport> local = localOwnReports();
        if (!setCommunity) {
            renderMyReports(CommunityLogic.mergeOwnReports(
                    null, local));
            setMyReportsStatus((overrideMessage == null
                    ? "" : overrideMessage + "\n")
                    + "Komunitní ceny jsou vypnuté, takže se "
                    + "server nekontaktuje a ukazují se jen "
                    + "hlášení z tohoto telefonu.", false);
            return;
        }
        String token = getSharedPreferences("community", MODE_PRIVATE)
                .getString("token", "");
        if (token == null || token.isEmpty()) {
            renderMyReports(CommunityLogic.mergeOwnReports(
                    null, local));
            setMyReportsStatus((overrideMessage == null
                    ? "" : overrideMessage + "\n")
                    + "Z tohoto zařízení zatím žádné hlášení "
                    + "na server neodešlo; ukazují se hlášení "
                    + "z telefonu.", false);
            return;
        }
        // Místní seznam hned, ať obrazovka není prázdná při
        // pomalé síti; po odpovědi serveru se sloučí.
        renderMyReports(CommunityLogic.mergeOwnReports(null, local));
        setMyReportsBusy(true);
        setMyReportsStatus("Načítám hlášení ze serveru…", false);
        new Thread(() -> {
            Object[] res = httpJson("GET", "/v1/my-reports",
                    null, token);
            int code = (Integer) res[0];
            JSONObject resp = (JSONObject) res[1];
            handler.post(() -> {
                if (!myReportsOpen) {
                    myReportsBusy = false;
                    return;
                }
                setMyReportsBusy(false);
                if (code == 200) {
                    JSONArray arr = resp.optJSONArray("reports");
                    List<CommunityLogic.MyReport> server =
                            new ArrayList<>();
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            String name = o.isNull("station_name")
                                    ? "" : o.optString("station_name");
                            CommunityLogic.MyReport r =
                                    new CommunityLogic.MyReport(
                                            o.optLong("id"), name,
                                            Fuels.normalizeCode(
                                                    o.optString("fuel")),
                                            o.optDouble("price"),
                                            o.optString("currency",
                                                    "CZK"),
                                            o.optBoolean("verified"),
                                            o.optBoolean("hidden"));
                            r.stationId = o.optString("station_id");
                            r.timestampMs =
                                    o.optLong("server_ts") * 1000L;
                            r.status = CommunityLogic
                                    .ownStatusFromServer(r.verified,
                                            r.hidden);
                            if (r.stationName.isEmpty()) {
                                r.stationName =
                                        stationNameById(r.stationId);
                            }
                            r.stationAddress =
                                    stationAddressById(r.stationId);
                            server.add(r);
                        }
                    }
                    List<CommunityLogic.MyReport> merged =
                            CommunityLogic.mergeOwnReports(server,
                                    localOwnReports());
                    renderMyReports(merged);
                    String count = merged.isEmpty()
                            ? "Zatím žádná hlášení."
                            : "Hlášení celkem: " + merged.size()
                                    + " (ze serveru nejnovějších "
                                    + "nejvýš 100).";
                    setMyReportsStatus(overrideMessage == null
                            ? count
                            : overrideMessage + "\n" + count, false);
                } else {
                    setMyReportsStatus((overrideMessage == null
                            ? "" : overrideMessage + "\n")
                            + (code == 0
                                    ? "Server se nepodařilo kontaktovat "
                                            + "(síť); ukazují se "
                                            + "hlášení z telefonu."
                                    : "Načtení ze serveru selhalo ("
                                            + CommunityLogic.czechError(
                                                    resp.optString(
                                                            "error"), 0)
                                            + "); ukazují se hlášení "
                                            + "z telefonu."),
                            true);
                }
            });
        }).start();
    }

    private String stationNameById(String stationId) {
        Station st = stationById(stationId);
        return st == null || st.name.isEmpty()
                ? "Stanice" : st.name;
    }

    private String stationAddressById(String stationId) {
        Station st = stationById(stationId);
        return st == null ? "" : st.address;
    }

    private void renderMyReports(
            List<CommunityLogic.MyReport> reports) {
        if (myReportsListBox == null) return;
        myReportsListBox.removeAllViews();
        if (reports.isEmpty()) {
            TextView empty = text("Zatím jsi žádnou cenu nenahlásil.",
                    15, C_GREY, false);
            empty.setPadding(0, dp(16), 0, 0);
            myReportsListBox.addView(empty);
            return;
        }
        SimpleDateFormat fmt =
                new SimpleDateFormat("d. M. yyyy HH:mm", CS);
        for (CommunityLogic.MyReportGroup g
                : CommunityLogic.groupOwnReportsByStation(reports)) {
            myReportsListBox.addView(myReportGroupCard(g, fmt));
        }
    }

    /** Barva stavu vlastního hlášení podle tématu (v0.10.28):
     *  ověřená zeleně, neověřená/čekající oranžově, nepřijatá
     *  a skrytá červeně, jen v telefonu šedě. Odstíny C_GREEN/
     *  C_ORANGE/C_RED/C_GREY se mění se světlým/tmavým tématem,
     *  takže text zůstane čitelný v obou. */
    private int myReportStatusColor(int status) {
        switch (CommunityLogic.ownReportStatusColorKind(status)) {
            case CommunityLogic.OWN_COLOR_GREEN:
                return C_GREEN;
            case CommunityLogic.OWN_COLOR_ORANGE:
                return C_ORANGE;
            case CommunityLogic.OWN_COLOR_RED:
                return C_RED;
            default:
                return C_GREY;
        }
    }

    /** Karta stanice v Mojich hlášeních (v0.10.27): klepnutí
     *  nabídne smazat všechna hlášení pumpy, nebo jen určitou
     *  cenu. */
    private View myReportGroupCard(CommunityLogic.MyReportGroup g,
                                   SimpleDateFormat fmt) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(14));
        card.setBackground(rounded(C_HEADER, 12));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = dp(12);
        card.setLayoutParams(cardLp);
        String station = g.stationName == null
                || g.stationName.isEmpty()
                ? "Stanice" : g.stationName;
        card.addView(text(station, 17, C_TEXT, true));
        StringBuilder sb = new StringBuilder();
        if (g.stationAddress != null && !g.stationAddress.isEmpty()) {
            sb.append(g.stationAddress).append("\n");
        }
        int n = g.reports.size();
        sb.append(n == 1 ? "1 hlášení ceny"
                : n + " hlášení cen");
        if (g.latestMs > 0) {
            sb.append(" · naposledy ")
                    .append(fmt.format(new Date(g.latestMs)))
                    .append(" · ").append(ageLabel(g.latestMs));
        }
        TextView meta = text(sb.toString(), 15, C_GREY, false);
        meta.setPadding(0, dp(6), 0, 0);
        card.addView(meta);
        // Souhrn stavů na kartě stejnou barvou jako v detailu
        // (v0.10.28), např. „● 3 ověřená · ● 1 neověřená…“.
        java.util.Map<Integer, Integer> byStatus =
                new java.util.LinkedHashMap<>();
        for (CommunityLogic.MyReport r : g.reports) {
            Integer c = byStatus.get(r.status);
            byStatus.put(r.status, c == null ? 1 : c + 1);
        }
        SpannableStringBuilder states =
                new SpannableStringBuilder();
        for (java.util.Map.Entry<Integer, Integer> e
                : byStatus.entrySet()) {
            if (states.length() > 0) states.append("  ·  ");
            int start = states.length();
            states.append("● ").append(String.valueOf(e.getValue()))
                    .append(" ").append(CommunityLogic
                            .ownReportStatusLabel(e.getKey()));
            states.setSpan(new ForegroundColorSpan(
                    myReportStatusColor(e.getKey())),
                    start, states.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            states.setSpan(new StyleSpan(Typeface.BOLD),
                    start, states.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        TextView stateView = text("", 14, C_GREY, false);
        stateView.setText(states);
        stateView.setPadding(0, dp(6), 0, 0);
        card.addView(stateView);
        TextView hint = text("Klepnutím zobrazíš ceny a smazání ›",
                14, C_LINK, false);
        hint.setPadding(0, dp(8), 0, 0);
        card.addView(hint);
        card.setOnClickListener(v -> showMyReportGroup(g, fmt));
        return card;
    }

    /** Detail stanice v Mojich hlášeních: všechna hlášení
     *  najednou, nebo smazání určité ceny. Tlačítka pod sebou
     *  přes celou šířku (velké písmo), seznam roluje. */
    private void showMyReportGroup(CommunityLogic.MyReportGroup g,
                                   SimpleDateFormat fmt) {
        if (myReportsBusy) return;
        String station = g.stationName == null
                || g.stationName.isEmpty()
                ? "Stanice" : g.stationName;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(16));
        box.addView(text(station, 19, C_TEXT, true));
        if (g.stationAddress != null && !g.stationAddress.isEmpty()) {
            TextView addr = text(g.stationAddress, 15, C_GREY, false);
            addr.setPadding(0, dp(4), 0, dp(8));
            box.addView(addr);
        }
        box.addView(text("Chceš smazat všechna hlášení cen "
                + "z této pumpy, nebo jen určitou cenu?",
                15, C_GREY, false));
        Button deleteAll = actionButton(
                "Smazat všechna hlášení z této pumpy ("
                        + g.reports.size() + ")", 0xFFC62828);
        box.addView(deleteAll);
        for (CommunityLogic.MyReport r : g.reports) {
            StringBuilder sb = new StringBuilder();
            sb.append(fuelLabel(r.fuel)).append("  ")
                    .append(CommunityLogic.formatVerifiedPrice(
                            r.price, r.currency)).append("\n");
            sb.append(r.timestampMs > 0
                    ? fmt.format(new Date(r.timestampMs))
                            + " · " + ageLabel(r.timestampMs)
                    : "neznámý čas");
            TextView meta = text(sb.toString(), 15, C_TEXT, false);
            meta.setPadding(0, dp(14), 0, 0);
            box.addView(meta);
            // Stav samostatně a barevně (v0.10.28): ověřená
            // zeleně, neověřená – čeká na potvrzení oranžově,
            // nepřijatá komunitou červeně.
            TextView state = text("Stav: ● " + CommunityLogic
                    .ownReportStatusLabel(r.status),
                    15, myReportStatusColor(r.status), true);
            state.setPadding(0, dp(2), 0, 0);
            box.addView(state);
            Button delete = actionButton("Smazat tuto cenu",
                    0xFF8E2424);
            box.addView(delete);
            // Listener se nastaví až po vytvoření dialogu níže.
            delete.setTag(r);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(scroll);
        Button close = actionButton("Zavřít", C_FIELD);
        close.setMinHeight(dp(56));
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(16), dp(4), dp(16), dp(16));
        bottom.addView(close);
        root.addView(bottom);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root).create();
        deleteAll.setOnClickListener(v -> {
            dialog.dismiss();
            confirmDeleteMyReportGroup(g);
        });
        for (int i = 0; i < box.getChildCount(); i++) {
            View child = box.getChildAt(i);
            if (child.getTag() instanceof CommunityLogic.MyReport) {
                CommunityLogic.MyReport r =
                        (CommunityLogic.MyReport) child.getTag();
                child.setOnClickListener(v -> {
                    dialog.dismiss();
                    confirmDeleteMyReport(r);
                });
            }
        }
        close.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
        styleDialog(dialog);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    (int) (getResources().getDisplayMetrics()
                            .heightPixels * 0.92));
        }
    }

    private String myReportWhere(CommunityLogic.MyReport r) {
        return r.id > 0 && setCommunity
                ? "se smaže ze serveru i z tohoto telefonu"
                : r.id > 0
                        ? "se smaže z tohoto telefonu; kopie na "
                                + "serveru zůstane, dokud nezapneš "
                                + "Komunitní ceny a nesmažeš ji znovu"
                        : "se smaže z tohoto telefonu";
    }

    private void confirmDeleteMyReport(CommunityLogic.MyReport r) {
        if (myReportsBusy) return;
        String station = r.stationName == null
                || r.stationName.isEmpty()
                ? "Stanice" : r.stationName;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Smazat hlášení ceny?")
                .setMessage(station + "\n" + fuelLabel(r.fuel) + " "
                        + CommunityLogic.formatVerifiedPrice(
                                r.price, r.currency)
                        + " " + myReportWhere(r)
                        + ". Tuto akci nelze vrátit.")
                .setPositiveButton("Smazat",
                        (d, w) -> deleteMyReports(
                                java.util.Collections.singletonList(r),
                                "Hlášení ceny smazáno."))
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    private void confirmDeleteMyReportGroup(
            CommunityLogic.MyReportGroup g) {
        if (myReportsBusy) return;
        String station = g.stationName == null
                || g.stationName.isEmpty()
                ? "Stanice" : g.stationName;
        boolean anyServer = false;
        for (CommunityLogic.MyReport r : g.reports) {
            if (r.id > 0) anyServer = true;
        }
        String where = anyServer && setCommunity
                ? "smažou ze serveru i z tohoto telefonu"
                : anyServer
                        ? "smažou z tohoto telefonu; kopie na "
                                + "serveru zůstanou, dokud nezapneš "
                                + "Komunitní ceny"
                        : "smažou z tohoto telefonu";
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Smazat všechna hlášení z pumpy?")
                .setMessage(station + "\nVšechna tvoje hlášení "
                        + "cen z této pumpy (" + g.reports.size()
                        + ") se " + where
                        + ". Tuto akci nelze vrátit.")
                .setPositiveButton("Smazat všechna",
                        (d, w) -> deleteMyReports(
                                new ArrayList<>(g.reports),
                                "Všechna hlášení z pumpy smazána."))
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    /** Smaže jedno nebo všechna hlášení stanice: serverová
     *  postupně přes API, místní data hned po úspěchu každého.
     *  Při chybě sítě zůstanou nesmazaná hlášení v seznamu. */
    private void deleteMyReports(
            List<CommunityLogic.MyReport> reports,
            String doneMessage) {
        List<CommunityLogic.MyReport> server = new ArrayList<>();
        boolean serverCopyLeft = false;
        for (CommunityLogic.MyReport r : reports) {
            if (r.id > 0 && setCommunity) {
                server.add(r);
            } else {
                if (r.id > 0) serverCopyLeft = true;
                removeOwnReportData(r.stationId, r.fuel, r.id,
                        r.localRecordTs, r.queueKey);
            }
        }
        if (server.isEmpty()) {
            refreshList();
            loadMyReports(serverCopyLeft
                    ? "Hlášení smazáno z telefonu. Kopie na serveru "
                            + "zůstává, dokud nezapneš Komunitní ceny."
                    : doneMessage);
            return;
        }
        setMyReportsBusy(true);
        setMyReportsStatus("Mažu hlášení…", false);
        new Thread(() -> {
            String token = communityToken(false);
            int deleted = 0;
            int failedCode = 0;
            String failedError = "";
            for (CommunityLogic.MyReport r : server) {
                Object[] res = token.isEmpty()
                        ? new Object[]{0, new JSONObject()}
                        : httpJson("POST", "/v1/reports/" + r.id
                                + "/delete", new JSONObject(), token);
                int code = (Integer) res[0];
                JSONObject resp = (JSONObject) res[1];
                if (code == 200 || code == 404) {
                    deleted++;
                    handler.post(() -> removeOwnReportData(
                            r.stationId, r.fuel, r.id,
                            r.localRecordTs, r.queueKey));
                } else {
                    failedCode = code;
                    failedError = resp.optString("error");
                    break;
                }
            }
            final int deletedFinal = deleted;
            final int failedFinal = failedCode;
            final String errorFinal = failedError;
            handler.post(() -> {
                if (!myReportsOpen) {
                    myReportsBusy = false;
                    return;
                }
                setMyReportsBusy(false);
                refreshList();
                if (failedFinal == 0 && deletedFinal == server.size()) {
                    loadMyReports(doneMessage);
                } else {
                    loadMyReports((deletedFinal > 0
                            ? "Smazáno " + deletedFinal + " hlášení. "
                            : "")
                            + (failedFinal == 0
                                    ? "Zbytek se nepodařilo odeslat "
                                            + "(síť), hlášení zůstávají."
                                    : CommunityLogic.czechError(
                                            errorFinal, 0)
                                            + ". Zbytek hlášení zůstává."));
                }
            });
        }).start();
    }

    // --------------------------------- správa hlášení (v0.10.17)
    // Administrace nahlášeného obsahu v aplikaci místo webového
    // /admin: GET /admin/api/reports?status=open a
    // POST /admin/api/reports/{id}/action s hlavičkou
    // X-Admin-Token (server 0.4.0). Token zadává Marek, ukládá se
    // jen do soukromých preferencí "admin" v tomto telefonu
    // (soubor sharedpref/admin.xml je vyloučený ze zálohy
    // i přenosu, viz res/xml/backup_rules.xml a
    // data_extraction_rules.xml), posílá se jen na komunitní
    // server a nikdy se neloguje ani nevypisuje do hlášení.

    private SharedPreferences adminPrefs() {
        return getSharedPreferences("admin", MODE_PRIVATE);
    }

    private boolean adminTokenSaved() {
        String token = adminPrefs().getString("token", "");
        return token != null && !token.isEmpty();
    }

    /** Správa hlášení je skrytá, dokud ji správce neodemkne
     *  10 klepnutími na verzi v O aplikaci a datech (v0.10.19).
     *  Odemčení platí natrvalo, i po odstranění tokenu. Uložený
     *  token sám o sobě neodemyká (oprava Marka 15. 12. 2026,
     *  aby šlo odemčení otestovat); token zůstává uložený
     *  a po odemčení správa funguje jako dřív. */
    private boolean adminUnlocked() {
        return adminPrefs().getBoolean("unlocked", false);
    }

    /** Obrazovka správy hlášení: jako Nastavení celoobrazovková,
     *  obsah roluje a tlačítko načtení je pevně dole, aby šlo
     *  seznam obnovit i při velkém písmu bez rolování zpět. */
    private void showAdminReports() {
        adminOpen = true;
        adminTokenVisible = false;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(topBar("Správa hlášení", 20,
                v -> closeAdminReports(), null));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(32));
        box.setLayoutParams(new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setClipToPadding(false);
        scroll.addView(box);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(scroll);

        TextView intro = text(
                "Otevřená hlášení obsahu z komunity. Token "
                        + "administrace se ukládá jen v tomto "
                        + "telefonu (není v záloze aplikace) "
                        + "a posílá se jen na komunitní server.",
                14, C_GREY, false);
        box.addView(intro);

        // Zadání tokenu se ukazuje jen bez uloženého tokenu;
        // po uložení zůstane jen Odstranit token (Marek
        // 15. 12. 2026).
        adminTokenEntryBox = new LinearLayout(this);
        adminTokenEntryBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(adminTokenEntryBox);
        TextView tokenLabel = text("Token administrace", 15, C_TEXT, true);
        tokenLabel.setPadding(0, dp(16), 0, 0);
        adminTokenEntryBox.addView(tokenLabel);
        adminTokenField = darkField("ADMIN_TOKEN z Cloudflare", false);
        adminTokenField.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        adminTokenField.setImportantForAutofill(
                View.IMPORTANT_FOR_AUTOFILL_NO);
        adminTokenField.setText("");
        adminTokenEntryBox.addView(adminTokenField);

        final Button showHide = actionButton("Zobrazit token", C_FIELD);
        showHide.setOnClickListener(v -> {
            adminTokenVisible = !adminTokenVisible;
            int pos = adminTokenField.getSelectionStart();
            adminTokenField.setInputType(InputType.TYPE_CLASS_TEXT
                    | (adminTokenVisible
                            ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                            : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            if (pos >= 0) {
                adminTokenField.setSelection(Math.min(pos,
                        adminTokenField.getText().length()));
            }
            showHide.setText(adminTokenVisible
                    ? "Skrýt token" : "Zobrazit token");
        });
        adminTokenEntryBox.addView(showHide);

        Button saveToken = actionButton("Uložit token", 0xFF2E7D32);
        saveToken.setOnClickListener(v -> saveAdminToken());
        adminTokenEntryBox.addView(saveToken);

        adminRemoveTokenButton = actionButton("Odstranit token", 0xFFC62828);
        adminRemoveTokenButton.setOnClickListener(
                v -> confirmRemoveAdminToken());
        box.addView(adminRemoveTokenButton);
        updateAdminTokenUi();

        adminStatusView = text("", 15, C_GREY, false);
        adminStatusView.setPadding(0, dp(16), 0, 0);
        box.addView(adminStatusView);

        adminListBox = new LinearLayout(this);
        adminListBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(adminListBox);

        // Pevné tlačítko dole: načtení/obnovení seznamu je vždy
        // po ruce, i když je seznam hlášení dlouhý.
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(C_HEADER);
        bottom.setPadding(dp(16), dp(4), dp(16), dp(12));
        adminLoadButton = actionButton(
                "Načíst otevřená hlášení", 0xFF3949AB);
        adminLoadButton.setOnClickListener(
                v -> loadAdminReports(null, false));
        bottom.addView(adminLoadButton);
        root.addView(bottom);

        setContentView(root);
        if (adminTokenSaved()) {
            loadAdminReports(null, false);
        } else {
            setAdminStatus("Zadej token administrace a načti "
                    + "otevřená hlášení tlačítkem dole.", false);
        }
    }

    private void closeAdminReports() {
        adminOpen = false;
        adminTokenField = null;
        adminTokenEntryBox = null;
        adminRemoveTokenButton = null;
        adminStatusView = null;
        adminListBox = null;
        adminLoadButton = null;
        showSettings();
    }

    private void setAdminStatus(String message, boolean error) {
        if (adminStatusView == null) return;
        adminStatusView.setText(message);
        adminStatusView.setTextColor(error ? C_RED : C_GREY);
    }

    private void setAdminBusy(boolean busy) {
        adminBusy = busy;
        if (adminLoadButton != null) {
            adminLoadButton.setEnabled(!busy);
            adminLoadButton.setText(busy
                    ? "Načítám…" : "Obnovit otevřená hlášení");
        }
    }

    private String adminFieldToken() {
        String saved = adminPrefs().getString("token", "");
        if (saved != null && !saved.trim().isEmpty()) {
            return saved.trim();
        }
        if (adminTokenField == null) return "";
        return adminTokenField.getText().toString().trim();
    }

    /** Po uložení tokenu se pole ani tlačítka Zobrazit/Uložit
     *  neukazují, zůstane jen Odstranit token. Po odstranění
     *  se zadání tokenu ukáže znovu. */
    private void updateAdminTokenUi() {
        boolean saved = adminTokenSaved();
        if (adminTokenEntryBox != null) {
            adminTokenEntryBox.setVisibility(
                    saved ? View.GONE : View.VISIBLE);
        }
        if (adminRemoveTokenButton != null) {
            adminRemoveTokenButton.setVisibility(
                    saved ? View.VISIBLE : View.GONE);
        }
    }

    /** Ověří zadaný token a uloží ho jen do tohoto telefonu.
     *  Vrací token, nebo prázdný řetězec po ukázání chyby. */
    private String validatedAdminToken() {
        String token = adminFieldToken();
        if (token.isEmpty()) {
            setAdminStatus("Nejdřív zadej token administrace.", true);
            return "";
        }
        if (!CommunityLogic.validAdminToken(token)) {
            setAdminStatus("Token je moc krátký – administrace "
                    + "vyžaduje aspoň "
                    + CommunityLogic.ADMIN_TOKEN_MIN_LENGTH
                    + " znaků. Zkontroluj, zda je celý.", true);
            return "";
        }
        adminPrefs().edit().putString("token", token).apply();
        if (adminTokenField != null) {
            adminTokenField.setText("");
        }
        adminTokenVisible = false;
        updateAdminTokenUi();
        return token;
    }

    private void saveAdminToken() {
        if (!validatedAdminToken().isEmpty()) {
            if (adminTokenField != null) {
                adminTokenField.setText("");
            }
            adminTokenVisible = false;
            updateAdminTokenUi();
            setAdminStatus("Token uložen jen v tomto telefonu.", false);
        }
    }

    private void confirmRemoveAdminToken() {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Odstranit token")
                .setMessage("Opravdu odstranit token administrace "
                        + "z tohoto telefonu? Pro další správu "
                        + "hlášení ho budeš muset zadat znovu.")
                .setPositiveButton("Odstranit", (d, w) -> {
                    adminPrefs().edit().remove("token").apply();
                    if (adminTokenField != null) {
                        adminTokenField.setText("");
                    }
                    if (adminListBox != null) {
                        adminListBox.removeAllViews();
                    }
                    adminTokenVisible = false;
                    updateAdminTokenUi();
                    setAdminStatus("Token odstraněn z tohoto "
                            + "telefonu.", false);
                })
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    /** HTTP požadavek administrace; vrací {kód, tělo}. Jen
     *  z pozadí. Token jde jen v hlavičce X-Admin-Token
     *  a nikam se neloguje. Adresu (starou, po přechodu
     *  subdomény novou) vybírá CommunityHttp; admin token
     *  na novou adresu jde až po ověření /v1/health. */
    private Object[] httpAdmin(String method, String path,
                               JSONObject body, String token) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Admin-Token", token);
        CommunityHttp.Result res = CommunityHttp.request(this,
                method, path, body == null ? null : body.toString(),
                headers, "CenyUPumpy Android");
        JSONObject json;
        try {
            json = res.body.isEmpty() ? new JSONObject()
                    : new JSONObject(res.body);
        } catch (JSONException e) {
            json = new JSONObject();
        }
        return new Object[]{res.code, json};
    }

    /** Načte otevřená hlášení. overrideMessage (po akci nebo
     *  chybě akce) zůstane vidět nad obnoveným seznamem. */
    private void loadAdminReports(String overrideMessage,
                                  boolean overrideError) {
        if (adminBusy) return;
        String token = validatedAdminToken();
        if (token.isEmpty()) return;
        setAdminBusy(true);
        setAdminStatus("Načítám otevřená hlášení…", false);
        new Thread(() -> {
            Object[] res = httpAdmin("GET",
                    "/admin/api/reports?status=open", null, token);
            int code = (Integer) res[0];
            JSONObject resp = (JSONObject) res[1];
            handler.post(() -> {
                if (!adminOpen) {
                    adminBusy = false;
                    return;
                }
                setAdminBusy(false);
                if (code == 200) {
                    JSONArray reports = resp.optJSONArray("reports");
                    if (reports == null) {
                        setAdminStatus("Server vrátil nečekanou "
                                + "odpověď. Zkus to znovu.", true);
                        return;
                    }
                    renderAdminReports(reports);
                    String count = reports.length() == 0
                            ? "Žádná otevřená hlášení."
                            : "Otevřených hlášení: "
                                    + reports.length();
                    setAdminStatus(overrideMessage == null
                            ? count
                            : overrideMessage + "\n" + count,
                            overrideError);
                } else {
                    // Při chybě obnovení starý seznam necháváme;
                    // chyba je vidět nad ním.
                    setAdminStatus(CommunityLogic.adminErrorCzech(
                            code, resp.optString("error")), true);
                }
            });
        }).start();
    }

    private void renderAdminReports(JSONArray reports) {
        if (adminListBox == null) return;
        adminListBox.removeAllViews();
        for (int i = 0; i < reports.length(); i++) {
            JSONObject report = reports.optJSONObject(i);
            if (report != null) {
                adminListBox.addView(adminReportCard(report));
            }
        }
    }

    private View adminReportCard(JSONObject report) {
        long id = report.optLong("id");
        String stationId = report.optString("station_id");
        String stationName = report.optString("station_name");
        if (stationName.isEmpty()) stationName = stationId;
        String targetType = report.optString("target_type");
        String targetId = report.isNull("target_id")
                ? null : report.optString("target_id");
        JSONObject snapshot = report.optJSONObject("snapshot");
        JSONObject target = snapshot == null
                ? null : snapshot.optJSONObject("target");
        boolean communityStation = snapshot != null
                && !snapshot.isNull("community");
        boolean hasEditSnapshot = snapshot != null
                && (!snapshot.isNull("current_edit")
                        || (target != null && !target.isNull("edit")));
        boolean authorKnown = !report.isNull("author_device_id");

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(14));
        card.setBackground(rounded(C_HEADER, 12));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = dp(12);
        card.setLayoutParams(cardLp);

        card.addView(text("#" + id + " – " + stationName,
                17, C_TEXT, true));
        TextView meta = text(
                "Důvod: " + CommunityLogic.adminReasonLabel(
                        report.optString("reason"))
                        + "\nCíl: " + CommunityLogic.adminTargetLabel(
                                targetType)
                        + (targetId == null || targetId.isEmpty()
                                ? "" : " (" + targetId + ")")
                        + "\nNahlášeno: " + adminFormatEpoch(
                                report.optLong("created_at"))
                        + "\nStanice: " + stationId
                        + (report.optString("station_address").isEmpty()
                                ? ""
                                : " · " + report.optString(
                                        "station_address"))
                        + "\nNahlašující zařízení: "
                        + (report.isNull("reporter_device_id")
                                ? "neznámé"
                                : String.valueOf(report.optLong(
                                        "reporter_device_id")))
                        + "\nAutor obsahu: "
                        + (authorKnown
                                ? String.valueOf(report.optLong(
                                        "author_device_id"))
                                : "neznámý"),
                14, C_GREY, false);
        meta.setPadding(0, dp(6), 0, 0);
        card.addView(meta);

        String note = report.isNull("note")
                ? "" : report.optString("note");
        if (!note.isEmpty()) {
            TextView noteView = text("Poznámka: " + note,
                    15, C_TEXT, false);
            noteView.setPadding(0, dp(8), 0, 0);
            card.addView(noteView);
        }

        TextView snapshotView = text(adminSnapshotSummary(snapshot),
                14, C_TEXT, false);
        snapshotView.setPadding(dp(10), dp(8), dp(10), dp(8));
        snapshotView.setBackground(rounded(C_FIELD, 8));
        LinearLayout.LayoutParams snapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        snapLp.topMargin = dp(10);
        snapshotView.setLayoutParams(snapLp);
        card.addView(snapshotView);

        // Akce pod sebou přes celou šířku: při velkém písmu se
        // popisky neořežou a tlačítka se dobře trefují.
        String[] actions = CommunityLogic.adminActionsFor(
                targetType, targetId, communityStation,
                hasEditSnapshot, authorKnown);
        final String stationNameF = stationName;
        for (String action : actions) {
            int bg = "dismiss".equals(action) ? C_FIELD
                    : "block_device".equals(action)
                            ? 0xFFAD1457 : 0xFFC62828;
            Button b = actionButton(
                    CommunityLogic.adminActionLabel(action), bg);
            final String actionF = action;
            b.setOnClickListener(v -> confirmAdminAction(
                    id, actionF, stationNameF));
            card.addView(b);
        }
        return card;
    }

    private void confirmAdminAction(long reportId, String action,
                                    String stationName) {
        if (adminBusy) return;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(CommunityLogic.adminActionLabel(action))
                .setMessage(CommunityLogic.adminActionConfirm(action)
                        + "\n\nHlášení č. " + reportId + " – "
                        + stationName)
                .setPositiveButton(
                        CommunityLogic.adminActionLabel(action),
                        (d, w) -> performAdminAction(reportId, action))
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    private void performAdminAction(long reportId, String action) {
        if (adminBusy) return;
        if (!CommunityLogic.validAdminAction(action)) return;
        String token = validatedAdminToken();
        if (token.isEmpty()) return;
        setAdminBusy(true);
        setAdminStatus("Provádím akci…", false);
        new Thread(() -> {
            JSONObject body = new JSONObject();
            try {
                body.put("action", action);
            } catch (JSONException ignored) {
            }
            Object[] res = httpAdmin("POST",
                    "/admin/api/reports/" + reportId + "/action",
                    body, token);
            int code = (Integer) res[0];
            JSONObject resp = (JSONObject) res[1];
            handler.post(() -> {
                if (!adminOpen) {
                    adminBusy = false;
                    return;
                }
                setAdminBusy(false);
                if (code == 200) {
                    // Seznam se obnoví ze serveru, ať je vidět
                    // skutečný stav po akci.
                    loadAdminReports(
                            CommunityLogic.adminActionDone(action),
                            false);
                } else {
                    String error = resp.optString("error");
                    String message = CommunityLogic.adminErrorCzech(
                            code, error);
                    if ("already_resolved".equals(error)
                            || "target_not_found".equals(error)
                            || "unknown_content_report".equals(error)) {
                        loadAdminReports(message, true);
                    } else {
                        setAdminStatus(message, true);
                    }
                }
            });
        }).start();
    }

    private static String adminFormatEpoch(long epochSec) {
        if (epochSec <= 0) return "neznámý čas";
        return new SimpleDateFormat("d. M. yyyy H:mm", CS)
                .format(new Date(epochSec * 1000L));
    }

    private static String adminJsonString(JSONObject obj, String key) {
        if (obj == null || obj.isNull(key)) return "";
        return obj.optString(key);
    }

    /** Čitelný souhrn snímku nahlášeného obsahu (snapshot
     *  ze serveru): zobrazené údaje stanice, komunitní původ,
     *  nahlášená cena/úprava a aktuální úprava. */
    private String adminSnapshotSummary(JSONObject snapshot) {
        if (snapshot == null) {
            return "Snímek nahlášeného obsahu není k dispozici.";
        }
        StringBuilder sb = new StringBuilder();
        JSONObject effective = snapshot.optJSONObject("effective");
        JSONObject station = snapshot.optJSONObject("station");
        String effName = adminJsonString(effective, "name");
        String effBrand = adminJsonString(effective, "brand");
        String effAddress = adminJsonString(effective, "address");
        if (!effName.isEmpty()) {
            sb.append("Zobrazený název: ").append(effName);
        }
        if (!effBrand.isEmpty()) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("Zobrazená značka: ").append(effBrand);
        }
        if (!effAddress.isEmpty()) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("Zobrazená adresa: ").append(effAddress);
        }
        String origName = adminJsonString(station, "name");
        String origAddress = adminJsonString(station, "address");
        if ((!origName.isEmpty() && !origName.equals(effName))
                || (!origAddress.isEmpty()
                        && !origAddress.equals(effAddress))) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("Původní v databázi: ").append(origName);
            if (!origAddress.isEmpty()) {
                sb.append(" · ").append(origAddress);
            }
        }
        JSONObject community = snapshot.optJSONObject("community");
        if (sb.length() > 0) sb.append('\n');
        if (community != null) {
            sb.append("Komunitní stanice: ano (založena ")
                    .append(adminFormatEpoch(
                            community.optLong("created_at")))
                    .append(", zařízení ")
                    .append(community.optLong("creator_device_id"))
                    .append(')');
        } else {
            sb.append("Komunitní stanice: ne");
        }

        JSONObject target = snapshot.optJSONObject("target");
        JSONObject targetPrice = target == null
                ? null : target.optJSONObject("price");
        JSONArray targetPrices = target == null
                ? null : target.optJSONArray("prices");
        JSONObject targetEdit = target == null
                ? null : target.optJSONObject("edit");
        if (targetPrice != null) {
            sb.append("\nNahlášená cena: ")
                    .append(adminSnapshotPriceLine(targetPrice));
        } else if (targetPrices != null && targetPrices.length() > 0) {
            sb.append("\nPoslední ceny stanice při nahlášení:");
            for (int i = 0; i < targetPrices.length(); i++) {
                JSONObject p = targetPrices.optJSONObject(i);
                if (p != null) {
                    sb.append("\n• ").append(adminSnapshotPriceLine(p));
                }
            }
        }
        if (targetEdit != null) {
            sb.append("\nNahlášená úprava: ")
                    .append(adminEditSummary(targetEdit));
        } else {
            JSONObject currentEdit =
                    snapshot.optJSONObject("current_edit");
            if (currentEdit != null) {
                sb.append("\nAktuální úprava: ")
                        .append(adminEditSummary(currentEdit));
            }
        }
        return sb.toString();
    }

    private String adminSnapshotPriceLine(JSONObject price) {
        String currency = price.optString("currency", "CZK");
        String unit = "EUR".equals(currency) ? " €" : " Kč";
        StringBuilder sb = new StringBuilder();
        sb.append(fuelLabel(price.optString("fuel"))).append(' ')
                .append(PriceParser.formatPrice(
                        price.optDouble("price")))
                .append(unit)
                .append(" · ").append(adminFormatEpoch(
                        price.optLong("reported_at")))
                .append(" · zařízení ")
                .append(price.optLong("device_id"))
                .append(" · potvrzení ")
                .append(price.optInt("confirms"))
                .append(", nahlášení ")
                .append(price.optInt("flags"));
        if (price.optBoolean("hidden")) sb.append(" · skrytá");
        if (!price.optBoolean("verified", true)) {
            sb.append(" · neověřená");
        }
        return sb.toString();
    }

    private String adminEditSummary(JSONObject edit) {
        StringBuilder sb = new StringBuilder();
        sb.append("č. ").append(edit.optLong("edit_id"))
                .append(", ").append(adminFormatEpoch(
                        edit.optLong("edited_at")))
                .append(", zařízení ")
                .append(edit.optLong("device_id"));
        JSONObject fields = edit.optJSONObject("fields");
        if (fields != null && fields.length() > 0) {
            sb.append('\n').append(adminEditFieldsText(fields));
        }
        return sb.toString();
    }

    private String adminEditFieldsText(JSONObject fields) {
        List<String> keys = new ArrayList<>();
        java.util.Iterator<String> it = fields.keys();
        while (it.hasNext()) keys.add(it.next());
        Collections.sort(keys);
        StringBuilder sb = new StringBuilder();
        for (String key : keys) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("• ").append(adminFieldLabel(key)).append(": ")
                    .append(adminFieldValue(key, fields.opt(key)));
        }
        return sb.toString();
    }

    private static String adminFieldLabel(String key) {
        switch (key) {
            case "name": return "Název";
            case "brand": return "Značka";
            case "address": return "Adresa";
            case "opening_hours": return "Otevírací doba";
            case "fuels": return "Paliva";
            case "services": return "Služby";
            case "lat": return "Zeměpisná šířka";
            case "lon": return "Zeměpisná délka";
            case "phone": return "Telefon";
            case "website": return "Web";
            default: return key;
        }
    }

    private String adminFieldValue(String key, Object value) {
        String out;
        if (value == null || value == JSONObject.NULL) {
            out = "(prázdné)";
        } else if (value instanceof JSONArray) {
            JSONArray arr = (JSONArray) value;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                if (sb.length() > 0) sb.append(", ");
                String item = arr.optString(i);
                sb.append("fuels".equals(key)
                        ? fuelLabel(item) : item);
            }
            out = sb.length() == 0 ? "(žádné)" : sb.toString();
        } else if (value instanceof Boolean) {
            out = (Boolean) value ? "ano" : "ne";
        } else {
            out = String.valueOf(value);
        }
        if (out.length() > 1000) {
            out = out.substring(0, 1000) + "…";
        }
        return out;
    }


    /** Souhrn filtru provozovatelů do řádku Nastavení. */
    private String operatorsSummary() {
        if (setOperators.isEmpty()) return "Všechny";
        if (setOperators.size() <= 2) {
            return String.join(", ", setOperators);
        }
        int n = setOperators.size();
        return n + (n <= 4 ? " provozovatelé" : " provozovatelů");
    }

    private void saveOperators() {
        // Starý klíč "operator" drž v souladu pro případný návrat
        // ke starší verzi: jeden vybraný provozovatel, jinak prázdné.
        settingsEditor()
                .putString("operators", String.join("\n", setOperators))
                .putString("operator", setOperators.size() == 1
                        ? setOperators.iterator().next() : "")
                .apply();
    }

    private String rowServicesSummary() {
        if (setRowServices.isEmpty()) return "Žádné";
        if (setRowServices.size() >= SERVICES.length) return "Všechny služby";
        StringBuilder sb = new StringBuilder();
        for (String code : setRowServiceOrder) {
            if (setRowServices.contains(code)) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(serviceDef(code)[2]);
            }
        }
        return sb.toString();
    }

    private void saveRowServices() {
        StringBuilder sb = new StringBuilder();
        for (String code : setRowServiceOrder) {
            if (setRowServices.contains(code)) {
                if (sb.length() > 0) sb.append(",");
                sb.append(code);
            }
        }
        StringBuilder order = new StringBuilder();
        for (String code : setRowServiceOrder) {
            if (order.length() > 0) order.append(",");
            order.append(code);
        }
        settingsEditor().putString("rowServices", sb.toString())
                .putString("rowServiceOrder", order.toString()).apply();
        refreshList();
    }

    /** Malá pilulka s piktogramem služby jako v řádku seznamu. */
    private ImageView serviceBadgeView(String[] def) {
        ImageView badge = new ImageView(this);
        badge.setImageBitmap(serviceIconBitmap(def, true, 30, 21, true));
        badge.setLayoutParams(new LinearLayout.LayoutParams(dp(30), dp(21)));
        badge.setContentDescription(def[2]);
        return badge;
    }

    /**
     * Výběr a pořadí služeb pro ikony pod názvem v seznamu (ne detail
     * stanice). Marek 13. 12. 2026: bez předvoleb „Vše“ a
     * „WC + kompresor + AdBlue“, místo nich tlačítko Náhled a položky
     * jdou šipkami přeskládat do pořadí, v jakém se budou zobrazovat.
     */
    private void rowServicesDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(8));
        box.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        box.addView(text("Zobrazované služby", 18, C_TEXT, true));
        TextView note = text("Jen ikony pod názvem stanice v seznamu. "
                + "Šipkami ▲▼ určíš pořadí, v jakém se ikony ukážou. "
                + "V detailu stanice zůstávají všechny služby a tam se "
                + "klepnutím na ikonu služba přidává nebo odebírá.",
                13, C_DIM, false);
        note.setPadding(0, dp(4), 0, dp(8));
        box.addView(note);

        // Náhled řádku seznamu s aktuálním výběrem a pořadím
        final LinearLayout previewBox = new LinearLayout(this);
        previewBox.setOrientation(LinearLayout.VERTICAL);
        previewBox.setVisibility(View.GONE);
        box.addView(previewBox);
        final Runnable[] refreshPreview = new Runnable[1];
        refreshPreview[0] = () -> {
            previewBox.removeAllViews();
            if (previewBox.getVisibility() != View.VISIBLE) return;
            previewBox.addView(text("Náhled řádku v seznamu:",
                    13, C_GREY, false));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(rounded(C_HEADER, 10));
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            TextView brand = text("ORLEN", 11, 0xFFFFFFFF, true);
            brand.setGravity(Gravity.CENTER);
            GradientDrawable bbg = new GradientDrawable();
            bbg.setColor(0xFFD71920);
            bbg.setCornerRadius(dp(8));
            brand.setBackground(bbg);
            brand.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(58), dp(46)));
            row.addView(brand);
            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            mlp.leftMargin = dp(8);
            mid.setLayoutParams(mlp);
            mid.addView(text("Ukázková stanice", 15, C_TEXT, true));
            mid.addView(text("Hlavní 1", 12.5f, C_GREY, false));
            LinearLayout distRow = new LinearLayout(this);
            distRow.setOrientation(LinearLayout.HORIZONTAL);
            distRow.setGravity(Gravity.CENTER_VERTICAL);
            distRow.addView(text("1,2 km", 12.5f, C_TEXT, false));
            // Ikony ve zvoleném pořadí, strop podle šířky jako v seznamu
            float scaled = getResources().getDisplayMetrics().scaledDensity;
            android.graphics.Paint measure = new android.graphics.Paint();
            measure.setTextSize(9.5f * scaled);
            measure.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            float availPx = getResources().getDisplayMetrics().widthPixels
                    - dp(8 + 58 + 8 + 6 + 112 + 8) - dp(52);
            float usedPx = 0;
            int shown = 0;
            for (String code : setRowServiceOrder) {
                if (!setRowServices.contains(code)) continue;
                if (shown >= 6) break;
                String[] def = serviceDef(code);
                float w = dp(34);
                if (shown > 0 && usedPx + w > availPx) break;
                usedPx += w;
                shown++;
                ImageView fb = serviceBadgeView(def);
                LinearLayout.LayoutParams flp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                flp.leftMargin = dp(4);
                fb.setLayoutParams(flp);
                distRow.addView(fb);
            }
            if (shown == 0) {
                TextView none = text("  (žádné ikony)", 12, C_DIM, false);
                distRow.addView(none);
            }
            mid.addView(distRow);
            row.addView(mid);
            LinearLayout priceCol = new LinearLayout(this);
            priceCol.setOrientation(LinearLayout.VERTICAL);
            priceCol.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(112), ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView price = text("--.--", 21, C_DIM, true);
            price.setGravity(Gravity.END);
            priceCol.addView(price);
            TextView pl = text("NATURAL 95", 9.5f, C_GREY, false);
            pl.setGravity(Gravity.END);
            priceCol.addView(pl);
            TextView st = text("Otevřeno 24 h", 10, C_GREEN, true);
            st.setGravity(Gravity.END);
            priceCol.addView(st);
            row.addView(priceCol);
            previewBox.addView(row);
        };

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button previewBtn = new Button(this);
        previewBtn.setText("Náhled");
        previewBtn.setAllCaps(false);
        previewBtn.setTextColor(C_TEXT);
        previewBtn.setBackground(rounded(C_TOP, 8));
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pblp.rightMargin = dp(6);
        previewBtn.setLayoutParams(pblp);
        previewBtn.setOnClickListener(v -> {
            boolean show = previewBox.getVisibility() != View.VISIBLE;
            previewBox.setVisibility(show ? View.VISIBLE : View.GONE);
            previewBtn.setText(show ? "Skrýt náhled" : "Náhled");
            refreshPreview[0].run();
        });
        buttons.addView(previewBtn);
        Button noneBtn = new Button(this);
        noneBtn.setText("Žádné");
        noneBtn.setAllCaps(false);
        noneBtn.setTextColor(C_TEXT);
        noneBtn.setBackground(rounded(C_FIELD, 8));
        noneBtn.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        buttons.addView(noneBtn);
        box.addView(buttons);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        // Spodní odsazení: poslední služba (Dobíjení EV) musí jít
        // odrolovat celá nad tlačítko Hotovo i při velkém písmu.
        list.setPadding(0, 0, 0, dp(28));
        final Runnable[] rebuildList = new Runnable[1];
        rebuildList[0] = () -> {
            list.removeAllViews();
            for (int i = 0; i < setRowServiceOrder.size(); i++) {
                final int index = i;
                final String code = setRowServiceOrder.get(i);
                String[] def = serviceDef(code);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(4), dp(6), dp(4), dp(6));
                row.addView(serviceBadgeView(def));
                TextView label = text(def[2], 16, C_TEXT, false);
                label.setPadding(dp(12), 0, 0, 0);
                label.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(label);
                // Šipky pro přeskládání pořadí zobrazení
                TextView up = text("▲", 18,
                        index == 0 ? C_DIM : C_ORANGE, true);
                up.setPadding(dp(10), dp(6), dp(6), dp(6));
                up.setContentDescription(def[2] + " posunout nahoru");
                up.setOnClickListener(v -> {
                    if (index <= 0) return;
                    Collections.swap(setRowServiceOrder, index, index - 1);
                    saveRowServices();
                    rebuildList[0].run();
                    refreshPreview[0].run();
                });
                row.addView(up);
                TextView down = text("▼", 18,
                        index == setRowServiceOrder.size() - 1
                                ? C_DIM : C_ORANGE, true);
                down.setPadding(dp(6), dp(6), dp(10), dp(6));
                down.setContentDescription(def[2] + " posunout dolů");
                down.setOnClickListener(v -> {
                    if (index >= setRowServiceOrder.size() - 1) return;
                    Collections.swap(setRowServiceOrder, index, index + 1);
                    saveRowServices();
                    rebuildList[0].run();
                    refreshPreview[0].run();
                });
                row.addView(down);
                CheckBox cb = new CheckBox(this);
                cb.setChecked(setRowServices.contains(code));
                cb.setButtonTintList(ColorStateList.valueOf(0xFFFF5722));
                cb.setContentDescription(def[2]);
                cb.setOnCheckedChangeListener((b, checked) -> {
                    if (checked) {
                        setRowServices.add(code);
                    } else {
                        setRowServices.remove(code);
                    }
                    saveRowServices();
                    refreshPreview[0].run();
                });
                row.addView(cb);
                list.addView(row);
                View divider = new View(this);
                divider.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1));
                divider.setBackgroundColor(C_DIVIDER);
                list.addView(divider);
            }
        };
        noneBtn.setOnClickListener(v -> {
            setRowServices.clear();
            saveRowServices();
            rebuildList[0].run();
            refreshPreview[0].run();
        });
        rebuildList[0].run();
        scroll.addView(list);
        // Seznam dostane všechnu zbylou výšku dialogu (ne pevných
        // 420 dp): při velkém písmu se jinak poslední řádek ořízl
        // u tlačítka Hotovo a nešel odrolovat (v0.10.2).
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        box.addView(scroll);

        AlertDialog dialog = new AlertDialog.Builder(this).setView(box)
                .setPositiveButton("Hotovo", null).create();
        dialog.setOnDismissListener(d -> afterSettingChange());
        dialog.show();
        styleDialog(dialog);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    (int) (getResources().getDisplayMetrics()
                            .heightPixels * 0.92));
        }
    }

    private void afterSettingChange() {
        buildSettingsRows();
        refreshList();
    }

    private int fuelIndex(String fuelKey) {
        return Fuels.indexOf(fuelKey);
    }

    private TextView settingsSection(String title) {
        TextView tv = text(title, 15, C_SECTION, true);
        tv.setPadding(dp(16), dp(20), dp(16), dp(6));
        return tv;
    }

    private View settingRow(String title, String value, boolean enabled,
                            View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        String[] icon = menuIcon(title);
        TextView iconView = circleIcon(icon[0], enabled ? icon[1] : "#424242", 44);
        row.addView(iconView);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(title, 17, enabled ? C_TEXT : C_DIM, false);
        texts.addView(t);
        TextView v = text(value, 14, enabled ? C_GREY : C_DIM, false);
        texts.addView(v);
        row.addView(texts);
        if (enabled && click != null) row.setOnClickListener(click);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(row);
        View divider = new View(this);
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        divider.setBackgroundColor(C_DIVIDER);
        wrap.addView(divider);
        return wrap;
    }

    private interface CheckCallback {
        void onCheck(boolean checked);
    }

    /** Řádek s oranžovým zaškrtávátkem; callback null = zakázaný řádek. */
    private View settingCheckRow(String title, boolean checked, CheckCallback cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        String[] icon = menuIcon(title);
        row.addView(circleIcon(icon[0], cb != null ? icon[1] : "#424242", 44));
        TextView t = text(title, 17, cb != null ? C_TEXT : C_DIM, false);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(t);
        CheckBox box = new CheckBox(this);
        box.setChecked(checked);
        box.setEnabled(cb != null);
        box.setButtonTintList(ColorStateList.valueOf(
                cb != null ? 0xFFFF5722 : C_DIM));
        box.setContentDescription(title);
        if (cb != null) {
            box.setOnCheckedChangeListener((b, isChecked) -> cb.onCheck(isChecked));
            row.setOnClickListener(v -> box.setChecked(!box.isChecked()));
        }
        row.addView(box);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(row);
        View divider = new View(this);
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        divider.setBackgroundColor(C_DIVIDER);
        wrap.addView(divider);
        return wrap;
    }

    private TextView settingNote(String note) {
        TextView tv = text(note, 13, C_DIM, false);
        tv.setPadding(dp(16), dp(2), dp(16), dp(8));
        return tv;
    }

    /** Ikona volby ve výběrovém dialogu Nastavení: [symbol, barva]. */
    private static String[] optionIcon(String dialogTitle, String option) {
        // Paliva z katalogu mají vlastní ikony a barvy
        Fuels.Fuel fuel = Fuels.byName(option);
        if (fuel != null) return new String[]{fuel.shortLabel, fuel.bg};
        switch (option) {
            case "Vzdálenost": return new String[]{"◎", "#0277BD"};
            case "Cena": return new String[]{"Kč", "#2E7D32"};
            case "Název": return new String[]{"A", "#5E35B1"};
            case "Nejbližších 10": return new String[]{"10", "#0277BD"};
            case "Nejbližších 20": return new String[]{"20", "#0277BD"};
            case "Nejbližších 50": return new String[]{"50", "#0277BD"};
            case "Všechny ceny": return new String[]{"*", "#455A64"};
            case "Jen s cenou": return new String[]{"Kč", "#2E7D32"};
            case "Jen dnešní ceny": return new String[]{"◷", "#43A047"};
            case "Ceny do 7 dnů": return new String[]{"7", "#00897B"};
            case "Služby (WC, kompresor, AdBlue…)":
                return new String[]{"✦", "#1565C0"};
            case "Světlý": return new String[]{"☀", "#F9A825"};
            case "Tmavý": return new String[]{"☾", "#3949AB"};
            case "Podle systému": return new String[]{"◐", "#5E35B1"};
            case "Typy paliv": return new String[]{"95", "#2E9E4F"};
            case "Služby i paliva": return new String[]{"+", "#EF6C00"};
            case "Nic": return new String[]{"–", "#616161"};
            case "Zeptat se": return new String[]{"?", "#EF6C00"};
            case "Ostatní": return new String[]{"…", "#455A64"};
            case "Mapy.com": return new String[]{"M", "#2E7D32"};
            case "Google Maps": return new String[]{"G", "#C62828"};
            case "Waze": return new String[]{"W", "#0277BD"};
            case "1 km": return new String[]{"1", "#00897B"};
            case "2 km": return new String[]{"2", "#00897B"};
            case "5 km": return new String[]{"5", "#00897B"};
            case "Odznaky": return new String[]{"⌖", "#0277BD"};
            case "Odznaky + ceny": return new String[]{"Kč", "#2E7D32"};
            case "Při startu": return new String[]{"▶", "#00897B"};
            case "Ručně": return new String[]{"R", "#EF6C00"};
            default: return menuIcon(dialogTitle);
        }
    }

    private void choiceDialog(String title, String[] options, int current,
                              ChoiceCallback cb) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(8), dp(12), dp(8), dp(12));
        box.addView(text(title, 18, C_TEXT, true));
        // Dlouhé seznamy (katalog paliv) rolují, ať se vejdou na displej.
        ScrollView scroll = new ScrollView(this);
        LinearLayout optionsBox = new LinearLayout(this);
        optionsBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(optionsBox);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(dp(64) * options.length,
                        (int) (getResources().getDisplayMetrics()
                                .heightPixels * 0.72))));
        box.addView(scroll);
        AlertDialog dialog = new AlertDialog.Builder(this).setView(box).create();
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(8), dp(12), dp(8));
            String[] icon = optionIcon(title, options[i]);
            row.addView(circleIcon(icon[0], icon[1], 40));
            TextView label = text((i == current ? "●  " : "○  ") + options[i],
                    17, i == current ? C_ORANGE : C_TEXT, false);
            row.addView(label);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                cb.onChoice(idx);
            });
            optionsBox.addView(row);
        }
        dialog.show();
        styleDialog(dialog);
        // Posuň seznam na aktuálně vybranou volbu.
        final int cur = current;
        scroll.post(() -> scroll.scrollTo(0,
                Math.max(0, (cur - 2) * dp(64))));
    }

    /**
     * Filtr provozovatelů: vícenásobný výběr z katalogu se
     * zaškrtávátky, odznaky a počty stanic. "Všechny" nahoře –
     * zaškrtnutí zruší ostatní, zaškrtnutí provozovatele zruší
     * "Všechny". Platí pro Moje okolí, hledání a Trasu; Oblíbené
     * se zobrazují vždy. OK uloží, Zrušit zahodí.
     */
    private void operatorDialog() {
        if (!stationsLoaded) {
            toast("Databáze stanic se ještě načítá.");
            return;
        }
        Map<String, Integer> counts = operatorCounts();
        final Set<String> selected = new LinkedHashSet<>(setOperators);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.addView(text("Provozovatel", 18, C_TEXT, true));
        TextView note = text("Můžeš vybrat víc provozovatelů. Číslo "
                + "u názvu je počet stanic v databázi. Filtr platí "
                + "pro Moje okolí, hledání a Trasu; Oblíbené stanice "
                + "se zobrazují vždy.", 13, C_DIM, false);
        note.setPadding(0, dp(4), 0, dp(8));
        box.addView(note);
        final EditText search = darkField("Hledat provozovatele", false);
        box.addView(search);
        ScrollView scroll = new ScrollView(this);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));
        box.addView(scroll);

        final Map<String, CheckBox> boxes = new HashMap<>();
        final Map<String, View> rows = new HashMap<>();
        final CheckBox allBox = new CheckBox(this);
        final Runnable[] syncBoxes = new Runnable[1];
        syncBoxes[0] = () -> {
            allBox.setChecked(selected.isEmpty());
            for (String op : Operators.ALL) {
                boxes.get(op).setChecked(selected.contains(op));
            }
        };

        // Řádek "Všechny"
        LinearLayout allRow = new LinearLayout(this);
        allRow.setOrientation(LinearLayout.HORIZONTAL);
        allRow.setGravity(Gravity.CENTER_VERTICAL);
        allRow.setPadding(dp(8), dp(7), dp(8), dp(7));
        allRow.addView(circleIcon("*", "#455A64", 40));
        TextView allLabel = text("Všechny", 16, C_TEXT, true);
        allLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        allRow.addView(allLabel);
        allBox.setButtonTintList(ColorStateList.valueOf(0xFFFF5722));
        allBox.setContentDescription("Všechny");
        allRow.addView(allBox);
        allRow.setOnClickListener(v -> {
            selected.clear();
            syncBoxes[0].run();
        });
        list.addView(allRow);
        View allDivider = new View(this);
        allDivider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        allDivider.setBackgroundColor(C_DIVIDER);
        list.addView(allDivider);

        for (String op : Operators.ALL) {
            final String operator = op;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(7), dp(8), dp(7));
            row.addView(operatorBadgeView(operator));
            int count = counts.containsKey(operator) ? counts.get(operator) : 0;
            TextView label = text(operator + " (" + count + ")", 16,
                    count == 0 ? C_DIM : C_TEXT, false);
            label.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(label);
            final CheckBox cb = new CheckBox(this);
            cb.setButtonTintList(ColorStateList.valueOf(0xFFFF5722));
            cb.setContentDescription(operator);
            row.addView(cb);
            boxes.put(operator, cb);
            rows.put(operator, row);
            View.OnClickListener toggle = v -> {
                if (selected.contains(operator)) {
                    selected.remove(operator);
                } else {
                    selected.add(operator);
                }
                syncBoxes[0].run();
            };
            row.setOnClickListener(toggle);
            cb.setOnClickListener(toggle);
            list.addView(row);
        }
        syncBoxes[0].run();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a,
                    int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a,
                    int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                String q = normalize(e.toString());
                allRow.setVisibility(q.isEmpty() ? View.VISIBLE : View.GONE);
                for (String op : Operators.ALL) {
                    rows.get(op).setVisibility(q.isEmpty()
                            || normalize(op).contains(q)
                            ? View.VISIBLE : View.GONE);
                }
            }
        });

        AlertDialog dialog = new AlertDialog.Builder(this).setView(box)
                .setPositiveButton("OK", (d, w) -> {
                    setOperators.clear();
                    // Ulož v pořadí katalogu, ať je souhrn stabilní.
                    for (String op : Operators.ALL) {
                        if (selected.contains(op)) setOperators.add(op);
                    }
                    saveOperators();
                    afterSettingChange();
                })
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    private void showPriceStats() {
        // Nejnovější cena každé stanice pro každé palivo a měnu.
        Map<String, List<Double>> groups = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < records.length(); i++) {
            JSONObject rec = records.optJSONObject(i);
            if (rec == null) continue;
            String stationKey = rec.optString("stationId");
            if (stationKey.isEmpty() || "null".equals(stationKey)) {
                stationKey = rec.optString("station").toLowerCase(Locale.ROOT);
            }
            String currency = rec.optString("currency", "CZK");
            for (int f = 0; f < FUEL_KEYS.length; f++) {
                if (!rec.has(FUEL_KEYS[f])) continue;
                String seenKey = stationKey + "|" + FUEL_KEYS[f] + "|" + currency;
                if (!seen.add(seenKey)) continue;
                String groupKey = FUEL_LABELS[f] + " (" + currency + "/l)";
                List<Double> vals = groups.get(groupKey);
                if (vals == null) {
                    vals = new ArrayList<>();
                    groups.put(groupKey, vals);
                }
                vals.add(rec.optDouble(FUEL_KEYS[f]));
            }
        }
        StringBuilder sb = new StringBuilder();
        if (groups.isEmpty()) {
            sb.append("Zatím nemáš uložené žádné ceny, takže není co počítat. "
                    + "Cenu zadáš klepnutím na stanici v seznamu.");
        } else {
            sb.append("Z nejnovějších cen uložených v tomto telefonu:\n");
            for (Map.Entry<String, List<Double>> e : groups.entrySet()) {
                List<Double> vals = e.getValue();
                double min = Collections.min(vals);
                double max = Collections.max(vals);
                double sum = 0;
                for (double v : vals) sum += v;
                sb.append("\n").append(e.getKey())
                        .append(": min ").append(PriceParser.formatPrice(min))
                        .append(", průměr ").append(PriceParser.formatPrice(sum / vals.size()))
                        .append(", max ").append(PriceParser.formatPrice(max))
                        .append(" (").append(vals.size())
                        .append(vals.size() == 1 ? " stanice" : " stanic").append(")");
            }
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Statistika cen paliv")
                .setMessage(sb.toString())
                .setPositiveButton("Zavřít", null)
                .create();
        dialog.show();
        styleDialog(dialog);
        TextView msg = dialog.findViewById(android.R.id.message);
        if (msg != null) msg.setTextColor(C_GREY);
    }

    /** Menu stanice při dlouhém podržení jako v Pumpdroidu
     *  (v0.9.4): Změň cenu / Navigace / Street View / Upravit
     *  stanici / oblíbené / Nahlásit (v0.10.16). Platí v seznamu,
     *  hledání, oblíbených
     *  i na trase (společný seznam). */
    private void showStationMenu(Station st) {
        boolean fav = favourites.contains(st.id);
        String[] items = {
                "Změň cenu",
                "Navigace",
                "Street View",
                "Upravit stanici",
                fav ? "Odebrat z oblíbených" : "Přidat do oblíbených",
                "Nahlásit"};
        // Stejný styl jako hlavní menu (v0.9.5): tmavé pozadí,
        // bílý velký text, barevné kulaté ikony. Výchozí seznam
        // dialogu měl tmavý text na tmavém pozadí a nešel přečíst.
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(8), dp(12), dp(8), dp(12));
        TextView title = text(st.name.isEmpty() ? "Čerpací stanice"
                : st.name, 18, C_TEXT, true);
        title.setPadding(dp(12), dp(4), dp(12), dp(8));
        box.addView(title);
        // Šest položek při velkém písmu nemusí vejít na výšku;
        // menu roluje, poslední položka (Nahlásit) se neořízne.
        ScrollView menuScroll = new ScrollView(this);
        menuScroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(menuScroll).create();
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            String[] icon = menuIcon(items[i]);
            row.addView(circleIcon(icon[0], icon[1], 42));
            row.addView(text(items[i], 17, C_TEXT, false));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                switch (which) {
                    case 0: openEntryWindow(st); break;
                    case 1: navigateTo(st); break;
                    case 2: openStreetView(st); break;
                    case 3: showStationDetail(st); break;
                    case 4:
                        toggleFavourite(st);
                        refreshList();
                        break;
                    case 5:
                        openContentReport(st, "station", 0,
                                null, null);
                        break;
                }
            });
            box.addView(row);
        }
        dialog.show();
        styleDialog(dialog);
    }

    /** Google Street View na souřadnicích stanice. */
    private void openStreetView(Station st) {
        if (st.lat == 0 && st.lon == 0) {
            toast("Tato stanice nemá souřadnice.");
            return;
        }
        String url = String.format(Locale.US,
                "https://www.google.com/maps/@?api=1"
                        + "&map_action=pano&viewpoint=%f,%f",
                st.lat, st.lon);
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.setPackage("com.google.android.apps.maps");
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse(url)));
            } catch (Exception e2) {
                toast("Street View se nepodařilo otevřít.");
            }
        }
    }

    /** Navigace ke stanici (v0.9.4). Mapy.com: oficiální URL funkce
     *  https://mapy.com/fnc/v1/route?start=lon,lat&end=lon,lat
     *  &routeType=car_fast&navigate=true rovnou spustí navigaci
     *  v aplikaci (verze od dubna 2024; starší otevřou trasu).
     *  Google Maps: google.navigation:q=lat,lon spustí navigaci.
     *  Waze: waze.com/ul?ll=lat,lon&navigate=yes. Ostatní: geo:
     *  výběr aplikace (ta si navigaci spustí sama). */
    private void navigateTo(Station st) {
        if (st.lat == 0 && st.lon == 0) {
            toast("Tato stanice nemá souřadnice.");
            return;
        }
        // Nastavení "Zeptat se" (v0.10.2): při každém Navigovat
        // nabídnout výběr navigační aplikace.
        if ("Zeptat se".equals(setNavApp)) {
            String[] apps = {"Mapy.com", "Google Maps", "Waze", "Ostatní"};
            choiceDialog("Navigovat pomocí", apps, -1,
                    i -> navigateWith(st, apps[i]));
            return;
        }
        navigateWith(st, setNavApp);
    }

    private void navigateWith(Station st, String navApp) {
        String label = Uri.encode(st.name.isEmpty() ? "Čerpací stanice" : st.name);
        String geo = String.format(Locale.US, "geo:%f,%f?q=%f,%f(%s)",
                st.lat, st.lon, st.lat, st.lon, label);
        Intent chooser = Intent.createChooser(
                new Intent(Intent.ACTION_VIEW, Uri.parse(geo)),
                "Navigovat do: " + st.name);
        try {
            if ("Mapy.com".equals(navApp)) {
                StringBuilder url = new StringBuilder(
                        "https://mapy.com/fnc/v1/route?");
                if (currentLocation != null) {
                    url.append(String.format(Locale.US, "start=%f,%f&",
                            currentLocation.getLongitude(),
                            currentLocation.getLatitude()));
                }
                url.append(String.format(Locale.US,
                        "end=%f,%f&routeType=car_fast&navigate=true",
                        st.lon, st.lat));
                Intent mapy = new Intent(Intent.ACTION_VIEW,
                        Uri.parse(url.toString()));
                mapy.setPackage("cz.seznam.mapy");
                startActivity(mapy);
            } else if ("Google Maps".equals(navApp)) {
                Intent g = new Intent(Intent.ACTION_VIEW, Uri.parse(
                        String.format(Locale.US,
                                "google.navigation:q=%f,%f&mode=d",
                                st.lat, st.lon)));
                g.setPackage("com.google.android.apps.maps");
                startActivity(g);
            } else if ("Waze".equals(navApp)) {
                Intent waze = new Intent(Intent.ACTION_VIEW, Uri.parse(
                        String.format(Locale.US,
                                "https://waze.com/ul?ll=%f,%f&navigate=yes",
                                st.lat, st.lon)));
                waze.setPackage("com.waze");
                startActivity(waze);
            } else {
                startActivity(chooser);
            }
        } catch (Exception e) {
            // Zvolená aplikace chybí – nabídnout výběr ze všech.
            try {
                startActivity(chooser);
            } catch (Exception e2) {
                toast("Nenašel jsem žádnou navigační aplikaci.");
            }
        }
    }

    private void styleDialog(AlertDialog dialog) {
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(C_DIALOG));
            // Výchozí titulek/zpráva/seznam dialogu mají tmavý text
            // (světlé téma) – na tmavém pozadí nečitelný (v0.9.5).
            // Tmavé texty přebarvit na bílé, barevné nechat být.
            if (!lightTheme) recolorDarkTexts(w.getDecorView());
        }
        int[] buttonIds = {AlertDialog.BUTTON_POSITIVE,
                AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL};
        for (int id : buttonIds) {
            Button b = dialog.getButton(id);
            if (b != null) b.setTextColor(C_LINK);
        }
    }

    private void recolorDarkTexts(View view) {
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            int c = tv.getCurrentTextColor();
            int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
            // Jen téměř černé/šedé texty; bílé, šedé popisky
            // a barevné akcenty (oranžová, zelená…) zůstávají.
            if (r < 90 && g < 90 && b < 90) tv.setTextColor(C_TEXT);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                recolorDarkTexts(group.getChildAt(i));
            }
        }
    }

    // ------------------------------------------- okno pro zadání cen

    private void openEntryWindow(Station st) {
        entryStation = st;
        entrySaved = false;
        currentPhotoFile = null;
        pendingOcrPrices = null;
        ocrRecognizedFuels.clear();

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(20));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(badgeView(st, 62, 46, 13));
        LinearLayout headTexts = new LinearLayout(this);
        headTexts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams htlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        htlp.leftMargin = dp(12);
        headTexts.setLayoutParams(htlp);
        headTexts.addView(text(st.name.isEmpty() ? "Nová stanice" : st.name,
                19, C_TEXT, true));
        eDist = text("", 14, C_GREY, false);
        headTexts.addView(eDist);
        head.addView(headTexts);
        eStar = text(favourites.contains(st.id) ? "★" : "☆", 28,
                favourites.contains(st.id) ? C_ORANGE : C_GREY, true);
        eStar.setPadding(dp(10), dp(4), dp(4), dp(4));
        eStar.setContentDescription("Oblíbená stanice");
        eStar.setOnClickListener(v -> {
            toggleFavourite(st);
            boolean fav = favourites.contains(st.id);
            eStar.setText(fav ? "★" : "☆");
            eStar.setTextColor(fav ? C_ORANGE : C_GREY);
        });
        head.addView(eStar);
        box.addView(head);

        // Jeden jasný stavový banner (v0.9.2): poloha a vzdálenost
        // ke stanici, bez protichůdných hlášení.
        eGate = bigBanner(C_BANNER, C_ORANGE);
        box.addView(eGate);
        eLocBtn = actionButton("Zjistit polohu", C_TOP);
        eLocBtn.setOnClickListener(v -> requestLocation());
        box.addView(eLocBtn);

        ePhotoBtn = actionButton("Vyfotit cenový totem", C_TOP);
        ePhotoBtn.setOnClickListener(v -> takePhoto());
        box.addView(ePhotoBtn);
        TextView ocrNote = text(CommunityLogic.OCR_EXPERIMENTAL_NOTE,
                13, C_ORANGE, false);
        ocrNote.setPadding(dp(4), dp(6), dp(4), dp(2));
        box.addView(ocrNote);

        ePhoto = new ImageView(this);
        ePhoto.setAdjustViewBounds(true);
        ePhoto.setMaxHeight(dp(240));
        ePhoto.setVisibility(View.GONE);
        ePhoto.setContentDescription("Fotografie cenového totemu");
        box.addView(ePhoto);

        eOcr = text("", 14, C_GREY, false);
        eOcr.setVisibility(View.GONE);
        eOcr.setPadding(dp(4), dp(8), dp(4), dp(4));
        eOcr.setOnClickListener(v -> {
            if (ocrDetailText == null) return;
            ocrExpanded = !ocrExpanded;
            eOcr.setText(ocrExpanded
                    ? ocrSummaryText + "\n\nCelý přečtený text:\n"
                            + ocrDetailText
                    : ocrSummaryText);
        });
        box.addView(eOcr);

        box.addView(entryLabel("Čerpací stanice"));
        eName = darkField("Název stanice", false);
        eName.setText(st.name);
        box.addView(eName);
        box.addView(entryLabel("Adresa stanice"));
        eAddress = darkField("Ulice a číslo, PSČ město", false);
        eAddress.setText(st.address);
        box.addView(eAddress);

        box.addView(entryLabel("Ceny za litr"));
        eEntryHint = text("", 13, C_GREY, false);
        eEntryHint.setPadding(dp(2), dp(2), dp(2), dp(6));
        box.addView(eEntryHint);
        // Pole podle nabízených paliv stanice; když paliva v datech
        // chybí, klasická čtveřice. OCR umí přidat další palivo.
        ePriceFields.clear();
        ePrefillPrices.clear();
        eStepButtons.clear();
        eChangedBadges.clear();
        ePrefillCurrency = "CZK";
        ePriceBox = new LinearLayout(this);
        ePriceBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(ePriceBox);
        java.util.LinkedHashSet<String> entryFuels = offeredFuelCodes(st);
        if (entryFuels.isEmpty()) {
            for (String code : Fuels.CLASSIC_ENTRY) entryFuels.add(code);
        }
        // Poslední známé ceny všech polí najednou, ať se zjevná
        // chyba OCR pozná podle mediánu ostatních cen stanice
        // a nepředvyplní se (v0.10.24, Globus Natural 91).
        eKnownPrices.clear();
        java.util.HashMap<String, Double> rawKnown =
                new java.util.HashMap<>();
        for (String code : entryFuels) {
            LocalPrice known = priceFor(st, code);
            if (known != null && known.price > 0
                    && "CZK".equals(known.currency == null
                            ? "CZK" : known.currency)) {
                rawKnown.put(code, known.price);
            }
        }
        eKnownPrices.putAll(PriceParser.plausibleLastKnownPrices(
                rawKnown, "CZK"));
        for (String code : entryFuels) addEntryPriceField(code);

        box.addView(entryLabel("Měna"));
        eCurrency = new Spinner(this);
        eCurrency.setAdapter(currencyAdapter());
        eCurrency.setMinimumHeight(dp(52));
        eCurrency.setBackground(rounded(C_FIELD, 8));
        eCurrency.setOnItemSelectedListener(
                new android.widget.AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(
                            android.widget.AdapterView<?> parent, View view,
                            int position, long id) {
                        updateEntryHint();
                        for (String code : ePriceFields.keySet()) {
                            refreshEntryFieldState(code);
                        }
                    }
                    @Override
                    public void onNothingSelected(
                            android.widget.AdapterView<?> parent) {}
                });
        box.addView(eCurrency);
        updateEntryHint();

        eSave = actionButton("Uložit záznam", 0xFF2E7D32);
        eSave.setOnClickListener(v -> saveRecord());
        box.addView(eSave);
        Button close = actionButton("Zavřít bez uložení", C_FIELD);
        close.setOnClickListener(v -> {
            if (entryDialog != null) entryDialog.dismiss();
        });
        box.addView(close);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        entryDialog = new AlertDialog.Builder(this).setView(scroll).create();
        entryDialog.setOnDismissListener(d -> {
            if (!entrySaved) {
                if (currentPhotoFile != null) currentPhotoFile.delete();
                currentPhotoFile = null;
                pendingOcrPrices = null;
                ocrRecognizedFuels.clear();
            }
            entryDialog = null;
            entryStation = null;
            eName = eAddress = null;
            ePriceFields.clear();
            ePrefillPrices.clear();
            eKnownPrices.clear();
            eStepButtons.clear();
            eChangedBadges.clear();
            eEntryHint = null;
            ePriceBox = null;
            eCurrency = null;
            eGate = eOcr = eDist = eStar = null;
            eSave = eLocBtn = ePhotoBtn = null;
            ePhoto = null;
        });
        entryDialog.show();
        styleDialog(entryDialog);
        Window w = entryDialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    (int) (getResources().getDisplayMetrics().heightPixels * 0.94));
        }
        updateEntryGate();
    }

    /** Velké, dobře čitelné hlášení v okně zadání cen (v0.9.1):
     *  větší písmo, výrazné pozadí a odsazení, text se neořezává. */
    private TextView bigBanner(int bgColor, int textColor) {
        TextView tv = text("", 19, textColor, true);
        tv.setPadding(dp(16), dp(14), dp(16), dp(14));
        tv.setLineSpacing(dp(4), 1.15f);
        tv.setBackground(rounded(bgColor, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    /** Velké hlášení přes celou šířku místo systémového toastu,
     *  který dlouhý text ořezával. Celý text je vidět, zavírá se
     *  tlačítkem OK. */
    private void bigMessage(String title, String body, int accent) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(22), dp(24), dp(18));
        TextView t = text(title, 23, accent, true);
        t.setPadding(0, 0, 0, dp(10));
        box.addView(t);
        TextView b = text(body, 20, C_TEXT, false);
        b.setLineSpacing(dp(5), 1.2f);
        box.addView(b);
        Button ok = actionButton("OK", C_TOP);
        ok.setTextSize(19);
        ok.setMinHeight(dp(60));
        box.addView(ok);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(scroll).create();
        ok.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
        styleDialog(dialog);
    }

    /** Oznámení o odeslání bez potvrzovacího tlačítka (v0.9.3):
     *  velký banner dole přes šířku, celý text viditelný, sám zmizí
     *  po durationMs; klepnutí na banner ho zavře hned. Zprávy jdou
     *  do fronty a ukazují se postupně, seznam pod bannerem zůstává
     *  ovladatelný. */
    private void sendNotice(String title, String body, int accent,
                            long durationMs) {
        sendNoticeQueue.add(new Object[]{title, body, accent, durationMs});
        showNextSendNotice();
    }

    private void showNextSendNotice() {
        if (sendNoticeView != null || sendNoticeQueue.isEmpty()) return;
        cancelCurrentToast();
        Object[] n = sendNoticeQueue.poll();
        String title = (String) n[0];
        String body = (String) n[1];
        int accent = (Integer) n[2];
        long durationMs = (Long) n[3];

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(18), dp(22), dp(18));
        box.setBackground(rounded(C_NOTICE_BG, 14));
        box.setElevation(dp(8));
        TextView t = text(title, 23, accent, true);
        t.setPadding(0, 0, 0, dp(8));
        box.addView(t);
        TextView b = text(body, 20, C_TEXT, false);
        b.setLineSpacing(dp(5), 1.2f);
        box.addView(b);

        FrameLayout content = findViewById(android.R.id.content);
        if (content == null) return;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        lp.leftMargin = dp(12);
        lp.rightMargin = dp(12);
        lp.bottomMargin = dp(16);
        box.setLayoutParams(lp);
        sendNoticeView = box;
        box.setOnClickListener(v -> dismissSendNotice());
        content.addView(box);

        sendNoticeDismiss = this::dismissSendNotice;
        handler.postDelayed(sendNoticeDismiss, durationMs);
    }

    private void dismissSendNotice() {
        if (sendNoticeDismiss != null) {
            handler.removeCallbacks(sendNoticeDismiss);
            sendNoticeDismiss = null;
        }
        if (sendNoticeView != null
                && sendNoticeView.getParent() instanceof ViewGroup) {
            ((ViewGroup) sendNoticeView.getParent())
                    .removeView(sendNoticeView);
        }
        sendNoticeView = null;
        showNextSendNotice();
        if (sendNoticeView == null) flushPendingToasts();
    }

    private void cancelCurrentToast() {
        if (currentToast != null) {
            currentToast.cancel();
            currentToast = null;
        }
    }

    /** Ukáže čekající malé toasty postupně, jen když neběží banner. */
    private void flushPendingToasts() {
        if (toastFlushScheduled || pendingToasts.isEmpty()
                || sendNoticeView != null
                || !sendNoticeQueue.isEmpty()) return;
        toastFlushScheduled = true;
        handler.postDelayed(() -> {
            toastFlushScheduled = false;
            if (sendNoticeView != null
                    || !sendNoticeQueue.isEmpty()
                    || pendingToasts.isEmpty()) return;
            showToastNow(pendingToasts.poll());
            if (!pendingToasts.isEmpty()) flushPendingToasts();
        }, 400);
    }

    private void showToastNow(String message) {
        cancelCurrentToast();
        currentToast = Toast.makeText(this, message, Toast.LENGTH_LONG);
        currentToast.show();
    }

    /** Vzdálenost ke stanici v okně zadání, počítaná z aktuální
     *  polohy (ne ze starého údaje v seznamu). -1 = neznámá. */
    private double entryDistanceM() {
        if (entryStation == null) return -1;
        if (currentLocation != null
                && (entryStation.lat != 0 || entryStation.lon != 0)) {
            return haversineM(currentLocation.getLatitude(),
                    currentLocation.getLongitude(),
                    entryStation.lat, entryStation.lon);
        }
        return entryStation.distanceM;
    }

    private TextView entryLabel(String s) {
        TextView tv = text(s, 16, C_TEXT, true);
        tv.setPadding(0, dp(14), 0, dp(2));
        return tv;
    }

    /** Měna právě zvolená v okně zadání (výchozí CZK). */
    private String entryCurrency() {
        if (eCurrency == null) return "CZK";
        int pos = eCurrency.getSelectedItemPosition();
        return pos >= 0 && pos < CURRENCIES.length
                ? CURRENCIES[pos] : "CZK";
    }

    private void updateEntryHint() {
        if (eEntryHint == null) return;
        boolean eur = "EUR".equals(entryCurrency());
        eEntryHint.setText("Předvyplněné jsou poslední známé ceny. "
                + "Uloží se jen ceny, které změníš – tlačítky "
                + "+/− po " + (eur ? "0,01 €" : "0,10 Kč")
                + " (podržením opakovaně), přepsáním, nebo "
                + "vyfocením totemu.");
    }

    /** Přidá pole ceny pro palivo (ikona + název + tlačítka +/−
     *  a pole), pokud tam ještě není. Pole se předvyplní poslední
     *  známou cenou (místní/komunitní, novější vyhrává), když je
     *  ve stejné měně; jinak zůstane prázdné. Vrací pole. */
    private EditText addEntryPriceField(String code) {
        EditText existing = ePriceFields.get(code);
        if (existing != null) return existing;
        Fuels.Fuel fuel = Fuels.byCode(code);
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(0, dp(5), 0, dp(5));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(circleIcon(fuel.shortLabel, fuel.bg, 40));
        TextView tv = text(fuel.name, 16, C_TEXT, true);
        LinearLayout.LayoutParams tvlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tvlp.leftMargin = dp(10);
        tv.setLayoutParams(tvlp);
        head.addView(tv);
        TextView badge = text("", 13, C_GREY, false);
        badge.setGravity(Gravity.END);
        head.addView(badge);
        block.addView(head);
        eChangedBadges.put(code, badge);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Button minus = stepButton("−", "Snížit cenu " + fuel.name);
        Button plus = stepButton("+", "Zvýšit cenu " + fuel.name);
        EditText et = darkField("0,00", true);
        et.setTextSize(19);
        et.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        etlp.leftMargin = dp(8);
        etlp.rightMargin = dp(8);
        et.setLayoutParams(etlp);
        et.setContentDescription("Cena " + fuel.name);
        row.addView(minus);
        row.addView(et);
        row.addView(plus);
        block.addView(row);
        eStepButtons.put(code, new Button[]{minus, plus});

        // Předvyplnění poslední známou cenou (jen stejná měna;
        // pole pro palivo bez známé ceny zůstane prázdné a +/−
        // jsou vypnutá, dokud cenu nezadá uživatel nebo OCR).
        if (entryStation != null) {
            Double knownPrice = eKnownPrices.get(code);
            if (knownPrice == null && !eKnownPrices.isEmpty()) {
                // Palivo přidané až OCR: známou cenu ověřit proti
                // mediánu věrohodných cen stanice (v0.10.24).
                LocalPrice known = priceFor(entryStation, code);
                if (known != null && known.price > 0
                        && "CZK".equals(known.currency == null
                                ? "CZK" : known.currency)
                        && PriceParser.isPlausibleLastKnown(
                                known.price, eKnownPrices.values(),
                                "CZK")) {
                    knownPrice = known.price;
                }
            }
            if (knownPrice != null && knownPrice > 0
                    && "CZK".equals(entryCurrency())
                    && PriceParser.isPlausibleForCurrency(
                            knownPrice, entryCurrency())) {
                ePrefillPrices.put(code, knownPrice);
                ePrefillCurrency = entryCurrency();
                et.setText(PriceParser.formatPrice(knownPrice));
            }
        }

        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,
                    int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s,
                    int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                refreshEntryFieldState(code);
            }
        });
        wireStepButton(minus, code, -1);
        wireStepButton(plus, code, 1);

        if (ePriceBox != null) ePriceBox.addView(block);
        ePriceFields.put(code, et);
        et.setEnabled(entryAllowedNow());
        refreshEntryFieldState(code);
        return et;
    }

    /** Velké tlačítko +/− vedle pole ceny (56 dp, velké písmo). */
    private Button stepButton(String label, String description) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(28);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(0xFFFFFFFF);
        b.setAllCaps(false);
        b.setBackground(rounded(C_TOP, 10));
        b.setContentDescription(description);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(58), dp(56)));
        b.setMinWidth(dp(58));
        b.setMinHeight(dp(56));
        b.setPadding(0, 0, 0, dp(2));
        return b;
    }

    /** Klepnutí = jeden krok, podržení = opakování po 0,4 s. */
    private void wireStepButton(Button b, String code, int direction) {
        b.setOnClickListener(v -> stepEntryPrice(code, direction));
        final Runnable[] repeat = new Runnable[1];
        b.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    if (!v.isEnabled()) return false;
                    v.setPressed(true);
                    stepEntryPrice(code, direction);
                    repeat[0] = new Runnable() {
                        @Override public void run() {
                            stepEntryPrice(code, direction);
                            handler.postDelayed(this, 90);
                        }
                    };
                    handler.postDelayed(repeat[0], 400);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    if (repeat[0] != null) {
                        handler.removeCallbacks(repeat[0]);
                        repeat[0] = null;
                    }
                    return true;
                default:
                    return false;
            }
        });
    }

    private void stepEntryPrice(String code, int direction) {
        EditText field = ePriceFields.get(code);
        if (field == null || !entryAllowedNow()) return;
        Double value = PriceParser.parseUserPrice(
                field.getText().toString(), entryCurrency());
        if (value == null) return; // prázdné pole +/− nenastaví
        double next = PriceParser.steppedPrice(
                value, entryCurrency(), direction);
        field.setText(PriceParser.formatPrice(next));
        field.setSelection(field.getText().length());
    }

    /** Je cena v poli jiná než předvyplněná (nebo bez předvyplnění
     *  nově zadaná)? Jen takové ceny se uloží a odešlou. */
    private boolean entryPriceChanged(String code) {
        EditText field = ePriceFields.get(code);
        if (field == null) return false;
        Double value = PriceParser.parseUserPrice(
                field.getText().toString(), entryCurrency());
        if (value == null) {
            // Neplatně vyplněné pole (0, překlep) je změna –
            // při uložení projde validací a ukáže chybu.
            return !field.getText().toString().trim().isEmpty();
        }
        if (!entryCurrency().equals(ePrefillCurrency)) return true;
        return PriceParser.priceChanged(ePrefillPrices.get(code), value);
    }

    /** Zvýraznění změněného pole + stav tlačítek +/− podle
     *  brány polohy (300 m) a vyplnění pole. */
    private void refreshEntryFieldState(String code) {
        EditText field = ePriceFields.get(code);
        if (field == null) return;
        boolean changed = entryPriceChanged(code);
        boolean hasPrice = PriceParser.parseUserPrice(
                field.getText().toString(), entryCurrency()) != null;
        boolean prefilled = ePrefillPrices.containsKey(code)
                && entryCurrency().equals(ePrefillCurrency);
        field.setBackground(rounded(
                changed ? C_WARN_BG : C_FIELD, 8));
        field.setTextColor(changed || !prefilled ? C_TEXT : C_GREY);
        field.setTypeface(changed
                ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        TextView badge = eChangedBadges.get(code);
        if (badge != null) {
            if (changed) {
                badge.setText("● změněno");
                badge.setTextColor(C_ORANGE);
                badge.setTypeface(Typeface.DEFAULT_BOLD);
            } else if (prefilled && hasPrice) {
                badge.setText("poslední známá");
                badge.setTextColor(C_GREY);
                badge.setTypeface(Typeface.DEFAULT);
            } else {
                badge.setText("");
            }
        }
        Button[] buttons = eStepButtons.get(code);
        if (buttons != null) {
            boolean enabled = entryAllowedNow() && hasPrice;
            for (Button b : buttons) {
                b.setEnabled(enabled);
                b.setAlpha(enabled ? 1f : 0.35f);
            }
        }
    }

    private ArrayAdapter<String> currencyAdapter() {
        return new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, CURRENCIES) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(C_TEXT);
                tv.setTextSize(17);
                tv.setPadding(dp(12), dp(10), dp(12), dp(10));
                return tv;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(position, convertView, parent);
                tv.setTextColor(Color.BLACK);
                tv.setTextSize(17);
                tv.setPadding(dp(12), dp(12), dp(12), dp(12));
                return tv;
            }
        };
    }

    /** Smí se právě teď zadávat cena? Poloha zjištěna a stanice
     *  do 300 m (CommunityLogic.entryState). */
    private boolean entryAllowedNow() {
        return CommunityLogic.entryAllowed(currentLocation != null,
                entryDistanceM());
    }

    /**
     * Tvrdá pravidla zadání ceny (Marek): bez povolené a skutečně
     * zjištěné polohy nelze zadat částku a ruční zadání je možné
     * jen v blízkosti stanice, nejdál 300 m. Jeden stavový banner,
     * pole cen, focení totemu i Uložit jsou jinak vypnuté.
     * Volá se při otevření okna i po každém zjištění polohy,
     * takže vzdálenost a povolení se průběžně aktualizují.
     */
    private void updateEntryGate() {
        if (entryDialog == null || ePriceBox == null) return;
        double distM = entryDistanceM();
        CommunityLogic.EntryState state = CommunityLogic.entryState(
                currentLocation != null, distM);
        boolean enabled = state == CommunityLogic.EntryState.ALLOWED;
        for (EditText f : ePriceFields.values()) f.setEnabled(enabled);
        // Tlačítka +/− sledují stejnou bránu jako pole cen.
        for (String code : ePriceFields.keySet()) {
            refreshEntryFieldState(code);
        }
        if (eCurrency != null) eCurrency.setEnabled(enabled);
        eSave.setEnabled(enabled);
        eSave.setTextColor(enabled ? 0xFFFFFFFF : C_DIM);
        if (ePhotoBtn != null) {
            ePhotoBtn.setEnabled(enabled);
            ePhotoBtn.setTextColor(enabled ? C_TEXT : C_DIM);
        }
        eLocBtn.setVisibility(
                state == CommunityLogic.EntryState.NO_LOCATION
                        ? View.VISIBLE : View.GONE);
        switch (state) {
            case NO_LOCATION:
                eGate.setText("Ceny lze zadat a totem vyfotit až po zjištění polohy. "
                        + "Klepni na \u201eZjistit polohu\u201c a povol "
                        + "polohu. Bez polohy aplikace zadání ceny "
                        + "nepovolí.");
                eGate.setTextColor(C_ORANGE);
                eGate.setBackground(rounded(C_WARN_BG, 10));
                break;
            case TOO_FAR:
                eGate.setText("Jsi " + formatDistance(distM)
                        + " od stanice. Cenu lze zadat a totem vyfotit "
                        + "jen do 300 m od stanice, přímo u pumpy.");
                eGate.setTextColor(C_ORANGE);
                eGate.setBackground(rounded(C_WARN_BG, 10));
                break;
            default:
                eGate.setText(distM >= 0
                        ? "Poloha zjištěna, jsi " + formatDistance(distM)
                                + " od stanice \u2013 ceny můžeš zadat "
                                + "a uložit."
                        : "Poloha zjištěna \u2013 ceny můžeš zadat "
                                + "a uložit.");
                eGate.setTextColor(C_GREEN);
                eGate.setBackground(rounded(C_OK_BG, 10));
                break;
        }
        if (entryStation != null) {
            eDist.setText(entryStation.address
                    + (currentLocation != null && distM >= 0
                            ? (entryStation.address.isEmpty() ? "" : " \u00b7 ")
                                    + formatDistance(distM)
                            : ""));
        }
    }

    private void applyOcrPrices(Map<String, Double> found) {
        if (ePriceBox == null) return;
        for (Map.Entry<String, Double> e : found.entrySet()) {
            if (!Fuels.isKnown(e.getKey())) continue;
            ocrRecognizedFuels.add(e.getKey());
            // Palivo z totemu, které stanice nemá v datech, se do
            // okna přidá jako další pole (ruční kontrola zůstává)
            // a po potvrzení ceny se přidá i ke stanici.
            applyPrice(addEntryPriceField(e.getKey()), e.getValue());
        }
    }

    private void applyPrice(EditText field, Double value) {
        if (field != null && value != null) {
            field.setText(PriceParser.formatPrice(value));
        }
    }

    // -------------------------------------------------------------- kamera

    private void takePhoto() {
        // Focení totemu je součást zadání ceny: jen s polohou
        // a do 300 m od stanice. Banner v okně důvod vysvětluje.
        if (!entryAllowedNow()) {
            updateEntryGate();
            return;
        }
        try {
            File dir = new File(getCacheDir(), "photos");
            if (!dir.exists()) dir.mkdirs();
            currentPhotoFile = new File(dir,
                    "totem_" + System.currentTimeMillis() + ".jpg");
            Uri uri = FileProvider.getUriForFile(this,
                    "cz.marek.cenyupumpy.fileprovider", currentPhotoFile);
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(intent, REQ_CAMERA);
        } catch (Exception e) {
            toast("Fotoaparát se nepodařilo otevřít: " + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CAMERA) return;
        if (resultCode != RESULT_OK || currentPhotoFile == null
                || !currentPhotoFile.exists() || currentPhotoFile.length() == 0) {
            toast("Fotografování bylo zrušeno. Ceny můžeš zadat ručně.");
            return;
        }
        showPhotoPreview(currentPhotoFile);
        runOcr(currentPhotoFile);
    }

    private void showPhotoPreview(File file) {
        if (ePhoto == null) return;
        // Náhled musí ctít EXIF orientaci stejně jako OCR, jinak
        // je fotka z fotoaparátu na výšku zobrazená bokem
        // (hlášeno 15. 12. 2026, Orlen Březová).
        Bitmap bmp = decodeUpright(file, 1200);
        if (bmp != null) {
            ePhoto.setImageBitmap(bmp);
            ePhoto.setVisibility(View.VISIBLE);
        }
    }

    /**
     * OCR totemu (v0.10.5): LED displej z dálky (Shell červený LED
     * nepřečetl vůbec, Globus jen část) se čte z více variant fotky
     * – originál, středový ořez zvětšený, šedá s kontrastem a
     * prahovaná invertovaná (černé číslice na bílé) – a výsledky
     * se sloučí hlasováním (PriceParser.mergeAssign). Ruční
     * kontrola cen zůstává povinná, fotka se po potvrzení maže.
     */
    /** Výsledek jednoho průchodu OCR (jedna orientace fotky). */
    private static final class OcrOutcome {
        final List<List<PriceParser.Box>> variantsBoxes;
        final List<String> texts;
        final PriceParser.SpatialResult spatial;
        final Map<String, Double> found;
        final int degrees;

        OcrOutcome(List<List<PriceParser.Box>> variantsBoxes,
                   List<String> texts, List<Double> boxWeights,
                   List<Double> textWeights, int degrees,
                   java.util.Set<String> offered,
                   Map<String, Double> known) {
            this.variantsBoxes = variantsBoxes;
            this.texts = texts;
            this.degrees = degrees;
            // Prostorové přiřazení podle řádků totemu je hlavní;
            // textové přiřazení bez geometrie je jen záloha.
            // Nabízená paliva stanice řídí holé štítky („100“ na
            // Orlenu = VERVA 100, ne NATURAL 100, v0.10.9).
            this.spatial = PriceParser.mergeSpatial(variantsBoxes,
                    boxWeights, offered, known);
            Map<String, Double> prices = spatial.prices;
            if (prices.isEmpty()) {
                prices = PriceParser.mergeAssign(texts, textWeights,
                        offered);
            }
            this.found = prices;
        }
    }

    private void runOcr(File file) {
        final java.util.Set<String> offered = entryStation != null
                ? offeredFuelCodes(entryStation)
                : new java.util.LinkedHashSet<>();
        if (eOcr != null) {
            eOcr.setVisibility(View.VISIBLE);
            eOcr.setText("Čtu text z fotografie…");
        }
        runOcrPass(file, 0, offered, first -> {
            // Když se přečte málo cen, fotka může být bokem
            // (chybějící/špatná EXIF orientace z fotoaparátu).
            // Zkusit otočení o 90 a 270 stupňů a nechat nejlepší
            // výsledek podle počtu přiřazených cen; ceny se
            // k palivům nikdy nedohadují podle pořadí.
            if (first.found.size() >= 3) {
                presentOcr(first);
                return;
            }
            if (eOcr != null) {
                eOcr.setText("Čtu text z fotografie, zkouším "
                        + "i otočenou fotku…");
            }
            runOcrPass(file, 90, offered, rotated90 -> {
                OcrOutcome best = betterOcr(first, rotated90);
                if (best.found.size() >= 3) {
                    presentOcr(best);
                    return;
                }
                runOcrPass(file, 270, offered, rotated270 ->
                        presentOcr(betterOcr(best, rotated270)));
            });
        });
    }

    private static OcrOutcome betterOcr(OcrOutcome a, OcrOutcome b) {
        return b.found.size() > a.found.size() ? b : a;
    }

    private void runOcrPass(File file, int extraDegrees,
                            java.util.Set<String> offered,
                            java.util.function.Consumer<OcrOutcome> done) {
        new Thread(() -> {
            List<OcrVariant> variants = ocrVariants(file, extraDegrees);
            runOnUiThread(() -> {
                if (variants.isEmpty()) {
                    done.accept(new OcrOutcome(new ArrayList<>(),
                            new ArrayList<>(), new ArrayList<>(),
                            new ArrayList<>(), extraDegrees, offered,
                                new java.util.HashMap<>(ePrefillPrices)));
                    return;
                }
                TextRecognizer recognizer = TextRecognition.getClient(
                        TextRecognizerOptions.DEFAULT_OPTIONS);
                List<List<PriceParser.Box>> variantsBoxes =
                        new ArrayList<>();
                List<String> texts = new ArrayList<>();
                List<Double> boxWeights = new ArrayList<>();
                List<Double> textWeights = new ArrayList<>();
                // Rozměry fotky pro detekci sloupce totemu;
                // bitmapy variant se po OCR recyklují.
                final int imageW = variants.get(0).bmp.getWidth();
                final int imageH = variants.get(0).bmp.getHeight();
                Runnable finish = () -> done.accept(new OcrOutcome(
                        variantsBoxes, texts, boxWeights, textWeights,
                        extraDegrees, offered,
                        new java.util.HashMap<>(ePrefillPrices)));
                runOcrVariant(recognizer, variants, 0, variantsBoxes,
                        texts, boxWeights, textWeights, () -> {
                            // Druhý průchod (v0.10.24): sloupec
                            // totemu se najde podle cenových prvků
                            // z prvního průchodu a těsný zvětšený
                            // ořez se přečte znovu. Pevné středové
                            // ořezy Globus totem míjely / číslice
                            // zůstávaly malé (31,90 místo 37,90).
                            List<PriceParser.Box> all =
                                    new ArrayList<>();
                            for (List<PriceParser.Box> vb
                                    : variantsBoxes) {
                                all.addAll(vb);
                            }
                            float[] bounds =
                                    PriceParser.totemColumnBounds(
                                            all, imageW, imageH);
                            if (bounds == null) {
                                finish.run();
                                return;
                            }
                            new Thread(() -> {
                                List<OcrVariant> detected =
                                        detectedColumnVariants(file,
                                                extraDegrees, bounds);
                                runOnUiThread(() -> {
                                    if (detected.isEmpty()) {
                                        finish.run();
                                        return;
                                    }
                                    runOcrVariant(recognizer,
                                            detected, 0,
                                            variantsBoxes, texts,
                                            boxWeights, textWeights,
                                            finish);
                                });
                            }).start();
                        });
            });
        }).start();
    }

    private void runOcrVariant(TextRecognizer recognizer,
                               List<OcrVariant> variants, int index,
                               List<List<PriceParser.Box>> variantsBoxes,
                               List<String> texts,
                               List<Double> boxWeights,
                               List<Double> textWeights,
                               Runnable onDone) {
        if (index >= variants.size()) {
            onDone.run();
            return;
        }
        OcrVariant variant = variants.get(index);
        Bitmap bmp = variant.bmp;
        recognizer.process(InputImage.fromBitmap(bmp, 0))
                .addOnSuccessListener(result -> {
                    String txt = result.getText();
                    if (txt != null && !txt.trim().isEmpty()) {
                        texts.add(txt);
                        textWeights.add(variant.weight);
                    }
                    variantsBoxes.add(ocrBoxes(result, variant));
                    boxWeights.add(variant.weight);
                    if (!bmp.isRecycled()) bmp.recycle();
                    runOcrVariant(recognizer, variants, index + 1,
                            variantsBoxes, texts, boxWeights,
                            textWeights, onDone);
                })
                .addOnFailureListener(e -> {
                    // Prázdná varianta drží zarovnání vah.
                    variantsBoxes.add(new ArrayList<>());
                    boxWeights.add(variant.weight);
                    if (!bmp.isRecycled()) bmp.recycle();
                    runOcrVariant(recognizer, variants, index + 1,
                            variantsBoxes, texts, boxWeights,
                            textWeights, onDone);
                });
    }

    /**
     * Prvky a řádky ML Kit se souřadnicemi přepočtenými na
     * původní fotku (varianty mají ořez/zvětšení), aby šlo
     * štítek a cenu párovat podle řádku totemu (v0.10.6).
     */
    private List<PriceParser.Box> ocrBoxes(Text result,
                                           OcrVariant variant) {
        List<PriceParser.Box> out = new ArrayList<>();
        for (Text.TextBlock block : result.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                addOcrBox(out, line.getText(), line.getBoundingBox(),
                        variant);
                for (Text.Element el : line.getElements()) {
                    addOcrBox(out, el.getText(), el.getBoundingBox(),
                            variant);
                }
            }
        }
        return out;
    }

    private void addOcrBox(List<PriceParser.Box> out, String text,
                           android.graphics.Rect r, OcrVariant v) {
        if (text == null || text.trim().isEmpty() || r == null) return;
        out.add(new PriceParser.Box(text,
                v.offsetX + r.left * v.scaleX,
                v.offsetY + r.top * v.scaleY,
                v.offsetX + r.right * v.scaleX,
                v.offsetY + r.bottom * v.scaleY));
    }

    private void presentOcr(OcrOutcome outcome) {
        // Když vyhrál záložní otočený průchod, srovnat i náhled.
        if (outcome.degrees != 0 && ePhoto != null
                && currentPhotoFile != null) {
            Bitmap bmp = decodeUpright(currentPhotoFile, 1200);
            if (bmp != null) {
                ePhoto.setImageBitmap(
                        rotateBitmap(bmp, outcome.degrees));
                ePhoto.setVisibility(View.VISIBLE);
            }
        }
        List<String> texts = outcome.texts;
        if (texts.isEmpty()) {
            if (eOcr != null) {
                ocrDetailText = null;
                eOcr.setText("Z fotografie se nepoda\u0159ilo p\u0159e\u010d\u00edst "
                        + "\u017e\u00e1dn\u00fd text. Zadej ceny ru\u010dn\u011b, p\u0159\u00edpadn\u011b "
                        + "vyfo\u0165 totem zbl\u00edzka tak, aby vyplnil "
                        + "v\u011bt\u0161inu fotky.");
            }
            return;
        }
        PriceParser.SpatialResult spatial = outcome.spatial;
        Map<String, Double> found = outcome.found;
        // Krátký souhrn: jen rozpoznané řádky, ne zeď duplicit.
        // Celý text je po klepnutí (detail).
        java.util.LinkedHashSet<String> lines =
                new java.util.LinkedHashSet<>();
        for (String txt : texts) {
            for (String line : txt.split("\\R")) {
                if (!line.trim().isEmpty()) lines.add(line.trim());
            }
        }
        ocrDetailText = String.join("\n", lines);
        ocrExpanded = false;
        StringBuilder summary = new StringBuilder();
        if (!spatial.rows.isEmpty()) {
            summary.append("Rozpoznan\u00e9 \u0159\u00e1dky totemu (zkontroluj ceny "
                    + "n\u00ed\u017ee):");
            for (PriceParser.Row row : spatial.rows) {
                // Název paliva, ne surový štítek: holé „100“ na
                // Orlenu je VERVA 100 (v0.10.9).
                summary.append("\n").append(Fuels.name(row.fuelKey))
                        .append(" \u2013 ")
                        .append(PriceParser.formatPrice(row.price));
            }
        } else {
            summary.append("Ceny se nepoda\u0159ilo spolehliv\u011b p\u0159i\u0159adit "
                    + "k paliv\u016fm. Zkontroluj pole n\u00ed\u017ee, p\u0159\u00edpadn\u011b "
                    + "vyfo\u0165 totem zbl\u00edzka.");
        }
        for (String warning : spatial.warnings) {
            summary.append("\n\u26a0 ").append(warning);
        }
        summary.append("\n(Klepnut\u00edm zobraz\u00ed\u0161 cel\u00fd p\u0159e\u010dten\u00fd text.)");
        ocrSummaryText = summary.toString();
        if (eOcr != null) eOcr.setText(ocrSummaryText);
        if (found.isEmpty()) {
            sendNotice("Cena nenalezena",
                    "V textu jsem nena\u0161el v\u011brohodnou cenu. "
                            + "Zadej ji ru\u010dn\u011b, p\u0159\u00edpadn\u011b vyfo\u0165 "
                            + "totem zbl\u00edzka.",
                    C_ORANGE, 6000);
            return;
        }
        if (!entryAllowedNow()) {
            pendingOcrPrices = found;
            sendNotice("Ceny z fotografie",
                    "Ceny z fotografie si pamatuji, ale "
                            + "vypln\u00edm je a\u017e u stanice po "
                            + "zji\u0161t\u011bn\u00ed polohy.",
                    C_ORANGE, 6000);
        } else {
            applyOcrPrices(found);
            sendNotice("Ceny p\u0159edvypln\u011bny",
                    "Ceny p\u0159edvypln\u011bny \u2013 pros\u00edm "
                            + "zkontroluj je p\u0159ed ulo\u017een\u00edm.",
                    C_GREEN, 6000);
        }
    }

    /** Varianty fotky pro OCR; běží na pozadí. extraDegrees je
     *  záložní otočení, když EXIF orientace chybí/nesedí. */
    private List<OcrVariant> ocrVariants(File file, int extraDegrees) {
        List<OcrVariant> out = new ArrayList<>();
        Bitmap base = decodeUpright(file, 2400);
        if (base == null) return out;
        if (extraDegrees != 0) {
            base = rotateBitmap(base, extraDegrees);
        }
        // Originál váží nejvíc: prahované varianty umí LED 7
        // přečíst jako 1 (38,70 -> 38,10, Orlen 15. 12. 2026).
        out.add(new OcrVariant(base, 0, 0, 1, 1, 3.0));
        try {
            // Středový ořez (totem bývá uprostřed) zvětšený 2×.
            int w = base.getWidth(), h = base.getHeight();
            int cx = (int) (w * 0.12), cw = (int) (w * 0.76);
            int cy = (int) (h * 0.03), ch = (int) (h * 0.94);
            Bitmap crop = Bitmap.createBitmap(base, cx, cy, cw, ch);
            Bitmap big = Bitmap.createScaledBitmap(crop,
                    Math.min(cw * 2, 2000), Math.min(ch * 2, 3000), true);
            if (big != crop) crop.recycle();
            float sx = (float) cw / big.getWidth();
            float sy = (float) ch / big.getHeight();
            out.add(new OcrVariant(big, cx, cy, sx, sy, 2.0));
            out.add(new OcrVariant(contrastGray(big), cx, cy, sx, sy,
                    1.0));
            out.add(new OcrVariant(thresholdInvert(big), cx, cy, sx,
                    sy, 1.0));
            out.add(new OcrVariant(thresholdInvert(base), 0, 0, 1, 1,
                    1.0));
            // Těsný ořez sloupce totemu (štítky + ceny) zvětšený,
            // aby malá písmena Efecta/Verva byla čitelná; spodní
            // promo část se vynechává.
            int tx = (int) (w * 0.20), tw = (int) (w * 0.60);
            int ty = (int) (h * 0.02), th = (int) (h * 0.78);
            Bitmap tcrop = Bitmap.createBitmap(base, tx, ty, tw, th);
            Bitmap tight = Bitmap.createScaledBitmap(tcrop,
                    Math.min(tw * 3, 1800), Math.min(th * 3, 3000),
                    true);
            if (tight != tcrop) tcrop.recycle();
            float tsx = (float) tw / tight.getWidth();
            float tsy = (float) th / tight.getHeight();
            out.add(new OcrVariant(tight, tx, ty, tsx, tsy, 2.0));
            // Červený LED displej: izolace červené složky nechá
            // jen číslice (štítky zmizí), ceny pak hlasují podle
            // výšky řádku ke štítkům z ostatních variant.
            out.add(new OcrVariant(redLed(tight, false), tx, ty, tsx,
                    tsy, 2.0));
            // Dilatace červených segmentů (v0.10.25): horní
            // příčka LED 7 je tenká a ML Kit ji ztrácí, takže
            // 37,90 čte 31,90 (Shell Žitavská 16. 12. 2026).
            // Zesílené segmenty sedmičku od jedničky odliší.
            out.add(new OcrVariant(redLedDilated(tight), tx, ty,
                    tsx, tsy, 2.0));
            out.add(new OcrVariant(redLed(big, true), cx, cy, sx, sy,
                    1.0));
            // Úzký sloupec totemu (Globus/Shell 16. 12. 2026:
            // totem je úzký uprostřed fotky, číslice malé).
            // Zvětšení 4x pomůže desítkám a LED sedmičkám.
            int nx = (int) (w * 0.30), nw = (int) (w * 0.40);
            int ny = (int) (h * 0.02), nh = (int) (h * 0.80);
            Bitmap ncrop = Bitmap.createBitmap(base, nx, ny, nw, nh);
            Bitmap narrow = Bitmap.createScaledBitmap(ncrop,
                    Math.min(nw * 4, 1800), Math.min(nh * 4, 3000),
                    true);
            if (narrow != ncrop) ncrop.recycle();
            float nsx = (float) nw / narrow.getWidth();
            float nsy = (float) nh / narrow.getHeight();
            out.add(new OcrVariant(narrow, nx, ny, nsx, nsy, 2.0));
            out.add(new OcrVariant(redLed(narrow, false), nx, ny,
                    nsx, nsy, 2.0));
        } catch (Exception ignored) {
            // Stačí originál, ostatní varianty jsou bonus.
        }
        return out;
    }

    /**
     * Těsný ořez sloupce totemu nalezeného podle cenových prvků
     * prvního OCR průchodu (v0.10.24), zvětšený 4×. Souřadnice
     * prvků se přepočítávají zpět na původní fotku, takže řádky
     * jdou párovat s variantami prvního průchodu. Běží na pozadí.
     */
    private List<OcrVariant> detectedColumnVariants(
            File file, int extraDegrees, float[] bounds) {
        List<OcrVariant> out = new ArrayList<>();
        Bitmap base = decodeUpright(file, 2400);
        if (base == null) return out;
        if (extraDegrees != 0) {
            base = rotateBitmap(base, extraDegrees);
        }
        try {
            int x = Math.max(0, Math.min((int) bounds[0],
                    base.getWidth() - 1));
            int y = Math.max(0, Math.min((int) bounds[1],
                    base.getHeight() - 1));
            int w = Math.max(1, Math.min((int) (bounds[2] - bounds[0]),
                    base.getWidth() - x));
            int h = Math.max(1, Math.min((int) (bounds[3] - bounds[1]),
                    base.getHeight() - y));
            Bitmap crop = Bitmap.createBitmap(base, x, y, w, h);
            Bitmap big = Bitmap.createScaledBitmap(crop,
                    Math.min(w * 4, 1800), Math.min(h * 4, 3200), true);
            if (big != crop) crop.recycle();
            float sx = (float) w / big.getWidth();
            float sy = (float) h / big.getHeight();
            // Těsný ořez váží nejvíc: číslice jsou největší a
            // okolí totemu neruší.
            out.add(new OcrVariant(big, x, y, sx, sy, 3.0));
            out.add(new OcrVariant(contrastGray(big), x, y, sx, sy,
                    2.0));
            out.add(new OcrVariant(thresholdInvert(big), x, y, sx,
                    sy, 1.5));
            out.add(new OcrVariant(redLed(big, false), x, y, sx, sy,
                    2.0));
            out.add(new OcrVariant(redLedDilated(big), x, y, sx, sy,
                    2.0));
        } catch (Exception ignored) {
            // Bez druhého průchodu platí výsledek prvního.
        } finally {
            if (!base.isRecycled()) base.recycle();
        }
        return out;
    }

    /**
     * Dekóduje fotku a srovná ji podle EXIF orientace (všech
     * 8 hodnot včetně překlopení). Používá náhled i všechny
     * OCR varianty, aby fotka na výšku nebyla bokem.
     * Chyba čtení EXIF nesmí fotku zahodit – pak se použije
     * neotočená a záložní OCR průchody ji případně otočí.
     */
    private Bitmap decodeUpright(File file, int maxDim) {
        Bitmap bmp;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / sample
                    > maxDim) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            bmp = BitmapFactory.decodeFile(
                    file.getAbsolutePath(), opts);
        } catch (Exception e) {
            return null;
        }
        if (bmp == null) return null;
        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try {
            orientation = new ExifInterface(file.getAbsolutePath())
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL);
        } catch (Exception ignored) {
            // Bez EXIF se pokračuje s neotočenou fotkou.
        }
        Matrix m = exifMatrix(orientation);
        if (m == null) return bmp;
        Bitmap upright = Bitmap.createBitmap(bmp, 0, 0,
                bmp.getWidth(), bmp.getHeight(), m, true);
        if (upright != bmp) bmp.recycle();
        return upright;
    }

    /** Matice srovnání pro EXIF orientaci; null = normální. */
    private static Matrix exifMatrix(int orientation) {
        Matrix m = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                m.setScale(-1, 1);
                return m;
            case ExifInterface.ORIENTATION_ROTATE_180:
                m.setRotate(180);
                return m;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                m.setScale(1, -1);
                return m;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                m.setRotate(90);
                m.postScale(-1, 1);
                return m;
            case ExifInterface.ORIENTATION_ROTATE_90:
                m.setRotate(90);
                return m;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                m.setRotate(270);
                m.postScale(-1, 1);
                return m;
            case ExifInterface.ORIENTATION_ROTATE_270:
                m.setRotate(270);
                return m;
            default:
                return null;
        }
    }

    private static Bitmap rotateBitmap(Bitmap bmp, int degrees) {
        Matrix m = new Matrix();
        m.postRotate(degrees);
        Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0,
                bmp.getWidth(), bmp.getHeight(), m, true);
        if (rotated != bmp) bmp.recycle();
        return rotated;
    }

    /** Šedá s roztaženým kontrastem (LED číslice vs. pozadí). */
    private Bitmap contrastGray(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        int[] gray = new int[px.length];
        int min = 255, max = 0;
        for (int i = 0; i < px.length; i++) {
            int g = luminance(px[i]);
            gray[i] = g;
            if (g < min) min = g;
            if (g > max) max = g;
        }
        int range = Math.max(1, max - min);
        for (int i = 0; i < px.length; i++) {
            int g = (gray[i] - min) * 255 / range;
            px[i] = Color.rgb(g, g, g);
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    /**
     * Prahování (Otsu) s inverzí: světlé LED číslice na tmavém
     * displeji se změní na černý text na bílém, který ML Kit čte
     * nejlépe.
     */
    private Bitmap thresholdInvert(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        int[] hist = new int[256];
        int[] gray = new int[px.length];
        for (int i = 0; i < px.length; i++) {
            gray[i] = luminance(px[i]);
            hist[gray[i]]++;
        }
        long total = px.length;
        long sum = 0;
        for (int i = 0; i < 256; i++) sum += (long) i * hist[i];
        long sumB = 0, weightB = 0;
        double maxVar = -1;
        int threshold = 128;
        for (int i = 0; i < 256; i++) {
            weightB += hist[i];
            if (weightB == 0) continue;
            long weightF = total - weightB;
            if (weightF == 0) break;
            sumB += (long) i * hist[i];
            double meanB = (double) sumB / weightB;
            double meanF = (double) (sum - sumB) / weightF;
            double var = (double) weightB * weightF
                    * (meanB - meanF) * (meanB - meanF);
            if (var > maxVar) {
                maxVar = var;
                threshold = i;
            }
        }
        for (int i = 0; i < px.length; i++) {
            px[i] = gray[i] > threshold ? Color.BLACK : Color.WHITE;
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    /**
     * Izolace červeného LED displeje: skóre R - max(G,B) je
     * vysoké jen u červených číslic, bílé/zelené štítky a okolí
     * zmizí. Výsledek je tmavý text na bílém pro ML Kit;
     * hard=true tvrdé prahování, jinak plynulý kontrast.
     */
    private Bitmap redLed(Bitmap src, boolean hard) {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) {
            int r = Color.red(px[i]);
            int score = r - Math.max(Color.green(px[i]),
                    Color.blue(px[i]));
            int g;
            if (hard) {
                g = score > 55 && r > 90 ? 0 : 255;
            } else {
                g = 255 - Math.max(0, Math.min(255, score * 2));
            }
            px[i] = Color.rgb(g, g, g);
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    /**
     * Červený LED displej s dilatací segmentů (v0.10.25):
     * tvrdá izolace červené složky a zesílení tmavých pixelů
     * o okolí 3×3, dvakrát po sobě. Tenká horní příčka LED 7
     * se zesílí, takže ji ML Kit nepřečte jako 1 (Shell
     * Žitavská: 37,90 čtené 31,90 zblízka i z dálky).
     */
    private Bitmap redLedDilated(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        boolean[] ink = new boolean[px.length];
        for (int i = 0; i < px.length; i++) {
            int r = Color.red(px[i]);
            int score = r - Math.max(Color.green(px[i]),
                    Color.blue(px[i]));
            ink[i] = score > 45 && r > 80;
        }
        for (int pass = 0; pass < 2; pass++) {
            boolean[] grown = ink.clone();
            for (int y = 0; y < h; y++) {
                int row = y * w;
                for (int x = 0; x < w; x++) {
                    if (!ink[row + x]) continue;
                    for (int dy = -1; dy <= 1; dy++) {
                        int yy = y + dy;
                        if (yy < 0 || yy >= h) continue;
                        int base = yy * w;
                        for (int dx = -1; dx <= 1; dx++) {
                            int xx = x + dx;
                            if (xx >= 0 && xx < w) {
                                grown[base + xx] = true;
                            }
                        }
                    }
                }
            }
            ink = grown;
        }
        for (int i = 0; i < px.length; i++) {
            px[i] = ink[i] ? Color.BLACK : Color.WHITE;
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    private static int luminance(int color) {
        return (Color.red(color) * 299 + Color.green(color) * 587
                + Color.blue(color) * 114) / 1000;
    }

    // --------------------------------------------------------------- poloha

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLocation() {
        if (!hasLocationPermission()) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            return;
        }
        locate();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_INTRO_LOCATION) {
            // Zůstaň na stránce, ať je vidět nový zelený/červený stav;
            // dál se jde tlačítkem Pokračovat / Přeskočit.
            if (introOpen && introPermissionIndex == 0) {
                showIntroPermission(0);
            }
            return;
        }
        if (requestCode == REQ_NOTIFICATIONS) {
            boolean granted = grantResults.length > 0
                    && grantResults[0]
                            == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                enableVerifiedNotifications();
            } else {
                // Přepínač zůstává vypnutý a zpráva to říká.
                setVerifiedNotifications = false;
                settingsEditor()
                        .putBoolean("verifiedNotifications", false)
                        .apply();
                afterSettingChange();
                boolean canAskAgain = Build.VERSION.SDK_INT < 33
                        || shouldShowRequestPermissionRationale(
                                Manifest.permission.POST_NOTIFICATIONS);
                new AlertDialog.Builder(this)
                        .setTitle("Oznámení nejsou povolená")
                        .setMessage(canAskAgain
                                ? "Bez povolení oznámení nemůže "
                                        + "aplikace upozornění na "
                                        + "ověření ceny zobrazit, "
                                        + "proto zůstává vypnuté. "
                                        + "Zapnout ho můžeš znovu "
                                        + "tady v Nastavení a povolení "
                                        + "potvrdit."
                                : "Bez povolení oznámení nemůže "
                                        + "aplikace upozornění na "
                                        + "ověření ceny zobrazit, "
                                        + "proto zůstává vypnuté. "
                                        + "Povol oznámení v nastavení "
                                        + "telefonu: Nastavení → "
                                        + "Aplikace → Ceny u pumpy → "
                                        + "Oznámení. Pak přepínač "
                                        + "zapni znovu.")
                        .setPositiveButton("Rozumím", null)
                        .show();
            }
            return;
        }
        if (requestCode != REQ_LOCATION) return;
        for (int r : grantResults) {
            if (r == PackageManager.PERMISSION_GRANTED) {
                locate();
                return;
            }
        }
        locationFeedbackPending = false;
        toast("Poloha nebyla povolena. Bez polohy nelze zadat cenu.");
        updateEntryGate();
        refreshList();
    }

    private void locate() {
        Location best = null;
        String[] providers = {LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER};
        for (String provider : providers) {
            try {
                Location loc = locationManager.getLastKnownLocation(provider);
                if (loc != null && (best == null || loc.getTime() > best.getTime())) {
                    best = loc;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        final Location lastKnown = best;
        if (lastKnown != null
                && System.currentTimeMillis() - lastKnown.getTime() < 2 * 60 * 1000) {
            onLocationFound(lastKnown);
            return;
        }

        pendingListener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                stopPendingListener();
                onLocationFound(location);
            }
        };
        boolean anyProvider = false;
        for (String provider : providers) {
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.requestLocationUpdates(provider, 0, 0,
                            pendingListener, Looper.getMainLooper());
                    anyProvider = true;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        if (!anyProvider) {
            if (lastKnown != null) {
                onLocationFound(lastKnown);
            } else {
                locationFeedbackPending = false;
                sendNotice("Současná poloha", "Poloha není dostupná. Je zapnuté určování polohy v telefonu?", C_ORANGE, 8000);
                refreshList();
            }
            return;
        }
        handler.postDelayed(() -> {
            if (pendingListener != null) {
                stopPendingListener();
                if (lastKnown != null) {
                    onLocationFound(lastKnown);
                } else {
                    locationFeedbackPending = false;
                    sendNotice("Současná poloha", "Polohu se nepodařilo zjistit včas. Zkus to venku znovu.", C_ORANGE, 8000);
                    refreshList();
                }
            }
        }, 12000);
    }

    private void stopPendingListener() {
        if (pendingListener != null) {
            try {
                locationManager.removeUpdates(pendingListener);
            } catch (Exception ignored) {
            }
            pendingListener = null;
        }
    }

    private void onLocationFound(Location location) {
        currentLocation = location;
        updateDistances();
        downloadCommunityAround();
        if (pendingOcrPrices != null && ePriceBox != null
                && entryAllowedNow()) {
            applyOcrPrices(pendingOcrPrices);
            pendingOcrPrices = null;
            sendNotice("Ceny z fotografie vyplněny",
                    "Ceny z fotografie vyplněny – prosím zkontroluj je.",
                    C_GREEN, 6000);
        }
        updateEntryGate();
        refreshList();
        if (locationFeedbackPending) {
            locationFeedbackPending = false;
            if (stationList != null) stationList.setSelection(0);
            String nearest = displayedStations.isEmpty() ? ""
                    : " Nejbližší stanice: "
                            + displayedStations.get(0).name + " ("
                            + formatDistance(
                                    displayedStations.get(0).distanceM)
                            + ").";
            sendNotice("Současná poloha",
                    "Poloha zjištěna. Seznam Moje okolí je "
                            + "seřazený podle vzdálenosti od tebe."
                            + nearest, 0xFF66BB6A, 7000);
        }
        if (mapOpen) {
            if (mapPendingRecenter) {
                mapPendingRecenter = false;
                mapCenterLat = location.getLatitude();
                mapCenterLon = location.getLongitude();
                if (mapZoom < 12) mapZoom = 13;
            }
            if (mapView != null) mapView.invalidate();
            updateMapCard();
        }
        if (mapPickerOpen) {
            if (mapPickerPendingRecenter) {
                mapPickerPendingRecenter = false;
                if (pickerMapView != null) {
                    pickerMapView.setCenter(location.getLatitude(),
                            location.getLongitude(),
                            Math.max(pickerMapView.zoom, 14));
                }
                pickerPointChanged();
            } else if (pickerMapView != null) {
                pickerMapView.invalidate();
            }
        }
        if (routePendingLocation) {
            routePendingLocation = false;
            startRouteSearch();
        }
        if (detailStation != null) showStationDetail(detailStation);
    }

    // ------------------------------------------------- offline databáze ČR

    private void loadStationsAsync() {
        new Thread(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(new GZIPInputStream(
                                getAssets().open(STATIONS_ASSET)),
                                StandardCharsets.UTF_8))) {
                    char[] buf = new char[16384];
                    int n;
                    while ((n = reader.read(buf)) > 0) sb.append(buf, 0, n);
                }
                JSONObject root = new JSONObject(sb.toString());
                JSONArray arr = root.getJSONArray("stations");
                List<Station> loaded = new ArrayList<>(arr.length());
                for (int i = 0; i < arr.length(); i++) {
                    JSONArray r = arr.getJSONArray(i);
                    Station st = new Station();
                    st.id = r.optString(0);
                    st.source = "openstreetmap";
                    st.name = r.optString(1);
                    st.brand = r.optString(2);
                    st.lat = r.optDouble(3);
                    st.lon = r.optDouble(4);
                    st.address = r.optString(5);
                    st.openingHours = r.optString(6);
                    st.fuels = Fuels.normalizeCsv(r.optString(7));
                    st.services = r.optString(8);
                    st.distanceM = -1;
                    captureBase(st);
                    applyOverride(st);
                    loaded.add(st);
                }
                runOnUiThread(() -> {
                    allStations.clear();
                    allStations.addAll(loaded);
                    mergeCachedCommunityStations();
                    mergeManualStations();
                    stationsLoaded = true;
                    mapIndex = null;
                    updateDistances();
                    refreshList();
                    if (mapOpen) {
                        if (mapView != null) mapView.invalidate();
                        updateMapCard();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    stationsError = e.getMessage();
                    refreshList();
                });
            }
        }).start();
    }

    private static String normalize(String txt) {
        if (txt == null) return "";
        String n = Normalizer.normalize(txt, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static double haversineM(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    // -------------------------------------- komunitní ceny (v0.9.0)
    // Server cenyupumpy.aplikacemarek.workers.dev, do dokončení
    // přechodu záložně polakmarek75 (Cloudflare Workers + D1,
    // výběr adresy CommunityHttp). Anonymní zařízení: token jen v soukromém
    // úložišti aplikace, nikdy se nezobrazuje ani neloguje.
    // Vypnutý přepínač = žádná síťová komunikace se serverem.

    private String pricesSourceLabel() {
        return setCommunity ? "Ceny: komunita + telefon"
                : "Ceny z tohoto telefonu";
    }

    /** Popisek stavu ceny (v0.10.22): neověřená / nepřijatá
     *  komunitou / čeká na odeslání / jen v telefonu; u ověřené
     *  prázdný. Platí pro komunitní i vlastní místní cenu. */
    private static String priceStatusLabel(LocalPrice lp) {
        CommunityLogic.Price p = new CommunityLogic.Price(
                lp.price, lp.currency, lp.timestamp, lp.community);
        p.unverified = lp.unverified;
        p.localStatus = lp.localStatus;
        return CommunityLogic.priceStatusLabel(p);
    }

    private static String sourceAgeLabel(LocalPrice lp) {
        String status = priceStatusLabel(lp);
        return ageLabel(lp.timestamp)
                + (lp.community ? " · komunita" : "")
                + (status.isEmpty() ? "" : " · " + status);
    }

    private File communityCacheFile() {
        return new File(getFilesDir(), "community_cache.json");
    }

    private File uploadQueueFile() {
        return new File(getFilesDir(), "upload_queue.json");
    }

    private String readWholeFile(File f) {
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

    private void writeWholeFile(File f, String content) {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // Cache/fronta se příště vytvoří znovu; místní záznam
            // v records.json tím není dotčený.
        }
    }

    private void loadCommunityCache() {
        String json = readWholeFile(communityCacheFile());
        if (json == null) return;
        try {
            JSONObject root = new JSONObject(json);
            communityFetchedAt = root.optLong("fetchedAt");
            parseCommunityPrices(root.optJSONArray("prices"));
        } catch (Exception ignored) {
        }
    }

    private void persistCommunityCache() {
        try {
            JSONArray arr = new JSONArray();
            synchronized (communityPrices) {
                // Ověřené i neověřené kandidáty; příznak
                // unverified je při načtení zase rozdělí.
                List<Map.Entry<String, LocalPrice>> all =
                        new ArrayList<>(communityPrices.entrySet());
                all.addAll(communityUnverifiedPrices.entrySet());
                for (Map.Entry<String, LocalPrice> e : all) {
                    LocalPrice lp = e.getValue();
                    String[] parts = e.getKey().split("\\|", 2);
                    JSONObject o = new JSONObject();
                    o.put("station_id", parts[0]);
                    o.put("fuel", parts.length > 1 ? parts[1] : "");
                    o.put("price", lp.price);
                    o.put("currency", lp.currency);
                    o.put("reported_at", lp.timestamp / 1000);
                    o.put("report_id", lp.reportId);
                    o.put("confirms", lp.confirms);
                    o.put("flags", lp.flags);
                    o.put("confidence", lp.confidence);
                    o.put("stale", lp.stale);
                    o.put("unverified", lp.unverified);
                    arr.put(o);
                }
            }
            JSONObject root = new JSONObject();
            root.put("fetchedAt", communityFetchedAt);
            root.put("prices", arr);
            writeWholeFile(communityCacheFile(), root.toString());
        } catch (Exception ignored) {
        }
    }

    /**
     * Sloučí stažené ceny do cache; vrací true, když se něco
     * změnilo. Server (0.4.2) posílá pro stanici+palivo
     * nejnovější ověřenou i neověřenou cenu – jako zvláštní
     * položky s příznakem verified/unverified, případně pole
     * verified_price / unverified_price v jedné položce;
     * obojí se tu defensivně rozdělí na dva kandidáty
     * (ověřená do communityPrices, neověřená do
     * communityUnverifiedPrices) a aktuální z nich vybírá
     * až zobrazení podle přednosti ověřené ceny (v0.10.21).
     */
    private boolean parseCommunityPrices(JSONArray arr) {
        if (arr == null) return false;
        boolean changed = false;
        synchronized (communityPrices) {
            Set<String> touched = new HashSet<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String sid = o.optString("station_id");
                String fuel = Fuels.normalizeCode(o.optString("fuel"));
                if (sid.isEmpty() || !Fuels.isKnown(fuel)) continue;
                String currency = o.optString("currency", "CZK");
                boolean splitFields = o.has("verified_price")
                        || o.has("unverified_price");
                if (splitFields) {
                    if (o.has("verified_price")) {
                        changed |= putCommunityCandidate(sid, fuel,
                                o.optDouble("verified_price"), currency,
                                o.optLong("verified_reported_at",
                                        o.optLong("reported_at")),
                                o.optLong("verified_report_id",
                                        o.optLong("report_id")),
                                o, false,
                                o.has("verified_stale")
                                        ? o.optBoolean("verified_stale")
                                        : o.optBoolean("stale"));
                        touched.add(sid + "|" + fuel);
                    }
                    if (o.has("unverified_price")) {
                        changed |= putCommunityCandidate(sid, fuel,
                                o.optDouble("unverified_price"), currency,
                                o.optLong("unverified_reported_at",
                                        o.optLong("reported_at")),
                                o.optLong("unverified_report_id"),
                                o, true,
                                o.has("unverified_stale")
                                        ? o.optBoolean("unverified_stale")
                                        : o.optBoolean("stale"));
                        touched.add(sid + "|" + fuel);
                    }
                } else {
                    // Starý server pole neposílá = ověřená cena.
                    boolean unverified = o.has("unverified")
                            ? o.optBoolean("unverified")
                            : o.has("verified")
                                    && !o.optBoolean("verified");
                    changed |= putCommunityCandidate(sid, fuel,
                            o.optDouble("price"), currency,
                            o.optLong("reported_at"),
                            o.optLong("report_id"), o, unverified,
                            o.optBoolean("stale"));
                    touched.add(sid + "|" + fuel);
                }
            }
            // Překonaná neověřená (ověřená je stejně nová nebo
            // novější, případně totéž hlášení mezitím ověřené)
            // se zahodí, aby v detailu nevisela jako čekající.
            for (String key : touched) {
                LocalPrice verified = communityPrices.get(key);
                LocalPrice unverified =
                        communityUnverifiedPrices.get(key);
                if (verified != null && unverified != null
                        && (verified.timestamp >= unverified.timestamp
                                || (verified.reportId > 0
                                        && verified.reportId
                                                == unverified.reportId))) {
                    communityUnverifiedPrices.remove(key);
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** Uloží kandidáta do mapy podle ověření; v mapě zůstává
     *  nejnovější. Volá se pod zámkem communityPrices. */
    private boolean putCommunityCandidate(String sid, String fuel,
            double price, String currency, long reportedAtSec,
            long reportId, JSONObject source, boolean unverified,
            boolean stale) {
        if (!CommunityLogic.validUploadPrice(price, currency)) {
            return false;
        }
        LocalPrice lp = new LocalPrice();
        lp.price = price;
        lp.label = fuelLabel(fuel);
        lp.currency = currency;
        lp.timestamp = reportedAtSec * 1000L;
        lp.community = true;
        lp.reportId = reportId;
        lp.confirms = source.optInt("confirms");
        lp.flags = source.optInt("flags");
        lp.confidence = source.optDouble("confidence");
        lp.stale = stale;
        lp.unverified = unverified;
        Map<String, LocalPrice> map = unverified
                ? communityUnverifiedPrices : communityPrices;
        String key = sid + "|" + fuel;
        LocalPrice old = map.get(key);
        if (old == null || lp.timestamp >= old.timestamp) {
            map.put(key, lp);
            return true;
        }
        return false;
    }

    private void loadUploadQueue() {
        String json = readWholeFile(uploadQueueFile());
        if (json == null) return;
        try {
            synchronized (queueLock) {
                uploadQueue = new JSONArray(json);
            }
        } catch (Exception ignored) {
        }
    }

    private void persistUploadQueueLocked() {
        // Drž frontu rozumně malou: odeslané/odmítnuté starší
        // položky nad 200 se zahodí (místní záznam zůstává).
        while (uploadQueue.length() > 200) {
            JSONArray trimmed = new JSONArray();
            for (int i = 1; i < uploadQueue.length(); i++) {
                trimmed.put(uploadQueue.opt(i));
            }
            uploadQueue = trimmed;
        }
        writeWholeFile(uploadQueueFile(), uploadQueue.toString());
    }

    /**
     * Zařadí právě uložené ceny do fronty k odeslání. Volá se jen
     * při zapnuté komunitě; bez ID stanice z databáze server cenu
     * přijmout nemůže, položka se označí jako neodeslaná s důvodem.
     */
    private int enqueueUploads(String stationId, String stationName,
                               Map<String, Double> prices, String currency,
                               long nowMs, double lat, double lon) {
        if (!setCommunity) return 0;
        int added = 0;
        synchronized (queueLock) {
            for (Map.Entry<String, Double> e : prices.entrySet()) {
                String key = CommunityLogic.queueKey(
                        stationId, e.getKey(), e.getValue(), nowMs);
                boolean exists = false;
                for (int i = 0; i < uploadQueue.length(); i++) {
                    JSONObject q = uploadQueue.optJSONObject(i);
                    if (q != null && key.equals(q.optString("key"))) {
                        exists = true;
                        break;
                    }
                }
                if (exists) continue;
                try {
                    JSONObject q = new JSONObject();
                    q.put("key", key);
                    q.put("stationId", stationId);
                    q.put("stationName", stationName);
                    q.put("fuel", e.getKey());
                    q.put("price", e.getValue());
                    q.put("currency", currency);
                    q.put("clientTs", nowMs);
                    q.put("lat", lat);
                    q.put("lon", lon);
                    q.put("attempts", 0);
                    if (stationId == null || stationId.isEmpty()) {
                        q.put("status", "rejected");
                        q.put("error", "unknown_station");
                    } else {
                        q.put("status", "pending");
                    }
                    uploadQueue.put(q);
                    if ("pending".equals(q.optString("status"))) added++;
                    else persistUploadQueueLocked();
                } catch (JSONException ignored) {
                }
            }
            if (added > 0) persistUploadQueueLocked();
        }
        return added;
    }

    /** Stav odeslání záznamu do historie; prázdné = bez komunity. */
    private String queueStatusForRecord(long recordTs) {
        int sent = 0, pending = 0, rejected = 0, awaiting = 0;
        String reason = "";
        synchronized (queueLock) {
            for (int i = 0; i < uploadQueue.length(); i++) {
                JSONObject q = uploadQueue.optJSONObject(i);
                if (q == null || q.optLong("clientTs") != recordTs) continue;
                String st = q.optString("status");
                if ("sent".equals(st)) sent++;
                else if ("pending".equals(st)
                        && q.optBoolean("awaitingConfirmation")) awaiting++;
                else if ("pending".equals(st)) pending++;
                else if ("rejected".equals(st)) {
                    rejected++;
                    reason = CommunityLogic.czechError(
                            q.optString("error"), q.optInt("distanceM"));
                }
            }
        }
        if (sent + pending + rejected + awaiting == 0) return "";
        StringBuilder sb = new StringBuilder("Komunita: ");
        List<String> parts = new ArrayList<>();
        if (sent > 0) parts.add("odesláno " + sent);
        if (pending > 0) parts.add("čeká na odeslání " + pending);
        if (awaiting > 0) {
            parts.add("čeká na potvrzení ceny " + awaiting);
        }
        if (rejected > 0) {
            parts.add("neodesláno " + rejected
                    + (reason.isEmpty() ? "" : " (" + reason + ")"));
        }
        return sb.append(String.join(", ", parts)).toString();
    }

    private String queueSummary() {
        int pending = 0, sent = 0, rejected = 0;
        synchronized (queueLock) {
            for (int i = 0; i < uploadQueue.length(); i++) {
                JSONObject q = uploadQueue.optJSONObject(i);
                if (q == null) continue;
                String st = q.optString("status");
                if ("pending".equals(st)) pending++;
                else if ("sent".equals(st)) sent++;
                else if ("rejected".equals(st)) rejected++;
            }
        }
        int pendingEdits = 0;
        int pendingReports = 0;
        synchronized (queueLock) {
            for (int i = 0; i < contentReportQueue.length(); i++) {
                JSONObject q = contentReportQueue.optJSONObject(i);
                if (q != null && "pending".equals(q.optString("status"))) {
                    pendingReports++;
                }
            }
            for (int i = 0; i < editQueue.length(); i++) {
                JSONObject q = editQueue.optJSONObject(i);
                if (q != null && "pending".equals(q.optString("status"))) {
                    pendingEdits++;
                }
            }
            for (int i = 0; i < stationQueue.length(); i++) {
                JSONObject q = stationQueue.optJSONObject(i);
                if (q != null && "pending".equals(q.optString("status"))) {
                    pendingEdits++;
                }
            }
        }
        if (!setCommunity) return "vypnuto";
        String reportPart = pendingReports > 0
                ? ", " + pendingReports + " hlášení" : "";
        if (pendingEdits > 0) {
            return "čeká " + pendingEdits + " úprav/stanic na odeslání"
                    + (pending > 0 ? ", " + pending + " cen" : "")
                    + reportPart;
        }
        if (pending > 0) {
            return "čeká " + pending + " cen na odeslání" + reportPart;
        }
        if (pendingReports > 0) {
            return "čeká " + pendingReports + " hlášení na odeslání";
        }
        if (sent > 0) return "odesláno " + sent + " cen"
                + (rejected > 0 ? ", neodesláno " + rejected : "");
        return "zatím nic neodesláno";
    }

    private Set<Long> ownReportIds() {
        Set<Long> ids = new HashSet<>();
        synchronized (queueLock) {
            for (int i = 0; i < uploadQueue.length(); i++) {
                JSONObject q = uploadQueue.optJSONObject(i);
                if (q != null && q.optLong("reportId") > 0) {
                    ids.add(q.optLong("reportId"));
                }
            }
        }
        return ids;
    }

    /** HTTP JSON požadavek; vrací {kód, tělo}. Jen z pozadí.
     *  Adresu (starou, po přechodu subdomény novou) vybírá
     *  CommunityHttp; token zařízení na novou adresu jde až
     *  po ověření /v1/health. Ne-JSON odpověď = kód 0 jako
     *  dosud (fronta to zkusí později). */
    private Object[] httpJson(String method, String path, JSONObject body,
                              String token) {
        Map<String, String> headers = null;
        if (token != null && !token.isEmpty()) {
            headers = new LinkedHashMap<>();
            headers.put("Authorization", "Bearer " + token);
        }
        CommunityHttp.Result res = CommunityHttp.request(this,
                method, path, body == null ? null : body.toString(),
                headers, "CenyUPumpy/0.9.8 Android");
        try {
            JSONObject json = res.body.isEmpty() ? new JSONObject()
                    : new JSONObject(res.body);
            return new Object[]{res.code, json};
        } catch (JSONException e) {
            return new Object[]{0, new JSONObject()};
        }
    }

    /** Token anonymního zařízení; při prvním použití registruje. */
    private String communityToken(boolean forceRegister) {
        SharedPreferences p = getSharedPreferences("community",
                MODE_PRIVATE);
        String token = p.getString("token", "");
        if (!forceRegister && token != null && !token.isEmpty()) {
            return token;
        }
        Object[] res = httpJson("POST", "/v1/devices",
                new JSONObject(), null);
        if ((Integer) res[0] == 201) {
            token = ((JSONObject) res[1]).optString("token");
            if (!token.isEmpty()) {
                p.edit().putString("token", token).apply();
                return token;
            }
        }
        return "";
    }

    /** Odešle čekající ceny z fronty (pozadí, bez blokování UI). */
    private void processUploadQueue() {
        if (!setCommunity || uploading) return;
        uploading = true;
        new Thread(() -> {
            int sent = 0, rejected = 0, sentUnverified = 0;
            String rejectReason = "";
            try {
                String token = communityToken(false);
                boolean reregistered = false;
                while (true) {
                    JSONObject item = null;
                    synchronized (queueLock) {
                        for (int i = 0; i < uploadQueue.length(); i++) {
                            JSONObject q = uploadQueue.optJSONObject(i);
                            if (q != null && "pending".equals(
                                    q.optString("status"))
                                    && !q.optBoolean(
                                            "awaitingConfirmation")
                                    && !q.optString("stationId")
                                            .startsWith("local:")) {
                                item = q;
                                break;
                            }
                        }
                    }
                    if (item == null) break;
                    if (token.isEmpty()) break; // offline, zkusí se příště
                    JSONObject body = new JSONObject();
                    body.put("station_id", item.optString("stationId"));
                    body.put("fuel", item.optString("fuel"));
                    body.put("price", item.optDouble("price"));
                    body.put("currency", item.optString("currency", "CZK"));
                    body.put("client_ts", item.optLong("clientTs") / 1000);
                    body.put("lat", item.optDouble("lat"));
                    body.put("lon", item.optDouble("lon"));
                    if (item.optBoolean("confirmPlausible")) {
                        body.put("confirm_plausible", true);
                    }
                    Object[] res = httpJson("POST", "/v1/reports", body,
                            token);
                    int code = (Integer) res[0];
                    JSONObject resp = (JSONObject) res[1];
                    CommunityLogic.UploadOutcome outcome =
                            CommunityLogic.uploadOutcome(code);
                    if (outcome
                            == CommunityLogic.UploadOutcome.REREGISTER
                            && !reregistered) {
                        reregistered = true;
                        token = communityToken(true);
                        if (!token.isEmpty()) continue;
                        break;
                    }
                    boolean needsConfirmation = code == 422
                            && resp.optBoolean("needs_confirmation");
                    synchronized (queueLock) {
                        item.put("attempts", item.optInt("attempts") + 1);
                        if (outcome
                                == CommunityLogic.UploadOutcome.SENT) {
                            item.put("status", "sent");
                            item.put("reportId", resp.optLong("id"));
                            item.put("unverified",
                                    resp.optBoolean("unverified"));
                            // Upozornění na ověření ceny: zapamatuj
                            // si čerstvé hlášení hned, aby ověření
                            // před příští kontrolou oznámilo.
                            VerifiedPriceNotifier.markReportState(
                                    MainActivity.this,
                                    resp.optLong("id"),
                                    resp.optBoolean("unverified"));
                            item.remove("error");
                            item.remove("awaitingConfirmation");
                            sent++;
                            if (resp.optBoolean("unverified")) {
                                sentUnverified++;
                            }
                        } else if (needsConfirmation) {
                            // Cena 30–50 % od běžné ceny: server ji
                            // zatím nepřijal, uživatel ji musí
                            // výslovně potvrdit v dialogu (nebo
                            // opravit). Položka zůstává pending.
                            item.put("awaitingConfirmation", true);
                            item.put("referencePrice",
                                    resp.optDouble("reference_price"));
                            item.put("diffPercent",
                                    resp.optDouble("diff_percent"));
                        } else if (outcome
                                == CommunityLogic.UploadOutcome.REJECTED) {
                            item.put("status", "rejected");
                            String reason = resp.optString("reason");
                            item.put("error", reason.isEmpty()
                                    ? resp.optString("error") : reason);
                            item.put("distanceM",
                                    resp.optInt("distance_m"));
                            rejected++;
                            rejectReason = CommunityLogic.czechError(
                                    item.optString("error"),
                                    resp.optInt("distance_m"));
                        }
                        persistUploadQueueLocked();
                    }
                    if (outcome == CommunityLogic.UploadOutcome.RETRY) {
                        break; // síť/limit: zbytek počká na příště
                    }
                }
            } catch (Exception ignored) {
            } finally {
                uploading = false;
            }
            final int sentF = sent, rejectedF = rejected;
            final int sentUnverifiedF = sentUnverified;
            final String reasonF = rejectReason;
            handler.post(() -> {
                // Stav vlastních cen se změnil (přijato / neověřená
                // / odmítnuto) – přepočítej mapy, ať seznam hned
                // ukazuje správnou aktuální cenu i popisek.
                rebuildPriceMaps();
                refreshHistoryLabels();
                if (sentF > 0) {
                    sendNotice("Odesláno do komunity",
                            sentF + (sentF == 1
                                    ? " cena byla přijata."
                                    : " cen bylo přijato.")
                                    + (sentUnverifiedF > 0
                                            ? " Z toho " + sentUnverifiedF
                                                    + " jako neověřená"
                                                    + " – čeká na"
                                                    + " potvrzení."
                                            : ""),
                            C_GREEN, 6000);
                    downloadCommunityPrices(null, true);
                }
                showNextPlausibilityDialog();
                if (rejectedF > 0) {
                    sendNotice("Komunita cenu nepřijala",
                            "Důvod: " + reasonF + ".\n\n"
                                    + "Záznam zůstává uložený "
                                    + "v tomto telefonu.", C_ORANGE, 8000);
                }
                refreshList();
            });
        }).start();
    }

    /**
     * Dialog kontroly věrohodnosti (server 0.3.0): cena se liší
     * o 30–50 % od běžné ceny, server ji zatím nepřijal. Uživatel
     * ji buď výslovně potvrdí (odešle se znovu s potvrzením a
     * uloží se jako neověřená), nebo opraví (do komunity se
     * neodešle, záznam v telefonu zůstává). Dialog je před
     * uložením do komunity; hlášení o odeslání dál nemají
     * potvrzovací tlačítko.
     */
    private void showNextPlausibilityDialog() {
        if (plausibilityDialogOpen || isFinishing()) return;
        JSONObject item = null;
        synchronized (queueLock) {
            for (int i = 0; i < uploadQueue.length(); i++) {
                JSONObject q = uploadQueue.optJSONObject(i);
                if (q != null && "pending".equals(q.optString("status"))
                        && q.optBoolean("awaitingConfirmation")) {
                    item = q;
                    break;
                }
            }
        }
        if (item == null) return;
        final JSONObject target = item;
        String fuel = fuelLabel(item.optString("fuel"));
        String currency = item.optString("currency", "CZK");
        String unit = "EUR".equals(currency) ? " €" : " Kč";
        double price = item.optDouble("price");
        double reference = item.optDouble("referencePrice");
        double diff = item.optDouble("diffPercent");
        if (diff <= 0) {
            diff = CommunityLogic.diffPercent(price, reference);
        }
        String stationName = item.optString("stationName");
        plausibilityDialogOpen = true;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Zkontroluj cenu")
                .setMessage(fuel + " za "
                        + PriceParser.formatPrice(price) + unit
                        + (stationName.isEmpty()
                                ? "" : " (" + stationName + ")")
                        + " se liší o "
                        + CommunityLogic.formatPercent(diff)
                        + " od běžné ceny "
                        + PriceParser.formatPrice(reference) + unit
                        + ".\n\nJe zadaná cena správná? "
                        + "Po potvrzení se uloží jako neověřená "
                        + "a bude čekat na potvrzení dalším "
                        + "uživatelem.")
                .setPositiveButton("Cena je správná", (d, w) -> {
                    plausibilityDialogOpen = false;
                    synchronized (queueLock) {
                        try {
                            target.put("confirmPlausible", true);
                            target.remove("awaitingConfirmation");
                        } catch (JSONException ignored) {
                        }
                        persistUploadQueueLocked();
                    }
                    refreshHistoryLabels();
                    processUploadQueue();
                })
                .setNegativeButton("Opravit cenu", (d, w) -> {
                    plausibilityDialogOpen = false;
                    synchronized (queueLock) {
                        try {
                            target.put("status", "rejected");
                            target.put("error",
                                    "price_needs_confirmation");
                            target.remove("awaitingConfirmation");
                        } catch (JSONException ignored) {
                        }
                        persistUploadQueueLocked();
                    }
                    refreshHistoryLabels();
                    sendNotice("Cena neodeslána do komunity",
                            "Oprav cenu a ulož ji znovu. Záznam "
                                    + "zůstává uložený v tomto "
                                    + "telefonu.",
                            C_ORANGE, 8000);
                    showNextPlausibilityDialog();
                })
                .setOnDismissListener(d -> {
                    plausibilityDialogOpen = false;
                })
                .create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        styleDialog(dialog);
    }

    /**
     * Stáhne komunitní ceny; bbox null = všechny nejnovější
     * (server vrací max 2000), jinak jen výřez. Throttling 10 min
     * pro stejný dotaz, force ho obejde.
     */
    private void downloadCommunityPrices(double[] bbox, boolean force) {
        if (!setCommunity || downloading) return;
        String key = bbox == null ? "all"
                : CommunityLogic.bboxParam(bbox);
        long now = System.currentTimeMillis();
        if (!force && key.equals(lastDownloadKey)
                && now - lastDownloadMs < 10 * 60 * 1000L) {
            return;
        }
        lastDownloadKey = key;
        lastDownloadMs = now;
        downloading = true;
        new Thread(() -> {
            try {
                String path = "/v1/prices" + (bbox == null ? ""
                        : "?bbox=" + URLEncoder.encode(
                                CommunityLogic.bboxParam(bbox), "UTF-8"));
                Object[] res = httpJson("GET", path, null, null);
                if ((Integer) res[0] == 200) {
                    boolean changed = parseCommunityPrices(
                            ((JSONObject) res[1]).optJSONArray("prices"));
                    communityFetchedAt = System.currentTimeMillis();
                    persistCommunityCache();
                    if (changed) {
                        handler.post(() -> {
                            refreshList();
                            if (mapView != null) mapView.invalidate();
                            updateMapCard();
                        });
                    }
                }
            } catch (Exception ignored) {
            } finally {
                downloading = false;
            }
        }).start();
    }

    private void downloadCommunityAround() {
        if (!setCommunity || currentLocation == null) return;
        double lat = currentLocation.getLatitude();
        double lon = currentLocation.getLongitude();
        long now = System.currentTimeMillis();
        if (lastAroundLat != 0 && now - lastAroundMs < 10 * 60 * 1000L
                && haversineM(lat, lon, lastAroundLat, lastAroundLon)
                        < 10000) {
            return;
        }
        lastAroundLat = lat;
        lastAroundLon = lon;
        lastAroundMs = now;
        double[] bbox = CommunityLogic.bboxAround(lat, lon, 25);
        downloadCommunityPrices(bbox, false);
        downloadStationEdits(bbox, false);
    }

    private void downloadCommunityRoute() {
        if (!setCommunity || routeStations.isEmpty()) return;
        String key = routeSummary + "|" + routeStations.size();
        if (key.equals(lastRouteDownloadKey)) return;
        lastRouteDownloadKey = key;
        double minLat = 90, maxLat = -90, minLon = 180, maxLon = -180;
        for (Station st : routeStations) {
            minLat = Math.min(minLat, st.lat);
            maxLat = Math.max(maxLat, st.lat);
            minLon = Math.min(minLon, st.lon);
            maxLon = Math.max(maxLon, st.lon);
        }
        double[] bbox = CommunityLogic.bboxOf(
                minLat, minLon, maxLat, maxLon, setCorridorKm + 2);
        downloadCommunityPrices(bbox, false);
        downloadStationEdits(bbox, false);
    }

    /** Ceny jedné stanice pro detail (throttling 5 min na stanici). */
    private void downloadStationPrices(final Station st) {
        if (!setCommunity || st.id == null || st.id.isEmpty()
                || st.id.startsWith("local:")) return;
        long now = System.currentTimeMillis();
        Long last = stationDownloadMs.get(st.id);
        if (last != null && now - last < 5 * 60 * 1000L) return;
        stationDownloadMs.put(st.id, now);
        new Thread(() -> {
            try {
                Object[] res = httpJson("GET", "/v1/stations/"
                        + URLEncoder.encode(st.id, "UTF-8") + "/prices",
                        null, null);
                if ((Integer) res[0] == 200) {
                    boolean changed = parseCommunityPrices(
                            ((JSONObject) res[1]).optJSONArray("prices"));
                    communityFetchedAt = System.currentTimeMillis();
                    persistCommunityCache();
                    if (changed) {
                        handler.post(() -> {
                            refreshList();
                            if (detailStation != null
                                    && st.id.equals(detailStation.id)) {
                                showStationDetail(detailStation);
                            }
                        });
                    }
                }
            } catch (Exception ignored) {
            }
        }).start();
    }


    // --------------------------------- úpravy a nové stanice (v0.9.8)
    // ODESLAT v detailu pošle úpravu na server (fronta jako u cen),
    // stažené úpravy a komunitní stanice se skládají nad offline
    // databázi v applyOverride. Vypnutá komunita = žádná synchronizace.

    private File stationEditsCacheFile() {
        return new File(getFilesDir(), "station_edits_cache.json");
    }

    private File communityStationsCacheFile() {
        return new File(getFilesDir(), "community_stations_cache.json");
    }

    private File editQueueFile() {
        return new File(getFilesDir(), "edit_queue.json");
    }

    private File stationQueueFile() {
        return new File(getFilesDir(), "station_queue.json");
    }

    private File manualStationsFile() {
        return new File(getFilesDir(), "manual_stations.json");
    }

    private void loadStationEditsCache() {
        String json = readWholeFile(stationEditsCacheFile());
        if (json == null) return;
        try {
            JSONArray arr = new JSONArray(json);
            synchronized (communityEdits) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null && !o.optString("stationId").isEmpty()) {
                        communityEdits.put(o.optString("stationId"), o);
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void persistStationEditsCache() {
        try {
            JSONArray arr = new JSONArray();
            synchronized (communityEdits) {
                for (JSONObject o : communityEdits.values()) arr.put(o);
            }
            writeWholeFile(stationEditsCacheFile(), arr.toString());
        } catch (Exception ignored) {
        }
    }

    private void loadEditQueues() {
        try {
            String e = readWholeFile(editQueueFile());
            if (e != null) editQueue = new JSONArray(e);
        } catch (Exception ignored) {
        }
        try {
            String s = readWholeFile(stationQueueFile());
            if (s != null) stationQueue = new JSONArray(s);
        } catch (Exception ignored) {
        }
    }

    private void persistEditQueuesLocked() {
        writeWholeFile(editQueueFile(), editQueue.toString());
        writeWholeFile(stationQueueFile(), stationQueue.toString());
    }

    private static JSONArray csvToJsonArray(String csv) {
        JSONArray arr = new JSONArray();
        if (csv != null) {
            for (String part : csv.split(",")) {
                String v = part.trim();
                if (!v.isEmpty()) arr.put(v);
            }
        }
        return arr;
    }

    /** Pole úpravy stanice pro server z aktuálního zobrazení detailu. */
    private JSONObject stationEditFields(Station st) throws JSONException {
        JSONObject f = new JSONObject();
        f.put("name", st.name);
        f.put("brand", st.brand);
        f.put("address", st.address);
        f.put("opening_hours", st.openingHours);
        if (st.fuelsEdited) f.put("fuels", csvToJsonArray(st.fuels));
        if (st.servicesEdited) {
            f.put("services", csvToJsonArray(st.services));
        }
        return f;
    }

    /**
     * Potvrzení úpravy tlačítkem ODESLAT (nebo Uložit při zpět):
     * uloží místně a při zapnuté komunitě zařadí k odeslání.
     */
    private void confirmStationEdit(Station st) {
        saveOverride(st, true);
        if (!setCommunity) {
            sendNotice("Úpravy stanice",
                    "Úpravy uloženy jen do tohoto telefonu.",
                    C_GREEN, 6000);
            return;
        }
        if (st.id == null || st.id.isEmpty()) {
            sendNotice("Úpravy stanice",
                    "Stanice není v komunitní databázi, "
                            + "úpravy odeslat nelze.",
                    C_ORANGE, 7000);
            return;
        }
        try {
            JSONObject fields = stationEditFields(st);
            synchronized (queueLock) {
                JSONObject item = null;
                for (int i = 0; i < editQueue.length(); i++) {
                    JSONObject q = editQueue.optJSONObject(i);
                    if (q != null && st.id.equals(q.optString("stationId"))
                            && "pending".equals(q.optString("status"))) {
                        item = q;
                        break;
                    }
                }
                if (item == null) {
                    item = new JSONObject();
                    item.put("stationId", st.id);
                    item.put("status", "pending");
                    item.put("attempts", 0);
                    editQueue.put(item);
                }
                item.put("fields", fields);
                item.put("clientTs", System.currentTimeMillis());
                persistEditQueuesLocked();
            }
        } catch (JSONException ignored) {
        }
        sendNotice("Úpravy stanice",
                st.id.startsWith("local:")
                        ? "Úpravy odešlu do komunity, až bude "
                                + "stanice na serveru vytvořená."
                        : "Odesílám úpravy do komunity…",
                C_GREEN, 5000);
        processStationQueue();
        processEditQueue();
    }

    private void processEditQueue() {
        if (!setCommunity || uploadingEdits) return;
        uploadingEdits = true;
        new Thread(() -> {
            int sent = 0, rejected = 0;
            String rejectReason = "";
            try {
                String token = communityToken(false);
                boolean reregistered = false;
                while (true) {
                    JSONObject item = null;
                    synchronized (queueLock) {
                        for (int i = 0; i < editQueue.length(); i++) {
                            JSONObject q = editQueue.optJSONObject(i);
                            if (q != null && "pending".equals(
                                    q.optString("status"))
                                    && !q.optString("stationId")
                                            .startsWith("local:")) {
                                item = q;
                                break;
                            }
                        }
                    }
                    if (item == null || token.isEmpty()) break;
                    JSONObject body = new JSONObject(
                            item.optJSONObject("fields").toString());
                    body.put("client_ts", item.optLong("clientTs") / 1000);
                    Object[] res = httpJson("POST", "/v1/stations/"
                            + URLEncoder.encode(
                                    item.optString("stationId"), "UTF-8")
                            + "/edits", body, token);
                    int code = (Integer) res[0];
                    JSONObject resp = (JSONObject) res[1];
                    CommunityLogic.UploadOutcome outcome =
                            CommunityLogic.uploadOutcome(code);
                    if (outcome
                            == CommunityLogic.UploadOutcome.REREGISTER
                            && !reregistered) {
                        reregistered = true;
                        token = communityToken(true);
                        if (!token.isEmpty()) continue;
                        break;
                    }
                    synchronized (queueLock) {
                        item.put("attempts", item.optInt("attempts") + 1);
                        if (outcome
                                == CommunityLogic.UploadOutcome.SENT) {
                            item.put("status", "sent");
                            item.put("editId", resp.optLong("id"));
                            item.remove("error");
                            sent++;
                        } else if (outcome
                                == CommunityLogic.UploadOutcome.REJECTED) {
                            item.put("status", "rejected");
                            item.put("error", resp.optString("error"));
                            rejected++;
                            rejectReason = CommunityLogic.czechError(
                                    resp.optString("error"), 0);
                        }
                        persistEditQueuesLocked();
                    }
                    if (outcome == CommunityLogic.UploadOutcome.RETRY) {
                        break;
                    }
                }
            } catch (Exception ignored) {
            } finally {
                uploadingEdits = false;
            }
            final int sentF = sent, rejectedF = rejected;
            final String reasonF = rejectReason;
            handler.post(() -> {
                if (sentF > 0) {
                    sendNotice("Úpravy stanice",
                            "Úpravy stanice odeslány do komunity.",
                            C_GREEN, 6000);
                    downloadStationEdits(null, true);
                }
                if (rejectedF > 0) {
                    sendNotice("Komunita úpravu nepřijala",
                            "Důvod: " + reasonF + ".\n\nÚprava zůstává "
                                    + "uložená v tomto telefonu.",
                            C_ORANGE, 8000);
                }
                refreshList();
            });
        }).start();
    }

    /** Sloučí stažené úpravy do cache; vrací změněná ID stanic. */
    private Set<String> parseStationEdits(JSONArray arr) {
        Set<String> changed = new HashSet<>();
        if (arr == null) return changed;
        synchronized (communityEdits) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String sid = o.optString("station_id");
                if (sid.isEmpty()) continue;
                long editedAt = o.optLong("edited_at");
                JSONObject old = communityEdits.get(sid);
                if (old != null && old.optLong("editedAt") >= editedAt) {
                    continue;
                }
                try {
                    JSONObject entry = new JSONObject();
                    entry.put("stationId", sid);
                    entry.put("editedAt", editedAt);
                    entry.put("editId", o.optLong("edit_id"));
                    entry.put("fields", o.optJSONObject("fields"));
                    communityEdits.put(sid, entry);
                    changed.add(sid);
                } catch (JSONException ignored) {
                }
            }
        }
        return changed;
    }

    private Station stationById(String id) {
        for (Station st : allStations) {
            if (id != null && id.equals(st.id)) return st;
        }
        return null;
    }

    private void applyEditsToStations(Set<String> ids) {
        if (ids.isEmpty()) return;
        for (Station st : allStations) {
            if (!ids.contains(st.id)) continue;
            if (detailDirty && detailStation == st) continue;
            applyOverride(st);
        }
        updateDistances();
        refreshList();
        if (mapView != null) mapView.invalidate();
        updateMapCard();
        if (detailStation != null && !detailDirty
                && ids.contains(detailStation.id)) {
            captureDetailSnapshot(detailStation);
            showStationDetail(detailStation);
        }
    }

    /** Stáhne komunitní úpravy i nové stanice (bbox null = všechny). */
    private void downloadStationEdits(double[] bbox, boolean force) {
        if (!setCommunity || downloadingEdits) return;
        String key = bbox == null ? "all"
                : CommunityLogic.bboxParam(bbox);
        long now = System.currentTimeMillis();
        if (!force && key.equals(lastEditDownloadKey)
                && now - lastEditDownloadMs < 10 * 60 * 1000L) {
            return;
        }
        lastEditDownloadKey = key;
        lastEditDownloadMs = now;
        downloadingEdits = true;
        new Thread(() -> {
            try {
                String suffix = bbox == null ? ""
                        : "?bbox=" + URLEncoder.encode(
                                CommunityLogic.bboxParam(bbox), "UTF-8");
                Set<String> changed = new HashSet<>();
                Object[] res = httpJson("GET",
                        "/v1/station-edits" + suffix, null, null);
                if ((Integer) res[0] == 200) {
                    changed.addAll(parseStationEdits(
                            ((JSONObject) res[1]).optJSONArray("edits")));
                    persistStationEditsCache();
                }
                Object[] res2 = httpJson("GET",
                        "/v1/stations" + suffix, null, null);
                boolean stationsChanged = false;
                if ((Integer) res2[0] == 200) {
                    stationsChanged = mergeCommunityStations(
                            ((JSONObject) res2[1]).optJSONArray("stations"));
                }
                final Set<String> changedF = changed;
                final boolean stationsChangedF = stationsChanged;
                if (!changedF.isEmpty() || stationsChangedF) {
                    handler.post(() -> {
                        applyEditsToStations(changedF);
                        if (stationsChangedF) {
                            updateDistances();
                            if (routePolyline != null) {
                                computeRouteCorridor();
                            }
                            refreshList();
                            if (mapView != null) mapView.invalidate();
                            updateMapCard();
                        }
                    });
                }
            } catch (Exception ignored) {
            } finally {
                downloadingEdits = false;
            }
        }).start();
    }

    /** Přidá/aktualizuje komunitní stanice v seznamu; true = změna. */
    private boolean mergeCommunityStations(JSONArray arr) {
        if (arr == null) return false;
        // Cache pro offline start.
        try {
            JSONArray cache = new JSONArray();
            String oldJson = readWholeFile(communityStationsCacheFile());
            Map<String, JSONObject> byId = new HashMap<>();
            if (oldJson != null) {
                JSONArray old = new JSONArray(oldJson);
                for (int i = 0; i < old.length(); i++) {
                    JSONObject o = old.optJSONObject(i);
                    if (o != null) byId.put(o.optString("id"), o);
                }
            }
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !o.optString("id").isEmpty()) {
                    byId.put(o.optString("id"), o);
                }
            }
            for (JSONObject o : byId.values()) cache.put(o);
            writeWholeFile(communityStationsCacheFile(), cache.toString());
        } catch (Exception ignored) {
        }
        boolean changed = false;
        Set<String> editIds = new HashSet<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null || o.optString("id").isEmpty()) continue;
            String id = o.optString("id");
            JSONObject fields = o.optJSONObject("fields");
            if (fields != null) {
                JSONArray one = new JSONArray();
                try {
                    JSONObject e = new JSONObject();
                    e.put("station_id", id);
                    e.put("edited_at", o.optLong("edited_at"));
                    e.put("fields", fields);
                    one.put(e);
                } catch (JSONException ignored) {
                }
                editIds.addAll(parseStationEdits(one));
            }
            Station st = stationById(id);
            if (st == null) {
                st = new Station();
                st.id = id;
                st.source = "community";
                st.name = o.optString("name");
                st.brand = o.optString("brand");
                st.address = o.optString("address");
                st.lat = o.optDouble("lat");
                st.lon = o.optDouble("lon");
                st.distanceM = -1;
                captureBase(st);
                allStations.add(st);
                changed = true;
            }
            applyOverride(st);
        }
        if (!editIds.isEmpty()) persistStationEditsCache();
        return changed || !editIds.isEmpty();
    }

    private void mergeCachedCommunityStations() {
        String json = readWholeFile(communityStationsCacheFile());
        if (json == null) return;
        try {
            mergeCommunityStations(new JSONArray(json));
        } catch (Exception ignored) {
        }
    }

    // ---- ručně přidané stanice ----

    private void mergeManualStations() {
        String json = readWholeFile(manualStationsFile());
        if (json == null) return;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null || o.optString("id").isEmpty()) continue;
                if (stationById(o.optString("id")) != null) continue;
                Station st = new Station();
                st.id = o.optString("id");
                st.source = st.id.startsWith("community:")
                        ? "community" : "manual";
                st.name = o.optString("name");
                st.brand = o.optString("brand");
                st.address = o.optString("address");
                st.openingHours = o.optString("oh");
                st.fuels = Fuels.normalizeCsv(o.optString("fuels"));
                st.services = o.optString("services");
                st.lat = o.optDouble("lat");
                st.lon = o.optDouble("lon");
                st.distanceM = -1;
                captureBase(st);
                allStations.add(st);
                applyOverride(st);
            }
        } catch (Exception ignored) {
        }
    }

    private void persistManualStation(Station st) {
        try {
            JSONArray arr = new JSONArray();
            String json = readWholeFile(manualStationsFile());
            if (json != null) arr = new JSONArray(json);
            JSONArray out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !st.id.equals(o.optString("id"))) {
                    out.put(o);
                }
            }
            JSONObject o = new JSONObject();
            o.put("id", st.id);
            o.put("name", st.baseName);
            o.put("brand", st.baseBrand);
            o.put("address", st.baseAddress);
            o.put("oh", st.baseOpeningHours);
            o.put("fuels", st.baseFuels);
            o.put("services", st.baseServices);
            o.put("lat", st.lat);
            o.put("lon", st.lon);
            out.put(o);
            writeWholeFile(manualStationsFile(), out.toString());
        } catch (Exception ignored) {
        }
    }

    private void removeManualStation(String id) {
        try {
            String json = readWholeFile(manualStationsFile());
            if (json == null) return;
            JSONArray arr = new JSONArray(json);
            JSONArray out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !id.equals(o.optString("id"))) out.put(o);
            }
            writeWholeFile(manualStationsFile(), out.toString());
        } catch (Exception ignored) {
        }
    }

    /** Formulář nové stanice; poloha = současná poloha u pumpy. */

    /** Načte adresu současné polohy přes Nominatim reverse a vyplní
     *  pole adresy v formuláři nové stanice (jde dál upravit). */
    private void loadAddressFromGps(EditText addressField, Button button) {
        if (currentLocation == null) {
            sendNotice("Chybí poloha",
                    "Nejdřív zjisti polohu přímo u pumpy, "
                            + "pak načti adresu z GPS.",
                    C_ORANGE, 7000);
            requestLocation();
            return;
        }
        final double lat = currentLocation.getLatitude();
        final double lon = currentLocation.getLongitude();
        button.setEnabled(false);
        button.setText("Načítám adresu z GPS…");
        new Thread(() -> {
            String result = null;
            try {
                String url = String.format(Locale.US,
                        "https://nominatim.openstreetmap.org/reverse"
                                + "?format=jsonv2&lat=%.6f&lon=%.6f"
                                + "&zoom=18&addressdetails=1"
                                + "&accept-language=cs", lat, lon);
                result = parseReverseAddress(new JSONObject(httpGet(url)));
            } catch (Exception ignored) {
                // Offline / chyba sítě: banner níže.
            }
            final String address = result;
            runOnUiThread(() -> {
                button.setEnabled(true);
                button.setText("Načíst adresu z GPS");
                if (address == null || address.isEmpty()) {
                    sendNotice("Adresu se nepodařilo načíst",
                            "Zkontroluj připojení k internetu, "
                                    + "nebo adresu vyplň ručně.",
                            C_ORANGE, 7000);
                    return;
                }
                addressField.setText(address);
                addressField.setSelection(address.length());
                sendNotice("Adresa načtena z GPS",
                        address + " – před přidáním stanice "
                                + "ji můžeš upravit.",
                        C_GREEN, 6000);
            });
        }).start();
    }

    /** Plná adresa z odpovědi Nominatim reverse:
     *  ulice číslo, PSČ město. */
    private static String parseReverseAddress(JSONObject root) {
        JSONObject addr = root.optJSONObject("address");
        if (addr != null) {
            String road = addr.optString("road");
            if (road.isEmpty()) road = addr.optString("pedestrian");
            if (road.isEmpty()) road = addr.optString("path");
            if (road.isEmpty()) road = addr.optString("suburb");
            String city = addr.optString("city");
            if (city.isEmpty()) city = addr.optString("town");
            if (city.isEmpty()) city = addr.optString("village");
            if (city.isEmpty()) city = addr.optString("municipality");
            String formatted = CommunityLogic.formatAddress(road,
                    addr.optString("house_number"),
                    addr.optString("postcode"), city);
            if (!formatted.isEmpty()) return formatted;
        }
        String display = root.optString("display_name");
        return display == null ? "" : display.trim();
    }

    private void showManualStationForm() {
        // Pracovní stanice: paliva, služby a otevírací doba se
        // vybírají stejnými ikonami jako v editaci stanice a uloží
        // se až tlačítkem Přidat stanici (v0.10.2).
        final Station draft = new Station();
        draft.id = "draft:new";
        draft.source = "manual";
        draft.name = "";
        draft.brand = Operators.UNKNOWN;
        draft.address = "";
        draft.openingHours = "";
        draft.fuels = "";
        draft.services = "";
        if (currentLocation != null) {
            draft.lat = currentLocation.getLatitude();
            draft.lon = currentLocation.getLongitude();
        }
        captureBase(draft);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(16));
        TextView info = text(currentLocation == null
                        ? "Nejdřív zjisti polohu přímo u pumpy – nová "
                                + "stanice se přidá na tvé současné poloze."
                        : "Nová stanice se přidá na tvé současné poloze. "
                                + "Vyber provozovatele, otevírací dobu, "
                                + "paliva a služby – odešlou se do "
                                + "komunity spolu se stanicí.",
                14, C_GREY, false);
        box.addView(info);
        final EditText name = darkField("Název stanice *", false);
        final EditText address = darkField("Adresa", false);
        box.addView(name);

        // Provozovatel z katalogu existujících provozovatelů
        // (hledání + odznaky + počty, jako v editaci stanice).
        box.addView(text("Provozovatel", 14, C_GREY, false));
        final String[] pendingOperator = {Operators.UNKNOWN};
        final LinearLayout operatorRow = new LinearLayout(this);
        operatorRow.setOrientation(LinearLayout.HORIZONTAL);
        operatorRow.setGravity(Gravity.CENTER_VERTICAL);
        operatorRow.setPadding(dp(8), dp(8), dp(8), dp(8));
        operatorRow.setBackground(rounded(C_FIELD, 8));
        final Runnable[] refreshOperatorRow = new Runnable[1];
        refreshOperatorRow[0] = () -> {
            operatorRow.removeAllViews();
            operatorRow.addView(operatorBadgeView(pendingOperator[0]));
            TextView label = text(Operators.UNKNOWN.equals(pendingOperator[0])
                    ? "UNKNOWN (neznámý)" : pendingOperator[0],
                    16, C_TEXT, false);
            label.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            operatorRow.addView(label);
            operatorRow.addView(chevron());
        };
        refreshOperatorRow[0].run();
        operatorRow.setOnClickListener(v -> operatorPickerDialog(
                pendingOperator[0], operator -> {
                    pendingOperator[0] = operator;
                    refreshOperatorRow[0].run();
                }));
        box.addView(operatorRow);

        box.addView(address);
        Button gpsAddress = actionButton("Načíst adresu z GPS", C_TOP);
        gpsAddress.setOnClickListener(v ->
                loadAddressFromGps(address, gpsAddress));
        box.addView(gpsAddress);
        box.addView(text("Adresa z GPS (OpenStreetMap Nominatim) "
                + "jde po načtení upravit.", 12, C_GREY, false));

        // Otevírací doba jako v editaci: ikony dnů Po–Ne, klepnutí
        // otevře editor s posuvníky, Nonstop / Zavřeno.
        final LinearLayout hoursBox = new LinearLayout(this);
        hoursBox.setOrientation(LinearLayout.VERTICAL);
        final Runnable[] refreshHours = new Runnable[1];
        refreshHours[0] = () -> {
            hoursBox.removeAllViews();
            hoursBox.addView(hoursSection(draft, refreshHours[0]));
        };
        refreshHours[0].run();
        box.addView(hoursBox);

        // Paliva jako ikony (celý katalog, klepnutí přidá/odebere).
        TextView fuelsLabel = text("Paliva", 13, C_DIM, false);
        fuelsLabel.setPadding(0, dp(16), 0, dp(2));
        box.addView(fuelsLabel);
        TextView fuelsHint = text(
                "Klepnutím na ikonu palivo přidáš nebo odebereš.",
                13, C_DIM, false);
        fuelsHint.setPadding(0, dp(2), 0, dp(4));
        box.addView(fuelsHint);
        for (int rowStart = 0; rowStart < Fuels.ALL.length; rowStart += 3) {
            LinearLayout gridRow = new LinearLayout(this);
            gridRow.setOrientation(LinearLayout.HORIZONTAL);
            gridRow.setPadding(0, dp(6), 0, dp(2));
            for (int i = rowStart;
                    i < Math.min(rowStart + 3, Fuels.ALL.length); i++) {
                gridRow.addView(fuelCell(draft, Fuels.ALL[i].code));
            }
            box.addView(gridRow);
        }

        // Služby jako ikony, stejně jako v editaci stanice.
        TextView svcLabel = text("Služby", 13, C_DIM, false);
        svcLabel.setPadding(0, dp(18), 0, dp(2));
        box.addView(svcLabel);
        TextView svcHint = text("Klepnutím na ikonu službu přidáš nebo "
                + "odebereš.", 13, C_DIM, false);
        svcHint.setPadding(0, dp(2), 0, dp(4));
        box.addView(svcHint);
        for (int rowStart = 0; rowStart < SERVICES.length; rowStart += 4) {
            LinearLayout gridRow = new LinearLayout(this);
            gridRow.setOrientation(LinearLayout.HORIZONTAL);
            gridRow.setPadding(0, dp(6), 0, dp(2));
            for (int i = rowStart;
                    i < Math.min(rowStart + 4, SERVICES.length); i++) {
                gridRow.addView(serviceCell(draft, SERVICES[i]));
            }
            box.addView(gridRow);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Přidat čerpací stanici")
                .setView(scroll)
                .setPositiveButton("Přidat stanici", null)
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    (int) (getResources().getDisplayMetrics()
                            .heightPixels * 0.92));
        }
        // Vlastní obsluha tlačítka: při chybě formulář zůstane
        // otevřený, aby se vybraná paliva/služby neztratily.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    if (currentLocation == null) {
                        sendNotice("Chybí poloha",
                                "Nejdřív zjisti polohu přímo u pumpy, "
                                        + "pak stanici přidej.",
                                C_ORANGE, 7000);
                        requestLocation();
                        return;
                    }
                    String nm = name.getText().toString().trim();
                    if (nm.isEmpty()) {
                        sendNotice("Chybí název",
                                "Vyplň název nové stanice.",
                                C_ORANGE, 6000);
                        return;
                    }
                    Station st = new Station();
                    st.id = "local:" + System.currentTimeMillis();
                    st.source = "manual";
                    st.name = nm;
                    st.brand = pendingOperator[0];
                    st.address = address.getText().toString().trim();
                    st.openingHours = draft.openingHours;
                    st.fuels = draft.fuels;
                    st.services = draft.services;
                    st.fuelsEdited = !draft.fuels.isEmpty();
                    st.servicesEdited = !draft.services.isEmpty();
                    st.lat = currentLocation.getLatitude();
                    st.lon = currentLocation.getLongitude();
                    st.distanceM = 0;
                    captureBase(st);
                    allStations.add(st);
                    persistManualStation(st);
                    // Override drží paliva/služby jako ručně zadané,
                    // aby je fronta poslala se stanicí na server
                    // a applyOverride je nezahodil.
                    if (st.fuelsEdited || st.servicesEdited) {
                        saveOverride(st);
                    }
                    applyOverride(st);
                    updateDistances();
                    refreshList();
                    dialog.dismiss();
                    if (setCommunity) {
                        enqueueNewStation(st);
                        sendNotice("Stanice přidána",
                                "Stanice je přidaná v telefonu, odesílám "
                                        + "ji do komunity i s palivy, "
                                        + "službami a otevírací dobou.",
                                C_GREEN, 7000);
                        processStationQueue();
                    } else {
                        sendNotice("Stanice přidána",
                                "Stanice je přidaná jen v tomto telefonu. "
                                        + "Komunita je vypnutá, na server "
                                        + "se neposílá.", C_GREEN, 7000);
                    }
                    showStationDetail(st);
                });
        if (currentLocation != null
                && address.getText().toString().trim().isEmpty()) {
            loadAddressFromGps(address, gpsAddress);
        }
    }

    private void enqueueNewStation(Station st) {
        synchronized (queueLock) {
            for (int i = 0; i < stationQueue.length(); i++) {
                JSONObject q = stationQueue.optJSONObject(i);
                if (q != null && st.id.equals(q.optString("tempId"))
                        && "pending".equals(q.optString("status"))) {
                    return;
                }
            }
            try {
                JSONObject q = new JSONObject();
                q.put("tempId", st.id);
                q.put("status", "pending");
                q.put("attempts", 0);
                q.put("clientTs", System.currentTimeMillis());
                stationQueue.put(q);
                persistEditQueuesLocked();
            } catch (JSONException ignored) {
            }
        }
    }

    /** Ruční stanice bez serverového ID zařadí k odeslání. */
    private void ensureManualStationsQueued() {
        if (!setCommunity) return;
        for (Station st : allStations) {
            if (st.id != null && st.id.startsWith("local:")) {
                enqueueNewStation(st);
            }
        }
    }

    private void processStationQueue() {
        if (!setCommunity || uploadingEdits) return;
        ensureManualStationsQueued();
        uploadingEdits = true;
        new Thread(() -> {
            try {
                String token = communityToken(false);
                boolean reregistered = false;
                while (true) {
                    JSONObject item = null;
                    synchronized (queueLock) {
                        for (int i = 0; i < stationQueue.length(); i++) {
                            JSONObject q = stationQueue.optJSONObject(i);
                            if (q != null && "pending".equals(
                                    q.optString("status"))) {
                                item = q;
                                break;
                            }
                        }
                    }
                    if (item == null || token.isEmpty()) break;
                    final String tempId = item.optString("tempId");
                    Station st = stationById(tempId);
                    if (st == null) {
                        synchronized (queueLock) {
                            item.put("status", "rejected");
                            item.put("error", "unknown_station");
                            persistEditQueuesLocked();
                        }
                        continue;
                    }
                    JSONObject body = new JSONObject();
                    body.put("name", st.name);
                    body.put("brand", st.brand);
                    body.put("address", st.address);
                    body.put("opening_hours", st.openingHours);
                    body.put("lat", st.lat);
                    body.put("lon", st.lon);
                    body.put("reporter_lat", st.lat);
                    body.put("reporter_lon", st.lon);
                    if (st.fuelsEdited) {
                        body.put("fuels", csvToJsonArray(st.fuels));
                    }
                    if (st.servicesEdited) {
                        body.put("services", csvToJsonArray(st.services));
                    }
                    Object[] res = httpJson("POST", "/v1/stations",
                            body, token);
                    int code = (Integer) res[0];
                    JSONObject resp = (JSONObject) res[1];
                    CommunityLogic.UploadOutcome outcome =
                            CommunityLogic.uploadOutcome(code);
                    if (outcome
                            == CommunityLogic.UploadOutcome.REREGISTER
                            && !reregistered) {
                        reregistered = true;
                        token = communityToken(true);
                        if (!token.isEmpty()) continue;
                        break;
                    }
                    if (code == 201) {
                        String newId = resp.optString("id");
                        synchronized (queueLock) {
                            item.put("status", "sent");
                            item.put("stationId", newId);
                            persistEditQueuesLocked();
                        }
                        handler.post(() -> {
                            remapStationId(tempId, newId);
                            sendNotice("Stanice odeslána do komunity",
                                    "Nová stanice je na serveru, uvidí ji "
                                            + "i ostatní uživatelé a mohou "
                                            + "u ní zadávat ceny.",
                                    C_GREEN, 7000);
                            processEditQueue();
                            processUploadQueue();
                        });
                    } else if (code == 409) {
                        String existing = resp.optString(
                                "existing_station_id");
                        String existingName = resp.optString(
                                "existing_name");
                        synchronized (queueLock) {
                            item.put("status", "rejected");
                            item.put("error", "duplicate_station");
                            item.put("stationId", existing);
                            persistEditQueuesLocked();
                        }
                        handler.post(() -> {
                            remapStationId(tempId, existing);
                            sendNotice("Stanice už existuje",
                                    "V komunitě už je stanice "
                                            + existingName + " poblíž, "
                                            + "tvoje ceny a úpravy se "
                                            + "připojí k ní.",
                                    C_ORANGE, 8000);
                            processEditQueue();
                            processUploadQueue();
                        });
                    } else if (outcome
                            == CommunityLogic.UploadOutcome.REJECTED) {
                        synchronized (queueLock) {
                            item.put("status", "rejected");
                            item.put("error", resp.optString("error"));
                            persistEditQueuesLocked();
                        }
                        String reason = CommunityLogic.czechError(
                                resp.optString("error"), 0);
                        handler.post(() -> sendNotice(
                                "Komunita stanici nepřijala",
                                "Důvod: " + reason + ".\n\nStanice "
                                        + "zůstává uložená v tomto "
                                        + "telefonu.", C_ORANGE, 8000));
                    } else {
                        break; // síť/limit: zkusí se příště
                    }
                }
            } catch (Exception ignored) {
            } finally {
                uploadingEdits = false;
            }
            handler.post(() -> {
                refreshList();
                processEditQueue();
                processUploadQueue();
            });
        }).start();
    }

    /**
     * Po vytvoření stanice na serveru (nebo duplicitě) přepíše
     * dočasné local: ID na komunitní všude, kde se používá.
     */
    private void remapStationId(String oldId, String newId) {
        if (oldId == null || newId == null || newId.isEmpty()
                || oldId.equals(newId)) return;
        Station temp = stationById(oldId);
        Station existing = stationById(newId);
        if (temp != null && existing != null && temp != existing) {
            allStations.remove(temp);
            if (detailStation == temp) detailStation = existing;
            removeManualStation(oldId);
        } else if (temp != null) {
            temp.id = newId;
            temp.source = "community";
            removeManualStation(oldId);
            persistManualStation(temp);
        }
        if (favourites.remove(oldId)) {
            favourites.add(newId);
            getSharedPreferences("favourites", MODE_PRIVATE).edit()
                    .putStringSet("station_ids",
                            new HashSet<>(favourites)).apply();
        }
        try {
            if (stationOverrides.has(oldId)) {
                stationOverrides.put(newId,
                        stationOverrides.optJSONObject(oldId));
                stationOverrides.remove(oldId);
                persistOverrides();
            }
            synchronized (communityEdits) {
                if (communityEdits.containsKey(oldId)) {
                    JSONObject e = communityEdits.remove(oldId);
                    e.put("stationId", newId);
                    communityEdits.put(newId, e);
                }
            }
            synchronized (queueLock) {
                for (int i = 0; i < uploadQueue.length(); i++) {
                    JSONObject q = uploadQueue.optJSONObject(i);
                    if (q != null && oldId.equals(q.optString("stationId"))) {
                        q.put("stationId", newId);
                    }
                }
                for (int i = 0; i < editQueue.length(); i++) {
                    JSONObject q = editQueue.optJSONObject(i);
                    if (q != null && oldId.equals(q.optString("stationId"))) {
                        q.put("stationId", newId);
                    }
                }
                for (int i = 0; i < contentReportQueue.length(); i++) {
                    JSONObject q = contentReportQueue.optJSONObject(i);
                    if (q != null && oldId.equals(q.optString("stationId"))) {
                        q.put("stationId", newId);
                    }
                }
                persistUploadQueueLocked();
                persistEditQueuesLocked();
                persistContentReportQueueLocked();
            }
            for (int i = 0; i < records.length(); i++) {
                JSONObject rec = records.optJSONObject(i);
                if (rec != null && oldId.equals(rec.optString("stationId"))) {
                    rec.put("stationId", newId);
                }
            }
            persistRecords();
        } catch (JSONException ignored) {
        }
        Station st = stationById(newId);
        if (st != null) applyOverride(st);
        rebuildPriceMaps();
        updateDistances();
        refreshList();
    }

    /** Fronta + stažení cen; ruční aktualizace a start aplikace. */
    private void syncCommunity(boolean force) {
        if (!setCommunity) return;
        processStationQueue();
        processEditQueue();
        processUploadQueue();
        processContentReportQueue(false);
        downloadStationEdits(null, force);
        if (currentLocation != null) {
            downloadCommunityPrices(CommunityLogic.bboxAround(
                    currentLocation.getLatitude(),
                    currentLocation.getLongitude(), 25), force);
        } else {
            downloadCommunityPrices(null, force);
        }
    }

    // --------------------------------- hlášení obsahu (v0.10.16)
    // Nahlásit v detailu stanice, v menu při podržení a u
    // konkrétní komunitní ceny. Server: POST /v1/content-reports
    // s tokenem zařízení (stejná registrace jako ceny/úpravy).
    // Bez sítě hlášení čeká ve frontě jako ostatní komunitní
    // akce; při vypnuté komunitě se se serverem nekomunikuje,
    // takže se hlášení ani nezařadí a aplikace to vysvětlí.

    private File contentReportQueueFile() {
        return new File(getFilesDir(), "content_report_queue.json");
    }

    private void loadContentReportQueue() {
        String json = readWholeFile(contentReportQueueFile());
        if (json == null) return;
        try {
            synchronized (queueLock) {
                contentReportQueue = new JSONArray(json);
            }
        } catch (Exception ignored) {
        }
    }

    private void persistContentReportQueueLocked() {
        // Frontu drž rozumně malou: nejdřív zahazuj hotové
        // (odeslané/duplicitní/odmítnuté), čekající nikdy.
        while (contentReportQueue.length() > 200) {
            int drop = -1;
            for (int i = 0; i < contentReportQueue.length(); i++) {
                JSONObject q = contentReportQueue.optJSONObject(i);
                if (q != null && !"pending".equals(
                        q.optString("status"))) {
                    drop = i;
                    break;
                }
            }
            if (drop < 0) break;
            JSONArray trimmed = new JSONArray();
            for (int i = 0; i < contentReportQueue.length(); i++) {
                if (i != drop) trimmed.put(contentReportQueue.opt(i));
            }
            contentReportQueue = trimmed;
        }
        writeWholeFile(contentReportQueueFile(),
                contentReportQueue.toString());
    }

    /**
     * Vstup do hlášení obsahu. targetType "station" (detail
     * i menu, bez targetId), nebo "price" s reportId konkrétní
     * komunitní ceny; contextLabel popisuje cíl v dialogu,
     * preselectReason předvybere důvod (u ceny falešná cena).
     */
    private void openContentReport(final Station st,
                                   final String targetType,
                                   final long targetId,
                                   final String contextLabel,
                                   final String preselectReason) {
        if (!setCommunity) {
            sendNotice("Hlášení nelze odeslat",
                    "Komunitní ceny jsou vypnuté v Nastavení. "
                            + "Zapni je a hlášení zkus znovu – "
                            + "při vypnuté komunitě se se serverem "
                            + "nekomunikuje.",
                    C_ORANGE, 8000);
            return;
        }
        if (st == null || st.id == null || st.id.isEmpty()
                || st.id.startsWith("local:")) {
            sendNotice("Hlášení nelze odeslat",
                    "Tuhle stanici zatím nelze nahlásit, protože "
                            + "není v komunitní databázi.",
                    C_ORANGE, 8000);
            return;
        }
        if (!CommunityLogic.validContentReportTargetType(targetType)
                || ("price".equals(targetType) && targetId <= 0)) {
            sendNotice("Hlášení nelze odeslat",
                    "Hlášený obsah už na serveru není.",
                    C_ORANGE, 8000);
            return;
        }
        showContentReportDialog(st, targetType, targetId,
                contextLabel, preselectReason);
    }

    /** Aktuální komunitní ceny stanice, které lze nahlásit jako
     *  falešné: konkrétní hlášení ceny (reportId), ne vlastní
     *  (vlastní jde smazat), seřazené podle katalogu paliv. */
    private List<Map.Entry<String, LocalPrice>> reportablePrices(
            Station st) {
        List<Map.Entry<String, LocalPrice>> rows = new ArrayList<>();
        Set<Long> own = ownReportIds();
        synchronized (communityPrices) {
            // Ověřená i čekající neověřená cena jdou nahlásit
            // (falešná bývá právě ta neověřená).
            List<Map.Entry<String, LocalPrice>> all =
                    new ArrayList<>(communityPrices.entrySet());
            all.addAll(communityUnverifiedPrices.entrySet());
            for (Map.Entry<String, LocalPrice> e : all) {
                LocalPrice lp = e.getValue();
                if (e.getKey().startsWith(st.id + "|")
                        && lp.reportId > 0
                        && !own.contains(lp.reportId)) {
                    rows.add(e);
                }
            }
        }
        Collections.sort(rows, (a, b) -> Integer.compare(
                fuelIndex(a.getKey().split("\\|", 2)[1]),
                fuelIndex(b.getKey().split("\\|", 2)[1])));
        return rows;
    }

    private void showContentReportDialog(final Station st,
                                         final String targetType,
                                         final long targetId,
                                         String contextLabel,
                                         String preselectReason) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(20), dp(22), dp(12));
        TextView title = text("Nahlásit", 23, C_TEXT, true);
        title.setPadding(0, 0, 0, dp(6));
        box.addView(title);
        String stationName = st.name == null || st.name.isEmpty()
                ? "Čerpací stanice" : st.name;
        TextView context = text("price".equals(targetType)
                        ? "Komunitní cena: " + contextLabel
                                + "\nStanice: " + stationName
                        : "Stanice: " + stationName,
                16, C_GREY, false);
        context.setLineSpacing(dp(4), 1.15f);
        box.addView(context);

        TextView reasonLabel = text("Důvod", 16, C_TEXT, true);
        reasonLabel.setPadding(0, dp(16), 0, dp(4));
        box.addView(reasonLabel);
        final RadioGroup reasons = new RadioGroup(this);
        reasons.setOrientation(RadioGroup.VERTICAL);
        for (int i = 0;
                i < CommunityLogic.CONTENT_REPORT_REASONS.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(i + 1); // 0 není platné id volby
            rb.setText(CommunityLogic.CONTENT_REPORT_REASON_LABELS[i]);
            rb.setTextSize(17);
            rb.setTextColor(C_TEXT);
            rb.setMinHeight(dp(52));
            rb.setPadding(dp(8), dp(8), dp(8), dp(8));
            rb.setButtonTintList(ColorStateList.valueOf(C_LINK));
            reasons.addView(rb);
            if (CommunityLogic.CONTENT_REPORT_REASONS[i]
                    .equals(preselectReason)) {
                reasons.check(i + 1);
            }
        }
        box.addView(reasons);

        // Výběr konkrétní ceny pro důvod Falešná cena (v0.10.20):
        // hlášení míří na vybrané hlášení ceny, ne na stanici,
        // takže administrace může cenu smazat a duplikát se
        // pozná podle konkrétní ceny.
        final List<Map.Entry<String, LocalPrice>> priceRows =
                reportablePrices(st);
        final LinearLayout priceBox = new LinearLayout(this);
        priceBox.setOrientation(LinearLayout.VERTICAL);
        TextView priceLabel = text("Které ceny se to týká?",
                16, C_TEXT, true);
        priceLabel.setPadding(0, dp(14), 0, dp(4));
        priceBox.addView(priceLabel);
        final RadioGroup priceChoices = new RadioGroup(this);
        priceChoices.setOrientation(RadioGroup.VERTICAL);
        if (priceRows.isEmpty()) {
            TextView none = text("U stanice není žádná komunitní "
                    + "cena, kterou by šlo nahlásit. Falešnou cenu "
                    + "proto nelze odeslat; vyber jiný důvod.",
                    15, C_GREY, false);
            none.setLineSpacing(dp(4), 1.15f);
            priceBox.addView(none);
        } else {
            for (int i = 0; i < priceRows.size(); i++) {
                LocalPrice lp = priceRows.get(i).getValue();
                StringBuilder sb = new StringBuilder();
                sb.append(lp.label).append("  ")
                        .append(PriceParser.formatPrice(lp.price))
                        .append(" ").append(lp.currency)
                        .append(" · ").append(ageLabel(lp.timestamp))
                        .append(" · komunita");
                if (lp.stale) sb.append(" · stará");
                if (lp.unverified) sb.append(" · neověřená");
                RadioButton rb = new RadioButton(this);
                rb.setId(i + 1);
                rb.setText(sb.toString());
                rb.setTextSize(16);
                rb.setTextColor(C_TEXT);
                rb.setMinHeight(dp(52));
                rb.setPadding(dp(8), dp(8), dp(8), dp(8));
                rb.setButtonTintList(ColorStateList.valueOf(C_LINK));
                priceChoices.addView(rb);
                if ("price".equals(targetType)
                        && lp.reportId == targetId) {
                    priceChoices.check(i + 1);
                }
            }
            priceBox.addView(priceChoices);
        }
        priceBox.setVisibility("false_price".equals(preselectReason)
                ? View.VISIBLE : View.GONE);
        box.addView(priceBox);
        reasons.setOnCheckedChangeListener((group, checkedId) -> {
            int idx = checkedId - 1;
            boolean falsePrice = idx >= 0 && idx
                    < CommunityLogic.CONTENT_REPORT_REASONS.length
                    && "false_price".equals(
                            CommunityLogic.CONTENT_REPORT_REASONS[idx]);
            priceBox.setVisibility(falsePrice
                    ? View.VISIBLE : View.GONE);
        });

        TextView noteLabel = text("Poznámka (nepovinné)",
                16, C_TEXT, true);
        noteLabel.setPadding(0, dp(14), 0, dp(4));
        box.addView(noteLabel);
        final EditText note = new EditText(this);
        note.setHint("Doplňující informace…");
        note.setHintTextColor(C_DIM);
        note.setTextColor(C_TEXT);
        note.setTextSize(17);
        note.setMinHeight(dp(84));
        note.setGravity(Gravity.TOP | Gravity.START);
        note.setPadding(dp(12), dp(10), dp(12), dp(10));
        note.setBackground(rounded(C_FIELD, 8));
        note.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        note.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(500)});
        note.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(note);
        TextView privacy = text("Hlášení se odešle anonymně "
                + "na komunitní server; poznámka je jeho součástí.",
                13, C_GREY, false);
        privacy.setPadding(0, dp(10), 0, dp(4));
        box.addView(privacy);

        // Obsah roluje, tlačítka zůstávají pevně dole i při
        // velkém písmu (dialog má 92 % výšky jako ostatní
        // formuláře); tlačítka pod sebou přes celou šířku,
        // ať se „Odeslat hlášení“ neořízne.
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(scroll);
        LinearLayout buttonBox = new LinearLayout(this);
        buttonBox.setOrientation(LinearLayout.VERTICAL);
        buttonBox.setPadding(dp(22), dp(4), dp(22), dp(16));
        final TextView error = text("Vyber důvod hlášení.",
                15, C_RED, true);
        error.setVisibility(View.GONE);
        error.setPadding(0, dp(4), 0, dp(2));
        buttonBox.addView(error);
        Button send = actionButton("Odeslat hlášení", 0xFF8E2424);
        buttonBox.addView(send);
        Button cancel = actionButton("Zrušit", C_FIELD);
        buttonBox.addView(cancel);
        root.addView(buttonBox);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root).create();
        cancel.setOnClickListener(v -> dialog.dismiss());
        send.setOnClickListener(v -> {
            int checked = reasons.getCheckedRadioButtonId() - 1;
            if (checked < 0 || checked
                    >= CommunityLogic.CONTENT_REPORT_REASONS.length) {
                error.setVisibility(View.VISIBLE);
                return;
            }
            String reason =
                    CommunityLogic.CONTENT_REPORT_REASONS[checked];
            String effTargetType = targetType;
            long effTargetId = targetId;
            if ("false_price".equals(reason)) {
                int priceIdx = priceChoices.getCheckedRadioButtonId()
                        - 1;
                long selectedId = priceIdx >= 0
                        && priceIdx < priceRows.size()
                        ? priceRows.get(priceIdx).getValue().reportId
                        : 0;
                if (!CommunityLogic.falsePriceSelectionValid(
                        reason, selectedId)) {
                    error.setText(priceRows.isEmpty()
                            ? "U stanice není žádná komunitní cena "
                                    + "k nahlášení."
                            : "Vyber, které ceny se hlášení týká.");
                    error.setVisibility(View.VISIBLE);
                    return;
                }
                effTargetType = "price";
                effTargetId = selectedId;
            }
            String noteText = note.getText() == null ? ""
                    : note.getText().toString().trim();
            dialog.dismiss();
            enqueueContentReport(st, effTargetType, effTargetId,
                    reason, noteText);
        });
        dialog.show();
        styleDialog(dialog);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    (int) (getResources().getDisplayMetrics()
                            .heightPixels * 0.92));
        }
    }

    /**
     * Zařadí hlášení do fronty a hned zkusí odeslat. Stejné
     * hlášení čekající ve frontě se nezařadí podruhé; stejné
     * už odeslané rovnou ukáže duplicitní hlášku.
     */
    private void enqueueContentReport(Station st, String targetType,
                                      long targetId, String reason,
                                      String note) {
        boolean alreadyPending = false;
        boolean alreadySent = false;
        synchronized (queueLock) {
            for (int i = 0; i < contentReportQueue.length(); i++) {
                JSONObject q = contentReportQueue.optJSONObject(i);
                if (q == null
                        || !st.id.equals(q.optString("stationId"))
                        || !targetType.equals(q.optString("targetType"))
                        || q.optLong("targetId") != targetId
                        || !reason.equals(q.optString("reason"))) {
                    continue;
                }
                String status = q.optString("status");
                if ("pending".equals(status)) alreadyPending = true;
                if ("sent".equals(status)
                        || "duplicate".equals(status)) {
                    alreadySent = true;
                }
            }
            if (!alreadyPending && !alreadySent) {
                try {
                    JSONObject q = new JSONObject();
                    q.put("stationId", st.id);
                    q.put("stationName", st.name);
                    q.put("targetType", targetType);
                    q.put("targetId", targetId);
                    q.put("reason", reason);
                    q.put("note", note);
                    q.put("clientTs", System.currentTimeMillis());
                    q.put("attempts", 0);
                    q.put("status", "pending");
                    contentReportQueue.put(q);
                    persistContentReportQueueLocked();
                } catch (JSONException ignored) {
                }
            }
        }
        if (alreadySent) {
            sendNotice("Už nahlášeno",
                    "Tohle už jsi nahlásil dřív, další hlášení "
                            + "není potřeba.",
                    C_ORANGE, 6000);
            return;
        }
        toast(alreadyPending
                ? "Hlášení už čeká na odeslání."
                : "Odesílám hlášení…");
        processContentReportQueue(true);
    }

    /**
     * Odešle čekající hlášení obsahu (pozadí). fromUser = právě
     * odeslané z dialogu: jen tehdy se bez sítě ukáže, že
     * hlášení čeká ve frontě (při startu aplikace nenaguje).
     * Úspěch/duplicita/odmítnutí se hlásí bannerem bez tlačítka.
     */
    private void processContentReportQueue(boolean fromUser) {
        if (!setCommunity || uploadingContentReports) return;
        uploadingContentReports = true;
        new Thread(() -> {
            int sent = 0, duplicate = 0, rejected = 0;
            boolean retryPending = false;
            String rejectReason = "";
            try {
                String token = communityToken(false);
                boolean reregistered = false;
                while (true) {
                    JSONObject item = null;
                    synchronized (queueLock) {
                        for (int i = 0;
                                i < contentReportQueue.length(); i++) {
                            JSONObject q = contentReportQueue
                                    .optJSONObject(i);
                            if (q != null && "pending".equals(
                                    q.optString("status"))) {
                                item = q;
                                break;
                            }
                        }
                    }
                    if (item == null) break;
                    if (token.isEmpty()) {
                        retryPending = true;
                        break; // offline, zkusí se příště
                    }
                    JSONObject body = new JSONObject();
                    body.put("station_id",
                            item.optString("stationId"));
                    body.put("target_type",
                            item.optString("targetType"));
                    if (item.optLong("targetId") > 0) {
                        body.put("target_id",
                                item.optLong("targetId"));
                    }
                    body.put("reason", item.optString("reason"));
                    if (!item.optString("note").isEmpty()) {
                        body.put("note", item.optString("note"));
                    }
                    Object[] res = httpJson("POST",
                            "/v1/content-reports", body, token);
                    int code = (Integer) res[0];
                    JSONObject resp = (JSONObject) res[1];
                    String error = resp.optString("error");
                    if (error.isEmpty()) {
                        error = resp.optString("reason");
                    }
                    String status = resp.optString("status");
                    if (status.isEmpty()) {
                        status = resp.optString("result");
                    }
                    if (status.isEmpty() && resp.has("ok")
                            && !resp.optBoolean("ok")) {
                        status = "error";
                    }
                    CommunityLogic.ContentReportOutcome outcome =
                            CommunityLogic.contentReportOutcome(code,
                                    status,
                                    resp.optBoolean("duplicate"),
                                    error);
                    if (outcome == CommunityLogic
                            .ContentReportOutcome.REREGISTER
                            && !reregistered) {
                        reregistered = true;
                        token = communityToken(true);
                        if (!token.isEmpty()) continue;
                        retryPending = true;
                        break;
                    }
                    synchronized (queueLock) {
                        item.put("attempts",
                                item.optInt("attempts") + 1);
                        if (outcome == CommunityLogic
                                .ContentReportOutcome.SENT) {
                            item.put("status", "sent");
                            item.remove("error");
                            sent++;
                        } else if (outcome == CommunityLogic
                                .ContentReportOutcome.DUPLICATE) {
                            item.put("status", "duplicate");
                            item.remove("error");
                            duplicate++;
                        } else if (outcome == CommunityLogic
                                .ContentReportOutcome.REJECTED
                                || outcome == CommunityLogic
                                        .ContentReportOutcome
                                        .REREGISTER) {
                            // REREGISTER sem spadne jen po druhé
                            // 401 v řadě; dál zkoušet nemá smysl.
                            item.put("status", "rejected");
                            item.put("error", error);
                            rejected++;
                            rejectReason =
                                    CommunityLogic.czechError(error, 0);
                        }
                        persistContentReportQueueLocked();
                    }
                    if (outcome == CommunityLogic
                            .ContentReportOutcome.RETRY) {
                        retryPending = true;
                        break; // síť/limit: zbytek počká
                    }
                }
            } catch (Exception ignored) {
            } finally {
                uploadingContentReports = false;
            }
            final int sentF = sent, duplicateF = duplicate;
            final int rejectedF = rejected;
            final boolean retryF = retryPending;
            final String reasonF = rejectReason;
            handler.post(() -> {
                if (sentF > 0) {
                    sendNotice("Hlášení odesláno. Děkujeme.",
                            sentF == 1
                                    ? "Podíváme se na to."
                                    : "Odesláno hlášení: " + sentF
                                            + ". Podíváme se na to.",
                            C_GREEN, 6000);
                }
                if (duplicateF > 0) {
                    sendNotice("Už nahlášeno",
                            "Tohle už jsi nahlásil dřív, další "
                                    + "hlášení není potřeba.",
                            C_ORANGE, 6000);
                }
                if (rejectedF > 0) {
                    sendNotice("Hlášení se nepodařilo odeslat",
                            "Důvod: " + reasonF + ".",
                            C_ORANGE, 8000);
                }
                // Hlášení zařazené během běhu vlákna mohlo
                // zůstat ve frontě; po úspěchu zkus zbytek,
                // po síťové chybě ne (jinak smyčka).
                if (sentF + duplicateF + rejectedF > 0 && !retryF) {
                    processContentReportQueue(fromUser);
                }
                if (retryF && fromUser) {
                    sendNotice("Hlášení čeká na odeslání",
                            "Bez připojení se hlášení zatím "
                                    + "neodeslalo. Je uložené "
                                    + "v telefonu a odešle se "
                                    + "automaticky při příští "
                                    + "synchronizaci komunity.",
                            C_ORANGE, 8000);
                }
            });
        }).start();
    }

    /** Odebere kandidáta s daným reportId z obou map.
     *  Volá se pod zámkem communityPrices. */
    private void removeCommunityCandidate(String key, long reportId) {
        LocalPrice verified = communityPrices.get(key);
        if (verified != null && verified.reportId == reportId) {
            communityPrices.remove(key);
        }
        LocalPrice unverified = communityUnverifiedPrices.get(key);
        if (unverified != null && unverified.reportId == reportId) {
            communityUnverifiedPrices.remove(key);
        }
    }

    /** Potvrzení / nahlášení komunitní ceny z detailu stanice. */
    private void voteCommunity(final Station st, final LocalPrice lp,
                               final String kind) {
        if (!setCommunity || lp.reportId <= 0) return;
        new Thread(() -> {
            String token = communityToken(false);
            Object[] res = token.isEmpty()
                    ? new Object[]{0, new JSONObject()}
                    : httpJson("POST", "/v1/reports/" + lp.reportId
                            + "/" + kind, new JSONObject(), token);
            int code = (Integer) res[0];
            JSONObject resp = (JSONObject) res[1];
            handler.post(() -> {
                if (code == 200) {
                    synchronized (communityPrices) {
                        lp.confirms = resp.optInt("confirms", lp.confirms);
                        lp.flags = resp.optInt("flags", lp.flags);
                        String key = st.id + "|" + fuelKeyOf(lp);
                        if (resp.has("verified")) {
                            lp.unverified = !resp.optBoolean("verified");
                        }
                        if (resp.optBoolean("hidden")) {
                            removeCommunityCandidate(key, lp.reportId);
                        } else if (!lp.unverified) {
                            // Právě ověřená: přesuň z čekajících
                            // mezi ověřené, ať hned platí přednost.
                            LocalPrice pending =
                                    communityUnverifiedPrices.get(key);
                            if (pending != null
                                    && pending.reportId == lp.reportId) {
                                communityUnverifiedPrices.remove(key);
                            }
                            LocalPrice current = communityPrices.get(key);
                            if (current == null
                                    || lp.timestamp >= current.timestamp) {
                                communityPrices.put(key, lp);
                            }
                        }
                    }
                    persistCommunityCache();
                    toast(resp.optBoolean("already_voted")
                            ? "Tuhle cenu už jsi hodnotil."
                            : "confirm".equals(kind)
                                    ? "Díky, cena potvrzena."
                                    : "Díky, cena nahlášena jako špatná.");
                    if (detailStation != null
                            && st.id.equals(detailStation.id)) {
                        showStationDetail(detailStation);
                    }
                    refreshList();
                } else {
                    toast(code == 0
                            ? "Hodnocení se nepodařilo odeslat (síť)."
                            : CommunityLogic.czechError(
                                    resp.optString("error"), 0) + ".");
                }
            });
        }).start();
    }

    private String fuelKeyOf(LocalPrice lp) {
        for (String code : FUEL_KEYS) {
            if (fuelLabel(code).equals(lp.label)) return code;
        }
        return setPrimaryFuel;
    }

    /** Sekce detailu: komunitní ceny stanice + hodnocení. */
    private View communitySection(final Station st) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView label = text("Komunitní ceny", 13, C_DIM, false);
        label.setPadding(0, dp(16), 0, dp(2));
        box.addView(label);
        if (!setCommunity) {
            TextView off = text("Komunitní ceny jsou vypnuté "
                    + "v Nastavení; ukazují se jen ceny z tohoto telefonu.",
                    13, C_GREY, false);
            off.setPadding(0, dp(2), 0, dp(4));
            box.addView(off);
            return box;
        }
        // Paliva s komunitní cenou (ověřenou, neověřenou, nebo
        // oběma), v pořadí katalogu.
        java.util.LinkedHashSet<String> fuelsWithPrice =
                new java.util.LinkedHashSet<>();
        synchronized (communityPrices) {
            for (String key : communityPrices.keySet()) {
                if (key.startsWith(st.id + "|")) {
                    fuelsWithPrice.add(key.split("\\|", 2)[1]);
                }
            }
            for (String key : communityUnverifiedPrices.keySet()) {
                if (key.startsWith(st.id + "|")) {
                    fuelsWithPrice.add(key.split("\\|", 2)[1]);
                }
            }
        }
        java.util.LinkedHashSet<String> offered = offeredFuelCodes(st);
        // Vlastní ceny z telefonu, které komunita (zatím) nemá
        // jako ověřené (v0.10.22): čekající ve frontě, odmítnuté
        // i jen v telefonu. V detailu se ukážou navíc s popiskem
        // stavu, i když aktuální cenou je ověřená komunitní.
        // Odeslaná neověřená se tu neduplikuje – ta už je mezi
        // komunitními kandidáty jako čekající.
        List<Object[]> ownLocal = new ArrayList<>();
        for (String fuel : FUEL_KEYS) {
            if (!CommunityLogic.priceVisible(!offered.isEmpty(),
                    offered.contains(fuel))) {
                continue;
            }
            LocalPrice local = localPriceFor(st, fuel);
            if (local == null || local.localStatus
                    == CommunityLogic.LOCAL_SENT_VERIFIED
                    || local.localStatus
                            == CommunityLogic.LOCAL_SENT_UNVERIFIED) {
                continue;
            }
            // Překonaná vlastní cena (ověřená komunitní je
            // novější) se navíc neukazuje.
            LocalPrice verifiedCand = communityCandidates(st.id,
                    fuel)[0];
            if (verifiedCand != null
                    && verifiedCand.timestamp >= local.timestamp) {
                continue;
            }
            ownLocal.add(new Object[]{fuel, local});
        }
        if (fuelsWithPrice.isEmpty() && ownLocal.isEmpty()) {
            TextView none = text("Zatím žádná komunitní cena pro tuto "
                    + "stanici. Zadej cenu u pumpy a bude první.",
                    13, C_GREY, false);
            none.setPadding(0, dp(2), 0, dp(4));
            box.addView(none);
            return box;
        }
        List<String> fuels = new ArrayList<>(fuelsWithPrice);
        Collections.sort(fuels, (a, b) -> Integer.compare(
                fuelIndex(a), fuelIndex(b)));
        Set<Long> own = ownReportIds();
        // Řádky detailu: pro každé palivo aktuální cena podle
        // přednosti ověřené (v0.10.21) a navíc druhá cena,
        // když existuje – novější neověřená jako čekající
        // („neověřená – čeká na potvrzení, aktuální je ověřená
        // cena výše“), nebo stará ověřená pro srovnání, když
        // aktuální je čerstvá neověřená.
        List<Object[]> current = new ArrayList<>();
        List<Object[]> notOffered = new ArrayList<>();
        long nowMs = System.currentTimeMillis();
        for (String fuel : fuels) {
            LocalPrice[] cand = communityCandidates(st.id, fuel);
            CommunityLogic.Price verified = toLogicPrice(cand[0], fuel);
            CommunityLogic.Price unverified =
                    toLogicPrice(cand[1], fuel);
            CommunityLogic.Price preferred =
                    CommunityLogic.preferredPrice(verified, unverified,
                            fuel, nowMs);
            CommunityLogic.Price secondary =
                    CommunityLogic.secondaryDetailPrice(verified,
                            unverified, fuel, nowMs);
            List<Object[]> target = CommunityLogic.priceVisible(
                    !offered.isEmpty(), offered.contains(fuel))
                    ? current : notOffered;
            if (preferred != null) {
                target.add(new Object[]{fuel,
                        preferred == verified ? cand[0] : cand[1],
                        false});
            }
            if (secondary != null) {
                target.add(new Object[]{fuel,
                        secondary == verified ? cand[0] : cand[1],
                        secondary == unverified});
            }
        }
        if (current.isEmpty()) {
            TextView none = text("Zatím žádná komunitní cena "
                    + "nabízených paliv pro tuto stanici.",
                    13, C_GREY, false);
            none.setPadding(0, dp(2), 0, dp(4));
            box.addView(none);
        }
        for (Object[] row : current) {
            box.addView(communityPriceRow(st,
                    new java.util.AbstractMap.SimpleEntry<>(
                            st.id + "|" + row[0], (LocalPrice) row[1]),
                    own, false, (Boolean) row[2]));
        }
        // Vlastní čekající / nepřijaté ceny z telefonu (v0.10.22)
        // navíc pod komunitními, ať je vidět, že aktuální nejsou.
        for (Object[] row : ownLocal) {
            LocalPrice local = (LocalPrice) row[1];
            String status = priceStatusLabel(local);
            LocalPrice shown = priceFor(st, (String) row[0]);
            boolean isCurrent = shown == local;
            TextView tv = text("Tvoje cena z telefonu: "
                    + local.label + "  "
                    + PriceParser.formatPrice(local.price)
                    + " " + local.currency
                    + " · " + ageLabel(local.timestamp)
                    + (status.isEmpty() ? "" : " · " + status)
                    + (isCurrent ? ""
                            : " – aktuální je cena výše"),
                    15, C_GREY, false);
            tv.setPadding(0, dp(4), 0, dp(4));
            box.addView(tv);
        }
        if (!notOffered.isEmpty()) {
            TextView head = text("Ceny paliv, která stanice nenabízí",
                    13, C_DIM, false);
            head.setPadding(0, dp(14), 0, dp(2));
            box.addView(head);
            TextView hint = text("Tyhle ceny se nezobrazují jako "
                    + "aktuální. Vlastní chybné hlášení můžeš smazat.",
                    13, C_GREY, false);
            hint.setPadding(0, dp(2), 0, dp(4));
            box.addView(hint);
            for (Object[] row : notOffered) {
                box.addView(communityPriceRow(st,
                        new java.util.AbstractMap.SimpleEntry<>(
                                st.id + "|" + row[0],
                                (LocalPrice) row[1]),
                        own, true, (Boolean) row[2]));
            }
        }
        return box;
    }

    /** Malé tlačítko řádku komunitní ceny; váha, ať se při
     *  velkém písmu text neořízne a tlačítka se dělí o šířku. */
    private Button communityRowButton(String label, int bgColor,
                                      View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setBackground(rounded(bgColor, 8));
        b.setMinHeight(dp(44));
        b.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(6);
        b.setLayoutParams(lp);
        b.setOnClickListener(click);
        return b;
    }

    private View communityPriceRow(final Station st,
            Map.Entry<String, LocalPrice> e, Set<Long> own,
            boolean muted, boolean pendingExtra) {
        final LocalPrice lp = e.getValue();
        final String fuel = e.getKey().split("\\|", 2)[1];
        // Text nahoře, tlačítka pod ním (v0.10.16): vedle textu
        // se Cena sedí / Nesedí / Nahlásit při velkém písmu
        // mačkala a text ceny se ořezával.
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        StringBuilder sb = new StringBuilder();
        sb.append(lp.label).append("  ")
                .append(PriceParser.formatPrice(lp.price))
                .append(" ").append(lp.currency)
                .append(" · ").append(ageLabel(lp.timestamp));
        if (lp.stale || CommunityLogic.isStalePrice(fuel,
                lp.timestamp, System.currentTimeMillis())) {
            sb.append(" · stará");
        }
        if (lp.unverified) {
            sb.append(" · neověřená – čeká na potvrzení");
            if (pendingExtra) {
                sb.append(", aktuální je ověřená cena výše");
            }
        }
        if (lp.confirms > 0) {
            sb.append(" · potvrzeno ").append(lp.confirms).append("×");
        }
        TextView tv = text(sb.toString(), 15,
                muted ? C_GREY : C_TEXT, false);
        row.addView(tv);
        if (lp.reportId > 0) {
            LinearLayout buttons = new LinearLayout(this);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(Gravity.CENTER_VERTICAL);
            buttons.setPadding(0, dp(4), 0, dp(2));
            if (own.contains(lp.reportId)) {
                TextView ownLabel = text("tvoje hlášení", 12,
                        C_DIM, false);
                ownLabel.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                buttons.addView(ownLabel);
                buttons.addView(communityRowButton("Smazat",
                        0xFF8E2424, v ->
                                confirmDeleteOwnReport(st, fuel, lp)));
            } else {
                if (!muted) {
                    Button ok = communityRowButton("Cena sedí",
                            0xFF2E7D32, v ->
                                    voteCommunity(st, lp, "confirm"));
                    ((LinearLayout.LayoutParams) ok.getLayoutParams())
                            .leftMargin = 0;
                    buttons.addView(ok);
                }
                Button bad = communityRowButton("Nesedí",
                        0xFF8E2424, v -> voteCommunity(st, lp, "flag"));
                if (muted) {
                    ((LinearLayout.LayoutParams) bad.getLayoutParams())
                            .leftMargin = 0;
                }
                buttons.addView(bad);
                // Hlášení konkrétní komunitní ceny (v0.10.16):
                // cíl price + reportId, důvod předvybraný.
                buttons.addView(communityRowButton("Nahlásit",
                        0xFF6A1B9A, v -> openContentReport(st, "price",
                                lp.reportId,
                                lp.label + " "
                                        + PriceParser.formatPrice(lp.price)
                                        + " " + lp.currency,
                                "false_price")));
            }
            row.addView(buttons);
        }
        return row;
    }

    /** Smazání vlastního hlášení ceny: server i tento telefon. */
    private void confirmDeleteOwnReport(final Station st,
            final String fuel, final LocalPrice lp) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Smazat hlášení ceny?")
                .setMessage(lp.label + " "
                        + PriceParser.formatPrice(lp.price) + " "
                        + lp.currency + " se smaže z komunity "
                        + "i z tohoto telefonu. Tuto akci nelze "
                        + "vrátit.")
                .setPositiveButton("Smazat", (d, w) ->
                        deleteOwnReport(st, fuel, lp))
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    private void deleteOwnReport(final Station st, final String fuel,
                                 final LocalPrice lp) {
        new Thread(() -> {
            String token = communityToken(false);
            Object[] res = token.isEmpty()
                    ? new Object[]{0, new JSONObject()}
                    : httpJson("POST", "/v1/reports/" + lp.reportId
                            + "/delete", new JSONObject(), token);
            int code = (Integer) res[0];
            JSONObject resp = (JSONObject) res[1];
            handler.post(() -> {
                if (code == 200 || code == 404) {
                    removeOwnReportLocally(st, fuel, lp);
                    toast("Hlášení ceny smazáno.");
                    if (detailStation != null
                            && st.id.equals(detailStation.id)) {
                        showStationDetail(detailStation);
                    }
                    refreshList();
                } else {
                    toast(code == 0
                            ? "Smazání se nepodařilo odeslat (síť)."
                            : CommunityLogic.czechError(
                                    resp.optString("error"), 0) + ".");
                }
            });
        }).start();
    }

    /**
     * Odstraní vlastní hlášení z cache, fronty a místního záznamu
     * (jen dané palivo; záznam bez cen se smaže celý). Položka
     * fronty se pozná podle reportId, klíče fronty, nebo času
     * záznamu + paliva; čas záznamu se z fronty převezme, když
     * ho volající nezná (smazání z detailu stanice).
     */
    private void removeOwnReportData(String stationId, String fuel,
                                     long reportId, long localRecordTs,
                                     String queueKey) {
        if (stationId != null && !stationId.isEmpty()
                && reportId > 0) {
            synchronized (communityPrices) {
                removeCommunityCandidate(stationId + "|" + fuel,
                        reportId);
            }
            persistCommunityCache();
        }
        long clientTs = localRecordTs;
        synchronized (queueLock) {
            JSONArray kept = new JSONArray();
            for (int i = 0; i < uploadQueue.length(); i++) {
                JSONObject q = uploadQueue.optJSONObject(i);
                boolean match = q != null && (
                        (reportId > 0
                                && q.optLong("reportId") == reportId)
                        || (queueKey != null && !queueKey.isEmpty()
                                && queueKey.equals(q.optString("key")))
                        || (clientTs > 0
                                && q.optLong("clientTs") == clientTs
                                && fuel.equals(q.optString("fuel"))));
                if (match) {
                    if (clientTs == 0) {
                        clientTs = q.optLong("clientTs");
                    }
                } else if (q != null) {
                    kept.put(q);
                }
            }
            uploadQueue = kept;
            persistUploadQueueLocked();
        }
        if (clientTs > 0) {
            JSONArray keptRecords = new JSONArray();
            for (int i = 0; i < records.length(); i++) {
                JSONObject rec = records.optJSONObject(i);
                if (rec == null) continue;
                boolean match = rec.optLong("timestamp") == clientTs
                        && rec.has(fuel);
                if (!match) {
                    keptRecords.put(rec);
                    continue;
                }
                rec.remove(fuel);
                JSONObject prices = rec.optJSONObject("prices");
                if (prices != null) prices.remove(fuel);
                JSONArray reports = rec.optJSONArray("reports");
                if (reports != null) {
                    JSONArray keptReports = new JSONArray();
                    for (int j = 0; j < reports.length(); j++) {
                        JSONObject r = reports.optJSONObject(j);
                        if (r != null
                                && !fuel.equals(r.optString("fuel"))) {
                            keptReports.put(r);
                        }
                    }
                    try {
                        rec.put("reports", keptReports);
                    } catch (JSONException ignored) {
                    }
                }
                boolean anyPrice = false;
                for (String code : FUEL_KEYS) {
                    if (rec.has(code)) { anyPrice = true; break; }
                }
                if (anyPrice) keptRecords.put(rec);
            }
            records = keptRecords;
            persistRecords();
        }
        rebuildPriceMaps();
        refreshHistoryLabels();
    }

    private void removeOwnReportLocally(Station st, String fuel,
                                        LocalPrice lp) {
        removeOwnReportData(st.id, fuel, lp.reportId, 0, "");
    }

    // -------------------------------------------------------------- záznamy

    private File recordsFile() {
        return new File(getFilesDir(), "records.json");
    }

    private JSONArray loadRecords() {
        try {
            File f = recordsFile();
            if (!f.exists()) return new JSONArray();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
            }
            return new JSONArray(sb.toString());
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void persistRecords() {
        try (FileOutputStream out = new FileOutputStream(recordsFile())) {
            out.write(records.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            toast("Záznamy se nepodařilo uložit: " + e.getMessage());
        }
    }

    /**
     * Paliva z totemu, která stanice ještě nemá uložená, se po
     * potvrzení cen přidají k jejím nabízeným palivům (Marek
     * 14. 12. 2026): místní override + úprava do komunity.
     * Jen paliva rozpoznaná OCR s potvrzenou cenou větší než 0.
     * Vrací názvy přidaných paliv pro hlášení.
     */
    private List<String> addTotemFuelsToStation(
            Map<String, Double> prices) {
        List<String> addedNames = new ArrayList<>();
        Station st = entryStation;
        if (st == null || st.id == null || st.id.isEmpty()) {
            return addedNames;
        }
        java.util.LinkedHashSet<String> offered = offeredFuelCodes(st);
        java.util.LinkedHashSet<String> updated =
                new java.util.LinkedHashSet<>(offered);
        for (String code : ocrRecognizedFuels) {
            Double price = prices.get(code);
            if (price != null && price > 0 && !offered.contains(code)
                    && Fuels.isKnown(code)) {
                updated.add(code);
                addedNames.add(Fuels.name(code));
            }
        }
        if (addedNames.isEmpty()) return addedNames;
        st.fuels = Fuels.toCsv(updated);
        st.fuelsEdited = true;
        saveOverride(st, true);
        if (setCommunity) queueFuelsEdit(st);
        return addedNames;
    }

    /** Zařadí úpravu stanice jen s palivy do fronty pro komunitu. */
    private void queueFuelsEdit(Station st) {
        try {
            JSONObject fields = new JSONObject();
            fields.put("fuels", csvToJsonArray(st.fuels));
            synchronized (queueLock) {
                JSONObject item = null;
                for (int i = 0; i < editQueue.length(); i++) {
                    JSONObject q = editQueue.optJSONObject(i);
                    if (q != null && st.id.equals(q.optString("stationId"))
                            && "pending".equals(q.optString("status"))) {
                        item = q;
                        break;
                    }
                }
                if (item == null) {
                    item = new JSONObject();
                    item.put("stationId", st.id);
                    item.put("status", "pending");
                    item.put("attempts", 0);
                    editQueue.put(item);
                }
                JSONObject merged = item.optJSONObject("fields");
                if (merged == null) merged = new JSONObject();
                merged.put("fuels", fields.getJSONArray("fuels"));
                item.put("fields", merged);
                item.put("clientTs", System.currentTimeMillis());
                persistEditQueuesLocked();
            }
        } catch (JSONException ignored) {
        }
        processStationQueue();
        processEditQueue();
    }

    private void saveRecord() {
        // Tvrdá pravidla: bez skutečně zjištěné polohy a dál než
        // 300 m od stanice se cena nezadá ani neuloží.
        if (currentLocation == null) {
            updateEntryGate();
            bigMessage("Chybí poloha",
                    "Nejdřív zjisti polohu. Bez polohy nelze zadat "
                            + "ani uložit cenu.", C_ORANGE);
            return;
        }
        double distM = entryDistanceM();
        if (distM > CommunityLogic.ENTRY_LIMIT_M) {
            updateEntryGate();
            bigMessage("Stanice je daleko",
                    "Jsi " + formatDistance(distM) + " od stanice. "
                            + "Cenu lze zadat jen do 300 m od stanice, "
                            + "přímo u pumpy.", C_ORANGE);
            return;
        }
        if (ePriceBox == null || entryStation == null) return;
        String station = eName.getText().toString().trim();
        String address = eAddress.getText().toString().trim();
        String currency = CURRENCIES[eCurrency.getSelectedItemPosition()];

        // Každá změněná cena musí být větší než 0 a věrohodná pro
        // měnu. Nezměněné předvyplněné ceny (v0.10.15) se znovu
        // neukládají ani neodesílají jako nová hlášení.
        java.util.LinkedHashMap<String, Double> prices =
                new java.util.LinkedHashMap<>();
        boolean anyFilled = false;
        for (Map.Entry<String, EditText> e : ePriceFields.entrySet()) {
            if (!e.getValue().getText().toString().trim().isEmpty()) {
                anyFilled = true;
            }
            if (!entryPriceChanged(e.getKey())) continue;
            String error = PriceParser.validateUserPrice(
                    e.getValue().getText().toString(), currency);
            if (error != null) {
                bigMessage("Cena není platná",
                        Fuels.name(e.getKey()) + ": " + error, C_ORANGE);
                e.getValue().requestFocus();
                return;
            }
            Double v = PriceParser.parseUserPrice(
                    e.getValue().getText().toString(), currency);
            if (v != null) prices.put(e.getKey(), v);
        }
        if (prices.isEmpty()) {
            if (anyFilled) {
                // Ceny sedí s posledními známými (typicky po
                // vyfocení totemu): nic nového k odeslání, fotka
                // se jako po potvrzení smaže a okno zavře.
                if (currentPhotoFile != null) currentPhotoFile.delete();
                currentPhotoFile = null;
                entrySaved = true;
                if (entryDialog != null) entryDialog.dismiss();
                sendNotice("Ceny se nezměnily",
                        "Předvyplněné ceny zůstaly stejné, takže "
                                + "jsem nic nového neuložil ani "
                                + "neodeslal do komunity.",
                        C_GREEN, 6000);
            } else {
                bigMessage("Chybí cena",
                        "Zadej alespoň jednu cenu větší než 0 (např. 36,90).",
                        C_ORANGE);
            }
            return;
        }
        // Paliva z totemu, která stanice nemá, se přidají ke stanici.
        List<String> addedFuelNames = addTotemFuelsToStation(prices);
        String addedNote = addedFuelNames.isEmpty() ? ""
                : " Ke stanici jsem přidal paliva: "
                        + String.join(", ", addedFuelNames) + ".";
        try {
            JSONObject rec = new JSONObject();
            long now = System.currentTimeMillis();
            rec.put("timestamp", now);
            rec.put("reportTimestamp", now);
            rec.put("station", station.isEmpty() ? "Neznámá stanice" : station);
            rec.put("address", address);
            boolean fromMap = entryStation.id != null && !entryStation.id.isEmpty()
                    && (entryStation.name.equals(station)
                            || (!address.isEmpty()
                                    && entryStation.address.equals(address)));
            rec.put("brand", fromMap ? operatorOf(entryStation) : "");
            rec.put("stationId", fromMap ? entryStation.id : JSONObject.NULL);
            rec.put("stationSource", fromMap ? entryStation.source : "manual");
            rec.put("lat", currentLocation.getLatitude());
            rec.put("lon", currentLocation.getLongitude());
            // Model připravený pro budoucí komunitní backend: jednotlivá hlášení cen.
            JSONArray reports = new JSONArray();
            JSONObject pricesJson = new JSONObject();
            for (Map.Entry<String, Double> e : prices.entrySet()) {
                addReport(reports, e.getKey(), e.getValue(), currency, now);
                pricesJson.put(e.getKey(), e.getValue());
                // Plochý klíč paliva kvůli zpětné kompatibilitě
                // (natural95/diesel/… čtou i starší verze).
                putPrice(rec, e.getKey(), e.getValue());
            }
            rec.put("reports", reports);
            rec.put("prices", pricesJson);
            rec.put("currency", currency);
            rec.put("note", ""); // poznámka se od v0.9.1 nezadává

            // Fotka totemu slouží jen pro OCR. Po potvrzení cen
            // uživatelem se smaže a k záznamu se neukládá.
            if (currentPhotoFile != null) {
                currentPhotoFile.delete();
            }

            // Nejnovější nahoře
            JSONArray updated = new JSONArray();
            updated.put(rec);
            for (int i = 0; i < records.length(); i++) updated.put(records.get(i));
            records = updated;
            persistRecords();
            int queued = enqueueUploads(
                    fromMap ? entryStation.id : "", rec.optString("station"),
                    prices, currency, now,
                    currentLocation.getLatitude(),
                    currentLocation.getLongitude());
            rebuildPriceMaps();
            pricesLoaded = true;
            refreshHistoryLabels();
            entrySaved = true;
            currentPhotoFile = null;
            pendingOcrPrices = null;
            ocrRecognizedFuels.clear();
            if (entryDialog != null) entryDialog.dismiss();
            refreshList();
            if (detailStation != null) showStationDetail(detailStation);
            if (queued > 0) {
                processUploadQueue();
                sendNotice("Záznam uložen",
                        "Ceny odesílám do komunity. Výsledek se ukáže "
                                + "v dalším hlášení." + addedNote,
                        C_GREEN, 6000);
            } else {
                sendNotice("Záznam uložen",
                        "Ceny jsou uložené v tomto telefonu." + addedNote,
                        C_GREEN, 6000);
            }
        } catch (Exception e) {
            bigMessage("Uložení selhalo", String.valueOf(e.getMessage()),
                    C_ORANGE);
        }
    }

    private void addReport(JSONArray reports, String fuel, Double price,
                           String currency, long now) throws JSONException {
        if (price == null) return;
        JSONObject report = new JSONObject();
        report.put("fuel", fuel);
        report.put("price", price);
        report.put("currency", currency);
        report.put("reportTimestamp", now);
        report.put("lat", currentLocation.getLatitude());
        report.put("lon", currentLocation.getLongitude());
        reports.put(report);
    }

    private void putPrice(JSONObject rec, String key, Double value) throws JSONException {
        if (value != null) rec.put(key, value);
    }


    /**
     * Smaže fotky totemu uložené staršími verzemi. Záznamy a ceny
     * zůstávají, jen se z nich odstraní odkaz na fotku.
     */
    private void deleteStoredPhotos() {
        try {
            boolean changed = false;
            for (int i = 0; i < records.length(); i++) {
                JSONObject rec = records.optJSONObject(i);
                if (rec != null && rec.has("photo")) {
                    rec.remove("photo");
                    changed = true;
                }
            }
            if (changed) persistRecords();
            File dir = new File(getFilesDir(), "photos");
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            File cacheDir = new File(getCacheDir(), "photos");
            File[] cached = cacheDir.listFiles();
            if (cached != null) {
                long cutoff = System.currentTimeMillis()
                        - 7L * 24 * 3600 * 1000;
                for (File f : cached) {
                    if (f.lastModified() < cutoff) f.delete();
                }
            }
        } catch (Exception ignored) {
            // Úklid nesmí shodit aplikaci.
        }
    }

    private void copyFile(File src, File dest) throws IOException {
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dest)) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        }
    }

    // -------------------------------------------------------------- historie

    private void refreshHistoryLabels() {
        historyLabels.clear();
        SimpleDateFormat fmt = new SimpleDateFormat("d. M. yyyy HH:mm", CS);
        for (int i = 0; i < records.length(); i++) {
            JSONObject rec = records.optJSONObject(i);
            if (rec == null) continue;
            StringBuilder sb = new StringBuilder();
            sb.append(fmt.format(new Date(rec.optLong("timestamp"))))
                    .append("  ").append(rec.optString("station"));
            String addr = rec.optString("address");
            if (!addr.isEmpty()) sb.append("\n").append(addr);
            String prices = pricesSummary(rec);
            if (!prices.isEmpty()) sb.append("\n").append(prices);
            String queueStatus = queueStatusForRecord(
                    rec.optLong("timestamp"));
            if (!queueStatus.isEmpty()) {
                sb.append("\n").append(queueStatus);
            }
            historyLabels.add(sb.toString());
        }
        if (historyLabels.isEmpty()) {
            historyLabels.add("Zatím žádné záznamy.");
        }
        if (historyAdapter != null) historyAdapter.notifyDataSetChanged();
    }

    private void showHistory() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(14));
        box.addView(text("Historie záznamů", 19, C_TEXT, true));
        TextView hint = text("Klepnutím na záznam zobrazíš podrobnosti nebo ho smažeš.",
                13, C_DIM, false);
        hint.setPadding(0, dp(4), 0, dp(8));
        box.addView(hint);
        ListView list = new ListView(this);
        list.setDivider(new ColorDrawable(C_DIVIDER));
        list.setDividerHeight(1);
        historyAdapter = new ArrayAdapter<String>(this, 0, historyLabels) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = text(historyLabels.get(position), 15, C_TEXT, false);
                tv.setPadding(dp(6), dp(10), dp(6), dp(10));
                return tv;
            }
        };
        list.setAdapter(historyAdapter);
        list.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(380)));
        list.setOnItemClickListener((parent, view, position, id) ->
                showRecordDetail(position));
        box.addView(list);
        Button export = actionButton("Sdílet / exportovat CSV", C_TOP);
        export.setOnClickListener(v -> exportCsv());
        box.addView(export);
        Button close = actionButton("Zavřít", C_FIELD);
        box.addView(close);
        historyDialog = new AlertDialog.Builder(this).setView(box).create();
        close.setOnClickListener(v -> historyDialog.dismiss());
        historyDialog.show();
        styleDialog(historyDialog);
    }

    private String pricesSummary(JSONObject rec) {
        List<String> parts = new ArrayList<>();
        for (Fuels.Fuel fuel : Fuels.ALL) {
            addSummary(parts, rec, fuel.code, fuel.name);
        }
        if (parts.isEmpty()) return "";
        return String.join(" · ", parts) + " " + rec.optString("currency", "CZK") + "/l";
    }

    private void addSummary(List<String> parts, JSONObject rec, String key, String name) {
        if (rec.has(key)) {
            parts.add(name + " " + PriceParser.formatPrice(rec.optDouble(key)));
        }
    }

    private void showRecordDetail(int position) {
        if (position >= records.length()) return;
        JSONObject rec = records.optJSONObject(position);
        if (rec == null) return;
        SimpleDateFormat fmt = new SimpleDateFormat("d. M. yyyy HH:mm", CS);
        StringBuilder sb = new StringBuilder();
        sb.append(fmt.format(new Date(rec.optLong("timestamp")))).append("\n");
        sb.append("Stanice: ").append(rec.optString("station")).append("\n");
        String recAddr = rec.optString("address");
        if (!recAddr.isEmpty()) sb.append("Adresa: ").append(recAddr).append("\n");
        String recBrand = rec.optString("brand");
        if (!recBrand.isEmpty()) sb.append("Značka: ").append(recBrand).append("\n");
        if (rec.has("lat")) {
            sb.append(String.format(Locale.US, "Poloha: %.5f, %.5f\n",
                    rec.optDouble("lat"), rec.optDouble("lon")));
        }
        sb.append(pricesSummary(rec)).append("\n");
        String queueStatus = queueStatusForRecord(rec.optLong("timestamp"));
        if (!queueStatus.isEmpty()) sb.append(queueStatus).append("\n");
        String note = rec.optString("note");
        if (!note.isEmpty()) sb.append("Poznámka: ").append(note).append("\n");
        String photo = rec.optString("photo");
        if (!photo.isEmpty()) sb.append("Fotografie: ").append(photo);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Záznam")
                .setMessage(sb.toString())
                .setPositiveButton("Zavřít", null)
                .setNegativeButton("Smazat", (d, which) ->
                        confirmDelete(position))
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    /**
     * Smaže z komunity ceny záznamu z historie (podle času záznamu
     * ve frontě) a odebere jeho položky z fronty, aby se smazaný
     * záznam později znovu neodeslal.
     */
    private void deleteRecordFromCommunity(long recordTs) {
        java.util.List<Long> reportIds = new ArrayList<>();
        java.util.List<String> cacheKeys = new ArrayList<>();
        synchronized (queueLock) {
            JSONArray kept = new JSONArray();
            for (int i = 0; i < uploadQueue.length(); i++) {
                JSONObject q = uploadQueue.optJSONObject(i);
                if (q != null && q.optLong("clientTs") == recordTs) {
                    if (q.optLong("reportId") > 0) {
                        reportIds.add(q.optLong("reportId"));
                        cacheKeys.add(q.optString("stationId") + "|"
                                + q.optString("fuel"));
                    }
                } else if (q != null) {
                    kept.put(q);
                }
            }
            uploadQueue = kept;
            persistUploadQueueLocked();
        }
        if (reportIds.isEmpty() || !setCommunity) return;
        synchronized (communityPrices) {
            for (String key : cacheKeys) {
                for (long reportId : reportIds) {
                    removeCommunityCandidate(key, reportId);
                }
            }
        }
        persistCommunityCache();
        new Thread(() -> {
            String token = communityToken(false);
            if (token.isEmpty()) return;
            for (long reportId : reportIds) {
                httpJson("POST", "/v1/reports/" + reportId + "/delete",
                        new JSONObject(), token);
            }
            handler.post(() -> downloadCommunityPrices(null, true));
        }).start();
    }

    private void confirmDelete(int position) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Smazat záznam?")
                .setMessage("Záznam se smaže z tohoto telefonu "
                        + "a jeho ceny i z komunity. "
                        + "Tuto akci nelze vrátit.")
                .setPositiveButton("Smazat", (d, which) -> {
                    JSONObject doomed = records.optJSONObject(position);
                    if (doomed != null) {
                        deleteRecordFromCommunity(
                                doomed.optLong("timestamp"));
                        String ph = doomed.optString("photo");
                        if (!ph.isEmpty()) {
                            new File(new File(getFilesDir(), "photos"), ph)
                                    .delete();
                        }
                    }
                    JSONArray updated = new JSONArray();
                    for (int i = 0; i < records.length(); i++) {
                        if (i != position) updated.put(records.opt(i));
                    }
                    records = updated;
                    persistRecords();
                    rebuildPriceMaps();
                    refreshHistoryLabels();
                    refreshList();
                    toast("Záznam smazán.");
                })
                .setNegativeButton("Zrušit", null)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    // ---------------------------------------------------------------- export

    private void exportCsv() {
        if (records.length() == 0) {
            toast("Zatím není co exportovat.");
            return;
        }
        try {
            // Sloupce pro všechna paliva, která se v záznamech vyskytují
            // (v pořadí katalogu).
            List<String> csvFuels = new ArrayList<>();
            for (Fuels.Fuel fuel : Fuels.ALL) {
                for (int i = 0; i < records.length(); i++) {
                    JSONObject r = records.optJSONObject(i);
                    if (r != null && r.has(fuel.code)) {
                        csvFuels.add(fuel.code);
                        break;
                    }
                }
            }
            StringBuilder csv = new StringBuilder();
            csv.append("datum;stanice;adresa;znacka;zemepisna_sirka;zemepisna_delka;");
            for (String code : csvFuels) csv.append(code).append(';');
            csv.append("mena;poznamka;fotografie\n");
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            for (int i = 0; i < records.length(); i++) {
                JSONObject rec = records.optJSONObject(i);
                if (rec == null) continue;
                csv.append(fmt.format(new Date(rec.optLong("timestamp")))).append(';')
                        .append(csvEscape(rec.optString("station"))).append(';')
                        .append(csvEscape(rec.optString("address"))).append(';')
                        .append(csvEscape(rec.optString("brand"))).append(';')
                        .append(rec.has("lat")
                                ? String.format(Locale.US, "%.6f", rec.optDouble("lat")) : "")
                        .append(';')
                        .append(rec.has("lon")
                                ? String.format(Locale.US, "%.6f", rec.optDouble("lon")) : "")
                        .append(';')
                        .append(csvPrices(rec, csvFuels))
                        .append(rec.optString("currency", "CZK")).append(';')
                        .append(csvEscape(rec.optString("note"))).append(';')
                        .append(csvEscape(rec.optString("photo")))
                        .append('\n');
            }
            File out = new File(getCacheDir(), "ceny-u-pumpy.csv");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                // BOM, aby Excel správně přečetl české znaky
                fos.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
                fos.write(csv.toString().getBytes(StandardCharsets.UTF_8));
            }
            Uri uri = FileProvider.getUriForFile(this,
                    "cz.marek.cenyupumpy.fileprovider", out);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/csv");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.putExtra(Intent.EXTRA_SUBJECT, "Ceny u pumpy – export");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Sdílet / exportovat CSV"));
        } catch (Exception e) {
            toast("Export selhal: " + e.getMessage());
        }
    }

    private String csvPrice(JSONObject rec, String key) {
        if (!rec.has(key)) return "";
        return PriceParser.formatPrice(rec.optDouble(key));
    }

    private String csvPrices(JSONObject rec, List<String> codes) {
        StringBuilder sb = new StringBuilder();
        for (String code : codes) {
            sb.append(csvPrice(rec, code)).append(';');
        }
        return sb.toString();
    }

    private String csvEscape(String value) {
        if (value == null) return "";
        if (value.contains(";") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private void toast(String message) {
        if (sendNoticeView != null || !sendNoticeQueue.isEmpty()) {
            // Banner má přednost; toast počká, ať ho nepřekryje.
            if (!message.equals(pendingToasts.peekLast())) {
                pendingToasts.add(message);
                while (pendingToasts.size() > 3) {
                    pendingToasts.poll();
                }
            }
            return;
        }
        showToastNow(message);
    }
}
