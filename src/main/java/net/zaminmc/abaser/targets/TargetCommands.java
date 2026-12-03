package net.zaminmc.abaser.targets;

import net.zaminmc.abaser.core.command.SubCommand;
import net.minecraft.client.Minecraft;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.entity.player.EntityPlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * /abaser target — the persistent bounty list. Adding a target queues the
 * one "/bounty <name> 1" submission through {@link TargetFeature}; the
 * amount is fixed at one and cannot be configured here.
 */
public final class TargetCommands extends SubCommand {

    private final TargetFeature feature;

    public TargetCommands(TargetFeature feature) {
        this.feature = feature;
    }

    @Override
    public String name() {
        return "target";
    }

    @Override
    public String[] aliases() {
        return new String[]{"targets"};
    }

    @Override
    public String usage() {
        return "target add|remove <player> — list|clear";
    }

    @Override
    public void execute(ICommandSender sender, String[] args) {
        TargetManager manager = feature.manager();
        if (args.length >= 2 && "add".equalsIgnoreCase(args[0])) {
            boolean ok = feature.addTarget(args[1], "command");
            send(sender, ok ? "Target added: " + args[1]
                    : args[1] + " is already a target (or not a valid name)");
            return;
        }
        if (args.length >= 2 && "remove".equalsIgnoreCase(args[0])) {
            boolean ok = manager.remove(args[1]);
            send(sender, ok ? "Target removed: " + args[1] : args[1] + " was not on the list");
            return;
        }
        if (args.length >= 1 && "clear".equalsIgnoreCase(args[0])) {
            manager.clear();
            send(sender, "Target list cleared (bounty records are kept)");
            return;
        }
        if (args.length >= 1 && "list".equalsIgnoreCase(args[0])) {
            List<String> all = manager.all();
            if (all.isEmpty()) {
                send(sender, "Target list is empty. Add one: /abaser target add <player>"
                        + " or the quick-mark keybind on a crosshair player.");
                return;
            }
            String server = net.zaminmc.abaser.regions.ClientContext.serverAddress();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < all.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(all.get(i));
                if (!server.isEmpty() && manager.bountySubmitted(server, all.get(i))) {
                    sb.append(" (bounty sent)");
                }
            }
            send(sender, "Targets (" + all.size() + "): " + sb);
            return;
        }
        send(sender, "Usage: /abaser " + usage());
    }

    @Override
    public List<String> tabComplete(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return SubCommand.filterPrefix(Arrays.asList("add", "remove", "list", "clear"), args[0]);
        }
        if (args.length == 2 && ("add".equalsIgnoreCase(args[0]) || "remove".equalsIgnoreCase(args[0]))) {
            List<String> names = new ArrayList<String>();
            try {
                for (Object o : Minecraft.getMinecraft().theWorld.playerEntities) {
                    if (o instanceof EntityPlayer) {
                        names.add(((EntityPlayer) o).getName());
                    }
                }
            } catch (Exception ignored) {}
            return SubCommand.filterPrefix(names, args[1]);
        }
        return Collections.emptyList();
    }

    private static void send(ICommandSender sender, String text) {
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.LIGHT_PURPLE + "[Abaser] " + EnumChatFormatting.GRAY + text));
    }
}
