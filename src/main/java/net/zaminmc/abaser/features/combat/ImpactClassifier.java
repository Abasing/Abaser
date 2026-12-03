package net.zaminmc.abaser.features.combat;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Impact classification heuristics (plan §4.1.4) — pure decisions over the
 * tracked record plus a small world-context snapshot supplied by the scanner.
 */
public final class ImpactClassifier {

    /** World context for one classification pass. */
    public static final class Context {
        /** Nearest other player id to the projectile's last position (0 = none). */
        public final int nearestPlayerId;
        /** Distance (blocks) to that player's center. */
        public final double nearestPlayerDistance;
        /** That player's hurtTime at this tick (0 = not hurt). */
        public final int nearestPlayerHurtTime;

        public Context(int nearestPlayerId, double nearestPlayerDistance, int nearestPlayerHurtTime) {
            this.nearestPlayerId = nearestPlayerId;
            this.nearestPlayerDistance = nearestPlayerDistance;
            this.nearestPlayerHurtTime = nearestPlayerHurtTime;
        }
    }

    /**
     * Verdict for a projectile whose entity just became dead/vanished or
     * stopped moving. Caller supplies the context of the nearest player.
     */
    public static void classifyVanishOrStop(TrackedProjectile track, Context ctx) {
        if (ctx.nearestPlayerId != 0 && ctx.nearestPlayerDistance <= 1.5) {
            // died/stopped inside another player's expanded box: entity hit (§4.1.4 row 1)
            boolean hurtCorrelation = ctx.nearestPlayerHurtTime > 0;
            if (track.type == TrackedProjectile.Type.ARROW) {
                track.impactConfidence = hurtCorrelation ? Confidence.HIGH : Confidence.MEDIUM;
            } else {
                // snowball/egg: 0 damage; the impact IS the evidence (§4.1.4)
                track.impactConfidence = Confidence.MEDIUM;
                if (hurtCorrelation) {
                    track.impactConfidence = Confidence.HIGH;
                }
            }
            track.impactTargetId = ctx.nearestPlayerId;
            track.state = TrackedProjectile.State.ENTITY_HIT;
            track.impactNote = "vanish near player " + ctx.nearestPlayerId
                    + " dist=" + String.format("%.2f", ctx.nearestPlayerDistance)
                    + (hurtCorrelation ? " (+hurt)" : "");
            return;
        }
        if (track.motionMagnitude() < 0.05) {
            // stopped at a block face, far from players: miss
            track.state = TrackedProjectile.State.BLOCK_HIT;
            track.impactNote = "stopped far from players (motion=" + String.format("%.3f", track.motionMagnitude()) + ")";
            return;
        }
        track.state = TrackedProjectile.State.VANISHED;
        track.impactNote = "removed without death, no player proximity";
    }

    /** Lag guard (§4.1.4): position jump above the threshold is never a hit. */
    public static boolean isLagJump(float fromX, float fromY, float fromZ, double toX, double toY, double toZ, double thresholdBlocks) {
        double dx = toX - fromX;
        double dy = toY - fromY;
        double dz = toZ - fromZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) > thresholdBlocks;
    }

    /** Utility used by the scanner for EntityPlayer distance. */
    public static double distanceTo(Entity player, double x, double y, double z) {
        double dx = player.posX - x;
        double dy = player.posY - y;
        double dz = player.posZ - z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
