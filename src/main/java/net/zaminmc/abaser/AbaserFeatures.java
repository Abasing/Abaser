package net.zaminmc.abaser;

import net.zaminmc.abaser.core.command.SubCommand;
import net.zaminmc.abaser.core.config.AspaConfig;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.dispatch.ClientTickHub;
import net.zaminmc.abaser.core.dispatch.ForgeEventHub;
import net.zaminmc.abaser.core.dispatch.LifecycleManager;
import net.zaminmc.abaser.core.hud.HudLayoutScreen;
import net.zaminmc.abaser.core.hud.OverlayRenderer;
import net.zaminmc.abaser.core.input.InputManager;
import net.zaminmc.abaser.core.persist.MacroStore;
import net.zaminmc.abaser.core.sched.TickScheduler;
import net.zaminmc.abaser.core.update.UpdateChecker;
import net.zaminmc.abaser.features.automations.AxisCondition;
import net.zaminmc.abaser.features.automations.CoordAutomation;
import net.zaminmc.abaser.features.automations.CoordCommands;
import net.zaminmc.abaser.features.automations.HeldCommands;
import net.zaminmc.abaser.features.automations.HeldItemAutomation;
import net.zaminmc.abaser.features.automations.ItemRule;
import net.zaminmc.abaser.features.combat.CombatFeature;
import net.zaminmc.abaser.features.combat.CombatTracker;
import net.zaminmc.abaser.features.guider.EventGuider;
import net.zaminmc.abaser.aim.BowAimAssist;
import net.zaminmc.abaser.esp.EspRenderer;
import net.zaminmc.abaser.projectile.ProjectilePredictor;
import net.zaminmc.abaser.projectile.TrajectoryRenderer;
import net.zaminmc.abaser.features.guider.GuiderCommands;
import net.zaminmc.abaser.features.hudpack.NotificationsModule;
import net.zaminmc.abaser.moggers.MoggerCommands;
import net.zaminmc.abaser.moggers.MoggerFeature;
import net.zaminmc.abaser.moggers.MoggerManager;
import net.zaminmc.abaser.targets.TargetCommands;
import net.zaminmc.abaser.targets.TargetFeature;
import net.zaminmc.abaser.targets.TargetManager;
import net.zaminmc.abaser.features.heal.HealFeature;
import net.zaminmc.abaser.features.hudpack.ArmorModule;
import net.zaminmc.abaser.features.hudpack.CombatModule;
import net.zaminmc.abaser.features.hudpack.CpsModule;
import net.zaminmc.abaser.features.hudpack.FpsModule;
import net.zaminmc.abaser.features.hudpack.HealModule;
import net.zaminmc.abaser.features.hudpack.HudCommands;
import net.zaminmc.abaser.features.hudpack.HudModule;
import net.zaminmc.abaser.features.hudpack.KeystrokesModule;
import net.zaminmc.abaser.features.hudpack.PingModule;
import net.zaminmc.abaser.features.hudpack.PotionModule;
import net.zaminmc.abaser.features.macros.MacroCommands;
import net.zaminmc.abaser.features.macros.MacroFeature;
import net.zaminmc.abaser.features.repair.RepairFeature;
import net.zaminmc.abaser.util.ChatUtil;
import net.zaminmc.abaser.regions.AbaserRegions;
import net.zaminmc.abaser.regions.ClientContext;
import net.zaminmc.abaser.regions.Region;
import net.zaminmc.abaser.regions.RegionCommands;
import net.zaminmc.abaser.regions.RegionSelection;
import net.zaminmc.abaser.regions.RegionManager;
import net.zaminmc.abaser.util.ItemMatchers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * The addon feature wiring — formerly the ASPA mod entry point, now one
 * part of Abaser's lifecycle. Owns the shared services (input manager,
 * tick scheduler, lifecycle manager) and every feature derived from the
 * ASPA codebase: combat estimate, heal charge, repair macro, macros,
 * coordinate/held-item automations, event guider, HUD pack and update
 * checker. Clicker link, aim assist and peace list stay where they were.
 *
 * Construction order is fixed: hubs -> shared services -> features -> HUD
 * -> tick participants in a defined order -> command registration -> event
 * bus registration. One listener per Forge event, ever.
 */
public final class AbaserFeatures {

    private static AbaserFeatures instance;

    public static AbaserFeatures get() {
        return instance;
    }

    // core dispatch
    private final ClientTickHub tickHub = new ClientTickHub();
    private final ForgeEventHub eventHub = new ForgeEventHub();
    private final LifecycleManager lifecycle;

    // shared services
    private final InputManager input;
    private final TickScheduler scheduler;
    private final MacroStore macroStore;

