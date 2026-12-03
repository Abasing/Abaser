package net.zaminmc.abaser.features.hudpack;


import net.zaminmc.abaser.core.command.SubCommand;
import net.zaminmc.abaser.core.config.AspaConfig;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.hud.HudLayoutScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.command.ICommandSender;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * /abaser hud ... (plan §4.7): edit (layout editor), on|off (HUD pack master).
 */
public final class HudCommands extends SubCommand {

    private final List<HudModule> modules;

    public HudCommands(List<HudModule> modules) {
        this.modules = modules;
    }

    @Override
    public String name() {
        return "hud";
    }

    @Override
    public String usage() {
        return "/abaser hud edit|on|off — layout editor / master toggle";
    }

    @Override
    public void execute(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: " + usage());
            return;
        }
        String action = args[0].toLowerCase();
        if (action.equals("edit")) {
            if (Minecraft.getMinecraft().thePlayer == null) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cJoin a world first.");
                return;
            }
            Minecraft.getMinecraft().displayGuiScreen(new HudLayoutScreen(modules));
            return;
        }
        if (action.equals("on") || action.equals("off")) {
            boolean value = action.equals("on");
            String err = AspaConfig.setOverride(ASPAConfigDir(), "hud.enabled", String.valueOf(value));
            if (err != null) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7c" + err);
                return;
            }
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77HUD pack " + (value ? "\u00a7aon" : "\u00a7coff") + "\u00a77. Edit with /abaser hud edit.");
            return;
        }
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: " + usage());
    }

    private static java.io.File ASPAConfigDir() {
        return net.zaminmc.abaser.Abaser.configDir;
    }

    @Override
    public List<String> tabComplete(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return SubCommand.filterPrefix(Arrays.asList("edit", "on", "off"), args[0]);
        }
        List<String> none = new ArrayList<String>();
        return none;
    }
}
