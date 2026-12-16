package cz.marek.cenyupumpy;

import java.util.Locale;

/**
 * Čistá logika komunitních cen (v0.9.0): slučování místní a
 * komunitní ceny, rozhodnutí o frontě k odeslání podle odpovědi
 * serveru, české popisy chyb a výpočet bboxu pro stahování.
 * Bez Android závislostí, aby šla testovat na JVM
 * (tools-test/CommunityLogicTest.java).
 *
 * Server: Cloudflare Workers + D1 (viz fuel-price-server).
 * Přechod adresy (v0.10.29): Marek mění Cloudflare účet na
 * aplikace.marek@gmail.com a workers.dev subdoménu z
 * polakmarek75 na aplikacemarek. Aplikace proto zná obě adresy
 * a přepne se sama, bez výpadku a bez přeinstalace:
 *  - dokud stará adresa odpovídá jako náš server, používá se
 *    ona a na novou se neposílá vůbec nic (nová subdoména
 *    zatím nemusí být Markova),
 *  - teprve když stará adresa selže jako zrušená subdoména
 *    (chyba DNS/připojení před odesláním, HTTP 404/530 bez
 *    odpovědi našeho API, nebo cizí odpověď), ověří se nová
 *    adresa neautentizovaným GET /v1/health (bez tokenu
 *    i bez těla),
 *  - až když health prokazatelně odpoví jako náš server,
 *    zapamatuje se nová adresa natrvalo a požadavek se na ní
 *    zopakuje. Opakování je bezpečné, protože první pokus
 *    prokazatelně nedorazil k workeru (viz classifyAttempt);
 *    po nejednoznačném timeoutu po odeslání těla se na novou
 *    adresu nikdy nepřepíná ani neopakuje, aby nevznikla
 *    duplicita – fronta odeslání to zkusí později.
 * Přepnutí je jednosměrné (stará → nová); zpět se aplikace
 * sama nevrací, aby token nikdy nešel na adresu, kterou by
 * po uvolnění mohl získat někdo cizí.
 */
public final class CommunityLogic {

    /** Stará adresa serveru (do dokončení přechodu). */
    public static final String OLD_BASE_URL =
            "https://cenyupumpy.polakmarek75.workers.dev";
    /** Nová cílová adresa serveru po změně subdomény. */
    public static final String NEW_BASE_URL =
            "https://cenyupumpy.aplikacemarek.workers.dev";
    /** Výchozí adresa před přepnutím (zpětná kompatibilita). */
    public static final String BASE_URL = OLD_BASE_URL;

    // Výsledek jednoho pokusu o požadavek (v0.10.29).
    /** Odpověď je prokazatelně od našeho API. */
    public static final int ATTEMPT_OURS = 0;
    /** Adresa jako zrušená/změněná subdoména: požadavek
     *  prokazatelně nedorazil k workeru, opakování jinde
     *  nemůže vytvořit duplicitu. */
    public static final int ATTEMPT_GONE = 1;
    /** Nejednoznačné selhání (timeout po odeslání, 5xx bez
     *  tvaru API…): požadavek mohl dorazit, neopakovat jinde. */
    public static final int ATTEMPT_AMBIGUOUS = 2;

    // Druh síťového selhání podle fáze požadavku.
    public static final int FAILURE_NONE = 0;
    /** DNS, odmítnuté připojení, TLS handshake – nic se
     *  neodeslalo. (Timeout sem nepatří: HttpURLConnection
     *  nerozliší timeout připojení od timeoutu čtení.) */
    public static final int FAILURE_CONNECT = 1;
    /** Chyba při zápisu těla po navázání spojení. */
    public static final int FAILURE_WRITE = 2;
    /** Timeout/chyba při čtení odpovědi po odeslání. */
    public static final int FAILURE_READ = 3;
    public static final int FAILURE_OTHER = 4;

    /** Známé chybové kódy našeho API (fuel-price-server
     *  worker.js, errorJson). Odpověď s jedním z nich je
     *  prokazatelně od našeho serveru, i při HTTP 404/500. */
    private static final String[] KNOWN_API_ERRORS = {
        "admin_not_configured", "admin_unauthorized",
        "already_resolved", "author_unknown", "device_blocked",
        "duplicate_station", "internal_error", "invalid_bbox",
        "invalid_json", "invalid_since", "invalid_status",
        "invalid_target_id", "no_edit_target",
        "no_edit_to_revert", "no_price_target", "not_found",
        "not_own_report", "not_community_station", "own_report",
        "price_out_of_range", "rate_limited_content_reports",
        "rate_limited_edits", "rate_limited_hour",
        "rate_limited_station_fuel", "rate_limited_stations",
        "target_not_found", "too_far_from_station",
        "unauthorized", "unknown_action",
        "unknown_content_report", "unknown_fuel",
        "unknown_report", "unknown_station", "unknown_target",
    };

    /** Známé klíče nejvyšší úrovně úspěšných odpovědí API. */
    private static final String[] KNOWN_API_KEYS = {
        "action", "already_voted", "confirms", "deleted",
        "device_id", "duplicate", "edit", "edits", "flags",
        "hidden", "id", "ok", "plausibility", "prices",
        "reports", "station_id", "stations", "status",
        "target_id", "target_type", "token", "unverified",
        "verified", "version",
    };

    public static boolean isKnownApiError(String error) {
        if (error == null) return false;
        for (String known : KNOWN_API_ERRORS) {
            if (known.equals(error)) return true;
        }
        return false;
    }

    public static boolean isKnownApiKey(String key) {
        if (key == null) return false;
        for (String known : KNOWN_API_KEYS) {
            if (known.equals(key)) return true;
        }
        return false;
    }

    /**
     * Klasifikace jednoho pokusu (čistá logika, v0.10.29).
     * httpCode 0 = síťové selhání druhu failureKind.
     * errorCode = pole "error" z JSON odpovědi (jinak null),
     * hasKnownShape = JSON odpověď má známý klíč API.
     *
     * ATTEMPT_GONE (smí se zkusit nová adresa a požadavek na
     * ní zopakovat) jen když požadavek prokazatelně nedorazil
     * k workeru: selhání připojení/DNS před odesláním, nebo
     * HTTP 404/530 bez tvaru našeho API (Cloudflare stránka
     * neexistující subdomény), nebo jiná cizí odpověď mimo
     * 5xx (např. HTML 200 po převzetí subdomény cizím).
     * Naše API 404 vždy nese známý chybový kód, takže se
     * s cizí 404 nesplete. Timeout po odeslání těla, chyba
     * zápisu/čtení a 5xx bez tvaru API jsou nejednoznačné:
     * požadavek mohl být zpracován, proto žádné opakování
     * na jiné adrese (ochrana proti duplicitám nezávisí na
     * dedupe serveru).
     */
    public static int classifyAttempt(int httpCode, int failureKind,
                                      String errorCode,
                                      boolean hasKnownShape) {
        if (failureKind == FAILURE_CONNECT) return ATTEMPT_GONE;
        if (failureKind != FAILURE_NONE) return ATTEMPT_AMBIGUOUS;
        if (isKnownApiError(errorCode) || hasKnownShape) {
            return ATTEMPT_OURS;
        }
        if (httpCode == 404 || httpCode == 530) return ATTEMPT_GONE;
        if (httpCode >= 500 && httpCode <= 599) {
            return ATTEMPT_AMBIGUOUS;
        }
        if (httpCode > 0) return ATTEMPT_GONE;
        return ATTEMPT_AMBIGUOUS;
    }

