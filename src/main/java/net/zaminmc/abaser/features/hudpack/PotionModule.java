package net.zaminmc.abaser.features.hudpack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.potion.PotionEffect;

import java.util.ArrayList;
import java.util.List;

/**
 * Potion module (plan §4.7): active effects + remaining duration (mm:ss).
 * Dynamic height: one row per effect.
 */
public final class PotionModule extends HudModule {

    private final List<String> lines = new ArrayList<String>();

    public PotionModule() {
        super("potions");
    }

    @Override
    public int getWidth() {
        return 110;
    }

    @Override
    public int getHeight() {
        int rows = Math.max(1, lines.size());
        return 4 + rows * 10 + 2;
    }

    @Override
    public void render(Minecraft mc, ScaledResolution res, float partialTicks) {
        lines.clear();
        if (mc.thePlayer != null) {
            for (Object o : mc.thePlayer.getActivePotionEffects()) {
                PotionEffect effect = (PotionEffect) o;
                int seconds = effect.getDuration() / 20;
                String mmss = String.format("%d:%02d", seconds / 60, seconds % 60);
                String label = effect.getEffectName();
                if (effect.getAmplifier() > 0) {
                    label += " " + toRoman(effect.getAmplifier() + 1);
                }
                lines.add(label + ": " + mmss);
            }
        }
        int x = baseX(res);
        int y = baseY(res);
        panel(mc, x, y, getWidth(), getHeight());
        if (lines.isEmpty()) {
            text(mc, "No effects", x + 4, y + 3, 0xFF9A9A9A);
            return;
        }
        int ty = y + 3;
        for (String line : lines) {
            text(mc, line, x + 4, ty, 0xFFFFFFFF);
            ty += 10;
        }
    }

    private static String toRoman(int level) {
        switch (level) {
            case 2:
                return "II";
            case 3:
                return "III";
            case 4:
                return "IV";
            case 5:
                return "V";
            default:
                return String.valueOf(level);
        }
    }
}
