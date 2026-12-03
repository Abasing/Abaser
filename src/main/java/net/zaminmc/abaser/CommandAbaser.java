package net.zaminmc.abaser;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.zaminmc.abaser.core.command.SubCommand;
import net.zaminmc.abaser.core.config.AspaConfig;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.debug.AspDebugger;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

/**
 * /abaser — the one unified command tree.
 *
 * Running it without arguments opens the configuration screen. Everything
 * else is a subcommand group; the ASPA-derived groups (macro, coords, held,
 * hud, guider, debug, reload, config) arrive through the SubCommand
 * framework from {@link AbaserFeatures}, the Abaser classics (panel, aim,
 * except, lock, spawn, peace) live here. Newer groups (esp, projectile,
 * region, mogger, target, combat) register the same way as they come online.
 *
 * Feedback is local-only: the sender is the local player. Names are matched
 * case-insensitively everywhere, and underscores survive (16-char MC names).
 */
public class CommandAbaser extends CommandBase {

    private final Map<String, SubCommand> subcommands = new LinkedHashMap<String, SubCommand>();
    private final List<String> names = new ArrayList<String>();

    public CommandAbaser() {
        register(new PanelSub());
        register(new AimSub());
        register(new BowAimSub());
        register(new ExceptSub());
        register(new LockSub());
        register(new SpawnSub());
        register(new PeaceSub());
        register(new CombatSub());
        register(new EspSub());
        register(new ProjectileSub());
        register(new DebugSub());
        register(new ReloadSub());
        register(new ConfigSub());
        if (AbaserFeatures.get() != null) {
            for (SubCommand sub : AbaserFeatures.get().subCommands()) {
                register(sub);
            }
        }
    }

    private void register(SubCommand sub) {
        subcommands.put(sub.name().toLowerCase(Locale.ROOT), sub);
        names.add(sub.name().toLowerCase(Locale.ROOT));
        for (String alias : sub.aliases()) {
            subcommands.put(alias.toLowerCase(Locale.ROOT), sub);
        }
    }

