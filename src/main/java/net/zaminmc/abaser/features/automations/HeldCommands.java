package net.zaminmc.abaser.features.automations;


import net.zaminmc.abaser.core.command.SubCommand;
import net.zaminmc.abaser.core.config.AspaConfig;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.minecraft.command.ICommandSender;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * /abaser held ... (plan §4.6) — rule CRUD; rules persist in aspa.cfg
 * (held.rules ordered string list, §5.2).
 */
public final class HeldCommands extends SubCommand {

    private final HeldItemAutomation automation;
    private final File configDir;

    public HeldCommands(HeldItemAutomation automation, File configDir) {
        this.automation = automation;
        this.configDir = configDir;
    }

    @Override
    public String name() {
        return "held";
    }

    @Override
    public String usage() {
        return "/abaser held add <name> <item[:meta]> [name=<Display>] [cooldown=<t>] <command...>";
    }

    @Override
    public void execute(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: " + usage());
            return;
        }
        String action = args[0].toLowerCase();
        if (action.equals("add") && args.length >= 4) {
            add(sender, args);
            return;
        }
        if (action.equals("remove") && args.length >= 2) {
            if (automation.removeRule(args[1])) {
                persist();
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Rule '" + args[1] + "' removed.");
            } else {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cNo rule named '" + args[1] + "'.");
            }
            return;
        }
        if (action.equals("list") || action.equals("status")) {
            list(sender);
            return;
        }
        if ((action.equals("enable") || action.equals("disable")) && args.length >= 2) {
            ItemRule r = automation.byName(args[1]);
            if (r == null) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cNo rule named '" + args[1] + "'.");
                return;
            }
            r.enabled = action.equals("enable");
            persist();
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Rule '" + r.name + "' " + (r.enabled ? "\u00a7aenabled" : "\u00a7cdisabled") + "\u00a77.");
            return;
        }
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: " + usage());
    }

    /**
     * /abaser held add <name> <item[:meta]> [name=<Display>] [cooldown=<t>] <command...>
     * Everything after the option tokens is the command (spaces safe, §4.6).
     */
    private void add(ICommandSender sender, String[] args) {
        String name = args[1];
        String itemSpec = args[2].toLowerCase();
        if (itemSpec.indexOf('|') >= 0 || name.indexOf('|') >= 0) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cNames cannot contain '|'.");
            return;
        }
        String item = itemSpec;
        int meta = -1;
        int colon = itemSpec.indexOf(':');
        if (colon > 0) {
            try {
                meta = Integer.parseInt(itemSpec.substring(colon + 1).trim());
                item = itemSpec.substring(0, colon).trim();
            } catch (NumberFormatException ex) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cBad meta in '" + itemSpec + "'.");
                return;
            }
        }
        String displayName = null;
        int cooldown = 100;
        List<String> commandParts = new ArrayList<String>();
        for (int i = 3; i < args.length; i++) {
            String token = args[i];
            String lower = token.toLowerCase();
            if (lower.startsWith("name=") && token.length() > 5) {
                displayName = token.substring(5).replace('_', ' ');
            } else if (lower.startsWith("cooldown=") && token.length() > 9) {
                try {
                    cooldown = Integer.parseInt(token.substring(9).trim());
                } catch (NumberFormatException ex) {
                    net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cBad cooldown value.");
                    return;
                }
            } else {
                commandParts.add(token);
            }
        }
        if (commandParts.isEmpty()) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cA command is required at the end. " + usage());
            return;
        }
        StringBuilder command = new StringBuilder();
        for (int i = 0; i < commandParts.size(); i++) {
            if (i > 0) {
                command.append(' ');
            }
            command.append(commandParts.get(i));
        }
        ItemRule.Mode mode = ItemRule.Mode.ONCE_ON_SELECT;
        // cooldown= token present (>0) selects COOLDOWN mode (§4.6 syntax note)
        boolean hasCooldownOption = false;
        for (int i = 3; i < args.length; i++) {
            if (args[i].toLowerCase().startsWith("cooldown=")) {
                hasCooldownOption = true;
            }
        }
        if (hasCooldownOption) {
            mode = ItemRule.Mode.COOLDOWN;
        }
        ItemRule rule = new ItemRule(name, item, meta, displayName, mode, cooldown, command.toString());
        if (!automation.addRule(rule)) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cA rule named '" + name + "' already exists.");
            return;
        }
        persist();
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Rule '\u00a7f" + name + "\u00a77' added: " + item + (meta == -1 ? "" : ":" + meta)
                + (displayName == null ? "" : " name=" + displayName)
                + " mode=" + (mode == ItemRule.Mode.COOLDOWN ? "cooldown " + cooldown + "t" : "once")
                + " \u00a78-> " + command);
    }

    private void list(ICommandSender sender) {
        if (automation.rules().isEmpty()) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77No held-item rules. " + usage());
            return;
        }
        for (ItemRule r : automation.rules()) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, " \u00a7f" + r.name + "\u00a78 | " + r.item + (r.meta == -1 ? "" : ":" + r.meta)
                    + (r.displayName == null ? "" : " name=" + r.displayName)
                    + " " + (r.mode == ItemRule.Mode.COOLDOWN ? "cooldown " + r.cooldownTicks + "t" : "once")
                    + (r.enabled ? "\u00a7a on" : "\u00a7c off") + "\u00a78 -> " + r.command);
        }
    }

    /** Encode all rules into aspa.cfg (held.rules list) via the single write path. */
    private void persist() {
        List<String> encoded = new ArrayList<String>();
        for (ItemRule r : automation.rules()) {
            encoded.add(r.encode());
        }
        AspaConfig.setHeldRules(configDir, encoded.toArray(new String[encoded.size()]));
    }

    @Override
    public List<String> tabComplete(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return SubCommand.filterPrefix(Arrays.asList("add", "remove", "list", "enable", "disable", "status"), args[0]);
        }
        if (args.length == 2 && !args[0].equalsIgnoreCase("add")) {
            List<String> names = new ArrayList<String>();
            for (ItemRule r : automation.rules()) {
                names.add(r.name);
            }
            return SubCommand.filterPrefix(names, args[1]);
        }
        return java.util.Collections.emptyList();
    }
}
