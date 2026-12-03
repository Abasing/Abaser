package net.zaminmc.abaser.features.combat;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityThrowable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Projectile flight tracking (plan §4.1.3) — one single pass over
 * world.loadedEntityList per tick (shared: launch detection, impact
 * classification, hostile-proximity hints — §5.4 budget).
 *
 * OWNED projectiles (shooter == local player): full trajectory tracking.
 * HOSTILE projectiles (other players' — arrows/snowballs/eggs): tracked only
 * while within the incoming-proximity radius, purely as attribution hints.
 */
public final class ProjectileTracker {

    /** One observation produced by a scan pass. */
    public static final class Observation {
        public enum Kind { LAUNCH, ENTITY_HIT, BLOCK_HIT, VANISH_LAG, MISS_EXPIRED }

        public final Kind kind;
        public final TrackedProjectile track;

        Observation(Kind kind, TrackedProjectile track) {
            this.kind = kind;
            this.track = track;
        }
    }

    private static final int MAX_LIVE = 32;        // §5.4 bounded
    private static final int MAX_AGE_TICKS = 200;  // §4.1.3 expiry
    private static final double PROXIMITY_BLOCKS = 8.0;
    private static final double LAG_JUMP_BLOCKS = 32.0; // §4.1.4 lag guard
    private static final double MOTION_EPSILON = 0.05;

    private final Map<Integer, TrackedProjectile> live = new HashMap<Integer, TrackedProjectile>();

    /** Single-pass scan; returns the observations for this tick. */
    public List<Observation> scan(WorldClient world, Minecraft mc, int nowTick) {
        List<Observation> out = new ArrayList<Observation>(2);
        if (world == null || mc.thePlayer == null) {
            return out;
        }
        int selfId = mc.thePlayer.getEntityId();

        List<Entity> entities = world.getLoadedEntityList();
        for (int i = 0; i < entities.size(); i++) {
            Entity e = entities.get(i);
            if (!(e instanceof EntityArrow) && !(e instanceof EntityThrowable)) {
                continue;
            }
            if (e.isDead) {
                continue; // death handled below via the tracked record
            }
            int id = e.getEntityId();
            TrackedProjectile track = live.get(id);
            if (track == null) {
                // launch detection + hostile proximity admission
                int owner = ownerId(e);
                boolean owned = owner == selfId;
                boolean hostileNear = owner != 0 && owner != selfId
                        && e.getDistanceToEntity(mc.thePlayer) <= PROXIMITY_BLOCKS;
                if (!owned && !hostileNear) {
                    continue;
                }
                if (live.size() >= MAX_LIVE) {
                    evictOldest();
                }
                track = new TrackedProjectile(id, TrackedProjectile.typeOf(e), owner, owned,
                        nowTick, nowTick + MAX_AGE_TICKS);
                live.put(id, track);
                if (owned) {
                    out.add(new Observation(Observation.Kind.LAUNCH, track));
                }
            }
            // sample + lag guard
            if (track.hasSamples(1)) {
                float lx = track.sampleX(track.sampleCount() - 1);
                float ly = track.sampleY(track.sampleCount() - 1);
                float lz = track.sampleZ(track.sampleCount() - 1);
                if (ImpactClassifier.isLagJump(lx, ly, lz, e.posX, e.posY, e.posZ, LAG_JUMP_BLOCKS)) {
                    track.state = TrackedProjectile.State.LAG_JUMP;
                    track.impactNote = "position jump > " + LAG_JUMP_BLOCKS + " blocks";
                    live.remove(id);
                    out.add(new Observation(Observation.Kind.VANISH_LAG, track));
                    continue;
                }
            }
            track.sample(e.posX, e.posY, e.posZ, e.motionX, e.motionY, e.motionZ);
        }

        // classify tracked projectiles that died/vanished/stopped this pass
        Iterator<Map.Entry<Integer, TrackedProjectile>> it = live.entrySet().iterator();
        while (it.hasNext()) {
            TrackedProjectile t = it.next().getValue();
            Entity current = world.getEntityByID(t.entityId);
            boolean gone = current == null || current.isDead;
            boolean stopped = current != null && !current.isDead
                    && Math.sqrt(current.motionX * current.motionX + current.motionY * current.motionY
                    + current.motionZ * current.motionZ) < MOTION_EPSILON
                    && t.state == TrackedProjectile.State.FLYING;
            if (gone || stopped) {
                if (t.ownedByLocalPlayer) {
                    classify(t, world, mc, nowTick);
                    if (t.state == TrackedProjectile.State.ENTITY_HIT) {
                        out.add(new Observation(Observation.Kind.ENTITY_HIT, t));
                    } else if (t.state == TrackedProjectile.State.BLOCK_HIT) {
                        out.add(new Observation(Observation.Kind.BLOCK_HIT, t));
                    }
                }
                it.remove();
                continue;
            }
            if (nowTick > t.expiryTick) {
                if (t.ownedByLocalPlayer) {
                    out.add(new Observation(Observation.Kind.MISS_EXPIRED, t));
                }
                it.remove();
            }
        }
        return out;
    }

    private void classify(TrackedProjectile t, WorldClient world, Minecraft mc, int nowTick) {
        // nearest OTHER player to the last sampled position
        Entity nearest = null;
        double nearestDist = Double.MAX_VALUE;
        List<Entity> entities = world.getLoadedEntityList();
        float x = t.sampleX(t.sampleCount() - 1);
        float y = t.sampleY(t.sampleCount() - 1);
        float z = t.sampleZ(t.sampleCount() - 1);
        for (int i = 0; i < entities.size(); i++) {
            Entity e = entities.get(i);
            if (!(e instanceof EntityPlayer) || e.getEntityId() == mc.thePlayer.getEntityId()) {
                continue;
            }
            double d = ImpactClassifier.distanceTo(e, x, y, z);
            if (d < nearestDist) {
                nearestDist = d;
                nearest = e;
            }
        }
        ImpactClassifier.Context ctx = new ImpactClassifier.Context(
                nearest == null ? 0 : nearest.getEntityId(), nearestDist,
                nearest == null ? 0 : ((EntityPlayer) nearest).hurtTime);
        ImpactClassifier.classifyVanishOrStop(t, ctx);
    }

    private int ownerId(Entity e) {
        if (e instanceof EntityArrow) {
            Entity shooter = ((EntityArrow) e).shootingEntity;
            return shooter == null ? 0 : shooter.getEntityId();
        }
        if (e instanceof EntityThrowable) {
            net.minecraft.entity.EntityLivingBase thrower = ((EntityThrowable) e).getThrower();
            return thrower == null ? 0 : thrower.getEntityId();
        }
        return 0;
    }

    private void evictOldest() {
        Integer oldestKey = null;
        int oldest = Integer.MAX_VALUE;
        for (Map.Entry<Integer, TrackedProjectile> entry : live.entrySet()) {
            if (entry.getValue().spawnTick < oldest) {
                oldest = entry.getValue().spawnTick;
                oldestKey = entry.getKey();
            }
        }
        if (oldestKey != null) {
            AspDebugger.log("PROJECTILE: evicting oldest track (cap " + MAX_LIVE + ")");
            live.remove(oldestKey);
        }
    }

    /** Any tracked hostile (other-player) projectile currently near the local player? */
    public boolean isHostileNearby() {
        for (TrackedProjectile t : live.values()) {
            if (!t.ownedByLocalPlayer && t.state == TrackedProjectile.State.FLYING) {
                return true;
            }
        }
        return false;
    }

    public int liveCount() {
        return live.size();
    }
}
