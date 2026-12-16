package cz.marek.cenyupumpy;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Best-effort vyhodnocení OSM opening_hours pro aktuální čas (v0.6.0).
 *
 * Podporované formáty z českých dat: "24/7", "06:00-22:00",
 * "Mo-Su 05:00-22:00", "Mo-Fr 06:00-20:00; Sa,Su 07:00-20:00",
 * "Mo-Fr 07:00-11:00, 13:00-16:00", noční rozsahy přes půlnoc,
 * "Su off", "PH" (svátky se ignorují – nevíme, zda je svátek),
 * měsíční rozsahy "Mar-Oct 06:00-21:00; Nov-Feb 06:00-20:00",
 * české zkratky dnů "Po–Pá 06:00–21:00, So–Ne 07:00–21:00".
 * Pozdější pravidlo pro stejný den přepisuje dřívější (OSM sémantika).
 * Co nejde spolehlivě vyhodnotit, vrací UNKNOWN – aplikace pak stav
 * nezobrazuje jako fakt.
 */
public final class OpeningHours {

    public enum State { OPEN, CLOSED, UNKNOWN }

    public static final class Result {
        public State state = State.UNKNOWN;
        /** Otevřeno nepřetržitě (24/7 nebo 00:00-24:00). */
        public boolean nonstop = false;
        /** Minuta zavření (0-1439), -1 = neznámé/nonstop. */
        public int closesAtMin = -1;
        /** Minuta příštího otevření dnes/zítra (0-1439), -1 = neznámé. */
        public int opensAtMin = -1;
        /** Dnešní rozsah např. "6:00–21:00", prázdné = neznámé/zavřeno. */
        public String todayRange = "";
    }

    /** Týdenní rozpis pro ikony dnů v detailu stanice (v0.6.4). */
    public static final class Week {
        /** Podařilo se dobu rozparsovat na dny. */
        public boolean known = false;
        /** Celý týden nonstop (24/7). */
        public boolean nonstop = false;
        /** Složitá doba (dělený den, měsíce, svátky…) – ikonová
         *  úprava ji může zjednodušit. */
        public boolean complex = false;
        /** days[0]=pondělí..days[6]=neděle; seznam intervalů
         *  [startMin,endMin] (end může být >1440), prázdný = zavřeno. */
        @SuppressWarnings("unchecked")
        public final List<int[]>[] days = new List[7];
    }

