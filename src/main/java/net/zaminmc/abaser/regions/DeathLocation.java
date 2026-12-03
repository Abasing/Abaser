package net.zaminmc.abaser.regions;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The last death location of one server slot: position, dimension, timestamp
 * and the configured "/home <name>" target for the Shift + right-click
 * navigation. All teleportation stays server-authoritative — this record
 * only remembers where the player died.
 */
public final class DeathLocation {

    public static final String DEFAULT_NAME = "Last Death";

    public String server = "";
    public int dimension = Integer.MIN_VALUE;
    public double x, y, z;
    public long timestamp;
    /** Home name for navigation ("/home <homeCommand>"); "" = not configured. */
    public String homeCommand = "";

    public boolean hasPosition() {
        return dimension != Integer.MIN_VALUE;
    }

    /** True when this record belongs to the given server + dimension slot. */
    public boolean matches(String server, int dimension) {
        return hasPosition()
                && (server == null ? "" : server).equals(this.server)
                && this.dimension == dimension;
    }

    public Map<String, Object> encode() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("server", server);
        map.put("dimension", dimension);
        map.put("x", x);
        map.put("y", y);
        map.put("z", z);
        map.put("timestamp", timestamp);
        map.put("home", homeCommand);
        return map;
    }

    public static DeathLocation decode(Map<?, ?> map) {
        DeathLocation d = new DeathLocation();
        Object server = map.get("server");
        Object dimension = map.get("dimension");
        if (!(dimension instanceof Integer)) return d;
        d.server = server instanceof String ? (String) server : "";
        d.dimension = (Integer) dimension;
        d.x = num(map.get("x"));
        d.y = num(map.get("y"));
        d.z = num(map.get("z"));
        Object ts = map.get("timestamp");
        d.timestamp = ts instanceof Long ? (Long) ts : ts instanceof Integer ? (Integer) ts : 0L;
        d.homeCommand = map.get("home") instanceof String ? (String) map.get("home") : "";
        return d;
    }

    private static double num(Object o) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        if (o instanceof Integer) return (Integer) o;
        if (o instanceof Double) return (Double) o;
        return 0.0;
    }
}
