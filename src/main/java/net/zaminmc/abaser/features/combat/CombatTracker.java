package net.zaminmc.abaser.features.combat;

import net.zaminmc.abaser.core.config.ConfigCache;

/**
 * Combat timer owner (plan §4.1.11) — pure logic, no Minecraft classes.
 *
 * The timer is a best-effort client-side estimate: "remaining time since the
 * most recent accepted combat evidence". Same-tick repeated refreshes
 * collapse (idempotent set). Expiry: 0 -> out of combat, never negative.
 */
public final class CombatTracker {

    private boolean inCombat;
    private int remainingTicks;

    /** Enter/refresh combat (idempotent; sets the full configured duration). */
    public void refresh() {
        inCombat = true;
        remainingTicks = ConfigCache.combatDurationTicks;
    }

    /** Authoritative clear (server combat-end message, lifecycle resets). */
    public void clear() {
        inCombat = false;
        remainingTicks = 0;
    }

    /** Decay, called once per client tick. */
    public void tick() {
        if (inCombat) {
            if (--remainingTicks <= 0) {
                clear();
            }
        }
    }

    public boolean isInCombat() {
        return inCombat;
    }

    public int getRemainingTicks() {
        return remainingTicks > 0 ? remainingTicks : 0;
    }
}
