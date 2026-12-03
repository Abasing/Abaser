package net.zaminmc.abaser.features.automations;

/**
 * One held-item rule (plan §4.6, spec §26) — pure data + matching logic over
 * an ItemView snapshot (main hand only; there is no offhand pre-1.9).
 *
 * Identity: registry name (primary) + meta (-1 = any); display name strictly
 * optional and never the sole identity.
 */
public final class ItemRule {

    public enum Mode { ONCE_ON_SELECT, COOLDOWN }

    public final String name;
    public final String item;        // registry name, e.g. "golden_helmet"
    public final int meta;           // -1 = any
    public final String displayName; // optional, null/empty = ignored
    public final Mode mode;
    public final int cooldownTicks;
    public final String command;
    public boolean enabled = true;

    public ItemRule(String name, String item, int meta, String displayName,
                    Mode mode, int cooldownTicks, String command) {
        this.name = name == null ? "" : name;
        this.item = item == null ? "" : item.toLowerCase();
        this.meta = meta;
        // normalized once: lowercase, underscores -> spaces (matching compares this form)
        this.displayName = displayName == null || displayName.isEmpty()
                ? null : displayName.toLowerCase().replace('_', ' ');
        this.mode = mode == null ? Mode.ONCE_ON_SELECT : mode;
        this.cooldownTicks = Math.max(0, cooldownTicks);
        this.command = command == null ? "" : command;
    }

    /** The main-hand view (no offhand exists on 1.8 — §4.6). */
    public static final class ItemView {
        /** Full registry name, e.g. "minecraft:golden_helmet". */
        public final String registryName;
        /** Path only, e.g. "golden_helmet" (matches "golden_helmet" rules). */
        public final String registryPath;
        public final int meta;
        public final String displayName;

        public ItemView(String registryName, int meta, String displayName) {
            String full = registryName == null ? "" : registryName.toLowerCase();
            this.registryName = full;
            int colon = full.indexOf(':');
            this.registryPath = colon >= 0 ? full.substring(colon + 1) : full;
            this.meta = meta;
            this.displayName = displayName == null ? null : displayName.toLowerCase().replace('_', ' ');
        }

        public static ItemView empty() {
            return new ItemView("", 0, null);
        }
    }

    public boolean matches(ItemView view) {
        if (view == null || view.registryName.isEmpty()) {
            return false; // empty hand never matches
        }
        if (!view.registryName.equals(item) && !view.registryPath.equals(item)) {
            return false; // full "mod:name" or short "name" form (§4.6)
        }
        if (meta != -1 && view.meta != meta) {
            return false;
        }
        if (displayName != null) {
            String viewName = view.displayName == null ? "" : view.displayName;
            if (!viewName.replace('_', ' ').equals(displayName)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ config encoding (§5.2):
    // "name|item[:meta]|[display]|mode|cooldown|command"

    public String encode() {
        String itemSpec = meta == -1 ? item : item + ":" + meta;
        String display = displayName == null ? "" : displayName;
        String modeStr = mode == Mode.COOLDOWN ? "cooldown" : "once";
        return name + "|" + itemSpec + "|" + display + "|" + modeStr + "|" + cooldownTicks + "|" + command;
    }

    /** @return the rule or null when the encoding is malformed (logged by caller). */
    public static ItemRule decode(String encoded) {
        if (encoded == null) {
            return null;
        }
        String[] f = encoded.split("\\|", -1);
        if (f.length != 6) {
            return null;
        }
        try {
            String name = f[0].trim();
            String itemSpec = f[1].trim().toLowerCase();
            if (name.isEmpty() || itemSpec.isEmpty()) {
                return null;
            }
            int meta = -1;
            String item = itemSpec;
            int colon = itemSpec.indexOf(':');
            if (colon > 0) {
                meta = Integer.parseInt(itemSpec.substring(colon + 1).trim());
                item = itemSpec.substring(0, colon).trim();
            }
            String display = f[2].trim();
            Mode mode = "cooldown".equalsIgnoreCase(f[3].trim()) ? Mode.COOLDOWN : Mode.ONCE_ON_SELECT;
            int cooldown = Integer.parseInt(f[4].trim());
            String command = f[5].trim();
            if (command.isEmpty()) {
                return null;
            }
            return new ItemRule(name, item, meta, display, mode, cooldown, command);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
