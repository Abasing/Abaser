package net.zaminmc.abaser.features.guider;

import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.feature.Feature;
import net.zaminmc.abaser.core.feature.LifecycleAware;
import net.zaminmc.abaser.core.hud.OverlayRenderer;
import net.zaminmc.abaser.core.input.InputManager;
import net.zaminmc.abaser.util.ChatUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import org.lwjgl.opengl.GL11;

import java.util.Locale;

/**
 * Event Guider (plan §4.10, v2.1.0): waypoint navigation for server events.
 *
 * The server announces events in chat ("Event started on island stonehenge at
 * 108.5/97/2.5 Event ends in 10m"); the guider parses the line and shows:
 *  - a HUD arrow orbiting the crosshair pointing toward the target
 *    (direction-to-turn semantics, see {@link GuiderMath}),
 *  - an info line under the crosshair (name, distance, remaining time),
 *  - a translucent vertical beam at the target location, visible through
 *    terrain, plus a small base plate marking the exact spot.
 *
 * Wiring (§3.2 unchanged: features never subscribe to Forge directly):
 *  - chat lines and RenderWorldLastEvent are routed by ForgeEventHub,
 *  - the overlay (arrow + label) renders through the OverlayRenderer layer
 *    pass — independent of the HUD-pack master toggle,
 *  - the optional keybind (default unbound) clears/restores the waypoint.
 */
public final class EventGuider implements Feature, LifecycleAware, OverlayRenderer.Layer {

    private final Minecraft mc;
    private final InputManager input;
    private final EventChatParser parser = new EventChatParser();

    private Waypoint waypoint;
    /** Most recently cleared waypoint — one-press restore target. */
    private Waypoint lastCleared;

    public EventGuider(Minecraft mc, InputManager input) {
        this.mc = mc;
        this.input = input;
    }

    // ------------------------------------------------------------------ Feature

    @Override
    public String id() {
        return "guider";
    }

    @Override
    public boolean isEnabled() {
        return ConfigCache.guiderEnabled;
    }

    @Override
    public void onClientTick() {
        if (input != null && input.consumePress("guider")) {
            if (waypoint != null) {
                String label = waypoint.label;
                stashAndClear();
                ChatUtil.localMessage(ChatUtil.prefix("\u00a77Waypoint \u00a7f" + label + "\u00a77 cleared \u2014 press again to restore."));
            } else {
                restore();
            }
        }
        if (waypoint != null && waypoint.isExpired()) {
            String label = waypoint.label;
            stashAndClear();
            ChatUtil.localMessage(ChatUtil.prefix("\u00a77Event \u00a7f" + label + "\u00a77 ended \u2014 waypoint expired."));
            AspDebugger.log("GUIDER: waypoint expired: " + label);
        }
    }

    // ------------------------------------------------------------------ chat feed (routed by ForgeEventHub)

    public void onChatLine(String rawLine) {
        if (rawLine == null || !ConfigCache.guiderEnabled || !ConfigCache.guiderAutoDetect) {
            return;
        }

        EventChatParser.EventStart start = parser.parseStart(rawLine);
        if (start != null) {
            Integer endsIn = parser.parseEndsInMinutes(rawLine);
            setWaypoint(start, endsIn);
            return;
        }

        Integer endsIn = parser.parseEndsInMinutes(rawLine);
        if (endsIn != null && waypoint != null && waypoint.fromEvent) {
            waypoint = waypoint.withExpiry(System.currentTimeMillis() + endsIn * 60_000L);
            AspDebugger.log("GUIDER: event timer refreshed to +" + endsIn + "m");
            return;
        }

        if (parser.isEnded(rawLine) && waypoint != null && waypoint.fromEvent) {
            String label = waypoint.label;
            stashAndClear();
            ChatUtil.localMessage(ChatUtil.prefix("\u00a77Event \u00a7f" + label + "\u00a77 ended \u2014 waypoint cleared."));
            AspDebugger.log("GUIDER: event ended, waypoint cleared: " + label);
        }
    }

    private void setWaypoint(EventChatParser.EventStart start, Integer endsInMinutes) {
        long expiry = endsInMinutes != null
                ? System.currentTimeMillis() + endsInMinutes.longValue() * 60_000L
                : 0L;
        Waypoint wp = new Waypoint(prettyName(start.island), start.x, start.y, start.z, expiry, true);
        waypoint = wp;
        ChatUtil.localMessage(ChatUtil.prefix("\u00a77Event waypoint: \u00a7f" + wp.label
                + "\u00a77 at \u00a7f" + fmt(wp.x) + ", " + fmt(wp.y) + ", " + fmt(wp.z)
                + (endsInMinutes != null ? "\u00a77 \u2014 ends in \u00a7f" + endsInMinutes + "m" : "")
                + "\u00a77. Follow the arrow!"));
        AspDebugger.log("GUIDER: event waypoint " + wp.label + " " + wp.x + "/" + wp.y + "/" + wp.z
                + (endsInMinutes != null ? " +" + endsInMinutes + "m" : " (no timer)"));
    }

