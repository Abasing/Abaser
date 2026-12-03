package net.zaminmc.abaser.targets;

import net.zaminmc.abaser.util.TextCleaner;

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

    private static final Pattern KILLED_BY =
            Pattern.compile("^skypvp » you were killed by ([a-zA-Z0-9_]{1,16})\\.?$",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern YOU_KILLED =
            Pattern.compile("^skypvp » you have killed ([a-zA-Z0-9_]{1,16})\\.?$",
                    Pattern.CASE_INSENSITIVE);

    private KillDeathMessages() {
    }

    /**
     * Extracts the killer from "You were killed by <name>." — or null when
     * the line is not a death-by-player message (environmental deaths must
     * never be attributed).
     */
    public static String parseKiller(String rawLine) {
        return name(KILLED_BY, rawLine);
    }

    /**
     * Extracts the victim from "You have killed <name>." — or null.
     */
    public static String parseVictim(String rawLine) {
        return name(YOU_KILLED, rawLine);
    }

    /** Works on the unformatted line (codes stripped, original case kept). */
    private static String name(Pattern pattern, String line) {
        String text = TextCleaner.stripFormatting(line).trim();
        if (text.isEmpty()) return null;
        Matcher m = pattern.matcher(text);
        if (!m.matches()) return null;
        return m.group(1);
    }
}
