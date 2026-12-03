package net.zaminmc.abaser.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8 (Ver under update checker scope): semver-lite comparison.
 */
public class VerTest {

    @Test
    public void coreOrdering() {
        assertTrue(Ver.compare("2.1.0", "2.0.0") > 0);
        assertTrue(Ver.compare("1.9.9", "2.0.0") < 0);
        assertTrue(Ver.compare("2.0.10", "2.0.9") > 0);
        assertEquals(0, Ver.compare("2.0.0", "2.0.0"));
        assertEquals(0, Ver.compare("v2.0.0", "2.0.0"));
        assertEquals(0, Ver.compare("2.0", "2.0.0")); // missing segments = 0
    }

    @Test
    public void prereleaseOrdering() {
        assertTrue(Ver.compare("2.0.0-rc.1", "2.0.0") < 0); // release > prerelease
        assertTrue(Ver.compare("2.0.0-beta.1", "2.0.0-rc.1") < 0); // beta < rc (alphanumeric)
        assertTrue(Ver.compare("2.0.0-rc.2", "2.0.0-rc.10") < 0); // numeric identifiers: 2 < 10
        assertTrue(Ver.compare("2.0.0-rc.1.1", "2.0.0-rc.1") > 0); // more fields = larger
        assertEquals(0, Ver.compare("2.0.0-rc.1", "2.0.0-rc.1"));
    }

    @Test
    public void snapshotTreatedAsBaseForCurrent() {
        // dev builds must not nag: current 2.0.0-SNAPSHOT vs latest 2.0.0 -> not newer
        assertFalse(Ver.isNewer("2.0.0", "2.0.0-SNAPSHOT"));
        // but a genuinely newer release does notify
        assertTrue(Ver.isNewer("2.1.0", "2.0.0-SNAPSHOT"));
        // prerelease of a future version is still newer than the older snapshot
        assertTrue(Ver.isNewer("2.1.0-rc.1", "2.0.0-SNAPSHOT"));
        // same-version prerelease is NOT newer than the snapshot of the same base
        assertFalse(Ver.isNewer("2.0.0-rc.1", "2.0.0-SNAPSHOT"));
    }

    @Test
    public void garbageIsNeverNewer() {
        assertFalse(Ver.isNewer(null, "2.0.0"));
        assertFalse(Ver.isNewer("", "2.0.0"));
        assertFalse(Ver.isNewer("latest", "2.0.0"));
        // "latest" parses as core 0.0.0 + prerelease ["latest"] -> older than 2.0.0
    }

    @Test
    public void tagFormAccepted() {
        assertTrue(Ver.isNewer("v2.1.0", "v2.0.0"));
        assertTrue(Ver.isNewer("2.1.0", "v2.0.0-SNAPSHOT"));
    }
}
