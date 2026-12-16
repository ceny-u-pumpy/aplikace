package cz.marek.cenyupumpy;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Katalog provozovatelů (Marek 13. 12. 2026: seznam ze screenshotů
 * Pumpdroidu, 66 názvů, doplněný o značky z naší offline databáze,
 * které v seznamu chyběly a mají aspoň 3 stanice – 21 dalších,
 * celkem 87). Pořadí je abecední bez ohledu na diakritiku, stejně
 * jako na Markově seznamu (ČEPRO před CHEMIS apod.). "Všechny"
 * není provozovatel, je to jen volba filtru v Nastavení.
 *
 * Mapování stanice na provozovatele: značka z databáze/úpravy se
 * normalizuje (velikost písmen, diakritika, právní přípony
 * s.r.o./a.s.) a přes aliasy přiřadí ke katalogu (ARMEX -> ARMEX OIL,
 * VENA -> VENA-TRADE, EuroOil -> EUROOIL, Benzina -> BENZINA, ale
 * stanice se značkou ORLEN zůstává ORLEN). Značka, která v katalogu
 * není, je OSTATNI; stanice bez značky, u které provozovatele nejde
 * odvodit ani z názvu, je UNKNOWN.
 */
public final class Operators {

    public static final String UNKNOWN = "UNKNOWN";
    public static final String OSTATNI = "OSTATNI";

    /** Katalog provozovatelů v abecedním pořadí (bez diakritiky). */
    public static final String[] ALL = {
            "A+S",
            "Acter",
            "AGIP",
            "AGP",
            "AGROPODNIK DOMAŽLICE A.S.",
            "ALITRON",
            "ARAL",
            "ARMEX OIL",
            "AS",
            "AVANTI",
            "AVIA",
            "BENZINA",
            "BENZINOL",
            "Bonett",
            "BP",
            "ČEPRO",
            "CHEMIS",
            "CNG",
            "Cobalt",
            "Coop",
            "CRODUX",
            "CS Point",
            "ČSAD",
            "ČSAD JIHOTRANS",
            "CYKLOS",
            "D-Oil",
            "DALIOIL",
            "EUROBIT",
            "EUROOIL",
            "EuroWAG",
            "F1",
            "FILL",
            "FLAGA S.R.O.",
            "Free1 GAS",
            "G.A.S. PETROLEUM",
            "GLOBUS",
            "GO TANK S.R.O.",
            "H+S BUSSI S.R.O.",
            "HDB",
            "HERST",
            "HOS",
            "HUNSGAS",
            "ICOM",
            "INA",
            "Innogy",
            "JURKI",
            "KM-PRONA",
            "Koloc",
            "KONTAKT - SLUŽBY MOTORISTUM",
            "Kralupol",
            "LIMITOO",
            "LPG BARRANDOV",
            "LUCON CZ",
            "LUKOIL",
            "MAKRO",
            "Martin Oil",
            "MEDOS",
            "MOL",
            "NIKEY",
            "OIL TEAM",
            "OKTAN",
            "OMV",
            "ORLEN",
            "OSTATNI",
            "PAP OIL",
            "PASOIL",
            "PETRA",
            "PETROL",
            "PRIM",
            "ROBIN OIL",
            "SHELL",
            "SILMET",
            "SLOVNAFT",
            "TANK ONO",
            "TESCO",
            "TIFON",
            "TOMEGAS",
            "Top Tank",
            "UNICORN",
            "UNKNOWN",
            "Velta",
            "VENA-TRADE",
            "Vendys",
            "VS Petrol",
            "W8",
            "ZARIS",
            "Zerogas",
    };

    /** Značky doplněné z offline databáze (aspoň 3 stanice), které
     *  na Markově seznamu nebyly. Jen pro přehled/testy. */
    public static final String[] EXTRAS = {
            "Acter", "AGP", "Bonett", "Cobalt", "Coop", "CS Point",
            "D-Oil", "EuroWAG", "Free1 GAS", "HOS", "ICOM", "Innogy",
            "Koloc", "Kralupol", "Martin Oil", "PETRA", "Top Tank",
            "Vendys", "Velta", "VS Petrol", "Zerogas",
    };

    private static final Map<String, String> BY_NORMALIZED = new HashMap<>();
    private static final Map<String, String> ALIASES = new HashMap<>();

