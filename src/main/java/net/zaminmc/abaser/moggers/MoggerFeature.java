package net.zaminmc.abaser.moggers;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.feature.LifecycleAware;
import net.zaminmc.abaser.targets.KillDeathMessages;
import net.zaminmc.abaser.util.ChatUtil;
import net.zaminmc.abaser.util.TextCleaner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

/**
 * Moggers feature: when the server confirms the local player killed someone
 * on the list, the configured announcement goes to public chat.
 *
 * Only the exact server confirmation ("SKYPVP » You have killed <name>.") is
 * treated as a kill — a target disappearing or an incoming death message is
 * never an announcement. Duplicate messages (one kill, several lines) and
 * chat flooding (cooldown) are guarded.
 */
public final class MoggerFeature implements LifecycleAware {

    /** One kill, several identical lines: the guard window. */
    private static final int DUPLICATE_WINDOW_TICKS = 100;

    private final MoggerManager manager;
    private int tickCounter;
    private String lastVictim;
    private int lastAnnounceTick = -1000;

    public MoggerFeature(MoggerManager manager) {
        this.manager = manager;
    }

    public MoggerManager manager() {
        return manager;
    }

    // ------------------------------------------------------------------ chat

    /** Routes one chat line (unformatted). */
    public void onChat(String rawLine) {
        String line = TextCleaner.normalize(rawLine);
        String victim = KillDeathMessages.parseVictim(line);
        if (victim == null) {
            return;
        }
        if (!manager.contains(victim)) {
            AspDebugger.log("MOGGERS: kill of non-listed player ignored (" + victim + ")");
            return;
        }
        if (!shouldAnnounce(victim, tickCounter, lastVictim, lastAnnounceTick,
                manager.cooldownTicks(), DUPLICATE_WINDOW_TICKS)) {
            AspDebugger.log("MOGGERS: announcement suppressed (flood/duplicate) " + victim);
            return;
        }
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (player == null) {
            return;
        }
        ChatUtil.sendChat(player, manager.announceText(victim));
        lastVictim = victim;
        lastAnnounceTick = tickCounter;
        AspDebugger.log("MOGGERS: announced for " + victim);
    }

    /** The pure announce decision (duplicate guard + cooldown). */
    public static boolean shouldAnnounce(String victim, int nowTick, String lastVictim,
                                         int lastAnnounceTick, int cooldownTicks, int duplicateWindow) {
        if (nowTick - lastAnnounceTick < cooldownTicks) {
            return false; // global cooldown
        }
        if (victim != null && victim.equalsIgnoreCase(lastVictim)
                && nowTick - lastAnnounceTick <= duplicateWindow) {
            return false; // duplicate of the immediately previous announcement
        }
        return true;
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onDeath() {
        // an incoming death is never an announcement; nothing to reset here
    }

    @Override
    public void onRespawn() {
    }

    @Override
    public void onWorldUnload() {
        lastVictim = null;
        lastAnnounceTick = -1000;
    }

    @Override
    public void onDimensionChange() {
    }

    @Override
    public void onServerChange() {
        lastVictim = null;
        lastAnnounceTick = -1000;
    }
}
