package net.zaminmc.abaser.targets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Kill/death message parsing + the three-consecutive-deaths rule.
 */
public class KillDeathTest {

    @Test
    public void killerLineParsesTheName() {
        assertEquals("steve", KillDeathMessages.parseKiller("SKYPVP » You were killed by steve."));
    }

    @Test
    public void killerLineIsCaseInsensitiveAndPunctuationTolerant() {
        assertEquals("Mr_Criminal", KillDeathMessages.parseKiller("skypvp » you were killed by Mr_Criminal"));
    }

    @Test
    public void killLineParsesTheVictim() {
        assertEquals("ninejax", KillDeathMessages.parseVictim("SKYPVP » You have killed ninejax."));
    }

    @Test
    public void unrelatedLinesNeverMatch() {
        assertNull(KillDeathMessages.parseKiller("SKYPVP » You have peace with 47 player(s)."));
        assertNull(KillDeathMessages.parseVictim("SKYPVP » You were killed by fall damage."));
        assertNull(KillDeathMessages.parseKiller("You died."));
        assertNull(KillDeathMessages.parseKiller("SKYPVP » PlayerA killed PlayerB."));
    }

    @Test
    public void namesAreSanitizedByThePattern() {
        assertNull(KillDeathMessages.parseKiller("SKYPVP » You were killed by some long garbage name!!."));
        assertNull(KillDeathMessages.parseKiller("SKYPVP » You were killed by."));
        assertNull(KillDeathMessages.parseVictim(null));
    }

    @Test
    public void threeConsecutiveDeathsFireExactlyOnce() {
        DeathStreak streak = new DeathStreak(DeathStreak.DEFAULT_THRESHOLD);
        assertNull(streak.onDeath("grief"));
        assertNull(streak.onDeath("grief"));
        assertEquals("grief", streak.onDeath("grief"));
        assertNull("the streak resets after firing", streak.currentKiller());
    }

    @Test
    public void differentKillerResetsTheSequence() {
        DeathStreak streak = new DeathStreak(DeathStreak.DEFAULT_THRESHOLD);
        streak.onDeath("a");
        streak.onDeath("a");
        assertNull(streak.onDeath("b"));
        assertNull(streak.onDeath("b"));
        assertEquals("b", streak.onDeath("b"));
    }

    @Test
    public void environmentalDeathResetsTheSequence() {
        DeathStreak streak = new DeathStreak(DeathStreak.DEFAULT_THRESHOLD);
        streak.onDeath("a");
        streak.onDeath("a");
        streak.reset(); // a death without a valid killer
        assertNull(streak.onDeath("a"));
        assertNull(streak.onDeath("a"));
        assertEquals("a", streak.onDeath("a"));
    }

    @Test
    public void bountyCommandIsAlwaysAmountOne() {
        assertEquals("/bounty Mr_Criminal 1", TargetManager.bountyCommand("Mr_Criminal"));
        assertEquals("the name goes as entered, the amount stays 1",
                "/bounty STEVE 1", TargetManager.bountyCommand("STEVE"));
        assertEquals("whitespace is trimmed, the amount is fixed",
                "/bounty ninejax 1", TargetManager.bountyCommand(" ninejax "));
    }
}
