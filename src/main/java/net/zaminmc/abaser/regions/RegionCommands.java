package net.zaminmc.abaser.regions;

import net.zaminmc.abaser.core.command.SubCommand;
import net.minecraft.client.Minecraft;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * /abaser region — two-corner selection, persistence, navigation anchors
 * and the death-home configuration. Everything here is client-side book-
 * keeping: defining a region creates a local waypoint, never a server
 * claim, and the home command is sent through the normal chat path only.
 */
public final class RegionCommands extends SubCommand {

    private final RegionManager regions;
    private final RegionSelection selection;
    private final java.io.File configDir;

    public RegionCommands(RegionManager regions, RegionSelection selection, java.io.File configDir) {
        this.regions = regions;
        this.selection = selection;
        this.configDir = configDir;
    }

    @Override
    public String name() {
        return "region";
    }

    @Override
    public String[] aliases() {
        return new String[]{"regions"};
    }

    @Override
    public String usage() {
        return "region pos1|pos2|define <name>|list|delete <name>|show <name>|clear"
                + " — home|anchor <name> ... — deathhome <name>";
    }

    @Override
    public void execute(ICommandSender sender, String[] args) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) {
            send(sender, "Join a world first.");
            return;
        }
        String server = ClientContext.serverAddress();
        int dimension = ClientContext.dimension();
        selection.invalidateIfScopeChanged(server, dimension);

        if (args.length == 0) {
            send(sender, "Usage: /abaser region " + usage());
            return;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        if ("pos1".equals(action) || "pos2".equals(action)) {
            int corner = "pos1".equals(action) ? 1 : 2;
            BlockPos pos = mc.thePlayer.getPosition();
            selection.set(corner, pos, server, dimension);
            int[] p = selection.get(corner);
            send(sender, EnumChatFormatting.GRAY + "Corner " + corner + " set: "
                    + EnumChatFormatting.WHITE + p[0] + " " + p[1] + " " + p[2]);
            int[] other = selection.get(corner == 1 ? 2 : 1);
            if (other != null) {
                send(sender, EnumChatFormatting.GRAY + "Both corners present — define it:"
                        + EnumChatFormatting.WHITE + " /abaser region define <name>");
            }
            return;
        }
        if ("define".equals(action)) {
            define(sender, args, server, dimension);
            return;
        }
        if ("list".equals(action)) {
            list(sender, server, dimension);
            return;
        }
        if ("delete".equals(action) && args.length >= 2) {
            boolean ok = regions.remove(server, dimension, args[1]);
            send(sender, ok ? "Region '" + args[1] + "' deleted."
                    : "No region named '" + args[1] + "' on this server. Try /abaser region list");
            return;
        }
        if ("show".equals(action) && args.length >= 2) {
            show(sender, server, dimension, args[1]);
            return;
        }
        if ("clear".equals(action)) {
            regions.clearSlot(server, dimension);
            send(sender, "All regions of this server + dimension cleared.");
            return;
        }
        if ("home".equals(action) && args.length >= 3) {
            // the command is stored as "/home <name>"; only names are accepted
            // so a typo can never submit a different server command
            regions.setHomeCommand(server, dimension, args[1], "/home " + args[2]);
            send(sender, "Waypoint '" + args[1] + "' now navigates to /home " + args[2]
                    + " (Shift + right-click the marker).");
            return;
        }
        if ("anchor".equals(action) && args.length >= 2) {
            if (args.length >= 3) {
                if ("center".equalsIgnoreCase(args[2])) {
                    regions.setAnchor(server, dimension, args[1], "");
                } else {
                    regions.setAnchor(server, dimension, args[1], args[2] + "," + args[3] + "," + args[4]);
                }
                send(sender, "Anchor updated for '" + args[1] + "'.");
                return;
            }
            Region r = regions.get(server, dimension, args[1]);
            if (r == null) {
                send(sender, "No region named '" + args[1] + "'. Try /abaser region list");
                return;
            }
            send(sender, String.format(Locale.ROOT, "Anchor of '%s': %.2f %.2f %.2f (\"\" = center)",
                    r.name, r.anchorX(), r.anchorY(), r.anchorZ()));
            return;
        }
        if ("deathhome".equals(action) && args.length >= 2) {
            DeathLocation death = regions.death();
            if (death == null) {
                send(sender, "No death recorded on this server yet — die once and the"
                        + " Last Death marker appears.");
                return;
            }
            // stored in the same "/home <name>" form the region home command
            // uses; navigate() only ever sends /home commands
            death.homeCommand = "/home " + args[1];
            regions.setDeath(death);
            send(sender, "Shift + right-click on the Last Death marker now sends /home " + args[1]);
            return;
        }
        send(sender, "Usage: /abaser region " + usage());
    }

    private void define(ICommandSender sender, String[] args, String server, int dimension) {
        if (args.length < 2) {
            send(sender, "Usage: /abaser region define <name>");
            return;
        }
        String name = args[1];
        if (!RegionSelection.validName(name)) {
            send(sender, "Names are 1-24 chars of a-z A-Z 0-9 _ - (no spaces): '" + name + "'");
            return;
        }
        if (!selection.complete(server, dimension)) {
            send(sender, "Set both corners first: /abaser region pos1 and /abaser region pos2");
            return;
        }
        int[] p1 = selection.get(1);
        int[] p2 = selection.get(2);
        Region region = new Region(name, dimension, server,
                p1[0], p1[1], p1[2], p2[0], p2[1], p2[2]);
        if (!regions.add(region)) {
            send(sender, "A region named '" + name + "' already exists here. /abaser region delete " + name);
            return;
        }
        selection.clear();
        send(sender, EnumChatFormatting.GREEN + "Region '" + name + "' defined: "
                + EnumChatFormatting.WHITE + fmtBox(region)
                + EnumChatFormatting.GRAY + " (gold waypoint at the center)."
                + " Navigate: /abaser region home " + name + " <homename>");
    }

    private void list(ICommandSender sender, String server, int dimension) {
        List<Region> all = regions.all(server, dimension);
        if (all.isEmpty()) {
            send(sender, "No regions on this server + dimension yet. Start with /abaser region pos1");
            return;
        }
        Region spawn = regions.spawnRegion(server, dimension);
        send(sender, "Regions (" + all.size() + "):");
        for (Region r : all) {
            String tag = r == spawn ? EnumChatFormatting.GOLD + " [spawn exclusion]" : "";
            send(sender, EnumChatFormatting.WHITE + " " + r.name + EnumChatFormatting.GRAY
                    + " " + fmtBox(r) + (r.homeCommand.isEmpty() ? "" : " -> " + r.homeCommand)
                    + (r.visible ? "" : " (hidden)") + tag);
        }
        DeathLocation death = regions.death();
        if (death.matches(server, dimension)) {
            send(sender, EnumChatFormatting.RED + " Last Death: "
                    + String.format(Locale.ROOT, "%.1f %.1f %.1f", death.x, death.y, death.z)
                    + EnumChatFormatting.GRAY + (death.homeCommand.isEmpty()
                    ? " (no death home set - /abaser region deathhome <name>)"
                    : " -> /home " + death.homeCommand));
        }
    }

    private void show(ICommandSender sender, String server, int dimension, String name) {
        Region r = regions.get(server, dimension, name);
        if (r == null) {
            send(sender, "No region named '" + name + "'. Try /abaser region list");
            return;
        }
        regions.setVisible(server, dimension, name, true);
        send(sender, EnumChatFormatting.WHITE + r.name + EnumChatFormatting.GRAY + " " + fmtBox(r)
                + String.format(Locale.ROOT, "%nanchor %.2f %.2f %.2f, visible", r.anchorX(), r.anchorY(), r.anchorZ()));
    }

    private static String fmtBox(Region r) {
        return String.format(Locale.ROOT, "[%d %d %d .. %d %d %d]",
                r.minX, r.minY, r.minZ, r.maxX, r.maxY, r.maxZ);
    }

    @Override
    public List<String> tabComplete(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return filterPrefix(Arrays.asList(
                    "pos1", "pos2", "define", "list", "delete", "show", "clear", "home", "anchor", "deathhome"), args[0]);
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (("delete".equals(action) || "show".equals(action) || "home".equals(action) || "anchor".equals(action))
                && args.length == 2) {
            return filterPrefix(regionNames(), args[1]);
        }
        if (("home".equals(action) || "anchor".equals(action)) && args.length >= 3) {
            return Collections.emptyList();
        }
        return Collections.emptyList();
    }

    private List<String> regionNames() {
        List<String> out = new ArrayList<String>();
        try {
            for (Region r : regions.all(ClientContext.serverAddress(), ClientContext.dimension())) {
                out.add(r.name);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static void send(ICommandSender sender, String text) {
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.LIGHT_PURPLE + "[Abaser] " + EnumChatFormatting.GRAY + text));
    }
}
