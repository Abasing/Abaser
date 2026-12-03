package net.zaminmc.abaser.regions;

/**
 * A renderable navigation marker: a region waypoint (gold by default) or the
 * last-death waypoint (red). Pure view model — decoupled from the store so
 * the renderer and the interaction raycast see one list.
 */
public final class Waypoint {

    public enum Kind { REGION, DEATH }

    public final Kind kind;
    public final String label;
    /** The region behind this waypoint, or null for the death marker. */
    public final Region region;
    public final double x, y, z;
    /** Command sent on Shift + right-click; "" when not configured. */
    public final String homeCommand;

    private Waypoint(Kind kind, String label, Region region,
                     double x, double y, double z, String homeCommand) {
        this.kind = kind;
        this.label = label;
        this.region = region;
        this.x = x;
        this.y = y;
        this.z = z;
        this.homeCommand = homeCommand == null ? "" : homeCommand;
    }

    public static Waypoint of(Region region) {
        return new Waypoint(Kind.REGION, region.name, region,
                region.anchorX(), region.anchorY(), region.anchorZ(), region.homeCommand);
    }

    public static Waypoint death(DeathLocation death) {
        return new Waypoint(Kind.DEATH, "Last Death", null,
                death.x, death.y, death.z, death.homeCommand);
    }

    /** Gold for regions, red for the last-death marker. */
    public int color() {
        return kind == Kind.DEATH ? 0xFF3B30 : 0xFFC74426;
    }

    /** Gold ARGB for region markers, red for the death marker. */
    public int rgba() {
        return kind == Kind.DEATH ? 0x80FF3B30 : 0x80FFC744;
    }
}
