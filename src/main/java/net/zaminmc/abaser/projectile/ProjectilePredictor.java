package net.zaminmc.abaser.projectile;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.init.Items;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.EntityLivingBase;

import java.util.ArrayList;
import java.util.List;

/**
 * The Minecraft adapter for the trajectory simulator: live projectiles
 * (mode A) and the local bow draw (mode B) become one prediction per frame.
 *
 * Block collisions go through {@link net.minecraft.world.World#rayTraceBlocks},
 * entity collisions through an AABB sweep over the tracked players with the
 * projectile's effective hit margin — the same information the vanilla
 * projectile code uses, read fresh every frame.
 */
public final class ProjectilePredictor {

    /** Effective hit margin for entity collisions (vanilla uses the
     *  projectile's 0.25-0.5 box plus the target's box; a slightly generous
     *  margin keeps the visual marker honest). */
    private static final double ENTITY_HIT_MARGIN = 0.3;

    /** The current frame's predictions, rebuilt once per render pass. */
    public static final class Prediction {
        public TrajectorySimulator.Kind kind;
        public TrajectorySimulator.Result result;
        public int sourceEntityId;   // mode A: the live projectile; 0 = pre-fire
    }

    public final List<Prediction> predictions = new ArrayList<Prediction>();

    private final CollisionWorld world = new CollisionWorld();