    // features
    private final CombatTracker combatTracker = new CombatTracker();
    private final CombatFeature combatFeature;
    private final HealFeature healFeature;
    private final RepairFeature repairFeature;
    private final MacroFeature macroFeature;
    private final CoordAutomation coordAutomation;
    private final HeldItemAutomation heldAutomation;
    private final EventGuider guiderFeature;
    private final UpdateChecker updateChecker;
    private final List<HudModule> hudModules;
    private final AbaserRegions regions;
    private final MoggerManager moggerManager;
    private final MoggerFeature moggerFeature;
    private final TargetManager targetManager;
    private final TargetFeature targetFeature;
    private final NotificationsModule notifications;
    private final EspRenderer espRenderer = new EspRenderer();
    private final BowAimAssist bowAimAssist = new BowAimAssist();
    private final ProjectilePredictor projectilePredictor = new ProjectilePredictor();
    private final TrajectoryRenderer trajectoryRenderer = new TrajectoryRenderer(projectilePredictor);

    public AbaserFeatures(Minecraft mc) {
        instance = this;

        // --- config: aspa.cfg + aspa_macros.json + regions, all under the
        //     Abaser config dir (existing ASPA file names keep migrating) ---
        AspaConfig.load(Abaser.configDir);
        AspDebugger.setEnabled(ConfigCache.debug);
        macroStore = new MacroStore(Abaser.configDir);
        macroStore.load();

        // --- hubs ---
        lifecycle = new LifecycleManager(mc);

        // --- shared services: every keybind the mod ships, one manager ---
        input = new InputManager(mc);
        input.registerAction("panel", "key.abaser.panel", Keyboard.KEY_RSHIFT, Abaser.NAME);
        input.registerAction("aim", "key.abaser.aimassist", Keyboard.KEY_G, Abaser.NAME);
        input.registerAction("heal", "key.abaser.heal", Keyboard.KEY_F, Abaser.NAME);
        input.registerAction("repair", "key.abaser.repair", Keyboard.KEY_R, Abaser.NAME);
        input.registerAction("hudEdit", "key.abaser.hudedit", Keyboard.KEY_H, Abaser.NAME);
        input.registerAction("guider", "key.abaser.guider", Keyboard.KEY_NONE, Abaser.NAME);

        regions = new AbaserRegions(Abaser.configDir);
        lifecycle.registerLifecycleAware(regions);

        scheduler = new TickScheduler();
        lifecycle.registerLifecycleAware(scheduler);

        // --- features ---
        combatFeature = new CombatFeature(mc, combatTracker, Abaser.configDir,
                new CombatFeature.SpawnGate() {
                    @Override public boolean isInsideSpawn() { return insideSpawn(mc); }
                });
        healFeature = new HealFeature(mc, input);
        repairFeature = new RepairFeature(mc, input, combatTracker, scheduler);
        lifecycle.registerLifecycleAware(combatFeature);
        lifecycle.registerLifecycleAware(healFeature);
        lifecycle.registerLifecycleAware(repairFeature);

        macroFeature = new MacroFeature(input, macroStore, scheduler);
        lifecycle.registerLifecycleAware(macroFeature);

        coordAutomation = new CoordAutomation(
                AxisCondition.parse(ConfigCache.coordX),
                AxisCondition.parse(ConfigCache.coordY),
                AxisCondition.parse(ConfigCache.coordZ),
                ConfigCache.coordCommand,
                ConfigCache.coordRearmDelayTicks,
                ConfigCache.coordCooldownTicks,
                ConfigCache.coordTeleportGuardBlocks,
                new CoordAutomation.Probe() {
                    @Override public double x() { return mc.thePlayer != null ? mc.thePlayer.posX : 0.0; }
                    @Override public double y() { return mc.thePlayer != null ? mc.thePlayer.posY : 0.0; }
                    @Override public double z() { return mc.thePlayer != null ? mc.thePlayer.posZ : 0.0; }
                },
                new CoordAutomation.Sink() {
                    @Override public void fire(String command, String describe) {
                        ChatUtil.sendCommand(mc.thePlayer, command);
                    }
                });
        coordAutomation.setEnabled(ConfigCache.coordEnabled);
        lifecycle.registerLifecycleAware(coordAutomation);

        heldAutomation = new HeldItemAutomation(
                new HeldItemAutomation.Provider() {
                    @Override public ItemRule.ItemView currentItem() { return ItemMatchers.currentItemView(); }
                },
                new HeldItemAutomation.Sink() {
                    @Override public void fire(ItemRule rule) { ChatUtil.sendCommand(mc.thePlayer, rule.command); }
                });
        for (String encoded : ConfigCache.heldRules) {
            ItemRule rule = ItemRule.decode(encoded);
            if (rule != null) {
                heldAutomation.addRule(rule);
            } else {
                AspDebugger.log("HELD: dropped malformed rule encoding: " + encoded);
            }
        }
        lifecycle.registerLifecycleAware(heldAutomation);

        guiderFeature = new EventGuider(mc, input);
        lifecycle.registerLifecycleAware(guiderFeature);

        // --- moggers + targets (§10-§12): player lists, announcements,
        //     bounty automation, three-death auto-target ---
        moggerManager = new MoggerManager(Abaser.configDir);
        moggerFeature = new MoggerFeature(moggerManager);
        targetManager = new TargetManager(Abaser.configDir);
        targetFeature = new TargetFeature(targetManager, new TargetFeature.NotificationSink() {
            @Override public void notify(String text) {
                notifications.notify(text);
                ChatUtil.localMessage("\u00a7d[Abaser]\u00a77 " + text);
            }
        });
        lifecycle.registerLifecycleAware(targetFeature);
        input.registerAction("quickTarget", "key.abaser.quicktarget", Keyboard.KEY_NONE, Abaser.NAME);
        input.registerAction("esp", "key.abaser.esp", Keyboard.KEY_NONE, Abaser.NAME);
        input.registerAction("projectile", "key.abaser.projectile", Keyboard.KEY_NONE, Abaser.NAME);
        input.registerAction("bowAim", "key.abaser.bowaim", Keyboard.KEY_NONE, Abaser.NAME);

        hudModules = new ArrayList<HudModule>();
        hudModules.add(new KeystrokesModule());
        hudModules.add(new CpsModule());
        hudModules.add(new FpsModule());
        hudModules.add(new PingModule());
        hudModules.add(new PotionModule());
        hudModules.add(new ArmorModule());
        hudModules.add(new CombatModule());
        hudModules.add(new HealModule());
        hudModules.add(new NotificationsModule());
        notifications = (NotificationsModule) hudModules.get(hudModules.size() - 1);

        OverlayRenderer overlay = new OverlayRenderer(mc, hudModules);
        overlay.addLayer(guiderFeature);
        overlay.addLayer(new OverlayRenderer.Layer() {
            @Override
            public void renderOverlay(Minecraft mc, ScaledResolution res, float partialTicks) {
                regions.renderer().renderOverlay(mc, res, partialTicks);
            }
        });
        overlay.addLayer(new OverlayRenderer.Layer() {
            @Override
            public void renderOverlay(Minecraft mc, ScaledResolution res, float partialTicks) {
                espRenderer.renderOverlay(mc, res, partialTicks);
            }
        });
        overlay.addLayer(new OverlayRenderer.Layer() {
            @Override
            public void renderOverlay(Minecraft mc, ScaledResolution res, float partialTicks) {
                if (ConfigCache.projEnabled) {
                    trajectoryRenderer.renderOverlay(mc, res, partialTicks);
                }
            }
        });
        MinecraftForge.EVENT_BUS.register(overlay);

        updateChecker = new UpdateChecker();
        updateChecker.start();

        // --- tick participants, fixed order ---
        tickHub.register(input::onTick);                 // 1. edge-detect all keys
        tickHub.register(lifecycle::onTick);             // 2. death/respawn/dimension/server detection
        tickHub.register(ClientTickHandler.linkParticipant()); // 3. clicker link + panel queue
        tickHub.register(AimAssist.instance().tickParticipant()); // 4. aim assist + spawn/ally flags
        tickHub.register(bowAimAssist.tickParticipant()); // 4b. bow aim assist (same engine, projectile-aware)
        tickHub.register(combatFeature::onClientTick);   // 5. combat probes + engine + tracker decay
        tickHub.register(healFeature::onClientTick);     // 6. heal threshold + cooldown gate
        tickHub.register(repairFeature::onClientTick);   // 7. R edge -> schedule repair steps
        tickHub.register(macroFeature::onClientTick);    // 8. macro key edges -> engine batches
        tickHub.register(scheduler::onTick);             // 9. run due tasks (client thread)
        tickHub.register(coordAutomation::onTick);       // 10. coordinate edges
        tickHub.register(heldAutomation::onTick);        // 11. main-hand edges
        tickHub.register(guiderFeature::onClientTick);   // 12. waypoint expiry + guider key edge
        tickHub.register(targetFeature::onClientTick);   // 12.5 bounty pump
        tickHub.register(() -> {                         // 12.6 quick target mark
            if (input.consumePress("quickTarget")) {
                targetFeature.quickMark();
            }
        });
        tickHub.register(() -> {                         // 12.7 ESP toggle key
            if (input.consumePress("esp")) {
                ConfigCache.espEnabled = !ConfigCache.espEnabled;
                AspaConfig.setOverride(Abaser.configDir, "esp.enabled",
                        String.valueOf(ConfigCache.espEnabled));
                ChatUtil.localMessage("\u00a7d[Abaser]\u00a77 Player ESP "
                        + (ConfigCache.espEnabled ? "\u00a7aON" : "\u00a7coff"));
            }
        });
        tickHub.register(() -> {                         // 12.7b bow aim toggle key
            if (input.consumePress("bowAim")) {
                AimAssist.cfg.bowEnabled = !AimAssist.cfg.bowEnabled;
                AimAssist.cfg.save();
                ChatUtil.localMessage("\u00a7d[Abaser]\u00a77 Bow aim assist "
                        + (AimAssist.cfg.bowEnabled ? "\u00a7aON" : "\u00a7coff"));
            }
        });
        tickHub.register(() -> {                         // 12.8 projectile toggle key
            if (input.consumePress("projectile")) {
                ConfigCache.projEnabled = !ConfigCache.projEnabled;
                AspaConfig.setOverride(Abaser.configDir, "projectile.enabled",
                        String.valueOf(ConfigCache.projEnabled));
                ChatUtil.localMessage("\u00a7d[Abaser]\u00a77 Trajectory prediction "
                        + (ConfigCache.projEnabled ? "\u00a7aON" : "\u00a7coff"));
            }
        });
        tickHub.register(updateChecker::onTick);         // 13. update notice delivery
        tickHub.register(() -> {                         // 14. panel + HUD editor keys
            if (input.consumePress("panel") && mc.currentScreen == null && mc.thePlayer != null) {
                ClientTickHandler.panelOpenRequested = true;
            }
            if (input.consumePress("hudEdit") && mc.currentScreen == null && mc.thePlayer != null) {
                mc.displayGuiScreen(new HudLayoutScreen(hudModules));
            }
        });
        tickHub.register(() -> {                         // 15. aim toggle key
            if (input.consumePress("aim") && mc.currentScreen == null) {
                AimAssist.toggle();
            }
        });

        // --- event bus: one listener per event, features are routed ---
        MinecraftForge.EVENT_BUS.register(tickHub);
        MinecraftForge.EVENT_BUS.register(eventHub);
        eventHub.attach(combatFeature, lifecycle);
        eventHub.attachGuider(guiderFeature);
        eventHub.attachRegions(regions);
        eventHub.attachPlayerLists(moggerFeature, targetFeature);
        eventHub.attachWorldRenderer(new ForgeEventHub.WorldRenderer() {
            @Override public void renderWorld(float partialTicks) {
                espRenderer.buildFrame(mc, partialTicks, ConfigCache.espDistance);
                espRenderer.renderWorld(mc, partialTicks, ConfigCache.espDistance);
                if (ConfigCache.projEnabled) {
                    projectilePredictor.build(mc, partialTicks);
                    trajectoryRenderer.renderWorld(partialTicks);
                }
            }
        });

        AspDebugger.log("INIT wired: participants=" + tickHub.participantCount() + " features=7 (incl. guider) + hud(6 modules) + updater");
    }

