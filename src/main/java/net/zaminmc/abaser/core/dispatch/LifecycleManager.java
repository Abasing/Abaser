package net.zaminmc.abaser.core.dispatch;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.feature.LifecycleAware;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;

import java.util.ArrayList;
import java.util.List;

/**
 * Classifies lifecycle transitions and fans them out to every
 * {@link LifecycleAware} (plan §5.1).
 *
 * Detection is tick-based (deterministic on 1.8.8 and 1.8.9 alike):
 *  - death        : thePlayer.isDead false->true (plus LivingDeathEvent, deduped)
 *  - respawn      : entity replacement observed while previous entity was dead
 *  - dimension    : world reload where the new player's dimension differs and
 *                   the previous entity was not dead (portal-like swap);
 *                   also live dimension-value changes on the same entity
 *  - server change: world reload that is neither of the above
 *                   (disconnect -> join, bungee world hop, etc.)
 *
 * The §5.1 table rows differ only in heal cooldown / auto-flash handling for
 * the dimension row; that deferral is implemented by the features themselves
 * (HealFeature listens for all five events and only keeps state across an
 * onDimensionChange). Everything else resets on every row.
 */
public final class LifecycleManager {

    private final Minecraft mc;
    private final List<LifecycleAware> listeners = new ArrayList<LifecycleAware>();

    // classification state
    private boolean wasDead;
    private boolean deathFired;
    private boolean pendingSwap;      // world unloaded, waiting to classify the next world join
    private boolean swapWasDeath;
    private int lastDimension = Integer.MIN_VALUE;
    private int lastEntityId = -1;
    private boolean seenPlayer;
    private int nullWorldTicks;

    public LifecycleManager(Minecraft mc) {
        this.mc = mc;
    }

    public void registerLifecycleAware(LifecycleAware aware) {
        listeners.add(aware);
    }

    // ------------------------------------------------------------------ events

    /** Called by ForgeEventHub on WorldEvent.Unload (client world). */
    public void onWorldUnloadEvent() {
        pendingSwap = true;
        swapWasDeath = wasDead;
        fire(LifecycleAware::onWorldUnload);
    }

    /** Called by ForgeEventHub on LivingDeathEvent for the local player. */
    public void onSelfDeathEvent() {
        fireDeath();
    }

    /** Per-tick probe (registered on the tick hub). */
    public void onTick() {
        WorldClient world = mc.theWorld;
        EntityPlayerSP player = mc.thePlayer;

        if (world == null || player == null) {
            // out of world: if a swap is pending and no world appears, it was a disconnect
            if (pendingSwap) {
                nullWorldTicks++;
                if (nullWorldTicks > 100) { // 5 s without a world -> server/world change
                    pendingSwap = false;
                    nullWorldTicks = 0;
                    AspDebugger.log("LIFECYCLE: server/world change (no reload within 5s)");
                    fire(LifecycleAware::onServerChange);
                }
            }
            return;
        }
        nullWorldTicks = 0;

        // classify a freshly (re)loaded world
        if (pendingSwap) {
            pendingSwap = false;
            if (swapWasDeath) {
                AspDebugger.log("LIFECYCLE: respawn after death");
                fire(LifecycleAware::onRespawn);
            } else if (lastDimension != Integer.MIN_VALUE && player.dimension != lastDimension) {
                AspDebugger.log("LIFECYCLE: dimension change " + lastDimension + " -> " + player.dimension);
                fire(LifecycleAware::onDimensionChange);
            } else {
                AspDebugger.log("LIFECYCLE: server/world change (reload)");
                fire(LifecycleAware::onServerChange);
            }
        }

        // death transition (tick path; LivingDeathEvent path is deduped by deathFired)
        if (!player.isDead) {
            wasDead = false;
            deathFired = false;
        } else if (!deathFired) {
            fireDeath();
        }

        // live entity replacement without world unload (defensive; 1.8 normally reloads the world)
        if (seenPlayer && player.getEntityId() != lastEntityId) {
            if (wasDead) {
                AspDebugger.log("LIFECYCLE: respawn (entity replacement)");
                fire(LifecycleAware::onRespawn);
            } else if (lastDimension != Integer.MIN_VALUE && player.dimension != lastDimension) {
                AspDebugger.log("LIFECYCLE: dimension change (entity replacement)");
                fire(LifecycleAware::onDimensionChange);
            } else {
                AspDebugger.log("LIFECYCLE: server/world change (entity replacement)");
                fire(LifecycleAware::onServerChange);
            }
        }

        // in-place dimension value change on the same live entity
        if (seenPlayer && player.getEntityId() == lastEntityId && lastDimension != Integer.MIN_VALUE
                && player.dimension != lastDimension) {
            AspDebugger.log("LIFECYCLE: dimension change (in place) " + lastDimension + " -> " + player.dimension);
            fire(LifecycleAware::onDimensionChange);
        }

        lastEntityId = player.getEntityId();
        lastDimension = player.dimension;
        seenPlayer = true;
    }

    private void fireDeath() {
        deathFired = true;
        wasDead = true;
        AspDebugger.log("LIFECYCLE: death");
        fire(LifecycleAware::onDeath);
    }

    private void fire(java.util.function.Consumer<LifecycleAware> call) {
        for (int i = 0; i < listeners.size(); i++) {
            call.accept(listeners.get(i));
        }
    }
}
