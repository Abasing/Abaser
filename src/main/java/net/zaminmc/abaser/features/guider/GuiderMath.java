package net.zaminmc.abaser.features.guider;

/**
 * Pure navigation geometry (plan §4.10, v2.1.0) — no Minecraft imports, fully testable.
 *
 * Minecraft conventions:
 *  - yaw degrees: 0 = +Z (south), 90 = -X (west)
 *  - pitch degrees: positive = looking down
 *  - eye position = player feet + eye height
 *
 * HUD arrow angle semantics ("direction to turn"):
 *  - 0° = turn right, 90° = look up / straight ahead, 180° = turn left, -90° = look down
 *
 * Stability: near the crosshair (aim offset &lt; {@link #BLEND_MIN_DEG}) the raw
 * atan2 direction is degenerate (a target 1° left of the crosshair would show a
 * hard-left arrow and flip side on sub-degree jitter). The angle is therefore
 * blended toward "up" (straight ahead) with a factor of magnitude / BLEND_MIN_DEG,
 * which is continuous, flip-free, and reaches the exact turn direction at the
 * blend boundary.
 */
public final class GuiderMath {

    /** Both-axes aim tolerance for the "aligned" flag (degrees). */
    public static final double ALIGN_TOLERANCE_DEG = 3.0;

    /** Below this aim-offset magnitude the arrow blends toward "straight ahead". */
    public static final double BLEND_MIN_DEG = 15.0;

    /** Navigation solution for one eye -> target pair. */
    public static final class Solution {
        /** HUD arrow angle in degrees (0=right, 90=up/ahead, 180=left, -90=down). */
        public final double angleDeg;
        /** Eye-to-target distance in blocks. */
        public final double distance;
        /** Raw yaw offset: positive = target to the right of the view. */
        public final double relYawDeg;
        /** Raw pitch offset: positive = target above the current aim. */
        public final double relUpDeg;
        /** True when the aim is within {@link #ALIGN_TOLERANCE_DEG} on both axes. */
        public final boolean aligned;

        Solution(double angleDeg, double distance, double relYawDeg, double relUpDeg, boolean aligned) {
            this.angleDeg = angleDeg;
            this.distance = distance;
            this.relYawDeg = relYawDeg;
            this.relUpDeg = relUpDeg;
            this.aligned = aligned;
        }
    }

    /** Wraps to (-180, 180]. */
    public static double wrapDegrees(double angle) {
        angle %= 360.0;
        if (angle >= 180.0) {
            angle -= 360.0;
        } else if (angle < -180.0) {
            angle += 360.0;
        }
        return angle;
    }

    /**
     * @param eyeX/eyeY/eyeZ  player eye position
     * @param yawDeg          player yaw (degrees, MC convention)
     * @param pitchDeg        player pitch (degrees, positive = down)
     * @param targetX/Y/Z     waypoint position
     */
    public static Solution solve(double eyeX, double eyeY, double eyeZ,
                                 double yawDeg, double pitchDeg,
                                 double targetX, double targetY, double targetZ) {
        double dx = targetX - eyeX;
        double dy = targetY - eyeY;
        double dz = targetZ - eyeZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

        double horizSq = dx * dx + dz * dz;
        double horiz = Math.sqrt(horizSq);

        // Bearing of the target (MC yaw convention); keep player yaw when directly above/below.
        double targetYaw = horizSq < 1.0e-9 ? yawDeg : Math.toDegrees(Math.atan2(-dx, dz));
        double relYaw = wrapDegrees(targetYaw - yawDeg);          // + = right

        double targetUp = Math.toDegrees(Math.atan2(dy, horiz));  // + = above horizon
        double relUp = targetUp + pitchDeg;                       // player aim up = -pitch; + = above aim

        double magnitude = Math.sqrt(relYaw * relYaw + relUp * relUp);
        double angle;
        if (magnitude < 1.0e-9) {
            angle = 90.0; // dead center: straight ahead
        } else if (magnitude >= BLEND_MIN_DEG) {
            angle = Math.toDegrees(Math.atan2(relUp, relYaw));
        } else {
            double raw = Math.toDegrees(Math.atan2(relUp, relYaw));
            angle = 90.0 + wrapDegrees(raw - 90.0) * (magnitude / BLEND_MIN_DEG);
        }

        boolean aligned = Math.abs(relYaw) <= ALIGN_TOLERANCE_DEG
                && Math.abs(relUp) <= ALIGN_TOLERANCE_DEG;
        return new Solution(angle, distance, relYaw, relUp, aligned);
    }

    private GuiderMath() {
    }
}
