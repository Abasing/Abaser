package net.zaminmc.abaser.projectile;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.8.9 projectile physics, distilled from the vanilla implementations
 * (EntityArrow / EntityThrowable / EntityFishHook) into pure, testable
 * stepping. One {@link #step} call advances one game tick.
 *
 *   arrow          drag 0.99, gravity 0.05, launch speed draw(<=1.0)*2.0
 *   throwables     drag 0.99, gravity 0.03, launch speed 1.5
 *   fishing bobber drag 0.92, gravity 0.04 (approximation: bobbers also
 *                  interact with fish/water — never simulated here)
 *
 * The simulation is a client-side estimate: servers can correct projectile
 * motion at any time, so the renderer presents this as a prediction, never
 * as certainty.
 */
public final class TrajectorySimulator {

    /** How many ticks a simulation runs at most (arrows despawn ~1200, but
     *  trajectories resolve within a screenful of flight). */
    public static final int MAX_TICKS = 240;

    public enum Kind { ARROW, SNOWBALL, EGG, ENDER_PEARL, SPLASH_POTION, FISHING_BOBBER, OTHER }

    /** One integration state (position + motion, blocks and blocks/tick). */
    public static final class State {
        public double x, y, z;
        public double mx, my, mz;

        public State(double x, double y, double z, double mx, double my, double mz) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.mx = mx;
            this.my = my;
            this.mz = mz;
        }
    }

    /** A finished prediction: sampled points, terminal position and outcome. */
    public static final class Result {
        public final List<double[]> points = new ArrayList<double[]>();
        public double endX, endY, endZ;
        public boolean hitBlock;
        public boolean hitEntity;
        public int ticks;
        public double flightDistance;
    }

    /** The world asks the adapter (block/entity ray casts happen there). */
    public interface CollisionSampler {
        /** First block face between the two points, or null. */
        double[] blockHit(double x1, double y1, double z1, double x2, double y2, double z2);

        /** First player/entity box between the two points (expanded by the
         *  projectile's hit margin), or null. */
        double[] entityHit(double x1, double y1, double z1, double x2, double y2, double z2);
    }

    private TrajectorySimulator() {
    }

    /** One tick of physics for the given kind (drag -> gravity -> motion). */
    public static void step(Kind kind, State s) {
        double drag = drag(kind);
        s.mx *= drag;
        s.my *= drag;
        s.mz *= drag;
        s.my -= gravity(kind);
        s.x += s.mx;
        s.y += s.my;
        s.z += s.mz;
    }

    public static double drag(Kind kind) {
        switch (kind) {
            case ARROW: return 0.99;
            case FISHING_BOBBER: return 0.92;
            case OTHER: return 0.99;
            default: return 0.99;   // EntityThrowable drag
        }
    }

    public static double gravity(Kind kind) {
        switch (kind) {
            case ARROW: return 0.05;
            case FISHING_BOBBER: return 0.04;
            default: return 0.03;   // EntityThrowable gravity
        }
    }

    /**
     * The bow charge curve, byte-verified against 1.8.9 ItemBow:
     * f = charge/20; f = (f*f + 2f)/3; clamped to 1.0 — and the release
     * velocity is f * 2.0 blocks/tick (the constructor multiplier).
     */
    public static double bowVelocity(int chargeTicks) {
        double f = chargeTicks / 20.0;
        f = (f * f + f * 2.0) / 3.0;
        if (f > 1.0) f = 1.0;
        return f * 2.0;
    }

    /** Arrows below 0.1 charge never fire (ItemBow's release gate). */
    public static boolean bowCanFire(int chargeTicks) {
        double f = chargeTicks / 20.0;
        f = (f * f + f * 2.0) / 3.0;
        return f >= 0.1;
    }

    /**
     * Simulates from {@code start} until a collision, expiry or the tick
     * cap. Points are sampled once per tick; the terminal position is the
     * first collision point when one is found.
     */
    public static Result simulate(Kind kind, State start, CollisionSampler world) {
        Result result = new Result();
        State s = new State(start.x, start.y, start.z, start.mx, start.my, start.mz);
        result.points.add(new double[]{s.x, s.y, s.z});
        for (int tick = 0; tick < MAX_TICKS; tick++) {
            double px = s.x, py = s.y, pz = s.z;
            step(kind, s);
            result.ticks = tick + 1;
            result.flightDistance += Math.sqrt(
                    (s.x - px) * (s.x - px) + (s.y - py) * (s.y - py) + (s.z - pz) * (s.z - pz));

            double[] entity = world == null ? null : world.entityHit(px, py, pz, s.x, s.y, s.z);
            if (entity != null) {
                result.hitEntity = true;
                result.endX = entity[0];
                result.endY = entity[1];
                result.endZ = entity[2];
                result.points.add(new double[]{result.endX, result.endY, result.endZ});
                return result;
            }
            double[] block = world == null ? null : world.blockHit(px, py, pz, s.x, s.y, s.z);
            if (block != null) {
                result.hitBlock = true;
                result.endX = block[0];
                result.endY = block[1];
                result.endZ = block[2];
                result.points.add(new double[]{result.endX, result.endY, result.endZ});
                return result;
            }
            result.points.add(new double[]{s.x, s.y, s.z});
            // fell out of the world or came effectively to rest
            if (s.y < -64.0) {
                result.endX = s.x;
                result.endY = s.y;
                result.endZ = s.z;
                return result;
            }
        }
        result.endX = s.x;
        result.endY = s.y;
        result.endZ = s.z;
        return result;
    }

    /**
     * The 1.8.9 arrow launch model: heading = normalize(look + 0.2*speed up)
     * scaled to the draw velocity (EntityArrow's shooter ctor + setThrowableHeading).
     */
    public static State arrowLaunch(double eyeX, double eyeY, double eyeZ,
                                    float yaw, float pitch, int chargeTicks) {
        double vx = -Math.sin(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch));
        double vy = -Math.sin(Math.toRadians(pitch));
        double vz = Math.cos(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch));
        double speed = bowVelocity(chargeTicks);
        double hx = vx;
        double hy = vy + speed * 0.2;
        double hz = vz;
        double len = Math.sqrt(hx * hx + hy * hy + hz * hz);
        if (len > 0.0) {
            hx /= len;
            hy /= len;
            hz /= len;
        }
        // launch position: eye nudged back along the view (0.16) and down 0.1
        double ox = eyeX - Math.cos(Math.toRadians(yaw)) * 0.16;
        double oy = eyeY - 0.1;
        double oz = eyeZ - Math.sin(Math.toRadians(yaw)) * 0.16;
        return new State(ox, oy, oz, hx * speed, hy * speed, hz * speed);
    }

    /** Throwables: straight-line heading from the eye, speed 1.5, no bias. */
    public static State throwableLaunch(double eyeX, double eyeY, double eyeZ,
                                        float yaw, float pitch) {
        double vx = -Math.sin(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch));
        double vy = -Math.sin(Math.toRadians(pitch));
        double vz = Math.cos(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch));
        double speed = 1.5;
        double ox = eyeX - Math.cos(Math.toRadians(yaw)) * 0.16;
        double oy = eyeY - 0.1;
        double oz = eyeZ - Math.sin(Math.toRadians(yaw)) * 0.16;
        return new State(ox, oy, oz, vx * speed, vy * speed, vz * speed);
    }
}