    /** Smí se po tomto pokusu zkusit nová adresa? Jen ze
     *  staré adresy a jen při ATTEMPT_GONE. Jakmile je
     *  zapamatovaná nová adresa, zpět se nepřepíná. */
    public static boolean shouldTryNewBase(boolean preferredIsNew,
                                           int classification) {
        return !preferredIsNew && classification == ATTEMPT_GONE;
    }

    /**
     * Ověření neautentizovaného GET /v1/health: náš server
     * vrací {ok:true, stations:<počet>, version:"x.y.z"}.
     * Libovolná 200 nestačí.
     */
    public static boolean isOurHealthResponse(int httpCode,
                                              boolean okTrue,
                                              long stations,
                                              String version) {
        return httpCode == 200 && okTrue && stations > 0
                && version != null && !version.isEmpty();
    }

    /**
     * Zapamatovaná adresa z preferencí: přijme se jen přesně
     * jedna ze dvou známých adres, cokoli jiného znamená
     * starou adresu. Aplikace tak nikdy nemluví s adresou,
     * kterou si sama nenastavila.
     */
    public static String resolvePreferredBase(String persisted) {
        return NEW_BASE_URL.equals(persisted)
                ? NEW_BASE_URL : OLD_BASE_URL;
    }

    /** Jedna cena (místní nebo komunitní) pro stanici+palivo. */
    public static class Price {
        public double price;
        public String currency = "CZK";
        public long timestampMs;
        public boolean community;
        public long reportId;        // jen komunitní, 0 = neznámé
        public double confidence;    // jen komunitní, 0..1
        public int confirms;
        public int flags;
        public boolean stale;        // server: cena je stará
        public boolean unverified;   // server 0.3.0: čeká na potvrzení
        // Stav místní ceny vůči komunitě (v0.10.22, z fronty
        // odeslání); u komunitní ceny zůstává LOCAL_UNKNOWN.
        public int localStatus = LOCAL_UNKNOWN;

        public Price(double price, String currency, long timestampMs,
                     boolean community) {
            this.price = price;
            this.currency = currency == null ? "CZK" : currency;
            this.timestampMs = timestampMs;
            this.community = community;
        }
    }

    private CommunityLogic() {
    }

    // Stav místní (vlastní) ceny vůči komunitě (v0.10.22).
    // Místní záznam sám stav nenese; bere se z fronty odeslání
    // (upload_queue.json), kde je u každé ceny status a po
    // přijetí i reportId + unverified. Bez položky fronty
    // (cena zadaná při vypnuté komunitě, starý záznam, fronta
    // ořezaná) je stav neznámý – taková cena není komunitou
    // přijatá, takže čerstvou ověřenou cenu nepřepíše.
    public static final int LOCAL_UNKNOWN = 0;
    public static final int LOCAL_SENT_VERIFIED = 1;
    public static final int LOCAL_SENT_UNVERIFIED = 2;
    public static final int LOCAL_PENDING = 3;
    public static final int LOCAL_AWAITING_CONFIRMATION = 4;
    public static final int LOCAL_REJECTED = 5;

    /** Stav místní ceny z položky fronty odeslání. */
    public static int localStatusFromQueue(String status,
                                           boolean unverified,
                                           boolean awaitingConfirmation) {
        if ("sent".equals(status)) {
            return unverified ? LOCAL_SENT_UNVERIFIED
                    : LOCAL_SENT_VERIFIED;
        }
        if ("rejected".equals(status)) return LOCAL_REJECTED;
        if ("pending".equals(status)) {
            return awaitingConfirmation
                    ? LOCAL_AWAITING_CONFIRMATION : LOCAL_PENDING;
        }
        return LOCAL_UNKNOWN;
    }

    /** Je místní cena komunitou přijatá jako ověřená? */
    public static boolean localIsVerified(Price local) {
        return local != null
                && local.localStatus == LOCAL_SENT_VERIFIED;
    }

    /**
     * Český popisek stavu ceny pro seznam/detail/mapu/auto,
     * prázdný u ověřené ceny. Neověřená komunitní i vlastní
     * odeslaná neověřená = „neověřená“; odmítnutá vlastní
     * = „nepřijatá komunitou“; čekající ve frontě podle stavu;
     * místní bez záznamu ve frontě = „jen v telefonu“.
     */
    public static String priceStatusLabel(Price p) {
        if (p == null) return "";
        if (p.community) return p.unverified ? "neověřená" : "";
        switch (p.localStatus) {
            case LOCAL_SENT_VERIFIED:
                return "";
            case LOCAL_SENT_UNVERIFIED:
                return "neověřená";
            case LOCAL_PENDING:
                return "čeká na odeslání";
            case LOCAL_AWAITING_CONFIRMATION:
                return "čeká na potvrzení";
            case LOCAL_REJECTED:
                return "nepřijatá komunitou";
            default:
                return p.unverified ? "neověřená" : "jen v telefonu";
        }
    }

    /** Limit pro zadání ceny: jen v blízkosti stanice (v0.9.2,
     *  Markovo pravidlo 300 m (v0.9.4, dřív 200 m); server přijímá do 2 km, aplikace
     *  je přísnější). */
    public static final double ENTRY_LIMIT_M = 300.0;

    /** Stav okna zadání cen podle polohy a vzdálenosti ke stanici. */
    public enum EntryState {
        NO_LOCATION,   // poloha nepovolena / nezjištěna
        TOO_FAR,       // dál než ENTRY_LIMIT_M od stanice
        ALLOWED        // poloha zjištěna a stanice je v dosahu
    }

    /**
     * Tvrdá pravidla zadání ceny (Marek): bez zjištěné polohy nelze
     * zadat částku a ruční zadání je možné jen v blízkosti stanice,
     * nejdál ENTRY_LIMIT_M (300 m). Hranice 300 m je ještě povolená.
     * Neznámá vzdálenost (distanceM < 0, ručně zadaná stanice bez
     * souřadnic) se při zjištěné poloze povoluje – uživatel je
     * u pumpy, vzdálenost spočítat nejde.
     */
    public static EntryState entryState(boolean hasLocation,
                                        double distanceM) {
        if (!hasLocation) return EntryState.NO_LOCATION;
        if (distanceM > ENTRY_LIMIT_M) return EntryState.TOO_FAR;
        return EntryState.ALLOWED;
    }

