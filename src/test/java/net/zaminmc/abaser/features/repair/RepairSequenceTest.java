package net.zaminmc.abaser.features.repair;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8 repair sequencing + §4.3 contract: combat-safe subset, step order.
 */
public class RepairSequenceTest {

    @Test
    public void outOfCombatSequenceIsRepairAllStackRepairHand() {
        List<String> steps = RepairFeature.buildSteps(false);
        assertEquals(3, steps.size());
        assertEquals("/repair all", steps.get(0));
        assertEquals("/stack", steps.get(1));
        assertEquals("/repair hand", steps.get(2));
    }

    @Test
    public void inCombatSequenceSkipsRepairAll() {
        List<String> steps = RepairFeature.buildSteps(true);
        assertEquals(2, steps.size());
        assertEquals("/stack", steps.get(0));
        assertEquals("/repair hand", steps.get(1));
        assertTrue("combat-safe subset must never contain /repair all",
                !steps.contains("/repair all"));
    }
}
