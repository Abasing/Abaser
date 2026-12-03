package net.zaminmc.abaser.moggers;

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
 * The Moggers list (config/abaser_moggers.json): players whose confirmed
 * kills (by the local player) trigger a configurable chat announcement.
 * Case-insensitive matching, original case preserved, template stored
 * verbatim with the &lt;player&gt; placeholder.
 */
public final class MoggerManager {

    public static final int SCHEMA_VERSION = 1;
    /** The default announcement reproduces the original kill confirmation. */
    public static final String DEFAULT_TEMPLATE = "I just killed <player>";
    public static final String PLACEHOLDER = "<player>";

    private final File file;
    private final List<String> moggers = new ArrayList<String>();
    private String template = DEFAULT_TEMPLATE;
    /** Ticks between two announcements (anti-flood). */
    private int cooldownTicks = 200;

    public MoggerManager(File configDir) {
        this.file = new File(configDir, "abaser_moggers.json");
        load();
    }

    // ------------------------------------------------------------------ list ops

    public boolean add(String name) {
        String normalized = normalize(name);
        if (normalized.isEmpty() || normalized.length() > 16) return false;
        if (contains(name)) return false;
        moggers.add(name.trim());
        save();
        return true;
    }

    public boolean remove(String name) {
        String normalized = normalize(name);
        for (int i = 0; i < moggers.size(); i++) {
            if (normalize(moggers.get(i)).equals(normalized)) {
                moggers.remove(i);
                save();
                return true;
            }
        }
        return false;
    }

    public boolean contains(String name) {
        String normalized = normalize(name);
        for (String m : moggers) {
            if (normalize(m).equals(normalized)) return true;
        }
        return false;
    }

    public List<String> all() {
        return new ArrayList<String>(moggers);
    }

    public void clear() {
        if (moggers.isEmpty()) return;
        moggers.clear();
        save();
    }

    public int size() {
        return moggers.size();
    }

    // ------------------------------------------------------------------ announcement decisions

    /** The configured template with the victim substituted in. */
    public String announceText(String victim) {
        String t = template == null || template.isEmpty() ? DEFAULT_TEMPLATE : template;
        return t.replace(PLACEHOLDER, victim);
    }

    public String template() {
        return template;
    }

    /** Sets the template; empty resets to the default. */
    public void setTemplate(String value) {
        this.template = value == null || value.trim().isEmpty() ? DEFAULT_TEMPLATE : value;
        save();
    }

    public int cooldownTicks() {
        return cooldownTicks;
    }

    public void setCooldownTicks(int ticks) {
        this.cooldownTicks = Math.max(0, ticks);
        save();
    }

    private static String normalize(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ persistence

    public void load() {
        moggers.clear();
        template = DEFAULT_TEMPLATE;
        cooldownTicks = 200;
        if (!file.isFile()) return;
        try {
            Object root = JsonStore.parseFile(file);
            if (!(root instanceof Map)) return;
            Map<?, ?> map = (Map<?, ?>) root;
            Object list = map.get("moggers");
            if (list instanceof List) {
                for (Object o : (List<?>) list) {
                    if (o instanceof String && !((String) o).isEmpty()) {
                        moggers.add((String) o);
                    }
                }
            }
            Object t = map.get("template");
            if (t instanceof String && !((String) t).isEmpty()) {
                template = (String) t;
            }
            Object cd = map.get("cooldownTicks");
            if (cd instanceof Integer) {
                cooldownTicks = Math.max(0, (Integer) cd);
            }
            AspDebugger.log("MOGGERS: loaded " + moggers.size() + " name(s)");
        } catch (Exception ex) {
            AspDebugger.log("MOGGERS: broken store, starting empty (" + ex + ")");
        }
    }

    public void save() {
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("version", SCHEMA_VERSION);
        root.put("moggers", new ArrayList<Object>(moggers));
        root.put("template", template);
        root.put("cooldownTicks", cooldownTicks);
        try {
            writeFile(JsonStore.write(root));
        } catch (IOException ex) {
            AspDebugger.log("MOGGERS: save failed (" + ex + ")");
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