    public AbaserRegions regions() { return regions; }
    public TargetFeature targets() { return targetFeature; }
    public MoggerFeature moggers() { return moggerFeature; }

    public InputManager input() { return input; }
    public TickScheduler scheduler() { return scheduler; }
    public LifecycleManager lifecycle() { return lifecycle; }
    public CombatTracker combatTracker() { return combatTracker; }
    public CombatFeature combat() { return combatFeature; }
    public HealFeature heal() { return healFeature; }
    public RepairFeature repair() { return repairFeature; }
    public MacroFeature macros() { return macroFeature; }
    public EventGuider guider() { return guiderFeature; }
    public List<HudModule> hudModules() { return hudModules; }

    /**
     * The combat spawn gate: the region manager's "spawn" region when one is
     * defined for this server + dimension, else the legacy exact 3D box from
     * config/abaser_aim.json (the migration path and the clicker's box).
     */
    private static boolean insideSpawn(Minecraft mc) {
        if (mc.thePlayer == null) return false;
        Region spawn = instance.regions.manager().spawnRegion(ClientContext.serverAddress(), ClientContext.dimension());
        if (spawn != null) {
            return spawn.contains(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        }
        return AimAssist.cfg.insideSpawn(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
    }

    /** The command tree under /abaser (ASPA-derived groups + Abaser classics). */
    public List<SubCommand> subCommands() {
        List<SubCommand> subs = new ArrayList<SubCommand>();
        subs.add(new MacroCommands(macroFeature));
        subs.add(new CoordCommands(coordAutomation, Abaser.configDir));
        subs.add(new HeldCommands(heldAutomation, Abaser.configDir));
        subs.add(new HudCommands(hudModules));
        subs.add(new GuiderCommands(guiderFeature));
        subs.add(new RegionCommands(regions.manager(), regions.selection(), Abaser.configDir));
        subs.add(new MoggerCommands(moggerFeature));
        subs.add(new TargetCommands(targetFeature));
        return subs;
    }
}
