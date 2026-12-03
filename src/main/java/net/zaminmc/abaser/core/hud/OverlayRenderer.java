package net.zaminmc.abaser.core.hud;

import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.features.hudpack.HudModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * HUD pack renderer (plan §4.7): the single RenderGameOverlayEvent listener
 * (the one core-owned rendering exception, §3.2). Renders only in the
 * ALL-element Post phase — verified: Forge 1.8 dispatches pre(ALL)/post(ALL)
 * around the whole overlay (§13.1 item 8 checked by javap).
 */
public final class OverlayRenderer {

    /**
     * Always-on overlay layer (§4.10): rendered every frame regardless of the
     * HUD-pack master toggle — layers gate themselves.
     */
    public interface Layer {
        void renderOverlay(Minecraft mc, ScaledResolution res, float partialTicks);
    }

    private final Minecraft mc;
    private final List<HudModule> modules;
    private final List<Layer> layers = new ArrayList<Layer>();

    public OverlayRenderer(Minecraft mc, List<HudModule> modules) {
        this.mc = mc;
        this.modules = modules;
    }

    public List<HudModule> modules() {
        return modules;
    }

    /** Registers an always-on overlay layer (e.g. the Event Guider HUD, §4.10). */
    public void addLayer(Layer layer) {
        layers.add(layer);
    }

    @SubscribeEvent
    public void onOverlayPost(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        if (mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        ScaledResolution res = event.resolution;
        if (ConfigCache.hudEnabled) {
            for (int i = 0; i < modules.size(); i++) {
                HudModule m = modules.get(i);
                if (m.isEnabled()) {
                    m.render(mc, res, event.partialTicks);
                }
            }
        }
        for (int i = 0; i < layers.size(); i++) {
            layers.get(i).renderOverlay(mc, res, event.partialTicks);
        }
    }
}
