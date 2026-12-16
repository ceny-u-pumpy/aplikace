package cz.marek.cenyupumpy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Prostorový index stanic pro mapu a shlukování špendlíků.
 * Čistá logika bez Androidu, aby šla jednotkově testovat
 * (tools-test/MapIndexTest.java) na skutečné offline databázi.
 *
 * Index je mřížka buněk zhruba 5 × 5 km; dotaz na výřez mapy
 * projde jen buňky, které výřez protíná, takže ani celá ČR
 * (3 545 stanic) mapu nezpomalí. Shlukování seskupí špendlíky,
 * které by se na obrazovce překrývaly, do bublin s počtem.
 */
public final class MapIndex {

    /** Velikost buňky mřížky ve stupních (šířka ~5,6 km,
     *  délka na 50° rovnoběžce ~5,4 km). */
    static final double CELL_LAT = 0.05;
    static final double CELL_LON = 0.075;

    private final double[] lats;
    private final double[] lons;
    private final Map<Long, List<Integer>> cells = new HashMap<>();

    /** Body jsou souřadnice stanic; index v poli = pořadí stanice
     *  v seznamu volajícího. Body bez souřadnic (0,0) se vynechají. */
    public MapIndex(double[] lats, double[] lons) {
        this.lats = lats;
        this.lons = lons;
        for (int i = 0; i < lats.length; i++) {
            if (lats[i] == 0 && lons[i] == 0) continue;
            long key = key(cellOf(lats[i], CELL_LAT), cellOf(lons[i], CELL_LON));
            List<Integer> cell = cells.get(key);
            if (cell == null) {
                cell = new ArrayList<>();
                cells.put(key, cell);
            }
            cell.add(i);
        }
    }

    public int size() {
        int n = 0;
        for (List<Integer> cell : cells.values()) n += cell.size();
        return n;
    }

    private static int cellOf(double deg, double cellDeg) {
        return (int) Math.floor(deg / cellDeg);
    }

    private static long key(int latCell, int lonCell) {
        return ((long) (latCell + 10000) << 32) | (lonCell + 10000L);
    }

    /**
     * Indexy bodů v obdélníku minLat..maxLat, minLon..maxLon
     * (včetně okrajů). Pořadí není zaručené.
     */
    public List<Integer> query(double minLat, double maxLat,
                               double minLon, double maxLon) {
        List<Integer> out = new ArrayList<>();
        int la0 = cellOf(minLat, CELL_LAT);
        int la1 = cellOf(maxLat, CELL_LAT);
        int lo0 = cellOf(minLon, CELL_LON);
        int lo1 = cellOf(maxLon, CELL_LON);
        for (int la = la0; la <= la1; la++) {
            for (int lo = lo0; lo <= lo1; lo++) {
                List<Integer> cell = cells.get(key(la, lo));
                if (cell == null) continue;
                for (int i : cell) {
                    if (lats[i] >= minLat && lats[i] <= maxLat
                            && lons[i] >= minLon && lons[i] <= maxLon) {
                        out.add(i);
                    }
                }
            }
        }
        return out;
    }

    // ------------------------------------------- Web Mercator (dlaždice OSM)

    /** Velikost světa v pixelech při daném (i necelém) zoomu. */
    public static double worldSize(double zoom) {
        return 256.0 * Math.pow(2.0, zoom);
    }

    public static double lonToX(double lon, double zoom) {
        return (lon + 180.0) / 360.0 * worldSize(zoom);
    }

    public static double latToY(double lat, double zoom) {
        double rad = Math.toRadians(Math.max(-85.05, Math.min(85.05, lat)));
        return (1.0 - Math.log(Math.tan(rad) + 1.0 / Math.cos(rad)) / Math.PI)
                / 2.0 * worldSize(zoom);
    }

    public static double xToLon(double x, double zoom) {
        return x / worldSize(zoom) * 360.0 - 180.0;
    }

    public static double yToLat(double y, double zoom) {
        double n = Math.PI - 2.0 * Math.PI * y / worldSize(zoom);
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }

    /**
     * Zeměpisný obdélník výřezu: [minLat, maxLat, minLon, maxLon]
     * pro střed, zoom a rozměr obrazovky v pixelech. MarginPx
     * rozšíří výřez, aby špendlíky těsně za okrajem neblikly.
     */
    public static double[] viewport(double centerLat, double centerLon,
                                    double zoom, int widthPx, int heightPx,
                                    int marginPx) {
        double cx = lonToX(centerLon, zoom);
        double cy = latToY(centerLat, zoom);
        double left = cx - widthPx / 2.0 - marginPx;
        double right = cx + widthPx / 2.0 + marginPx;
        double top = cy - heightPx / 2.0 - marginPx;
        double bottom = cy + heightPx / 2.0 + marginPx;
        return new double[]{yToLat(bottom, zoom), yToLat(top, zoom),
                xToLon(left, zoom), xToLon(right, zoom)};
    }

    // ------------------------------------------------------- shlukování

    /** Jeden nakreslený prvek mapy: buď jedna stanice, nebo shluk. */
    public static final class Cluster {
        /** Indexy bodů (stanic) v tomto prvku, aspoň jeden. */
        public final List<Integer> members = new ArrayList<>();
        /** Průměrná zeměpisná poloha členů (bublina se kreslí tam). */
        public double lat;
        public double lon;

        public boolean isCluster() {
            return members.size() > 1;
        }
    }

    /**
     * Seskupí body podle obrazovkových souřadnic do buněk cellPx:
     * body ve stejné buňce se kreslí jako jedna bublina s počtem.
     * xs/ys jsou pixely na obrazovce pro body indices (stejné pořadí).
     */
    public List<Cluster> cluster(List<Integer> indices, double[] xs,
                                 double[] ys, double cellPx) {
        Map<Long, Cluster> byCell = new HashMap<>();
        List<Cluster> out = new ArrayList<>();
        for (int k = 0; k < indices.size(); k++) {
            int i = indices.get(k);
            long key = ((long) Math.floor(xs[k] / cellPx) << 32)
                    | ((long) Math.floor(ys[k] / cellPx) & 0xFFFFFFFFL);
            Cluster c = byCell.get(key);
            if (c == null) {
                c = new Cluster();
                byCell.put(key, c);
                out.add(c);
            }
            c.members.add(i);
            c.lat += lats[i];
            c.lon += lons[i];
        }
        for (Cluster c : out) {
            c.lat /= c.members.size();
            c.lon /= c.members.size();
        }
        return out;
    }
}
