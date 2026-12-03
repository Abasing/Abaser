package net.zaminmc.abaser.features.repair;

import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.feature.LifecycleAware;
import net.zaminmc.abaser.core.input.InputManager;
import net.zaminmc.abaser.core.sched.TickScheduler;
import net.zaminmc.abaser.util.ChatUtil;
import net.zaminmc.abaser.features.combat.CombatTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

import java.util.ArrayList;
import java.util.List;

/**
 * Repair macro feature (plan §4.3, fixes B1).
 *
 * - Sequence is data on the TickScheduler: /repair all -> /stack -> /repair hand,
 *   each step delayed repair.stepDelayTicks; when combat is active at press time
 *   the combat-unsafe /repair all is skipped (shorter list, not a mid-run hack).
 * - A press while a sequence is running is ignored (no overlap).
 * - Combat state changing mid-sequence does NOT abort it (commands already sent).
 * - Lifecycle resets cancel pending steps; the inter-run cooldown resets too
 *   (dimension changes keep it, like heal).
 */
public final class RepairFeature implements LifecycleAware {

    private static final String TAG = "repair";

    private final Minecraft mc;
    private final InputManager input;
    private final TickScheduler scheduler;
    private final CombatTracker combatTracker;
    private int cooldown;

    public RepairFeature(Minecraft mc, InputManager input, CombatTracker combatTracker, TickScheduler scheduler) {
        this.mc = mc;
        this.input = input;
        this.combatTracker = combatTracker;
        this.scheduler = scheduler;
    }

    /** Step list for a press: combat-unsafe /repair all is skipped in combat (§4.3). */
    public static List<String> buildSteps(boolean inCombat) {
        List<String> steps = new ArrayList<String>();
        if (!inCombat) {
            steps.add("/repair all");
        }
        steps.add("/stack");
        steps.add("/repair hand");
        return steps;
    }

    public void onClientTick() {
        if (cooldown > 0) {
            cooldown--;
        }
        EntityPlayerSP player = mc.thePlayer;
        if (player == null || mc.theWorld == null) {
            return;
        }
        if (!input.consumePress("repair")) {
            return;
        }
        if (cooldown > 0) {
            AspDebugger.log("REPAIR SKIP: cooldown=" + cooldown);
            return;
        }
        if (scheduler.hasPending(TAG)) {
            AspDebugger.log("REPAIR SKIP: already running");
            return;
        }
        run(player);
    }

    private void run(final EntityPlayerSP player) {
        boolean inCombat = combatTracker.isInCombat();
        final List<String> steps = buildSteps(inCombat);
        int delay = 0;
        for (int i = 0; i < steps.size(); i++) {
            final String command = steps.get(i);
            final int stepNumber = i + 1;
            scheduler.schedule(delay, new Runnable() {
                @Override
                public void run() {
                    ChatUtil.sendCommand(player, command);
                    AspDebugger.log("MACRO STEP: macro=repair step=" + stepNumber + " command=" + command);
                }
            }, TAG);
            delay += ConfigCache.repairStepDelayTicks;
        }
        // inter-run cooldown starts when the sequence was accepted
        cooldown = ConfigCache.repairCooldownTicks;
        AspDebugger.log("REPAIR START: steps=" + steps.size() + " combat=" + inCombat);
    }

    // ------------------------------------------------------------------ lifecycle (§5.1: queued steps cancelled on every row)

    private void resetAll() {
        scheduler.cancelByTag(TAG);
        cooldown = 0;
    }

    @Override
    public void onDeath() {
        resetAll();
    }

    @Override
    public void onRespawn() {
        resetAll();
    }

    @Override
    public void onWorldUnload() {
        resetAll();
    }

    @Override
    public void onDimensionChange() {
        resetAll();
    }

    @Override
    public void onServerChange() {
        resetAll();
    }
}
