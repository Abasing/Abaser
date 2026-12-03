package net.zaminmc.abaser.features.hudpack;

import net.zaminmc.abaser.AbaserFeatures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.zaminmc.abaser.util.TickMath;

/**
 * Heal charge status as a floating HUD element — replaces the old
 * action-bar heal segment. READY / countdown / "Auto Used" flash.
 */
public final class HealModule extends HudModule {

    private static final int FLASH_WIDTH = 132;

    public HealModule() {
        super("heal");
    }

    @Override
    public int getWidth() {
        AbaserFeatures features = AbaserFeatures.get();
        return features != null && features.heal().isAutoFlashing() ? FLASH_WIDTH : 118;
    }

    @Override
    public int getHeight() {
        return 14;
    }

    @Override
    protected void renderBody(Minecraft mc, ScaledResolution res, float partialTicks) {
        AbaserFeatures features = AbaserFeatures.get();
        if (features == null) {
            return;
        }
        int w = getWidth();
        panel(mc, 0, 0, w, getHeight());

        String label;
        int color;
        if (features.heal().isAutoFlashing()) {
            label = "Heal Charge: Auto Used";
            color = 0xFF64D2FF;
        } else if (features.heal().cooldownReady()) {
            label = "Heal Charge: READY";
            color = 0xFF30D158;
        } else {
            label = "Heal Charge: " + TickMath.ceilSecondsAtLeastOne(features.heal().cooldownRemaining()) + "s";
            color = 0xFFC8C8C8;
        }
        text(mc, label, 4, 3, color);
    }
}
