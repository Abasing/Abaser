package net.zaminmc.abaser.util;

/**
 * Chat normalization helpers (plan §4.1.10, fixes B5).
 * Normalization is cheap and only runs on chat receipt, never per tick.
 */
public final class TextCleaner {

    private TextCleaner() {
    }

    /** Strips §-formatting codes (and any stray control chars). */
    public static String stripFormatting(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00a7' && i + 1 < s.length()) {
                i++; // skip the code char after §
                continue;
            }
            if (c >= ' ' || c == '\t') {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Lowercase, whitespace collapsed, trimmed — the comparison form. */
    public static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String stripped = stripFormatting(s);
        StringBuilder out = new StringBuilder(stripped.length());
        boolean lastWs = true;
        for (int i = 0; i < stripped.length(); i++) {
            char c = Character.toLowerCase(stripped.charAt(i));
            if (c == ' ' || c == '\t') {
                if (!lastWs) {
                    out.append(' ');
                }
                lastWs = true;
            } else {
                out.append(c);
                lastWs = false;
            }
        }
        return out.toString().trim();
    }

    /** Trailing punctuation removed (end-pattern matching tolerance, §4.1.10). */
    public static String stripTrailingPunctuation(String s) {
        if (s == null) {
            return "";
        }
        int end = s.length();
        while (end > 0) {
            char c = s.charAt(end - 1);
            if (c == '!' || c == '.' || c == '?' || c == ',' || c == ';' || c == ':' || c == '\'') {
                end--;
            } else {
                break;
            }
        }
        return s.substring(0, end);
    }
}
