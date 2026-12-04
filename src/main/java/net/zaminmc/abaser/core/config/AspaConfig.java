package net.zaminmc.abaser.core.config;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import java.io.File;

/**
 * ASPA configuration (plan §5.2) — one Forge Configuration file
 * (config/abaser.cfg via the FML mod config directory — fixes B3),
 * comment-rich, with silent migration of the v1 legacy keys.
 *
 * load() reads everything into {@link ConfigCache} (zero config lookups
 * per tick). setOverride() powers /abaser config set; reload() re-reads.
 */
public final class AspaConfig {

    /** v1 -> v2 legacy key migration (plan §5.2). */
    private static final String[][] LEGACY_MAP = {
            {"healCooldownTicks", "heal", "cooldownTicks", "int"},
            {"repairCooldownTicks", "repair", "cooldownTicks", "int"},
            {"combatDurationTicks", "combat", "durationTicks", "int"},
            {"autoHealThreshold", "heal", "autoThresholdHearts", "hearts"},
    };

    private static File configFile(File configDir) {
        return new File(configDir, "aspa.cfg");
    }

    private AspaConfig() {
    }

    public static void load(File configDir) {
        Configuration config = new Configuration(configFile(configDir));
        config.load();
        migrateLegacy(config);

        // -------- general / update / action bar (§5.2)
        ConfigCache.debug = config.getBoolean("debug", "general", false,
                "Debug logging with the [Abaser] prefix. Also toggleable in-game: /abaser debug on|off");
        ConfigCache.updateCheck = config.getBoolean("check", "update", true,
                "Check GitHub Releases for a newer ASPA version once per session (plan §4.8).");
        ConfigCache.hudActionBarEnabled = config.getBoolean("enabled", "hud.actionBar", true,
                "ASPA combat/heal action bar. Set false to give the server exclusive ownership of the action bar.");

        // -------- combat (§4.1)
        ConfigCache.combatDurationTicks = config.getInt("durationTicks", "combat", 140, 0, Integer.MAX_VALUE,
                "Combat timer duration in ticks (20 ticks = 1 s). Twerion Combatlog is 7 s = 140 ticks.");
        ConfigCache.combatMode = config.getString("mode", "combat", "balanced",
                "Combat estimate sensitivity: strict (only high-confidence evidence enters combat),\n"
                        + "balanced (recommended; medium evidence also enters),\n"
                        + "aggressive (even weak evidence enters — false-positive prone).");
        ConfigCache.combatChatStartPatterns = config.getStringList("chatStartPatterns", "combat", new String[0],
                "Optional regex list matched against normalized chat lines as an AUTHORITATIVE combat-start\n"
                        + "(e.g. [\"you are now in combat\"]). Add Twerion's real line here once captured with /abaser debug.");
        ConfigCache.combatCorrelationTicks = config.getInt("correlationTicks", "combat", 10, 1, 100,
                "Window (ticks) in which attempt signals are correlated into one evidence record.");
        ConfigCache.combatDiagnostics = config.getBoolean("diagnostics", "combat", false,
                "Also append combat calibration samples to aspa-diagnostics.json (log-only otherwise).");

        // -------- heal (§4.2, fixes A7)
        ConfigCache.healAutoEnabled = config.getBoolean("autoEnabled", "heal", true,
                "Auto-trigger /heal when health is at or below the threshold.");
        ConfigCache.healAutoThresholdHearts = config.get("heal", "autoThresholdHearts", 6.0,
                "Auto-heal threshold in hearts. 6.0 = trigger at or below 6 hearts (12 HP).", 0.5, 20.0)
                .getDouble(6.0);
        ConfigCache.healCooldownTicks = config.getInt("cooldownTicks", "heal", 1200, 0, Integer.MAX_VALUE,
                "Heal cooldown in ticks (60 s = 1200; the usual server limit).");

        // -------- repair (§4.3)
        ConfigCache.repairStepDelayTicks = config.getInt("stepDelayTicks", "repair", 4, 0, 100,
                "Delay between repair macro steps in ticks (4 = 0.2 s).");
        ConfigCache.repairCooldownTicks = config.getInt("cooldownTicks", "repair", 40, 0, Integer.MAX_VALUE,
                "Cooldown after a finished repair run before R is accepted again.");

        // -------- coord automation (§4.5)
        ConfigCache.coordEnabled = config.getBoolean("enabled", "coord", false,
                "Coordinate automation. Configure with /abaser coords ...");
        ConfigCache.coordCommand = config.getString("command", "coord", "/spawn",
                "Command sent when the position condition becomes true (false->true edge only).");
        ConfigCache.coordX = config.getString("x", "coord", "off", "X axis condition: off | exact <v> | <= <v> | >= <v> | range <a> <b>");
        ConfigCache.coordY = config.getString("y", "coord", "<= 5",
                "Y axis condition (classic void-guard: fire /spawn below Y=5).");
        ConfigCache.coordZ = config.getString("z", "coord", "off", "Z axis condition.");
        ConfigCache.coordRearmDelayTicks = config.getInt("rearmDelayTicks", "coord", 20, 0, 200,
                "After the condition goes false it must stay false this long before re-arming (anti-jitter).");
        ConfigCache.coordCooldownTicks = config.getInt("cooldownTicks", "coord", 100, 0, 1000,
                "Extra minimum interval between two triggers.");
        ConfigCache.coordTeleportGuardBlocks = config.getInt("teleportGuardBlocks", "coord", 64, 8, 1024,
                "A single-tick position jump larger than this disarms (teleports never fire the command).");

        // -------- held-item automation (§4.6)
        ConfigCache.heldRules = config.getStringList("rules", "held", new String[0],
                "Ordered rules encoded as name|item[:meta]|[display]|mode|cooldown|command\n"
                        + "Managed by /abaser held ... — hand editing is possible but not recommended.");

        // -------- event guider (§4.10, v2.1.0)
        ConfigCache.guiderEnabled = config.getBoolean("enabled", "guider", true,
                "Event Guider: waypoint navigation with a HUD arrow, distance label and a world beam.\n"
                        + "Waypoints are set automatically from event announcements in chat (e.g.\n"
                        + "\"Event started on island stonehenge at 108.5/97/2.5 Event ends in 10m\").");
        ConfigCache.guiderAutoDetect = config.getBoolean("autoDetect", "guider", true,
                "Parse event announcements from chat and set/refresh/clear waypoints automatically.");
        ConfigCache.guiderArrow = config.getBoolean("arrow", "guider", true,
                "HUD arrow orbiting the crosshair pointing toward the active waypoint.");
        ConfigCache.guiderBeam = config.getBoolean("beam", "guider", true,
                "Translucent vertical beam at the waypoint location (visible through terrain).");
        ConfigCache.guiderLabel = config.getBoolean("label", "guider", true,
                "Info line under the crosshair: waypoint name, distance and remaining time.");
        ConfigCache.guiderArrowColor = parseColor(config.getString("arrowColor", "guider", "#FFAA00",
                "HUD arrow color, #RRGGBB hex (default gold #FFAA00)."), 0xFFAA00);
        ConfigCache.guiderBeamColor = parseColor(config.getString("beamColor", "guider", "#FFAA00",
                "World beam color, #RRGGBB hex (default gold #FFAA00)."), 0xFFAA00);
        ConfigCache.guiderArrivedBlocks = config.getInt("arrivedBlocks", "guider", 4, 1, 64,
                "Distance (blocks) at or below which the label shows '(arrived)' instead of the arrow.");

        // -------- projectile trajectory
        ConfigCache.projEnabled = config.getBoolean("enabled", "projectile", true,
                "Projectile trajectory prediction: live projectiles in flight and the local bow draw.");
        ConfigCache.projLiveTracking = config.getBoolean("liveTracking", "projectile", true,
                "Track projectiles that are already flying (yours and other players', while the client sees them).");
        ConfigCache.projPrefire = config.getBoolean("prefire", "projectile", true,
                "Predict the arrow you are charging (draw strength -> launch velocity).");
        ConfigCache.projShowInfo = config.getBoolean("info", "projectile", true,
                "Flight time + distance label at the predicted impact.");

        // -------- regions
        ConfigCache.regionRender = config.getBoolean("render", "regions", true,
                "Region wireframes + waypoint beams for the current server.");
        ConfigCache.regionColor = net.zaminmc.abaser.util.Colors.parseArgb(
                config.getString("color", "regions", "0x66FFC744",
                        "Wireframe color for normal regions (ARGB hex)."), 0x66FFC744);
        ConfigCache.regionSpawnColor = net.zaminmc.abaser.util.Colors.parseArgb(
                config.getString("spawnColor", "regions", "0x66FFAA00",
                        "Wireframe color for the spawn exclusion region."), 0x66FFAA00);
        ConfigCache.regionDeathColor = net.zaminmc.abaser.util.Colors.parseArgb(
                config.getString("deathColor", "regions", "0x88FF3B30",
                        "Beam color for the Last Death waypoint (red by default)."), 0x88FF3B30);

        // -------- targets
        ConfigCache.autoTargetEnabled = config.getBoolean("autoBounty", "targets", true,
                "Three consecutive deaths by the same killer add them as a target and queue the bounty.");

        // -------- player ESP
        ConfigCache.espEnabled = config.getBoolean("enabled", "esp", true,
                "Player ESP: 3D boxes, 2D outline, tracers and screen-space info for tracked players.");
        ConfigCache.espDistance = config.getInt("distance", "esp", 64, 4, 512,
                "Maximum ESP distance in blocks (the client only tracks players the server sends).");
        ConfigCache.espBox3d = config.getBoolean("box3d", "esp", true, "Interpolated 3D bounding box.");
        ConfigCache.espBox2d = config.getBoolean("box2d", "esp", false, "Projected 2D rectangle outline.");
        ConfigCache.espTracers = config.getBoolean("tracers", "esp", false, "Lines from your eye position to players.");
        ConfigCache.espThroughWalls = config.getBoolean("throughWalls", "esp", true, "Draw without depth testing.");
        ConfigCache.espLineWidth = (float) config.get("esp", "lineWidth", 1.5,
                "Line width for boxes/tracers.", 0.5, 8.0).getDouble(1.5);
        ConfigCache.espColorMode = config.getString("colorMode", "esp", "auto",
                "auto = color follows the player's health, custom = the fixed esp.color.");
        ConfigCache.espColor = net.zaminmc.abaser.util.Colors.parseArgb(
                config.getString("color", "esp", "0x90FF5555",
                        "Fixed ESP color (custom color mode), ARGB hex like 0x90FF5555."), 0x90FF5555);
        ConfigCache.espTracerOrigin = config.getString("tracerOrigin", "esp", "eye",
                "eye = from your eye position, bottom = from the bottom-center of the screen.");
        ConfigCache.espShowHealthBar = config.getBoolean("infoHealthBar", "esp", true, "Bar under the info line, scaled by health.");
        ConfigCache.espShowArmorIcons = config.getBoolean("infoArmorIcons", "esp", false, "Render the four armor slots as item icons.");
        ConfigCache.espShowInfo = config.getBoolean("info", "esp", true, "Name/health/distance line above players.");
        ConfigCache.espShowHealth = config.getBoolean("infoHealth", "esp", true, "Include health (server-synced value only).");
        ConfigCache.espShowDistance = config.getBoolean("infoDistance", "esp", true, "Include distance.");
        ConfigCache.espShowArmor = config.getBoolean("infoArmor", "esp", true, "Include armor points.");
        ConfigCache.espShowHeld = config.getBoolean("infoHeld", "esp", true, "Include the held item.");

        // -------- one-time feature migration ----------------------------------
        // Until the 2.1-dev.5 render fix, every world-space renderer (ESP
        // boxes, tracers, trajectory, region wireframes) drew through a
        // glBegin/glEnd block that silently dropped the camera translation —
        // nothing ever rendered, so no user opted out of these deliberately.
        // Existing installs carry esp.enabled=false / projectile.enabled=false
        // purely as the shipped default: enable both once, then mark the file
        // so a later opt-out is respected.
        if (!config.getBoolean("featuresV2", "abaser.migration", false,
                "Internal marker — one-time feature defaults migration applied.")) {
            config.get("esp", "enabled", true,
                    "Player ESP: 3D boxes, 2D outline, tracers and screen-space info for tracked players.").set(true);
            ConfigCache.espEnabled = true;
            config.get("projectile", "enabled", true,
                    "Projectile trajectory prediction: live projectiles in flight and the local bow draw.").set(true);
            ConfigCache.projEnabled = true;
            config.get("abaser.migration", "featuresV2", false,
                    "Internal marker — one-time feature defaults migration applied.").set(true);
            AspDebugger.log("CONFIG MIGRATION: esp.enabled + projectile.enabled enabled once (world-render fix)");
        }

        // -------- HUD pack (§4.7)
        ConfigCache.hudEnabled = config.getBoolean("enabled", "hud", false,
                "HUD pack (keystrokes, CPS, FPS, ping, potions, armor). Edit the layout with /abaser hud edit.");
        readModule(config, "hud.keystrokes", true, 5, 5, 1.0);
        readModule(config, "hud.cps", true, 5, 55, 1.0);
        readModule(config, "hud.fps", true, 5, 80, 1.0);
        readModule(config, "hud.ping", true, 5, 90, 1.0);
        readModule(config, "hud.potions", true, 5, 105, 1.0);
        readModule(config, "hud.armor", true, 5, 130, 1.0);
        readModule(config, "hud.combat", true, 5, 155, 1.0);
        readModule(config, "hud.heal", true, 5, 175, 1.0);
        readModule(config, "hud.notifications", true, 5, 195, 1.0);

        if (config.hasChanged()) {
            config.save();
        }
        AspDebugger.log("CONFIG loaded: " + configFile(configDir).getAbsolutePath());
    }

