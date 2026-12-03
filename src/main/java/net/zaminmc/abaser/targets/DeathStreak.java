package net.zaminmc.abaser.targets;

/**
 * Consecutive-death tracking (pure, unit-testable): the same killer must be
 * responsible for exactly N deaths in a row before the target automation
 * fires. A different killer, an environmental death or a reset event breaks
 * the streak — deaths accumulated across the whole session never count.
 */
public final class DeathStreak {

    private final int threshold;
    private String killer;
    private int count;

    public DeathStreak(int threshold) {
        this.threshold = Math.max(1, threshold);
    }

    public static final int DEFAULT_THRESHOLD = 3;

    /**
     * Feeds one confirmed death-by-player.
     *
     * @param killerName the killer from the server message (never null)
     * @return the killer name exactly when this death completes the streak,
     *         otherwise null (streak building)
     */
    public String onDeath(String killerName) {
        if (killerName == null || killerName.isEmpty()) {
            reset();
            return null;
        }
        if (killerName.equalsIgnoreCase(killer)) {
            count++;
        } else {
            killer = killerName;
            count = 1;
        }
        if (count == threshold) {
            String done = killer;
            reset();
            return done;
        }
        return null;
    }

    /** Any death that cannot be attributed to a player resets the sequence. */
    public void reset() {
        killer = null;
        count = 0;
    }

    public String currentKiller() {
        return killer;
    }

    public int currentCount() {
        return count;
    }
}
