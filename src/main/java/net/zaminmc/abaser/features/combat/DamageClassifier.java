package net.zaminmc.abaser.features.combat;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.util.DamageSource;

/**
 * Incoming-damage classification (plan §4.1.7).
 *
 * Environment/mob damage is never combat (prevents fall-damage false
 * positives). Ambiguous sources are conservative: non-PvP unless corroborated
 * by the caller (recent melee exchange / nearby hostile projectile).
 */
public final class DamageClassifier {

    public enum Verdict { PVP_DIRECT, PVP_PROJECTILE, ENVIRONMENT, MOB, AMBIGUOUS }

    private static final String[] ENVIRONMENT_TYPES = {
            "fall", "lava", "inFire", "onFire", "fireTick", "drown", "starve", "cactus",
            "inWall", "void", "flyIntoWall", "magic", "wither", "hotFloor", "indirectMagic",
            "outOfWorld", "anvil", "fallingBlock"
    };

    public Verdict classifySelfSource(DamageSource source) {
        if (source == null) {
            return Verdict.AMBIGUOUS;
        }
        String type = source.damageType == null ? "" : source.damageType;

        // player-owned projectile first (arrow shooter / throwable thrower)
        if (source.getEntity() != null) {
            Entity attacker = source.getEntity();
            if (attacker instanceof EntityArrow) {
                Entity shooter = ((EntityArrow) attacker).shootingEntity;
                if (shooter instanceof EntityPlayer) {
                    return Verdict.PVP_PROJECTILE;
                }
                return Verdict.AMBIGUOUS;
            }
            if (attacker instanceof EntityThrowable) {
                EntityLivingBase thrower = ((EntityThrowable) attacker).getThrower();
                if (thrower instanceof EntityPlayer) {
                    return Verdict.PVP_PROJECTILE;
                }
                return Verdict.AMBIGUOUS;
            }
        }
        // direct player attacker
        if (source.getEntity() instanceof EntityPlayer) {
            return Verdict.PVP_DIRECT;
        }
        // mob attacker
        if (source.getEntity() instanceof EntityLivingBase) {
            return Verdict.MOB;
        }
        for (String env : ENVIRONMENT_TYPES) {
            if (env.equals(type)) {
                return Verdict.ENVIRONMENT;
            }
        }
        return Verdict.AMBIGUOUS;
    }

    /** §4.1.7: ambiguous + corroboration -> PvP (MEDIUM); else generic. */
    public static boolean ambiguousResolvesToPvp(boolean recentMeleeOrProjectileEvidence, boolean hostileProjectileNearby) {
        return recentMeleeOrProjectileEvidence || hostileProjectileNearby;
    }
}