    static {
        for (String name : ALL) BY_NORMALIZED.put(normalize(name), name);
        // Alias: normalizovaná značka z dat -> provozovatel katalogu.
        alias("armex", "ARMEX OIL");
        alias("vena", "VENA-TRADE");
        alias("kontakt", "KONTAKT - SLUŽBY MOTORISTUM");
        alias("gas", "G.A.S. PETROLEUM");
        alias("g a s", "G.A.S. PETROLEUM");
        alias("flaga", "FLAGA S.R.O.");
        alias("flaga lpg", "FLAGA S.R.O.");
        alias("go tank", "GO TANK S.R.O.");
        alias("h s bussi", "H+S BUSSI S.R.O.");
        alias("agropodnik domazlice", "AGROPODNIK DOMAŽLICE A.S.");
        alias("hungas", "HUNSGAS");
        alias("ono", "TANK ONO");
        alias("orlen express", "ORLEN");
        alias("f1 gas", "F1");
        alias("petrol oil", "PETROL");
        alias("as 24", "AS");
    }

    private static void alias(String normalized, String operator) {
        ALIASES.put(normalized, operator);
    }

    private Operators() {
    }

    /** Normalizace pro porovnání: malá písmena, bez diakritiky,
     *  vše kromě písmen a číslic je mezera. */
    public static String normalize(String txt) {
        if (txt == null) return "";
        String n = Normalizer.normalize(txt, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    public static boolean isCatalogue(String name) {
        return name != null && BY_NORMALIZED.containsKey(normalize(name))
                && BY_NORMALIZED.get(normalize(name)).equals(name);
    }

    /** Odstraní právní přípony (s.r.o., a.s., spol.) z normalizovaného
     *  názvu, pokud po nich něco zbude. */
    private static String stripLegal(String norm) {
        String s = norm;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String suffix : new String[]{" s r o", " a s", " spol"}) {
                if (s.endsWith(suffix) && s.length() > suffix.length()) {
                    s = s.substring(0, s.length() - suffix.length()).trim();
                    changed = true;
                }
            }
        }
        return s;
    }

    /**
     * Značka z dat -> provozovatel katalogu, nebo null, když značka
     * v katalogu není (pak je to OSTATNI, viz operatorFor).
     */
    public static String mapBrand(String brand) {
        if (brand == null) return null;
        String norm = normalize(brand);
        if (norm.isEmpty()) return null;
        String hit = BY_NORMALIZED.get(norm);
        if (hit != null) return hit;
        hit = ALIASES.get(norm);
        if (hit != null) return hit;
        String stripped = stripLegal(norm);
        if (!stripped.equals(norm)) {
            hit = BY_NORMALIZED.get(stripped);
            if (hit != null) return hit;
            hit = ALIASES.get(stripped);
            if (hit != null) return hit;
        }
        // Značka začíná názvem provozovatele (Shell Czech Republic,
        // ČSAD Hodonín, Medos Agro, Zerogas Litava…): nejdelší shoda
        // na hranici slova vyhrává, ať ČSAD JIHOTRANS nespadne do ČSAD.
        String best = null;
        int bestLen = -1;
        for (Map.Entry<String, String> e : BY_NORMALIZED.entrySet()) {
            String key = e.getKey();
            if (OSTATNI.equals(e.getValue()) || UNKNOWN.equals(e.getValue())) {
                continue;
            }
            if ((norm.startsWith(key + " ") || stripped.startsWith(key + " "))
                    && key.length() > bestLen) {
                best = e.getValue();
                bestLen = key.length();
            }
        }
        for (Map.Entry<String, String> e : ALIASES.entrySet()) {
            String key = e.getKey();
            if ((norm.startsWith(key + " ") || stripped.startsWith(key + " "))
                    && key.length() > bestLen) {
                best = e.getValue();
                bestLen = key.length();
            }
        }
        return best;
    }

    /**
     * Značka odvozená z názvu stanice u častých místních sítí, které
     * v OpenStreetMap nemají brand (Vendys, ARMEX apod.). Vrací ""
     * pro ostatní názvy. (Původně v MainActivity.effectiveBrand.)
     */
    public static String derivedBrand(String stationName) {
        String[] tok = normalize(stationName).split(" ");
        if (tok.length == 0 || tok[0].isEmpty()) return "";
        if (tok.length >= 2 && tok[0].equals("cs") && tok[1].equals("point")) {
            return "CS Point";
        }
        if (tok.length >= 2 && tok[0].equals("d") && tok[1].equals("oil")) {
            return "D-Oil";
        }
        switch (tok[0]) {
            case "vendys": return "Vendys";
            case "armex": return "ARMEX";
            case "vena": return "VENA";
            case "silmet": return "Silmet";
            case "pasoil": return "Pasoil";
            case "alitron": return "Alitron";
            case "w8": return "W8";
            case "vs": return "VS Petrol";
            case "limitoo": return "Limitoo";
            case "chemis": return "Chemis";
            case "agp": return "AGP";
            case "eurowag": return "EuroWAG";
            case "oktan": return "Oktan";
            case "zerogas": return "Zerogas";
            case "hos": return "HOS";
            case "csad": return "ČSAD";
            case "f1": return "F1";
            case "hdb": return "HDB";
            case "icom": return "ICOM";
            case "koloc": return "Koloc";
            case "medos": return "Medos";
            case "oil": return "Oil Team";
            case "acter": return "Acter";
            case "cobalt": return "Cobalt";
            case "flaga": return "Flaga";
            case "herst": return "Herst";
            case "nikey": return "Nikey";
            case "velta": return "Velta";
            default: return "";
        }
    }

