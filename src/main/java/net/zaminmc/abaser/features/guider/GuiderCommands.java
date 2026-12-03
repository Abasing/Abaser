package net.zaminmc.abaser.features.guider;


import net.zaminmc.abaser.core.command.SubCommand;
import net.zaminmc.abaser.core.config.AspaConfig;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.util.ChatUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.command.ICommandSender;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * /abaser guider ... (plan §4.10, v2.1.0): event waypoint navigation.
 *
 * <pre>
 *   /abaser guider                          status (waypoint + toggles)
 *   /abaser guider set &lt;x&gt; &lt;y&gt; &lt;z&gt; [label]  manual waypoint (no expiry)
 *   /abaser guider clear | restore
 *   /abaser guider on | off                 master toggle
 *   /abaser guider arrow|beam|label|detect on|off
 *   /abaser guider color arrow|beam #RRGGBB
 *   /abaser goto &lt;x&gt; &lt;y&gt; &lt;z&gt;               alias: numeric-first = set; "clear" = clear
 * </pre>
 */
public final class GuiderCommands extends SubCommand {

    private static final List<String> ACTIONS = Arrays.asList(
            "set", "clear", "restore", "on", "off", "status", "arrow", "beam", "label", "detect", "color");

    private final EventGuider guider;

    public GuiderCommands(EventGuider guider) {
        this.guider = guider;
    }

    @Override
    public String name() {
        return "guider";
    }

    @Override
    public String[] aliases() {
        return new String[]{"goto", "wp"};
    }

    @Override
    public String usage() {
        return "/abaser goto <x> <y> <z> [label] | guider clear|restore|on|off|color — event waypoint navigation";
    }

    @Override
    public void execute(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            status(sender);
            return;
        }
        String first = args[0].toLowerCase();

        // /abaser goto <x> <y> <z> — numeric shortcut straight into set
        if (isNumeric(first)) {
            setFromArgs(sender, args, 0);
            return;
        }

