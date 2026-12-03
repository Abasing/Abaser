package net.zaminmc.abaser.targets;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.persist.JsonStore;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The persistent Target list (config/abaser_targets.json): players the user
 * tracks and places a bounty on. Case-insensitive matching, original case
 * preserved.
 *
 * Bounty bookkeeping is keyed per server: adding a target submits
 * "/bounty <name> 1" exactly once per server (the amount is fixed at one —
 * this class does not even store one), and the record survives restarts so
 * a reconnect cannot double-place. The server stays authoritative: a sent
 * command is a submission, not a confirmed bounty.
 */
public final class TargetManager {

    public static final int SCHEMA_VERSION = 1;
    /** The bounty command's amount is fixed; this class never sends another. */
    public static final int BOUNTY_AMOUNT = 1;

    private final File file;
    /** Names as entered (original case), insertion-ordered. */
    private final List<String> targets = new ArrayList<String>();
    /** "<server>|<lowercase name>" -> bounty already submitted. */
    private final List<String> bountySent = new ArrayList<String>();

    public TargetManager(File configDir) {
        this.file = new File(configDir, "abaser_targets.json");
        load();
    }

    // ------------------------------------------------------------------ list ops

    /** Adds a target (case-insensitive, original case kept). */
    public boolean add(String name) {
        String normalized = normalize(name);
        if (normalized.isEmpty() || normalized.length() > 16) return false;
        if (contains(name)) return false;
        targets.add(name.trim());
        save();
        return true;
    }

    public boolean remove(String name) {
        String normalized = normalize(name);
        for (int i = 0; i < targets.size(); i++) {
            if (normalize(targets.get(i)).equals(normalized)) {
                targets.remove(i);
                save();
                return true;
            }
        }
        return false;
    }

    public boolean contains(String name) {
        String normalized = normalize(name);
        for (String t : targets) {
            if (normalize(t).equals(normalized)) return true;
        }
        return false;
    }

    public List<String> all() {
        return new ArrayList<String>(targets);
    }

    public void clear() {
        if (targets.isEmpty()) return;
        targets.clear();
        save();
    }

    public int size() {
        return targets.size();
    }

    // ------------------------------------------------------------------ bounty bookkeeping

    /** The one bounty command: exactly "/bounty <name> 1", amount immutable,
     *  name as entered (the server matches names case-insensitively). */
    public static String bountyCommand(String name) {
        return "/bounty " + (name == null ? "" : name.trim()) + " " + BOUNTY_AMOUNT;
    }

    /** True when a bounty for this name was already submitted on this server. */
    public boolean bountySubmitted(String server, String name) {
        return bountySent.contains(bountyKey(server, name));
    }

    /** Records a bounty submission (dedup guard for the automation). */
    public void markBountySubmitted(String server, String name) {
        String key = bountyKey(server, name);
        if (bountySent.contains(key)) return;
        bountySent.add(key);
        save();
    }

    private static String bountyKey(String server, String name) {
        return (server == null ? "" : server) + "|" + normalize(name);
    }

    private static String normalize(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ persistence

    public void load() {
        targets.clear();
        bountySent.clear();
        if (!file.isFile()) return;
        try {
            Object root = JsonStore.parseFile(file);
            if (!(root instanceof Map)) return;
            Map<?, ?> map = (Map<?, ?>) root;
            Object list = map.get("targets");
            if (list instanceof List) {
                for (Object o : (List<?>) list) {
                    if (o instanceof String && !((String) o).isEmpty()) {
                        targets.add((String) o);
                    }
                }
            }
            Object sent = map.get("bountySent");
            if (sent instanceof List) {
                for (Object o : (List<?>) sent) {
                    if (o instanceof String) {
                        bountySent.add((String) o);
                    }
                }
            }
            AspDebugger.log("TARGETS: loaded " + targets.size() + " target(s)");
        } catch (Exception ex) {
            AspDebugger.log("TARGETS: broken store, starting empty (" + ex + ")");
        }
    }

    public void save() {
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("version", SCHEMA_VERSION);
        root.put("targets", new ArrayList<Object>(targets));
        root.put("bountySent", new ArrayList<Object>(bountySent));
        try {
            writeFile(JsonStore.write(root));
        } catch (IOException ex) {
            AspDebugger.log("TARGETS: save failed (" + ex + ")");
        }
    }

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
}
