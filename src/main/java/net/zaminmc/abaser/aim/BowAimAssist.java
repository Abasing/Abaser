package net.zaminmc.abaser.aim;

import java.util.HashMap;
import java.util.Map;

import net.zaminmc.abaser.AimAssist;
import net.zaminmc.abaser.AimAssistConfig;
import net.zaminmc.abaser.PeaceList;
import net.zaminmc.abaser.core.dispatch.ClientTickHub;
import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.projectile.TrajectorySimulator;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;

/**
 * The bow mode of Abaser's aim engine — the same camera-steering contract as
 * {@link AimAssist} (it never clicks), with projectile-aware targeting:
 *
 *   - targets are players only, through the same exclusion framework
 *     (peace list, manual exceptions, lock-in, spawn restrictions);
 *   - target velocity is an estimate from client-observed position history
 *     (smoothed) — never server-authoritative future movement;
 *   - the interception point comes from the real 1.8.9 arrow launch model:
 *     the solve iterates flight time, then refines pitch against the actual
 *     simulated trajectory until the closest approach meets the target;
 *   - the turn flows through the existing smoothing/strength application.
 *
 * Only players the client actually tracks can be acquired — a configured
 * maximum distance can never conjure an untracked player.
 */
public final class BowAimAssist {

    /** Keep-target hysteresis, same idea as the melee assist. */
    private static final float KEEP_DISTANCE_PAD = 2.0F;
    private static final float KEEP_FOV_SCALE = 1.25F;
    /** Position history window for the velocity estimate (ticks). */
    private static final int VELOCITY_WINDOW_TICKS = 4;
    private static final int SOLVE_ITERATIONS = 3;

    private final Minecraft mc = Minecraft.getMinecraft();
    private EntityPlayer target;
    private final Map<Integer, TargetHistory> history = new HashMap<Integer, TargetHistory>();

    private static final class TargetHistory {
        double x, y, z;
        double vx, vy, vz;
        int tick;
    }

    public ClientTickHub.TickParticipant tickParticipant() {
        return new ClientTickHub.TickParticipant() {
            @Override public void onClientTick() { onTick(); }
        };
    }

    private void onTick() {
        if (mc.theWorld == null || mc.thePlayer == null) {
            target = null;
            history.clear();
            return;
        }
        AimAssistConfig cfg = AimAssist.cfg;
        if (!cfg.bowEnabled || mc.currentScreen != null || mc.thePlayer.isDead) {
            target = null;
            return;
        }
        if (cfg.spawnBlockAim && AimAssist.inSpawn) {
            target = null;
            return;
        }
        if (cfg.bowRequireDraw && !mc.thePlayer.isUsingItem()) {
            target = null;
            return;
        }
        if (cfg.bowRequireAttack && !mc.gameSettings.keyBindAttack.isKeyDown()) {
            target = null;
            return;
        }
        if (!mc.thePlayer.isUsingItem()) {
            // even with prediction on, steering without a drawn bow is noise
            target = null;
            return;
        }

        updateVelocityHistory();
        updateTarget();
        if (target != null) {
            aimAtIntercept();
        }
    }

    // ------------------------------------------------------------------ targeting

    private void updateTarget() {
        AimAssistConfig cfg = AimAssist.cfg;
        if (target != null && (!cfg.bowSticky || !keepValid(target))) target = null;
        if (target == null) target = acquireTarget();
        if (target != null && cfg.bowStrength > 0.0F) {
            AspDebugger.log("BOW AIM: target=" + target.getName()
                    + " dist=" + (int) mc.thePlayer.getDistanceToEntity(target));
        }
    }

    private boolean keepValid(EntityPlayer p) {
        AimAssistConfig cfg = AimAssist.cfg;
        if (p.isDead || p.worldObj != mc.theWorld || p == mc.thePlayer) return false;
        if (!allowed(p)) return false;
        double distance = mc.thePlayer.getDistanceToEntity(p);
        if (distance > cfg.bowMaxDistance + KEEP_DISTANCE_PAD) return false;
        return AimAssist.instance().isInCone(p, cfg.bowFov * KEEP_FOV_SCALE / 2.0F);
    }

    private EntityPlayer acquireTarget() {
        AimAssistConfig cfg = AimAssist.cfg;
        double closest = cfg.bowMaxDistance;
        EntityPlayer best = null;
        for (Object o : mc.theWorld.playerEntities) {
            if (!(o instanceof EntityPlayer)) continue;
            EntityPlayer p = (EntityPlayer) o;
            if (p == mc.thePlayer || p.isDead) continue;
            if (!allowed(p)) continue;
            double distance = mc.thePlayer.getDistanceToEntity(p);
            if (distance > cfg.bowMaxDistance || distance >= closest) continue;
            if (!AimAssist.instance().isInCone(p, cfg.bowFov / 2.0F)) continue;
            closest = distance;
            best = p;
        }
        return best;
    }

    private boolean allowed(EntityPlayer p) {
        String name = p.getName();
        return AimAssist.lockPass(name) && !AimAssist.isExcepted(name);
    }

    // ------------------------------------------------------------------ velocity estimate

