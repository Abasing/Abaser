package net.zaminmc.abaser.features.macros;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.sched.TickScheduler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Macro execution engine (plan §4.4, spec §19/20/25) — one trigger per
 * DOWN edge, ordered selection, sequential batch runs on the shared
 * TickScheduler, one command per tick, deterministic priority order.
 */
public final class MacroEngine {

    /** Sends one command (the server chat path). */
    public interface Sender {
        void send(String command);
    }

    private final TickScheduler scheduler;
    private final Sender sender;
    private final List<Macro> macros;
    private final Set<String> active = new HashSet<String>();

    public MacroEngine(TickScheduler scheduler, Sender sender, List<Macro> macros) {
        this.scheduler = scheduler;
        this.sender = sender;
        this.macros = macros;
    }

    /** All enabled macros bound to this key, in execution order (§4.4/§25). */
    public List<Macro> selectionFor(int keyCode) {
        List<Macro> out = new ArrayList<Macro>();
        for (Macro m : macros) {
            if (m.enabled && m.key == keyCode && !m.steps.isEmpty()) {
                out.add(m);
            }
        }
        Collections.sort(out, new Comparator<Macro>() {
            @Override
            public int compare(Macro a, Macro b) {
                int byPriority = Integer.compare(a.priority, b.priority);
                return byPriority != 0 ? byPriority : a.name.compareToIgnoreCase(b.name);
            }
        });
        return out;
    }

    /** A key press (DOWN edge) — runs the selected macros as ONE sequential batch. */
    public void trigger(int keyCode) {
        List<Macro> selection = selectionFor(keyCode);
        if (selection.isEmpty()) {
            return;
        }
        AspDebugger.log("MACRO TRIGGER: key=" + keyCode + " selection=" + selection.size());
        int base = 0;
        boolean firstMacro = true;
        for (final Macro m : selection) {
            if (active.contains(m.name)) {
                AspDebugger.log("MACRO SKIP: " + m.name + " already running (double-run guard §4.4)");
                continue;
            }
            if (!firstMacro) {
                base += 1; // 1-tick gap between macros: strict sequence, no same-tick bursts
            }
            firstMacro = false;
            active.add(m.name);
            final int stepCount = m.steps.size();
            for (int i = 0; i < stepCount; i++) {
                final MacroStep step = m.steps.get(i);
                final int stepNumber = i + 1;
                base += step.delayBeforeTicks;
                final String macroName = m.name;
                scheduler.schedule(base, new Runnable() {
                    @Override
                    public void run() {
                        sender.send(step.command);
                        AspDebugger.log("MACRO STEP: macro=" + macroName + " step=" + stepNumber
                                + " command=" + step.command);
                    }
                }, "macro");
            }
            // end-of-macro marker releases the double-run guard at the batch's pace
            final String doneName = m.name;
            scheduler.schedule(base, new Runnable() {
                @Override
                public void run() {
                    active.remove(doneName);
                }
            }, "macro");
        }
    }

    public boolean isActive(String name) {
        return active.contains(name);
    }

    public int activeCount() {
        return active.size();
    }

    /** Lifecycle: release all guards (queued tasks are cancelled by the scheduler). */
    public void reset() {
        active.clear();
    }
}