    @Override
    public String getCommandName() {
        return "abaser";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/abaser help";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            // open the configuration screen — but NOT displayGuiScreen
            // directly: the chat screen nulls whatever a command opens the
            // moment sendChatMessage returns, so the next client tick opens
            // it for real
            ClientTickHandler.panelOpenRequested = true;
            return;
        }
        String first = args[0].toLowerCase(Locale.ROOT);
        if ("help".equals(first) || "?".equals(first)) {
            help(sender);
            return;
        }
        SubCommand sub = subcommands.get(first);
        if (sub == null) {
            send(sender, EnumChatFormatting.RED + "Unknown subcommand '" + args[0]
                    + "'. Try " + EnumChatFormatting.GRAY + "/abaser help");
            return;
        }
        String[] rest = new String[args.length - 1];
        System.arraycopy(args, 1, rest, 0, rest.length);
        try {
            sub.execute(sender, rest);
        } catch (Exception ex) {
            send(sender, EnumChatFormatting.RED + "Error running /abaser " + first + ": " + ex.getMessage());
            AspDebugger.log("COMMAND ERROR /abaser " + first + ": " + ex);
        }
    }

    private void help(ICommandSender sender) {
        send(sender, EnumChatFormatting.LIGHT_PURPLE + "Abaser "
                + EnumChatFormatting.GRAY + Abaser.VERSION);
        send(sender, EnumChatFormatting.GRAY + "The auto-clicker is the standalone "
                + EnumChatFormatting.WHITE + "Abaser Clicker"
                + EnumChatFormatting.GRAY + " exe - this mod starts it in your"
                + " system tray when a world loads and closes it when the game closes.");
        send(sender, EnumChatFormatting.GRAY + "Run " + EnumChatFormatting.WHITE + "/abaser"
                + EnumChatFormatting.GRAY + " without arguments to open the configuration screen.");
        for (String name : names) {
            SubCommand sub = subcommands.get(name);
            send(sender, EnumChatFormatting.GRAY + " /abaser " + sub.usage());
        }
    }

    static void send(ICommandSender sender, String text) {
        sender.addChatMessage(new ChatComponentText(text));
    }

    /** Public helper for SubCommand implementations. */
    public static void sendMessage(ICommandSender sender, String text) {
        send(sender, text);
    }

    /** Case-insensitive on/off with a helpful error. */
    static boolean onOff(String value) {
        String t = value.toLowerCase(Locale.ROOT);
        if ("on".equals(t) || "true".equals(t) || "1".equals(t)) return true;
        if ("off".equals(t) || "false".equals(t) || "0".equals(t)) return false;
        throw new IllegalArgumentException("expected on|off, got '" + value + "'");
    }

    private static List<String> filterPrefix(List<String> options, String prefix) {
        List<String> out = new ArrayList<String>();
        for (String o : options) {
            if (o.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) {
                out.add(o);
            }
        }
        return out;
    }

    static List<String> playerNames() {
        List<String> namesOut = new ArrayList<String>();
        try {
            for (Object o : Minecraft.getMinecraft().theWorld.playerEntities) {
                if (o instanceof EntityPlayer) {
                    namesOut.add(((EntityPlayer) o).getName());
                }
            }
        } catch (Exception ignored) {}
        return namesOut;
    }

    /** /abaser combat status — the current estimate, for the keyboard lovers. */
    private static final class CombatSub extends SubCommand {
        @Override public String name() { return "combat"; }
        @Override public String usage() { return "combat status — show the current combat estimate"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            AbaserFeatures features = AbaserFeatures.get();
            if (args.length == 0 || ("status".equalsIgnoreCase(args[0])) && features != null) {
                net.zaminmc.abaser.features.combat.CombatTracker tracker = features.combatTracker();
                if (tracker.isInCombat()) {
                    msg(sender, "In Combat: " + net.zaminmc.abaser.util.TickMath.ceilSecondsAtLeastOne(
                            tracker.getRemainingTicks()) + "s remaining (best-effort estimate)");
                } else if (features.combat().isEvidenceUncertain()) {
                    msg(sender, "Out of Combat - recent evidence was unconfirmed");
                } else {
                    msg(sender, "Out of Combat");
                }
                return;
            }
            msg(sender, "usage: /abaser combat status");
        }
        @Override public List<String> tabComplete(ICommandSender s, String[] a) {
            return a.length == 1 ? filterPrefix(Collections.singletonList("status"), a[0])
                    : Collections.<String>emptyList();
        }
    }

    /** /abaser esp on|off — the player ESP. */
    private static final class EspSub extends SubCommand {
        @Override public String name() { return "esp"; }
        @Override public String usage() { return "esp [on|off] — toggle/force the player ESP"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            if (args.length >= 1) {
                set(onOff(args[0]));
            } else {
                set(!ConfigCache.espEnabled);
            }
            msg(sender, "Player ESP " + (ConfigCache.espEnabled
                    ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "off"));
        }
        private static void set(boolean on) {
            ConfigCache.espEnabled = on;
            AspaConfig.setOverride(Abaser.configDir, "esp.enabled", String.valueOf(on));
        }
        @Override public List<String> tabComplete(ICommandSender s, String[] a) {
            return a.length == 1 ? filterPrefix(Arrays.asList("on", "off"), a[0])
                    : Collections.<String>emptyList();
        }
    }

    /** /abaser projectile on|off — trajectory prediction. */
    private static final class ProjectileSub extends SubCommand {
        @Override public String name() { return "projectile"; }
        @Override public String[] aliases() { return new String[]{"trajectory"}; }
        @Override public String usage() { return "projectile [on|off] — toggle/force trajectory prediction"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            if (args.length >= 1) {
                set(onOff(args[0]));
            } else {
                set(!ConfigCache.projEnabled);
            }
            msg(sender, "Trajectory prediction " + (ConfigCache.projEnabled
                    ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "off"));
        }
        private static void set(boolean on) {
            ConfigCache.projEnabled = on;
            AspaConfig.setOverride(Abaser.configDir, "projectile.enabled", String.valueOf(on));
        }
        @Override public List<String> tabComplete(ICommandSender s, String[] a) {
            return a.length == 1 ? filterPrefix(Arrays.asList("on", "off"), a[0])
                    : Collections.<String>emptyList();
        }
    }

    /** /abaser bowaim on|off — the bow mode of the aim engine. */
    private static final class BowAimSub extends SubCommand {
        @Override public String name() { return "bowaim"; }
        @Override public String[] aliases() { return new String[]{"bow"}; }
        @Override public String usage() { return "bowaim [on|off] — toggle/force the bow aim assist"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            if (args.length >= 1) {
                AimAssist.cfg.bowEnabled = onOff(args[0]);
            } else {
                AimAssist.cfg.bowEnabled = !AimAssist.cfg.bowEnabled;
            }
            AimAssist.cfg.save();
            msg(sender, "Bow aim assist " + (AimAssist.cfg.bowEnabled
                    ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "off"));
        }
        @Override public List<String> tabComplete(ICommandSender s, String[] a) {
            return a.length == 1 ? filterPrefix(Arrays.asList("on", "off"), a[0])
                    : Collections.<String>emptyList();
        }
    }

    // ---- the Abaser classic groups -------------------------------------------

    /** /abaser panel — compatibility alias for opening the config screen. */
    private static final class PanelSub extends SubCommand {
        @Override public String name() { return "panel"; }
        @Override public String[] aliases() { return new String[]{"gui", "open", "configgui"}; }
        @Override public String usage() { return "panel — open the configuration screen"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            ClientTickHandler.panelOpenRequested = true;
        }
    }

    /** /abaser aim [on|off] — flips the camera assist. */
    private static final class AimSub extends SubCommand {
        @Override public String name() { return "aim"; }
        @Override public String[] aliases() { return new String[]{"aimassist"}; }
        @Override public String usage() { return "aim [on|off] — toggle/force the aim assist"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            if (args.length > 1) {
                AimAssist.setEnabled(onOff(args[1]), true);
            } else if (args.length == 1) {
                AimAssist.setEnabled(onOff(args[0]), true);
            } else {
                AimAssist.toggle();
            }
        }
        @Override public List<String> tabComplete(ICommandSender s, String[] a) {
            return a.length == 1 ? filterPrefix(Arrays.asList("on", "off"), a[0])
                    : Collections.<String>emptyList();
        }
    }

    /** /abaser except — manual exceptions (never targeted). */
    private static final class ExceptSub extends SubCommand {
        @Override public String name() { return "except"; }
        @Override public String[] aliases() { return new String[]{"exception", "exceptions"}; }
        @Override public String usage() { return "except add|remove NAME — list|clear"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            final AimAssistConfig cfg = AimAssist.cfg;
            if (args.length >= 2 && "add".equalsIgnoreCase(args[0])) {
                if (args.length >= 3) {
                    boolean ok = cfg.addException(args[2]);
                    msg(sender, ok ? "exception added: " + args[2] : args[2] + " is already excepted");
                    return;
                }
                msg(sender, "usage: /abaser except add NAME");
                return;
            }
            if (args.length >= 2 && "remove".equalsIgnoreCase(args[0])) {
                if (args.length >= 3) {
                    boolean ok = cfg.removeException(args[2]);
                    msg(sender, ok ? "exception removed: " + args[2] : args[2] + " was not on the list");
                    return;
                }
                msg(sender, "usage: /abaser except remove NAME");
                return;
            }
            if (args.length >= 1 && "clear".equalsIgnoreCase(args[0])) {
                cfg.clearExceptions();
                msg(sender, "manual exceptions cleared");
                return;
            }
            if (args.length == 0 || "list".equalsIgnoreCase(args[0])) {
                List<String> l = cfg.manualExceptions;
                if (l.isEmpty()) { msg(sender, "no manual exceptions - everyone but the peace list is fair game"); return; }
                msg(sender, "manual exceptions (" + l.size() + "): " + joinNames(l));
                return;
            }
            msg(sender, "usage: /abaser except add|remove NAME - list|clear");
        }
        @Override public List<String> tabComplete(ICommandSender s, String[] a) {
            if (a.length == 1) {
                return filterPrefix(Arrays.asList("add", "remove", "list", "clear"), a[0]);
            }
            if (a.length == 2 && ("add".equalsIgnoreCase(a[0]) || "remove".equalsIgnoreCase(a[0]))) {
                return filterPrefix(playerNames(), a[1]);
            }
            return Collections.emptyList();
        }
    }

    /** /abaser lock — lock-in mode (only these targets). */
    private static final class LockSub extends SubCommand {
        @Override public String name() { return "lock"; }
        @Override public String usage() { return "lock on|off — add|remove NAME — list|clear"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            final AimAssistConfig cfg = AimAssist.cfg;
            if (args.length >= 1) {
                String s = args[0].toLowerCase(Locale.ROOT);
                if ("on".equals(s)) {
                    cfg.lockEnabled = true; cfg.save();
                    msg(sender, "lock-in ON - only the locked names are targeted ("
                            + cfg.lockNames.size() + " set)");
                    return;
                }
                if ("off".equals(s)) {
                    cfg.lockEnabled = false; cfg.save();
                    msg(sender, "lock-in OFF");
                    return;
                }
                if ("clear".equals(s)) {
                    cfg.clearLock();
                    msg(sender, "lock list cleared");
                    return;
                }
                if (args.length >= 2 && "add".equals(s)) {
                    boolean ok = cfg.addLock(args[1]);
                    msg(sender, ok ? "locked: " + args[1] + " (" + cfg.lockNames.size() + " in list)"
                                   : args[1] + " is already locked");
                    return;
                }
                if (args.length >= 2 && "remove".equals(s)) {
                    boolean ok = cfg.removeLock(args[1]);
                    msg(sender, ok ? "unlocked: " + args[1] : args[1] + " was not locked");
                    return;
                }
                if ("list".equals(s)) {
                    if (cfg.lockNames.isEmpty()) { msg(sender, "lock list is empty"); return; }
                    msg(sender, "locked targets (" + cfg.lockNames.size() + "): " + joinNames(cfg.lockNames)
                            + (cfg.lockEnabled ? "" : " - lock is OFF"));
                    return;
                }
            }
            msg(sender, "usage: /abaser lock on|off - add|remove NAME - list|clear");
        }
        @Override public List<String> tabComplete(ICommandSender s, String[] a) {
            if (a.length == 1) {
                return filterPrefix(Arrays.asList("on", "off", "add", "remove", "list", "clear"), a[0]);
            }
            if (a.length == 2 && ("add".equalsIgnoreCase(a[0]) || "remove".equalsIgnoreCase(a[0]))) {
                return filterPrefix(playerNames(), a[1]);
            }
            return Collections.emptyList();
        }
    }

    /** /abaser spawn — the exact 3D spawn box the gates measure. */
    private static final class SpawnSub extends SubCommand {
        @Override public String name() { return "spawn"; }
        @Override public String usage() { return "spawn here [halfwidth] — box X1 Y1 Z1 X2 Y2 Z2 — show"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            final AimAssistConfig cfg = AimAssist.cfg;
            final Minecraft mc = Minecraft.getMinecraft();
            if (args.length >= 1 && "here".equalsIgnoreCase(args[0])) {
                float hw = 24.0F;
                if (args.length >= 2) {
                    try { hw = Math.max(2.0F, Float.parseFloat(args[1])); }
                    catch (NumberFormatException e) { msg(sender, "bad halfwidth: " + args[1]); return; }
                }
                final double x = mc.thePlayer.posX, y = mc.thePlayer.posY, z = mc.thePlayer.posZ;
                cfg.spawnX1 = (float) (x - hw); cfg.spawnY1 = (float) y; cfg.spawnZ1 = (float) (z - hw);
                cfg.spawnX2 = (float) (x + hw); cfg.spawnY2 = (float) (y + 2); cfg.spawnZ2 = (float) (z + hw);
                cfg.save();
                msg(sender, String.format(Locale.ROOT,
                        "spawn box set around you (halfwidth %.0f): X %.1f..%.1f  Y %.1f..%.1f  Z %.1f..%.1f",
                        hw, cfg.spawnX1, cfg.spawnX2, cfg.spawnY1, cfg.spawnY2, cfg.spawnZ1, cfg.spawnZ2));
                return;
            }
            if (args.length >= 7 && "box".equalsIgnoreCase(args[0])) {
                try {
                    cfg.spawnX1 = Float.parseFloat(args[1]);
                    cfg.spawnY1 = Float.parseFloat(args[2]);
                    cfg.spawnZ1 = Float.parseFloat(args[3]);
                    cfg.spawnX2 = Float.parseFloat(args[4]);
                    cfg.spawnY2 = Float.parseFloat(args[5]);
                    cfg.spawnZ2 = Float.parseFloat(args[6]);
                } catch (NumberFormatException e) {
                    msg(sender, "usage: /abaser spawn box X1 Y1 Z1 X2 Y2 Z2");
                    return;
                }
                cfg.save();
                msg(sender, "spawn box corners set - gates use the exact 3D box");
                return;
            }
            if (args.length >= 1 && "show".equalsIgnoreCase(args[0])) {
                msg(sender, String.format(Locale.ROOT,
                        "spawn box: (%.2f %.2f %.2f) .. (%.2f %.2f %.2f) - aim gate %s, click gate %s, you are %s",
                        cfg.spawnX1, cfg.spawnY1, cfg.spawnZ1, cfg.spawnX2, cfg.spawnY2, cfg.spawnZ2,
                        cfg.spawnBlockAim ? "ON" : "off",
                        "(exe spawn_gate)",
                        cfg.insideSpawn(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ) ? "INSIDE" : "outside"));
                return;
            }
            msg(sender, "usage: /abaser spawn here [halfwidth] - box X1 Y1 Z1 X2 Y2 Z2 - show");
        }
        @Override public List<String> tabComplete(ICommandSender s, String[] a) {
            return a.length == 1 ? filterPrefix(Arrays.asList("here", "box", "show"), a[0])
                    : Collections.emptyList();
        }
    }

    /** /abaser peace — the parsed peace/team list (read-only). */
    private static final class PeaceSub extends SubCommand {
        @Override public String name() { return "peace"; }
        @Override public String[] aliases() { return new String[]{"team"}; }
        @Override public String usage() { return "peace — show the parsed peace/team list"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            java.util.Set<String> namesSet = PeaceList.snapshot();
            if (namesSet.isEmpty()) {
                msg(sender, "peace list is empty - it fills when the server prints"
                        + " \"You have peace with N player(s)\"");
                return;
            }
            msg(sender, "peace list (" + namesSet.size() + "): "
                    + joinNames(new ArrayList<String>(namesSet)));
        }
    }

    /** /abaser debug on|off — toggles the diagnostic logging. */
    private static final class DebugSub extends SubCommand {
        @Override public String name() { return "debug"; }
        @Override public String usage() { return "debug on|off — toggle debug logging"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            if (args.length != 1) {
                msg(sender, "Usage: /abaser debug on|off");
                return;
            }
            boolean value = onOff(args[0]);
            AspDebugger.setEnabled(value);
            ConfigCache.debug = value;
            msg(sender, "Debug logging " + (value ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "off"));
        }
        @Override public List<String> tabComplete(ICommandSender s, String[] a) {
            return a.length == 1 ? filterPrefix(Arrays.asList("on", "off"), a[0])
                    : Collections.<String>emptyList();
        }
    }

    /** /abaser reload — re-read config/abaser.cfg. */
    private static final class ReloadSub extends SubCommand {
        @Override public String name() { return "reload"; }
        @Override public String usage() { return "reload — re-read config/abaser.cfg"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            AspaConfig.load(Abaser.configDir);
            AspDebugger.setEnabled(ConfigCache.debug);
            msg(sender, "Config reloaded (snapshot refreshed).");
        }
    }

    /** /abaser config set <category.key> <value> — one typed override. */
    private static final class ConfigSub extends SubCommand {
        @Override public String name() { return "config"; }
        @Override public String usage() { return "config set <category.key> <value>"; }
        @Override public void execute(ICommandSender sender, String[] args) {
            if (args.length >= 3 && "set".equalsIgnoreCase(args[0])) {
                StringBuilder value = new StringBuilder();
                for (int i = 2; i < args.length; i++) {
                    if (i > 2) value.append(' ');
                    value.append(args[i]);
                }
                String error = AspaConfig.setOverride(Abaser.configDir, args[1], value.toString());
                if (error == null) {
                    msg(sender, EnumChatFormatting.GREEN + "Set " + args[1] + " = " + value
                            + EnumChatFormatting.GRAY + " (saved + re-cached)");
                } else {
                    msg(sender, EnumChatFormatting.RED + error);
                }
                return;
            }
            msg(sender, "Usage: /abaser config set <category.key> <value>");
            msg(sender, EnumChatFormatting.DARK_GRAY
                    + "Keys: general.debug, update.check, combat.*, heal.*, repair.*, coord.*, guider.*");
        }
    }

    // ---- helpers ---------------------------------------------------------------

    private static String joinNames(List<String> l) {
        final StringBuilder sb = new StringBuilder(128);
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(l.get(i));
        }
        return sb.toString();
    }

    private static void msg(ICommandSender sender, String text) {
        send(sender, EnumChatFormatting.LIGHT_PURPLE + "[Abaser] "
                + EnumChatFormatting.GRAY + text);
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, BlockPos pos) {
        if (args.length == 1) {
            List<String> options = new ArrayList<String>(names);
            options.add("help");
            return filterPrefix(options, args[0]);
        }
        SubCommand sub = subcommands.get(args[0].toLowerCase(Locale.ROOT));
        if (sub != null) {
            String[] rest = new String[args.length - 1];
            System.arraycopy(args, 1, rest, 0, rest.length);
            return sub.tabComplete(sender, rest);
        }
        return null;
    }
}
