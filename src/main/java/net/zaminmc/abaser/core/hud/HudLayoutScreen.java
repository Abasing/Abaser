package net.zaminmc.abaser.core.hud;

import net.zaminmc.abaser.Abaser;
import net.zaminmc.abaser.core.config.AspaConfig;
import net.zaminmc.abaser.features.hudpack.HudModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;

import java.util.List;

/**
 * HUD layout editor (plan §4.7): drag modules to reposition; ESC (or the
 * Done key) saves the anchors to aspa.cfg and closes.
 */
public final class HudLayoutScreen extends GuiScreen {

    private final List<HudModule> modules;
    private HudModule dragging;
    private int dragOffsetX;
    private int dragOffsetY;

    public HudLayoutScreen(List<HudModule> modules) {
        this.modules = modules;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        Minecraft mc = Minecraft.getMinecraft();
        ScaledResolution res = new ScaledResolution(mc);
        for (HudModule m : modules) {
            m.render(mc, res, partialTicks);
            int x = m.baseX(res);
            int y = m.baseY(res);
            int w = m.getWidth();
            int h = m.getHeight();
            // outline
            net.minecraft.client.gui.Gui.drawRect(x, y, x + w, y + 1, 0x80FFFFFF);
            net.minecraft.client.gui.Gui.drawRect(x, y + h - 1, x + w, y + h, 0x80FFFFFF);
            net.minecraft.client.gui.Gui.drawRect(x, y, x + 1, y + h, 0x80FFFFFF);
            net.minecraft.client.gui.Gui.drawRect(x + w - 1, y, x + w, y + h, 0x80FFFFFF);
        }
        drawCenteredString(Minecraft.getMinecraft().fontRendererObj,
                "Drag modules to reposition - ESC saves and closes", width / 2, 8, 0xFFFFFF);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws java.io.IOException {
        super.mouseClicked(mouseX, mouseY, button);
        Minecraft mc = Minecraft.getMinecraft();
        ScaledResolution res = new ScaledResolution(mc);
        for (int i = modules.size() - 1; i >= 0; i--) { // topmost wins
            HudModule m = modules.get(i);
            int x = m.baseX(res);
            int y = m.baseY(res);
            if (mouseX >= x && mouseX <= x + m.getWidth() && mouseY >= y && mouseY <= y + m.getHeight()) {
                dragging = m;
                dragOffsetX = mouseX - x;
                dragOffsetY = mouseY - y;
                return;
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int lastButton, long timeSince) {
        if (dragging != null) {
            ScaledResolution res = new ScaledResolution(Minecraft.getMinecraft());
            dragging.dragTo(mouseX - dragOffsetX, mouseY - dragOffsetY, res);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        dragging = null;
    }

    @Override
    public void onGuiClosed() {
        // persist anchors through the single write path (§4.7 persistence)
        for (HudModule m : modules) {
            AspaConfig.setOverride(ASPAmodConfigDir(), "hud." + m.name() + ".x", String.valueOf(m.anchorX()));
            AspaConfig.setOverride(ASPAmodConfigDir(), "hud." + m.name() + ".y", String.valueOf(m.anchorY()));
        }
    }

    private static java.io.File ASPAmodConfigDir() {
        return Abaser.configDir;
    }
}
