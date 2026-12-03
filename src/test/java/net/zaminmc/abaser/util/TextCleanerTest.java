package net.zaminmc.abaser.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Chat normalization (plan §4.1.10 / §8 ChatParserTest precursor: formatting
 * codes stripped, whitespace/case variants, punctuation tolerance).
 */
public class TextCleanerTest {

    @Test
    public void stripsFormattingCodes() {
        assertEquals("You are no longer in combat", TextCleaner.stripFormatting("§cYou are no §7longer in combat§r"));
    }

    @Test
    public void normalizesCaseAndWhitespace() {
        assertEquals("you are no longer in combat",
                TextCleaner.normalize("  YOU   are\t NO longer   In COMBAT  "));
    }

    @Test
    public void combinedCodesCaseAndWhitespace() {
        // punctuation survives normalize (tolerance is applied separately at match time)
        assertEquals("you got killed by steve!",
                TextCleaner.normalize("§eYou got  killed §aby §fSteve§r!"));
    }

    @Test
    public void trailingPunctuationTolerance() {
        assertEquals("you are no longer in combat",
                TextCleaner.stripTrailingPunctuation(TextCleaner.normalize("You are no longer in combat!!")));
    }

    @Test
    public void neverBroadMatchesCombatWordAlone() {
        // the parser only matches explicit patterns; a line merely containing
        // "combat" must NOT be treated as a combat-end (B5 anti-drift)
        String line = TextCleaner.normalize("Somebody wrote the word combat in chat");
        assertEquals(false, TextCleaner.stripTrailingPunctuation(line).startsWith("you are no longer in combat"));
    }

    @Test
    public void nullSafe() {
        assertEquals("", TextCleaner.normalize(null));
        assertEquals("", TextCleaner.stripFormatting(null));
    }
}
