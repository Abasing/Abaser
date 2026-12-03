package net.zaminmc.abaser.features.macros;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.feature.LifecycleAware;
import net.zaminmc.abaser.core.input.InputManager;
import net.zaminmc.abaser.core.persist.MacroStore;
import net.zaminmc.abaser.core.sched.TickScheduler;
import net.zaminmc.abaser.util.ChatUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Macro feature shell (plan §4.4): wires the store, engine, and raw-key
 * watching; mutators autosave (A2 fixed).
 */
public final class MacroFeature implements LifecycleAware {

    private final InputManager input;
    private final MacroStore store;
    private final MacroEngine engine;
    private int[] watchedCodes = new int[0];

    public MacroFeature(InputManager input, MacroStore store, TickScheduler scheduler) {
        this.input = input;
        this.store = store;
        this.engine = new MacroEngine(
                scheduler,
                new MacroEngine.Sender() {
                    @Override
                    public void send(String command) {
                        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
                        ChatUtil.sendCommand(player, command);
                    }
                },
                store.macros());
        onChanged();
    }

    public MacroStore store() {
        return store;
    }

    public MacroEngine engine() {
        return engine;
    }

    /** Re-sync raw watched keys + autosave; called after ANY mutation (§4.4). */
    public void onChanged() {
        Set<Integer> codes = new HashSet<Integer>();
        List<Integer> watched = new ArrayList<Integer>();
        for (Macro m : store.macros()) {
            if (m.enabled && m.key != 0) {
                codes.add(m.key);
                watched.add(m.key);
            }
        }
        input.watchRawCodes(codes);
        int[] arr = new int[watched.size()];
        for (int i = 0; i < arr.length; i++) {
            arr[i] = watched.get(i);
        }
        watchedCodes = arr;
        store.save();
        AspDebugger.log("MACRO: watched keys=" + watchedCodes.length);
    }

    public void onClientTick() {
        for (int i = 0; i < watchedCodes.length; i++) {
            int code = watchedCodes[i];
            if (input.consumeRawPress(code)) {
                engine.trigger(code);
            }
        }
    }

    // ------------------------------------------------------------------ lifecycle (§5.1)

    private void resetAll() {
        engine.reset();
    }

    @Override
    public void onDeath() {
        resetAll();
    }

    @Override
    public void onRespawn() {
        resetAll();
    }

    @Override
    public void onWorldUnload() {
        resetAll();
        store.save(); // §4.4: autosave on world unload as well
    }

    @Override
    public void onDimensionChange() {
        resetAll();
    }

    @Override
    public void onServerChange() {
        resetAll();
    }
}
