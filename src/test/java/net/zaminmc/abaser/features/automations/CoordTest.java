package net.zaminmc.abaser.features.automations;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8 CoordTest: enter/inside/exit/re-enter edges; multi-axis AND;
 * debounce rearm window; teleport jump disarms; all-off idle.
 */
public class CoordTest {

    private static final class Probe implements CoordAutomation.Probe {
        double x;
        double y;
        double z;

        @Override public double x() { return x; }

        @Override public double y() { return y; }

        @Override public double z() { return z; }
    }

    private static final class Fired {
        final List<String> events = new ArrayList<String>();

        void add(String command) {
            events.add(command);
        }
    }

    private static CoordAutomation make(Probe probe, Fired fired, String xSpec, String ySpec, String zSpec) {
        return make(probe, fired, xSpec, ySpec, zSpec, 0); // no cooldown gate unless a test asks for it
    }

    private static CoordAutomation make(Probe probe, Fired fired, String xSpec, String ySpec, String zSpec, int cooldown) {
        return new CoordAutomation(
                AxisCondition.parse(xSpec), AxisCondition.parse(ySpec), AxisCondition.parse(zSpec),
                "/spawn", 20, cooldown, 64.0, probe,
                new CoordAutomation.Sink() {
                    @Override public void fire(String command, String describe) {
                        fired.add(command + "@" + describe);
                    }
                });
    }

    // ------------------------------------------------------------------ AxisCondition

    @Test
    public void axisConditionParsingAndEvaluation() {
        assertTrue(AxisCondition.parse("off").isOff());
        assertTrue(AxisCondition.parse(null).isOff());
        assertTrue(AxisCondition.parse("<= 5").evaluate(5.0));
        assertTrue(AxisCondition.parse("<= 5").evaluate(4.9));
        assertFalse(AxisCondition.parse("<= 5").evaluate(5.1));
        assertTrue(AxisCondition.parse(">= 100").evaluate(100.0));
        assertFalse(AxisCondition.parse(">= 100").evaluate(99.0));
        assertTrue(AxisCondition.parse("range -20 20").evaluate(-20.0));
        assertTrue(AxisCondition.parse("range -20 20").evaluate(20.0));
        assertFalse(AxisCondition.parse("range -20 20").evaluate(20.1));
        assertTrue(AxisCondition.parse("exact 5").evaluate(5.4));   // block tolerant
        assertFalse(AxisCondition.parse("exact 5").evaluate(6.2));
        assertTrue(AxisCondition.parse("garbage").isOff());          // degrades to OFF
        assertEquals("Y<=5", AxisCondition.parse("<= 5").describe("Y"));
    }

    @Test
    public void offIsIdentityForAnd() {
        assertTrue(AxisCondition.off().evaluate(-12345.0));
        assertTrue(AxisCondition.off().evaluate(99999.0));
    }

    // ------------------------------------------------------------------ edge semantics

    @Test
    public void firesOnceOnEnterNeverWhileInside() {
        Probe probe = new Probe();
        Fired fired = new Fired();
        CoordAutomation auto = make(probe, fired, "off", "<= 5", "off");

        probe.y = 10.0;
        auto.onTick(); // outside — armed
        assertEquals(0, fired.events.size());
        probe.y = 4.0;
        auto.onTick(); // false->true edge: FIRE
        assertEquals(1, fired.events.size());
        auto.onTick(); // still inside: silent (§29)
        auto.onTick();
        assertEquals(1, fired.events.size());
    }

