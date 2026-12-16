package cz.marek.cenyupumpy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Čistá logika pro vytažení cen z OCR textu (bez závislostí na Androidu,
 * aby šla otestovat i na počítači).
 *
 * Ceny na totemech bývají ve tvaru 36,90 / 36.90 / 1,749 (EUR).
 * Někdy OCR přečte desetinnou část jako horní index bez čárky, např. "36 90".
 */
public final class PriceParser {

    public static final String KEY_95 = "natural95";
    public static final String KEY_98 = "natural98";
    public static final String KEY_DIESEL = "diesel";
    public static final String KEY_LPG = "lpg";
    public static final String KEY_100 = "natural100";
    public static final String KEY_CNG = "cng";
    public static final String KEY_ADBLUE = "adblue";

    // 36,90 | 36.90 | 1,749 | 36,9
    private static final Pattern PRICE = Pattern.compile(
            "(?<![0-9])([0-9]{1,3})[.,]([0-9]{2,3})(?![0-9])");
    // 36 90 (chybějící čárka) – jen dvoučíslicová desetinná část
    private static final Pattern PRICE_SPACE = Pattern.compile(
            "(?<![0-9])([0-9]{1,3})\\s+([0-9]{2})(?![0-9])");

    private PriceParser() {
    }

    /**
     * Opraví typické záměny LED displeje v číselném okolí: O→0,
     * l/I/|→1, S→5 a mezery mezi číslicemi ("3 8 . 9 0" → "38.90",
     * "4l.10" → "41.10", "37.9O" → "37.90"). Mění jen znaky těsně
     * u číslic, aby se nepoškodily názvy paliv.
     */
    static String fixLedDigits(String text) {
        if (text == null) return "";
        String t = text;
        // Mezery mezi jednotlivými číslicemi LED displeje
        // ("3 8 . 9 0") a kolem desetinné tečky/čárky. Tvar
        // "36 90" (chybějící čárka) se neslepuje, řeší ho
        // PRICE_SPACE.
        Matcher spaced = Pattern.compile("[0-9](?:\\s+[0-9]){2,}").matcher(t);
        StringBuffer buf = new StringBuffer();
        while (spaced.find()) {
            spaced.appendReplacement(buf,
                    spaced.group().replaceAll("\\s+", ""));
        }
        spaced.appendTail(buf);
        t = buf.toString();
        t = t.replaceAll("(?<![0-9A-Za-z])([0-9])\\s+([0-9])\\s*([.,])",
                "$1$2$3");
        t = t.replaceAll("([.,])\\s*([0-9])\\s+([0-9])(?![0-9])",
                "$1$2$3");
        t = t.replaceAll("(?<=[0-9])\\s*([.,])\\s*(?=[0-9])", "$1");
        // Písmena zaměněná za číslice uvnitř ceny.
        StringBuilder sb = new StringBuilder(t);
        for (int i = 0; i < sb.length(); i++) {
            char c = sb.charAt(i);
            char fixed = 0;
            if (c == 'O' || c == 'o' || c == 'Q') fixed = '0';
            else if (c == 'l' || c == 'I' || c == '|') fixed = '1';
            else if (c == 'S') fixed = '5';
            else if (c == 'B') fixed = '8';
            if (fixed == 0) continue;
            boolean nearDigit = (i > 0 && (Character.isDigit(sb.charAt(i - 1))
                    || sb.charAt(i - 1) == '.' || sb.charAt(i - 1) == ','))
                    || (i + 1 < sb.length()
                    && (Character.isDigit(sb.charAt(i + 1))
                    || sb.charAt(i + 1) == '.' || sb.charAt(i + 1) == ','));
            if (nearDigit) sb.setCharAt(i, fixed);
        }
        return sb.toString();
    }

    /** Řádek, který není palivo: směs do ostřikovačů, akce, odměny. */
    static boolean isNonFuelLine(String rawLine) {
        String line = normalizeLine(rawLine);
        return line.contains("smes") || line.contains("ostrikovac")
                || line.contains("washer") || line.contains("wiper")
                || line.contains("zdarma") || line.contains("sleva")
                || line.contains("odmena") || line.contains("lahev")
                || line.contains("nonstop") || line.contains("samoobsluz")
                || line.contains("tankovani");
    }

