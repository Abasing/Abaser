package net.zaminmc.abaser;

import net.minecraft.client.Minecraft;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * Client-side wiring.
 *
 * The clicker itself is the standalone Abaser Clicker executable; this mod
 * starts it when a server loads, feeds it game state (open GUIs, held item)
 * over stdin, reads the exe's settings + live status from stdout for the
 * configuration screen, and stops it when the game closes. Everything else
 * — aim assist, combat estimate, heal/repair, macros, automations, guider,
 * HUD, ESP, trajectory, regions, targets, moggers — is wired by
 * {@link AbaserFeatures} on top of one shared input manager and one tick hub.
 */
public class ClientProxy extends CommonProxy {

    @Override
    public void init(FMLInitializationEvent event) {
        // the unified /abaser command tree
        ClientCommandHandler.instance.registerCommand(new CommandAbaser());
        // the addon features: hubs, input, scheduler, combat/heal/repair,
        // macros, automations, guider, HUD pack, update checker
        new AbaserFeatures(Minecraft.getMinecraft());
        // the aim assist's own settings, from config/abaser_aim.json
        AimAssist.cfg = AimAssistConfig.load();
        // the peace/team list parser rides the forge bus (chat events)
        MinecraftForge.EVENT_BUS.register(new PeaceList());
        // game closing -> clicker closes with it (the exe also exits on stdin
        // EOF, so this hook is the polite path, not the only path)
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            public void run() { ClientTickHandler.shutdownClicker(); }
        }, "Abaser-Shutdown"));
        try {
            Abaser.logger.info("Config UI: MoulConfig processor built with "
                    + net.zaminmc.abaser.ui.AbaserConfigScreen.probe() + " categories");
        } catch (Throwable ex) {
            Abaser.logger.error("Config UI: MoulConfig probe failed", ex);
        }
        Abaser.logger.info("Abaser ready -- join a world and the Abaser Clicker exe starts in your tray");
    }
}
