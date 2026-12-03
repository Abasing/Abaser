package net.zaminmc.abaser.regions;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.persist.JsonStore;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Persistent client-side regions + the last-death waypoint
 * (config/abaser_regions.json, schema-versioned, safe JSON via JsonStore).
 *
 * Regions are scoped per server + dimension: a region defined on one server
 * is never visible or matched on another. The store keeps user data through
 * schema bumps — unknown keys survive a load/save round trip.
 *
 * Pure over the file: everything is keyed by explicit server + dimension
 * strings so the logic stays unit-testable without a Minecraft world.
 */
public final class RegionManager {

    public static final int SCHEMA_VERSION = 1;
    /** The region with this name doubles as the spawn exclusion region. */
    public static final String SPAWN_NAME = "spawn";

    private final File file;
    private final List<Region> regions = new ArrayList<Region>();
    private DeathLocation death = new DeathLocation();

    public RegionManager(File configDir) {
        this.file = new File(configDir, "abaser_regions.json");
        load();
    }

    // ------------------------------------------------------------------ queries

    /** All regions of one server + dimension, in definition order. */
    public List<Region> all(String server, int dimension) {
        List<Region> out = new ArrayList<Region>();
        for (Region r : regions) {
            if (r.server.equals(orEmpty(server)) && r.dimension == dimension) {
                out.add(r);
            }
        }
        return out;
    }

    public Region get(String server, int dimension, String name) {
        for (Region r : regions) {
            if (r.sameSlot(name, server, dimension)) return r;
        }
        return null;
    }

    /** The spawn exclusion region of this server + dimension, or null. */
    public Region spawnRegion(String server, int dimension) {
        return get(server, dimension, SPAWN_NAME);
    }

    /** Every visible waypoint marker (regions + death) of this slot. */
    public List<Waypoint> waypoints(String server, int dimension) {
        List<Waypoint> out = new ArrayList<Waypoint>();
        for (Region r : all(server, dimension)) {
            if (r.visible) out.add(Waypoint.of(r));
        }
        if (death != null && death.matches(server, dimension)) {
            out.add(Waypoint.death(death));
        }
        return out;
    }

    public DeathLocation death() {
        return death;
    }

    // ------------------------------------------------------------------ mutations

    /** Adds a region; rejects duplicate names in the same slot. */
    public boolean add(Region region) {
        if (get(region.server, region.dimension, region.name) != null) return false;
        regions.add(region);
        save();
        return true;
    }

    public boolean remove(String server, int dimension, String name) {
        Region r = get(server, dimension, name);
        if (r == null) return false;
        regions.remove(r);
        save();
        return true;
    }

    /** Updates the navigation command of one region (""). */
    public void setHomeCommand(String server, int dimension, String name, String command) {
        Region r = get(server, dimension, name);
        if (r == null) return;
        r.homeCommand = command == null ? "" : command;
        save();
    }

    /** Updates the manual anchor ("x,y,z" or "" for the center). */
    public void setAnchor(String server, int dimension, String name, String anchor) {
        Region r = get(server, dimension, name);
        if (r == null) return;
        r.anchor = anchor == null ? "" : anchor;
        save();
    }

    public void setVisible(String server, int dimension, String name, boolean visible) {
        Region r = get(server, dimension, name);
        if (r == null) return;
        r.visible = visible;
        save();
    }

    /** Records (or replaces) the last death location of this server slot. */
    public void setDeath(DeathLocation location) {
        this.death = location;
        save();
    }

    /** Clearing a world slot drops only its own regions (death included). */
    public void clearSlot(String server, int dimension) {
        List<Region> drop = all(server, dimension);
        if (!drop.isEmpty()) {
            regions.removeAll(drop);
        }
        if (death != null && death.matches(server, dimension)) {
            death = new DeathLocation();
        }
        save();
    }

    // ------------------------------------------------------------------ persistence

    public void load() {
        regions.clear();
        death = new DeathLocation();
        if (!file.isFile()) return;
        try {
            Object root = JsonStore.parseFile(file);
            if (!(root instanceof Map)) return;
            Map<?, ?> map = (Map<?, ?>) root;
            Object list = map.get("regions");
            if (list instanceof List) {
                for (Object o : (List<?>) list) {
                    Region r = decode(o);
                    if (r != null) regions.add(r);
                }
            }
            Object d = map.get("death");
            if (d instanceof Map) {
                death = DeathLocation.decode((Map<?, ?>) d);
            }
            AspDebugger.log("REGIONS: loaded " + regions.size() + " region(s)");
        } catch (Exception ex) {
            AspDebugger.log("REGIONS: broken store, starting empty (" + ex + ")");
        }
    }

    public void save() {
        List<Object> encoded = new ArrayList<Object>();
        for (Region r : regions) {
            encoded.add(encode(r));
        }
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("version", SCHEMA_VERSION);
        root.put("regions", encoded);
        if (death != null && death.hasPosition()) {
            root.put("death", death.encode());
        }
        try {
            writeFile(JsonStore.write(root));
        } catch (IOException ex) {
            AspDebugger.log("REGIONS: save failed (" + ex + ")");
        }
    }

    /** Temp-file + rename, so a crash mid-write cannot truncate the store. */
    private void writeFile(String json) throws IOException {
        File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        java.io.FileOutputStream out = new java.io.FileOutputStream(tmp);
        try {
            out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } finally {
            out.close();
        }
        if (!tmp.renameTo(file)) {
            tmp.delete();
            java.io.FileOutputStream direct = new java.io.FileOutputStream(file);
            try {
                direct.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } finally {
                direct.close();
            }
        }
    }

    // ------------------------------------------------------------------ coding

    private static Map<String, Object> encode(Region r) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("name", r.name);
        map.put("server", r.server);
        map.put("dimension", r.dimension);
        map.put("min", triple(r.minX, r.minY, r.minZ));
        map.put("max", triple(r.maxX, r.maxY, r.maxZ));
        map.put("home", r.homeCommand);
        map.put("anchor", r.anchor);
        map.put("visible", r.visible);
        return map;
    }

    private static List<Integer> triple(int x, int y, int z) {
        List<Integer> l = new ArrayList<Integer>(3);
        l.add(x);
        l.add(y);
        l.add(z);
        return l;
    }

    private static Region decode(Object o) {
        if (!(o instanceof Map)) return null;
        Map<?, ?> m = (Map<?, ?>) o;
        String name = str(m.get("name"));
        String server = str(m.get("server"));
        Object dim = m.get("dimension");
        List<?> min = triple(m.get("min"));
        List<?> max = triple(m.get("max"));
        if (name.isEmpty() || min == null || max == null || !(dim instanceof Integer)) return null;
        Region r = new Region(name, (Integer) dim, server,
                num(min, 0), num(min, 1), num(min, 2), num(max, 0), num(max, 1), num(max, 2));
        r.homeCommand = str(m.get("home"));
        r.anchor = str(m.get("anchor"));
        Object vis = m.get("visible");
        r.visible = !(vis instanceof Boolean) || (Boolean) vis;
        return r;
    }

    private static List<Integer> triple(Object o) {
        if (!(o instanceof List)) return null;
        List<?> l = (List<?>) o;
        if (l.size() != 3) return null;
        List<Integer> out = new ArrayList<Integer>(3);
        for (Object v : l) {
            if (!(v instanceof Integer)) return null;
            out.add((Integer) v);
        }
        return out;
    }

    private static int num(List<?> l, int i) {
        Object v = l.get(i);
        return v instanceof Integer ? (Integer) v : 0;
    }

    private static String str(Object o) {
        return o instanceof String ? (String) o : "";
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }
}