    /** Rebuilds the frame's predictions (called once per render pass). */
    public void build(Minecraft mc, float partialTicks) {
        predictions.clear();
        if (mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        if (net.zaminmc.abaser.core.config.ConfigCache.projLiveTracking) {
            collectLiveProjectiles(mc);
        }
        if (net.zaminmc.abaser.core.config.ConfigCache.projPrefire) {
            predictBowDraw(mc, partialTicks);
        }
    }

    // ------------------------------------------------------------------ mode A

    private void collectLiveProjectiles(Minecraft mc) {
        for (Object o : mc.theWorld.loadedEntityList) {
            TrajectorySimulator.Kind kind = kindOf(o);
            if (kind == null) {
                continue;
            }
            Entity e = (Entity) o;
            if (e.isDead) {
                continue;
            }
            TrajectorySimulator.State start = new TrajectorySimulator.State(
                    e.posX, e.posY, e.posZ, e.motionX, e.motionY, e.motionZ);
            TrajectorySimulator.Result result = TrajectorySimulator.simulate(kind, start, world);
            if (result.points.size() < 2) {
                continue;
            }
            Prediction p = new Prediction();
            p.kind = kind;
            p.result = result;
            p.sourceEntityId = e.getEntityId();
            predictions.add(p);
        }
    }

    /** The supported projectile classes; null for everything else. */
    public static TrajectorySimulator.Kind kindOf(Object entity) {
        if (entity instanceof EntityArrow) return TrajectorySimulator.Kind.ARROW;
        if (entity instanceof EntitySnowball) return TrajectorySimulator.Kind.SNOWBALL;
        if (entity instanceof EntityEgg) return TrajectorySimulator.Kind.EGG;
        if (entity instanceof EntityEnderPearl) return TrajectorySimulator.Kind.ENDER_PEARL;
        if (entity instanceof EntityPotion) return TrajectorySimulator.Kind.SPLASH_POTION;
        if (entity instanceof EntityFishHook) return TrajectorySimulator.Kind.FISHING_BOBBER;
        return null;
    }

    // ------------------------------------------------------------------ mode B

    private void predictBowDraw(Minecraft mc, float partialTicks) {
        EntityPlayerSP self = mc.thePlayer;
        if (!self.isUsingItem()) {
            return;
        }
        ItemStack inUse = self.getItemInUse();
        if (inUse == null || inUse.getItem() != Items.bow) {
            return;
        }
        int charge = self.getItemInUseDuration();
        if (!TrajectorySimulator.bowCanFire(charge)) {
            return;
        }
        float yaw = self.rotationYaw;
        float pitch = self.rotationPitch;
        double eyeX = self.lastTickPosX + (self.posX - self.lastTickPosX) * partialTicks;
        double eyeY = self.lastTickPosY + (self.posY - self.lastTickPosY) * partialTicks + self.getEyeHeight();
        double eyeZ = self.lastTickPosZ + (self.posZ - self.lastTickPosZ) * partialTicks;
        TrajectorySimulator.State start = TrajectorySimulator.arrowLaunch(eyeX, eyeY, eyeZ, yaw, pitch, charge);
        TrajectorySimulator.Result result = TrajectorySimulator.simulate(TrajectorySimulator.Kind.ARROW, start, world);
        if (result.points.size() < 2) {
            return;
        }
        Prediction p = new Prediction();
        p.kind = TrajectorySimulator.Kind.ARROW;
        p.result = result;
        p.sourceEntityId = 0;
        predictions.add(p);
    }

    /** Local throwable pre-fire (snowballs/eggs/pearls/potions in hand). */
    public void predictHeldThrowable(Minecraft mc, float partialTicks) {
        EntityPlayerSP self = mc.thePlayer;
        ItemStack held = self.getHeldItem();
        if (held == null || self.isUsingItem() || mc.currentScreen != null) {
            return;
        }
        TrajectorySimulator.Kind kind = kindOfItem(held.getItem());
        if (kind == null) {
            return;
        }
        double eyeX = self.lastTickPosX + (self.posX - self.lastTickPosX) * partialTicks;
        double eyeY = self.lastTickPosY + (self.posY - self.lastTickPosY) * partialTicks + self.getEyeHeight();
        double eyeZ = self.lastTickPosZ + (self.posZ - self.lastTickPosZ) * partialTicks;
        TrajectorySimulator.State start = TrajectorySimulator.throwableLaunch(eyeX, eyeY, eyeZ,
                self.rotationYaw, self.rotationPitch);
        TrajectorySimulator.Result result = TrajectorySimulator.simulate(kind, start, world);
        if (result.points.size() < 2) {
            return;
        }
        Prediction p = new Prediction();
        p.kind = kind;
        p.result = result;
        p.sourceEntityId = 0;
        predictions.add(p);
    }

    private static TrajectorySimulator.Kind kindOfItem(net.minecraft.item.Item item) {
        if (item == Items.snowball) return TrajectorySimulator.Kind.SNOWBALL;
        if (item == Items.egg) return TrajectorySimulator.Kind.EGG;
        if (item == Items.ender_pearl) return TrajectorySimulator.Kind.ENDER_PEARL;
        if (item == Items.potionitem) return TrajectorySimulator.Kind.SPLASH_POTION;
        return null;
    }

    // ------------------------------------------------------------------ collisions

    /** The 1.8.9 world through the two ray casts the simulator needs. */
    private final class CollisionWorld implements TrajectorySimulator.CollisionSampler {

        @Override
        public double[] blockHit(double x1, double y1, double z1, double x2, double y2, double z2) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.theWorld == null) return null;
            Vec3 from = new Vec3(x1, y1, z1);
            Vec3 to = new Vec3(x2, y2, z2);
            MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(
                    from, to, false, true, false);
            if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
                return null;
            }
            return new double[]{hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord};
        }

        @Override
        public double[] entityHit(double x1, double y1, double z1, double x2, double y2, double z2) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.theWorld == null || mc.thePlayer == null) return null;
            double bestT = Double.MAX_VALUE;
            double[] best = null;
            for (Object o : mc.theWorld.playerEntities) {
                if (!(o instanceof EntityLivingBase)) continue;
                EntityLivingBase target = (EntityLivingBase) o;
                if (target.isDead || target == mc.thePlayer) continue;
                AxisAlignedBB box = target.getEntityBoundingBox().expand(
                        ENTITY_HIT_MARGIN, ENTITY_HIT_MARGIN, ENTITY_HIT_MARGIN);
                double t = sweep(box, x1, y1, z1, x2, y2, z2);
                if (t >= 0.0 && t < bestT) {
                    bestT = t;
                    best = new double[]{
                            x1 + (x2 - x1) * t,
                            y1 + (y2 - y1) * t,
                            z1 + (z2 - z1) * t};
                }
            }
            return best;
        }

        /** Ray/AABB entry fraction in [0,1], or -1 when the segment misses. */
        private double sweep(AxisAlignedBB box, double x1, double y1, double z1, double x2, double y2, double z2) {
            double dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
            double tMin = 0.0;
            double tMax = 1.0;

            double[][] axes = {
                    {x1, dx, box.minX, box.maxX},
                    {y1, dy, box.minY, box.maxY},
                    {z1, dz, box.minZ, box.maxZ},
            };
            for (int i = 0; i < axes.length; i++) {
                double origin = axes[i][0];
                double dir = axes[i][1];
                double min = axes[i][2];
                double max = axes[i][3];
                if (Math.abs(dir) < 1.0E-7) {
                    if (origin < min || origin > max) return -1.0;
                    continue;
                }
                double t0 = (min - origin) / dir;
                double t1 = (max - origin) / dir;
                if (t0 > t1) {
                    double tmp = t0;
                    t0 = t1;
                    t1 = tmp;
                }
                tMin = Math.max(tMin, t0);
                tMax = Math.min(tMax, t1);
                if (tMin > tMax) return -1.0;
            }
            return tMin;
        }
    }
}
