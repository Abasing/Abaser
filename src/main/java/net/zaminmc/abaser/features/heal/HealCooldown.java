package net.zaminmc.abaser.features.heal;

/**
 * Pure tick cooldown logic for the heal charge (plan §3.1, unit-testable,
 * no Minecraft imports).
 */
public final class HealCooldown {

    private int remaining;

    /** @param ticks cooldown duration; never negative. */
    public void start(int ticks) {
        remaining = Math.max(0, ticks);
    }

    public void tick() {
        if (remaining > 0) {
            remaining--;
        }
    }

    public boolean ready() {
        return remaining <= 0;
    }

    public int remaining() {
        return remaining > 0 ? remaining : 0;
    }

    public void reset() {
        remaining = 0;
    }
}