    private static void readModule(Configuration config, String category, boolean defEnabled, int defX, int defY, double defScale) {
        String key = category.substring(category.indexOf('.') + 1); // keystrokes, cps, ...
        ConfigCache.HudModuleCache c = ConfigCache.module(key);
        c.enabled = config.getBoolean("enabled", category, defEnabled, key + " module.");
        c.x = config.getInt("x", category, defX, -2000, 2000, key + " anchor X.");
        c.y = config.getInt("y", category, defY, -2000, 2000, key + " anchor Y.");
        c.scale = config.get(category, "scale", defScale, key + " scale.", 0.5, 3.0).getDouble(defScale);
    }

    /** v1 users: map legacy general-category keys into the v2 schema, then drop them. */
    private static void migrateLegacy(Configuration config) {
        if (!config.hasCategory("general")) {
            return;
        }
        boolean changed = false;
        for (String[] entry : LEGACY_MAP) {
            String legacyKey = entry[0];
            String newCat = entry[1];
            String newKey = entry[2];
            String kind = entry[3];

            if (!config.getCategory("general").containsKey(legacyKey)) {
                continue;
            }
            Property legacy = config.getCategory("general").get(legacyKey);
            if ("int".equals(kind)) {
                int value = legacy.getInt(0);
                if (!config.hasCategory(newCat) || !config.getCategory(newCat).containsKey(newKey)) {
                    config.get(newCat, newKey, value).set(value);
                    AspDebugger.log("CONFIG MIGRATION: " + legacyKey + "=" + value + " -> " + newCat + "." + newKey);
                }
            } else if ("hearts".equals(kind)) {
                int value = legacy.getInt(6);
                if (!config.hasCategory(newCat) || !config.getCategory(newCat).containsKey(newKey)) {
                    config.get(newCat, newKey, (double) value).set((double) value);
                    AspDebugger.log("CONFIG MIGRATION: " + legacyKey + "=" + value + " hearts -> " + newCat + "." + newKey);
                }
            }
            config.getCategory("general").remove(legacyKey);
            changed = true;
        }
        if (changed && config.getCategory("general").isEmpty()) {
            config.removeCategory(config.getCategory("general"));
        }
    }

