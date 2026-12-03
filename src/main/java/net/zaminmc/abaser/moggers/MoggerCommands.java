package net.zaminmc.abaser.moggers;

import net.zaminmc.abaser.core.command.SubCommand;
import net.minecraft.client.Minecraft;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * /abaser mogger — the announcement list. Only the server's confirmed
 * "You have killed" message triggers an announcement; the template,
 * cooldown and list are managed here.
 */
public final class MoggerCommands extends SubCommand {

    private final MoggerFeature feature;

    public MoggerCommands(MoggerFeature feature) {
        this.feature = feature;
    }

    @Override
    public String name() {
        return "mogger";
    }

    @Override
    public String[] aliases() {
        return new String[]{"moggers"};
    }

    @Override
    public String usage() {
        return "mogger add|remove <player> — list|clear — template <text with <player>> — cooldown <seconds>";
    }

    @Override
    public void execute(ICommandSender sender, String[] args) {
        MoggerManager manager = feature.manager();
        if (args.length >= 2 && "add".equalsIgnoreCase(args[0])) {
            boolean ok = manager.add(args[1]);
            send(sender, ok ? "Mogger added: " + args[1] + " (" + manager.size() + " in list)"
                    : args[1] + " is already a mogger (or not a valid name)");
            return;
        }
        if (args.length >= 2 && "remove".equalsIgnoreCase(args[0])) {
            boolean ok = manager.remove(args[1]);
            send(sender, ok ? "Mogger removed: " + args[1] : args[1] + " was not on the list");
            return;
        }
        if (args.length >= 1 && "clear".equalsIgnoreCase(args[0])) {
            manager.clear();
            send(sender, "Mogger list cleared");
            return;
        }
        if (args.length >= 1 && "list".equalsIgnoreCase(args[0])) {
            List<String> all = manager.all();
            if (all.isEmpty()) {
                send(sender, "Mogger list is empty. Add one: /abaser mogger add <player>");
                return;
            }
            send(sender, "Moggers (" + all.size() + "): " + String.join(", ", all));
            send(sender, "Template: \"" + manager.template() + "\", cooldown: "
                    + manager.cooldownTicks() + "t");
            return;
        }
        if (args.length >= 2 && "template".equalsIgnoreCase(args[0])) {
            StringBuilder value = new StringBuilder();
            for (int i = 1; i < args.length; i++) {
                if (i > 1) value.append(' ');
                value.append(args[i]);
            }
            if (!value.toString().contains(MoggerManager.PLACEHOLDER)) {
                send(sender, "The template must contain " + MoggerManager.PLACEHOLDER
                        + " — it is replaced with the victim's name.");
                return;
            }
            manager.setTemplate(value.toString());
            send(sender, "Announcement template set: \"" + manager.template() + "\"");
            return;
        }
        if (args.length >= 2 && "cooldown".equalsIgnoreCase(args[0])) {
            try {
                int seconds = Integer.parseInt(args[1].trim());
                manager.setCooldownTicks(seconds * 20);
                send(sender, "Announcement cooldown set to " + seconds + "s");
            } catch (NumberFormatException ex) {
                send(sender, "Cooldown must be a number of seconds.");
            }
            return;
        }
        send(sender, "Usage: /abaser " + usage());
    }

    @Override
    public List<String> tabComplete(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<String>();
            options.add("add");
            options.add("remove");
            options.add("list");
            options.add("clear");
            options.add("template");
            options.add("cooldown");
            return SubCommand.filterPrefix(options, args[0]);
        }
        if (args.length == 2 && ("add".equalsIgnoreCase(args[0]) || "remove".equalsIgnoreCase(args[0]))) {
            return SubCommand.filterPrefix(playerNames(), args[1]);
        }
        return java.util.Collections.emptyList();
    }

    private static List<String> playerNames() {
        List<String> names = new ArrayList<String>();
        try {
            for (Object o : net.minecraft.client.Minecraft.getMinecraft().theWorld.playerEntities) {
                if (o instanceof net.minecraft.entity.player.EntityPlayer) {
                    names.add(((net.minecraft.entity.player.EntityPlayer) o).getName());
                }
            }
        } catch (Exception ignored) {}
        return names;
    }

    private static void send(ICommandSender sender, String text) {
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.LIGHT_PURPLE + "[Abaser] " + EnumChatFormatting.GRAY + text));
    }
}
