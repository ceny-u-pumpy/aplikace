package cz.marek.cenyupumpy;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Map;

import javax.net.ssl.SSLHandshakeException;

/**
 * Jediná cesta všech komunitních požadavků na server
 * (v0.10.29, přechod subdomény polakmarek75 → aplikacemarek).
 * Používají ji MainActivity (httpJson i httpAdmin),
 * VerifiedPriceNotifier (/v1/my-reports) i Android Auto
 * (PumpyCarAppService, stahování cen) – žádný komunitní
 * požadavek nejde mimo ni, takže žádný nezůstane jen na
 * staré adrese.
 *
 * Pořadí a bezpečnost (čistá logika v CommunityLogic):
 *  1. Požadavek jde na zapamatovanou adresu (výchozí stará).
 *     Dokud stará odpovídá jako náš server, na novou adresu
 *     se neposílá vůbec nic – ani token, ani probe.
 *  2. Jen když pokus na staré adrese selže jako zrušená
 *     subdoména (ATTEMPT_GONE: DNS/připojení před odesláním,
 *     HTTP 404/530 či jiná cizí odpověď bez tvaru našeho
 *     API), ověří se nová adresa neautentizovaným
 *     GET /v1/health – bez tokenu zařízení, bez admin
 *     tokenu a bez těla. Token tedy na novou adresu nikdy
 *     nejde dřív, než health prokáže, že je to náš server.
 *  3. Když health odpoví {ok:true, stations>0, version},
 *     nová adresa se zapamatuje natrvalo (soukromé prefs
 *     "community", klíč server_base) i pro běh procesu
 *     a původní požadavek se na ní zopakuje. Opakování
 *     nemůže vytvořit duplicitu: ATTEMPT_GONE znamená, že
 *     první pokus prokazatelně nedorazil k workeru (nic se
 *     neodeslalo, nebo odpověděla jen Cloudflare hrana).
 *     Po nejednoznačném selhání (timeout po odeslání těla,
 *     chyba zápisu/čtení, 5xx bez tvaru API) se nepřepíná
 *     ani neopakuje – ochrana proti duplicitám tak nezávisí
 *     na dedupe serveru; fronta odeslání to zkusí později,
 *     případně už na nové adrese po přepnutí přes GET.
 *  4. Když health na nové adrese neprojde (subdoména ještě
 *     není Markova, worker tam neběží, cizí odpověď),
 *     nic se neukládá, token se tam neposlal a volajícímu
 *     se vrátí výsledek původního pokusu na staré adrese,
 *     takže se chová jako dosavadní výpadek sítě.
 * Přepnutí je jednosměrné; z nové adresy se aplikace sama
 * na starou nevrací.
 *
 * Volat jen z pozadí. Vrací {HTTP kód, tělo}; kód 0 = síťové
 * selhání (jako dosavadní httpJson/httpAdmin).
 */
final class CommunityHttp {

    private static final String PREFS = "community";
    private static final String KEY_BASE = "server_base";

    /** Zapamatovaná adresa pro běh procesu; null = ještě
     *  nenačteno z preferencí. */
    private static volatile String preferredBase;

    private CommunityHttp() {
    }

    static final class Result {
        final int code;
        final String body;

        Result(int code, String body) {
            this.code = code;
            this.body = body == null ? "" : body;
        }
    }

    private static final class Attempt {
        final Result result;
        final int classification;

        Attempt(Result result, int classification) {
            this.result = result;
            this.classification = classification;
        }
    }

    /**
     * Komunitní požadavek na path (vč. query) s volitelným
     * JSON tělem a hlavičkami (tokeny). Hlavičky i tělo jdou
     * na novou adresu až po ověření health, viz výše.
     */
    static Result request(Context ctx, String method, String path,
                          String jsonBody,
                          Map<String, String> headers,
                          String userAgent) {
        String base = preferred(ctx);
        Attempt first = attempt(base, method, path, jsonBody,
                headers, userAgent);
        if (!CommunityLogic.shouldTryNewBase(
                CommunityLogic.NEW_BASE_URL.equals(base),
                first.classification)) {
            return first.result;
        }
        if (!probeNewBase()) {
            return first.result;
        }
        rememberNewBase(ctx);
        Attempt second = attempt(CommunityLogic.NEW_BASE_URL,
                method, path, jsonBody, headers, userAgent);
        return second.result;
    }

