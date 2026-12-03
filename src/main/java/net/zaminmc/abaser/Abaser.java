package net.zaminmc.abaser;

import org.apache.logging.log4j.Logger;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

import java.io.File;

/**
 * Abaser -- the unified client mod for Minecraft 1.8.9.
 *
 * The auto-clicking itself still lives in the standalone Abaser Clicker
 * executable (see exe/ in this repository): the mod starts it when a server
 * loads, feeds it live game state over stdin, lets the configuration screen
 * edit its settings through the same link and stops it when the game closes.
 *
 * Everything else is the mod's own client-side feature set: the aim assist
 * (melee + bow), player ESP, projectile trajectory prediction, the combat
 * estimate, the heal/repair helpers, macros and automations, the event
 * guider, regions and waypoints, targets and bounties, mogger announcements
 * and the unified MoulConfig configuration screen. The formerly separate
 * ASPA addon is integrated here as the core/features packages — one mod id,
 * one entry point, one command tree, one configuration system.
 */
@Mod(modid = AbaserInfo.MOD_ID, name = AbaserInfo.NAME,
     version = AbaserInfo.VERSION, acceptedMinecraftVersions = "[1.8.9]",
     clientSideOnly = true)
public class Abaser {

    public static final String MODID   = AbaserInfo.MOD_ID;
    public static final String NAME    = AbaserInfo.NAME;
    public static final String VERSION = AbaserInfo.VERSION;

    public static Logger logger;

    /** FML-provided mod config directory (captured in preInit; used by commands). */
    public static File configDir;

    @SidedProxy(clientSide = "net.zaminmc.abaser.ClientProxy",
                serverSide = "net.zaminmc.abaser.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        logger = event.getModLog();
        configDir = event.getModConfigurationDirectory();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);
    }
}