    private static String normalizeLine(String rawLine) {
        return java.text.Normalizer.normalize(
                        rawLine == null ? "" : rawLine.toLowerCase(Locale.ROOT),
                        java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('-', ' ').replaceAll("\\s+", " ");
    }

    /** Všechny věrohodné ceny z textu, v pořadí výskytu, bez duplicit. */
    public static List<Double> extractPrices(String text) {
        List<Double> out = new ArrayList<>();
        if (text == null) return out;
        for (String rawLine : text.split("\\R")) {
            if (isNonFuelLine(rawLine)) continue;
            String line = fixLedDigits(rawLine);
            Matcher m = PRICE.matcher(line);
            boolean found = false;
            while (m.find()) {
                double v = parse(m.group(1), m.group(2));
                if (isPlausible(v)) {
                    found = true;
                    if (!containsClose(out, v)) out.add(v);
                }
            }
            if (!found) {
                Matcher m2 = PRICE_SPACE.matcher(line);
                while (m2.find()) {
                    double v = parse(m2.group(1), m2.group(2));
                    if (isPlausible(v) && !containsClose(out, v)) out.add(v);
                }
            }
        }
        return out;
    }

    /**
     * Rozdělí ceny do polí podle klíčových slov na řádku.
     * Co se nepodaří přiřadit podle názvu, doplní se v pořadí
     * Natural 95, Natural 98, Diesel, LPG do volných polí.
     * Výsledek je jen návrh – uživatel ho vždy kontroluje ručně.
     */
    public static Map<String, Double> assignToFields(String text) {
        return assignToFields(text, null);
    }

    /**
     * Jako assignToFields, ale holé štítky („100“, „95“, „diesel“)
     * se mapují na nabízené palivo stanice: když stanice nenabízí
     * NATURAL 100, ale VERVA 100 (Orlen Březová 15. 12. 2026),
     * patří cena z řádku „100“ do VERVA 100 a nevzniká pole
     * NATURAL 100. Výslovný název paliva se nikdy nepřemapuje.
     */
    public static Map<String, Double> assignToFields(String text,
                                                     Set<String> offered) {
        Map<String, Double> result = new LinkedHashMap<>();
        if (text == null) return result;
        List<Double> unassigned = new ArrayList<>();

        // Štítek paliva bývá na řádku nad cenou (Shell: "FuelSave
        // Diesel" / "41.10"), proto si poslední štítek pamatujeme
        // a použijeme pro následující cenu bez vlastního štítku.
        String pendingKey = null;
        for (String rawLine : text.split("\\R")) {
            if (isNonFuelLine(rawLine)) {
                pendingKey = null;
                continue;
            }
            String line = rawLine.toLowerCase(Locale.ROOT);
            List<Double> prices = extractPrices(rawLine);
            String key = keyForLine(line, offered);
            if (prices.isEmpty()) {
                if (key != null) pendingKey = key;
                continue;
            }
            if (key == null) key = pendingKey;
            pendingKey = null;
            for (Double price : prices) {
                if (key != null && !result.containsKey(key)) {
                    result.put(key, price);
                } else if (!containsClose(new ArrayList<>(result.values()), price)
                        && !containsClose(unassigned, price)) {
                    unassigned.add(price);
                }
            }
        }
        // Ceny bez štítku se NEpřiřazují odhadem podle pořadí:
        // v0.10.5 tak z řádku Verva Diesel vznikla vymyšlená
        // NATURAL 98. Bez štítku raději pole nechat prázdné.
        return result;
    }

    /**
     * Sloučí přiřazení z více OCR variant téže fotky (originál,
     * ořez, prahování…). Pro každé palivo vyhrává cena, kterou
     * přečetlo nejvíc variant; při shodě dřívější varianta.
     * Návrh vždy kontroluje uživatel.
     */
    public static Map<String, Double> mergeAssign(List<String> texts) {
        return mergeAssign(texts, null, null);
    }

    /**
     * Vážená verze: originál a málo upravené varianty mají vyšší
     * váhu než silně prahované, aby např. 38,70 z originálu
     * porazilo 38,10 (LED 7 čtená jako 1) z prahovaných variant
     * (Orlen Březová 15. 12. 2026).
     */
    public static Map<String, Double> mergeAssign(List<String> texts,
                                                  List<Double> weights,
                                                  Set<String> offered) {
        Map<String, Map<Double, Double>> votes = new LinkedHashMap<>();
        Map<String, Double> firstSeen = new LinkedHashMap<>();
        if (texts != null) {
            for (int i = 0; i < texts.size(); i++) {
                double w = weights != null && i < weights.size()
                        && weights.get(i) != null ? weights.get(i) : 1.0;
                for (Map.Entry<String, Double> e
                        : assignToFields(texts.get(i), offered).entrySet()) {
                    Map<Double, Double> byPrice = votes.get(e.getKey());
                    if (byPrice == null) {
                        byPrice = new LinkedHashMap<>();
                        votes.put(e.getKey(), byPrice);
                    }
                    byPrice.put(e.getValue(),
                            byPrice.getOrDefault(e.getValue(), 0.0) + w);
                    if (!firstSeen.containsKey(e.getKey())) {
                        firstSeen.put(e.getKey(), e.getValue());
                    }
                }
            }
        }
        Map<String, Double> result = new LinkedHashMap<>();
        for (Map.Entry<String, Map<Double, Double>> e : votes.entrySet()) {
            Double best = firstSeen.get(e.getKey());
            double bestVotes = -1;
            for (Map.Entry<Double, Double> pr : e.getValue().entrySet()) {
                if (pr.getValue() > bestVotes) {
                    bestVotes = pr.getValue();
                    best = pr.getKey();
                }
            }
            result.put(e.getKey(), best);
        }
        return result;
    }

    // ------------------------------------------------ prostorové OCR
    // v0.10.6: štítek a cena se párují podle souřadnic (bounding
    // boxů) ML Kit, ne podle pořadí textu. Textové pořadí míchalo
    // řádky totemu s okolím (ABB, hot dog) a ceny se posouvaly
    // k jiným palivům (Orlen Březová 14. 12. 2026).

    /** Jeden OCR prvek/řádek se souřadnicemi v původní fotce. */
    public static final class Box {
        public final String text;
        public final float left, top, right, bottom;
        public Box(String text, float left, float top,
                   float right, float bottom) {
            this.text = text == null ? "" : text;
            this.left = left; this.top = top;
            this.right = right; this.bottom = bottom;
        }
        float centerY() { return (top + bottom) / 2f; }
        float centerX() { return (left + right) / 2f; }
        float height() { return Math.max(1f, bottom - top); }
    }

    /** Rozpoznaný řádek totemu: palivo + cena + původní štítek. */
    public static final class Row {
        public final String fuelKey;
        public final double price;
        public final String label;
        public final float centerY;
        Row(String fuelKey, double price, String label, float centerY) {
            this.fuelKey = fuelKey; this.price = price;
            this.label = label; this.centerY = centerY;
        }
    }

    /** Výsledek prostorového sloučení variant vč. varování. */
    public static final class SpatialResult {
        public final Map<String, Double> prices = new LinkedHashMap<>();
        public final List<Row> rows = new ArrayList<>();
        public final List<String> warnings = new ArrayList<>();
    }

    private static final class Cluster {
        final List<Box> boxes = new ArrayList<>();
        float top, bottom;
        float centerY() { return (top + bottom) / 2f; }
        float height() { return Math.max(1f, bottom - top); }
    }

    /** Seskupí prvky do řádků podle svislého překryvu/středu. */
    private static List<Cluster> clusterRows(List<Box> boxes) {
        List<Box> sorted = new ArrayList<>(boxes);
        Collections.sort(sorted, Comparator.comparingDouble(Box::centerY));
        List<Cluster> clusters = new ArrayList<>();
        for (Box b : sorted) {
            if (b.text.trim().isEmpty()) continue;
            Cluster best = null;
            float bestDist = Float.MAX_VALUE;
            for (Cluster c : clusters) {
                float overlap = Math.min(c.bottom, b.bottom)
                        - Math.max(c.top, b.top);
                float dist = Math.abs(c.centerY() - b.centerY());
                boolean sameRow = overlap > 0.3f
                        * Math.min(c.height(), b.height())
                        || dist < 0.6f * Math.max(c.height(), b.height());
                if (sameRow && dist < bestDist) {
                    best = c; bestDist = dist;
                }
            }
            if (best == null) {
                best = new Cluster();
                best.top = b.top; best.bottom = b.bottom;
                clusters.add(best);
            } else {
                best.top = Math.min(best.top, b.top);
                best.bottom = Math.max(best.bottom, b.bottom);
            }
            best.boxes.add(b);
        }
        Collections.sort(clusters,
                Comparator.comparingDouble(Cluster::centerY));
        for (Cluster c : clusters) {
            Collections.sort(c.boxes,
                    Comparator.comparingDouble(b -> b.left));
        }
        return clusters;
    }

    /** Ceny v jednom prvku; "2450" bez čárky = 24,50 jen v řádku. */
    private static List<Double> pricesInBox(String text,
                                            boolean allowBare) {
        List<Double> out = extractPrices(text);
        if (out.isEmpty() && allowBare) {
            Matcher m = Pattern.compile("(?<![0-9])([0-9]{4})(?![0-9])")
                    .matcher(fixLedDigits(text));
            while (m.find()) {
                double v = Integer.parseInt(m.group(1)) / 100.0;
                if (v >= 5.0 && v <= 99.99) out.add(v);
            }
        }
        return out;
    }

    /** Cena bez rozpoznaného štítku (např. z červené LED varianty,
     *  kde štítky zmizí a zůstanou jen číslice). Přiřadit ji smí
     *  jen shoda výšky řádku se štítkem z jiné varianty. */
    private static final class Orphan {
        final double price;
        final float centerY;
        final float height;
        final double weight;
        final Set<String> labeledInVariant;
        Orphan(double price, float centerY, float height, double weight,
               Set<String> labeledInVariant) {
            this.price = price; this.centerY = centerY;
            this.height = height; this.weight = weight;
            this.labeledInVariant = labeledInVariant;
        }
    }

    private static final class VariantRows {
        final List<Row> rows = new ArrayList<>();
        final List<Orphan> orphans = new ArrayList<>();
    }

    /**
     * Přiřadí ceny z jedné OCR varianty podle geometrie: v řádku
     * je štítek vlevo od ceny, řádky se berou shora dolů. Štítek
     * bez ceny (Shell) se spáruje s cenou v řádku těsně pod ním,
     * pokud se vodorovně překrývají.
     */
    public static List<Row> assignSpatial(List<Box> boxes) {
        return assignSpatial(boxes, null);
    }

    public static List<Row> assignSpatial(List<Box> boxes,
                                          Set<String> offered) {
        return assignSpatialFull(boxes, offered, 1.0).rows;
    }

    private static VariantRows assignSpatialFull(List<Box> boxes,
                                                 Set<String> offered,
                                                 double weight) {
        VariantRows out = new VariantRows();
        if (boxes == null || boxes.isEmpty()) return out;
        String pendingLabel = null;
        String pendingKey = null;
        float pendingBottom = 0, pendingLeft = 0, pendingRight = 0;
        float pendingHeight = 1;
        Set<String> used = new HashSet<>();
        for (Cluster c : clusterRows(boxes)) {
            // Ceny v řádku a jejich vodorovná poloha.
            Map<Double, Integer> priceVotes = new LinkedHashMap<>();
            Map<Double, Float> priceLeft = new LinkedHashMap<>();
            boolean nonFuel = false;
            for (Box b : c.boxes) {
                if (isNonFuelLine(b.text)) {
                    nonFuel = true;
                    continue;
                }
                for (Double pr : pricesInBox(b.text, true)) {
                    priceVotes.put(pr, priceVotes.getOrDefault(pr, 0) + 1);
                    if (!priceLeft.containsKey(pr)) {
                        priceLeft.put(pr, b.left);
                    }
                }
            }
            if (priceVotes.isEmpty()) {
                String label = joinLabels(c, Float.MAX_VALUE, offered);
                String key = keyForLine(label.toLowerCase(Locale.ROOT),
                        offered);
                if (key != null && !used.contains(key)) {
                    pendingLabel = label; pendingKey = key;
                    pendingBottom = c.bottom; pendingHeight = c.height();
                    pendingLeft = c.boxes.get(0).left;
                    pendingRight = c.boxes.get(c.boxes.size() - 1).right;
                }
                continue;
            }
            // Cena řádku: nejvíc hlasů, při shodě nejpravější.
            Double price = null;
            int bestVotes = -1;
            float bestLeft = -1;
            for (Map.Entry<Double, Integer> e : priceVotes.entrySet()) {
                float l = priceLeft.get(e.getKey());
                if (e.getValue() > bestVotes
                        || (e.getValue() == bestVotes && l > bestLeft)) {
                    price = e.getKey(); bestVotes = e.getValue();
                    bestLeft = l;
                }
            }
            String label = joinLabels(c, bestLeft, offered);
            String key = keyForLine(label.toLowerCase(Locale.ROOT),
                    offered);
            if (key == null && pendingKey != null
                    && c.top - pendingBottom < 1.6f * pendingHeight
                    && bestLeft < pendingRight + pendingHeight
                    && priceLeft.get(price) + 1 > pendingLeft) {
                key = pendingKey;
                label = pendingLabel;
            }
            pendingKey = null; pendingLabel = null;
            if (key != null && !used.contains(key)) {
                used.add(key);
                out.rows.add(new Row(key, price, label.trim(),
                        c.centerY()));
            } else if (key == null && !nonFuel) {
                // Cena bez štítku: sama o sobě se k palivu
                // nedohaduje, ale v mergeSpatial může hlasovat
                // pro palivo, jehož štítek jiná varianta přečetla
                // ve stejné výšce řádku totemu.
                out.orphans.add(new Orphan(price, c.centerY(),
                        c.height(), weight, used));
            }
        }
        // used se plní až během průchodu; osiřelé ceny potřebují
        // konečnou množinu štítků varianty.
        List<Orphan> fixed = new ArrayList<>();
        for (Orphan o : out.orphans) {
            fixed.add(new Orphan(o.price, o.centerY, o.height,
                    o.weight, new HashSet<>(used)));
        }
        out.orphans.clear();
        out.orphans.addAll(fixed);
        return out;
    }

    /** Text štítků vlevo od ceny (bez samotných cen a balastu). */
    private static String joinLabels(Cluster c, float priceLeft,
                                     Set<String> offered) {
        StringBuilder sb = new StringBuilder();
        Set<String> seen = new HashSet<>();
        for (Box b : c.boxes) {
            if (b.left > priceLeft) continue;
            String t = b.text.trim();
            if (t.isEmpty() || isNonFuelLine(t)) continue;
            if (!pricesInBox(t, true).isEmpty()) {
                // Řádek "Efecta Diesel 40.70" v jednom prvku:
                // štítek je část před cenou.
                if (keyForLine(t.toLowerCase(Locale.ROOT), offered)
                        == null) {
                    continue;
                }
                t = PRICE.matcher(fixLedDigits(t)).replaceAll(" ")
                        .replaceAll("\\s+", " ").trim();
                if (t.isEmpty()) continue;
            }
            String norm = normalizeLine(t);
            if (!seen.add(norm)) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(t);
        }
        return sb.toString();
    }

    /**
     * Sloučí prostorová přiřazení z variant fotky. Hlasuje se
     * podle paliva (řádku), odlehlé ceny přečtené jedinou
     * variantou prohrávají s většinou. Kontrola věrohodnosti
     * (LPG výrazně levnější, prémiové dražší než základní) jen
     * varuje, nikdy tiše neprohazuje.
     */
    public static SpatialResult mergeSpatial(List<List<Box>> variants) {
        return mergeSpatial(variants, null, null);
    }

    /**
     * Vážené sloučení se znalostí nabízených paliv stanice
     * (v0.10.9). Originál má vyšší váhu než silně upravené
     * varianty. Ceny bez štítku (červená LED varianta) hlasují
     * jen pro palivo se štítkem ve stejné výšce řádku z jiné
     * varianty – pořadí cen se nikdy nedohaduje.
     */
    public static SpatialResult mergeSpatial(List<List<Box>> variants,
                                             List<Double> weights,
                                             Set<String> offered) {
        return mergeSpatial(variants, weights, offered, null);
    }

    /**
     * Jako výše, ale s posledními známými cenami stanice:
     * kandidát shodný se známou cenou dostane bonus a LED
     * záměna 7→1 (Shell 38,70 čtené 38,10, 16. 12. 2026)
     * prohraje s tvarem se 7, když ho známá cena potvrzuje.
     * Známá cena sama o sobě nikdy nevytvoří novou cenu.
     */
    public static SpatialResult mergeSpatial(List<List<Box>> variants,
                                             List<Double> weights,
                                             Set<String> offered,
                                             Map<String, Double> known) {
        SpatialResult result = new SpatialResult();
        Map<String, Map<Double, Double>> votes = new LinkedHashMap<>();
        Map<String, Row> representative = new LinkedHashMap<>();
        Map<String, Double> totalWeight = new LinkedHashMap<>();
        Map<String, Double> centerYSum = new LinkedHashMap<>();
        Map<String, Double> centerYWeight = new LinkedHashMap<>();
        List<Orphan> orphans = new ArrayList<>();
        if (variants != null) {
            for (int i = 0; i < variants.size(); i++) {
                double w = weights != null && i < weights.size()
                        && weights.get(i) != null ? weights.get(i) : 1.0;
                VariantRows vr = assignSpatialFull(variants.get(i),
                        offered, w);
                orphans.addAll(vr.orphans);
                for (Row row : vr.rows) {
                    Map<Double, Double> byPrice = votes.get(row.fuelKey);
                    if (byPrice == null) {
                        byPrice = new LinkedHashMap<>();
                        votes.put(row.fuelKey, byPrice);
                    }
                    byPrice.put(row.price,
                            byPrice.getOrDefault(row.price, 0.0) + w);
                    totalWeight.put(row.fuelKey,
                            totalWeight.getOrDefault(row.fuelKey, 0.0) + w);
                    centerYSum.put(row.fuelKey,
                            centerYSum.getOrDefault(row.fuelKey, 0.0)
                                    + row.centerY * w);
                    centerYWeight.put(row.fuelKey,
                            centerYWeight.getOrDefault(row.fuelKey, 0.0)
                                    + w);
                    Row rep = representative.get(row.fuelKey);
                    if (rep == null || row.label.length()
                            > rep.label.length()) {
                        representative.put(row.fuelKey, row);
                    }
                }
            }
        }
        // Osiřelé ceny: přiřadit jen podle výšky řádku ke štítku
        // z jiné varianty (tolerance = polovina rozteče řádků).
        Map<String, Float> repY = new LinkedHashMap<>();
        for (String fuel : votes.keySet()) {
            repY.put(fuel, (float) (centerYSum.get(fuel)
                    / centerYWeight.get(fuel)));
        }
        float tolerance = rowTolerance(repY);
        for (Orphan o : orphans) {
            String bestFuel = null;
            float bestDist = Float.MAX_VALUE;
            for (Map.Entry<String, Float> e : repY.entrySet()) {
                if (o.labeledInVariant.contains(e.getKey())) continue;
                float dist = Math.abs(e.getValue() - o.centerY);
                if (dist < bestDist) {
                    bestDist = dist;
                    bestFuel = e.getKey();
                }
            }
            float tol = tolerance > 0 ? tolerance
                    : Math.max(25f, o.height * 1.2f);
            if (bestFuel == null || bestDist > tol) continue;
            Map<Double, Double> byPrice = votes.get(bestFuel);
            byPrice.put(o.price,
                    byPrice.getOrDefault(o.price, 0.0) + o.weight);
            totalWeight.put(bestFuel,
                    totalWeight.get(bestFuel) + o.weight);
        }
        List<Row> rows = new ArrayList<>();
        for (Map.Entry<String, Map<Double, Double>> e
                : votes.entrySet()) {
            Double best = null;
            double bestVotes = -1;
            for (Map.Entry<Double, Double> pr : e.getValue().entrySet()) {
                if (pr.getValue() > bestVotes) {
                    bestVotes = pr.getValue(); best = pr.getKey();
                }
            }
            Row rep = representative.get(e.getKey());
            // Záměny číslic (Globus 16. 12. 2026 opakovaný test):
            // 7 čtená jako 1 nejen v desetinách (38,70 -> 38,10),
            // ale i v jednotkách (37,90 -> 31,90), a běžný
            // konec ceny ,90 čtený ,91 (35,90 -> 35,91). Tvar
            // s 7 / s běžným koncem vyhraje, jen když ho jiná
            // varianta skutečně podpořila (aspoň třetinou hlasů
            // vítěze, u konce ,x0 pětinou), nebo ho potvrzuje
            // známá cena / známá prémiová cena téhož páru.
            // Bez podpory variant se cena nevymýšlí. Varování
            // se skládají až po konečném výběru níže, aby se
            // nezmiňovali zamítnutí kandidáti (v0.10.10).
            Double knownPrice = known != null ? known.get(e.getKey())
                    : null;
            Double rival = digitConfusionRival(best, e.getValue());
            double rivalVotes = rival == null ? 0
                    : e.getValue().getOrDefault(rival, 0.0);
            boolean rivalKnown = rival != null && knownPrice != null
                    && Math.abs(knownPrice - rival) < 0.051;
            boolean rivalPremium = rival != null
                    && premiumPairSupports(e.getKey(), best, rival,
                            known);
            double rivalThreshold = rival != null
                    && isCommonEnding(rival) && !isCommonEnding(best)
                    ? 0.20 : 0.34;
            if (rival != null && (rivalKnown || rivalPremium
                    || rivalVotes >= rivalThreshold * bestVotes)) {
                best = rival;
            } else if (knownPrice != null) {
                // Kandidát shodný se známou cenou porazí těsného
                // vítěze (cena se od včera většinou nemění).
                for (Map.Entry<Double, Double> pr
                        : e.getValue().entrySet()) {
                    if (Math.abs(pr.getKey() - knownPrice) < 0.051
                            && pr.getValue() >= 0.5 * bestVotes) {
                        best = pr.getKey();
                    }
                }
            }
            rows.add(new Row(e.getKey(), best, rep.label,
                    repY.get(e.getKey())));
        }
        // LED záměna 8→0/3 umí vyhrát hlasování (38,70 čtené
        // dvakrát jako 30,70). Základní benzin a diesel bývají
        // cenově blízko: když většinová cena jednoho z nich je
        // od druhého daleko a jiný kandidát je blízko, vybere
        // se kandidát a varuje se.
        Set<String> weakOutlierFix = new HashSet<>();
        fixBaseFuelOutlier(rows, votes, weakOutlierFix,
                KEY_95, KEY_DIESEL);
        fixBaseFuelOutlier(rows, votes, weakOutlierFix,
                KEY_DIESEL, KEY_95);
        // v0.10.23 (Globus Liberec 16. 12. 2026): useknutá
        // desítka (36,90 čtené 6,90, AdBlue 19,90 čtené 9,90)
        // a vymyšlený řádek (Natural 91 95,35 ze štítku 95)
        // se nikdy nevyplní; desítka se obnoví jen z hlasů
        // jiných variant, jinak pole zůstane prázdné.
        List<String> droppedWarnings = new ArrayList<>();
        recoverTruncated(rows, votes, droppedWarnings);
        dropOutliers(rows, droppedWarnings);
        // v0.10.25 (Shell Žitavská 16. 12. 2026): červená LED
        // 7 se čte jako 1 ve všech variantách (37,90 -> 31,90),
        // takže opravený tvar nemá žádnou podporu hlasů. Když
        // přečtená cena výrazně nesedí k ostatním cenám totemu
        // a tvar se 7 sedí, vybere se tvar se 7 s varováním.
        fixLedSevenByPlausibility(rows, known, weakOutlierFix);
        fixPremiumPairs(rows, votes);
        Collections.sort(rows, Comparator.comparingDouble(r -> r.centerY));
        result.rows.addAll(rows);
        for (Row r : rows) result.prices.put(r.fuelKey, r.price);
        // Jedno krátké varování na palivo, kanonický název,
        // jen když je nejistá konečná cena (v0.10.10).
        Map<String, String> warnText = new LinkedHashMap<>();
        Map<String, Integer> warnPrio = new LinkedHashMap<>();
        for (Row r : rows) {
            Map<Double, Double> cand = votes.get(r.fuelKey);
            double finalVotes = cand == null ? 0
                    : cand.getOrDefault(r.price, 0.0);
            double runnerVotes = 0;
            double runnerPrice = 0;
            if (cand != null) {
                for (Map.Entry<Double, Double> c : cand.entrySet()) {
                    if (Math.abs(c.getKey() - r.price) < 0.001) continue;
                    // Zamítnutý odlehlý kandidát se nezmiňuje,
                    // když je konečná cena věrohodná.
                    if (Math.abs(c.getKey() - r.price) / r.price
                            > 0.18) continue;
                    if (c.getValue() > runnerVotes) {
                        runnerVotes = c.getValue();
                        runnerPrice = c.getKey();
                    }
                }
            }
            if (isSuspiciousTen(r.price)) {
                putWarning(warnText, warnPrio, r.fuelKey, 3,
                        fuelName(r.fuelKey) + " "
                        + formatPrice(r.price)
                        + " končí ,10 – LED 7 se někdy čte jako 1, "
                        + "zkontroluj ji.");
            } else if (weakOutlierFix.contains(r.fuelKey)) {
                putWarning(warnText, warnPrio, r.fuelKey, 2,
                        fuelName(r.fuelKey) + " "
                        + formatPrice(r.price)
                        + " – čtení nebylo jednoznačné, "
                        + "zkontroluj ji.");
            } else if (runnerVotes >= 0.75 * finalVotes
                    && runnerVotes > 0) {
                putWarning(warnText, warnPrio, r.fuelKey, 2,
                        fuelName(r.fuelKey) + " "
                        + formatPrice(r.price)
                        + " – čtení nebylo jednoznačné, "
                        + "zkontroluj ji.");
            }
        }
        sanityWarnings(result, warnText, warnPrio);
        for (Row r : rows) {
            String w = warnText.remove(r.fuelKey);
            if (w != null) result.warnings.add(w);
        }
        result.warnings.addAll(warnText.values());
        result.warnings.addAll(droppedWarnings);
        return result;
    }


    private static double medianPrice(List<Row> rows) {
        List<Double> ps = new ArrayList<>();
        for (Row r : rows) if (r.price >= 10) ps.add(r.price);
        if (ps.isEmpty()) return 0;
        Collections.sort(ps);
        return ps.get(ps.size() / 2);
    }

    /** Cena pod 10 Kč na českém totemu = useknutá desítka. */
    private static void recoverTruncated(
            List<Row> rows, Map<String, Map<Double, Double>> votes,
            List<String> warnings) {
        double median = medianPrice(rows);
        if (median < 20) return; // EUR totem apod.
        List<Row> drop = new ArrayList<>();
        for (Row r : rows) {
            if (r.price >= 10) continue;
            Double recovered = null;
            // Hledat tvar s desítkou v hlasech všech paliv
            // (jiná varianta mohla řádek přiřadit jinam).
            for (int tens = 10; tens <= 40 && recovered == null;
                    tens += 10) {
                double cand = Math.round((r.price + tens) * 100) / 100.0;
                for (Map<Double, Double> byPrice : votes.values()) {
                    for (Double v : byPrice.keySet()) {
                        if (Math.abs(v - cand) < 0.001) recovered = cand;
                    }
                }
            }
            if (recovered != null) {
                rows.set(rows.indexOf(r), new Row(r.fuelKey,
                        recovered, r.label, r.centerY));
            } else {
                drop.add(r);
                warnings.add(fuelName(r.fuelKey) + " "
                        + formatPrice(r.price)
                        + " vypadá jako cena bez desítky – "
                        + "nevyplnil jsem ji, zadej ji ručně.");
            }
        }
        rows.removeAll(drop);
    }

    /**
     * Řádek daleko nad ostatními cenami je vymyšlený. Cena nad
     * 60 Kč u běžného paliva se nevyplní nikdy (Shell Žitavská
     * z dálky 16. 12. 2026: vymyšlený Natural 91 91,99 prošel,
     * protože řádky byly jen dva a medián byl on sám).
     */
    private static void dropOutliers(List<Row> rows,
                                     List<String> warnings) {
        List<Row> drop = new ArrayList<>();
        for (Row r : rows) {
            if (r.price > 60) {
                drop.add(r);
                warnings.add(fuelName(r.fuelKey) + " "
                        + formatPrice(r.price)
                        + " nevypadá věrohodně – nevyplnil jsem "
                        + "ji, zkontroluj totem.");
            }
        }
        rows.removeAll(drop);
        double median = medianPrice(rows);
        if (median < 20 || rows.size() < 3) return;
        drop.clear();
        for (Row r : rows) {
            if (r.price > median * 1.6) {
                drop.add(r);
                warnings.add(fuelName(r.fuelKey) + " "
                        + formatPrice(r.price)
                        + " nevypadá věrohodně – nevyplnil jsem "
                        + "ji, zkontroluj totem.");
            }
        }
        rows.removeAll(drop);
    }

    /** Paliva, jejichž cena se drží blízko benzinu/dieselu;
     *  LPG, CNG, AdBlue a E85 jsou výrazně levnější a do
     *  referenčního mediánu nepatří. */
    private static boolean isMainFuel(String fuelKey) {
        return !fuelKey.equals("lpg") && !fuelKey.equals("cng")
                && !fuelKey.equals("adblue")
                && !fuelKey.equals("e85");
    }

    /**
     * LED 7 čtená jako 1 v jednotkách bez podpory variant
     * (Shell Žitavská 16. 12. 2026: Natural 95 37,90 čtený
     * 31,90 zblízka i z dálky, Diesel 40,60 správně; Globus
     * Diesel 37,90 čtený 31,90). Když je přečtená cena přes
     * 12 % pod mediánem ostatních hlavních cen totemu a známých
     * cen stanice a tvar se 7 (+6 Kč) k mediánu sedí, vybere
     * se tvar se 7 a varuje se „zkontroluj“. Skutečně levná
     * cena blízko ostatním se nemění.
     */
    private static void fixLedSevenByPlausibility(
            List<Row> rows, Map<String, Double> known,
            Set<String> corrected) {
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            long cents = Math.round(r.price * 100);
            if (r.price < 20 || r.price > 60
                    || (cents / 100) % 10 != 1
                    || !isMainFuel(r.fuelKey)) {
                continue;
            }
            double fixed = (cents + 600) / 100.0;
            if (fixed > 60) continue;
            List<Double> refs = new ArrayList<>();
            for (Row other : rows) {
                if (other != r && isMainFuel(other.fuelKey)
                        && other.price >= 20 && other.price <= 60) {
                    refs.add(other.price);
                }
            }
            if (known != null) {
                for (Map.Entry<String, Double> e
                        : known.entrySet()) {
                    if (!e.getKey().equals(r.fuelKey)
                            && isMainFuel(e.getKey())
                            && e.getValue() != null
                            && e.getValue() >= 20
                            && e.getValue() <= 60) {
                        refs.add(e.getValue());
                    }
                }
                Double own = known.get(r.fuelKey);
                if (own != null && own >= 20 && own <= 60) {
                    refs.add(own);
                }
            }
            if (refs.isEmpty()) continue;
            Collections.sort(refs);
            double reference = refs.get(refs.size() / 2);
            if (reference < 30) continue;
            if (r.price < reference * 0.88
                    && fixed >= reference * 0.90
                    && fixed <= reference * 1.12
                    && Math.abs(fixed - reference)
                            < Math.abs(r.price - reference)) {
                rows.set(i, new Row(r.fuelKey, fixed, r.label,
                        r.centerY));
                corrected.add(r.fuelKey);
            }
        }
    }

