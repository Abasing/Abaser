package net.zaminmc.abaser.features.combat;

/**
 * Confidence tiers (plan §4.1.9).
 */
public enum Confidence {
    LOW(1),
    MEDIUM(2),
    HIGH(3);

    private final int rank;

    Confidence(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }

    public boolean atLeast(Confidence other) {
        return rank >= other.rank;
    }
}
