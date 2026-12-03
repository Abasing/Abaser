package net.zaminmc.abaser.features.hudpack;

import net.zaminmc.abaser.AbaserFeatures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.zaminmc.abaser.util.TickMath;

/**
 * Combat status as a floating HUD element (draggable, scalable) — replaces
 * the old action-bar combat segment. Three states from the detection engine:
 *
 *   "In Combat: Xs"       — confirmed evidence, countdown running (7 s window)
 *   "Combat: uncertain"   — recent unconfirmed evidence
 *   "Out of Combat"       — nothing recent
 */
public final class CombatModule extends HudModule {

    public CombatModule() {
        super("combat");
    }

    @Override
    public int getWidth() {
        return 118;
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
        panel(mc, 0, 0, getWidth(), getHeight());

        String label;
        int color;
        if (features.combatTracker().isInCombat()) {
            label = "In Combat: " + TickMath.ceilSecondsAtLeastOne(features.combatTracker().getRemainingTicks()) + "s";
            color = 0xFFFF453A;
        } else if (features.combat().isEvidenceUncertain()) {
            label = "Combat: uncertain";
            color = 0xFFFFC24B;
        } else {
            label = "Out of Combat";
            color = 0xFF30D158;
        }
        text(mc, label, 4, 3, color);
    }
}
