package net.zaminmc.abaser.core.debug;

import net.minecraftforge.fml.common.FMLLog;

/**
 * Gated debug logging with the fixed vocabulary from plan §5.3.
 * Default OFF: zero log noise, zero per-tick cost beyond a boolean check.
 */
public final class AspDebugger {

    private static boolean enabled;

    private AspDebugger() {
    }

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void log(String message) {
        if (enabled) {
            FMLLog.info("[Abaser] %s", message);
        }
    }
}