    public static boolean entryAllowed(boolean hasLocation,
                                       double distanceM) {
        return entryState(hasLocation, distanceM) == EntryState.ALLOWED;
    }

    /**
     * Sloučení místní a komunitní ceny pro tutéž stanici+palivo:
     * vyhrává novější; při shodě času místní (vlastní záznam).
     * Stará (stale) komunitní cena místní novější ani starší
     * nepřebije, pokud místní existuje; bez místní se ukáže
     * i stará komunitní se svým stářím.
     */
    public static Price merge(Price local, Price community) {
        if (local == null) return community;
        if (community == null) return local;
        if (community.stale) return local;
        return community.timestampMs > local.timestampMs
                ? community : local;
    }

    /** Tvrdá pravidla i pro odeslání: cena nikdy 0, věrohodný rozsah. */
    public static boolean validUploadPrice(double price, String currency) {
        if (!Double.isFinite(price) || price <= 0) return false;
        if ("EUR".equals(currency)) return price >= 0.50 && price <= 4.99;
        return price >= 5.00 && price <= 99.99;
    }

    /** Co udělat s položkou fronty po odpovědi serveru. */
    public enum UploadOutcome {
        SENT,          // 200/201 – hotovo (i duplikát)
        RETRY,         // síť, 429, 5xx – zkusit později
        REREGISTER,    // 401 – token neplatí, registrovat znovu
        REJECTED       // 4xx – server cenu odmítl, znovu nezkoušet
    }

    public static UploadOutcome uploadOutcome(int httpCode) {
        if (httpCode == 200 || httpCode == 201) return UploadOutcome.SENT;
        if (httpCode == 401) return UploadOutcome.REREGISTER;
        if (httpCode == 0 || httpCode == 408 || httpCode == 429
                || httpCode >= 500) {
            return UploadOutcome.RETRY;
        }
        return UploadOutcome.REJECTED;
    }

    /** Vzdálenost v km česky, např. 2090 m -> "2,09 km". */
    public static String formatKm(int distanceM) {
        return String.format(new Locale("cs", "CZ"), "%.2f km",
                distanceM / 1000.0);
    }

    /** Český popis chyby serveru pro historii a velké hlášení. */
    public static String czechError(String error, int distanceM) {
        if (error == null) error = "";
        switch (error) {
            case "too_far_from_station":
                return distanceM > 0
                        ? "moc daleko od stanice (jsi "
                                + formatKm(distanceM)
                                + " od stanice, limit je 2 km)"
                        : "moc daleko od stanice (limit je 2 km)";
            case "rate_limited_hour":
                return "příliš mnoho hlášení za hodinu, zkus to později";
            case "rate_limited_station_fuel":
                return "pro tuto stanici a palivo už je dnes hlášení dost";
            case "price_out_of_range":
                return "cena mimo věrohodný rozsah";
            case "price_needs_confirmation":
                return "cena se hodně liší od běžné ceny "
                        + "a nebyla potvrzena";
            case "price_implausible":
                return "cena se liší od běžné ceny o více než "
                        + "50 %, zkontroluj překlep";
            case "unknown_station":
                return "stanice není v komunitní databázi";
            case "unknown_fuel":
                return "neznámé palivo";
            case "unknown_currency":
                return "neznámá měna";
            case "client_ts_out_of_range":
                return "čas záznamu je moc starý nebo v budoucnosti";
            case "own_report":
                return "vlastní hlášení nelze hodnotit";
            case "not_own_report":
                return "smazat lze jen vlastní hlášení";
            case "unknown_report":
                return "hlášení už na serveru není";
            case "unauthorized":
                return "zařízení není registrované";
            case "duplicate":
                return "už odesláno dřív";
            case "duplicate_station":
                return "taková stanice už v komunitě existuje";
            case "invalid_edit":
                return "úprava stanice není platná";
            case "invalid_station":
                return "údaje nové stanice nejsou platné";
            case "unknown_service":
                return "neznámá služba stanice";
            case "rate_limited_edits":
                return "příliš mnoho úprav stanic, zkus to později";
            case "rate_limited_stations":
                return "příliš mnoho nových stanic, zkus to později";
            case "device_blocked":
            case "blocked_device":
            case "device_is_blocked":
            case "blocked":
            case "device_banned":
            case "banned":
                return "toto zařízení je zablokované, "
                        + "hlášení nelze odeslat";
            case "rate_limited_content_reports":
            case "rate_limited_reports":
                return "příliš mnoho hlášení obsahu, zkus to později";
            case "invalid_reason":
                return "zvolený důvod hlášení není platný";
            case "false_price_requires_price":
                return "u falešné ceny vyber konkrétní cenu";
            case "invalid_target":
            case "unknown_target":
                return "hlášený obsah už na serveru není";
            case "invalid_content_report":
            case "invalid_report":
                return "hlášení není platné";
            case "note_too_long":
                return "poznámka je příliš dlouhá";
            case "own_content":
            case "own_content_report":
                return "vlastní obsah nelze nahlásit";
            default:
                return "server hlášení odmítl";
        }
    }

    // -------------------------------------- hlášení obsahu (v0.10.16)
    // POST /v1/content-reports: důvody a typy cíle podle smlouvy
    // se serverem; popisky ve stejném pořadí jako kódy.

    public static final String[] CONTENT_REPORT_REASONS = {
            "false_price", "offensive_name", "spam", "other"};

    public static final String[] CONTENT_REPORT_REASON_LABELS = {
            "Falešná cena", "Urážlivý nebo nevhodný název",
            "Spam", "Jiné"};

    public static boolean validContentReportReason(String reason) {
        for (String r : CONTENT_REPORT_REASONS) {
            if (r.equals(reason)) return true;
        }
        return false;
    }

    /** Falešná cena musí vybrat konkrétní cenu (v0.10.20). */
    public static boolean falsePriceSelectionValid(String reason,
                                                   long priceReportId) {
        return !"false_price".equals(reason) || priceReportId > 0;
    }

    public static boolean validContentReportTargetType(String type) {
        return "station".equals(type) || "edit".equals(type)
                || "price".equals(type);
    }

    /** Je chyba serveru blokace zařízení? Pak se nesmí zkoušet
     *  nová registrace tokenu (obcházela by blokaci). */
    public static boolean isBlockedError(String error) {
        return "device_blocked".equals(error)
                || "blocked_device".equals(error)
                || "device_is_blocked".equals(error)
                || "blocked".equals(error)
                || "device_banned".equals(error)
                || "banned".equals(error);
    }

