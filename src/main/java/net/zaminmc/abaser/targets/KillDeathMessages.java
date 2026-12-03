package net.zaminmc.abaser.targets;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The two SKYPVP kill/death chat formats, parsed as pure functions.
 *
 *   "SKYPVP » You have killed <player>."  — the local player's kill (moggers)
 *   "SKYPVP » You were killed by <player>." — the local player's death (auto targets)
 *
 * Works on the unformatted text (color codes are stripped before parsing).
 * A line that only mentions the words in another sentence must not match:
 * both patterns are anchored to the full "SKYPVP » You ..." shape.
 */
public final class KillDeathMessages {

    /** The server prefix, normalized (lowercase, whitespace collapsed). */
    public static final String PREFIX = "skypvp » you ";

    private static final Pattern KILLED_BY =
            Pattern.compile("^skypvp » you were killed by ([a-z0-9_]{1,16})\\.?$");
    private static final Pattern YOU_KILLED =
            Pattern.compile("^skypvp » you have killed ([a-z0-9_]{1,16})\\.?$");

    private KillDeathMessages() {
    }

    /**
     * Extracts the killer from "You were killed by <name>." — or null when
     * the line is not a death-by-player message (environmental deaths must
     * never be attributed).
     */
    public static String parseKiller(String normalizedLine) {
        return name(KILLED_BY, normalizedLine);
    }

    /**
     * Extracts the victim from "You have killed <name>." — or null.
     */
    public static String parseVictim(String normalizedLine) {
        return name(YOU_KILLED, normalizedLine);
    }

    private static String name(Pattern pattern, String line) {
        if (line == null || line.isEmpty()) return null;
        Matcher m = pattern.matcher(line.trim().toLowerCase(Locale.ROOT));
        if (!m.matches()) return null;
        return m.group(1);
    }
}
