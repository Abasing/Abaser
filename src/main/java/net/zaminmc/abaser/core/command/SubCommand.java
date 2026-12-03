package net.zaminmc.abaser.core.command;

import net.minecraft.command.ICommandSender;

import java.util.Collections;
import java.util.List;

/**
 * Tiny subcommand framework (plan §3.1 core/command).
 */
public abstract class SubCommand {

    /** Subcommand name as typed (lowercase), e.g. "macro". */
    public abstract String name();

    /** Aliases (including deprecated v1 aliases). */
    public String[] aliases() {
        return new String[0];
    }

    /** One-line usage shown by /abaser help. */
    public abstract String usage();

    /** Execute. args = everything after this subcommand's name. */
    public abstract void execute(ICommandSender sender, String[] args);

    /** Tab completion for the next token. */
    public List<String> tabComplete(ICommandSender sender, String[] args) {
        return Collections.emptyList();
    }

    protected static List<String> filterPrefix(List<String> options, String prefix) {
        List<String> out = new java.util.ArrayList<String>();
        for (String o : options) {
            if (o.toLowerCase().startsWith(prefix.toLowerCase())) {
                out.add(o);
            }
        }
        return out;
    }
}