    /**
     * /abaser config set <category.key> <value> — writes the typed value into the
     * file, saves, then re-reads everything (single write path, no drift).
     * Category may itself contain dots (hud.actionBar.enabled).
     */
    public static String setOverride(File configDir, String path, String value) {
        int dot = path.lastIndexOf('.');
        if (dot <= 0) {
            return "Unknown key '" + path + "'. Try /abaser help";
        }
        String category = path.substring(0, dot);
        String key = path.substring(dot + 1);

        Configuration config = new Configuration(configFile(configDir));
        config.load();
        Property.Type type;
        Property prop;
        if (config.hasCategory(category) && config.getCategory(category).containsKey(key)) {
            prop = config.getCategory(category).get(key);
            type = prop.getType();
        } else {
            return "Unknown key '" + path + "'. Try /abaser help";
        }

        try {
            switch (type) {
                case BOOLEAN:
                    prop.set(parseBool(value));
                    break;
                case INTEGER:
                    prop.set(Integer.parseInt(value.trim()));
                    break;
                case DOUBLE:
                    prop.set(Double.parseDouble(value.trim()));
                    break;
                default:
                    prop.set(value);
            }
        } catch (RuntimeException ex) {
            return "Invalid value '" + value + "' for " + type + " key '" + path + "'";
        }
        config.save();
        load(configDir); // re-read + re-cache
        return null; // success
    }

    private static boolean parseBool(String v) {
        String t = v.trim().toLowerCase();
        if ("true".equals(t) || "on".equals(t) || "1".equals(t)) {
            return true;
        }
        if ("false".equals(t) || "off".equals(t) || "0".equals(t)) {
            return false;
        }
        throw new IllegalArgumentException("not a boolean");
    }

    /** "#RRGGBB" -> 0xRRGGBB with fallback (guider colors). */
    static int parseColor(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        String t = value.trim();
        if (t.startsWith("#")) {
            t = t.substring(1);
        }
        if (t.length() == 6) {
            try {
                return Integer.parseInt(t, 16);
            } catch (NumberFormatException ignored) {
                // fall through to fallback
            }
        }
        return fallback;
    }

    /** /abaser held ... persistence: rewrite held.rules (single write path). */
    public static void setHeldRules(File configDir, String[] rules) {
        Configuration config = new Configuration(configFile(configDir));
        config.load();
        Property p = config.get("held", "rules", new String[0],
                "Ordered rules encoded as name|item[:meta]|[display]|mode|cooldown|command");
        p.set(rules);
        config.save();
        load(configDir); // re-read + re-cache (ConfigCache.heldRules)
    }
}