    /**
     * Provozovatel stanice: ze značky (brand z dat nebo ruční úpravy),
     * jinak z názvu. Značka mimo katalog = OSTATNI, žádná značka ani
     * odvoditelný název = UNKNOWN.
     */
    public static String operatorFor(String brand, String stationName) {
        if (brand != null && !brand.trim().isEmpty()) {
            String mapped = mapBrand(brand);
            return mapped != null ? mapped : OSTATNI;
        }
        String derived = derivedBrand(stationName);
        if (!derived.isEmpty()) {
            String mapped = mapBrand(derived);
            if (mapped != null) return mapped;
        }
        String normName = normalize(stationName);
        if (normName.isEmpty() || normName.equals("cerpaci stanice")
                || normName.startsWith("cerpaci stanice ")
                || normName.equals("lpg")) {
            return UNKNOWN;
        }
        // Název začíná provozovatelem (Fill, VENA - TRADE s.r.o., as…).
        String mapped = mapBrand(stationName);
        return mapped != null ? mapped : UNKNOWN;
    }

    // ---------------------------------------------------------- odznaky
    // Vlastní barevné odznaky (žádná převzatá loga): krátký popisek,
    // barva pozadí, barva textu. Známé sítě mají ustálené barvy
    // z dosavadních odznaků, ostatní dostanou barvu z palety podle
    // názvu a popisek z počátečních písmen.

    private static final Map<String, String[]> BADGES = new HashMap<>();

    private static void badge(String operator, String label, String bg,
                              String fg) {
        BADGES.put(operator, new String[]{label, bg, fg});
    }

