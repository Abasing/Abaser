package net.zaminmc.abaser.core.dispatch;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.features.combat.CombatFeature;
import net.zaminmc.abaser.features.guider.EventGuider;
import net.zaminmc.abaser.regions.AbaserRegions;
import net.zaminmc.abaser.moggers.MoggerFeature;
import net.zaminmc.abaser.targets.TargetFeature;
import net.minecraft.client.Minecraft;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Single listener for every non-tick Forge event used by ASPA (plan §3.2).
 * Features never subscribe to Forge directly; the hub routes to them.
 *
 * Lifecycle classification (death / respawn / dimension / server change) is
 * done by {@link LifecycleManager} from tick-based probes (plan §5.1: the
 * 1.8.8 event surface is not reliable enough — isDead/entityId/dimension
 * transitions are deterministic on both 1.8.8 and 1.8.9).
 */
public final class ForgeEventHub {

    private CombatFeature combatFeature;
    private LifecycleManager lifecycle;
    private EventGuider guider;
    private AbaserRegions regions;
    private MoggerFeature mogger;
    private TargetFeature target;

    /** Late attachment: keeps the hub constructible without feature deps. */
    public void attach(CombatFeature combatFeature, LifecycleManager lifecycle) {
        this.combatFeature = combatFeature;
        this.lifecycle = lifecycle;
    }

    /** Late attachment for the Event Guider (§4.10): chat lines + world beam rendering. */
    public void attachGuider(EventGuider guider) {
        this.guider = guider;
    }

    /** Late attachment of the region feature: waypoint interaction + rendering. */
    /** Late attachment of the region feature: waypoint interaction + rendering. */
    public void attachRegions(AbaserRegions regions) {
        this.regions = regions;
    }

    /** Extra world-space renderers (ESP, trajectory) run after the regions pass. */
    public void attachWorldRenderer(WorldRenderer renderer) {
        this.worldRenderer = renderer;
    }

    /** Late attachment of the mogger + target chat listeners. */
    public void attachPlayerLists(MoggerFeature mogger, TargetFeature target) {
        this.mogger = mogger;
        this.target = target;
    }

    public interface WorldRenderer {
        void renderWorld(float partialTicks);
    }

    private WorldRenderer worldRenderer;

    @SubscribeEvent
    public void onAttackEntity(AttackEntityEvent event) {
        if (combatFeature != null) {
            combatFeature.onAttackEntity(event.entityPlayer, event.target);
        }
    }

    @SubscribeEvent
    public void onLivingHurt(LivingHurtEvent event) {
        if (combatFeature != null) {
            combatFeature.onLivingHurt(event.entityLiving, event.source);
        }
    }

    @SubscribeEvent
    public void onLivingDeath(LivingDeathEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null && event.entityLiving != null
                && event.entityLiving.getEntityId() == mc.thePlayer.getEntityId()) {
            AspDebugger.log("LIVING DEATH EVENT (self) — routing to lifecycle");
            if (lifecycle != null) {
                lifecycle.onSelfDeathEvent();
            }
        }
    }

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent event) {
        if (event.message == null) {
            return;
        }
        String line = event.message.getUnformattedText();
        if (combatFeature != null) {
            combatFeature.onChat(line);
        }
        if (guider != null) {
            guider.onChatLine(line); // §4.10: event announcements -> waypoints
        }
        if (mogger != null) {
            mogger.onChat(line); // kill confirmations -> announcements
        }
        if (target != null) {
            target.onChat(line); // death confirmations -> auto targets
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (guider != null) {
            guider.onRenderWorldLast(event.partialTicks); // §4.10: waypoint beam
        }
        net.zaminmc.abaser.esp.EspProjection.capture(); // one projection snapshot per frame
        if (regions != null) {
            regions.renderer().renderWorld(event.partialTicks);
        }
        if (worldRenderer != null) {
            worldRenderer.renderWorld(event.partialTicks);
        }
    }

    @SubscribeEvent
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (regions != null) {
            regions.onPlayerInteract(event);
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world != null && event.world.isRemote) {
            AspDebugger.log("WORLD UNLOAD (client) — lifecycle reset");
            if (lifecycle != null) {
                lifecycle.onWorldUnloadEvent();
            }
        }
    }
}
