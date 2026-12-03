package net.zaminmc.abaser.regions;

import net.minecraft.util.BlockPos;

/**
 * The two-corner selection workflow (WorldEdit style): /abaser region pos1
 * and pos2 record block positions, define normalizes them into a region.
 * The selection is scoped to the current server + dimension — changing
 * either clears it, so a half-finished selection can never leak across.
 */
public final class RegionSelection {

    private int[] pos1;
    private int[] pos2;
    private String server = "";
    private int dimension = Integer.MIN_VALUE;

    /** Records a corner (1 or 2) at the player's block position. */
    public void set(int corner, BlockPos pos, String server, int dimension) {
        if (!sameScope(server, dimension)) {
            pos1 = null;
            pos2 = null;
            this.server = server;
            this.dimension = dimension;
        }
        int[] xyz = {pos.getX(), pos.getY(), pos.getZ()};
        if (corner == 1) {
            pos1 = xyz;
        } else {
            pos2 = xyz;
        }
    }

    public int[] get(int corner) {
        return corner == 1 ? pos1 : pos2;
    }

    /** Both corners present AND measured in the current server + dimension. */
    public boolean complete(String server, int dimension) {
        return pos1 != null && pos2 != null && sameScope(server, dimension);
    }

    /** The selection only survives while the scope it was made in survives. */
    public void invalidateIfScopeChanged(String server, int dimension) {
        if (pos1 != null && !sameScope(server, dimension)) {
            pos1 = null;
            pos2 = null;
        }
    }

    /** Drops both corners (after a successful define, or on a scope change). */
    public void clear() {
        pos1 = null;
        pos2 = null;
    }

    private boolean sameScope(String otherServer, int otherDimension) {
        return dimension == otherDimension && (server == null ? "" : server).equals(this.server == null ? "" : this.server);
    }

    /** Region name rule: 1..24 chars of [A-Za-z0-9_-]. */
    public static boolean validName(String name) {
        if (name == null || name.isEmpty() || name.length() > 24) return false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '_' || c == '-';
            if (!ok) return false;
        }
        return true;
    }
}
