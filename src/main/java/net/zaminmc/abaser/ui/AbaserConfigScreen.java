package net.zaminmc.abaser.ui;

import io.github.notenoughupdates.moulconfig.gui.GuiScreenElementWrapper;
import io.github.notenoughupdates.moulconfig.gui.MoulConfigEditor;
import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;
import net.minecraft.client.gui.GuiScreen;

/**
 * Builds the unified MoulConfig screen. The processor is built once per
 * session: the categories are static annotations, the option values are
 * live bridges that re-read their owners on every access.
 */
public final class AbaserConfigScreen {

    private static MoulConfigProcessor<AbaserConfig> processor;

    private AbaserConfigScreen() {
    }

    /** The configuration screen; accessible with or without the clicker running. */
    public static GuiScreen create() {
        if (processor == null) {
            AbaserConfig config = new AbaserConfig();
            processor = MoulConfigProcessor.withDefaults(config);
            new ConfigProcessorDriver(processor).processConfig(config);
        }
        return new GuiScreenElementWrapper(new MoulConfigEditor<AbaserConfig>(processor));
    }
}
