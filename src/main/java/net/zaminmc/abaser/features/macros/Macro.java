package net.zaminmc.abaser.features.macros;

import java.util.ArrayList;
import java.util.List;

/**
 * One macro (plan §4.4, spec §22): id=name, key=LWJGL code (0=unbound),
 * priority (ascending execution order), enabled, ordered steps.
 */
public final class Macro {

    public final String name;
    public int key;            // LWJGL key code, 0 = unbound
    public int priority;       // lower runs first (§4.4)
    public boolean enabled = true;
    public final List<MacroStep> steps = new ArrayList<MacroStep>();

    public Macro(String name, int key, int priority) {
        this.name = name == null ? "" : name;
        this.key = key;
        this.priority = priority;
    }

    public boolean isUnbound() {
        return key == 0;
    }

    public void addStep(int delayBeforeTicks, String command) {
        steps.add(new MacroStep(delayBeforeTicks, command));
    }

    /** Replaces the step list (used by `set`-style updates). */
    public void setSteps(List<MacroStep> newSteps) {
        steps.clear();
        if (newSteps != null) {
            steps.addAll(newSteps);
        }
    }

    @Override
    public String toString() {
        return name + "(key=" + key + ",p=" + priority + (enabled ? "" : ",off") + "," + steps.size() + " steps)";
    }
}
