package cz.marek.cenyupumpy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Matematika koridoru trasy (bez závislostí na Androidu, aby šla testovat).
 *
 * Trasa z OSRM má klidně tisíce bodů. Nejdřív se zjednoduší
 * (Douglas–Peucker, tolerance v metrech), pak se segmenty zařadí do
 * mřížky (grid) podle ohraničujícího obdélníku rozšířeného o šířku
 * koridoru. Dotaz na stanici pak projde jen segmenty v její buňce,
 * ne celou trasu – pro 3 545 stanic je to rychlé i na telefonu.
 *
 * Souřadnice se promítají ekvirektangulárně kolem střední šířky trasy;
 * pro ČR a vzdálenosti v kilometrech je chyba zanedbatelná.
 */
public final class RoutePlanner {

    private RoutePlanner() {
    }

    public static final class Pt {
        public final double lat;
        public final double lon;

        public Pt(double lat, double lon) {
            this.lat = lat;
            this.lon = lon;
        }
    }

    /** Výsledek pro jednu stanici v koridoru. */
    public static final class Hit {
        /** Vzdálenost stanice od čáry trasy v metrech. */
        public final double distM;
        /** Kilometry podél trasy od startu k nejbližšímu bodu trasy. */
        public final double alongM;

        Hit(double distM, double alongM) {
            this.distM = distM;
            this.alongM = alongM;
        }

        /** Přibližná zajížďka: tam a zpět od trasy ke stanici. */
        public double detourM() {
            return 2.0 * distM;
        }
    }

    private static final double EARTH_R = 6371000.0;

