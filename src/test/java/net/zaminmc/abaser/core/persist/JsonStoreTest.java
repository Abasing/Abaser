package net.zaminmc.abaser.core.persist;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8 JsonStoreTest: macro model round-trip; corrupt -> .broken backup.
 */
public class JsonStoreTest {

    @Test
    public void macroModelRoundTripThroughStore() throws IOException {
        File dir = Files.createTempDirectory("aspa-json-test").toFile();
        MacroStore store = new MacroStore(dir);
        net.zaminmc.abaser.features.macros.Macro m =
                new net.zaminmc.abaser.features.macros.Macro("pots", 7, 2);
        m.enabled = false;
        m.addStep(0, "/pv 1");
        m.addStep(4, "/fix all");
        store.macros().add(m);
        store.save();

        MacroStore loaded = new MacroStore(dir);
        loaded.load();
        assertEquals(1, loaded.macros().size());
        net.zaminmc.abaser.features.macros.Macro back = loaded.byName("POTS"); // case-insensitive
        assertEquals(7, back.key);
        assertEquals(2, back.priority);
        assertTrue(!back.enabled);
        assertEquals(2, back.steps.size());
        assertEquals(0, back.steps.get(0).delayBeforeTicks);
        assertEquals("/pv 1", back.steps.get(0).command);
        assertEquals(4, back.steps.get(1).delayBeforeTicks);
        assertEquals("/fix all", back.steps.get(1).command);
    }

    @Test
    public void corruptFileIsBackedUpAndStartsEmpty() throws IOException {
        File dir = Files.createTempDirectory("aspa-json-corrupt").toFile();
        File file = new File(dir, "aspa_macros.json");
        Files.write(file.toPath(), "{ this is not json ]".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        MacroStore store = new MacroStore(dir);
        store.load();
        assertEquals(0, store.macros().size()); // loud log + empty (§4.4)
        assertTrue(new File(dir, "aspa_macros.json.broken").exists());
        assertTrue(!file.exists());
    }

    // ------------------------------------------------------------------ primitive round-trips

    @Test
    public void jsonValueRoundTrip() {
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("name", "aspa \"quoted\"\nnewline");
        root.put("n", 42);
        root.put("d", 2.5);
        root.put("b", Boolean.TRUE);
        List<Object> list = new ArrayList<Object>();
        list.add(1);
        list.add("two");
        Map<String, Object> nested = new LinkedHashMap<String, Object>();
        nested.put("k", "v");
        list.add(nested);
        root.put("list", list);

        String json = JsonStore.write(root);
        Object back = JsonStore.parse(json);
        assertTrue(back instanceof Map);
        Map<?, ?> m = (Map<?, ?>) back;
        assertEquals("aspa \"quoted\"\nnewline", m.get("name"));
        assertEquals(42, m.get("n"));
        assertEquals(2.5, (Double) m.get("d"), 0.0001);
        assertEquals(Boolean.TRUE, m.get("b"));
        List<?> l = (List<?>) m.get("list");
        assertEquals(3, l.size());
        assertEquals(1, l.get(0));
        assertEquals("two", l.get(1));
        Map<?, ?> n = (Map<?, ?>) l.get(2);
        assertEquals("v", n.get("k"));
    }

    @Test
    public void escapesAndPunctuationSurvive() {
        // §-codes are common in commands; make sure they round-trip (they are plain chars)
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("cmd", "/msg Zamin hi §7!");
        Object back = JsonStore.parse(JsonStore.write(root));
        assertEquals("/msg Zamin hi §7!", ((Map<?, ?>) back).get("cmd"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void trailingGarbageRejected() {
        JsonStore.parse("{} trailing");
    }

    @Test(expected = IllegalArgumentException.class)
    public void truncatedJsonRejected() {
        JsonStore.parse("{\"a\": [1, 2");
    }
}
