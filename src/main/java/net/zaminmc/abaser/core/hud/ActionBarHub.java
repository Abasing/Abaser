package net.zaminmc.abaser.core.hud;

import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.features.combat.CombatTracker;
import net.zaminmc.abaser.features.heal.HealFeature;
import net.zaminmc.abaser.util.TickMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

/**
 * Action bar composer (plan §4.9, fixes C1).
 *
 * Preserved format:
 *   §cIn Combat§7: §c<ceil s>s  §8|  §aHeal Charge: READY
 *   §aOut of Combat              §8|  §7Heal Charge: <ceil s>s
 *
 * - ceil everywhere: a running timer never displays 0s;
 * - the composed string is cached and only rebuilt when a segment changes
 *   (no per-tick string building);
 * - re-sent at most every 40 ticks as a keepalive so the bar stays visible
 *   between changes (vanilla times the record display out);
 * - users can hand the action bar to the server: hud.actionBar.enabled=false.
 */
public final class ActionBarHub {

    private static final int RESEND_INTERVAL_TICKS = 40;

    private final Minecraft mc;
    private final CombatTracker tracker;
    private final HealFeature heal;

    private String cached;
    private int sinceLastSend = RESEND_INTERVAL_TICKS;

    public ActionBarHub(Minecraft mc, CombatTracker tracker, HealFeature heal) {
        this.mc = mc;
        this.tracker = tracker;
        this.heal = heal;
    }

    /** Called from the tick hub (last participant). */
    public void render(EntityPlayerSP player) {
        sinceLastSend++;
        if (player == null || mc.theWorld == null || !ConfigCache.hudActionBarEnabled) {
            return;
        }

        String combatSegment;
        if (tracker.isInCombat()) {
            combatSegment = String.format(
                    "\u00a7cIn Combat\u00a77: \u00a7c%ds", TickMath.ceilSecondsAtLeastOne(tracker.getRemainingTicks()));
        } else {
            combatSegment = "\u00a7aOut of Combat";
        }

        String healSegment;
        if (heal.isAutoFlashing()) {
            healSegment = "\u00a7bHeal Charge: Auto Used";
        } else if (heal.cooldownReady()) {
            healSegment = "\u00a7aHeal Charge: READY";
        } else {
            healSegment = String.format(
                    "\u00a77Heal Charge: %ds", TickMath.ceilSecondsAtLeastOne(heal.cooldownRemaining()));
        }

        String composed = combatSegment + " \u00a78| " + healSegment;
        boolean unchanged = composed.equals(cached);
        if (!unchanged || sinceLastSend >= RESEND_INTERVAL_TICKS) {
            cached = composed;
            mc.ingameGUI.setRecordPlaying(cached, false);
            sinceLastSend = 0;
        }
    }
}
