package net.zaminmc.abaser.features.macros;

import net.zaminmc.abaser.core.command.SubCommand;
import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.persist.MacroStore;

import net.minecraft.command.ICommandSender;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * /abaser macro ... subcommand tree (plan §4.4, spec §23) — 1.8 chat constraints
 * (256 chars, no quotes) shaped the step-wise builder syntax.
 *
 * Deprecated v1 aliases (§5.5): add/remove/update/view keep working.
 */
public final class MacroCommands extends SubCommand {

    private final MacroFeature feature;

    /** Common key names offered by tab completion (§4.4). */
    private static final List<String> KEY_SUGGESTIONS = Arrays.asList(
            "none", "G", "H", "J", "K", "L", "M", "N", "B", "C", "V", "X", "Z",
            "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12");

    public MacroCommands(MacroFeature feature) {
        this.feature = feature;
    }

    @Override
    public String name() {
        return "macro";
    }

    @Override
    public String[] aliases() {
        return new String[]{"macros"};
    }

    @Override
    public String usage() {
        return "/abaser macro list|create|delete|run|bind list — /abaser macro <name> key|priority|enable|add|set|remove|view";
    }

    @Override
    public void execute(ICommandSender sender, String[] args) {
        MacroStore store = feature.store();
        // ---------- root actions
        if (args.length >= 1) {
            String a0 = args[0].toLowerCase();
            if (a0.equals("list") || a0.equals("view")) { // view = deprecated v1 alias
                list(sender, store);
                return;
            }
            if (a0.equals("create") && args.length >= 2) {
                create(sender, store, args[1]);
                return;
            }
            if (a0.equals("delete") && args.length >= 2) {
                delete(sender, store, args[1]);
                return;
            }
            if (a0.equals("run") && args.length >= 2) {
                run(sender, store, args[1]);
                return;
            }
            if (a0.equals("bind")) {
                bindList(sender, store, args.length >= 2 ? args[1] : null);
                return;
            }
            // deprecated v1 forms (§5.5)
            if (a0.equals("add") && args.length >= 3) { // v1: macro add <name> <commands...>
                legacyAdd(sender, store, args);
                return;
            }
            if (a0.equals("remove") && args.length >= 2) { // v1: macro remove <name>
                delete(sender, store, args[1]);
                return;
            }
            if (a0.equals("update") && args.length >= 3) { // v1: macro update <name> <commands...>
                legacyUpdate(sender, store, args);
                return;
            }
            // ---------- per-macro actions: /abaser macro <name> <action> ...
            if (args.length >= 3) {
                Macro m = store.byName(args[0]);
                if (m != null) {
                    String action = args[1].toLowerCase();
                    String[] rest = Arrays.copyOfRange(args, 2, args.length);
                    perMacro(sender, store, m, action, rest);
                    return;
                }
            }
        }
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: " + usage());
    }

