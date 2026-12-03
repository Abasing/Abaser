package net.zaminmc.abaser.regions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;

/**
 * Region store behavior: normalization, scoping, dedup, persistence,
 * waypoint view model and the death record.
 */
public class RegionManagerTest {

    private static File tempDir() {
        File dir = new File("build/test-regions-" + System.nanoTime());
        dir.mkdirs();
        return dir;
    }

    @Test
    public void cornersNormalizeEitherOrder() {
        Region a = new Region("spawn", 0, "twerion.net", 20, 60, 30, -20, 57, -25);
        assertEquals(-20, a.minX);
        assertEquals(20, a.maxX);
        assertEquals(57, a.minY);
        assertEquals(60, a.maxY);
        assertEquals(-25, a.minZ);
        assertEquals(30, a.maxZ);
    }

    @Test
    public void containsIsInclusive() {
        Region a = new Region("r", 0, "", 0, 0, 0, 10, 10, 10);
        assertTrue(a.contains(0, 0, 0));
        assertTrue(a.contains(10, 10, 10));
        assertFalse(a.contains(10.1, 5, 5));
        assertFalse(a.contains(5, -0.1, 5));
    }

    @Test
    public void duplicateNamesAreRejectedPerScope() {
        RegionManager m = new RegionManager(tempDir());
        assertTrue(m.add(new Region("spawn", 0, "server-a", 0, 0, 0, 5, 5, 5)));
        assertFalse(m.add(new Region("SPAWN", 0, "server-a", 9, 9, 9, 9, 9, 9)));
        assertTrue("same name on another server is fine", m.add(new Region("spawn", 0, "server-b", 0, 0, 0, 5, 5, 5)));
    }

    @Test
    public void regionsAreScopedByServerAndDimension() {
        RegionManager m = new RegionManager(tempDir());
        m.add(new Region("base", 0, "server-a", 0, 0, 0, 5, 5, 5));
        assertNull(m.get("server-b", 0, "base"));
        assertNull(m.get("server-a", -1, "base"));
        assertNotNull(m.get("server-a", 0, "base"));
        assertNull("no cross-dimension spawn exclusion", m.spawnRegion("server-b", 0));
    }

    @Test
    public void spawnRegionIsTheNamedSpawn() {
        RegionManager m = new RegionManager(tempDir());
        m.add(new Region("home", 0, "s", 0, 0, 0, 1, 1, 1));
        assertNull(m.spawnRegion("s", 0));
        m.add(new Region("spawn", 0, "s", 0, 0, 0, 1, 1, 1));
        assertNotNull(m.spawnRegion("s", 0));
    }

    @Test
    public void persistenceRoundTrips() {
        File dir = tempDir();
        RegionManager m = new RegionManager(dir);
        m.add(new Region("spawn", -1, "s", -5, 60, -7, 5, 62, 7));
        m.setHomeCommand("s", -1, "spawn", "/home spawn");
        m.setAnchor("s", -1, "spawn", "1.5,64.5,2.5");
        m.setDeath(deathAt("s", -1));

        RegionManager reloaded = new RegionManager(dir);
        Region r = reloaded.get("s", -1, "spawn");
        assertNotNull(r);
        assertEquals("/home spawn", r.homeCommand);
        assertEquals(1.5, r.anchorX(), 1.0E-9);
        assertEquals(64.5, r.anchorY(), 1.0E-9);
        assertEquals(2.5, r.anchorZ(), 1.0E-9);
        assertTrue(reloaded.death().matches("s", -1));
    }

    @Test
    public void deleteAndClearScope() {
        File dir = tempDir();
        RegionManager m = new RegionManager(dir);
        m.add(new Region("a", 0, "s", 0, 0, 0, 1, 1, 1));
        m.add(new Region("b", 0, "other", 0, 0, 0, 1, 1, 1));
        assertTrue(m.remove("s", 0, "a"));
        assertFalse(m.remove("s", 0, "a"));
        m.clearSlot("other", 0);
        assertNull(m.get("other", 0, "b"));
        assertEquals(0, m.all("other", 0).size());
    }

    @Test
    public void waypointViewModelColorsAndHomes() {
        RegionManager m = new RegionManager(tempDir());
        m.add(new Region("spawn", 0, "s", 0, 0, 0, 4, 4, 4));
        m.setDeath(deathAt("s", 0));
        DeathLocation d = m.death();
        d.homeCommand = "/home bed";
        m.setDeath(d);

        java.util.List<Waypoint> waypoints = m.waypoints("s", 0);
        assertEquals(2, waypoints.size());
        Waypoint region = waypoints.get(0);
        assertEquals(Waypoint.Kind.REGION, region.kind);
        assertEquals("spawn", region.label);
        assertEquals(2.5, region.x, 1.0E-9);
        Waypoint death = waypoints.get(1);
        assertEquals(Waypoint.Kind.DEATH, death.kind);
        assertEquals("Last Death", death.label);
        assertEquals("/home bed", death.homeCommand);
        assertTrue("death marker is red", (death.color() & 0xFF0000) > 0xC0);
    }

    private static DeathLocation deathAt(String server, int dimension) {
        DeathLocation d = new DeathLocation();
        d.server = server;
        d.dimension = dimension;
        d.x = 1.0;
        d.y = 65.0;
        d.z = 2.0;
        d.timestamp = 1234567890L;
        return d;
    }
}