    // ------------------------------------------------------------------ public API (commands)

    public Waypoint waypoint() {
        return waypoint;
    }

    /** Manual waypoint via /abaser goto — never expires, not auto-cleared. */
    public void setManual(double x, double y, double z, String label) {
        waypoint = new Waypoint(label, x, y, z, 0L, false);
        AspDebugger.log("GUIDER: manual waypoint " + label + " " + x + "/" + y + "/" + z);
    }

    /** Clears the active waypoint, remembering it for restore. */
    public void clear() {
        if (waypoint != null) {
            stashAndClear();
        }
    }

    /** Restores the most recently cleared waypoint (no-op when none). */
    public void restore() {
        if (waypoint == null && lastCleared != null) {
            waypoint = lastCleared;
            ChatUtil.localMessage(ChatUtil.prefix("\u00a77Waypoint restored: \u00a7f" + waypoint.label));
        } else if (waypoint == null) {
            ChatUtil.localMessage(ChatUtil.prefix("\u00a77Nothing to restore \u2014 set one with \u00a7f/abaser goto <x> <y> <z>"));
        }
    }

    private void stashAndClear() {
        lastCleared = waypoint;
        waypoint = null;
    }

    // ------------------------------------------------------------------ lifecycle (§5.1)

    @Override
    public void onDeath() {
        // keep: the event usually continues after respawn on SkyPvP
    }

    @Override
    public void onRespawn() {
    }

    @Override
    public void onWorldUnload() {
        clearSilently("world unload");
    }

    @Override
    public void onDimensionChange() {
        clearSilently("dimension change");
    }

    @Override
    public void onServerChange() {
        lastCleared = null; // coordinates from another server are meaningless
        clearSilently("server change");
    }

    private void clearSilently(String reason) {
        if (waypoint != null) {
            AspDebugger.log("GUIDER: " + reason + " — waypoint cleared (" + waypoint.label + ")");
            lastCleared = waypoint;
            waypoint = null;
        }
    }

    // ------------------------------------------------------------------ overlay layer (arrow + label)

    @Override
    public void renderOverlay(Minecraft mc, ScaledResolution res, float partialTicks) {
        if (!ConfigCache.guiderEnabled) {
            return;
        }
        Waypoint wp = waypoint;
        EntityPlayerSP p = mc.thePlayer;
        if (wp == null || p == null) {
            return;
        }

        float yaw = p.prevRotationYaw + (p.rotationYaw - p.prevRotationYaw) * partialTicks;
        float pitch = p.prevRotationPitch + (p.rotationPitch - p.prevRotationPitch) * partialTicks;
        GuiderMath.Solution s = GuiderMath.solve(p.posX, p.posY + p.getEyeHeight(), p.posZ,
                yaw, pitch, wp.x, wp.y, wp.z);

        int cx = res.getScaledWidth() / 2;
        int cy = res.getScaledHeight() / 2;
        int dist = (int) Math.round(s.distance);

        if (ConfigCache.guiderArrow && dist > ConfigCache.guiderArrivedBlocks) {
            drawArrow(cx, cy, s.angleDeg, s.aligned);
        }
        if (ConfigCache.guiderLabel) {
            drawLabel(mc, cx, cy + 58, wp, dist);
        }
    }

