package net.zaminmc.abaser.regions;

import net.zaminmc.abaser.util.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import java.util.List;

/**
 * Region + waypoint rendering. World pass: a clean wireframe per visible
 * region and a short beam per navigation waypoint (gold for regions, red
 * for the last-death marker). Overlay pass: readable labels with distance.
 *
 * Deliberately NOT a filled translucent volume — regions stay recognizable
 * at distance without drowning the world in color.
 */
public final class RegionRenderer {

    private static final float BEAM_HEIGHT = 3.0F;

    /** World-space pass (RenderWorldLastEvent): wireframes + waypoint beams. */
    public void renderWorld(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null
                || !net.zaminmc.abaser.core.config.ConfigCache.regionRender) {
            return;
        }
        AbaserRegions regions = AbaserRegions.get();
        if (regions == null) {
            return;
        }
        String server = ClientContext.serverAddress();
        int dimension = ClientContext.dimension();
        List<Waypoint> waypoints = regions.manager().waypoints(server, dimension);
        if (waypoints.isEmpty()) {
            return;
        }

        RenderUtil.beginLines(false);
        RenderUtil.cameraOffset();
        Entity viewer = mc.getRenderViewEntity() == null ? mc.thePlayer : mc.getRenderViewEntity();
        double vx = viewer.lastTickPosX + (viewer.posX - viewer.lastTickPosX) * partialTicks;
        double vy = viewer.lastTickPosY + (viewer.posY - viewer.lastTickPosY) * partialTicks;
        double vz = viewer.lastTickPosZ + (viewer.posZ - viewer.lastTickPosZ) * partialTicks;

        Region spawn = regions.manager().spawnRegion(server, dimension);
        for (Region r : regions.manager().all(server, dimension)) {
            if (!r.visible) {
                continue;
            }
            if (distanceToBox(vx, vy, vz, r) > 128.0) {
                continue; // render budget: far regions stay in the waypoint list only
            }
            RenderUtil.boxEdges(r.minX, r.minY, r.minZ, r.maxX + 1.0, r.maxY + 1.0, r.maxZ + 1.0,
                    r == spawn ? net.zaminmc.abaser.core.config.ConfigCache.regionSpawnColor
                            : net.zaminmc.abaser.core.config.ConfigCache.regionColor);
        }
        for (Waypoint w : waypoints) {
            if (distance(vx, vy, vz, w.x, w.y, w.z) > 128.0) {
                continue;
            }
            int color = w.kind == Waypoint.Kind.DEATH
                    ? net.zaminmc.abaser.core.config.ConfigCache.regionDeathColor
                    : net.zaminmc.abaser.core.config.ConfigCache.regionSpawnColor;
            RenderUtil.line(w.x - 0.4, w.y - BEAM_HEIGHT, w.z, w.x - 0.4, w.y + 1.0, w.z, color);
            RenderUtil.line(w.x + 0.4, w.y - BEAM_HEIGHT, w.z, w.x + 0.4, w.y + 1.0, w.z, color);
            RenderUtil.line(w.x, w.y - BEAM_HEIGHT, w.z - 0.4, w.x, w.y - BEAM_HEIGHT, w.z + 0.4, color);
        }
        RenderUtil.endLines();
    }

    /** Screen-space pass (overlay layer): one readable label per waypoint. */
    public void renderOverlay(Minecraft mc, ScaledResolution res, float partialTicks) {
        if (mc.thePlayer == null || mc.theWorld == null
                || !net.zaminmc.abaser.core.config.ConfigCache.regionRender) {
            return;
        }
        AbaserRegions regions = AbaserRegions.get();
        if (regions == null) {
            return;
        }
        List<Waypoint> waypoints = regions.manager().waypoints(ClientContext.serverAddress(), ClientContext.dimension());
        if (waypoints.isEmpty()) {
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        float scaleFactor = res.getScaleFactor();
        float scale = 1.0F / scaleFactor;
        GlStateManager.scale(scale, scale, 1.0F);
        Entity viewer = mc.getRenderViewEntity() == null ? mc.thePlayer : mc.getRenderViewEntity();
        double px = viewer.posX, py = viewer.posY + viewer.getEyeHeight(), pz = viewer.posZ;

        float[] out = new float[3];
        for (Waypoint w : waypoints) {
            if (!net.zaminmc.abaser.esp.EspProjection.project(w.x, w.y + 1.2, w.z, out)) {
                continue;
            }
            double dx = w.x - px, dy = w.y - py, dz = w.z - pz;
            double distance = MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
            if (distance > 128.0) {
                continue;
            }
            String label = w.label + " (" + (int) distance + "m)";
            int width = mc.fontRendererObj.getStringWidth(label);
            int x = (int) (out[0] / scaleFactor) - width / 2;
            int y = (int) (out[1] / scaleFactor);
            mc.fontRendererObj.drawStringWithShadow(label, x, y, w.kind == Waypoint.Kind.DEATH ? 0xFFFF6B61 : 0xFFFFD166);
        }
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static double distanceToBox(double x, double y, double z, Region r) {
        double cx = clamp(x, r.minX, r.maxX + 1.0);
        double cy = clamp(y, r.minY, r.maxY + 1.0);
        double cz = clamp(z, r.minZ, r.maxZ + 1.0);
        return distance(x, y, z, cx, cy, cz);
    }

    private static double clamp(double v, double min, double max) {
        return v < min ? min : (v > max ? max : v);
    }

    private static double distance(double x1, double y1, double z1, double x2, double y2, double z2) {
        double dx = x1 - x2, dy = y1 - y2, dz = z1 - z2;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
