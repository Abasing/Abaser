package net.zaminmc.abaser.features.hudpack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/**
 * Ping module (plan §4.7): own player's response time; cached ~4x/second.
 */
public final class PingModule extends HudModule {

    private int frameCounter;
    private String cached = "Ping: --";

    public PingModule() {
        super("ping");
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
    public void render(Minecraft mc, ScaledResolution res, float partialTicks) {
        if (++frameCounter >= 15) { // ~4 Hz (§4.7)
            frameCounter = 0;
            if (mc.thePlayer != null && mc.getNetHandler() != null) {
                Object info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
                if (info != null) {
                    int ping = ((net.minecraft.client.network.NetworkPlayerInfo) info).getResponseTime();
                    cached = "Ping: " + ping + "ms";
                } else {
                    cached = "Ping: --";
                }
            }
        }
        panel(mc, baseX(res), baseY(res), getWidth(), getHeight());
        text(mc, cached, baseX(res) + 4, baseY(res) + 3, 0xFFFFFFFF);
    }
}
