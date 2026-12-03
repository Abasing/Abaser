package net.zaminmc.abaser.features.hudpack;

import net.zaminmc.abaser.core.config.ConfigCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/**
 * HUD module base (plan §4.7): enabled + anchor x/y + scale, persisted in
 * aspa.cfg (hud.<name>.*), edited by /abaser hud edit (HudLayoutScreen).
 */
public abstract class HudModule {

    protected final String name;
    protected final ConfigCache.HudModuleCache cache;

    protected HudModule(String name) {
        this.name = name;
        this.cache = ConfigCache.module(name);
    }

    public String name() {
        return name;
    }

    public boolean isEnabled() {
        return cache.enabled;
    }

    public void setEnabled(boolean value) {
        cache.enabled = value;
    }

    /** True when the anchor X is measured from the RIGHT edge (fps). */
    public boolean isRightAnchored() {
        return false;
    }

    /** Anchor X (top-left origin by default; right-anchored modules override). */
    public int baseX(ScaledResolution res) {
        return cache.x;
    }

    public int baseY(ScaledResolution res) {
        return cache.y;
    }

    public double scale() {
        return cache.scale;
    }

    public void setScale(double value) {
        cache.scale = value;
    }

    /** Editor drag: store the anchor in this module's own anchoring semantics. */
    public void dragTo(int screenX, int screenY, ScaledResolution res) {
        if (isRightAnchored()) {
            cache.x = res.getScaledWidth() - screenX - getWidth();
        } else {
            cache.x = screenX;
        }
        cache.y = screenY;
    }

    /** Raw persisted anchor (what hud.<name>.x stores). */
    public int anchorX() {
        return cache.x;
    }

    public int anchorY() {
        return cache.y;
    }

    public abstract int getWidth();

    public abstract int getHeight();

    /** The one render entry point: anchors, then scale, then the body. */
    public final void render(Minecraft mc, ScaledResolution res, float partialTicks) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(baseX(res), baseY(res), 0);
        float s = (float) scale();
        if (s != 1.0F) {
            GlStateManager.scale(s, s, 1.0F);
        }
        renderBody(mc, res, partialTicks);
        GlStateManager.popMatrix();
    }

    /** The module's own drawing, relative to (0, 0) — anchors + scale applied. */
    protected abstract void renderBody(Minecraft mc, ScaledResolution res, float partialTicks);

    // ------------------------------------------------------------------ drawing helpers (1.8-safe)

    protected static void panel(Minecraft mc, int x, int y, int w, int h) {
        net.minecraft.client.gui.Gui.drawRect(x, y, x + w, y + h, 0x90202020);
    }

    protected static void text(Minecraft mc, String s, int x, int y, int color) {
        mc.fontRendererObj.drawStringWithShadow(s, x, y, color);
    }
}
