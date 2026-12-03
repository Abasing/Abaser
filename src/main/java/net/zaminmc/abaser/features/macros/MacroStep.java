package net.zaminmc.abaser.features.macros;

import java.util.ArrayList;
import java.util.List;

/**
 * One macro step (plan §4.4): wait delayBeforeTicks, then send command.
 * Step 1 usually has delay 0 (fires the same tick as the key press).
 */
public final class MacroStep {

    public final int delayBeforeTicks;
    public final String command;

    public MacroStep(int delayBeforeTicks, String command) {
        this.delayBeforeTicks = Math.max(0, delayBeforeTicks);
        this.command = command == null ? "" : command;
    }

    @Override
    public String toString() {
        return "+" + delayBeforeTicks + "t " + command;
    }
}
