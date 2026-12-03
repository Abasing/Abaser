package net.zaminmc.abaser.core.hud;

import net.zaminmc.abaser.Abaser;
import net.zaminmc.abaser.core.config.AspaConfig;
import net.zaminmc.abaser.features.hudpack.HudModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Mouse;

import java.io.File;
import java.util.List;

/**
 * HUD layout editor: drag modules to reposition, scroll to scale the module
 * under the cursor (0.5x..3x), ESC saves anchors + scales to aspa.cfg and
 * closes. One editor for every floating element — HUD pack, combat/heal
 * status, and future elements that join the module list.
 */
public final class HudLayoutScreen extends GuiScreen {

    private static final float MIN_SCALE = 0.5F;
    private static final float MAX_SCALE = 3.0F;
    private static final float SCALE_STEP = 0.05F;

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
            if (!m.isEnabled()) {
                continue;
            }
            m.render(mc, res, partialTicks);
            int x = m.baseX(res);
            int y = m.baseY(res);
            int w = Math.round(m.getWidth() * (float) m.scale());
            int h = Math.round(m.getHeight() * (float) m.scale());
            // outline of the actual (scaled) footprint
            net.minecraft.client.gui.Gui.drawRect(x, y, x + w, y + 1, 0x80FFFFFF);
            net.minecraft.client.gui.Gui.drawRect(x, y + h - 1, x + w, y + h, 0x80FFFFFF);
            net.minecraft.client.gui.Gui.drawRect(x, y, x + 1, y + h, 0x80FFFFFF);
            net.minecraft.client.gui.Gui.drawRect(x + w - 1, y, x + w, y + h, 0x80FFFFFF);
        }
        drawCenteredString(Minecraft.getMinecraft().fontRendererObj,
                "Drag to move - scroll to scale - ESC saves and closes", width / 2, 8, 0xFFFFFF);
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
            int w = Math.round(m.getWidth() * (float) m.scale());
            int h = Math.round(m.getHeight() * (float) m.scale());
            if (mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h) {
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
    public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        ScaledResolution res = new ScaledResolution(Minecraft.getMinecraft());
        int mouseX = Mouse.getEventX() * width / mc.displayWidth;
        int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        HudModule hovered = moduleAt(mouseX, mouseY, res);
        if (hovered != null) {
            float scale = (float) hovered.scale();
            scale += (wheel > 0 ? SCALE_STEP : -SCALE_STEP);
            hovered.setScale(clampScale(scale));
        }
    }

    private HudModule moduleAt(int mouseX, int mouseY, ScaledResolution res) {
        for (int i = modules.size() - 1; i >= 0; i--) {
            HudModule m = modules.get(i);
            int x = m.baseX(res);
            int y = m.baseY(res);
            int w = Math.round(m.getWidth() * (float) m.scale());
            int h = Math.round(m.getHeight() * (float) m.scale());
            if (mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h) {
                return m;
            }
        }
        return null;
    }

    private static float clampScale(float v) {
        if (Float.isNaN(v)) return 1.0F;
        return v < MIN_SCALE ? MIN_SCALE : (v > MAX_SCALE ? MAX_SCALE : v);
    }

    @Override
    public void onGuiClosed() {
        // persist anchors + scales through the single write path
        for (HudModule m : modules) {
            AspaConfig.setOverride(configDir(), "hud." + m.name() + ".x", String.valueOf(m.anchorX()));
            AspaConfig.setOverride(configDir(), "hud." + m.name() + ".y", String.valueOf(m.anchorY()));
            AspaConfig.setOverride(configDir(), "hud." + m.name() + ".scale", String.valueOf(m.scale()));
        }
    }

    private static File configDir() {
        return Abaser.configDir;
    }
}
