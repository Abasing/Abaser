package net.zaminmc.abaser.features.heal;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8 HealTest: below/at/above threshold; cooldown gate manual+auto;
 * exact threshold boundary; death reset; no auto-spam while low.
 */
public class HealTest {

    // ------------------------------------------------------------------ threshold math

    @Test
    public void thresholdHpIsHeartsTimesTwo() {
        assertEquals(12.0f, HealFeature.thresholdHp(6.0), 0.0001f);
        assertEquals(10.0f, HealFeature.thresholdHp(5.0), 0.0001f);
        assertEquals(1.0f, HealFeature.thresholdHp(0.5), 0.0001f);
    }

    // ------------------------------------------------------------------ auto trigger decisions

    @Test
    public void autoFiresBelowThreshold() {
        // health 10 HP = 5 hearts <= 6 hearts threshold, hurt, ready, enabled
        assertTrue(HealFeature.shouldAutoTrigger(10.0f, 20.0f, 6.0, true, true));
    }

    @Test
    public void autoFiresAtExactThresholdBoundary() {
        // exactly at the threshold (12 HP = 6 hearts) -> "at or below" fires (§4.2)
        assertTrue(HealFeature.shouldAutoTrigger(12.0f, 20.0f, 6.0, true, true));
    }

    @Test
    public void autoDoesNotFireAboveThreshold() {
        // 13 HP = 6.5 hearts > 6 hearts
        assertFalse(HealFeature.shouldAutoTrigger(13.0f, 20.0f, 6.0, true, true));
    }

    @Test
    public void autoDoesNotFireWhenCooldownActive() {
        assertFalse(HealFeature.shouldAutoTrigger(2.0f, 20.0f, 6.0, true, false));
    }

    @Test
    public void autoDoesNotFireWhenDisabled() {
        assertFalse(HealFeature.shouldAutoTrigger(2.0f, 20.0f, 6.0, false, true));
    }

    @Test
    public void autoDoesNotFireAtFullHealthOrDead() {
        assertFalse(HealFeature.shouldAutoTrigger(20.0f, 20.0f, 6.0, true, true));
        assertFalse(HealFeature.shouldAutoTrigger(0.0f, 20.0f, 6.0, true, true));
    }

    @Test
    public void noAutoSpamWhileLow() {
        // after a trigger the cooldown is running -> the same low health cannot
        // trigger again until it expires (structural gate, §4.2)
        HealCooldown cd = new HealCooldown();
        cd.start(1200);
        for (int t = 0; t < 1199; t++) {
            cd.tick();
            // still low, still enabled — but only one trigger per cycle happened
            // because the decision function sees cooldownReady=false:
            assertFalse(HealFeature.shouldAutoTrigger(2.0f, 20.0f, 6.0, true, cd.ready()));
        }
        cd.tick(); // 1200th tick: cooldown expires
        assertTrue(cd.ready());
        // a NEW cycle may fire exactly once more — one trigger per cooldown, never spam:
        assertTrue(HealFeature.shouldAutoTrigger(2.0f, 20.0f, 6.0, true, cd.ready()));
    }

    // ------------------------------------------------------------------ no-op semantics (§4.2: full health)

    @Test
    public void fullHealthIsNoOp() {
        assertTrue(HealFeature.isNoOp(20.0f, 20.0f));
        assertFalse(HealFeature.isNoOp(19.5f, 20.0f));
        assertTrue(HealFeature.isNoOp(0.0f, 20.0f)); // dead: no-op too
    }

    // ------------------------------------------------------------------ cooldown behavior

    @Test
    public void cooldownTicksDownAndExpiresAtZero() {
        HealCooldown cd = new HealCooldown();
        cd.start(5);
        assertFalse(cd.ready());
        for (int i = 0; i < 5; i++) {
            cd.tick();
        }
        assertTrue(cd.ready());
        assertEquals(0, cd.remaining());
    }

    @Test
    public void deathResetClearsCooldown() {
        HealCooldown cd = new HealCooldown();
        cd.start(1200);
        cd.reset(); // what hardReset() calls on death (§5.1)
        assertTrue(cd.ready());
    }
}