    /** Co udělat s hlášením obsahu po odpovědi serveru. */
    public enum ContentReportOutcome {
        SENT,          // ok – hlášení přijato
        DUPLICATE,     // duplicate – už nahlášeno dřív, hotovo
        RETRY,         // síť, 429, 5xx – zůstává ve frontě
        REREGISTER,    // 401 bez blokace – token neplatí
        REJECTED       // ostatní 4xx vč. blokovaného zařízení
    }

    /**
     * Rozhodnutí podle HTTP kódu a těla odpovědi. Server vrací
     * ok, nebo duplicate (příznak, status, případně chyba
     * "duplicate" s 409); blokované zařízení se nikdy
     * nepřeregistrovává.
     */
    public static ContentReportOutcome contentReportOutcome(
            int httpCode, String status, boolean duplicateFlag,
            String error) {
        if (isBlockedError(error)) {
            return ContentReportOutcome.REJECTED;
        }
        if (duplicateFlag || "duplicate".equals(status)
                || ("duplicate".equals(error)
                        && (httpCode == 200 || httpCode == 201
                                || httpCode == 409))) {
            return ContentReportOutcome.DUPLICATE;
        }
        if (httpCode == 200 || httpCode == 201) {
            // {"ok": false} s 200 není přijaté hlášení.
            return "error".equals(status)
                    ? ContentReportOutcome.REJECTED
                    : ContentReportOutcome.SENT;
        }
        if (httpCode == 401) return ContentReportOutcome.REREGISTER;
        if (httpCode == 0 || httpCode == 408 || httpCode == 429
                || httpCode >= 500) {
            return ContentReportOutcome.RETRY;
        }
        return ContentReportOutcome.REJECTED;
    }

    /**
     * Rozdíl ceny od referenční v procentech (kontrola
     * věrohodnosti, server 0.3.0); neplatná reference = -1.
     */
    public static double diffPercent(double price, double reference) {
        if (!Double.isFinite(price) || !Double.isFinite(reference)
                || reference <= 0) {
            return -1;
        }
        return Math.abs(price - reference) / reference * 100.0;
    }

    /** Procenta česky na jedno desetinné místo, např. "36,8 %". */
    public static String formatPercent(double percent) {
        return String.format(new Locale("cs", "CZ"), "%.1f %%", percent);
    }

    /**
     * Zobrazit cenu paliva jako aktuální? Když jsou nabízená
     * paliva stanice známá a palivo mezi nimi není (např. zbylá
     * chybná OCR cena NATURAL 98 u Orlenu), cena se jako
     * aktuální nezobrazuje. Neznámá nabízená paliva cenu
     * neskrývají.
     */
    public static boolean priceVisible(boolean offeredKnown,
                                       boolean offered) {
        return !offeredKnown || offered;
    }

    /** Klíč položky fronty proti dvojímu zařazení téhož záznamu. */
    public static String queueKey(String stationId, String fuel,
                                  double price, long clientTsMs) {
        return stationId + "|" + fuel + "|"
                + String.format(Locale.US, "%.2f", price) + "|" + clientTsMs;
    }

    /**
     * Bbox [minLon, minLat, maxLon, maxLat] kolem bodu o poloměru
     * radiusKm, oříznutý na platné souřadnice.
     */
    public static double[] bboxAround(double lat, double lon,
                                      double radiusKm) {
        double dLat = radiusKm / 111.32;
        double cos = Math.max(0.2, Math.cos(Math.toRadians(lat)));
        double dLon = radiusKm / (111.32 * cos);
        return new double[]{
                Math.max(-180, lon - dLon), Math.max(-90, lat - dLat),
                Math.min(180, lon + dLon), Math.min(90, lat + dLat)};
    }

    /** Bbox kolem úseku (trasa) s okrajem padKm na každou stranu. */
    public static double[] bboxOf(double minLat, double minLon,
                                  double maxLat, double maxLon,
                                  double padKm) {
        double[] lo = bboxAround(minLat, minLon, padKm);
        double[] hi = bboxAround(maxLat, maxLon, padKm);
        return new double[]{lo[0], lo[1], hi[2], hi[3]};
    }