    @Test
    public void rearmRequiresStayingFalseForTheDelay() {
        Probe probe = new Probe();
        Fired fired = new Fired();
        CoordAutomation auto = make(probe, fired, "off", "<= 5", "off"); // rearm=20

        probe.y = 10.0;
        auto.onTick(); // armed, outside
        probe.y = 4.0;
        auto.onTick(); // FIRE
        probe.y = 10.0;
        for (int i = 0; i < 19; i++) {
            auto.onTick(); // false streak 19/20 — not yet rearmed
        }
        probe.y = 4.0;
        auto.onTick(); // back inside during debounce: NO fire (stays WAIT_EXIT)
        assertEquals(1, fired.events.size());
        probe.y = 10.0;
        for (int i = 0; i < 20; i++) {
            auto.onTick(); // full false streak -> ARMED
        }
        probe.y = 4.0;
        auto.onTick(); // false->true edge again: FIRE (§29 re-arm)
        assertEquals(2, fired.events.size());
    }

    @Test
    public void multiAxisIsConjunction() {
        Probe probe = new Probe();
        Fired fired = new Fired();
        CoordAutomation auto = make(probe, fired, ">= 100", "<= 5", "range -20 20");

        probe.x = 50.0;
        probe.y = 4.0;
        probe.z = 0.0;
        auto.onTick(); // X fails: inside=false
        probe.x = 100.0;
        auto.onTick(); // all true: edge -> FIRE
        assertEquals(1, fired.events.size());

        // now Y goes above: not inside; comes back after rearm -> fires again
        probe.y = 10.0;
        for (int i = 0; i < 21; i++) {
            auto.onTick();
        }
        probe.y = 4.0;
        auto.onTick(); // second fire
        assertEquals(2, fired.events.size());
    }

    @Test
    public void cooldownBlocksRapidRefires() {
        Probe probe = new Probe();
        Fired fired = new Fired();
        CoordAutomation auto = make(probe, fired, "off", "<= 5", "off", 100); // cooldown gate ON

        probe.y = 10.0;
        auto.onTick();
        probe.y = 4.0;
        auto.onTick(); // fire 1
        probe.y = 10.0;
        for (int i = 0; i < 21; i++) {
            auto.onTick(); // rearm (20t) — but cooldown is 100t
        }
        probe.y = 4.0;
        auto.onTick(); // edge again but cooldown active: SKIP (§4.5 cooldownTicks)
        assertEquals(1, fired.events.size());
    }

    @Test
    public void teleportJumpDisarms() {
        Probe probe = new Probe();
        Fired fired = new Fired();
        CoordAutomation auto = make(probe, fired, "off", "<= 5", "off");

        probe.y = 10.0;
        auto.onTick(); // armed
        probe.y = 4.0;
        auto.onTick(); // FIRE
        // teleport-style jump: leave the condition zone by a >64-block jump
        probe.y = 200.0; // from 4.0 -> 200.0 is >64 blocks
        auto.onTick(); // disarm logged, requires full exit+delay cycle
        probe.y = 10.0;
        for (int i = 0; i < 21; i++) {
            auto.onTick(); // rearm
        }
        probe.y = 4.0;
        auto.onTick(); // fires only after the FULL false->true cycle (conservative §4.5)
        assertEquals(2, fired.events.size());
    }

    @Test
    public void allOffIsIdle() {
        Probe probe = new Probe();
        Fired fired = new Fired();
        CoordAutomation auto = make(probe, fired, "off", "off", "off");
        for (int i = 0; i < 100; i++) {
            auto.onTick();
        }
        assertTrue(auto.isIdle());
        assertEquals(0, fired.events.size());
    }

    @Test
    public void lifecycleDisarms() {
        Probe probe = new Probe();
        Fired fired = new Fired();
        CoordAutomation auto = make(probe, fired, "off", "<= 5", "off");
        probe.y = 10.0;
        auto.onTick();
        auto.onDeath(); // §5.1: disarm
        probe.y = 4.0;
        auto.onTick(); // no fire — needs a full exit+delay cycle after the reset
        assertEquals(0, fired.events.size());
        probe.y = 10.0;
        for (int i = 0; i < 21; i++) {
            auto.onTick();
        }
        probe.y = 4.0;
        auto.onTick();
        assertEquals(1, fired.events.size());
    }
}