    private static String preferred(Context ctx) {
        String base = preferredBase;
        if (base == null) {
            String persisted = null;
            if (ctx != null) {
                persisted = ctx.getSharedPreferences(PREFS,
                        Context.MODE_PRIVATE).getString(KEY_BASE, null);
            }
            base = CommunityLogic.resolvePreferredBase(persisted);
            preferredBase = base;
        }
        return base;
    }

    private static void rememberNewBase(Context ctx) {
        preferredBase = CommunityLogic.NEW_BASE_URL;
        if (ctx != null) {
            SharedPreferences p = ctx.getSharedPreferences(PREFS,
                    Context.MODE_PRIVATE);
            p.edit().putString(KEY_BASE,
                    CommunityLogic.NEW_BASE_URL).apply();
        }
    }

    /** Neautentizované ověření nové adresy: GET /v1/health
     *  bez tokenu i těla. True jen při tvaru našeho serveru. */
    private static boolean probeNewBase() {
        Attempt probe = attempt(CommunityLogic.NEW_BASE_URL,
                "GET", "/v1/health", null, null,
                "CenyUPumpy Android");
        if (probe.result.code != 200) return false;
        try {
            JSONObject json = new JSONObject(probe.result.body);
            return CommunityLogic.isOurHealthResponse(
                    probe.result.code,
                    json.optBoolean("ok", false),
                    json.optLong("stations", 0),
                    json.optString("version", ""));
        } catch (Exception e) {
            return false;
        }
    }

    private static Attempt attempt(String base, String method,
                                   String path, String jsonBody,
                                   Map<String, String> headers,
                                   String userAgent) {
        HttpURLConnection conn = null;
        boolean bodySent = false;
        boolean writing = false;
        try {
            conn = (HttpURLConnection) new URL(base + path)
                    .openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setRequestMethod(method);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", userAgent);
            if (headers != null) {
                for (Map.Entry<String, String> h : headers.entrySet()) {
                    conn.setRequestProperty(h.getKey(), h.getValue());
                }
            }
            if (jsonBody != null) {
                byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type",
                        "application/json; charset=utf-8");
                conn.setFixedLengthStreamingMode(bytes.length);
                writing = true;
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(bytes);
                }
                writing = false;
                bodySent = true;
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 400 ? conn.getErrorStream()
                    : conn.getInputStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(in,
                                StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                }
            }
            String body = sb.toString();
            return new Attempt(new Result(code, body),
                    classifyBody(code, body));
        } catch (Exception e) {
            int failure = failureKind(e, writing, bodySent);
            return new Attempt(new Result(0, ""),
                    CommunityLogic.classifyAttempt(0, failure,
                            null, false));
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Druh selhání podle výjimky a fáze. Chyby připojení
     *  (DNS, odmítnutí, timeout připojení, TLS handshake)
     *  znamenají, že se nic neodeslalo – i když nastanou při
     *  getOutputStream(), které připojení teprve navazuje.
     *  Timeout při zápisu/čtení po navázání spojení je
     *  nejednoznačný. */
    private static int failureKind(Exception e, boolean writing,
                                   boolean bodySent) {
        if (e instanceof UnknownHostException
                || e instanceof ConnectException
                || e instanceof SSLHandshakeException) {
            return CommunityLogic.FAILURE_CONNECT;
        }
        if (e instanceof SocketTimeoutException) {
            // HttpURLConnection nerozliší timeout připojení od
            // timeoutu čtení, takže je vždy nejednoznačný:
            // požadavek mohl dorazit a zpracovat se. Přepnutí
            // na novou adresu pak zajistí až další požadavek,
            // který po zrušení subdomény skončí DNS chybou
            // nebo cizí 404/530.
            return CommunityLogic.FAILURE_READ;
        }
        if (writing) return CommunityLogic.FAILURE_WRITE;
        if (bodySent) return CommunityLogic.FAILURE_READ;
        return CommunityLogic.FAILURE_OTHER;
    }

    /** Klasifikace HTTP odpovědi podle tvaru JSON těla. */
    private static int classifyBody(int code, String body) {
        String error = null;
        boolean knownShape = false;
        try {
            JSONObject json = new JSONObject(body);
            if (json.has("error")) {
                error = json.optString("error", null);
            }
            Iterator<String> keys = json.keys();
            while (keys.hasNext()) {
                if (CommunityLogic.isKnownApiKey(keys.next())) {
                    knownShape = true;
                    break;
                }
            }
        } catch (Exception ignored) {
            // Ne-JSON tělo: cizí odpověď (Cloudflare stránka…).
        }
        return CommunityLogic.classifyAttempt(code,
                CommunityLogic.FAILURE_NONE, error, knownShape);
    }
}
