package net.zaminmc.abaser.regions;

/**
 * One client-side region: a normalized two-corner box scoped to one server
 * and dimension. Pure data — the server never sees this; regions only
 * remember where the player says spawn/points of interest are.
 */
public final class Region {

    public final String name;
    public final int minX, minY, minZ;
    public final int maxX, maxY, maxZ;
    public final int dimension;
    public final String server;

    /** Navigation command sent on Shift + right-click of the waypoint
     *  ("" = not configured — the interaction then explains instead). */
    public String homeCommand = "";
    /** Optional manual anchor "x,y,z"; "" = the box center. */
    public String anchor = "";
    public boolean visible = true;

    public Region(String name, int dimension, String server,
                  int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.name = name;
        this.dimension = dimension;
        this.server = server == null ? "" : server;
        this.minX = Math.min(minX, maxX);
        this.minY = Math.min(minY, maxY);
        this.minZ = Math.min(minZ, maxZ);
        this.maxX = Math.max(minX, maxX);
        this.maxY = Math.max(minY, maxY);
        this.maxZ = Math.max(minZ, maxZ);
    }

    /** True when the block position is inside the box (inclusive corners). */
    public boolean contains(double x, double y, double z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    /** The navigation anchor: the manual one when set, else the box center. */
    public double anchorX() { return anchorPoint(0, (minX + maxX) / 2.0 + 0.5); }
    public double anchorY() { return anchorPoint(1, (minY + maxY) / 2.0 + 0.5); }
    public double anchorZ() { return anchorPoint(2, (minZ + maxZ) / 2.0 + 0.5); }

    private double anchorPoint(int axis, double center) {
        if (anchor == null || anchor.isEmpty()) return center;
        String[] parts = anchor.split(",");
        if (parts.length != 3) return center;
        try {
            return Double.parseDouble(parts[axis].trim());
        } catch (NumberFormatException e) {
            return center;
        }
    }

    /** Same region slot (name + server + dimension), regardless of corners. */
    public boolean sameSlot(String otherName, String otherServer, int otherDimension) {
        return name.equalsIgnoreCase(otherName)
                && server.equals(otherServer == null ? "" : otherServer)
                && dimension == otherDimension;
    }
}
