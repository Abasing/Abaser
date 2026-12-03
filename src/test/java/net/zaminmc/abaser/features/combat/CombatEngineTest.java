package net.zaminmc.abaser.features.combat;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8 CombatEngineTest — the §43 combat list against the pure engine.
 */
public class CombatEngineTest {

    /** Records accepted/cleared output; inCombat flag is settable per test. */
    private static final class Harness {
        final List<String> accepted = new ArrayList<String>();
        final List<String> cleared = new ArrayList<String>();
        final AtomicBoolean inCombat = new AtomicBoolean(false);
        final CombatDetectionEngine engine;

        Harness(CombatDetectionEngine.Mode mode) {
            this.engine = new CombatDetectionEngine(mode, 10, new CombatDetectionEngine.Output() {
                public void onCombatEstimateAccepted(Confidence c, String reason) {
                    accepted.add(c + ":" + reason);
                }

                public void onCombatCleared(String reason) {
                    cleared.add(reason);
                }
            }, new java.util.function.BooleanSupplier() {
                public boolean getAsBoolean() {
                    return inCombat.get();
                }
            });
        }

        void advance(int ticks) {
            for (int i = 0; i < ticks; i++) {
                engine.onTick();
            }
        }
    }

    // ------------------------------------------------------------------ §43: melee