    private static final String[] DAY_CODES = {"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"};
    private static final String[] MONTH_CODES = {"Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    private static final Pattern TIME_RANGE =
            Pattern.compile("(\\d{1,2}):(\\d{2})\\s*-\\s*(\\d{1,2}):(\\d{2})\\+?");

    private OpeningHours() {
    }

    /** Vyhodnocení pro teď (lokální čas telefonu). */
    public static Result evaluateNow(String oh) {
        Calendar now = Calendar.getInstance();
        int dow = now.get(Calendar.DAY_OF_WEEK); // 1=neděle
        int dayMon1 = dow == Calendar.SUNDAY ? 7 : dow - 1;
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        return evaluate(oh, now.get(Calendar.MONTH) + 1, dayMon1, minute);
    }

    /**
     * @param month 1-12, @param dayMon1 1=pondělí..7=neděle,
     * @param minuteOfDay 0-1439
     */
    public static Result evaluate(String oh, int month, int dayMon1, int minuteOfDay) {
        Result r = new Result();
        if (oh == null) return r;
        String s = normalize(oh);
        if (s.isEmpty()) return r;
        if (s.equals("24/7")) {
            r.state = State.OPEN;
            r.nonstop = true;
            r.todayRange = "0:00–24:00";
            return r;
        }
        if (s.equals("off") || s.equals("closed")) {
            r.state = State.CLOSED;
            return r;
        }
        Parsed parsed = parse(oh, month);
        if (!parsed.anyRule) return r;
        List<List<int[]>> byDay = parsed.byDay;

        List<int[]> today = byDay.get(dayMon1);
        int yesterday = dayMon1 == 1 ? 7 : dayMon1 - 1;
        List<int[]> yday = byDay.get(yesterday);

        // Otevřeno z včerejšího nočního rozsahu?
        if (yday != null) {
            for (int[] iv : yday) {
                if (iv[1] > 1440 && minuteOfDay < iv[1] - 1440) {
                    r.state = State.OPEN;
                    r.closesAtMin = iv[1] - 1440;
                    r.todayRange = rangeText(iv);
                    return r;
                }
            }
        }
        if (today != null) {
            for (int[] iv : today) {
                if (minuteOfDay >= iv[0] && minuteOfDay < Math.min(iv[1], 1440)) {
                    r.state = State.OPEN;
                    r.nonstop = iv[0] == 0 && iv[1] >= 1440;
                    r.closesAtMin = r.nonstop ? -1 : iv[1] % 1440;
                    r.todayRange = rangeText(iv);
                    return r;
                }
            }
            // Zavřeno: příští otevření dnes, jinak zítra.
            r.state = State.CLOSED;
            if (!today.isEmpty()) r.todayRange = rangeText(today.get(0));
            for (int[] iv : today) {
                if (iv[0] > minuteOfDay) {
                    r.opensAtMin = iv[0];
                    return r;
                }
            }
            int tomorrow = dayMon1 % 7 + 1;
            List<int[]> tom = byDay.get(tomorrow);
            if (tom != null && !tom.isEmpty()) r.opensAtMin = tom.get(0)[0];
            return r;
        }
        // Pro dnešek žádné pravidlo (např. jen Mo-Fr a je sobota):
        // stanice je dnes zavřená, pokud nějaké pravidlo existuje.
        r.state = State.CLOSED;
        for (int add = 1; add <= 7; add++) {
            int d = (dayMon1 - 1 + add) % 7 + 1;
            List<int[]> list = byDay.get(d);
            if (list != null && !list.isEmpty()) {
                r.opensAtMin = list.get(0)[0];
                break;
            }
        }
        return r;
    }


    private static final class Parsed {
        final List<List<int[]>> byDay = new ArrayList<>();
        boolean anyRule = false;
        boolean complex = false;
        Parsed() {
            for (int i = 0; i < 8; i++) byDay.add(null);
        }
    }

    /** Rozparsuje pravidla na intervaly po dnech (1=pondělí..7=neděle). */
    private static Parsed parse(String oh, int month) {
        Parsed parsed = new Parsed();
        if (oh == null) return parsed;
        if (oh.contains("||") || oh.contains("(")) parsed.complex = true;
        String s = normalize(oh);
        if (s.isEmpty()) return parsed;
        for (String rawRule : s.split(";")) {
            String rule = rawRule.trim();
            if (rule.isEmpty()) continue;
            int[] months = parseMonthPrefix(rule);
            if (months != null) {
                parsed.complex = true;
                if (!monthInRange(month, months[0], months[1])) continue;
                rule = rule.substring(months[2]).trim();
                if (rule.startsWith(":")) rule = rule.substring(1).trim();
                if (rule.isEmpty()) continue;
            }
            boolean[] days = new boolean[8];
            boolean onlyPh = false;
            String rest = rule;
            Matcher dm = Pattern.compile(
                    "^((?:Mo|Tu|We|Th|Fr|Sa|Su|PH)(?:\\s*[-,]\\s*(?:Mo|Tu|We|Th|Fr|Sa|Su|PH))*)\\s+(.*)$")
                    .matcher(rule);
            if (dm.matches()) {
                rest = dm.group(2).trim();
                onlyPh = true;
                for (String tok : dm.group(1).split(",")) {
                    tok = tok.trim();
                    if (tok.equals("PH")) { parsed.complex = true; continue; }
                    onlyPh = false;
                    if (tok.contains("-")) {
                        String[] ab = tok.split("-");
                        int a = dayIndex(ab[0].trim());
                        int b = dayIndex(ab[1].trim());
                        if (a < 0 || b < 0) continue;
                        int d = a;
                        while (true) {
                            days[d] = true;
                            if (d == b) break;
                            d = d % 7 + 1;
                        }
                    } else {
                        int d = dayIndex(tok);
                        if (d > 0) days[d] = true;
                    }
                }
                if (onlyPh) continue;
            } else {
                for (int d = 1; d <= 7; d++) days[d] = true;
            }
            List<int[]> intervals = new ArrayList<>();
            String low = rest.toLowerCase(java.util.Locale.ROOT);
            boolean isOff = low.equals("off") || low.equals("closed")
                    || low.endsWith(" off");
            if (!isOff) {
                if (rest.contains("+")) parsed.complex = true;
                Matcher tm = TIME_RANGE.matcher(rest);
                while (tm.find()) {
                    int start = Integer.parseInt(tm.group(1)) * 60
                            + Integer.parseInt(tm.group(2));
                    int end = Integer.parseInt(tm.group(3)) * 60
                            + Integer.parseInt(tm.group(4));
                    if (start == 0 && end == 0) end = 1440;
                    if (end <= start) end += 1440;
                    if (start >= 1440) continue;
                    intervals.add(new int[]{start, end});
                }
                if (intervals.isEmpty()) continue;
                if (intervals.size() > 1) parsed.complex = true;
            }
            parsed.anyRule = true;
            for (int d = 1; d <= 7; d++) {
                if (days[d]) parsed.byDay.set(d, intervals);
            }
        }
        return parsed;
    }

    /** Týdenní rozpis pro aktuální měsíc. */
    public static Week parseWeek(String oh) {
        return parseWeek(oh, Calendar.getInstance().get(Calendar.MONTH) + 1);
    }

    public static Week parseWeek(String oh, int month) {
        Week w = new Week();
        for (int i = 0; i < 7; i++) w.days[i] = new ArrayList<>();
        if (oh == null || oh.trim().isEmpty()) return w;
        String s = normalize(oh);
        if (s.equals("24/7")) {
            w.known = true;
            w.nonstop = true;
            for (int i = 0; i < 7; i++) w.days[i].add(new int[]{0, 1440});
            return w;
        }
        if (s.equals("off") || s.equals("closed")) {
            w.known = true;
            return w;
        }
        Parsed parsed = parse(oh, month);
        w.complex = parsed.complex;
        if (!parsed.anyRule) return w;
        w.known = true;
        for (int d = 1; d <= 7; d++) {
            List<int[]> list = parsed.byDay.get(d);
            if (list != null) w.days[d - 1] = list;
        }
        return w;
    }

    /**
     * Sestaví OSM opening_hours z týdenního rozpisu ikonového editoru.
     * ranges[0]=pondělí..ranges[6]=neděle; null = zavřeno,
     * [0,1440] = nonstop, jinak [otevřeníMin, zavřeníMin]
     * (zavření může být >1440 pro noční provoz přes půlnoc).
     */
    public static String buildOsm(int[][] ranges) {
        if (ranges == null || ranges.length != 7) return "";
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < 7) {
            int j = i;
            while (j + 1 < 7 && sameRange(ranges[j + 1], ranges[i])) j++;
            if (sb.length() > 0) sb.append("; ");
            boolean wholeWeek = i == 0 && j == 6;
            int[] r = ranges[i];
            if (r == null) {
                sb.append(wholeWeek ? "off"
                        : dayPart(i, j) + " off");
            } else if (r[0] == 0 && r[1] >= 1440) {
                sb.append(wholeWeek ? "24/7"
                        : dayPart(i, j) + " 00:00-24:00");
            } else {
                String time = fmtOsm(r[0]) + "-" + fmtOsm(r[1]);
                sb.append(wholeWeek ? time : dayPart(i, j) + " " + time);
            }
            i = j + 1;
        }
        return sb.toString();
    }

