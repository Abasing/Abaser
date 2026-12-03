package net.zaminmc.abaser.regions;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

/**
 * The client-side context the region system is scoped by: which server and
 * which dimension the player is in right now. "" means offline/singleplayer.
 */
public final class ClientContext {

    private ClientContext() {
    }

    /** The current server address ("" in singleplayer), trimmed. */
    public static String serverAddress() {
        ServerData data = Minecraft.getMinecraft().getCurrentServerData();
        return data == null ? "" : data.serverIP == null ? "" : data.serverIP.trim();
    }

    /** The player's current dimension id. */
    public static int dimension() {
        return Minecraft.getMinecraft().thePlayer == null
                ? Integer.MIN_VALUE
                : Minecraft.getMinecraft().thePlayer.dimension;
    }
}