    /** Filled triangle orbiting the crosshair, pointing outward at the given angle. */
    private void drawArrow(int cx, int cy, double angleDeg, boolean aligned) {
        final float radius = 40.0f;
        double ax = cx + radius * Math.cos(Math.toRadians(angleDeg));
        double ay = cy - radius * Math.sin(Math.toRadians(angleDeg));

        int col = ConfigCache.guiderArrowColor;
        float r = ((col >>> 16) & 0xFF) / 255.0f;
        float g = ((col >>> 8) & 0xFF) / 255.0f;
        float b = (col & 0xFF) / 255.0f;
        float size = aligned ? 9.0f : 7.5f;

        GlStateManager.pushMatrix();
        GlStateManager.translate(ax, ay, 0.0D);
        GlStateManager.rotate((float) -angleDeg, 0.0F, 0.0F, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.disableTexture2D();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        arrowVertex(wr, size * 1.6f, 0.0f, r, g, b);   // tip
        arrowVertex(wr, -size * 0.9f, size, r, g, b);  // upper tail
        arrowVertex(wr, -size * 0.3f, 0.0f, r, g, b);  // notch
        arrowVertex(wr, size * 1.6f, 0.0f, r, g, b);   // tip
        arrowVertex(wr, -size * 0.3f, 0.0f, r, g, b);  // notch
        arrowVertex(wr, -size * 0.9f, -size, r, g, b); // lower tail
        tess.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }

    private static void arrowVertex(WorldRenderer wr, float x, float y, float r, float g, float b) {
        wr.pos(x, y, 0.0D).color(r, g, b, 1.0F).endVertex();
    }

    /** "name distance timer" info line centered below the crosshair. */
    private void drawLabel(Minecraft mc, int cx, int y, Waypoint wp, int dist) {
        StringBuilder sb = new StringBuilder();
        sb.append("\u00a76").append(wp.label);
        if (dist <= ConfigCache.guiderArrivedBlocks) {
            sb.append("\u00a7a (arrived)");
        } else {
            sb.append("\u00a7f ").append(dist).append("m");
        }
        long remain = wp.remainingMs();
        if (remain > 0L) {
            long totalSec = (remain + 999L) / 1000L;
            sb.append(remain < 60_000L ? "\u00a7c " : "\u00a78 ")
                    .append(totalSec / 60).append(':')
                    .append(String.format(Locale.ROOT, "%02d", totalSec % 60));
        }
        String text = sb.toString();
        int w = mc.fontRendererObj.getStringWidth(text);
        mc.fontRendererObj.drawStringWithShadow(text, cx - w / 2, y, 0xFFFFFFFF);
    }

    // ------------------------------------------------------------------ world beam (routed by ForgeEventHub)

    public void onRenderWorldLast(float partialTicks) {
        if (!ConfigCache.guiderEnabled || !ConfigCache.guiderBeam) {
            return;
        }
        Waypoint wp = waypoint;
        Entity view = mc.getRenderViewEntity();
        if (wp == null || view == null || mc.theWorld == null) {
            return;
        }

        double px = view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks;
        double py = view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks;
        double pz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks;

        int col = ConfigCache.guiderBeamColor;
        float r = ((col >>> 16) & 0xFF) / 255.0f;
        float g = ((col >>> 8) & 0xFF) / 255.0f;
        float b = (col & 0xFF) / 255.0f;
        float alpha = 0.30f + 0.12f * (float) Math.sin((System.currentTimeMillis() % 2000L) / 2000.0 * Math.PI * 2.0);

        GlStateManager.pushMatrix();
        GlStateManager.disableCull();
        GlStateManager.disableDepth();     // visible through terrain — that is the point
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.disableLighting();
        try {
            Tessellator tess = Tessellator.getInstance();
            WorldRenderer wr = tess.getWorldRenderer();
            wr.setTranslation(-px, -py, -pz);

            double x0 = wp.x, z0 = wp.z, y0 = wp.y, y1 = 260.0, hw = 0.35;
            wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            // four vertical faces of the beam column
            vquad(wr, x0 - hw, z0 - hw, x0 + hw, z0 - hw, y0, y1, r, g, b, alpha); // north
            vquad(wr, x0 + hw, z0 - hw, x0 + hw, z0 + hw, y0, y1, r, g, b, alpha); // east
            vquad(wr, x0 + hw, z0 + hw, x0 - hw, z0 + hw, y0, y1, r, g, b, alpha); // south
            vquad(wr, x0 - hw, z0 + hw, x0 - hw, z0 - hw, y0, y1, r, g, b, alpha); // west
            // base plate marking the exact spot
            float plate = 0.55f;
            hquad(wr, x0 - plate, z0 - plate, x0 + plate, z0 + plate, y0 + 0.06, r, g, b, alpha * 0.9f);
            tess.draw();
            wr.setTranslation(0.0D, 0.0D, 0.0D);
        } finally {
            GlStateManager.enableDepth();
            GlStateManager.enableCull();
            GlStateManager.enableTexture2D();
            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }
    }

    private static void vquad(WorldRenderer wr, double ax, double az, double bx, double bz,
                              double y0, double y1, float r, float g, float b, float a) {
        wr.pos(ax, y0, az).color(r, g, b, a).endVertex();
        wr.pos(bx, y0, bz).color(r, g, b, a).endVertex();
        wr.pos(bx, y1, bz).color(r, g, b, a).endVertex();
        wr.pos(ax, y1, az).color(r, g, b, a).endVertex();
    }

    private static void hquad(WorldRenderer wr, double x0, double z0, double x1, double z1,
                              double y, float r, float g, float b, float a) {
        wr.pos(x0, y, z0).color(r, g, b, a).endVertex();
        wr.pos(x1, y, z0).color(r, g, b, a).endVertex();
        wr.pos(x1, y, z1).color(r, g, b, a).endVertex();
        wr.pos(x0, y, z1).color(r, g, b, a).endVertex();
    }

    // ------------------------------------------------------------------ helpers

    /** "stonehenge" -> "Stonehenge" (labels come from normalized, lowercased chat). */
    static String prettyName(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "Event";
        }
        String t = raw.trim();
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    /** Short coordinate formatting: whole numbers without decimals. */
    static String fmt(double v) {
        if (v == Math.floor(v) && !Double.isInfinite(v)) {
            return String.valueOf((long) v);
        }
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