        if (first.equals("set")) {
            setFromArgs(sender, args, 1);
        } else if (first.equals("clear")) {
            guider.clear();
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, ChatUtil.prefix("Waypoint cleared."));
        } else if (first.equals("restore")) {
            guider.restore();
        } else if (first.equals("status")) {
            status(sender);
        } else if (first.equals("on") || first.equals("off")) {
            toggle(sender, "guider.enabled", first.equals("on"), "Guider");
        } else if (first.equals("arrow") || first.equals("beam") || first.equals("label")) {
            boolArg(sender, args, "guider." + first);
        } else if (first.equals("detect")) {
            boolArg(sender, args, "guider.autoDetect");
        } else if (first.equals("color")) {
            color(sender, args);
        } else {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: " + usage());
        }
    }

    private void setFromArgs(ICommandSender sender, String[] args, int off) {
        if (args.length < off + 3) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: /abaser goto <x> <y> <z> [label]");
            return;
        }
        double x, y, z;
        try {
            x = Double.parseDouble(args[off]);
            y = Double.parseDouble(args[off + 1]);
            z = Double.parseDouble(args[off + 2]);
        } catch (NumberFormatException ex) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cNot a number: " + args[off] + " " + args[off + 1] + " " + args[off + 2]);
            return;
        }
        if (Math.abs(x) > 30_000_000.0 || Math.abs(z) > 30_000_000.0 || y < 0.0 || y > 256.0) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cCoordinates out of range (|x|,|z| <= 30,000,000; 0 <= y <= 256).");
            return;
        }
        StringBuilder label = new StringBuilder();
        for (int i = off + 3; i < args.length; i++) {
            if (label.length() > 0) {
                label.append(' ');
            }
            label.append(args[i]);
        }
        String name = label.length() == 0 ? "Waypoint" : label.toString();
        guider.setManual(x, y, z, name);
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7d[Abaser]\u00a77 Waypoint set: \u00a7f" + name
                + "\u00a77 at \u00a7f" + EventGuider.fmt(x) + ", " + EventGuider.fmt(y) + ", " + EventGuider.fmt(z)
                + "\u00a77. Follow the arrow!");
    }

    private void boolArg(ICommandSender sender, String[] args, String key) {
        if (args.length != 2) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: /abaser guider " + args[0] + " on|off");
            return;
        }
        toggle(sender, key, args[1].equalsIgnoreCase("on"), args[0]);
    }

    private void toggle(ICommandSender sender, String key, boolean value, String what) {
        String err = AspaConfig.setOverride(ASPAConfigDir(), key, String.valueOf(value));
        if (err != null) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7c" + err);
            return;
        }
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77" + what.substring(0, 1).toUpperCase() + what.substring(1)
                + " " + (value ? "\u00a7aon" : "\u00a7coff") + "\u00a77.");
    }

    private void color(ICommandSender sender, String[] args) {
        if (args.length != 3 || (!args[1].equalsIgnoreCase("arrow") && !args[1].equalsIgnoreCase("beam"))) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: /abaser guider color <arrow|beam> <#RRGGBB>");
            return;
        }
        String value = args[2];
        if (!value.matches("(?i)^#[0-9a-f]{6}$")) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cColor must look like #FFAA00 (hex RRGGBB).");
            return;
        }
        String err = AspaConfig.setOverride(ASPAConfigDir(), "guider." + args[1].toLowerCase() + "Color", value);
        if (err != null) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7c" + err);
            return;
        }
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77" + args[1] + " color set to \u00a7f" + value + "\u00a77.");
    }

    private void status(ICommandSender sender) {
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7d[Abaser]\u00a77 Guider "
                + (ConfigCache.guiderEnabled ? "\u00a7aenabled" : "\u00a7cdisabled")
                + "\u00a77 - arrow " + onOff(ConfigCache.guiderArrow)
                + "\u00a77 - beam " + onOff(ConfigCache.guiderBeam)
                + "\u00a77 - label " + onOff(ConfigCache.guiderLabel)
                + "\u00a77 - detect " + onOff(ConfigCache.guiderAutoDetect));
        Waypoint wp = guider.waypoint();
        if (wp == null) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77No active waypoint. Event announcements in chat set one"
                    + " automatically; \u00a7f/abaser goto <x> <y> <z>\u00a77 sets a manual one.");
            return;
        }
        String dist = "?";
        EntityPlayerSP p = Minecraft.getMinecraft().thePlayer;
        if (p != null) {
            double dx = wp.x - p.posX, dy = wp.y - p.posY, dz = wp.z - p.posZ;
            dist = String.valueOf((int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz)));
        }
        String remain = "";
        long ms = wp.remainingMs();
        if (ms > 0L) {
            long totalSec = (ms + 999L) / 1000L;
            remain = "\u00a77, ends in \u00a7f" + totalSec / 60 + ":" + String.format("%02d", totalSec % 60);
        }
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Active: \u00a7f" + wp.label
                + "\u00a77 at \u00a7f" + EventGuider.fmt(wp.x) + ", " + EventGuider.fmt(wp.y) + ", " + EventGuider.fmt(wp.z)
                + "\u00a77 - \u00a7f" + dist + "m\u00a77 away" + remain);
    }

    private static String onOff(boolean v) {
        return v ? "\u00a7aon" : "\u00a7coff";
    }

    private static boolean isNumeric(String s) {
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private static java.io.File ASPAConfigDir() {
        return net.zaminmc.abaser.Abaser.configDir;
    }

    @Override
    public List<String> tabComplete(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return filterPrefix(ACTIONS, args[0]);
        }
        if (args.length == 2) {
            String first = args[0].toLowerCase();
            if (first.equals("arrow") || first.equals("beam") || first.equals("label") || first.equals("detect")) {
                return filterPrefix(Arrays.asList("on", "off"), args[1]);
            }
            if (first.equals("color")) {
                return filterPrefix(Arrays.asList("arrow", "beam"), args[1]);
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("color")) {
            return filterPrefix(Arrays.asList("#FFAA00", "#55FFFF", "#FF5555", "#55FF55"), args[2]);
        }
        return new ArrayList<String>();
    }
}
