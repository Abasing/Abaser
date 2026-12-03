package net.zaminmc.abaser.core.persist;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.features.macros.Macro;
import net.zaminmc.abaser.features.macros.MacroStep;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * macros.json persistence (plan §4.4, fixes A2): load at init, autosave on
 * every mutation. A corrupt file is moved to <name>.broken and the store
 * starts empty (loud log, never a crash).
 */
public final class MacroStore {

    private final File file;
    private final List<Macro> macros = new ArrayList<Macro>();

    public MacroStore(File configDir) {
        this.file = new File(configDir, "aspa_macros.json");
    }

    public File file() {
        return file;
    }

    public void load() {
        macros.clear();
        if (!file.exists()) {
            AspDebugger.log("MACRO STORE: no file yet — starting empty (" + file.getName() + ")");
            return;
        }
        try {
            Object root = JsonStore.parseFile(file);
            if (!(root instanceof Map)) {
                throw new IllegalArgumentException("root is not an object");
            }
            Object list = ((Map<?, ?>) root).get("macros");
            if (!(list instanceof List)) {
                throw new IllegalArgumentException("missing 'macros' array");
            }
            for (Object o : (List<?>) list) {
                if (!(o instanceof Map)) {
                    continue;
                }
                Map<?, ?> m = (Map<?, ?>) o;
                String name = str(m.get("name"), "");
                int key = intOr(m.get("key"), 0);
                int priority = intOr(m.get("priority"), 0);
                boolean enabled = intOr(m.get("enabled"), 1) != 0;
                Macro macro = new Macro(name, key, priority);
                macro.enabled = enabled;
                Object steps = m.get("steps");
                if (steps instanceof List) {
                    for (Object so : (List<?>) steps) {
                        if (!(so instanceof Map)) {
                            continue;
                        }
                        Map<?, ?> sm = (Map<?, ?>) so;
                        macro.addStep(intOr(sm.get("delay"), 0), str(sm.get("command"), ""));
                    }
                }
                if (!name.isEmpty()) {
                    macros.add(macro);
                }
            }
            AspDebugger.log("MACRO STORE: loaded " + macros.size() + " macro(s) from " + file.getName());
        } catch (Exception ex) {
            File broken = new File(file.getParentFile(), file.getName() + ".broken");
            boolean moved = file.renameTo(broken);
            AspDebugger.log("MACRO STORE: CORRUPT file (" + ex.getMessage() + "); moved=" + moved
                    + " -> " + broken.getName() + " — starting empty ( loudly, by design §4.4)");
        }
    }

    public void save() {
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        List<Object> list = new ArrayList<Object>();
        for (Macro m : macros) {
            Map<String, Object> e = new LinkedHashMap<String, Object>();
            e.put("name", m.name);
            e.put("key", m.key);
            e.put("priority", m.priority);
            e.put("enabled", m.enabled ? 1 : 0);
            List<Object> steps = new ArrayList<Object>();
            for (MacroStep s : m.steps) {
                Map<String, Object> sm = new LinkedHashMap<String, Object>();
                sm.put("delay", s.delayBeforeTicks);
                sm.put("command", s.command);
                steps.add(sm);
            }
            e.put("steps", steps);
            list.add(e);
        }
        root.put("macros", list);
        try {
            java.nio.file.Files.write(file.toPath(),
                    JsonStore.write(root).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException ex) {
            AspDebugger.log("MACRO STORE: could not save: " + ex);
        }
    }

    public List<Macro> macros() {
        return macros;
    }

    /** All macro names (tab completion / listing). */
    public List<String> macroNames() {
        List<String> out = new ArrayList<String>();
        for (Macro m : macros) {
            out.add(m.name);
        }
        return out;
    }

    public Macro byName(String name) {
        for (Macro m : macros) {
            if (m.name.equalsIgnoreCase(name)) {
                return m;
            }
        }
        return null;
    }

    private static String str(Object o, String def) {
        return o instanceof String ? (String) o : def;
    }

    private static int intOr(Object o, int def) {
        if (o instanceof Number) {
            return ((Number) o).intValue();
        }
        return def;
    }
}
