package net.zaminmc.abaser.util;

/**
 * Tick/second conversions (plan §4.9: ceil everywhere, never 0s while active).
 */
public final class TickMath {

    private TickMath() {
    }

    /** 20 ticks per second, rounded up: 1..20 -> 1, 21..40 -> 2, ... */
    public static int ticksToCeilSeconds(int ticks) {
        if (ticks <= 0) {
            return 0;
        }
        return (ticks + 19) / 20;
    }

    /** Display form that never shows 0 while a timer is active. */
    public static int ceilSecondsAtLeastOne(int ticks) {
        return Math.max(1, ticksToCeilSeconds(ticks));
    }
}
