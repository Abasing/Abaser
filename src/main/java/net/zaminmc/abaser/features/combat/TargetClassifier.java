package net.zaminmc.abaser.features.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Target classification (plan §4.1.6).
 *
 * PvP relevance: players only. NPCs are indistinguishable from players
 * client-side on 1.8.8 (R6) — this classifier is the single extension point
 * if evidence later demands it.
 */
public final class TargetClassifier {

    public enum Kind { LOCAL, OTHER_PLAYER, LIVING_NON_PLAYER, NON_LIVING, UNKNOWN }

    private final Minecraft mc;

    public TargetClassifier(Minecraft mc) {
        this.mc = mc;
    }

    public Kind classify(Entity target) {
        if (target == null) {
            return Kind.UNKNOWN;
        }
        if (mc.thePlayer != null && target.getEntityId() == mc.thePlayer.getEntityId()) {
            return Kind.LOCAL;
        }
        if (target instanceof EntityPlayer) {
            return Kind.OTHER_PLAYER; // EntityOtherPlayerMP on real servers; NPCs too (R6)
        }
        if (target instanceof net.minecraft.entity.EntityLivingBase) {
            return Kind.LIVING_NON_PLAYER;
        }
        return Kind.NON_LIVING;
    }

    /** The only PvP-relevant target class. */
    public static boolean isCombatRelevant(Kind kind) {
        return kind == Kind.OTHER_PLAYER;
    }
}
