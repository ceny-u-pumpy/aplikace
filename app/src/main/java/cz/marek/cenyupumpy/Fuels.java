package cz.marek.cenyupumpy;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Katalog paliv (Marek 13. 12. 2026: seznam z Pumpdroidu + NATURAL 100
 * z dosavadních dat). Kódy jsou stabilní klíče v záznamech, nastavení
 * i úpravách stanic; staré kódy z offline databáze (95/98/100/D/LPG/CNG)
 * se při načtení převádějí na tyto kódy, takže staré záznamy, oblíbené
 * i úpravy zůstávají platné.
 */
public final class Fuels {

    public static final class Fuel {
        public final String code;
        public final String name;
        public final String shortLabel;
        public final String bg;
        public final String fg;
        public final String family;

        Fuel(String code, String name, String shortLabel,
             String bg, String fg, String family) {
            this.code = code;
            this.name = name;
            this.shortLabel = shortLabel;
            this.bg = bg;
            this.fg = fg;
            this.family = family;
        }
    }

    private static Fuel f(String code, String name, String shortLabel,
                          String bg, String family) {
        return new Fuel(code, name, shortLabel, bg,
                "#FFD500".equals(bg) || "#F9A825".equals(bg)
                        ? "#000000" : "#FFFFFF", family);
    }

    /** Pořadí přesně podle Markových screenshotů; NATURAL 100 je
     *  vložený za NATURAL 98 (dosavadní data i záznamy). */
    public static final Fuel[] ALL = {
            f("natural95", "NATURAL 95", "95", "#2E9E4F", "benzin"),
            f("diesel", "DIESEL", "D", "#212121", "nafta"),
            f("lpg", "LPG", "LPG", "#FFD500", "LPG"),
            f("natural91", "NATURAL 91", "91", "#66BB6A", "benzin"),
            f("natural98", "NATURAL 98", "98", "#1B7A43", "benzin"),
            f("natural100", "NATURAL 100", "100", "#7B1FA2", "benzin"),
            f("special91", "SPECIAL 91", "SP91", "#81C784", "benzin"),
            f("biodiesel_b100", "BIO DIESEL B100", "B100", "#827717", "nafta"),
            f("e85", "E85", "E85", "#EF6C00", "ostatní"),
            f("cng", "CNG", "CNG", "#1565C0", "CNG"),
            f("ultra95", "ULTRA 95", "U95", "#00897B", "benzin"),
            f("ultra_diesel", "ULTRA DIESEL", "UD", "#37474F", "nafta"),
            f("verva_diesel", "VERVA DIESEL", "VD", "#4E342E", "nafta"),
            f("verva_diesel_plus", "VERVA DIESEL PLUS", "VD+", "#3E2723", "nafta"),
            f("verva100", "VERVA 100", "V100", "#6A1B9A", "benzin"),
            f("verva95", "VERVA 95", "V95", "#43A047", "benzin"),
            f("verva98", "VERVA 98", "V98", "#2E7D32", "benzin"),
            f("maxxmotion95", "MAXXMOTION 95", "MM95", "#AD1457", "benzin"),
            f("maxxmotion100", "MAXXMOTION 100", "MM100", "#880E4F", "benzin"),
            f("maxxmotion_diesel", "MAXXMOTION DIESEL", "MMD", "#263238", "nafta"),
            f("optimal95e", "OPTIMAL 95 E", "OP95", "#7CB342", "benzin"),
            f("optimal_diesel", "OPTIMAL DIESEL", "OPD", "#455A64", "nafta"),
            f("optimal_diesel_plus", "OPTIMAL DIESEL PLUS", "OPD+", "#37474F", "nafta"),
            f("vpower_nitro", "V-POWER NITRO+", "VP", "#C62828", "benzin"),
            f("vpower_nitro_diesel", "V-POWER NITRO+ DIESEL", "VP D", "#212121", "nafta"),
            f("vpower_racing", "V-POWER RACING", "VPR", "#B71C1C", "benzin"),
            f("evo_natural100plus", "EVO NATURAL 100+", "EVO100", "#4527A0", "benzin"),
            f("evo_diesel_plus", "EVO DIESEL+", "EVO D", "#1A237E", "nafta"),
            f("natural95_plus", "NATURAL 95 PLUS", "95+", "#00838F", "benzin"),
            f("diesel_plus", "DIESEL PLUS", "D+", "#424242", "nafta"),
            f("eco_diesel_b30", "ECO DIESEL B30", "B30", "#558B2F", "nafta"),
            f("diesel_arctic", "DIESEL ARCTIC", "ARC", "#0277BD", "nafta"),
            f("drive95", "DRIVE 95", "DR95", "#F9A825", "benzin"),
            f("drive_diesel", "DRIVE DIESEL", "DRD", "#5D4037", "nafta"),
            f("adblue", "AdBlue", "ADB", "#0D47A1", "AdBlue"),
    };