    @Test
    public void meleeAttemptAloneNeverEntersCombatInBalancedOrStrict() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.meleeAttempt(0, 7, "air swing at player 7"));
        h.advance(15); // window closed
        assertTrue("LOW attempt alone must not enter combat (balanced)", h.accepted.isEmpty());
    }

    @Test
    public void meleeAttemptAloneEntersOnlyInAggressive() {
        Harness ag = new Harness(CombatDetectionEngine.Mode.AGGRESSIVE);
        ag.engine.onSignal(CombatSignal.meleeAttempt(0, 7, "attempt"));
        ag.advance(12);
        assertEquals(1, ag.accepted.size());

        Harness bal = new Harness(CombatDetectionEngine.Mode.BALANCED);
        bal.engine.onSignal(CombatSignal.meleeAttempt(0, 7, "attempt"));
        bal.advance(12);
        assertEquals(0, bal.accepted.size());
    }

    @Test
    public void confirmedMeleeHitEntersCombatBalanced() {
        // §4.1.2 step 2: attempt + hurt-state within window -> MEDIUM (§4.1.9 row 3)
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.meleeAttempt(h.engine.tick(), 7, "attempt"));
        h.advance(2);
        h.engine.onSignal(CombatSignal.targetStateChange(h.engine.tick(), 7, "hurtTime 0->10"));
        h.advance(12);
        assertEquals(1, h.accepted.size());
        assertTrue(h.accepted.get(0).startsWith("MEDIUM"));
    }

    @Test
    public void strictMediumOnlyRefreshesActiveCombat() {
        Harness h = new Harness(CombatDetectionEngine.Mode.STRICT);
        // not in combat: MEDIUM must not enter
        h.engine.onSignal(CombatSignal.meleeAttempt(h.engine.tick(), 7, "a"));
        h.advance(2);
        h.engine.onSignal(CombatSignal.targetStateChange(h.engine.tick(), 7, "hurt"));
        h.advance(12);
        assertEquals(0, h.accepted.size());

        // already in combat: MEDIUM refreshes
        h.inCombat.set(true);
        h.engine.onSignal(CombatSignal.meleeAttempt(h.engine.tick(), 7, "a2"));
        h.advance(2);
        h.engine.onSignal(CombatSignal.targetStateChange(h.engine.tick(), 7, "hurt2"));
        assertEquals(1, h.accepted.size());
        assertTrue(h.accepted.get(0).startsWith("MEDIUM"));
    }

    @Test
    public void outgoingDamageConfirmedIsHigh() {
        Harness h = new Harness(CombatDetectionEngine.Mode.STRICT);
        h.engine.onSignal(CombatSignal.outgoingDamageConfirmed(h.engine.tick(), 7, "LivingHurt attacker=self"));
        assertEquals(1, h.accepted.size());
        assertTrue(h.accepted.get(0).startsWith("HIGH"));
    }

    // ------------------------------------------------------------------ §43: projectiles

    @Test
    public void arrowLaunchAloneIsNeverCombat() {
        Harness h = new Harness(CombatDetectionEngine.Mode.AGGRESSIVE);
        h.engine.onSignal(CombatSignal.projectileLaunch(0, 41, "ARROW owned launch"));
        h.advance(15);
        assertEquals(0, h.accepted.size());
    }

    @Test
    public void arrowBlockHitIsAMiss() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.projectileImpactCandidate(0, 41, "ARROW block hit — miss"));
        h.advance(15);
        assertEquals(0, h.accepted.size());
    }

    @Test
    public void arrowPlayerHitEntersBalanced() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.projectileHitPlayerCandidate(0, 7, 41, Confidence.MEDIUM, "proximity"));
        assertEquals(1, h.accepted.size());
    }

    @Test
    public void arrowPlayerHitWithHurtCorrelationIsHigh() {
        // §4.1.4: candidate + hurt animation -> HIGH (even strict enters)
        Harness h = new Harness(CombatDetectionEngine.Mode.STRICT);
        h.engine.onSignal(CombatSignal.projectileHitPlayerCandidate(0, 7, 41, Confidence.MEDIUM, "proximity"));
        h.engine.onSignal(CombatSignal.targetStateChange(0, 7, "hurt anim"));
        assertEquals(1, h.accepted.size());
        assertTrue(h.accepted.get(0).startsWith("HIGH"));
    }

    @Test
    public void snowballPlayerHitEntersBalanced() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.projectileHitPlayerCandidate(0, 7, 42, Confidence.MEDIUM, "snowball impact"));
        assertEquals(1, h.accepted.size());
    }

    @Test
    public void eggPlayerHitEntersBalanced() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.projectileHitPlayerCandidate(0, 7, 43, Confidence.MEDIUM, "egg impact"));
        assertEquals(1, h.accepted.size());
    }

    // ------------------------------------------------------------------ §43: incoming damage

    @Test
    public void incomingPlayerDamageIsHighEveryMode() {
        for (CombatDetectionEngine.Mode mode : CombatDetectionEngine.Mode.values()) {
            Harness h = new Harness(mode);
            h.engine.onSignal(CombatSignal.incomingPvpDamage(0, Confidence.HIGH, "direct"));
            assertEquals("mode " + mode, 1, h.accepted.size());
            assertTrue(h.accepted.get(0).startsWith("HIGH"));
        }
    }

    @Test
    public void incomingMobDamageNeverEntersCombat() {
        Harness h = new Harness(CombatDetectionEngine.Mode.AGGRESSIVE);
        h.engine.onSignal(CombatSignal.incomingGenericDamage(0, "mob attacker"));
        h.advance(5);
        assertEquals(0, h.accepted.size());
    }

    @Test
    public void fallDamageNeverEntersCombat() {
        Harness h = new Harness(CombatDetectionEngine.Mode.AGGRESSIVE);
        h.engine.onSignal(CombatSignal.incomingGenericDamage(0, "environment (fall)"));
        h.advance(5);
        assertEquals(0, h.accepted.size());
    }

    @Test
    public void fireDamageNeverEntersCombat() {
        Harness h = new Harness(CombatDetectionEngine.Mode.AGGRESSIVE);
        h.engine.onSignal(CombatSignal.incomingGenericDamage(0, "environment (onFire)"));
        h.advance(5);
        assertEquals(0, h.accepted.size());
    }

    @Test
    public void unattributedHealthDeltaWithCorroborationIsMediumPvp() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        // produce recent activity: an accepted hit
        h.engine.onSignal(CombatSignal.outgoingDamageConfirmed(0, 7, "self"));
        // now unattributed incoming damage within the window
        h.engine.onSignal(CombatSignal.incomingPvpDamage(1, Confidence.MEDIUM, "health 19.0->13.0 + corroboration"));
        assertEquals(2, h.accepted.size());
        assertTrue(h.accepted.get(1).startsWith("MEDIUM"));
    }

    // ------------------------------------------------------------------ §43: correlation/dedup

    @Test
    public void duplicateSignalsMergeIntoOneRecord() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.meleeAttempt(0, 7, "a1"));
        h.engine.onSignal(CombatSignal.meleeAttempt(0, 7, "a2")); // same swing, second event
        h.engine.onSignal(CombatSignal.targetStateChange(0, 7, "hurt"));
        h.engine.onSignal(CombatSignal.targetStateChange(0, 7, "hurt dup"));
        h.advance(12);
        assertEquals(1, h.accepted.size());
    }

    @Test
    public void rapidConsecutiveHitsAreMergedNotFiveEvents() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        // 4 attempts + 1 hurt within the 10-tick window: ONE merged record, ONE accept
        for (int i = 0; i < 4; i++) {
            h.engine.onSignal(CombatSignal.meleeAttempt(i, 7, "hit " + i));
            h.engine.onTick();
        }
        h.engine.onSignal(CombatSignal.targetStateChange(4, 7, "hurt anim"));
        h.advance(10); // window closes; no second record may form
        assertEquals(1, h.accepted.size());
    }

    @Test
    public void hitsOutsideTheWindowFormSeparateRecords() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.meleeAttempt(0, 7, "first"));
        h.advance(4);
        h.engine.onSignal(CombatSignal.targetStateChange(4, 7, "hurt late but inside"));
        h.advance(10); // first window closed+evaluated
        // a new burst well after the first window
        h.engine.onSignal(CombatSignal.meleeAttempt(20, 7, "second"));
        h.engine.onSignal(CombatSignal.targetStateChange(20, 7, "hurt"));
        h.advance(10);
        assertEquals(2, h.accepted.size());
    }

    @Test
    public void staleSignalsAreDropped() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.advance(50); // engine at t=50
        // signal claims t=20 — older than the window: dropped as STALE
        h.engine.onSignal(CombatSignal.targetStateChange(20, 7, "stale hurt"));
        h.advance(2);
        assertEquals(0, h.accepted.size());
    }

    @Test
    public void multipleProjectilesAreTrackedIndependently() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.projectileHitPlayerCandidate(0, 7, 41, Confidence.MEDIUM, "arrow 1"));
        h.engine.onSignal(CombatSignal.projectileHitPlayerCandidate(0, 8, 42, Confidence.MEDIUM, "arrow 2"));
        assertEquals(2, h.accepted.size());
    }

    @Test
    public void entityDisappearanceIsRecordedNotCombat() {
        Harness h = new Harness(CombatDetectionEngine.Mode.AGGRESSIVE);
        h.engine.onSignal(CombatSignal.projectileImpactCandidate(0, 44, "vanished, no proximity"));
        h.advance(12);
        assertEquals(0, h.accepted.size());
    }

    // ------------------------------------------------------------------ §43: server/lifecycle

    @Test
    public void serverCombatStartIsAuthoritativeHigh() {
        Harness h = new Harness(CombatDetectionEngine.Mode.STRICT);
        h.engine.onSignal(new CombatSignal(CombatSignal.Type.SERVER_COMBAT_START, 0, Confidence.HIGH, 0, 0, "chat"));
        assertEquals(1, h.accepted.size());
    }

    @Test
    public void serverCombatEndClears() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(new CombatSignal(CombatSignal.Type.SERVER_COMBAT_START, 0, Confidence.HIGH, 0, 0, "chat"));
        h.engine.onSignal(new CombatSignal(CombatSignal.Type.SERVER_COMBAT_END, 5, Confidence.HIGH, 0, 0, "chat"));
        assertEquals(1, h.accepted.size());
        assertEquals(1, h.cleared.size());
    }

    @Test
    public void lifecycleResetClearsEverything() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.outgoingDamageConfirmed(0, 7, "self"));
        h.engine.onSignal(new CombatSignal(CombatSignal.Type.LIFECYCLE_RESET, 1, Confidence.LOW, 0, 0, "world unload"));
        assertEquals(1, h.cleared.size());
        // after reset, a late merge from the old window must not fire anything
        h.advance(20);
        assertEquals(1, h.accepted.size()); // only the original
    }

    // ------------------------------------------------------------------ mode parsing + queries

    @Test
    public void modeParsing() {
        assertEquals(CombatDetectionEngine.Mode.STRICT, CombatDetectionEngine.parseMode("strict"));
        assertEquals(CombatDetectionEngine.Mode.AGGRESSIVE, CombatDetectionEngine.parseMode("AGGRESSIVE"));
        assertEquals(CombatDetectionEngine.Mode.BALANCED, CombatDetectionEngine.parseMode("balanced"));
        assertEquals(CombatDetectionEngine.Mode.BALANCED, CombatDetectionEngine.parseMode("garbage"));
        assertEquals(CombatDetectionEngine.Mode.BALANCED, CombatDetectionEngine.parseMode(null));
    }

    @Test
    public void recentCombatActivityQuery() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        assertFalse(h.engine.recentCombatActivity(10));
        h.engine.onSignal(CombatSignal.meleeAttempt(0, 7, "a"));
        assertTrue(h.engine.recentCombatActivity(10));
        h.advance(11);
        assertFalse(h.engine.recentCombatActivity(10));
    }

    @Test
    public void openAttemptTargetsQuery() {
        Harness h = new Harness(CombatDetectionEngine.Mode.BALANCED);
        h.engine.onSignal(CombatSignal.meleeAttempt(0, 7, "a"));
        h.engine.onSignal(CombatSignal.meleeAttempt(0, 9, "b"));
        int[] targets = h.engine.openAttemptTargets();
        assertEquals(2, targets.length);
        h.advance(15);
        assertEquals(0, h.engine.openAttemptTargets().length);
    }
}
