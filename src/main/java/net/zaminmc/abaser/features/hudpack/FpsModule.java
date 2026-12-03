package net.zaminmc.abaser.features.hudpack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/**
 * FPS module (plan §4.7): Minecraft.getDebugFPS(), cached string updated at
 * most ~4x/second (§5.4 budget).
 */
public final class FpsModule extends HudModule {

    private int frameCounter;
    private String cached = "FPS: 0";

    public FpsModule() {
        super("fps");
    }

    @Override
    public boolean isRightAnchored() {
        return true; // config comment + §4.7: anchored from the RIGHT edge
    }

    @Override
    public int baseX(ScaledResolution res) {
        // anchored from the RIGHT edge (config comment; §4.7)
        return res.getScaledWidth() - cache.x - getWidth();
    }

    @Override
    public int getWidth() {
        return 58;
    }

    @Override
    public int getHeight() {
        return 14;
    }

    @Override
    protected void renderBody(Minecraft mc, ScaledResolution res, float partialTicks) {
        if (++frameCounter >= 15) { // ~4 Hz at 60 fps (§4.7)
            frameCounter = 0;
            cached = "FPS: " + Minecraft.getDebugFPS();
        }
        panel(mc, 0, 0, getWidth(), getHeight());
        text(mc, cached, 4, 3, 0xFFFFFFFF);
    }
}
