package net.zaminmc.abaser.targets;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.feature.LifecycleAware;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.regions.ClientContext;
import net.zaminmc.abaser.util.ChatUtil;
import net.zaminmc.abaser.util.TextCleaner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;

/**
 * Target automation (§11/§12): the bounty pump, the three-consecutive-deaths
 * rule and quick target marking. Pure decisions live in {@link TargetManager},
 * {@link DeathStreak} and {@link KillDeathMessages}; this class is the
 * Minecraft adapter.
 *
 * Command safety: one pending bounty at a time, at most one auto command per
 * 100 ticks, never before the player has joined a world, never while a GUI
 * is open, never twice for the same server + name. A sent command is a
 * submission — the server decides whether the bounty was accepted.
 */
public final class TargetFeature implements LifecycleAware {

    /** Marks the death message window: only a killer line right after a real
     *  death counts; a second death without one resets the streak. */
    private static final int DEATH_MESSAGE_WINDOW_TICKS = 100;
    /** Minimum ticks between two automated /bounty submissions. */
    private static final int BOUNTY_COOLDOWN_TICKS = 100;
    /** Duplicate death message guard (one death, one feed). */
    private static final int DUPLICATE_WINDOW_TICKS = 40;

    private final TargetManager manager;
    private final DeathStreak streak = new DeathStreak(DeathStreak.DEFAULT_THRESHOLD);
    private final NotificationSink notifications;

    private String pendingBounty;
    private int bountyCooldown;
    private int tickCounter;
    private boolean deathSeen;
    private String lastDeathLine = "";
    private int lastDeathLineTick = -1000;

    /** Where HUD/chat notifications go. */
    public interface NotificationSink {
        void notify(String text);
    }

    public TargetFeature(TargetManager manager, NotificationSink notifications) {
        this.manager = manager;
        this.notifications = notifications;
    }

    public TargetManager manager() {
        return manager;
    }

    // ------------------------------------------------------------------ chat

    /** Routes one chat line (unformatted). */
    public void onChat(String rawLine) {
        String line = TextCleaner.normalize(rawLine);
        if (line.isEmpty()) {
            return;
        }
        String killer = KillDeathMessages.parseKiller(line);
        if (killer == null) {
            return;
        }
        // repeated lines belong to one death event
        if (line.equals(lastDeathLine) && tickCounter - lastDeathLineTick <= DUPLICATE_WINDOW_TICKS) {
            AspDebugger.log("TARGETS: duplicate death message ignored (" + killer + ")");
            return;
        }
        lastDeathLine = line;
        lastDeathLineTick = tickCounter;

        // a killer message only counts when a death actually happened
        if (!deathSeen) {
            AspDebugger.log("TARGETS: killer message without a death event ignored (" + killer + ")");
            return;
        }
        deathSeen = false;

        String done = streak.onDeath(killer);
        if (done != null && ConfigCache.autoTargetEnabled) {
            addTarget(done, "auto: 3 deaths in a row by " + done);
        }
    }

    /** Manual + quick-mark + automated path share one validation gate. */
    public boolean addTarget(String name, String reason) {
        String server = ClientContext.serverAddress();
        if (!manager.add(name)) {
            return false;
        }
        notify(name + " added to targets (" + reason + ")");
        if (server.isEmpty()) {
            notify("Singleplayer: no bounty sent (no server).");
            return true;
        }
        if (manager.bountySubmitted(server, name)) {
            notify("Bounty already submitted for " + name + " on this server.");
            return true;
        }
        pendingBounty = name;
        AspDebugger.log("TARGETS: bounty queued for " + name + " (" + reason + ")");
        return true;
    }

    // ------------------------------------------------------------------ tick

    public void onClientTick() {
        tickCounter++;
        if (bountyCooldown > 0) {
            bountyCooldown--;
        }
        if (pendingBounty == null) {
            return;
        }
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (player == null || player.isDead || Minecraft.getMinecraft().currentScreen != null) {
            return; // only submit from inside a live world with no GUI open
        }
        if (bountyCooldown > 0) {
            return;
        }
        String server = ClientContext.serverAddress();
        if (server.isEmpty()) {
            pendingBounty = null;
            return;
        }
        String command = TargetManager.bountyCommand(pendingBounty);
        if (manager.bountySubmitted(server, pendingBounty)) {
            pendingBounty = null; // submitted by a parallel path meanwhile
            return;
        }
        ChatUtil.sendCommand(player, command);
        manager.markBountySubmitted(server, pendingBounty);
        bountyCooldown = BOUNTY_COOLDOWN_TICKS;
        notify("Bounty submitted: " + command);
        AspDebugger.log("TARGETS: submitted " + command + " (server decides acceptance)");
        pendingBounty = null;
    }

    /** Quick mark: the player currently under the crosshair, or null. */
    public String crosshairPlayerName() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.objectMouseOver == null
                || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY) {
            return null;
        }
        Entity hit = mc.objectMouseOver.entityHit;
        if (hit instanceof EntityPlayer && hit != mc.thePlayer) {
            return ((EntityPlayer) hit).getName();
        }
        return null;
    }

    /** Quick-mark keybind action (same validation + persistence as commands). */
    public void quickMark() {
        String name = crosshairPlayerName();
        if (name == null) {
            notify("No player under the crosshair.");
            return;
        }
        if (manager.contains(name)) {
            notify(name + " is already a target.");
            return;
        }
        addTarget(name, "quick mark");
    }

    private void notify(String text) {
        if (notifications != null) {
            notifications.notify(text);
        }
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onDeath() {
        // environmental deaths never produce a killer line: when the NEXT
        // death arrives without one having been consumed, the streak breaks
        if (deathSeen) {
            streak.reset();
        }
        deathSeen = true;
    }

    @Override
    public void onRespawn() {
        // a respawn without a consumed killer line also breaks the streak
        if (deathSeen) {
            deathSeen = false;
            streak.reset();
        }
    }

    @Override
    public void onWorldUnload() {
        resetTransient();
    }

    @Override
    public void onDimensionChange() {
        resetTransient();
    }

    @Override
    public void onServerChange() {
        resetTransient();
    }

    private void resetTransient() {
        deathSeen = false;
        lastDeathLine = "";
        lastDeathLineTick = -1000;
        // pending bounties belong to a server session; a reconnect cancels
        pendingBounty = null;
        bountyCooldown = 0;
    }
}
