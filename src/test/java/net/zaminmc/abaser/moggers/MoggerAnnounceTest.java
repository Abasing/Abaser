package net.zaminmc.abaser.moggers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Mogger announcement decisions: template substitution and the flood guards.
 */
public class MoggerAnnounceTest {

    @Test
    public void templateSubstitutesTheVictim() {
        MoggerManager manager = new MoggerManager(tempDir());
        assertEquals("I just killed steve", manager.announceText("steve"));
        manager.setTemplate("gg <player> ez");
        assertEquals("gg steve ez", manager.announceText("steve"));
    }

    @Test
    public void emptyTemplateFallsBackToTheDefault() {
        MoggerManager manager = new MoggerManager(tempDir());
        manager.setTemplate("   ");
        assertEquals("I just killed steve", manager.announceText("steve"));
    }

    @Test
    public void cooldownBlocksRepeatedAnnouncements() {
        // now=100, last announce=95, cooldown 20t -> blocked
        assertFalse(MoggerFeature.shouldAnnounce("a", 100, "a", 95, 20, 100));
        // cooldown elapsed -> allowed
        assertTrue(MoggerFeature.shouldAnnounce("a", 200, "a", 95, 20, 100));
    }

    @Test
    public void duplicateVictimInsideTheWindowIsBlocked() {
        // same victim 30 ticks later, duplicate window 100t -> blocked
        assertFalse(MoggerFeature.shouldAnnounce("steve", 130, "steve", 100, 10, 100));
        // a different victim is not a duplicate
        assertTrue(MoggerFeature.shouldAnnounce("alex", 130, "steve", 100, 10, 100));
    }

    @Test
    public void firstAnnouncementAlwaysAllowed() {
        assertTrue(MoggerFeature.shouldAnnounce("steve", 0, null, -1000, 10, 100));
    }

    @Test
    public void listOpsAreCaseInsensitive() {
        MoggerManager manager = new MoggerManager(tempDir());
        assertTrue(manager.add("Mr_Criminal"));
        assertFalse(manager.add("mr_criminal"));
        assertTrue(manager.contains("MR_CRIMINAL"));
        assertTrue(manager.remove("mr_criminal"));
        assertFalse(manager.contains("Mr_Criminal"));
    }

    private static java.io.File tempDir() {
        java.io.File dir = new java.io.File("build/test-moggers-" + System.nanoTime());
        dir.mkdirs();
        return dir;
    }
}
