package net.zaminmc.abaser.targets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;

/**
 * The target store: case-insensitive list ops, per-server bounty dedup and
 * persistence that survives a reload.
 */
public class TargetManagerTest {

    private static File tempDir() {
        File dir = new File("build/test-targets-" + System.nanoTime());
        dir.mkdirs();
        return dir;
    }

    @Test
    public void addRemoveAndCaseInsensitiveMatching() {
        TargetManager m = new TargetManager(tempDir());
        assertTrue(m.add("Mr_Criminal"));
        assertFalse("duplicate (case-insensitive) is rejected", m.add("mr_criminal"));
        assertTrue(m.contains("MR_CRIMINAL"));
        assertTrue(m.remove("MR_CRIMINAL"));
        assertFalse(m.contains("Mr_Criminal"));
        assertFalse(m.remove("Mr_Criminal"));
    }

    @Test
    public void originalCaseIsPreserved() {
        TargetManager m = new TargetManager(tempDir());
        m.add("Mr_Criminal");
        assertEquals("Mr_Criminal", m.all().get(0));
    }

    @Test
    public void invalidNamesAreRejected() {
        TargetManager m = new TargetManager(tempDir());
        assertFalse(m.add(""));
        assertFalse(m.add("   "));
        assertFalse(m.add("this_name_is_way_too_long_for_minecraft"));
        assertEquals(0, m.size());
    }

    @Test
    public void bountyDedupIsPerServer() {
        TargetManager m = new TargetManager(tempDir());
        assertFalse(m.bountySubmitted("twerion.net", "steve"));
        m.markBountySubmitted("twerion.net", "steve");
        assertTrue(m.bountySubmitted("twerion.net", "STEVE"));
        assertFalse("another server has no record", m.bountySubmitted("other.net", "steve"));
        assertFalse("singleplayer has no server identity", m.bountySubmitted("", "steve"));
        m.markBountySubmitted("twerion.net", "steve");
        assertTrue("re-marking stays a single record", m.bountySubmitted("twerion.net", "steve"));
    }

    @Test
    public void persistenceRoundTripsTargetsAndBountyRecords() {
        File dir = tempDir();
        TargetManager m = new TargetManager(dir);
        m.add("Mr_Criminal");
        m.add("ninejax");
        m.markBountySubmitted("twerion.net", "Mr_Criminal");

        TargetManager reloaded = new TargetManager(dir);
        assertEquals(2, reloaded.size());
        assertEquals("Mr_Criminal", reloaded.all().get(0));
        assertTrue(reloaded.bountySubmitted("twerion.net", "mr_criminal"));
    }

    @Test
    public void clearDropsTargetsButKeepsBountyRecords() {
        File dir = tempDir();
        TargetManager m = new TargetManager(dir);
        m.add("steve");
        m.markBountySubmitted("twerion.net", "steve");
        m.clear();
        assertEquals(0, m.size());
        assertTrue("the submission record survives so a re-add cannot double-place",
                m.bountySubmitted("twerion.net", "steve"));
    }

    @Test
    public void brokenStoreRecoversToDefaults() {
        File dir = tempDir();
        try (java.io.FileWriter out = new java.io.FileWriter(new File(dir, "abaser_targets.json"))) {
            out.write("{ not valid json !!");
        } catch (java.io.IOException ignored) {
        }
        TargetManager m = new TargetManager(dir);
        assertEquals(0, m.size());
        assertTrue("the broken file is replaced on the next save", m.add("steve"));
        assertEquals(1, m.size());
    }
}