    private static boolean sameRange(int[] a, int[] b) {
        if (a == null || b == null) return a == b;
        return a[0] == b[0] && a[1] == b[1];
    }

    private static String dayPart(int from, int to) {
        return from == to ? DAY_CODES[from]
                : DAY_CODES[from] + "-" + DAY_CODES[to];
    }

    private static String fmtOsm(int minute) {
        if (minute == 1440) return "24:00";
        int m = ((minute % 1440) + 1440) % 1440;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", m / 60, m % 60);
    }

    private static String rangeText(int[] iv) {
        return fmtMin(iv[0]) + "–" + fmtMin(iv[1] % 1440 == 0 && iv[1] > 0
                ? 1440 : iv[1] % 1440);
    }

    public static String fmtMin(int minute) {
        if (minute == 1440) return "24:00";
        int m = ((minute % 1440) + 1440) % 1440;
        return String.format(java.util.Locale.ROOT, "%d:%02d", m / 60, m % 60);
    }

    private static int dayIndex(String code) {
        for (int i = 0; i < DAY_CODES.length; i++) {
            if (DAY_CODES[i].equals(code)) return i + 1;
        }
        return -1;
    }

    private static int monthIndex(String code) {
        for (int i = 0; i < MONTH_CODES.length; i++) {
            if (MONTH_CODES[i].equals(code)) return i + 1;
        }
        return -1;
    }

    private static boolean monthInRange(int month, int a, int b) {
        if (a <= b) return month >= a && month <= b;
        return month >= a || month <= b;
    }

    /** Vrátí [odMěsíce, doMěsíce, délkaPrefixu] nebo null. */
    private static int[] parseMonthPrefix(String rule) {
        Matcher m = Pattern.compile(
                "^(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)"
                        + "(?:\\s*-\\s*(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec))?"
                        + "(?=[\\s:])").matcher(rule);
        if (!m.find()) return null;
        int a = monthIndex(m.group(1));
        int b = m.group(2) == null ? a : monthIndex(m.group(2));
        return new int[]{a, b, m.end()};
    }

    private static String normalize(String oh) {
        String s = oh.trim()
                .replace('–', '-').replace('—', '-')
                .replaceAll("\\([^)]*\\)", " ")      // poznámky v závorkách
                .replace("\"", " ");                 // uvozovky kolem komentářů
        int fallback = s.indexOf("||");
        if (fallback >= 0) s = s.substring(0, fallback);
        // České zkratky dnů na OSM kódy (celá slova)
        s = s.replaceAll("\\bPo\\b", "Mo").replaceAll("\\bÚt\\b", "Tu")
                .replaceAll("\\bSt\\b", "We").replaceAll("\\bČt\\b", "Th")
                .replaceAll("\\bPá\\b", "Fr").replaceAll("\\bSo\\b", "Sa")
                .replaceAll("\\bNe\\b", "Su");
        // Čárka mezi pravidly: "Mo-Fr 05:00-22:00, Sa-Su 06:00-22:00"
        s = s.replaceAll("(?<=\\d),\\s*(?=(?:Mo|Tu|We|Th|Fr|Sa|Su|PH)\\b)", "; ");
        s = s.replaceAll("\\s+", " ").trim();
        // "open" jako klíčové slovo OSM ignorujeme
        s = s.replaceAll("\\bopen\\b", " ").replaceAll("\\s+", " ").trim();
        return s;
    }
}
