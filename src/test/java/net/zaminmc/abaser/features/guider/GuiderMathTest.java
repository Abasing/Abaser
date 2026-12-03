package net.zaminmc.abaser.features.guider;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8 (v2.1.0): navigation geometry — arrow direction (direction-to-turn
 * semantics), yaw wrapping, pitch compensation, distance, blend-zone
 * stability, alignment tolerance.
 *
 * Helper: target at bearing b (degrees, MC yaw convention) and elevation e,
 * distance d, seen from the origin with a given player yaw/pitch:
 *   x = -d*cos(e)*sin(b), y = d*sin(e), z = d*cos(e)*cos(b)
 */
public class GuiderMathTest {

    private static double[] targetAt(double bearingDeg, double elevationDeg, double dist) {
        double b = Math.toRadians(bearingDeg);
        double e = Math.toRadians(elevationDeg);
        return new double[]{-dist * Math.cos(e) * Math.sin(b), dist * Math.sin(e), dist * Math.cos(e) * Math.cos(b)};
    }

    private static GuiderMath.Solution solve(double yaw, double pitch, double[] t) {
        return GuiderMath.solve(0, 0, 0, yaw, pitch, t[0], t[1], t[2]);
    }

    @Test
    public void straightAheadIsAlignedAndPointsUp() {
        GuiderMath.Solution s = solve(0, 0, targetAt(0, 0, 100));
        assertTrue(s.aligned);
        assertEquals(100.0, s.distance, 1.0e-9);
        assertEquals(0.0, s.relYawDeg, 1.0e-9);
        assertEquals(0.0, s.relUpDeg, 1.0e-9);
        assertEquals(90.0, s.angleDeg, 1.0e-9); // straight ahead = arrow up
    }

    @Test
    public void cardinalDirections() {
        // facing south (yaw 0): east (+X) is LEFT, west (-X) is RIGHT, north (-Z) is behind
        assertEquals(180.0, solve(0, 0, targetAt(-90, 0, 100)).angleDeg, 1.0e-9); // east -> arrow left
        assertEquals(0.0, solve(0, 0, targetAt(90, 0, 100)).angleDeg, 1.0e-9);    // west -> arrow right
        GuiderMath.Solution behind = solve(0, 0, targetAt(180, 0, 100));          // north -> behind
        assertEquals(180.0, Math.abs(behind.relYawDeg), 1.0e-9);
        assertFalse(behind.aligned);
        assertTrue(behind.angleDeg == 0.0 || behind.angleDeg == 180.0); // turn either way
    }

    @Test
    public void straightUpAndDown() {
        assertEquals(90.0, solve(0, 0, targetAt(0, 90, 100)).angleDeg, 1.0e-9);  // zenith -> up
        assertEquals(-90.0, solve(0, 0, targetAt(0, -90, 100)).angleDeg, 1.0e-9); // nadir -> down
    }

    @Test
    public void pitchCompensation() {
        // player looks 45° up, target is level ahead -> arrow points down (aim down to face it)
        GuiderMath.Solution s = solve(0, -45, targetAt(0, 0, 100));
        assertEquals(-45.0, s.relUpDeg, 1.0e-9);
        assertEquals(-90.0, s.angleDeg, 1.0e-9);
        assertFalse(s.aligned);
    }

    @Test
    public void yawWrappingAcrossSeam() {
        // facing east (yaw -90); target north (bearing 180) is 90° to the LEFT
        GuiderMath.Solution s = solve(-90, 0, targetAt(180, 0, 100));
        assertEquals(-90.0, s.relYawDeg, 1.0e-9);
        assertEquals(180.0, s.angleDeg, 1.0e-9);
    }

    @Test
    public void distancePythagoras() {
        assertEquals(5.0, solve(0, 0, new double[]{3, 4, 0}).distance, 1.0e-9);
    }

    @Test
    public void blendZoneStableNearCrosshair() {
        // target 5° right of the crosshair: blended toward "up", between 90° and 0°
        GuiderMath.Solution s = solve(0, 0, targetAt(5, 0, 100));
        assertEquals(5.0, s.relYawDeg, 1.0e-6);
        assertEquals(0.0, s.relUpDeg, 1.0e-6);
        assertEquals(60.0, s.angleDeg, 0.1); // 90 - 90*(5/15)
        assertFalse(s.aligned);

        // target 10° below the crosshair: blended between up (90) and down (-90)
        GuiderMath.Solution down = solve(0, 0, targetAt(0, -10, 100));
        assertEquals(-30.0, down.angleDeg, 0.1); // 90 - 180*(10/15)
    }

    @Test
    public void blendZoneReachesRawDirectionAtBoundary() {
        // at >= 15° offset the raw direction is used unchanged
        assertEquals(0.0, solve(0, 0, targetAt(20, 0, 100)).angleDeg, 1.0e-9);
        assertEquals(180.0, solve(0, 0, targetAt(-20, 0, 100)).angleDeg, 1.0e-9);
    }

    @Test
    public void alignmentTolerance() {
        assertTrue(solve(0, 0, targetAt(3, 3, 100)).aligned);   // exactly at tolerance
        assertFalse(solve(0, 0, targetAt(4, 0, 100)).aligned);  // yaw outside
        assertFalse(solve(0, 0, targetAt(0, -4, 100)).aligned); // pitch outside
    }

    @Test
    public void wrapDegrees() {
        assertEquals(-170.0, GuiderMath.wrapDegrees(190.0), 1.0e-9);
        assertEquals(170.0, GuiderMath.wrapDegrees(-190.0), 1.0e-9);
        assertEquals(-180.0, GuiderMath.wrapDegrees(180.0), 1.0e-9);
        assertEquals(0.0, GuiderMath.wrapDegrees(720.0), 1.0e-9);
    }
}
