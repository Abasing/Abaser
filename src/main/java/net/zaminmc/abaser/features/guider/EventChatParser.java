package net.zaminmc.abaser.features.guider;

import net.zaminmc.abaser.util.TextCleaner;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Server event announcements -> waypoint data (plan §4.10, v2.1.0).
 *
 * Recognized (normalized: codes stripped, whitespace collapsed, lowercased)
 * Twerion-style lines:
 * <pre>
 *   event started on island stonehenge at 108.5/97/2.5 event ends in 10m
 *   event started on island stonehenge at 108.5/97/2.5
 *   event started on island lost temple at 108.5, 97, 2.5
 *   event ends in 10m          (also: "10 min", "10 minutes")
 *   event ended / event has ended / event is over / event finished
 * </pre>
 *
 * Coordinate separators may be "/", "," or whitespace in any mix; negative
 * values are accepted. Matching is anchored on the known phrase structure
 * (never a broad "contains" match), mirroring ChatCombatParser semantics.
 */
public final class EventChatParser {

    /** Parsed event-start line; {@code endsInMinutes} is null when the line carries no timer. */
    public static final class EventStart {
        public final String island;
        public final double x;
        public final double y;
        public final double z;
        public final Integer endsInMinutes;

        EventStart(String island, double x, double y, double z, Integer endsInMinutes) {
            this.island = island;
            this.x = x;
            this.y = y;
            this.z = z;
            this.endsInMinutes = endsInMinutes;
        }
    }

    private static final Pattern START = Pattern.compile(
            "event started on island (.+?) at"
                    + " (-?\\d+(?:\\.\\d+)?)"
                    + "[\\s,/]+(-?\\d+(?:\\.\\d+)?)"
                    + "[\\s,/]+(-?\\d+(?:\\.\\d+)?)");

    private static final Pattern ENDS_IN = Pattern.compile(
            "event ends in (\\d+)\\s*(?:m|min|mins|minute|minutes)?\\b");

    private static final Pattern ENDED = Pattern.compile(
            "event (?:has )?(?:ended|finished|is over|is now over)");

    /** Event start + coordinates, or null when the line is not an announcement. */
    public EventStart parseStart(String rawLine) {
        if (rawLine == null) {
            return null;
        }
        Matcher m = START.matcher(TextCleaner.normalize(rawLine));
        if (!m.find()) {
            return null;
        }
        try {
            return new EventStart(m.group(1).trim(),
                    Double.parseDouble(m.group(2)),
                    Double.parseDouble(m.group(3)),
                    Double.parseDouble(m.group(4)),
                    null);
        } catch (RuntimeException ex) {
            return null; // impossible by pattern shape; be safe anyway
        }
    }

    /** "Event ends in Nm" minutes, or null when the line carries no timer. */
    public Integer parseEndsInMinutes(String rawLine) {
        if (rawLine == null) {
            return null;
        }
        Matcher m = ENDS_IN.matcher(TextCleaner.normalize(rawLine));
        if (!m.find()) {
            return null;
        }
        try {
            return Integer.valueOf(m.group(1));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** True for "event ended"-style lines. */
    public boolean isEnded(String rawLine) {
        return rawLine != null && ENDED.matcher(TextCleaner.normalize(rawLine)).find();
    }
}