    private void updateVelocityHistory() {
        if (target == null) return;
        int id = target.getEntityId();
        TargetHistory h = history.get(id);
        if (h == null) {
            h = new TargetHistory();
            h.x = target.posX;
            h.y = target.posY;
            h.z = target.posZ;
            h.tick = tickNow();
            history.put(id, h);
            return;
        }
        int dt = tickNow() - h.tick;
        if (dt <= 0) return;
        if (dt >= VELOCITY_WINDOW_TICKS) {
            double vx = (target.posX - h.x) / dt;
            double vy = (target.posY - h.y) / dt;
            double vz = (target.posZ - h.z) / dt;
            double smoothing = 0.5; // EMA: noisy server corrections stay small
            h.vx = h.vx * (1.0 - smoothing) + vx * smoothing;
            h.vy = h.vy * (1.0 - smoothing) + vy * smoothing;
            h.vz = h.vz * (1.0 - smoothing) + vz * smoothing;
            h.x = target.posX;
            h.y = target.posY;
            h.z = target.posZ;
            h.tick = tickNow();
        }
        if (history.size() > 32) {
            history.clear();
        }
    }

    private int tickNow() {
        return mc.thePlayer.ticksExisted;
    }

    // ------------------------------------------------------------------ the solve

    /** Predicted target position after {@code ticks} of estimated motion. */
    public static double[] interceptAfter(TargetHistory h, EntityPlayer target, int ticks, boolean prediction) {
        if (!prediction) {
            return new double[]{target.posX, target.posY + target.getEyeHeight() * 0.7, target.posZ};
        }
        return new double[]{
                target.posX + h.vx * ticks,
                target.posY + target.getEyeHeight() * 0.7 + h.vy * ticks,
                target.posZ + h.vz * ticks};
    }

    /**
     * The interception solve (pure, unit-testable): given the eye position,
     * a predicted target point and the draw strength, returns the yaw/pitch
     * whose simulated arrow passes closest to the point.
     */
    public static float[] solve(double eyeX, double eyeY, double eyeZ,
                                double tx, double ty, double tz, int chargeTicks) {
        double dx = tx - eyeX, dy = ty - eyeY, dz = tz - eyeZ;
        double flat = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(-dy, flat));
        double speed = TrajectorySimulator.bowVelocity(chargeTicks);

        float bestPitch = pitch;
        double bestMiss = Double.MAX_VALUE;
        for (int i = 0; i < SOLVE_ITERATIONS; i++) {
            TrajectorySimulator.State s = TrajectorySimulator.arrowLaunch(eyeX, eyeY, eyeZ, yaw, bestPitch, chargeTicks);
            double miss = Double.MAX_VALUE;
            for (int t = 0; t < 80; t++) {
                TrajectorySimulator.step(TrajectorySimulator.Kind.ARROW, s);
                double m = dist(s.x, s.y, s.z, tx, ty, tz);
                if (m < miss) {
                    miss = m;
                } else {
                    break; // past the closest approach
                }
            }
            if (miss < bestMiss) {
                bestMiss = miss;
                // refine pitch toward the target by the vertical miss fraction
                double dyMiss = ty - s.y;
                float correction = (float) Math.toDegrees(Math.atan2(dyMiss, Math.max(1.0, flat)));
                bestPitch = MathHelper.wrapAngleTo180_float(bestPitch + correction);
            } else {
                break;
            }
        }
        return new float[]{yaw, bestPitch};
    }

    private static double dist(double x1, double y1, double z1, double x2, double y2, double z2) {
        double dx = x1 - x2, dy = y1 - y2, dz = z1 - z2;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // ------------------------------------------------------------------ steering

    private void aimAtIntercept() {
        AimAssistConfig cfg = AimAssist.cfg;
        int charge = mc.thePlayer.getItemInUseDuration();
        TargetHistory h = history.get(target.getEntityId());
        if (h == null) {
            h = new TargetHistory();
            h.x = target.posX;
            h.y = target.posY;
            h.z = target.posZ;
        }
        double speed = TrajectorySimulator.bowVelocity(charge);
        int leadTicks = (int) Math.max(1.0, mc.thePlayer.getDistanceToEntity(target) / Math.max(0.1, speed));
        // the prediction horizon caps the lead so jittered velocity estimates
        // cannot throw the aim arbitrarily far ahead of the target
        leadTicks = Math.max(1, Math.min(cfg.bowPredictionHorizonTicks, leadTicks));
        double[] aim = interceptAfter(h, target, leadTicks, cfg.bowPrediction);
        double eyeX = mc.thePlayer.posX;
        double eyeY = mc.thePlayer.posY + mc.thePlayer.getEyeHeight();
        double eyeZ = mc.thePlayer.posZ;
        float[] want = solve(eyeX, eyeY, eyeZ, aim[0], aim[1], aim[2], charge);

        float yawDiff = MathHelper.wrapAngleTo180_float(want[0] - mc.thePlayer.rotationYaw);
        float pitchDiff = MathHelper.wrapAngleTo180_float(want[1] - mc.thePlayer.rotationPitch);
        yawDiff *= cfg.bowSmoothFactor;
        pitchDiff *= cfg.bowSmoothFactor;
        float stepYaw = yawDiff * cfg.bowStrength * cfg.bowHorizontalStrength;
        float stepPitch = pitchDiff * cfg.bowStrength * cfg.bowVerticalStrength;

        if (!cfg.silent) {
            mc.thePlayer.rotationYaw += stepYaw;
            mc.thePlayer.rotationPitch += stepPitch;
        } else {
            mc.thePlayer.setAngles(stepYaw / 0.15F, -stepPitch / 0.15F);
        }
    }
}
