package net.zaminmc.abaser.regions;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.feature.LifecycleAware;
import net.zaminmc.abaser.util.ChatUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.io.File;

/**
 * The region feature glue: owns the store, the two-corner selection, the
 * renderer, the death waypoint capture and the Shift + right-click waypoint
 * navigation.
 *
 * Regions are client-side memory only. Navigating one sends the configured
 * "/home <name>" through the normal chat path and the server does the
 * teleporting — nothing here ever moves the player.
 */
public final class AbaserRegions implements LifecycleAware {

    private static AbaserRegions instance;

    private final RegionManager manager;
    private final RegionSelection selection = new RegionSelection();
    private final RegionRenderer renderer = new RegionRenderer();

    /** Duplicate-command guard: one navigation per waypoint per second. */
    private String lastSentKey = "";
    private int lastSentTick = -1000;
    private int tickCounter;

    public AbaserRegions(File configDir) {
        instance = this;
        this.manager = new RegionManager(configDir);
    }

    public static AbaserRegions get() {
        return instance;
    }

    public RegionManager manager() {
        return manager;
    }

    public RegionSelection selection() {
        return selection;
    }

    public RegionRenderer renderer() {
        return renderer;
    }

    // ------------------------------------------------------------------ tick

    public void onClientTick() {
        tickCounter++;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null) {
            selection.invalidateIfScopeChanged(ClientContext.serverAddress(), ClientContext.dimension());
        }
    }

    // ------------------------------------------------------------------ interaction

    /**
     * Shift + right-click on a recognized waypoint marker resolves its home
     * command and sends it once. Ordinary right-clicks without Shift (or
     * without a waypoint under the crosshair) are untouched.
     */
    public void onPlayerInteract(PlayerInteractEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || event.entityPlayer != mc.thePlayer) {
            return;
        }
        boolean rightClick = event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
                || event.action == PlayerInteractEvent.Action.RIGHT_CLICK_AIR;
        if (!rightClick) {
            return;
        }
        if (!mc.gameSettings.keyBindSneak.isKeyDown()) {
            return;
        }
        Waypoint waypoint = waypointUnderCrosshair();
        if (waypoint == null) {
            return;
        }
        // the interaction is consumed here: blocks behind the marker are not
        // placed, the command fires exactly once
        if (event.isCancelable()) {
            event.setCanceled(true);
        }
        navigate(waypoint);
    }

    /** The closest waypoint marker within a small cone around the crosshair. */
    private Waypoint waypointUnderCrosshair() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY) {
            // an entity is in the way: never steal its interaction
            if (mc.objectMouseOver != null) return null;
        }
        String server = ClientContext.serverAddress();
        int dimension = ClientContext.dimension();
        java.util.List<Waypoint> waypoints = manager.waypoints(server, dimension);
        if (waypoints.isEmpty()) {
            return null;
        }
        Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
        Vec3 look = mc.thePlayer.getLook(1.0F);
        Waypoint best = null;
        double bestDistance = Double.MAX_VALUE;
        final double maxAngle = Math.toRadians(5.0);
        final double maxRange = 8.0;
        for (Waypoint w : waypoints) {
            double dx = w.x - eye.xCoord, dy = (w.y + 1.0) - eye.yCoord, dz = w.z - eye.zCoord;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > maxRange) {
                continue;
            }
            double dot = (dx * look.xCoord + dy * look.yCoord + dz * look.zCoord) / distance;
            if (dot < Math.cos(maxAngle)) {
                continue;
            }
            if (distance < bestDistance) {
                bestDistance = distance;
                best = w;
            }
        }
        return best;
    }

    private void navigate(Waypoint waypoint) {
        if (tickCounter - lastSentTick < 20 && waypointKey(waypoint).equals(lastSentKey)) {
            return; // one click is one navigation
        }
        lastSentKey = waypointKey(waypoint);
        lastSentTick = tickCounter;
        if (waypoint.homeCommand.isEmpty()) {
            ChatUtil.localMessage(EnumChatFormatting.LIGHT_PURPLE + "[Abaser] " + EnumChatFormatting.GRAY
                    + "This waypoint has no home configured yet."
                    + (waypoint.kind == Waypoint.Kind.DEATH
                    ? " Set one with " + EnumChatFormatting.WHITE + "/abaser region deathhome <name>"
                    : " Set one with " + EnumChatFormatting.WHITE + "/abaser region home " + waypoint.label + " <homename>"));
            return;
        }
        if (!waypoint.homeCommand.startsWith("/home ")) {
            AspDebugger.log("WAYPOINT: refusing non-/home navigation command");
            return;
        }
        ChatUtil.sendCommand(Minecraft.getMinecraft().thePlayer, waypoint.homeCommand);
        ChatUtil.localMessage(EnumChatFormatting.LIGHT_PURPLE + "[Abaser] " + EnumChatFormatting.GRAY
                + "Navigating: " + EnumChatFormatting.WHITE + waypoint.homeCommand);
    }

    private static String waypointKey(Waypoint w) {
        return w.kind + ":" + w.label + ":" + Math.round(w.x) + "," + Math.round(w.y) + "," + Math.round(w.z);
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onDeath() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) {
            return;
        }
        DeathLocation previous = manager.death();
        DeathLocation death = new DeathLocation();
        death.server = ClientContext.serverAddress();
        death.dimension = ClientContext.dimension();
        death.x = mc.thePlayer.posX;
        death.y = mc.thePlayer.posY;
        death.z = mc.thePlayer.posZ;
        death.timestamp = System.currentTimeMillis();
        // a re-death in the same slot keeps the configured death home
        if (previous.matches(death.server, death.dimension)) {
            death.homeCommand = previous.homeCommand;
        }
        manager.setDeath(death);
        AspDebugger.log("DEATH WAYPOINT: recorded " + death.x + " " + death.y + " " + death.z
                + " (" + death.server + ", dim " + death.dimension + ")");
    }

    @Override
    public void onRespawn() {
        // the death marker intentionally survives the respawn
    }

    @Override
    public void onWorldUnload() {
        selection.clear();
    }

    @Override
    public void onDimensionChange() {
        selection.clear();
    }

    @Override
    public void onServerChange() {
        selection.clear();
    }
}