    /**
     * Zjednodušení lomené čáry Douglas–Peucker algoritmem.
     * Tolerance v metrech; koncové body vždy zůstanou.
     */
    public static List<Pt> simplify(List<Pt> points, double toleranceM) {
        if (points == null || points.size() <= 2 || toleranceM <= 0) {
            return points == null ? new ArrayList<>() : new ArrayList<>(points);
        }
        double lat0 = 0;
        for (Pt p : points) lat0 += p.lat;
        lat0 /= points.size();
        int n = points.size();
        double[] xs = new double[n];
        double[] ys = new double[n];
        for (int i = 0; i < n; i++) {
            xs[i] = projectX(points.get(i).lon, lat0);
            ys[i] = projectY(points.get(i).lat);
        }
        boolean[] keep = new boolean[n];
        keep[0] = true;
        keep[n - 1] = true;
        simplifyRange(xs, ys, 0, n - 1, toleranceM, keep);
        List<Pt> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (keep[i]) out.add(points.get(i));
        }
        return out;
    }

    private static void simplifyRange(double[] xs, double[] ys, int from, int to,
                                      double toleranceM, boolean[] keep) {
        if (to <= from + 1) return;
        double ax = xs[from], ay = ys[from];
        double bx = xs[to], by = ys[to];
        double dx = bx - ax, dy = by - ay;
        double len2 = dx * dx + dy * dy;
        double maxDist = -1;
        int maxIdx = -1;
        for (int i = from + 1; i < to; i++) {
            double d;
            if (len2 == 0) {
                d = Math.hypot(xs[i] - ax, ys[i] - ay);
            } else {
                double t = ((xs[i] - ax) * dx + (ys[i] - ay) * dy) / len2;
                t = Math.max(0, Math.min(1, t));
                d = Math.hypot(xs[i] - (ax + t * dx), ys[i] - (ay + t * dy));
            }
            if (d > maxDist) {
                maxDist = d;
                maxIdx = i;
            }
        }
        if (maxIdx > 0 && maxDist > toleranceM) {
            keep[maxIdx] = true;
            simplifyRange(xs, ys, from, maxIdx, toleranceM, keep);
            simplifyRange(xs, ys, maxIdx, to, toleranceM, keep);
        }
    }

    private static double projectX(double lon, double lat0) {
        return EARTH_R * Math.cos(Math.toRadians(lat0)) * Math.toRadians(lon);
    }

    private static double projectY(double lat) {
        return EARTH_R * Math.toRadians(lat);
    }

    /** Připravený koridor: segmenty trasy v mřížce pro rychlé dotazy. */
    public static final class Corridor {
        private final double lat0;
        private final double maxDistM;
        private final double cellM;
        private final double[] sx1, sy1, sx2, sy2, cumM, segLenM;
        private final Map<Long, List<Integer>> grid = new HashMap<>();
        /** Celková délka zjednodušené trasy v metrech. */
        public final double totalLengthM;
        /** Počet segmentů po zjednodušení. */
        public final int segmentCount;

        /**
         * @param route zjednodušená trasa (aspoň 2 body)
         * @param maxDistM poloviční šířka koridoru (vzdálenost od čáry)
         */
        public Corridor(List<Pt> route, double maxDistM) {
            this.maxDistM = maxDistM;
            double sum = 0;
            for (Pt p : route) sum += p.lat;
            this.lat0 = route.isEmpty() ? 49.8 : sum / route.size();
            int seg = Math.max(0, route.size() - 1);
            sx1 = new double[seg];
            sy1 = new double[seg];
            sx2 = new double[seg];
            sy2 = new double[seg];
            cumM = new double[seg];
            segLenM = new double[seg];
            double cum = 0;
            for (int i = 0; i < seg; i++) {
                Pt a = route.get(i);
                Pt b = route.get(i + 1);
                sx1[i] = projectX(a.lon, lat0);
                sy1[i] = projectY(a.lat);
                sx2[i] = projectX(b.lon, lat0);
                sy2[i] = projectY(b.lat);
                segLenM[i] = Math.hypot(sx2[i] - sx1[i], sy2[i] - sy1[i]);
                cumM[i] = cum;
                cum += segLenM[i];
            }
            totalLengthM = cum;
            segmentCount = seg;
            // Buňka aspoň tak velká jako koridor, ať dotaz stačí jedna.
            cellM = Math.max(maxDistM, 1000.0);
            for (int i = 0; i < seg; i++) {
                double minX = Math.min(sx1[i], sx2[i]) - maxDistM;
                double maxX = Math.max(sx1[i], sx2[i]) + maxDistM;
                double minY = Math.min(sy1[i], sy2[i]) - maxDistM;
                double maxY = Math.max(sy1[i], sy2[i]) + maxDistM;
                long cx1 = cellOf(minX), cx2 = cellOf(maxX);
                long cy1 = cellOf(minY), cy2 = cellOf(maxY);
                for (long cx = cx1; cx <= cx2; cx++) {
                    for (long cy = cy1; cy <= cy2; cy++) {
                        long key = key(cx, cy);
                        List<Integer> list = grid.get(key);
                        if (list == null) {
                            list = new ArrayList<>();
                            grid.put(key, list);
                        }
                        list.add(i);
                    }
                }
            }
        }

        private long cellOf(double v) {
            return (long) Math.floor(v / cellM);
        }

        private static long key(long cx, long cy) {
            return (cx << 32) ^ (cy & 0xffffffffL);
        }

        /**
         * Nejbližší bod trasy ke stanici, pokud je do maxDistM od čáry;
         * jinak null.
         */
        public Hit query(double lat, double lon) {
            if (segmentCount == 0) return null;
            double px = projectX(lon, lat0);
            double py = projectY(lat);
            List<Integer> candidates = grid.get(key(cellOf(px), cellOf(py)));
            if (candidates == null) return null;
            double bestDist = Double.MAX_VALUE;
            double bestAlong = 0;
            for (int i : candidates) {
                double dx = sx2[i] - sx1[i];
                double dy = sy2[i] - sy1[i];
                double len2 = dx * dx + dy * dy;
                double t = len2 == 0 ? 0
                        : ((px - sx1[i]) * dx + (py - sy1[i]) * dy) / len2;
                t = Math.max(0, Math.min(1, t));
                double qx = sx1[i] + t * dx;
                double qy = sy1[i] + t * dy;
                double d = Math.hypot(px - qx, py - qy);
                if (d < bestDist) {
                    bestDist = d;
                    bestAlong = cumM[i] + t * segLenM[i];
                }
            }
            if (bestDist > maxDistM) return null;
            return new Hit(bestDist, bestAlong);
        }
    }
}
