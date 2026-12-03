package net.zaminmc.abaser.features.combat;

import net.zaminmc.abaser.core.config.ConfigCache;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Plan §8 ChatParserTest: formatting codes stripped; whitespace/case variants;
 * end/death patterns; no broad "combat" match; configurable start pattern.
 */
public class ChatParserTest {

    @Test
    public void endPatternWithCodesCaseAndPunctuation() {
        ChatCombatParser parser = new ChatCombatParser();
        assertEquals(ChatCombatParser.Result.COMBAT_END,
                parser.parse("§cYou are no longer in combat!"));
        assertEquals(ChatCombatParser.Result.COMBAT_END,
                parser.parse("YOU ARE NO LONGER   IN COMBAT."));
    }

    @Test
    public void endPatternPlainStartsWith() {
        ChatCombatParser parser = new ChatCombatParser();
        assertEquals(ChatCombatParser.Result.COMBAT_END,
                parser.parse("You are no longer in combat — good luck out there"));
    }

    @Test
    public void deathPattern() {
        ChatCombatParser parser = new ChatCombatParser();
        assertEquals(ChatCombatParser.Result.DEATH,
                parser.parse("§eYou got killed by §fZamin"));
    }

    @Test
    public void noBroadCombatMatch() {
        ChatCombatParser parser = new ChatCombatParser();
        assertEquals(ChatCombatParser.Result.NONE, parser.parse("Combat is fun"));
        assertEquals(ChatCombatParser.Result.NONE, parser.parse("you are in a combat log now"));
        assertEquals(ChatCombatParser.Result.NONE, parser.parse("somebody mentions in combat unrelatedly"));
    }

    @Test
    public void noneForOrdinaryChat() {
        ChatCombatParser parser = new ChatCombatParser();
        assertEquals(ChatCombatParser.Result.NONE, parser.parse("Zamin bought a sword"));
    }

    @Test
    public void configurableStartPattern() {
        // simulate a user-configured Twerion start line (regex, normalized input)
        ConfigCache.combatChatStartPatterns = new String[]{"you are now in combat.*"};
        try {
            ChatCombatParser parser = new ChatCombatParser();
            assertEquals(ChatCombatParser.Result.COMBAT_START,
                    parser.parse("§aYou are now in combat for 8 seconds!"));
            // a start-configured parser still recognizes the fixed end/death patterns
            assertEquals(ChatCombatParser.Result.COMBAT_END,
                    parser.parse("You are no longer in combat"));
        } finally {
            ConfigCache.combatChatStartPatterns = new String[0];
        }
    }

    @Test
    public void invalidStartRegexIsDroppedSilently() {
        ConfigCache.combatChatStartPatterns = new String[]{"([unclosed"};
        try {
            ChatCombatParser parser = new ChatCombatParser();
            assertEquals(ChatCombatParser.Result.NONE,
                    parser.parse("You are now in combat for 8 seconds"));
        } finally {
            ConfigCache.combatChatStartPatterns = new String[0];
        }
    }
}
