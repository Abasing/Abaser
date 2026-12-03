package net.zaminmc.abaser.features.guider;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8 (v2.1.0): event announcement parsing — the exact Twerion line,
 * separator variants, negative coordinates, timer lines, end lines, and
 * non-matching chat.
 */
public class EventChatParserTest {

    private final EventChatParser parser = new EventChatParser();

    @Test
    public void exactServerLineWithTimer() {
        // the line that started the feature request
        String line = "Event started on island stonehenge at 108.5/97/2.5 Event ends in 10m";
        EventChatParser.EventStart s = parser.parseStart(line);
        assertEquals("stonehenge", s.island);
        assertEquals(108.5, s.x, 1.0e-9);
        assertEquals(97.0, s.y, 1.0e-9);
        assertEquals(2.5, s.z, 1.0e-9);
        assertNull(s.endsInMinutes);
        assertEquals(Integer.valueOf(10), parser.parseEndsInMinutes(line));
    }

    @Test
    public void startWithoutTimer() {
        String line = "Event started on island stonehenge at 108.5/97/2.5";
        EventChatParser.EventStart s = parser.parseStart(line);
        assertEquals("stonehenge", s.island);
        assertNull(parser.parseEndsInMinutes(line));
    }

    @Test
    public void formattingCodesCaseAndMultiWordIsland() {
        String line = "\u00a76Event \u00a7bStarted On Island \u00a7fLost\u00a77 Temple at \u00a7a108.5 97 2.5";
        EventChatParser.EventStart s = parser.parseStart(line);
        assertEquals("lost temple", s.island);
        assertEquals(108.5, s.x, 1.0e-9);
        assertEquals(97.0, s.y, 1.0e-9);
        assertEquals(2.5, s.z, 1.0e-9);
    }

    @Test
    public void commaSeparatedAndNegativeCoordinates() {
        String line = "Event started on island void at -12.5, -64, 300.25";
        EventChatParser.EventStart s = parser.parseStart(line);
        assertEquals("void", s.island);
        assertEquals(-12.5, s.x, 1.0e-9);
        assertEquals(-64.0, s.y, 1.0e-9);
        assertEquals(300.25, s.z, 1.0e-9);
    }

    @Test
    public void timerVariants() {
        assertEquals(Integer.valueOf(7), parser.parseEndsInMinutes("Event ends in 7 min"));
        assertEquals(Integer.valueOf(5), parser.parseEndsInMinutes("Event ends in 5 minutes"));
        assertEquals(Integer.valueOf(42), parser.parseEndsInMinutes("event ends in 42m"));
        assertNull(parser.parseEndsInMinutes("Zamin ends in tears"));
    }

    @Test
    public void endedVariants() {
        assertTrue(parser.isEnded("The Event has ended!"));
        assertTrue(parser.isEnded("Event ended."));
        assertTrue(parser.isEnded("Event is over"));
        assertFalse(parser.isEnded("Event starting soon"));
        assertFalse(parser.isEnded("Zamin started a duel"));
    }

    @Test
    public void noMatchForOrdinaryChat() {
        assertNull(parser.parseStart("Zamin bought a sword"));
        assertNull(parser.parseStart("Event starting on island soon"));
        assertNull(parser.parseStart("someone mentions an island at some point"));
        assertNull(parser.parseStart(""));
        assertNull(parser.parseStart(null));
    }
}