    /**
     * Prémiové palivo musí být dražší než základní. Když není
     * (Globus: Diesel 38,90 = Diesel plus 38,90, správně
     * 37,90), vybere se kandidát z hlasů, který podmínku
     * splní; bez kandidáta se jen varuje jako dřív.
     */
    private static void fixPremiumPairs(
            List<Row> rows, Map<String, Map<Double, Double>> votes) {
        String[][] pairs = {
                {"diesel_plus", KEY_DIESEL},
                {"natural95_plus", KEY_95},
                {"verva_diesel", KEY_DIESEL},
                {"verva100", KEY_95}};
        for (String[] pair : pairs) {
            Row premium = null, base = null;
            for (Row r : rows) {
                if (r.fuelKey.equals(pair[0])) premium = r;
                if (r.fuelKey.equals(pair[1])) base = r;
            }
            if (premium == null || base == null
                    || premium.price > base.price) continue;
            Double baseAlt = null, premiumAlt = null;
            double baseAltVotes = -1, premiumAltVotes = -1;
            Map<Double, Double> bv = votes.get(pair[1]);
            if (bv != null) {
                for (Map.Entry<Double, Double> c : bv.entrySet()) {
                    if (c.getKey() < premium.price
                            && c.getKey() > premium.price * 0.8
                            && c.getValue() > baseAltVotes) {
                        baseAlt = c.getKey();
                        baseAltVotes = c.getValue();
                    }
                }
            }
            Map<Double, Double> pv = votes.get(pair[0]);
            if (pv != null) {
                for (Map.Entry<Double, Double> c : pv.entrySet()) {
                    if (c.getKey() > base.price
                            && c.getKey() < base.price * 1.25
                            && c.getValue() > premiumAltVotes) {
                        premiumAlt = c.getKey();
                        premiumAltVotes = c.getValue();
                    }
                }
            }
            if (baseAlt != null && baseAltVotes >= premiumAltVotes) {
                rows.set(rows.indexOf(base), new Row(base.fuelKey,
                        baseAlt, base.label, base.centerY));
            } else if (premiumAlt != null) {
                rows.set(rows.indexOf(premium), new Row(
                        premium.fuelKey, premiumAlt, premium.label,
                        premium.centerY));
            }
        }
    }

