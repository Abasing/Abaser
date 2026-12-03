package net.zaminmc.abaser.features.combat;

import net.zaminmc.abaser.core.config.ConfigCache;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The seven-second combatlog window: a qualifying event arms 140 ticks, a
 * second qualifying event resets it to the full window, and 140
 * uninterrupted ticks expire it — tick time, not wall time.
 */
public class CombatTimerTest {

    @Test
    public void defaultWindowIsTheSevenSecondCombatlog() {
        assertEquals(140, ConfigCache.combatDurationTicks);
    }

    @Test
    public void combatExpiresAfter140UninterruptedTicks() {
        CombatTracker tracker = new CombatTracker();
        tracker.refresh();
        for (int i = 0; i < 139; i++) {
            tracker.tick();
        }
        assertTrue("one tick before the window ends combat is still on",
                tracker.isInCombat());
        assertEquals(1, tracker.getRemainingTicks());
        tracker.tick();
        assertFalse("140 uninterrupted ticks -> out of combat", tracker.isInCombat());
        assertEquals(0, tracker.getRemainingTicks());
    }

    @Test
    public void qualifyingHitResetsTheFullWindow() {
        CombatTracker tracker = new CombatTracker();
        tracker.refresh();
        for (int i = 0; i < 100; i++) {
            tracker.tick();
        }
        assertEquals(40, tracker.getRemainingTicks());
        tracker.refresh(); // another qualifying event mid-window
        assertEquals("the window resets to the full 140 ticks", 140, tracker.getRemainingTicks());
        assertTrue(tracker.isInCombat());
        for (int i = 0; i < 140; i++) {
            tracker.tick();
        }
        assertFalse(tracker.isInCombat());
    }

    @Test
    public void repeatedRefreshesSameTickCollapse() {
        CombatTracker tracker = new CombatTracker();
        tracker.refresh();
        tracker.refresh();
        tracker.refresh();
        assertEquals(140, tracker.getRemainingTicks());
        tracker.tick();
        assertEquals(139, tracker.getRemainingTicks());
    }

    @Test
    public void clearIsAuthoritativeAndNeverNegative() {
        CombatTracker tracker = new CombatTracker();
        tracker.refresh();
        tracker.clear();
        assertFalse(tracker.isInCombat());
        assertEquals(0, tracker.getRemainingTicks());
        tracker.tick();
        assertEquals(0, tracker.getRemainingTicks());
    }
}
