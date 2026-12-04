package net.zaminmc.abaser.core.config;

import java.util.HashMap;
import java.util.Map;

/**
 * Snapshot of every hot-path config value (plan §5.2): written by
 * {@link AspaConfig#load}, read everywhere. No Forge Configuration lookups
 * in tick paths.
 */
public final class ConfigCache {

    // general / update / action bar
    public static boolean debug = false;
    public static boolean updateCheck = true;
    public static boolean hudActionBarEnabled = true;

    // combat (§4.1)
    public static int combatDurationTicks = 140;
    public static String combatMode = "balanced";
    public static String[] combatChatStartPatterns = new String[0];
    public static int combatCorrelationTicks = 10;
    public static boolean combatDiagnostics = false;

    // heal (§4.2)
    public static boolean healAutoEnabled = true;
    public static double healAutoThresholdHearts = 6.0;
    public static int healCooldownTicks = 1200;

    // repair (§4.3)
    public static int repairStepDelayTicks = 4;
    public static int repairCooldownTicks = 40;

    // coord automation (§4.5)
    public static boolean coordEnabled = false;
    public static String coordCommand = "/spawn";
    public static String coordX = "off";
    public static String coordY = "<= 5";
    public static String coordZ = "off";
    public static int coordRearmDelayTicks = 20;
    public static int coordCooldownTicks = 100;
    public static int coordTeleportGuardBlocks = 64;

    // held-item automation (§4.6) — encoded rule strings
    public static String[] heldRules = new String[0];

    // Event guider (§4.10, v2.1.0)
    public static boolean guiderEnabled = true;
    public static boolean guiderAutoDetect = true;
    public static boolean guiderArrow = true;
    public static boolean guiderBeam = true;
    public static boolean guiderLabel = true;
    public static int guiderArrowColor = 0xFFAA00; // gold
    public static int guiderBeamColor = 0xFFAA00;
    public static int guiderArrivedBlocks = 4;

    // HUD pack (§4.7)
    public static boolean hudEnabled = false;

    // projectile trajectory (on by default — it shipped invisible until the
    // 2.1-dev.5 world-render fix, so no user ever opted out deliberately)
    public static boolean projEnabled = true;

    // regions
    public static boolean regionRender = true;
    public static int regionColor = 0x66FFC744;
    public static int regionSpawnColor = 0x66FFAA00;
    public static int regionDeathColor = 0x88FF3B30;

    // targets
    public static boolean autoTargetEnabled = true;
    public static boolean projLiveTracking = true;
    public static boolean projPrefire = true;
    public static boolean projShowInfo = true;

    // player ESP (on by default — see the projectile note)
    public static boolean espEnabled = true;
    public static int espDistance = 64;
    public static boolean espBox3d = true;
    public static boolean espBox2d = false;
    public static boolean espTracers = false;
    public static boolean espThroughWalls = true;
    public static float espLineWidth = 1.5F;
    /** "auto" = health tint, "custom" = espColor. */
    public static String espColorMode = "auto";
    public static int espColor = 0x90FF5555;
    /** "eye" = from the eye position, "bottom" = from the bottom-center of the screen. */
    public static String espTracerOrigin = "eye";
    public static boolean espShowInfo = true;
    public static boolean espShowHealth = true;
    public static boolean espShowHealthBar = true;
    public static boolean espShowDistance = true;
    public static boolean espShowArmor = true;
    public static boolean espShowArmorIcons = false;
    public static boolean espShowHeld = true;

    /** Per-module cache: enabled / anchor x / y / scale. */
    public static final class HudModuleCache {
        public boolean enabled = true;
        public int x;
        public int y;
        public double scale = 1.0;
    }

    private static final Map<String, HudModuleCache> modules = new HashMap<String, HudModuleCache>();

    public static HudModuleCache module(String name) {
        HudModuleCache c = modules.get(name);
        if (c == null) {
            c = new HudModuleCache();
            modules.put(name, c);
        }
        return c;
    }

    private ConfigCache() {
    }
}
