package net.zaminmc.abaser.features.macros;

import net.zaminmc.abaser.core.sched.TickScheduler;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8 MacroEngineTest: single macro; multiple same key; priority ordering
 * deterministic; delays honored exactly; repeated presses sequential; world
 * unload cancels; double-run guard.
 */
public class MacroEngineTest {

    private static final class Sender implements MacroEngine.Sender {
        final List<String> commands = new ArrayList<String>();

        @Override
        public void send(String command) {
            commands.add(command);
        }
    }

    private static Macro macro(String name, int key, int priority, int... stepDelays) {
        Macro m = new Macro(name, key, priority);
        for (int i = 0; i < stepDelays.length; i++) {
            m.addStep(stepDelays[i], "/" + name + "-" + (i + 1));
        }
        return m;
    }

    @Test
    public void singleMacroRunsItsStepsWithDelays() {
        List<Macro> macros = new ArrayList<Macro>();
        macros.add(macro("pots", 7, 0, 0, 4, 4)); // steps: +0, +4, +4
        TickScheduler scheduler = new TickScheduler();
        Sender sender = new Sender();
        MacroEngine engine = new MacroEngine(scheduler, sender, macros);

        engine.trigger(7);
        scheduler.onTick(); // pass1: step1 (+0)
        scheduler.onTick(); // 2
        scheduler.onTick(); // 3
        scheduler.onTick(); // 4
        scheduler.onTick(); // 5: step2 (+4)
        scheduler.onTick(); // 6
        scheduler.onTick(); // 7
        scheduler.onTick(); // 8
        scheduler.onTick(); // 9: step3 (+8)
        assertEquals(3, sender.commands.size());
        assertEquals("/pots-1", sender.commands.get(0));
        assertEquals("/pots-2", sender.commands.get(1));
        assertEquals("/pots-3", sender.commands.get(2));
    }

    @Test
    public void multipleMacrosOnOneKeyRunInPriorityOrderSequentially() {
        List<Macro> macros = new ArrayList<Macro>();
        macros.add(macro("b-second", 7, 5, 0, 2)); // priority 5 -> runs second
        macros.add(macro("a-first", 7, 1, 0, 2));  // priority 1 -> runs first
        TickScheduler scheduler = new TickScheduler();
        Sender sender = new Sender();
        MacroEngine engine = new MacroEngine(scheduler, sender, macros);

        engine.trigger(7);
        scheduler.onTick(); // pass1: a1 (+0)
        scheduler.onTick(); // 2
        scheduler.onTick(); // 3: a2 (+2)
        scheduler.onTick(); // 4: b1 (+1-tick gap after a, then +0)
        scheduler.onTick(); // 5
        scheduler.onTick(); // 6: b2 (+2)
        assertEquals(4, sender.commands.size());
        assertEquals("/a-first-1", sender.commands.get(0));
        assertEquals("/a-first-2", sender.commands.get(1));
        assertEquals("/b-second-1", sender.commands.get(2));
        assertEquals("/b-second-2", sender.commands.get(3));
    }

    @Test
    public void priorityTiesBreakByNameDeterministically() {
        List<Macro> macros = new ArrayList<Macro>();
        macros.add(macro("zeta", 7, 3, 0));
        macros.add(macro("alpha", 7, 3, 0));
        TickScheduler scheduler = new TickScheduler();
        MacroEngine engine = new MacroEngine(scheduler, new Sender(), macros);
        List<Macro> selection = engine.selectionFor(7);
        assertEquals("alpha", selection.get(0).name); // name breaks the tie (§4.4)
        assertEquals("zeta", selection.get(1).name);
    }

    @Test
    public void disabledOrUnboundOrEmptyMacrosAreNeverSelected() {
        List<Macro> macros = new ArrayList<Macro>();
        Macro off = macro("off", 7, 0, 0);
        off.enabled = false;
        macros.add(off);
        macros.add(macro("unbound", 0, 0, 0)); // key 0 = unbound
        macros.add(macro("empty", 7, 0));       // no steps
        TickScheduler scheduler = new TickScheduler();
        MacroEngine engine = new MacroEngine(scheduler, new Sender(), macros);
        assertTrue(engine.selectionFor(7).isEmpty());
    }

    @Test
    public void repeatedPressWhileActiveIsGuardedThenRunsAgainAfterFinish() {
        List<Macro> macros = new ArrayList<Macro>();
        macros.add(macro("escape", 7, 0, 0, 6)); // +0, +6
        TickScheduler scheduler = new TickScheduler();
        Sender sender = new Sender();
        MacroEngine engine = new MacroEngine(scheduler, sender, macros);

        engine.trigger(7); // first press
        assertTrue(engine.isActive("escape"));
        engine.trigger(7); // second press while active: guarded (§4.4)
        scheduler.onTick(); // step1 of first run
        for (int i = 0; i < 7; i++) {
            scheduler.onTick(); // step2 fires; guard released at end
        }
        assertEquals(2, sender.commands.size()); // exactly one full run so far
        engine.trigger(7); // macro finished -> runs again
        scheduler.onTick();
        assertEquals(3, sender.commands.size()); // second run's step1
    }

    @Test
    public void worldUnloadCancelsQueuedSteps() {
        List<Macro> macros = new ArrayList<Macro>();
        macros.add(macro("pots", 7, 0, 0, 4, 4));
        TickScheduler scheduler = new TickScheduler();
        Sender sender = new Sender();
        MacroEngine engine = new MacroEngine(scheduler, sender, macros);

        engine.trigger(7);
        scheduler.onTick(); // step1 sent
        scheduler.onWorldUnload(); // §5.1: lifecycle cancels queued tasks
        engine.reset();           // and releases guards
        assertFalse(engine.isActive("pots"));
        for (int i = 0; i < 20; i++) {
            scheduler.onTick();
        }
        assertEquals(1, sender.commands.size()); // only step1; steps 2+3 cancelled
    }

    @Test
    public void selectionExcludesOtherKeys() {
        List<Macro> macros = new ArrayList<Macro>();
        macros.add(macro("gmacro", 7, 0, 0));
        TickScheduler scheduler = new TickScheduler();
        MacroEngine engine = new MacroEngine(scheduler, new Sender(), macros);
        assertTrue(engine.selectionFor(8).isEmpty());
        engine.trigger(8); // nothing bound to 8
        assertEquals(1, engine.selectionFor(7).size());
    }
}
