package net.zaminmc.abaser.esp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.GLU;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * World -> screen projection, shared by the ESP overlay and the waypoint
 * labels.
 *
 * The matrices are captured once per frame inside RenderWorldLastEvent (the
 * only point where the world render transform is authoritative) and reused
 * during the overlay pass — a consistent snapshot instead of per-call GL
 * reads against whatever matrix is bound there.
 *
 * Coordinates are real framebuffer pixels; callers divide by the current GUI
 * scale factor when drawing with font/scaled coordinates.
 */
public final class EspProjection {

    // LWJGL 2 rejects heap buffers in GL reads ("FloatBuffer is not direct")
    // — everything here must be a direct, native-ordered buffer.
    private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);
    private static final IntBuffer VIEWPORT = BufferUtils.createIntBuffer(16);
    private static final FloatBuffer OUT = BufferUtils.createFloatBuffer(3);

    private static boolean captured;

    private EspProjection() {
    }

    /** Snapshot the world render transform (call inside RenderWorldLastEvent). */
    public static void capture() {
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        GL11.glGetInteger(GL11.GL_VIEWPORT, VIEWPORT);
        captured = true;
    }

    /** Frame boundary: stale snapshots must never leak into the next one. */
    public static void invalidate() {
        captured = false;
    }

    /**
     * Projects a world point to framebuffer pixels.
     *
     * @param out float[3]: x, y (top-left origin), z depth — or null when the
     *            point is behind the camera / no snapshot exists.
     */
    public static boolean project(double x, double y, double z, float[] out) {
        if (!captured) {
            return false;
        }
        RenderManager rm = Minecraft.getMinecraft().getRenderManager();
        GLU.gluProject((float) (x - rm.viewerPosX), (float) (y - rm.viewerPosY), (float) (z - rm.viewerPosZ),
                MODELVIEW, PROJECTION, VIEWPORT, OUT);
        float wx = OUT.get(0), wy = OUT.get(1), wz = OUT.get(2);
        if (wz < 0.0F || wz > 1.0F) {
            return false;
        }
        out[0] = wx;
        // GL y grows upwards, the HUD draws top-down
        out[1] = VIEWPORT.get(3) - wy;
        out[2] = wz;
        return true;
    }

    /**
     * Projects the 8 corners of an interpolated entity box into screen space.
     *
     * @param out float[4]: minX, minY, maxX, maxY in framebuffer pixels — or
     *            null when the entity is fully behind the camera.
     */
    public static boolean projectBox(Entity entity, float partialTicks, float[] out) {
        if (!captured) {
            return false;
        }
        double ix = lastX(entity) + (entity.posX - lastX(entity)) * partialTicks;
        double iy = lastY(entity) + (entity.posY - lastY(entity)) * partialTicks;
        double iz = lastZ(entity) + (entity.posZ - lastZ(entity)) * partialTicks;
        AxisAlignedBB box = entity.getEntityBoundingBox();
        double dx = ix - entity.posX;
        double dy = iy - entity.posY;
        double dz = iz - entity.posZ;
        AxisAlignedBB interp = box.offset(dx, dy, dz);

        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        float[] p = new float[3];
        int visible = 0;
        for (int cx = 0; cx <= 1; cx++) {
            for (int cy = 0; cy <= 1; cy++) {
                for (int cz = 0; cz <= 1; cz++) {
                    if (!project(cx == 0 ? interp.minX : interp.maxX,
                            cy == 0 ? interp.minY : interp.maxY,
                            cz == 0 ? interp.minZ : interp.maxZ, p)) {
                        continue;
                    }
                    visible++;
                    minX = Math.min(minX, p[0]);
                    minY = Math.min(minY, p[1]);
                    maxX = Math.max(maxX, p[0]);
                    maxY = Math.max(maxY, p[1]);
                }
            }
        }
        if (visible == 0) {
            return false;
        }
        out[0] = minX;
        out[1] = minY;
        out[2] = maxX;
        out[3] = maxY;
        return true;
    }

    private static double lastX(Entity e) { return e.prevPosX; }
    private static double lastY(Entity e) { return e.prevPosY; }
    private static double lastZ(Entity e) { return e.prevPosZ; }
}
