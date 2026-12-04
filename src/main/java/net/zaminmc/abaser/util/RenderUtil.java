package net.zaminmc.abaser.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderManager;
import org.lwjgl.opengl.GL11;

/**
 * World-space rendering helpers shared by every feature that draws into the
 * world (regions, waypoints, ESP, trajectory). Everything here restores the
 * GL state it touches — no leaks into vanilla or other mods' rendering.
 */
public final class RenderUtil {

    private RenderUtil() {
    }

    /** Prepares clean line drawing in world space (depth-aware by default). */
    public static void beginLines(boolean throughWalls) {
        beginLines(throughWalls, 1.5F);
    }

    /** Same, with an explicit line width (0.5..8). Callers pass world coordinates. */
    public static void beginLines(boolean throughWalls, float lineWidth) {
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableLighting();
        if (throughWalls) {
            GlStateManager.disableDepth();
        } else {
            GlStateManager.enableDepth();
        }
        // the camera translation MUST happen before glBegin: matrix ops
        // between glBegin/glEnd are invalid (GL_INVALID_OPERATION — drivers
        // silently drop them), which left every world-space line at raw world
        // coordinates and made ESP/trajectory/regions invisible
        cameraOffset();
        GL11.glLineWidth(Math.max(0.5F, Math.min(8.0F, lineWidth)));
        GL11.glBegin(GL11.GL_LINES);
    }

    public static void line(double x1, double y1, double z1, double x2, double y2, double z2, int rgba) {
        color(rgba);
        GL11.glVertex3d(x1, y1, z1);
        GL11.glVertex3d(x2, y2, z2);
    }

    /** Ends a {@link #beginLines} block and restores every modified state. */
    public static void endLines() {
        GL11.glEnd();
        GlStateManager.enableDepth();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /** The 12 edges of an axis-aligned box, in one GL_LINES block. */
    public static void boxEdges(double minX, double minY, double minZ,
                                double maxX, double maxY, double maxZ, int rgba) {
        line(minX, minY, minZ, maxX, minY, minZ, rgba);
        line(maxX, minY, minZ, maxX, minY, maxZ, rgba);
        line(maxX, minY, maxZ, minX, minY, maxZ, rgba);
        line(minX, minY, maxZ, minX, minY, minZ, rgba);

        line(minX, maxY, minZ, maxX, maxY, minZ, rgba);
        line(maxX, maxY, minZ, maxX, maxY, maxZ, rgba);
        line(maxX, maxY, maxZ, minX, maxY, maxZ, rgba);
        line(minX, maxY, maxZ, minX, maxY, minZ, rgba);

        line(minX, minY, minZ, minX, maxY, minZ, rgba);
        line(maxX, minY, minZ, maxX, maxY, minZ, rgba);
        line(maxX, minY, maxZ, maxX, maxY, maxZ, rgba);
        line(minX, minY, maxZ, minX, maxY, maxZ, rgba);
    }

    /** Translates from world coordinates into camera-relative space. */
    public static void cameraOffset() {
        RenderManager rm = Minecraft.getMinecraft().getRenderManager();
        GlStateManager.translate(-rm.viewerPosX, -rm.viewerPosY, -rm.viewerPosZ);
    }

    private static void color(int rgba) {
        float a = ((rgba >>> 24) & 0xFF) / 255.0F;
        float r = ((rgba >>> 16) & 0xFF) / 255.0F;
        float g = ((rgba >>> 8) & 0xFF) / 255.0F;
        float b = (rgba & 0xFF) / 255.0F;
        GL11.glColor4f(r, g, b, a);
    }
}