    /** Tolerance pro shodu výšky řádku: 45 % mediánové rozteče
     *  rozpoznaných řádků, 0 když je řádků málo. */
    private static float rowTolerance(Map<String, Float> repY) {
        if (repY.size() < 2) return 0;
        List<Float> ys = new ArrayList<>(repY.values());
        Collections.sort(ys);
        List<Float> gaps = new ArrayList<>();
        for (int i = 1; i < ys.size(); i++) {
            float gap = ys.get(i) - ys.get(i - 1);
            if (gap > 1) gaps.add(gap);
        }
        if (gaps.isEmpty()) return 0;
        Collections.sort(gaps);
        return gaps.get(gaps.size() / 2) * 0.45f;
    }

    /**
     * Kandidát lišící se od vítěze jen typickou záměnou číslice:
     * 1 místo 7 v jednotkách nebo desetinách (31,90 ↔ 37,90,
     * 38,10 ↔ 38,70) a 1 místo 0 v setinách u běžného konce
     * (35,91 ↔ 35,90). Vrací kandidáta s nejvíc hlasy, nebo
     * null, když žádná varianta opravený tvar nepřečetla.
     */
    private static Double digitConfusionRival(
            double best, Map<Double, Double> candidates) {
        long cents = Math.round(best * 100);
        List<Long> shapes = new ArrayList<>();
        long units = (cents / 100) % 10;
        long tenths = (cents / 10) % 10;
        long hundredths = cents % 10;
        if (units == 1) shapes.add(cents + 600);
        if (tenths == 1) shapes.add(cents + 60);
        if (hundredths == 1) shapes.add(cents - 1);
        Double rival = null;
        double rivalVotes = -1;
        for (Long shape : shapes) {
            double value = shape / 100.0;
            if (!isPlausible(value)) continue;
            for (Map.Entry<Double, Double> c : candidates.entrySet()) {
                if (Math.abs(c.getKey() - value) < 0.001
                        && c.getValue() > rivalVotes) {
                    rival = c.getKey();
                    rivalVotes = c.getValue();
                }
            }
        }
        return rival;
    }

