package net.zaminmc.abaser.projectile;

import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.util.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.zaminmc.abaser.esp.EspProjection;

import java.util.List;

/**
 * Trajectory rendering: one smooth polyline per prediction plus a distinct
 * collision marker at the end (cross for blocks, filled diamond for entity
 * hits). Colors are per projectile type from the config.
 */
public final class TrajectoryRenderer {

    private final ProjectilePredictor predictor;

    public TrajectoryRenderer(ProjectilePredictor predictor) {
        this.predictor = predictor;
    }

    /** World-space pass: polylines + markers. */
    public void renderWorld(float partialTicks) {
        List<ProjectilePredictor.Prediction> predictions = predictor.predictions;
        if (predictions.isEmpty()) {
            return;
        }
        RenderUtil.beginLines(false);
        RenderUtil.cameraOffset();
        for (int i = 0; i < predictions.size(); i++) {
            ProjectilePredictor.Prediction p = predictions.get(i);
            int color = colorFor(p.kind);
            List<double[]> points = p.result.points;
            for (int j = 0; j < points.size() - 1; j++) {
                double[] a = points.get(j);
                double[] b = points.get(j + 1);
                RenderUtil.line(a[0], a[1], a[2], b[0], b[1], b[2], color);
            }
            double[] end = points.get(points.size() - 1);
            int markerColor = p.result.hitEntity ? 0xFFFF3B30 : 0xFFFFC24B;
            marker(end[0], end[1], end[2], markerColor);
        }
        RenderUtil.endLines();
    }

    /** A small 3D cross as the collision marker. */
    private static void marker(double x, double y, double z, int color) {
        double s = 0.25;
        RenderUtil.line(x - s, y, z, x + s, y, z, color);
        RenderUtil.line(x, y - s, z, x, y + s, z, color);
        RenderUtil.line(x, y, z - s, x, y, z + s, color);
    }

    /** Gold for arrows, blue for throwables, gray for the rest. */
    public static int colorFor(TrajectorySimulator.Kind kind) {
        switch (kind) {
            case ARROW: return 0xCCFFC744;
            case SNOWBALL: case EGG: case ENDER_PEARL: case SPLASH_POTION:
                return 0xCC64D2FF;
            case FISHING_BOBBER: return 0xCCC8C8C8;
            default: return 0xCCFFFFFF;
        }
    }

    /** Screen-space pass: flight time + distance at the impact point. */
    public void renderOverlay(Minecraft mc, ScaledResolution res, float partialTicks) {
        List<ProjectilePredictor.Prediction> predictions = predictor.predictions;
        if (predictions.isEmpty() || !ConfigCache.projShowInfo) {
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        float scaleFactor = res.getScaleFactor();
        GlStateManager.scale(1.0F / scaleFactor, 1.0F / scaleFactor, 1.0F);
        float[] out = new float[3];
        for (int i = 0; i < predictions.size(); i++) {
            ProjectilePredictor.Prediction p = predictions.get(i);
            double[] end = p.result.points.get(p.result.points.size() - 1);
            if (!EspProjection.project(end[0], end[1] + 0.3, end[2], out)) {
                continue;
            }
            String label = p.result.hitEntity ? "HIT " : p.result.hitBlock ? "BLOCK " : "";
            label += p.result.ticks + "t (" + (int) p.result.flightDistance + "m)";
            int x = (int) (out[0] / scaleFactor) - mc.fontRendererObj.getStringWidth(label) / 2;
            int y = (int) (out[1] / scaleFactor);
            mc.fontRendererObj.drawStringWithShadow(label, x, y, colorFor(p.kind) | 0xFF000000);
        }
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        RenderHelper.disableStandardItemLighting();
    }
}
