package net.zaminmc.abaser.projectile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The 1.8.9 projectile physics: launch velocity, per-type drag/gravity and
 * simulated impacts against a scripted collision world.
 */
public class TrajectorySimulatorTest {

    @Test
    public void bowVelocityReachesTwoAtFullDraw() {
        assertEquals(2.0, TrajectorySimulator.bowVelocity(20), 1.0E-6);
        assertEquals(2.0, TrajectorySimulator.bowVelocity(60), 1.0E-6); // clamp
    }

    @Test
    public void bowChargeCurveFollowsTheVanillaFormula() {
        // f = (f*f + 2f)/3 with f = charge/20; velocity = f * 2.0
        double expected = ((10.0 / 20.0) * (10.0 / 20.0) + (10.0 / 20.0) * 2.0) / 3.0 * 2.0;
        assertEquals(expected, TrajectorySimulator.bowVelocity(10), 1.0E-9);
    }

    @Test
    public void bowCannotFireBelowTheReleaseGate() {
        // f(0) = 0 -> no arrow
        assertFalse(TrajectorySimulator.bowCanFire(0));
        // f(2) = (0.01 + 0.2)/3 = 0.07 < 0.1 -> no arrow
        assertFalse(TrajectorySimulator.bowCanFire(2));
        // f(3) = (0.0225 + 0.3)/3 = 0.1075 >= 0.1 -> fires
        assertTrue(TrajectorySimulator.bowCanFire(3));
    }

    @Test
    public void arrowGravityAndDragMatchVanilla() {
        TrajectorySimulator.State s = new TrajectorySimulator.State(0, 0, 0, 2.0, 0.0, 0.0);
        TrajectorySimulator.step(TrajectorySimulator.Kind.ARROW, s);
        // drag 0.99 then gravity 0.05, then the motion applies
        assertEquals(2.0 * 0.99, s.mx, 1.0E-9);
        assertEquals(0.0 * 0.99 - 0.05, s.my, 1.0E-9);
        assertEquals(2.0 * 0.99, s.x, 1.0E-9);
        assertEquals(-0.05, s.y, 1.0E-9);
    }

    @Test
    public void throwablesUseTheirOwnGravity() {
        TrajectorySimulator.State s = new TrajectorySimulator.State(0, 0, 0, 1.5, 0.0, 0.0);
        TrajectorySimulator.step(TrajectorySimulator.Kind.SNOWBALL, s);
        assertEquals(0.0 * 0.99 - 0.03, s.my, 1.0E-9);
        assertEquals(1.5 * 0.99, s.mx, 1.0E-9);
        assertEquals(0.03, TrajectorySimulator.gravity(TrajectorySimulator.Kind.ENDER_PEARL), 1.0E-9);
        assertEquals(0.05, TrajectorySimulator.gravity(TrajectorySimulator.Kind.ARROW), 1.0E-9);
    }

    @Test
    public void arrowLaunchFollowsTheVanillaModel() {
        // straight ahead (yaw 0, pitch 0), full draw: heading = normalize(0, 0.4, 1) * 2
        TrajectorySimulator.State s = TrajectorySimulator.arrowLaunch(100, 64, 100, 0.0F, 0.0F, 20);
        double hy = 0.4, hz = 1.0;
        double len = Math.sqrt(hy * hy + hz * hz);
        assertEquals(-Math.cos(0) * 0.16, s.x - 100, 1.0E-9);   // launch offset behind the eye
        assertEquals(64 - 0.1, s.y, 1.0E-9);
        assertEquals(hy / len * 2.0, s.my, 1.0E-6);
        assertEquals(hz / len * 2.0, s.mz, 1.0E-6);
    }

    @Test
    public void blockCollisionTerminatesTheSimulation() {
        TrajectorySimulator.Result r = TrajectorySimulator.simulate(TrajectorySimulator.Kind.ARROW,
                new TrajectorySimulator.State(0, 100, 0, 1.0, 0.0, 0.0), new ScriptedWorld().blockAt(6.0));
        assertTrue(r.hitBlock);
        assertFalse(r.hitEntity);
        assertEquals(6.0, r.endX, 1.0E-9);
        assertTrue(r.points.size() >= 2);
    }

    @Test
    public void entityCollisionWinsOverBlocks() {
        TrajectorySimulator.Result r = TrajectorySimulator.simulate(TrajectorySimulator.Kind.SNOWBALL,
                new TrajectorySimulator.State(0, 100, 0, 1.0, 0.0, 0.0),
                new ScriptedWorld().entityAt(3.0).blockAt(6.0));
        assertTrue(r.hitEntity);
        assertFalse(r.hitBlock);
        assertEquals(3.0, r.endX, 1.0E-9);
    }

    @Test
    public void freeFlightEndsAtTheTickCapOrTheVoid() {
        // level flight in mid-air: gravity eventually drops the arrow below
        // y = -64, which terminates the simulation before the tick cap
        TrajectorySimulator.Result r = TrajectorySimulator.simulate(TrajectorySimulator.Kind.ARROW,
                new TrajectorySimulator.State(0, 200, 0, 2.0, 0.0, 0.0), null);
        assertFalse(r.hitBlock);
        assertFalse(r.hitEntity);
        assertTrue(r.ticks > 0 && r.ticks <= TrajectorySimulator.MAX_TICKS);
        assertTrue(r.endY < 200.0);
        assertTrue(r.flightDistance > 0.0);
        assertTrue(r.points.size() == r.ticks + 1);
    }

    @Test
    public void voidDropTerminatesEarly() {
        TrajectorySimulator.Result r = TrajectorySimulator.simulate(TrajectorySimulator.Kind.ARROW,
                new TrajectorySimulator.State(0, 0, 0, 0.1, 0.0, 0.0), null);
        assertTrue("falls out of the world well before the cap", r.ticks < TrajectorySimulator.MAX_TICKS);
        assertTrue(r.endY < -64.0);
    }

    /** A tiny scripted world: optional wall plane and entity point. */
    private static final class ScriptedWorld implements TrajectorySimulator.CollisionSampler {
        private Double wallX;
        private Double entityX;
        private boolean entityHit;

        ScriptedWorld blockAt(double x) {
            this.wallX = x;
            return this;
        }

        ScriptedWorld entityAt(double x) {
            this.entityX = x;
            return this;
        }

        @Override
        public double[] blockHit(double x1, double y1, double z1, double x2, double y2, double z2) {
            if (wallX == null) return null;
            if (x1 < wallX && x2 >= wallX) {
                return new double[]{wallX, y2, z2};
            }
            return null;
        }

        @Override
        public double[] entityHit(double x1, double y1, double z1, double x2, double y2, double z2) {
            if (entityX == null || entityHit) return null;
            if (x1 < entityX && x2 >= entityX) {
                entityHit = true;
                return new double[]{entityX, y2, z2};
            }
            return null;
        }
    }
}