    private void perMacro(ICommandSender sender, MacroStore store, Macro m, String action, String[] rest) {
        if (action.equals("key") && rest.length >= 1) {
            String keyName = rest[0];
            if ("none".equalsIgnoreCase(keyName)) {
                m.key = 0;
                feature.onChanged();
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Macro '" + m.name + "' unbound.");
                return;
            }
            int code = Keyboard.getKeyIndex(keyName.toUpperCase());
            if (code == 0) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUnknown key '" + keyName + "'. Nearest: " + String.join(", ", nearestKeys(keyName)));
                return;
            }
            m.key = code;
            feature.onChanged();
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Macro '" + m.name + "' bound to \u00a7f" + keyName.toUpperCase() + "\u00a77 (code " + code + ").");
            return;
        }
        if (action.equals("priority") && rest.length >= 1) {
            try {
                m.priority = Integer.parseInt(rest[0].trim());
                feature.onChanged();
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Priority of '" + m.name + "' = " + m.priority + " (lower runs first).");
            } catch (NumberFormatException ex) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cPriority must be a number.");
            }
            return;
        }
        if (action.equals("enable")) {
            m.enabled = true;
            feature.onChanged();
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7aMacro '" + m.name + "' enabled.");
            return;
        }
        if (action.equals("disable")) {
            m.enabled = false;
            feature.onChanged();
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cMacro '" + m.name + "' disabled.");
            return;
        }
        if (action.equals("add") && rest.length >= 2) {
            int delay = parseDelay(sender, rest[0]);
            if (delay < 0) {
                return;
            }
            StringBuilder cmd = new StringBuilder();
            for (int i = 1; i < rest.length; i++) {
                if (i > 1) {
                    cmd.append(' ');
                }
                cmd.append(rest[i]);
            }
            m.addStep(delay, cmd.toString());
            feature.onChanged();
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Step " + m.steps.size() + " added: +" + delay + "t " + cmd);
            return;
        }
        if (action.equals("set") && rest.length >= 3) {
            int step = parseNumber(sender, rest[0], "step#");
            int delay = parseDelay(sender, rest[1]);
            if (step < 1 || step > m.steps.size() || delay < 0) {
                if (delay >= 0) {
                    net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cStep out of range 1.." + m.steps.size());
                }
                return;
            }
            StringBuilder cmd = new StringBuilder();
            for (int i = 2; i < rest.length; i++) {
                if (i > 2) {
                    cmd.append(' ');
                }
                cmd.append(rest[i]);
            }
            m.steps.set(step - 1, new MacroStep(delay, cmd.toString()));
            feature.onChanged();
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Step " + step + " set: +" + delay + "t " + cmd);
            return;
        }
        if (action.equals("remove") && rest.length >= 1) {
            int step = parseNumber(sender, rest[0], "step#");
            if (step < 1 || step > m.steps.size()) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cStep out of range 1.." + m.steps.size());
                return;
            }
            m.steps.remove(step - 1);
            feature.onChanged();
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Step " + step + " removed.");
            return;
        }
        if (action.equals("view")) {
            view(sender, m);
            return;
        }
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cUsage: /abaser macro <name> key|priority|enable|disable|add|set|remove|view");
    }

    // ------------------------------------------------------------------ root actions

    private void list(ICommandSender sender, MacroStore store) {
        List<Macro> all = new ArrayList<Macro>(store.macros());
        if (all.isEmpty()) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77No macros yet. Start with /abaser macro create <name>");
            return;
        }
        Collections.sort(all, new java.util.Comparator<Macro>() {
            @Override
            public int compare(Macro a, Macro b) {
                int byKey = Integer.compare(a.key, b.key);
                return byKey != 0 ? byKey : Integer.compare(a.priority, b.priority);
            }
        });
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Macros (key, then priority order — §4.4):");
        for (Macro m : all) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, " \u00a7f" + m.name + "\u00a78 | " + (m.isUnbound() ? "-" : Keyboard.getKeyName(m.key))
                    + " p" + m.priority + (m.enabled ? "\u00a7a on" : "\u00a7c off") + "\u00a78 | " + m.steps.size() + " steps");
        }
    }

    private void bindList(ICommandSender sender, MacroStore store, String filterName) {
        boolean any = false;
        for (Macro m : store.macros()) {
            if (filterName != null && !m.name.equalsIgnoreCase(filterName)) {
                continue;
            }
            any = true;
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, " \u00a7f" + m.name + "\u00a78 -> " + (m.isUnbound() ? "\u00a77unbound" : "\u00a7e" + Keyboard.getKeyName(m.key))
                    + " \u00a78(" + (m.enabled ? "enabled" : "disabled") + ", p" + m.priority + ")");
        }
        if (!any) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, filterName == null ? "\u00a77No macros bound." : "\u00a7cNo macro named '" + filterName + "'. Try /abaser macro list");
        }
    }

    private void create(ICommandSender sender, MacroStore store, String name) {
        if (store.byName(name) != null) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cA macro named '" + name + "' already exists.");
            return;
        }
        store.macros().add(new Macro(name, 0, 0));
        feature.onChanged();
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Macro '" + name + "' created (empty). Add steps: /abaser macro " + name + " add <delay> <command>");
    }

    private void delete(ICommandSender sender, MacroStore store, String name) {
        Macro m = store.byName(name);
        if (m == null) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cNo macro named '" + name + "'. Try /abaser macro list");
            return;
        }
        store.macros().remove(m);
        feature.onChanged();
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Macro '" + name + "' removed.");
    }

    private void run(ICommandSender sender, MacroStore store, String name) {
        Macro m = store.byName(name);
        if (m == null) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cNo macro named '" + name + "'. Try /abaser macro list");
            return;
        }
        if (m.isUnbound()) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cBind a key first: /abaser macro " + m.name + " key <KeyName>");
            return;
        }
        feature.engine().trigger(m.key);
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77Manual run queued: " + m.name + " (via key " + Keyboard.getKeyName(m.key) + ")");
    }

    private void view(ICommandSender sender, Macro m) {
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7f" + m.name + "\u00a78 | " + (m.isUnbound() ? "-" : Keyboard.getKeyName(m.key))
                + " p" + m.priority + (m.enabled ? "\u00a7a on" : "\u00a7c off"));
        if (m.steps.isEmpty()) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77  (no steps)");
        }
        for (int i = 0; i < m.steps.size(); i++) {
            MacroStep s = m.steps.get(i);
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, " \u00a78 " + (i + 1) + ".\u00a77 +" + s.delayBeforeTicks + "t \u00a7f" + s.command);
        }
    }

    // ------------------------------------------------------------------ deprecated v1 aliases (§5.5)

    /** v1: /abaser macro add <name> <cmd...> -> create + steps (delay 0 first, 2t between). */
    private void legacyAdd(ICommandSender sender, MacroStore store, String[] args) {
        String name = args[1];
        if (store.byName(name) != null) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cA macro named '" + name + "' already exists (v1 add is deprecated; use create).");
            return;
        }
        Macro m = new Macro(name, 0, 0);
        for (int i = 2; i < args.length; i++) {
            m.addStep(i == 2 ? 0 : 2, args[i]); // gentle spacing replaces the old same-tick burst (B2)
        }
        store.macros().add(m);
        feature.onChanged();
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77[v1 add, deprecated] Macro '" + name + "' created with " + m.steps.size() + " steps.");
    }

    /** v1: /abaser macro update <name> <cmd...> -> replace all steps. */
    private void legacyUpdate(ICommandSender sender, MacroStore store, String[] args) {
        Macro m = store.byName(args[1]);
        if (m == null) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cNo macro named '" + args[1] + "'. Try /abaser macro list");
            return;
        }
        List<MacroStep> fresh = new ArrayList<MacroStep>();
        for (int i = 2; i < args.length; i++) {
            fresh.add(new MacroStep(i == 2 ? 0 : 2, args[i]));
        }
        m.setSteps(fresh);
        feature.onChanged();
        net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a77[v1 update, deprecated] Steps replaced (" + m.steps.size() + ").");
    }

    // ------------------------------------------------------------------ helpers

    private int parseDelay(ICommandSender sender, String raw) {
        try {
            int v = Integer.parseInt(raw.trim());
            if (v < 0) {
                net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cDelay must be >= 0.");
                return -1;
            }
            return v;
        } catch (NumberFormatException ex) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7cDelay must be a number of ticks.");
            return -1;
        }
    }

    private int parseNumber(ICommandSender sender, String raw, String what) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            net.zaminmc.abaser.CommandAbaser.sendMessage(sender, "\u00a7c" + what + " must be a number.");
            return Integer.MIN_VALUE;
        }
    }

    static List<String> nearestKeys(String input) {
        List<String> best = new ArrayList<String>();
        for (String candidate : KEY_SUGGESTIONS) {
            int d = editDistance(input.toUpperCase(), candidate);
            if (d <= 3) {
                best.add(candidate);
            }
        }
        if (best.isEmpty()) {
            best.addAll(KEY_SUGGESTIONS.subList(0, 3));
        }
        return best.size() > 3 ? best.subList(0, 3) : best;
    }

    private static int editDistance(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            dp[i][0] = i;
        }
        for (int j = 0; j <= b.length(); j++) {
            dp[0][j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost);
            }
        }
        return dp[a.length()][b.length()];
    }

    @Override
    public List<String> tabComplete(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            List<String> opts = new ArrayList<String>(Arrays.asList("list", "create", "delete", "run", "bind"));
            opts.addAll(feature.store().macroNames());
            return SubCommand.filterPrefix(opts, args[0]);
        }
        if (args.length == 2) {
            String a0 = args[0].toLowerCase();
            if (a0.equals("create") || a0.equals("delete") || a0.equals("run") || a0.equals("remove") || a0.equals("update")) {
                return Collections.emptyList();
            }
            if (a0.equals("bind")) {
                return SubCommand.filterPrefix(Collections.singletonList("list"), args[1]);
            }
            List<String> actions = Arrays.asList("key", "priority", "enable", "disable", "add", "set", "remove", "view");
            return SubCommand.filterPrefix(actions, args[1]);
        }
        if (args.length == 3) {
            String a0 = args[0].toLowerCase();
            if (a0.equals("bind") && args[1].equalsIgnoreCase("list")) {
                return SubCommand.filterPrefix(feature.store().macroNames(), args[2]);
            }
            String action = args[1].toLowerCase();
            if (action.equals("key")) {
                return SubCommand.filterPrefix(KEY_SUGGESTIONS, args[2]);
            }
        }
        return Collections.emptyList();
    }
}