    /** Klasická paliva pro zadání, když nabízená paliva stanice
     *  nejsou v datech. */
    public static final String[] CLASSIC_ENTRY =
            {"natural95", "natural98", "diesel", "lpg"};

    private Fuels() {
    }

    public static Fuel byCode(String code) {
        if (code == null) return null;
        String c = normalizeCode(code);
        for (Fuel fuel : ALL) {
            if (fuel.code.equals(c)) return fuel;
        }
        return null;
    }

    public static Fuel byName(String name) {
        if (name == null) return null;
        for (Fuel fuel : ALL) {
            if (fuel.name.equalsIgnoreCase(name.trim())) return fuel;
        }
        return null;
    }

    public static String name(String code) {
        Fuel fuel = byCode(code);
        return fuel == null ? "NATURAL 95" : fuel.name;
    }

    public static String[] codes() {
        String[] out = new String[ALL.length];
        for (int i = 0; i < ALL.length; i++) out[i] = ALL[i].code;
        return out;
    }

    public static String[] names() {
        String[] out = new String[ALL.length];
        for (int i = 0; i < ALL.length; i++) out[i] = ALL[i].name;
        return out;
    }

    public static int indexOf(String code) {
        String c = normalizeCode(code);
        for (int i = 0; i < ALL.length; i++) {
            if (ALL[i].code.equals(c)) return i;
        }
        return 0;
    }

    /** Staré kódy (offline databáze, starší úpravy) -> kód katalogu. */
    public static String normalizeCode(String code) {
        if (code == null) return "";
        String c = code.trim().toLowerCase(Locale.ROOT);
        switch (c) {
            case "95": return "natural95";
            case "98": return "natural98";
            case "100": return "natural100";
            case "91": return "natural91";
            case "d": return "diesel";
            case "lpg": return "lpg";
            case "cng": return "cng";
            case "adblue": return "adblue";
            default: return c;
        }
    }

    public static boolean isKnown(String code) {
        return byCode(code) != null;
    }

    /** Seznam kódů oddělený čárkou -> normalizovaný, bez duplicit,
     *  v pořadí katalogu. Neznámé kódy se zahodí. */
    public static String normalizeCsv(String csv) {
        Set<String> set = parseCsv(csv);
        List<String> out = new ArrayList<>();
        for (Fuel fuel : ALL) {
            if (set.contains(fuel.code)) out.add(fuel.code);
        }
        return String.join(",", out);
    }

    public static Set<String> parseCsv(String csv) {
        Set<String> set = new LinkedHashSet<>();
        if (csv == null) return set;
        for (String part : csv.split(",")) {
            String c = normalizeCode(part);
            if (isKnown(c)) set.add(c);
        }
        return set;
    }

    /** Kódy z množiny v pořadí katalogu, oddělené čárkou. */
    public static String toCsv(Set<String> codes) {
        List<String> out = new ArrayList<>();
        for (Fuel fuel : ALL) {
            if (codes.contains(fuel.code)) out.add(fuel.code);
        }
        return String.join(",", out);
    }
}