    /** Parametr ?bbox=minLon,minLat,maxLon,maxLat pro /v1/prices. */
    public static String bboxParam(double[] bbox) {
        return String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f",
                bbox[0], bbox[1], bbox[2], bbox[3]);
    }

    /**
     * Přednost úprav stanice (v0.9.8): neodeslaná místní úprava
     * (čeká ve frontě / právě se edituje) vyhrává vždy, jinak
     * vyhrává novější z místní a komunitní úpravy. Časy v ms,
     * 0 = žádná úprava.
     */
    public static boolean localEditWins(long localTsMs, long communityTsMs,
                                        boolean localPending) {
        if (localPending) return true;
        if (localTsMs <= 0) return false;
        return localTsMs >= communityTsMs;
    }

    // --------------------------------- správa hlášení (v0.10.17)
    // Administrace nahlášeného obsahu přímo v aplikaci:
    // GET /admin/api/reports a POST /admin/api/reports/{id}/action
    // s hlavičkou X-Admin-Token (server 0.4.0). Token zadává Marek,
    // ukládá se jen do soukromých preferencí telefonu a nikdy se
    // neloguje ani nezobrazuje v hlášeních.

    /** Akce administrace podle smlouvy se serverem. */
    public static final String[] ADMIN_ACTIONS = {
            "dismiss", "delete_price", "revert_edit",
            "delete_station", "block_device"};

    public static boolean validAdminAction(String action) {
        for (String a : ADMIN_ACTIONS) {
            if (a.equals(action)) return true;
        }
        return false;
    }

    /** Český popisek tlačítka akce administrace. */
    public static String adminActionLabel(String action) {
        if (action == null) action = "";
        switch (action) {
            case "dismiss": return "Zamítnout";
            case "delete_price": return "Smazat cenu";
            case "revert_edit": return "Vrátit úpravu";
            case "delete_station": return "Smazat komunitní stanici";
            case "block_device": return "Zablokovat zařízení";
            default: return "Provést akci";
        }
    }

    /** Potvrzovací text před provedením akce administrace. */
    public static String adminActionConfirm(String action) {
        if (action == null) action = "";
        switch (action) {
            case "dismiss":
                return "Opravdu hlášení zamítnout? Nahlášený obsah "
                        + "zůstane beze změny a hlášení se uzavře.";
            case "delete_price":
                return "Opravdu smazat nahlášenou cenu ze serveru? "
                        + "Hlášení se tím uzavře.";
            case "revert_edit":
                return "Opravdu vrátit nahlášenou úpravu stanice? "
                        + "Předchozí úprava se znovu stane aktuální "
                        + "a hlášení se uzavře.";
            case "delete_station":
                return "Opravdu smazat celou komunitní stanici "
                        + "včetně jejích cen a úprav? Hlášení se "
                        + "tím uzavře.";
            case "block_device":
                return "Opravdu zablokovat zařízení autora obsahu? "
                        + "Už nebude moci posílat ceny, úpravy, "
                        + "stanice ani hlášení. Hlášení se tím uzavře.";
            default:
                return "Opravdu akci provést?";
        }
    }

    /** Hlášení po úspěšné akci administrace. */
    public static String adminActionDone(String action) {
        if (action == null) action = "";
        switch (action) {
            case "dismiss": return "Hlášení zamítnuto, obsah ponechán.";
            case "delete_price": return "Nahlášená cena smazána.";
            case "revert_edit": return "Úprava stanice vrácena.";
            case "delete_station": return "Komunitní stanice smazána.";
            case "block_device": return "Zařízení autora zablokováno.";
            default: return "Hotovo.";
        }
    }

    /**
     * Které akce jdou u hlášení nabídnout (stejná pravidla jako
     * webová administrace, zpřesněná o snímek): zamítnout vždy;
     * smazat cenu jen u konkrétní ceny; vrátit úpravu jen když
     * hlášení míří na úpravu/stanici a snímek úpravu obsahuje;
     * smazat stanici jen komunitní; zablokovat jen při známém
     * autorovi. Pořadí jako ADMIN_ACTIONS.
     */
    public static String[] adminActionsFor(String targetType,
                                           String targetId,
                                           boolean communityStation,
                                           boolean hasEditSnapshot,
                                           boolean authorKnown) {
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("dismiss");
        boolean numericTarget = targetId != null
                && targetId.matches("\\d+");
        if ("price".equals(targetType) && numericTarget) {
            out.add("delete_price");
        }
        if (("edit".equals(targetType) || "station".equals(targetType))
                && hasEditSnapshot) {
            out.add("revert_edit");
        }
        if (communityStation) {
            out.add("delete_station");
        }
        if (authorKnown) {
            out.add("block_device");
        }
        return out.toArray(new String[0]);
    }

    /** Český popisek důvodu hlášení (neznámý kód se ukáže tak, jak je). */
    public static String adminReasonLabel(String reason) {
        if (reason == null) return "neznámý důvod";
        switch (reason) {
            case "false_price": return "Falešná cena";
            case "offensive_name": return "Urážlivý nebo nevhodný název";
            case "spam": return "Spam";
            case "other": return "Jiné";
            default: return reason;
        }
    }

    /** Český popisek cíle hlášení. */
    public static String adminTargetLabel(String targetType) {
        if (targetType == null) return "neznámý cíl";
        switch (targetType) {
            case "station": return "stanice";
            case "edit": return "úprava stanice";
            case "price": return "hlášení ceny";
            default: return targetType;
        }
    }

    /** Token administrace musí mít aspoň 20 znaků (server kratší
     *  ADMIN_TOKEN vůbec nepřijme jako nastavený). */
    public static final int ADMIN_TOKEN_MIN_LENGTH = 20;

    public static boolean validAdminToken(String token) {
        return token != null
                && token.trim().length() >= ADMIN_TOKEN_MIN_LENGTH;
    }

    /**
     * Česká chyba administrace podle HTTP kódu a kódu chyby
     * serveru. Kód 0 = síť nedostupná (offline). Token se do
     * textu nikdy nedostane.
     */
    public static String adminErrorCzech(int httpCode, String error) {
        if (error == null) error = "";
        if (httpCode == 0) {
            return "Není připojení k internetu, nebo server "
                    + "neodpovídá. Zkontroluj připojení a zkus "
                    + "to znovu.";
        }
        switch (error) {
            case "admin_not_configured":
                return "Administrace není na serveru nastavená "
                        + "(chybí ADMIN_TOKEN, nebo je kratší "
                        + "než 20 znaků).";
            case "admin_unauthorized":
                return "Token nesouhlasí. Zkontroluj token "
                        + "administrace a zkus to znovu.";
            case "no_price_target":
                return "Hlášení nemá konkrétní cenu ke smazání.";
            case "no_edit_target":
                return "K tomuto hlášení nejde vrátit úpravu.";
            case "no_edit_to_revert":
                return "Stanice nemá žádnou úpravu k vrácení.";
            case "not_community_station":
                return "Stanice není komunitní, smazat ji nejde.";
            case "author_unknown":
                return "Autora obsahu se nepodařilo určit, "
                        + "zablokovat zařízení nejde.";
            case "target_not_found":
            case "unknown_content_report":
                return "Hlášení nebo nahlášený obsah už na "
                        + "serveru není. Obnov seznam.";
            case "already_resolved":
                return "Hlášení už bylo vyřízeno. Obnov seznam.";
            case "unknown_action":
                return "Server akci nepoznal. Obnov seznam "
                        + "a zkus to znovu.";
            case "invalid_status":
            case "invalid_json":
                return "Server požadavek odmítl jako neplatný.";
            default:
                break;
        }
        if (httpCode == 401) {
            return "Token nesouhlasí. Zkontroluj token "
                    + "administrace a zkus to znovu.";
        }
        if (httpCode == 503) {
            return "Administrace není na serveru nastavená, "
                    + "nebo je server dočasně nedostupný.";
        }
        if (httpCode == 429) {
            return "Příliš mnoho požadavků, zkus to za chvíli.";
        }
        if (httpCode >= 500) {
            return "Server hlásí chybu, zkus to za chvíli znovu.";
        }
        return "Server požadavek odmítl (chyba " + httpCode + ").";
    }

    // ------------- přednost ověřené ceny (v0.10.21)
    // Server (0.4.2) posílá pro stanici+palivo nejnovější
    // ověřenou i nejnovější neověřenou cenu. Jako aktuální
    // (seznam, mapa, trasa, Android Auto) se ukazuje ověřená,
    // dokud není stará; novější neověřená ji nepřepíše, jen se
    // v detailu stanice ukáže navíc jako čekající. Když je
    // ověřená stará a neověřená čerstvá, aktuální je neověřená
    // s popiskem. Stará = starší než okno podle paliva
    // (7 dní, LPG/CNG 14 dní, AdBlue 30 dní; stejná okna,
    // podle kterých server nastavuje příznak stale – aplikace
    // si stáří dopočítá i z cache, když příznak chybí nebo
    // cena v cache mezitím zestárla).

    /** Okno čerstvosti ceny ve dnech podle paliva. */
    public static int staleWindowDays(String fuel) {
        String f = fuel == null ? "" : fuel.trim().toLowerCase(Locale.ROOT);
        if ("lpg".equals(f) || "cng".equals(f)) return 14;
        if ("adblue".equals(f)) return 30;
        return 7;
    }

    /** Je cena stará? Přesně na hranici okna ještě čerstvá. */
    public static boolean isStalePrice(String fuel, long timestampMs,
                                       long nowMs) {
        if (timestampMs <= 0) return true;
        long windowMs = staleWindowDays(fuel) * 24L * 60 * 60 * 1000;
        return nowMs - timestampMs > windowMs;
    }

    private static boolean effectivelyStale(Price p, String fuel,
                                            long nowMs) {
        return p.stale || isStalePrice(fuel, p.timestampMs, nowMs);
    }

    /**
     * Aktuální cena z ověřeného a neověřeného kandidáta
     * (kterýkoli může být null):
     * - jen jeden kandidát = ten;
     * - ověřená čerstvá = ověřená, i když je neověřená novější;
     * - ověřená stará + neověřená čerstvá = neověřená;
     * - obě staré = novější z nich (při shodě ověřená),
     *   ukazuje se s popiskem stará (a případně neověřená).
     */
    public static Price preferredPrice(Price verified, Price unverified,
                                       String fuel, long nowMs) {
        if (verified == null) return unverified;
        if (unverified == null) return verified;
        boolean verifiedStale = effectivelyStale(verified, fuel, nowMs);
        boolean unverifiedStale =
                effectivelyStale(unverified, fuel, nowMs);
        if (!verifiedStale) return verified;
        if (!unverifiedStale) return unverified;
        return unverified.timestampMs > verified.timestampMs
                ? unverified : verified;
    }

    /**
     * Aktuální cena z libovolného seznamu kandidátů pro tutéž
     * stanici+palivo (server může poslat obě ceny jako zvláštní
     * položky i duplicity): vezme se nejnovější ověřená
     * a nejnovější neověřená a použije se preferredPrice.
     * Cena bez příznaku unverified platí jako ověřená
     * (starý server / místní záznam bez stavu ověření).
     */
    public static Price preferredFromCandidates(
            java.util.List<Price> candidates, String fuel, long nowMs) {
        Price verified = null;
        Price unverified = null;
        if (candidates != null) {
            for (Price p : candidates) {
                if (p == null) continue;
                if (p.unverified) {
                    if (unverified == null
                            || p.timestampMs >= unverified.timestampMs) {
                        unverified = p;
                    }
                } else if (verified == null
                        || p.timestampMs >= verified.timestampMs) {
                    verified = p;
                }
            }
        }
        return preferredPrice(verified, unverified, fuel, nowMs);
    }

    /**
     * Druhá cena navíc pro detail stanice, nebo null:
     * - aktuální je ověřená a existuje novější neověřená =
     *   ta neověřená (čeká na potvrzení, aktuální není);
     * - aktuální je neověřená a existuje ověřená = ta ověřená
     *   (stará, pro srovnání);
     * - neověřená starší než ověřená je překonaná, v detailu
     *   se navíc neukazuje.
     */
    public static Price secondaryDetailPrice(Price verified,
                                             Price unverified,
                                             String fuel, long nowMs) {
        if (verified == null || unverified == null) return null;
        Price preferred = preferredPrice(verified, unverified,
                fuel, nowMs);
        if (preferred == verified) {
            return unverified.timestampMs > verified.timestampMs
                    ? unverified : null;
        }
        return verified;
    }

    /**
     * Aktuální cena pro zobrazení ze všech kandidátů stanice+
     * paliva (v0.10.22): místní vlastní cena, komunitní ověřená
     * a komunitní neověřená (kterýkoli může být null).
     * Ověřený kandidát = nejnovější z komunitní ověřené a vlastní
     * odeslané ověřené; neověřený kandidát = nejnovější
     * z komunitní neověřené a vlastní ceny, která ověřená není
     * (odeslaná neověřená, čekající ve frontě, odmítnutá
     * komunitou i místní bez záznamu ve frontě). Pak platí
     * preferredPrice: čerstvá ověřená vyhrává i nad novější
     * neověřenou/odmítnutou místní cenou, takže vlastní testovací
     * cena, kterou komunita nepřijala, skutečnou ověřenou cenu
     * v seznamu neschová. Bez čerstvé ověřené se ukáže
     * neověřený kandidát a priceStatusLabel ho popíše.
     */
    public static Price chooseDisplayPrice(Price local,
                                           Price communityVerified,
                                           Price communityUnverified,
                                           String fuel, long nowMs) {
        Price verified = communityVerified;
        Price unverified = communityUnverified;
        if (local != null) {
            if (localIsVerified(local)) {
                if (verified == null
                        || local.timestampMs >= verified.timestampMs) {
                    verified = local;
                }
            } else if (unverified == null
                    || local.timestampMs >= unverified.timestampMs) {
                unverified = local;
            }
        }
        return preferredPrice(verified, unverified, fuel, nowMs);
    }

    // ----------------- upozornění na ověření ceny (v0.10.21)
    // GET /v1/my-reports (server 0.4.2) vrací vlastní hlášení
    // cen s příznaky verified/hidden. Oznámení v telefonu se
    // ukáže jen při přechodu neověřená -> ověřená, který
    // aplikace sama viděla: cena poprvé viděná už ověřená
    // (staré ceny při prvním zapnutí) oznámení nevyvolá
    // a skrytá hlášení nikdy. Čisté rozhodnutí níže, síť
    // a oznámení řeší VerifiedPriceNotifier.

    // Stav vlastního hlášení v seznamu Moje hlášení (v0.10.26).
    // Serverová hlášení mají stav podle verified/hidden, místní
    // podle fronty odeslání; bez fronty je hlášení jen v telefonu.
    public static final int OWN_VERIFIED = 0;
    public static final int OWN_UNVERIFIED = 1;
    public static final int OWN_HIDDEN = 2;
    public static final int OWN_PENDING = 3;
    public static final int OWN_AWAITING_CONFIRMATION = 4;
    public static final int OWN_REJECTED = 5;
    public static final int OWN_LOCAL_ONLY = 6;

    /** Jedno vlastní hlášení ceny ze serveru (/v1/my-reports)
     *  nebo z místních záznamů telefonu (Moje hlášení). */
    public static class MyReport {
        public long id;
        public String stationId = "";
        public String stationName = "";
        public String stationAddress = "";
        public String fuel = "";
        public double price;
        public String currency = "CZK";
        public boolean verified;
        public boolean hidden;
        public long timestampMs;
        public int status = OWN_VERIFIED;
        /** Čas místního záznamu (records.json), 0 = jen server. */
        public long localRecordTs;
        /** Klíč položky fronty odeslání, prázdné = bez fronty. */
        public String queueKey = "";

        public MyReport(long id, String stationName, String fuel,
                        double price, String currency,
                        boolean verified, boolean hidden) {
            this.id = id;
            this.stationName = stationName == null ? "" : stationName;
            this.fuel = fuel == null ? "" : fuel;
            this.price = price;
            this.currency = currency == null ? "CZK" : currency;
            this.verified = verified;
            this.hidden = hidden;
        }
    }

    /** Výsledek rozhodnutí: koho upozornit a nový uložený stav. */
    public static class VerifiedDecision {
        public final java.util.List<MyReport> toNotify =
                new java.util.ArrayList<>();
        public final java.util.Set<Long> seenUnverified =
                new java.util.HashSet<>();
        public final java.util.Set<Long> notified =
                new java.util.HashSet<>();
    }

    /**
     * Rozhodnutí o oznámeních podle aktuálního seznamu vlastních
     * hlášení a uloženého stavu (seenUnverified = hlášení viděná
     * jako neověřená, notified = už oznámená / známá ověřená).
     * Nový stav se ořízne na hlášení z aktuální odpovědi
     * (server vrací nejnovějších 100), aby množiny nerostly
     * donekonečna; vyřazené hlášení se už v odpovědi neobjeví
     * a kdyby přece, poprvé viděné ověřené stejně neoznamuje.
     * Skryté hlášení se ignoruje (neoznamuje se ani nemaže
     * z seenUnverified), takže po případném odkrytí a ověření
     * oznámení ještě přijde.
     */
    public static VerifiedDecision decideVerifiedNotifications(
            java.util.List<MyReport> reports,
            java.util.Set<Long> seenUnverified,
            java.util.Set<Long> notified) {
        VerifiedDecision out = new VerifiedDecision();
        if (reports == null) return out;
        java.util.Set<Long> currentIds = new java.util.HashSet<>();
        for (MyReport r : reports) {
            if (r != null && r.id > 0) currentIds.add(r.id);
        }
        if (seenUnverified != null) {
            for (Long id : seenUnverified) {
                if (id != null && currentIds.contains(id)) {
                    out.seenUnverified.add(id);
                }
            }
        }
        if (notified != null) {
            for (Long id : notified) {
                if (id != null && currentIds.contains(id)) {
                    out.notified.add(id);
                }
            }
        }
        for (MyReport r : reports) {
            if (r == null || r.id <= 0 || r.hidden) continue;
            if (r.verified) {
                boolean wasSeenUnverified =
                        out.seenUnverified.remove(r.id);
                if (wasSeenUnverified && !out.notified.contains(r.id)) {
                    out.toNotify.add(r);
                }
                // I poprvé viděná ověřená se zapamatuje jako
                // známá, aby nikdy neoznamovala dodatečně.
                out.notified.add(r.id);
            } else if (!out.notified.contains(r.id)) {
                out.seenUnverified.add(r.id);
            }
        }
        return out;
    }

    /** Cena česky s měnou, např. "38,70 Kč" nebo "1,75 €". */
    public static String formatVerifiedPrice(double price,
                                             String currency) {
        String amount = String.format(new Locale("cs", "CZ"),
                "%.2f", price);
        if ("EUR".equals(currency)) return amount + " €";
        if (currency == null || currency.isEmpty()
                || "CZK".equals(currency)) {
            return amount + " Kč";
        }
        return amount + " " + currency;
    }

    /** Text oznámení: "Orlen Březová · NATURAL 95 · 38,70 Kč". */
    public static String verifiedNotificationText(String stationName,
                                                  String fuelLabel,
                                                  double price,
                                                  String currency) {
        String station = stationName == null
                || stationName.trim().isEmpty()
                ? "Stanice" : stationName.trim();
        String fuel = fuelLabel == null || fuelLabel.trim().isEmpty()
                ? "" : " · " + fuelLabel.trim();
        return station + fuel + " · "
                + formatVerifiedPrice(price, currency);
    }

    /** Stabilní id oznámení pro hlášení (nikdy 0, pro každé
     *  hlášení prakticky jedinečné), aby se oznámení
     *  nepřepisovala navzájem. */
    public static int verifiedNotificationId(long reportId) {
        int id = (int) (reportId ^ (reportId >>> 32)) & 0x7fffffff;
        return id == 0 ? 1 : id;
    }

    /** Stav serverového hlášení podle příznaků verified/hidden. */
    public static int ownStatusFromServer(boolean verified,
                                          boolean hidden) {
        if (hidden) return OWN_HIDDEN;
        return verified ? OWN_VERIFIED : OWN_UNVERIFIED;
    }

    /** Stav místního hlášení podle položky fronty odeslání;
     *  bez položky fronty (null) je hlášení jen v telefonu. */
    public static int ownStatusFromQueue(String queueStatus,
                                         boolean unverified,
                                         boolean awaitingConfirmation) {
        if (queueStatus == null) return OWN_LOCAL_ONLY;
        switch (localStatusFromQueue(queueStatus, unverified,
                awaitingConfirmation)) {
            case LOCAL_SENT_VERIFIED:
                return OWN_VERIFIED;
            case LOCAL_SENT_UNVERIFIED:
                return OWN_UNVERIFIED;
            case LOCAL_PENDING:
                return OWN_PENDING;
            case LOCAL_AWAITING_CONFIRMATION:
                return OWN_AWAITING_CONFIRMATION;
            case LOCAL_REJECTED:
                return OWN_REJECTED;
            default:
                return OWN_LOCAL_ONLY;
        }
    }

    // Barevná skupina stavu v Moje hlášení (v0.10.28):
    // ověřená zeleně, čekající oranžově, nepřijatá/skrytá
    // červeně, jen v telefonu šedě. Konkrétní odstín podle
    // tématu volí MainActivity, aby byl čitelný v obou.
    public static final int OWN_COLOR_GREEN = 0;
    public static final int OWN_COLOR_ORANGE = 1;
    public static final int OWN_COLOR_RED = 2;
    public static final int OWN_COLOR_GREY = 3;

    public static int ownReportStatusColorKind(int status) {
        switch (status) {
            case OWN_VERIFIED:
                return OWN_COLOR_GREEN;
            case OWN_UNVERIFIED:
            case OWN_PENDING:
            case OWN_AWAITING_CONFIRMATION:
                return OWN_COLOR_ORANGE;
            case OWN_REJECTED:
            case OWN_HIDDEN:
                return OWN_COLOR_RED;
            default:
                return OWN_COLOR_GREY;
        }
    }

    /** Český popisek stavu v Moje hlášení. */
    public static String ownReportStatusLabel(int status) {
        switch (status) {
            case OWN_VERIFIED:
                return "ověřená";
            case OWN_UNVERIFIED:
                return "neověřená – čeká na potvrzení";
            case OWN_HIDDEN:
                return "skrytá komunitou";
            case OWN_PENDING:
                return "čeká na odeslání";
            case OWN_AWAITING_CONFIRMATION:
                return "čeká na potvrzení ceny";
            case OWN_REJECTED:
                return "nepřijatá komunitou";
            default:
                return "jen v telefonu";
        }
    }

    /**
     * Sloučí serverová a místní vlastní hlášení pro Moje hlášení:
     * totéž hlášení (stejné reportId) se ukáže jednou – serverový
     * stav vyhrává a místní záznam mu doplní adresu stanice
     * a čas záznamu pro smazání z telefonu. Místní hlášení bez
     * serverového protějšku (čekající, odmítnutá, jen v telefonu,
     * případně odeslaná mimo nejnovějších 100 ze serveru)
     * zůstávají v seznamu. Řazení od nejnovějšího.
     */
    public static java.util.List<MyReport> mergeOwnReports(
            java.util.List<MyReport> server,
            java.util.List<MyReport> local) {
        java.util.List<MyReport> out = new java.util.ArrayList<>();
        java.util.Map<Long, MyReport> byId =
                new java.util.HashMap<>();
        if (server != null) {
            for (MyReport r : server) {
                if (r == null) continue;
                out.add(r);
                if (r.id > 0) byId.put(r.id, r);
            }
        }
        if (local != null) {
            for (MyReport r : local) {
                if (r == null) continue;
                MyReport same = r.id > 0 ? byId.get(r.id) : null;
                if (same == null) {
                    out.add(r);
                    continue;
                }
                if (same.stationAddress == null
                        || same.stationAddress.isEmpty()) {
                    same.stationAddress = r.stationAddress;
                }
                if (same.stationName == null
                        || same.stationName.isEmpty()) {
                    same.stationName = r.stationName;
                }
                if (same.localRecordTs == 0) {
                    same.localRecordTs = r.localRecordTs;
                }
                if (same.queueKey == null || same.queueKey.isEmpty()) {
                    same.queueKey = r.queueKey;
                }
            }
        }
        out.sort((a, b) -> Long.compare(b.timestampMs, a.timestampMs));
        return out;
    }

    /** Skupina vlastních hlášení jedné stanice (Moje hlášení
     *  seskupené podle pumpy, v0.10.27). */
    public static class MyReportGroup {
        public String key = "";
        public String stationId = "";
        public String stationName = "";
        public String stationAddress = "";
        public final java.util.List<MyReport> reports =
                new java.util.ArrayList<>();
        public long latestMs;
    }

    /**
     * Seskupí vlastní hlášení podle stanice: klíč je stationId,
     * bez něj název + adresa. Skupiny i hlášení uvnitř jsou
     * řazené od nejnovějšího.
     */
    public static java.util.List<MyReportGroup>
            groupOwnReportsByStation(
                    java.util.List<MyReport> reports) {
        java.util.List<MyReportGroup> out =
                new java.util.ArrayList<>();
        if (reports == null) return out;
        java.util.Map<String, MyReportGroup> byKey =
                new java.util.LinkedHashMap<>();
        for (MyReport r : reports) {
            if (r == null) continue;
            String key = r.stationId != null
                    && !r.stationId.isEmpty()
                    ? "id:" + r.stationId
                    : "name:" + (r.stationName == null
                            ? "" : r.stationName) + "|"
                            + (r.stationAddress == null
                                    ? "" : r.stationAddress);
            MyReportGroup g = byKey.get(key);
            if (g == null) {
                g = new MyReportGroup();
                g.key = key;
                g.stationId = r.stationId == null ? "" : r.stationId;
                g.stationName = r.stationName == null
                        ? "" : r.stationName;
                g.stationAddress = r.stationAddress == null
                        ? "" : r.stationAddress;
                byKey.put(key, g);
                out.add(g);
            }
            if ((g.stationName == null || g.stationName.isEmpty())
                    && r.stationName != null) {
                g.stationName = r.stationName;
            }
            if ((g.stationAddress == null
                    || g.stationAddress.isEmpty())
                    && r.stationAddress != null) {
                g.stationAddress = r.stationAddress;
            }
            g.reports.add(r);
            if (r.timestampMs > g.latestMs) {
                g.latestMs = r.timestampMs;
            }
        }
        for (MyReportGroup g : out) {
            g.reports.sort((a, b) ->
                    Long.compare(b.timestampMs, a.timestampMs));
        }
        out.sort((a, b) -> Long.compare(b.latestMs, a.latestMs));
        return out;
    }

    // ------------------- podmínky používání (v0.10.26)
    // Vlastní znění inspirované běžnou praxí komunitních
    // aplikací; neopisuje text žádné jiné aplikace.

    public static final String TERMS_TITLE = "Podmínky používání";

    public static final String TERMS_TEXT =
            "Ceny pohonných hmot a informace o čerpacích stanicích "
            + "v aplikaci Ceny u pumpy zadávají sami uživatelé. "
            + "Ceny se mohou rychle měnit a zadané údaje nemusí "
            + "vždy odpovídat skutečnosti – před tankováním si "
            + "cenu vždy ověř přímo na stanici.\n\n"
            + "Provozovatel aplikace neodpovídá za přesnost, "
            + "úplnost ani aktuálnost cen a informací o stanicích "
            + "a nenese odpovědnost za problémy či škody, které "
            + "by mohly vzniknout používáním aplikace nebo "
            + "spoléháním se na údaje v ní uvedené.\n\n"
            + "Zadávej jen ceny, které jsi skutečně viděl na "
            + "stanici, a neupravuj údaje stanic nepravdivě. "
            + "Falešné ceny, urážlivé názvy a spam lze nahlásit "
            + "tlačítkem Nahlásit; provozovatel může takový obsah "
            + "smazat a zařízení, které opakovaně škodí, "
            + "zablokovat.\n\n"
            + "Přečtení cen z fotografie cenového totemu je "
            + "experimentální funkce. Rozpoznané ceny nemusí vždy "
            + "odpovídat skutečnosti, proto je před uložením vždy "
            + "zkontroluj a případně oprav.\n\n"
            + "Pokračováním v používání aplikace s těmito "
            + "podmínkami souhlasíš.";

    /** Upozornění u focení totemu v okně zadání cen. */
    public static final String OCR_EXPERIMENTAL_NOTE =
            "Focení cenového totemu je experimentální funkce. "
            + "Rozpoznané ceny nemusí vždy odpovídat skutečnosti "
            + "– před uložením je vždy zkontroluj a případně oprav.";

    /** Adresa z GPS: "Ulice číslo, PSČ Město"; prázdné části
     *  se vynechají, vše prázdné = prázdný řetězec. */
    public static String formatAddress(String road, String houseNumber,
                                       String postcode, String city) {
        String r = road == null ? "" : road.trim();
        String h = houseNumber == null ? "" : houseNumber.trim();
        String pc = postcode == null ? "" : postcode.trim();
        String c = city == null ? "" : city.trim();
        StringBuilder sb = new StringBuilder();
        if (!r.isEmpty()) {
            sb.append(r);
            if (!h.isEmpty()) sb.append(' ').append(h);
        }
        StringBuilder town = new StringBuilder();
        if (!pc.isEmpty()) town.append(pc);
        if (!c.isEmpty()) {
            if (town.length() > 0) town.append(' ');
            town.append(c);
        }
        if (town.length() > 0) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(town);
        }
        return sb.toString();
    }
}
