package net.zaminmc.abaser.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.ChatComponentText;

/**
 * Safe chat/command helpers (plan §3.1 util).
 */
public final class ChatUtil {

    private ChatUtil() {
    }

    /** Sends a command to the server ("/..." form). Null-player safe. */
    public static void sendCommand(EntityPlayerSP player, String command) {
        if (player != null && command != null && !command.isEmpty()) {
            player.sendChatMessage(command);
        }
    }

    /** Sends a public chat message (announcements). Null-player safe. */
    public static void sendChat(EntityPlayerSP player, String message) {
        if (player != null && message != null && !message.isEmpty()) {
            player.sendChatMessage(message);
        }
    }

    /** Shows a local client-side message (never sent to the server). */
    public static void localMessage(String text) {
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (player != null && text != null) {
            player.addChatMessage(new ChatComponentText(text));
        }
    }

    /** ASPA-styled local message prefix. */
    public static String prefix(String text) {
        return "\u00a7d[Abaser]\u00a77 " + text;
    }
}
