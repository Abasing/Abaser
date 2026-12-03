package net.zaminmc.abaser.core.input;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import org.lwjgl.input.Keyboard;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Real keybindings + edge detection (plan §3.1, fixes A5).
 *
 * Two kinds of watched keys:
 *  1. action keybindings — real KeyBindings (Controls menu, rebindable,
 *     category passed through), edge-detected per tick;
 *  2. raw LWJGL codes — user macro keys; edge-detected with the same rules.
 *
 * All edges are gated on no-GUI-open: typing in chat never triggers anything.
 * Only DOWN edges are consumed by features (hold never re-fires).
 */
public final class InputManager {

    private final Minecraft mc;

    private static final class Action {
        final KeyBinding binding;
        final String id;
        boolean prevDown;
        KeyEdge edge = KeyEdge.NONE;

        Action(String id, KeyBinding binding) {
            this.id = id;
            this.binding = binding;
        }
    }

    private final Map<String, Action> actions = new HashMap<String, Action>();
    private final Set<Integer> rawWatched = new HashSet<Integer>();
    private final Map<Integer, Boolean> rawPrev = new HashMap<Integer, Boolean>();
    private final Map<Integer, KeyEdge> rawEdges = new HashMap<Integer, KeyEdge>();

    public InputManager(Minecraft mc) {
        this.mc = mc;
    }

    /** Registers a real KeyBinding (shows in Controls under the category). */
    public void registerAction(String id, String langKey, int defaultKey, String category) {
        KeyBinding kb = new KeyBinding(langKey, defaultKey, category);
        ClientRegistry.registerKeyBinding(kb);
        actions.put(id, new Action(id, kb));
    }

    /** Replaces the watched raw code set (macro keys); called when macros change. */
    public void watchRawCodes(Set<Integer> codes) {
        rawWatched.clear();
        if (codes != null) {
            rawWatched.addAll(codes);
        }
        rawPrev.keySet().retainAll(rawWatched);
        rawEdges.keySet().retainAll(rawWatched);
    }

    /** Per-tick edge detection for everything watched. */
    public void onTick() {
        boolean guiOpen = mc.currentScreen != null;
        for (Action a : actions.values()) {
            boolean down = !guiOpen && a.binding.isKeyDown();
            a.edge = edgeOf(a.prevDown, down);
            a.prevDown = down;
            if (a.edge == KeyEdge.DOWN) {
                AspDebugger.log("KEY EDGE: action=" + a.id + " key=" + a.binding.getKeyCode());
            }
        }
        for (int code : rawWatched) {
            boolean down = !guiOpen && Keyboard.isKeyDown(code);
            boolean prev = rawPrev.containsKey(code) ? rawPrev.get(code) : false;
            rawEdges.put(code, edgeOf(prev, down));
            rawPrev.put(code, down);
        }
    }

    private static KeyEdge edgeOf(boolean prev, boolean now) {
        if (now) {
            return prev ? KeyEdge.HOLD : KeyEdge.DOWN;
        }
        return prev ? KeyEdge.UP : KeyEdge.NONE;
    }

    /** Current edge for an action keybinding ("NONE" when unknown). */
    public KeyEdge edge(String actionId) {
        Action a = actions.get(actionId);
        return a == null ? KeyEdge.NONE : a.edge;
    }

    /** True once per DOWN edge of an action keybinding. */
    public boolean consumePress(String actionId) {
        Action a = actions.get(actionId);
        if (a == null || a.edge != KeyEdge.DOWN) {
            return false;
        }
        a.edge = KeyEdge.NONE; // consumed
        return true;
    }

    /** True once per DOWN edge of a raw watched code. */
    public boolean consumeRawPress(int code) {
        KeyEdge e = rawEdges.get(code);
        if (e == null || e != KeyEdge.DOWN) {
            return false;
        }
        rawEdges.put(code, KeyEdge.NONE); // consumed
        return true;
    }

    /** The underlying KeyBinding for an action id, or null when unknown. */
    public KeyBinding keybind(String actionId) {
        Action a = actions.get(actionId);
        return a == null ? null : a.binding;
    }

    /** Human-readable binding summary (for /abaser output). */
    public String describe(String actionId) {
        Action a = actions.get(actionId);
        if (a == null) {
            return "unbound";
        }
        return Keyboard.getKeyName(a.binding.getKeyCode()) + " (rebindable in Controls)";
    }
}
