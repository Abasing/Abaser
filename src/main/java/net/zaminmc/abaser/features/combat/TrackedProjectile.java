package net.zaminmc.abaser.features.combat;

import net.minecraft.entity.Entity;

/**
 * Per-projectile flight record (plan §4.1.3, spec §7) — bounded memory:
 * ring buffer of last N positions, no entity reference retained beyond the
 * scan pass (the entity id is kept; the Entity itself is looked up fresh each
 * tick from the live world and never cached).
 */
public final class TrackedProjectile {

    public enum Type { ARROW, SNOWBALL, EGG, OTHER }

    public enum State { FLYING, ENTITY_HIT, BLOCK_HIT, VANISHED, EXPIRED, LAG_JUMP }

    public final int entityId;
    public final Type type;
    /** Owner id: local player id = OWNED; other player id = hostile hint. */
    public final int ownerId;
    public final boolean ownedByLocalPlayer;
    public final int spawnTick;
    public final int expiryTick;

    public State state = State.FLYING;
    /** Nearest other player at impact classification time (0 = none). */
    public int impactTargetId;
    public Confidence impactConfidence = Confidence.LOW;
    /** Last impact reason (debug). */
    public String impactNote = "";

    // ring buffer: up to SAMPLES positions (x,y,z triples)
    private static final int SAMPLES = 8;
    private final float[] xs = new float[SAMPLES];
    private final float[] ys = new float[SAMPLES];
    private final float[] zs = new float[SAMPLES];
    private int sampleCount;
    private int sampleHead;

    private double lastMotionX;
    private double lastMotionY;
    private double lastMotionZ;

    public TrackedProjectile(int entityId, Type type, int ownerId, boolean ownedByLocalPlayer, int spawnTick, int expiryTick) {
        this.entityId = entityId;
        this.type = type;
        this.ownerId = ownerId;
        this.ownedByLocalPlayer = ownedByLocalPlayer;
        this.spawnTick = spawnTick;
        this.expiryTick = expiryTick;
    }

    public static Type typeOf(Entity entity) {
        if (entity instanceof net.minecraft.entity.projectile.EntityArrow) {
            return Type.ARROW;
        }
        if (entity instanceof net.minecraft.entity.projectile.EntitySnowball) {
            return Type.SNOWBALL;
        }
        if (entity instanceof net.minecraft.entity.projectile.EntityEgg) {
            return Type.EGG;
        }
        return Type.OTHER;
    }

    public void sample(double x, double y, double z, double motionX, double motionY, double motionZ) {
        xs[sampleHead] = (float) x;
        ys[sampleHead] = (float) y;
        zs[sampleHead] = (float) z;
        sampleHead = (sampleHead + 1) % SAMPLES;
        if (sampleCount < SAMPLES) {
            sampleCount++;
        }
        this.lastMotionX = motionX;
        this.lastMotionY = motionY;
        this.lastMotionZ = motionZ;
    }

    public int sampleCount() {
        return sampleCount;
    }

    /** Position at index 0 = oldest retained, count-1 = newest (ring order). */
    public float sampleX(int i) {
        return xs[index(i)];
    }

    public float sampleY(int i) {
        return ys[index(i)];
    }

    public float sampleZ(int i) {
        return zs[index(i)];
    }

    private int index(int i) {
        int start = (sampleHead - sampleCount + SAMPLES) % SAMPLES;
        return (start + i) % SAMPLES;
    }

    public double motionMagnitude() {
        return Math.sqrt(lastMotionX * lastMotionX + lastMotionY * lastMotionY + lastMotionZ * lastMotionZ);
    }

    public boolean hasSamples(int n) {
        return sampleCount >= n;
    }
}