    /** Běžný konec české ceny: setiny 0 (35,90 / 38,70 / 24,50). */
    private static boolean isCommonEnding(double price) {
        return Math.round(price * 100) % 10 == 0;
    }

    /**
     * Známá cena druhého paliva páru základní/prémiové podporuje
     * opravený tvar: základní má být těsně pod prémiovým
     * (Diesel 37,90 pod známým Diesel plus 38,90, ne 31,90)
     * a prémiové těsně nad základním.
     */
    private static boolean premiumPairSupports(String fuel,
                                               double best,
                                               double rival,
                                               Map<String, Double> known) {
        if (known == null) return false;
        String[][] pairs = {
                {"diesel_plus", KEY_DIESEL},
                {"natural95_plus", KEY_95},
                {"verva_diesel", KEY_DIESEL},
                {"verva100", KEY_95}};
        for (String[] pair : pairs) {
            if (fuel.equals(pair[1])) {
                Double premium = known.get(pair[0]);
                if (premium != null && premium >= 10
                        && rival < premium
                        && premium - rival <= 2.5
                        && premium - best > 4.0) {
                    return true;
                }
            }
            if (fuel.equals(pair[0])) {
                Double base = known.get(pair[1]);
                if (base != null && base >= 10
                        && rival > base && rival - base <= 2.5
                        && best <= base) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Poslední známé ceny k předvyplnění bez zjevných chyb OCR
     * z dřívějška (Globus: Natural 91 95,35 a Natural 95 plus
     * 6,90 se ukazovaly jako „poslední známá“). Cena daleko od
     * mediánu ostatních cen stanice se nepředvyplní; pole
     * zůstane prázdné a uživatel cenu zadá / přečte znovu.
     */
    public static Map<String, Double> plausibleLastKnownPrices(
            Map<String, Double> known, String currency) {
        Map<String, Double> out = new LinkedHashMap<>();
        if (known == null) return out;
        for (Map.Entry<String, Double> e : known.entrySet()) {
            if (e.getValue() != null
                    && isPlausibleLastKnown(e.getValue(),
                            known.values(), currency)) {
                out.put(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    /** Je poslední známá cena věrohodná vůči ostatním cenám
     *  téže stanice (medián), ne jen vůči rozsahu měny? */
    public static boolean isPlausibleLastKnown(
            double price, java.util.Collection<Double> stationPrices,
            String currency) {
        if (!isPlausibleForCurrency(price, currency)) return false;
        boolean eur = "EUR".equals(currency);
        if (!eur && price < 10) return false;
        List<Double> values = new ArrayList<>();
        if (stationPrices != null) {
            for (Double v : stationPrices) {
                if (v != null && isPlausibleForCurrency(v, currency)
                        && (eur || v >= 10)) {
                    values.add(v);
                }
            }
        }
        if (values.size() < 3) return true;
        Collections.sort(values);
        double median = values.get(values.size() / 2);
        if (eur ? median < 0.8 : median < 20) return true;
        return price <= median * 1.6 && price >= median * 0.35;
    }

    /**
     * Hranice sloupce totemu podle cenových prvků z prvního
     * OCR průchodu (v0.10.24): ceny totemu tvoří svislý sloupec
     * podobných prvků. Vrací {left, top, right, bottom} v
     * souřadnicích fotky rozšířené o štítky vlevo, nebo null,
     * když cenových prvků není dost / netvoří sloupec. Podle
     * hranic se udělá těsný zvětšený ořez a OCR se zopakuje,
     * místo hádání pevného středového ořezu.
     */
    public static float[] totemColumnBounds(List<Box> boxes,
                                            float imageWidth,
                                            float imageHeight) {
        if (boxes == null || imageWidth <= 0 || imageHeight <= 0) {
            return null;
        }
        List<Box> priceBoxes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Box b : boxes) {
            if (isNonFuelLine(b.text)) continue;
            List<Double> prices = pricesInBox(b.text, true);
            boolean czkPrice = false;
            for (Double p : prices) if (p >= 5) czkPrice = true;
            if (!czkPrice) continue;
            String key = Math.round(b.centerX() / 20f) + ":"
                    + Math.round(b.centerY() / 20f);
            if (seen.add(key)) priceBoxes.add(b);
        }
        if (priceBoxes.size() < 2) return null;
        // Sloupec = cenové prvky s podobným středem X; balast
        // mimo sloupec (ceny v okolí, auta) se odřízne mediánem.
        List<Float> centers = new ArrayList<>();
        for (Box b : priceBoxes) centers.add(b.centerX());
        Collections.sort(centers);
        float medianX = centers.get(centers.size() / 2);
        List<Box> column = new ArrayList<>();
        for (Box b : priceBoxes) {
            if (Math.abs(b.centerX() - medianX)
                    <= Math.max(60f, imageWidth * 0.18f)) {
                column.add(b);
            }
        }
        if (column.size() < 2) return null;
        float left = Float.MAX_VALUE, right = 0;
        float top = Float.MAX_VALUE, bottom = 0;
        List<Float> widths = new ArrayList<>();
        List<Float> heights = new ArrayList<>();
        for (Box b : column) {
            left = Math.min(left, b.left);
            right = Math.max(right, b.right);
            top = Math.min(top, b.top);
            bottom = Math.max(bottom, b.bottom);
            widths.add(Math.max(1f, b.right - b.left));
            heights.add(b.height());
        }
        Collections.sort(widths);
        Collections.sort(heights);
        float medW = widths.get(widths.size() / 2);
        float medH = heights.get(heights.size() / 2);
        // Štítky paliv jsou vlevo od cen, řádky nad/pod první
        // a poslední cenou (SMĚS, AdBlue) se vejdou s rezervou.
        float cropLeft = Math.max(0f, left - medW * 1.15f);
        float cropRight = Math.min(imageWidth, right + medW * 0.35f);
        float cropTop = Math.max(0f, top - medH * 1.6f);
        float cropBottom = Math.min(imageHeight,
                bottom + medH * 1.6f);
        if (cropRight - cropLeft < 40 || cropBottom - cropTop < 40) {
            return null;
        }
        return new float[]{cropLeft, cropTop, cropRight, cropBottom};
    }

    private static boolean isSuspiciousTen(double price) {
        return Math.round(price * 100) % 100 == 10;
    }

    /** Kanonický název paliva pro varování (nikdy surový
     *  OCR štítek typu eFeCTa 95). */
    private static String fuelName(String key) {
        Fuels.Fuel fuel = Fuels.byCode(key);
        return fuel != null ? fuel.name
                : key.toUpperCase(Locale.ROOT);
    }

    /** Nejvýš jedno varování na palivo; vyšší priorita vyhrává. */
    private static void putWarning(Map<String, String> text,
                                   Map<String, Integer> prio,
                                   String fuel, int priority,
                                   String warning) {
        Integer cur = prio.get(fuel);
        if (cur == null || priority > cur) {
            prio.put(fuel, priority);
            text.put(fuel, warning);
        }
    }

    private static void fixBaseFuelOutlier(
            List<Row> rows, Map<String, Map<Double, Double>> votes,
            Set<String> weakOutlierFix, String fuel, String other) {
        Row row = null;
        Double otherPrice = null;
        for (Row r : rows) {
            if (r.fuelKey.equals(fuel)) row = r;
            if (r.fuelKey.equals(other)) otherPrice = r.price;
        }
        if (row == null || otherPrice == null) return;
        if (Math.abs(row.price - otherPrice) / otherPrice <= 0.18) return;
        Map<Double, Double> candidates = votes.get(fuel);
        if (candidates == null) return;
        Double alt = null;
        double total = 0;
        for (Map.Entry<Double, Double> c : candidates.entrySet()) {
            total += c.getValue();
            if (Math.abs(c.getKey() - otherPrice) / otherPrice <= 0.18
                    && (alt == null || Math.abs(c.getKey() - otherPrice)
                    < Math.abs(alt - otherPrice))) {
                alt = c.getKey();
            }
        }
        if (alt == null) return;
        rows.remove(row);
        rows.add(new Row(fuel, alt, row.label, row.centerY));
        // Zamítnutý odlehlý kandidát se ve varování nezmiňuje;
        // varuje se jen při slabé podpoře vybrané ceny.
        if (total > 0 && candidates.getOrDefault(alt, 0.0)
                < 0.25 * total) {
            weakOutlierFix.add(fuel);
        }
    }

    private static void sanityWarnings(SpatialResult r,
                                       Map<String, String> warnText,
                                       Map<String, Integer> warnPrio) {
        Map<String, Double> p = r.prices;
        Double lpg = p.get(KEY_LPG);
        Double petrol = p.get(KEY_95);
        Double diesel = p.get(KEY_DIESEL);
        if (lpg != null && petrol != null && lpg > petrol * 0.85) {
            putWarning(warnText, warnPrio, KEY_LPG, 3,
                    fuelName(KEY_LPG) + " " + formatPrice(lpg)
                    + " není výrazně levnější než "
                    + fuelName(KEY_95)
                    + " – zkontroluj přiřazení.");
        } else if (lpg != null && diesel != null
                && lpg > diesel * 0.85) {
            putWarning(warnText, warnPrio, KEY_LPG, 3,
                    fuelName(KEY_LPG) + " " + formatPrice(lpg)
                    + " není výrazně levnější než "
                    + fuelName(KEY_DIESEL)
                    + " – zkontroluj přiřazení.");
        }
        premiumWarning(r, warnText, warnPrio,
                "verva_diesel", KEY_DIESEL);
        premiumWarning(r, warnText, warnPrio,
                "verva100", KEY_95);
        premiumWarning(r, warnText, warnPrio,
                "diesel_plus", KEY_DIESEL);
        premiumWarning(r, warnText, warnPrio,
                "natural95_plus", KEY_95);
    }

    private static void premiumWarning(SpatialResult r,
                                       Map<String, String> warnText,
                                       Map<String, Integer> warnPrio,
                                       String premium, String base) {
        Double a = r.prices.get(premium);
        Double b = r.prices.get(base);
        if (a != null && b != null && a <= b) {
            putWarning(warnText, warnPrio, premium, 3,
                    fuelName(premium) + " " + formatPrice(a)
                    + " není dražší než " + fuelName(base)
                    + " – zkontroluj přiřazení.");
        }
    }

    /**
     * Palivo podle názvu na řádku totemu. Konkrétní prémiová paliva
     * (Verva, MaxxMotion, V-Power, Evo, Optimal, Drive, Ultra…) se
     * hledají před obecnými, aby se např. VERVA DIESEL PLUS nepřiřadila
     * jako obyčejný DIESEL. Návrh vždy kontroluje uživatel.
     */
    private static String keyForLine(String rawLine) {
        return keyForLine(rawLine, null);
    }

    private static String keyForLine(String rawLine,
                                     Set<String> offered) {
        String line = java.text.Normalizer.normalize(rawLine,
                        java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('-', ' ').replaceAll("\\s+", " ");
        boolean dieselWord = line.contains("diese")
                || line.contains("dlesel") || line.contains("nafta")
                || line.matches(".*\\bd\\b.*");
        if (line.contains("adblue") || line.contains("ad blue")) return KEY_ADBLUE;
        // Shell FuelSave = základní palivo (katalog ho nemá zvlášť).
        if (line.contains("fuelsave") || line.contains("fuel save")) {
            if (dieselWord) return KEY_DIESEL;
            if (line.contains("95") || line.contains("natural")) {
                return KEY_95;
            }
            return uniqueOffered(offered, KEY_DIESEL, KEY_95);
        }
        // ORLEN Efecta = základní palivo; OCR ji čte i "eFECTa",
        // "eFeTa". Nikdy z ní nevzniká NATURAL 98.
        String letters = line.replaceAll("[^a-z]", "");
        if (line.contains("efect") || line.contains("efekt")
                || letters.startsWith("efeta")
                || letters.startsWith("efect")) {
            if (dieselWord) return KEY_DIESEL;
            if (line.contains("95")) return KEY_95;
            return uniqueOffered(offered, KEY_DIESEL, KEY_95);
        }
        // Prémiové značky paliv (Verva i zkomoleně: Veva, VEnV)
        if (line.contains("verva") || letters.contains("veva")
                || letters.contains("venv") || letters.contains("verv")) {
            if (dieselWord && line.contains("plus")) return "verva_diesel_plus";
            if (dieselWord) return "verva_diesel";
            if (line.contains("100")) return "verva100";
            if (line.contains("98")) return "verva98";
            if (line.contains("95")) return "verva95";
            // Samotné „Verva“ bez druhu: jen když stanice nabízí
            // jediné Verva palivo, jinak se nedohaduje.
            return uniqueOffered(offered, "verva_diesel",
                    "verva_diesel_plus", "verva100", "verva95",
                    "verva98");
        }
        if (line.contains("maxxmotion") || line.contains("maxx motion")) {
            if (dieselWord) return "maxxmotion_diesel";
            if (line.contains("100")) return "maxxmotion100";
            return "maxxmotion95";
        }
        if (line.contains("v power") || line.contains("vpower")) {
            if (line.contains("racing")) return "vpower_racing";
            if (dieselWord) return "vpower_nitro_diesel";
            return "vpower_nitro";
        }
        if (line.contains("evo")) {
            if (dieselWord) return "evo_diesel_plus";
            if (line.contains("100")) return "evo_natural100plus";
            return null;
        }
        if (line.contains("optimal")) {
            if (dieselWord && line.contains("plus")) return "optimal_diesel_plus";
            if (dieselWord) return "optimal_diesel";
            if (line.contains("95")) return "optimal95e";
            return null;
        }
        if (line.contains("ultra")) {
            if (dieselWord) return "ultra_diesel";
            if (line.contains("95")) return "ultra95";
            return null;
        }
        if (line.contains("drive")) {
            if (dieselWord) return "drive_diesel";
            if (line.contains("95")) return "drive95";
            return null;
        }
        // Ostatní konkrétní paliva
        if (line.contains("b100")) return "biodiesel_b100";
        if (line.contains("b30")) return "eco_diesel_b30";
        if (line.contains("arctic")) return "diesel_arctic";
        if (line.contains("e85")) return "e85";
        if (line.contains("special") && line.contains("91")) return "special91";
        if (dieselWord && line.contains("plus")) return "diesel_plus";
        if (line.contains("95") && line.contains("plus")) return "natural95_plus";
        if (line.contains("cng")) return KEY_CNG;
        if (line.contains("lpg") || line.contains("lpc")
                || line.contains("autogas")) return KEY_LPG;
        if (dieselWord || line.contains("b7")) {
            return remapBare(KEY_DIESEL, line, offered);
        }
        if (line.contains("100")) {
            return remapBare(KEY_100, line, offered);
        }
        if (line.contains("98")) {
            return remapBare(KEY_98, line, offered);
        }
        if (line.contains("91")) return "natural91";
        if (line.contains("95") || line.contains("natural") || line.contains("e5")
                || line.contains("e10") || line.contains("benzin")) {
            return remapBare(KEY_95, line, offered);
        }
        return null;
    }


    /** Jediné nabízené palivo z kandidátů, jinak null. */
    private static String uniqueOffered(Set<String> offered,
                                        String... codes) {
        if (offered == null) return null;
        String found = null;
        for (String code : codes) {
            if (offered.contains(code)) {
                if (found != null) return null;
                found = code;
            }
        }
        return found;
    }

    /**
     * Holý štítek („100“, „98“, „95“, „diesel“) patří nabízenému
     * palivu stanice, když základní variantu nenabízí a z rodiny
     * nabízí právě jedno (Orlen: „100“ = VERVA 100, ne NATURAL
     * 100). Výslovný název (natural/efect/fuelsave/benzin) se
     * nikdy nepřemapuje a při více kandidátech se nedohaduje.
     */
    private static String remapBare(String key, String line,
                                    Set<String> offered) {
        if (offered == null || offered.isEmpty()
                || offered.contains(key)) {
            return key;
        }
        String[] family;
        if (key.equals(KEY_100)) {
            if (line.contains("natural")) return key;
            family = new String[]{"verva100", "maxxmotion100",
                    "evo_natural100plus", "vpower_racing"};
        } else if (key.equals(KEY_98)) {
            if (line.contains("natural")) return key;
            family = new String[]{"verva98"};
        } else if (key.equals(KEY_95)) {
            if (line.contains("natural") || line.contains("efect")
                    || line.contains("fuelsave")
                    || line.contains("benzin") || line.contains("e5")
                    || line.contains("e10")) {
                return key;
            }
            family = new String[]{"verva95", "maxxmotion95", "ultra95",
                    "optimal95e", "drive95", "natural95_plus"};
        } else if (key.equals(KEY_DIESEL)) {
            if (line.contains("efect") || line.contains("fuelsave")) {
                return key;
            }
            family = new String[]{"verva_diesel", "verva_diesel_plus",
                    "maxxmotion_diesel", "optimal_diesel",
                    "optimal_diesel_plus", "vpower_nitro_diesel",
                    "evo_diesel_plus", "diesel_plus", "eco_diesel_b30",
                    "diesel_arctic", "drive_diesel", "ultra_diesel",
                    "biodiesel_b100"};
        } else {
            return key;
        }
        String found = uniqueOffered(offered, family);
        return found != null ? found : key;
    }

    /**
     * Věrohodná cena za litr bez znalosti měny (pro OCR): vždy větší než 0.
     * Nula a záporné hodnoty nejsou nikdy platná cena.
     */
    public static boolean isPlausible(double v) {
        return v > 0 && v >= 0.50 && v <= 99.99;
    }

    /** Rozsah věrohodné ceny za litr podle měny. */
    public static boolean isPlausibleForCurrency(double v, String currency) {
        if (v <= 0) return false;
        if ("EUR".equals(currency)) return v >= 0.50 && v <= 4.99;
        // CZK (výchozí)
        return v >= 5.00 && v <= 99.99;
    }

    /**
     * Ověří cenu zadanou uživatelem. Vrací českou chybovou hlášku,
     * nebo null, když je pole prázdné (palivo se nehlásí) nebo cena platná.
     */
    public static String validateUserPrice(String s, String currency) {
        if (s == null || s.trim().isEmpty()) return null;
        String t = s.trim().replace(" ", "").replace(',', '.');
        double v;
        try {
            v = Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return "Cena musí být číslo, například 36,90.";
        }
        if (v == 0) {
            return "Cena nesmí být 0. Zadej skutečnou cenu, nebo pole nech prázdné.";
        }
        if (v < 0) {
            return "Cena nesmí být záporná.";
        }
        if (!isPlausibleForCurrency(v, currency)) {
            return "Cena " + formatPrice(v) + " " + currency
                    + "/l nevypadá věrohodně. Zkontroluj ji, prosím.";
        }
        return null;
    }

    private static double parse(String whole, String frac) {
        try {
            return Double.parseDouble(whole + "." + frac);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean containsClose(List<Double> list, double v) {
        for (Double d : list) {
            if (Math.abs(d - v) < 0.001) return true;
        }
        return false;
    }

    /** Načte cenu zadanou uživatelem; přijímá desetinnou čárku i tečku. */
    public static Double parseUserPrice(String s) {
        return parseUserPrice(s, "CZK");
    }

    public static Double parseUserPrice(String s, String currency) {
        if (s == null) return null;
        String t = s.trim().replace(" ", "").replace(',', '.');
        if (t.isEmpty()) return null;
        try {
            double v = Double.parseDouble(t);
            return isPlausibleForCurrency(v, currency) ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Krok tlačítek +/− v zadání ceny (v0.10.15). */
    public static double stepAmount(String currency) {
        return "EUR".equals(currency) ? 0.01 : 0.10;
    }

    /**
     * Cena po klepnutí na +/−: posune o krok, zaokrouhlí na
     * haléře/centy a drží se ve věrohodném rozsahu měny
     * (cena nikdy nespadne na 0 ani mimo rozsah).
     */
    public static double steppedPrice(double value, String currency,
                                      int direction) {
        double step = stepAmount(currency);
        double v = Math.round((value + direction * step) * 100.0) / 100.0;
        double min = "EUR".equals(currency) ? 0.50 : 5.00;
        double max = "EUR".equals(currency) ? 4.99 : 99.99;
        if (v < min) v = min;
        if (v > max) v = max;
        return v;
    }

    /**
     * Je zadaná cena jiná než předvyplněná poslední známá?
     * Nezměněné předvyplněné ceny se znovu neukládají ani
     * neodesílají jako nová hlášení (v0.10.15).
     */
    public static boolean priceChanged(Double baseline, Double value) {
        if (value == null) return false;
        return baseline == null || Math.abs(value - baseline) > 0.004;
    }

    public static String formatPrice(double v) {
        return String.format(Locale.forLanguageTag("cs-CZ"), "%.2f", v);
    }
}
