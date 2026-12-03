package net.zaminmc.abaser.esp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.util.RenderUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Player ESP renderer: interpolated 3D boxes, tracers and 2D screen-space
 * information for the players the client actually tracks. Uses only what
 * the client world already knows — no extra requests, no invented state.
 *
 * One shared pass builds the frame snapshot ({@link PlayerInfo}) that both
 * the world pass (boxes, tracers) and the overlay pass (2D info) consume.
 */
public final class EspRenderer {

    /** One tracked player's frame data (rebuilt every frame, no allocation-heavy logic). */
    public static final class PlayerInfo {
        public EntityPlayer player;
        public double x, y, z;          // interpolated feet position
        public double boxMinX, boxMinY, boxMinZ, boxMaxX, boxMaxY, boxMaxZ;
        public String name;
        public float health;
        public float absorption;
        public int armorPoints;
        public String heldItem = "";
        public double distance;
    }

    private final List<PlayerInfo> frame = new ArrayList<PlayerInfo>();

    /** Builds the frame snapshot from the client world (called once per frame). */
    public void buildFrame(Minecraft mc, float partialTicks, double maxDistance) {
        frame.clear();
        if (mc.thePlayer == null || mc.theWorld == null || !espActive()) {
            return;
        }
        EntityPlayerSP self = mc.thePlayer;
        for (Object o : mc.theWorld.playerEntities) {
            if (!(o instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer p = (EntityPlayer) o;
            if (p == self || p.isDead) {
                continue;
            }
            double distance = self.getDistanceToEntity(p);
            if (distance > maxDistance) {
                continue;
            }
            PlayerInfo info = new PlayerInfo();
            info.player = p;
            info.x = p.lastTickPosX + (p.posX - p.lastTickPosX) * partialTicks;
            info.y = p.lastTickPosY + (p.posY - p.lastTickPosY) * partialTicks;
            info.z = p.lastTickPosZ + (p.posZ - p.lastTickPosZ) * partialTicks;
            double halfWidth = p.width / 2.0;
            double height = p.height;
            info.boxMinX = info.x - halfWidth;
            info.boxMinY = info.y;
            info.boxMinZ = info.z - halfWidth;
            info.boxMaxX = info.x + halfWidth;
            info.boxMaxY = info.y + height;
            info.boxMaxZ = info.z + halfWidth;
            info.name = p.getName();
            info.health = p.getHealth();
            info.absorption = p.getAbsorptionAmount();
            info.armorPoints = p.getTotalArmorValue();
            if (p.getHeldItem() != null) {
                info.heldItem = p.getHeldItem().getDisplayName();
            }
            info.distance = distance;
            frame.add(info);
        }
    }

    public List<PlayerInfo> framePlayers() {
        return frame;
    }

    private static boolean espActive() {
        return ConfigCache.espEnabled;
    }

    // ------------------------------------------------------------------ world pass

    /** World-space pass: bounding boxes + tracers (RenderWorldLastEvent). */
    public void renderWorld(Minecraft mc, float partialTicks, double maxDistance) {
        if (frame.isEmpty()) {
            return;
        }
        boolean box = ConfigCache.espBox3d;
        boolean tracers = ConfigCache.espTracers;
        boolean throughWalls = ConfigCache.espThroughWalls;
        if (!box && !tracers) {
            return;
        }
        RenderUtil.beginLines(throughWalls);
        RenderUtil.cameraOffset();
        for (int i = 0; i < frame.size(); i++) {
            PlayerInfo info = frame.get(i);
            if (box) {
                RenderUtil.boxEdges(info.boxMinX, info.boxMinY, info.boxMinZ,
                        info.boxMaxX, info.boxMaxY, info.boxMaxZ, colorFor(info));
            }
            if (tracers) {
                Entity viewer = mc.getRenderViewEntity() == null ? mc.thePlayer : mc.getRenderViewEntity();
                double eyeY = viewer.lastTickPosY + (viewer.posY - viewer.lastTickPosY) * partialTicks
                        + viewer.getEyeHeight();
                RenderUtil.line(viewer.lastTickPosX + (viewer.posX - viewer.lastTickPosX) * partialTicks,
                        eyeY,
                        viewer.lastTickPosZ + (viewer.posZ - viewer.lastTickPosZ) * partialTicks,
                        (info.boxMinX + info.boxMaxX) / 2.0,
                        (info.boxMinY + info.boxMaxY) / 2.0,
                        (info.boxMinZ + info.boxMaxZ) / 2.0,
                        colorFor(info));
            }
        }
        RenderUtil.endLines();
    }

    /** Health-tinted ESP color: green -> red as health drops. */
    public static int colorFor(PlayerInfo info) {
        EntityPlayer p = info.player;
        float max = p.getMaxHealth() <= 0.0F ? 20.0F : p.getMaxHealth();
        float ratio = Math.max(0.0F, Math.min(1.0F, (info.health + info.absorption) / max));
        int r = (int) ((1.0F - ratio) * 255.0F);
        int g = (int) (ratio * 255.0F);
        return 0x90 << 24 | r << 16 | g << 8 | 0x40;
    }

    // ------------------------------------------------------------------ overlay pass

    /**
     * Screen-space pass: the projected 2D outline plus the info line(s) —
     * name, health, armor, held item, distance. Drawn in scaled GUI pixels.
     */
    public void renderOverlay(Minecraft mc, net.minecraft.client.gui.ScaledResolution res, float partialTicks) {
        if (frame.isEmpty()) {
            return;
        }
        float scaleFactor = res.getScaleFactor();
        double guiScale = scaleFactor;
        boolean outline2d = ConfigCache.espBox2d;
        boolean info = ConfigCache.espShowInfo;
        if (!outline2d && !info) {
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        GlStateManager.scale(1.0F / scaleFactor, 1.0F / scaleFactor, 1.0F);

        float[] box = new float[4];
        float[] point = new float[3];
        for (int i = 0; i < frame.size(); i++) {
            PlayerInfo infoData = frame.get(i);
            if (!EspProjection.projectBox(infoData.player, partialTicks, box)) {
                continue;
            }
            int x = (int) (box[0] / guiScale);
            int yTop = (int) (box[1] / guiScale);
            int x2 = (int) (box[2] / guiScale);
            int yBottom = (int) (box[3] / guiScale);
            int color = colorFor(infoData) | 0xFF000000;

            if (outline2d) {
                outlineRect(x, yTop, x2, yBottom, color);
            }
            if (info) {
                drawInfo(mc, x, yTop, x2, infoData);
            }
        }
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void outlineRect(int x1, int y1, int x2, int y2, int color) {
        net.minecraft.client.gui.Gui.drawRect(x1, y1, x2, y1 + 1, color);
        net.minecraft.client.gui.Gui.drawRect(x1, y2 - 1, x2, y2, color);
        net.minecraft.client.gui.Gui.drawRect(x1, y1, x1 + 1, y2, color);
        net.minecraft.client.gui.Gui.drawRect(x2 - 1, y1, x2, y2, color);
    }

    private static void drawInfo(Minecraft mc, int x, int yTop, int x2, PlayerInfo info) {
        StringBuilder line = new StringBuilder(64);
        line.append(info.name);
        if (ConfigCache.espShowHealth) {
            line.append(' ');
            line.append((int) Math.ceil(info.health));
            if (info.absorption > 0.0F) {
                line.append('+').append((int) Math.ceil(info.absorption));
            }
            line.append("hp");
        }
        if (ConfigCache.espShowDistance) {
            line.append(' ').append((int) info.distance).append('m');
        }
        String text = line.toString();
        int width = mc.fontRendererObj.getStringWidth(text);
        int tx = Math.max(0, ((x + x2) / 2) - width / 2);
        mc.fontRendererObj.drawStringWithShadow(text, tx, yTop - 10, 0xFFFFFFFF);

        int row = 0;
        if (ConfigCache.espShowArmor && info.armorPoints > 0) {
            mc.fontRendererObj.drawStringWithShadow(info.armorPoints + " armor",
                    x, yTop + 2 + row * 9, 0xFFC8C8C8);
            row++;
        }
        if (ConfigCache.espShowHeld && !info.heldItem.isEmpty()) {
            String held = info.heldItem;
            if (mc.fontRendererObj.getStringWidth(held) > x2 - x) {
                held = mc.fontRendererObj.trimStringToWidth(held, Math.max(20, x2 - x)) + "...";
            }
            mc.fontRendererObj.drawStringWithShadow(held, x, yTop + 2 + row * 9, 0xFFC8C8C8);
        }
    }
}