    static {
        badge("ORLEN", "ORLEN", "#D71920", "#FFFFFF");
        badge("MOL", "MOL", "#D71920", "#FFFFFF");
        badge("SHELL", "Shell", "#FFD500", "#DD1D21");
        badge("OMV", "OMV", "#003DA5", "#FFFFFF");
        badge("EUROOIL", "EuroOil", "#00539B", "#FFFFFF");
        badge("TANK ONO", "ONO", "#F26522", "#FFFFFF");
        badge("ROBIN OIL", "Robin", "#E30613", "#FFFFFF");
        badge("AVIA", "AVIA", "#E2001A", "#FFFFFF");
        badge("KM-PRONA", "KM", "#004B8D", "#FFFFFF");
        badge("PRIM", "PRIM", "#009FE3", "#FFFFFF");
        badge("Innogy", "innogy", "#E4002B", "#FFFFFF");
        badge("EUROBIT", "Eurobit", "#005A9C", "#FFFFFF");
        badge("Kralupol", "KRALUPOL", "#0072BC", "#FFFFFF");
        badge("TESCO", "Tesco", "#00539F", "#FFFFFF");
        badge("GLOBUS", "Globus", "#E30613", "#FFFFFF");
        badge("SLOVNAFT", "Slovnaft", "#009A44", "#FFFFFF");
        badge("BP", "BP", "#009900", "#FFFFFF");
        badge("MAKRO", "makro", "#E2001A", "#FFFFFF");
        badge("Top Tank", "TopTank", "#F39200", "#FFFFFF");
        badge("PETRA", "PETRA", "#7B1FA2", "#FFFFFF");
        badge("ZARIS", "Zaris", "#00838F", "#FFFFFF");
        badge("TOMEGAS", "Tomegas", "#EF6C00", "#FFFFFF");
        badge("HUNSGAS", "Hunsgas", "#2E7D32", "#FFFFFF");
        badge("KONTAKT - SLUŽBY MOTORISTUM", "Kontakt", "#1565C0", "#FFFFFF");
        badge("Free1 GAS", "Free1", "#00897B", "#FFFFFF");
        badge("G.A.S. PETROLEUM", "G.A.S.", "#C62828", "#FFFFFF");
        badge("UNICORN", "Unicorn", "#5E35B1", "#FFFFFF");
        badge("Bonett", "Bonett", "#00695C", "#FFFFFF");
        badge("Coop", "COOP", "#F9A825", "#000000");
        badge("Vendys", "Vendys", "#F26522", "#FFFFFF");
        badge("ARMEX OIL", "ARMEX", "#003DA5", "#FFFFFF");
        badge("VENA-TRADE", "VENA", "#AD1457", "#FFFFFF");
        badge("SILMET", "Silmet", "#00695C", "#FFFFFF");
        badge("PASOIL", "Pasoil", "#4527A0", "#FFFFFF");
        badge("ALITRON", "Alitron", "#0277BD", "#FFFFFF");
        badge("W8", "W8", "#37474F", "#FFFFFF");
        badge("VS Petrol", "VS", "#6A1B9A", "#FFFFFF");
        badge("LIMITOO", "Limitoo", "#00838F", "#FFFFFF");
        badge("CHEMIS", "Chemis", "#558B2F", "#FFFFFF");
        badge("AGP", "AGP", "#283593", "#FFFFFF");
        badge("EuroWAG", "EuroWAG", "#C62828", "#FFFFFF");
        badge("OKTAN", "Oktan", "#EF6C00", "#FFFFFF");
        badge("Zerogas", "Zerogas", "#2E7D32", "#FFFFFF");
        badge("HOS", "HOS", "#4E342E", "#FFFFFF");
        badge("ČSAD", "ČSAD", "#1565C0", "#FFFFFF");
        badge("ČSAD JIHOTRANS", "ČSAD J", "#1565C0", "#FFFFFF");
        badge("F1", "F1", "#B71C1C", "#FFFFFF");
        badge("HDB", "HDB", "#006064", "#FFFFFF");
        badge("ICOM", "ICOM", "#283593", "#FFFFFF");
        badge("Koloc", "Koloc", "#6D4C41", "#FFFFFF");
        badge("MEDOS", "Medos", "#33691E", "#FFFFFF");
        badge("OIL TEAM", "OilTeam", "#AD1457", "#FFFFFF");
        badge("Acter", "Acter", "#0277BD", "#FFFFFF");
        badge("Cobalt", "Cobalt", "#1A237E", "#FFFFFF");
        badge("D-Oil", "D-Oil", "#00838F", "#FFFFFF");
        badge("FLAGA S.R.O.", "Flaga", "#D84315", "#FFFFFF");
        badge("HERST", "Herst", "#4527A0", "#FFFFFF");
        badge("NIKEY", "Nikey", "#00695C", "#FFFFFF");
        badge("Velta", "Velta", "#7B1FA2", "#FFFFFF");
        badge("CS Point", "CS Point", "#37474F", "#FFFFFF");
        badge("BENZINA", "Benzina", "#009444", "#FFFFFF");
        badge("Martin Oil", "Martin", "#5D4037", "#FFFFFF");
        badge("UNKNOWN", "PHM", "#78909C", "#FFFFFF");
        badge("OSTATNI", "OST", "#455A64", "#FFFFFF");
    }

    private static final String[] PALETTE = {
            "#1565C0", "#6A1B9A", "#00838F", "#2E7D32", "#EF6C00",
            "#C62828", "#4527A0", "#00695C", "#AD1457", "#283593",
            "#558B2F", "#0277BD", "#5D4037", "#37474F", "#7B1FA2",
            "#00897B",
    };

    /** Odznak provozovatele: [popisek, barva pozadí, barva textu]. */
    public static String[] badge(String operator) {
        String[] known = BADGES.get(operator);
        if (known != null) return known;
        String name = operator == null ? "" : operator.trim();
        // Popisek: první slovo bez právní přípony, max 8 znaků;
        // víceslovné názvy zkracuj na počáteční písmena, když je
        // první slovo moc dlouhé.
        String clean = name.replaceAll("(?i)\\s+(s\\.r\\.o\\.|a\\.s\\.)$", "");
        String[] words = clean.split("[\\s\\-]+");
        String label;
        if (words.length == 0 || words[0].isEmpty()) {
            label = "PHM";
        } else if (words[0].length() <= 8) {
            label = words[0];
        } else {
            StringBuilder sb = new StringBuilder();
            for (String w : words) {
                if (!w.isEmpty() && sb.length() < 4) {
                    sb.append(Character.toUpperCase(w.charAt(0)));
                }
            }
            label = sb.length() > 0 ? sb.toString()
                    : words[0].substring(0, 8);
        }
        int hash = 0;
        String norm = normalize(name);
        for (int i = 0; i < norm.length(); i++) {
            hash = hash * 31 + norm.charAt(i);
        }
        String bg = PALETTE[Math.abs(hash) % PALETTE.length];
        return new String[]{label, bg, "#FFFFFF"};
    }
}
