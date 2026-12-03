package net.zaminmc.abaser.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * ARGB values with alpha >= 0x80 exceed Integer.MAX_VALUE and blew up
 * Integer.decode at startup (crash: NumberFormatException for
 * "88FF3B30") — the parser must take the full 32-bit range and never
 * throw.
 */
public class ColorsTest {

    @Test
    public void alphaOfEightyOrMoreDoesNotOverflow() {
        assertEquals(0x88FF3B30, Colors.parseArgb("0x88FF3B30", 0));
        assertEquals(0x90FF5555, Colors.parseArgb("0x90FF5555", 0));
        assertEquals(0xFF000000, Colors.parseArgb("0xFF000000", 0));
        assertEquals(0xFFFFFFFF, Colors.parseArgb("0xFFFFFFFF", 0));
    }

    @Test
    public void shippedDefaultsParseToTheirColors() {
        assertEquals(0x66FFC744, Colors.parseArgb("0x66FFC744", 0));
        assertEquals(0x66FFAA00, Colors.parseArgb("0x66FFAA00", 0));
    }

    @Test
    public void prefixAndCaseVariantsParse() {
        assertEquals(0x80FFFFFF, Colors.parseArgb("#80FFFFFF", 0));
        assertEquals(0x80FFFFFF, Colors.parseArgb("0X80ffffff", 0));
        assertEquals(0x00000080, Colors.parseArgb("80", 0));
        assertEquals(0x000000FF, Colors.parseArgb("ff", 0));
    }

    @Test
    public void garbageFallsBackInsteadOfThrowing() {
        int fallback = 0x12345678;
        assertEquals(fallback, Colors.parseArgb("", fallback));
        assertEquals(fallback, Colors.parseArgb(null, fallback));
        assertEquals(fallback, Colors.parseArgb("   ", fallback));
        assertEquals(fallback, Colors.parseArgb("not a color", fallback));
        assertEquals(fallback, Colors.parseArgb("0x123456789", fallback));
    }

    @Test
    public void formatRoundsTrips() {
        int[] colors = {0x88FF3B30, 0x66FFC744, 0x90FF5555, 0};
        for (int c : colors) {
            assertTrue(Colors.formatArgb(c).startsWith("0x"));
            assertEquals(c, Colors.parseArgb(Colors.formatArgb(c), 0));
        }
    }
}
