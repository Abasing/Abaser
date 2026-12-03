package net.zaminmc.abaser.util;

/**
 * ARGB hex parsing. Integer.decode cannot read the colors this mod
 * ships: 0x88FF3B30 and friends exceed Integer.MAX_VALUE once the alpha
 * byte is 0x80 or more, and decode throws instead of wrapping.
 */
public final class Colors {

    private Colors() {
    }

    /**
     * Parses "RRGGBB", "AARRGGBB", "0xAARRGGBB" or "#AARRGGBB" into an
     * int; returns {@code fallback} for anything unparsable.
     */
    public static int parseArgb(String value, int fallback) {
        String s = value == null ? "" : value.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        } else if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        if (s.isEmpty() || s.length() > 8) {
            return fallback;
        }
        try {
            return (int) Long.parseLong(s, 16);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    /** Formats an int back into a 0x-prefixed 32-bit ARGB string. */
    public static String formatArgb(int argb) {
        return String.format("0x%08X", argb);
    }
}
