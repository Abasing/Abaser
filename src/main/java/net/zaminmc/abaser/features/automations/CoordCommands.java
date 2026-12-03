package net.zaminmc.abaser.features.automations;


import net.zaminmc.abaser.core.command.SubCommand;
import net.zaminmc.abaser.core.config.AspaConfig;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.minecraft.command.ICommandSender;

import java.io.File;
import java.util.Arrays;
import java.util.List;

/**
 * /abaser coords ... (plan §4.5) — configure the coordinate automation.
 * Condition specs: off | exact v | <= v | >= v | range a b.
 */
public final class CoordCommands extends SubCommand {

    private final CoordAutomation automation;
    private final File configDir;

    public CoordCommands(CoordAutomation automation, File configDir) {
        this.automation = automation;
        this.configDir = configDir;
    }

    @Override
    public String name() {
        return "coords";
    }

    @Override
    public String usage() {
        return "/abaser coords enable|disable|status|command <cmd>|<axis> <off|exact v|<= v|>= v|range a b>";
    }

    @Override
    public void execute(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: " + usage());
            return;
        }
        String action = args[0].toLowerCase();
        if (action.equals("enable") || action.equals("disable")) {
            boolean value = action.equals("enable");
            String err = AspaConfig.setOverride(configDir, "coord.enabled", String.valueOf(value));
            if (err != null) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7c" + err);
                return;
            }
            automation.setEnabled(value);
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Coordinate automation " + (value ? "\u00a7aenabled" : "\u00a7cdisabled") + "\u00a77.");
            return;
        }
        if (action.equals("status")) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77" + automation.describe() + "\u00a78 | rearm=" + ConfigCache.coordRearmDelayTicks + "t"
                    + " cooldown=" + ConfigCache.coordCooldownTicks + "t"
                    + " teleportGuard=" + ConfigCache.coordTeleportGuardBlocks + "b"
                    + (ConfigCache.coordEnabled ? "\u00a7a on" : "\u00a7c off"));
            return;
        }
        if (action.equals("command") && args.length >= 2) {
            StringBuilder cmd = new StringBuilder();
            for (int i = 1; i < args.length; i++) {
                if (i > 1) {
                    cmd.append(' ');
                }
                cmd.append(args[i]);
            }
            String err = AspaConfig.setOverride(configDir, "coord.command", cmd.toString());
            if (err != null) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7c" + err);
                return;
            }
            automation.setCommand(cmd.toString());
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Command set: \u00a7f" + cmd);
            return;
        }
        if ((action.equals("x") || action.equals("y") || action.equals("z")) && args.length >= 2) {
            String spec = joinFrom(args, 1);
            AxisCondition cond = AxisCondition.parse(spec);
            String key = "coord." + action;
            String err = AspaConfig.setOverride(configDir, key, spec);
            if (err != null) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7c" + err);
                return;
            }
            automation.setAxis(action, cond);
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77" + action.toUpperCase() + " condition: \u00a7f" + cond.describe(action.toUpperCase())
                    + (cond.isOff() ? "\u00a78 (axis off)" : ""));
            return;
        }
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: " + usage());
    }

    private static String joinFrom(String[] args, int from) {
        StringBuilder out = new StringBuilder();
        for (int i = from; i < args.length; i++) {
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(args[i]);
        }
        return out.toString();
    }

    @Override
    public List<String> tabComplete(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return SubCommand.filterPrefix(Arrays.asList("enable", "disable", "status", "command", "x", "y", "z"), args[0]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("x") || args[0].equalsIgnoreCase("y") || args[0].equalsIgnoreCase("z"))) {
            return SubCommand.filterPrefix(Arrays.asList("off", "exact", "<=", ">=", "range"), args[1]);
        }
        return java.util.Collections.emptyList();
    }
}
