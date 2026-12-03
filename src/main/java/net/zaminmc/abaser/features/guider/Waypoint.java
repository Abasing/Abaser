package net.zaminmc.abaser.features.guider;

/**
 * Immutable navigation target (plan §4.10, v2.1.0).
 *
 * A waypoint is either captured automatically from a server event
 * announcement ({@code fromEvent = true}, optional expiry) or set manually
 * via {@code /abaser goto <x> <y> <z>} (no expiry).
 */
public final class Waypoint {

    /** Display label (island name for event waypoints, custom for manual). */
    public final String label;
    public final double x;
    public final double y;
    public final double z;
    /** Absolute wall-clock expiry in ms; 0 = never expires. */
    public final long expiresAtMs;
    /** True when captured from an event chat line (auto-managed lifecycle). */
    public final boolean fromEvent;

    public Waypoint(String label, double x, double y, double z, long expiresAtMs, boolean fromEvent) {
        this.label = label;
        this.x = x;
        this.y = y;
        this.z = z;
        this.expiresAtMs = expiresAtMs;
        this.fromEvent = fromEvent;
    }

    /** Remaining milliseconds; -1 when the waypoint never expires. */
    public long remainingMs() {
        return expiresAtMs <= 0L ? -1L : Math.max(0L, expiresAtMs - System.currentTimeMillis());
    }

    public boolean isExpired() {
        return expiresAtMs > 0L && System.currentTimeMillis() >= expiresAtMs;
    }

    /** Copy with a new expiry (used by "Event ends in Nm" refresh lines). */
    public Waypoint withExpiry(long newExpiresAtMs) {
        return new Waypoint(label, x, y, z, newExpiresAtMs, fromEvent);
    }
}
