package net.zaminmc.abaser.features.combat;

import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.feature.LifecycleAware;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Combat feature (plan §4.1) — the engine adapter. Owns:
 *  - the tracker (public combat state, §4.1.11)
 *  - the detection engine (correlation/dedup/confidence, §4.1.8/9)
 *  - the projectile tracker (single-pass scan, §4.1.3/4)
 *  - target/damage classifiers (§4.1.6/7)
 *  - the chat parser + calibration observer (§4.1.10/12)
 *
 * Everything the engine needs from Minecraft is probed here once per tick;
 * the engine itself is pure and unit-tested.
 */
public final class CombatFeature implements LifecycleAware {

    /**
     * Spawn exclusion: inside the configured spawn region (or the legacy
     * spawn box while no region is defined) no combat evidence is accepted
     * and none is refreshed — outgoing or incoming.
     */
    public interface SpawnGate {
        boolean isInsideSpawn();
    }


    private final Minecraft mc;
    private final CombatTracker tracker;
    private final CombatDetectionEngine engine;
    private final ProjectileTracker projectiles = new ProjectileTracker();
    private final TargetClassifier targets;
    private final DamageClassifier damage = new DamageClassifier();
    private final ChatCombatParser chatParser;
    private final CalibrationObserver calibration;

    // per-tick probes
    private float lastHealth = -1.0f;
    private final Map<Integer, Integer> lastHurtTimeByTarget = new HashMap<Integer, Integer>();
    private int lastDamageHandledTick = -1;
    private final SpawnGate spawnGate;
    /** Ticks until which unconfirmed-but-recent evidence stays visible (HUD). */
    private int pendingUntilTick;
    private int pendingConfidenceRank;

    public CombatFeature(Minecraft mc, CombatTracker tracker, File configDir, SpawnGate spawnGate) {
        this.mc = mc;
        this.tracker = tracker;
        this.spawnGate = spawnGate == null ? new SpawnGate() {
            @Override public boolean isInsideSpawn() { return false; }
        } : spawnGate;
        this.targets = new TargetClassifier(mc);
        this.chatParser = new ChatCombatParser();
        this.calibration = new CalibrationObserver(configDir);
        this.engine = new CombatDetectionEngine(
                CombatDetectionEngine.parseMode(ConfigCache.combatMode),
                ConfigCache.combatCorrelationTicks,
                new CombatDetectionEngine.Output() {
                    @Override
                    public void onCombatEstimateAccepted(Confidence confidence, String reason) {
                        tracker.refresh(); // one refresh per accepted record (§4.1.8)
                        AspDebugger.log("COMBAT ESTIMATE ACCEPTED: " + confidence + " — " + reason);
                    }

                    @Override
                    public void onCombatCleared(String reason) {
                        tracker.clear();
                        AspDebugger.log("COMBAT CLEARED: " + reason);
                    }

                    @Override
                    public void onCombatPending(String reason) {
                        pendingUntilTick = engine.tick() + ConfigCache.combatCorrelationTicks;
                        AspDebugger.log("COMBAT PENDING: " + reason);
                    }
                },
                new java.util.function.BooleanSupplier() {
                    @Override
                    public boolean getAsBoolean() {
                        return tracker.isInCombat();
                    }
                });
    }

    public CombatTracker tracker() {
        return tracker;
    }

    // ------------------------------------------------------------------ Forge events (routed by the hub)

    /** AttackEntityEvent: an ATTEMPT (air swings included) — §4.1.2 step 1. */
    public void onAttackEntity(EntityPlayer attacker, Entity target) {
        if (attacker == null || mc.thePlayer == null || attacker.getEntityId() != mc.thePlayer.getEntityId()) {
            return;
        }
        TargetClassifier.Kind kind = targets.classify(target);
        if (!TargetClassifier.isCombatRelevant(kind)) {
            // attacks on non-players are recorded for debug only, never combat (§4.1.2)
            AspDebugger.log("COMBAT SIGNAL: melee attempt on non-player (" + kind + ") ignored");
            return;
        }
        if (spawnGate.isInsideSpawn()) {
            AspDebugger.log("COMBAT IGNORED: melee attempt inside spawn");
            return;
        }
        engine.onSignal(CombatSignal.meleeAttempt(engine.tick(), target.getEntityId(),
                target.getName() == null ? "?" : target.getName()));
    }

    /** LivingHurtEvent: outgoing confirmation tier + incoming classification (§4.1.2/7). */
    public void onLivingHurt(EntityLivingBase entity, DamageSource source) {
        if (mc.thePlayer == null) {
            return;
        }
        int selfId = mc.thePlayer.getEntityId();
        if (entity == null) {
            return;
        }
        if (entity.getEntityId() == selfId) {
            handleIncomingSelf(source);
        } else if (entity instanceof EntityPlayer) {
            // outgoing: only counts when the attacker is the local player (HIGH tier, R1)
            Entity attacker = source == null ? null : source.getEntity();
            if (attacker != null && attacker.getEntityId() == selfId && !spawnGate.isInsideSpawn()) {
                engine.onSignal(CombatSignal.outgoingDamageConfirmed(engine.tick(), entity.getEntityId(),
                        "LivingHurt attacker=self target=" + entity.getName()));
            }
        }
    }

    private void handleIncomingSelf(DamageSource source) {
        lastDamageHandledTick = engine.tick();
        DamageClassifier.Verdict verdict = damage.classifySelfSource(source);
        switch (verdict) {
            case PVP_DIRECT:
                if (spawnGate.isInsideSpawn()) {
                    AspDebugger.log("COMBAT IGNORED: incoming pvp inside spawn");
                    return;
                }
                engine.onSignal(CombatSignal.incomingPvpDamage(engine.tick(), Confidence.HIGH,
                        "direct player attack (" + (source.getEntity() == null ? "?" : source.getEntity().getName()) + ")"));
                return;
            case PVP_PROJECTILE:
                if (spawnGate.isInsideSpawn()) {
                    AspDebugger.log("COMBAT IGNORED: incoming projectile inside spawn");
                    return;
                }
                engine.onSignal(CombatSignal.incomingPvpDamage(engine.tick(), Confidence.HIGH,
                        "player-owned projectile"));
                return;
            case ENVIRONMENT:
                engine.onSignal(CombatSignal.incomingGenericDamage(engine.tick(), "environment (" + safeType(source) + ")"));
                return;
            case MOB:
                engine.onSignal(CombatSignal.incomingGenericDamage(engine.tick(), "mob attacker"));
                return;
            default:
                boolean corroborated = engine.recentCombatActivity(ConfigCache.combatCorrelationTicks)
                        || projectiles.isHostileNearby();
                if (DamageClassifier.ambiguousResolvesToPvp(corroborated, projectiles.isHostileNearby())) {
                    engine.onSignal(CombatSignal.incomingPvpDamage(engine.tick(), Confidence.MEDIUM,
                            "ambiguous source + corroboration"));
                } else {
                    engine.onSignal(CombatSignal.incomingGenericDamage(engine.tick(), "ambiguous, uncorroborated"));
                }
        }
    }

    private static String safeType(DamageSource source) {
        return source == null || source.damageType == null ? "?" : source.damageType;
    }

    /** ClientChatReceivedEvent (normalized end/death/start patterns, §4.1.10). */
    public void onChat(String rawLine) {
        if (AspDebugger.isEnabled()) {
            AspDebugger.log("CHAT RAW: " + net.zaminmc.abaser.util.TextCleaner.normalize(rawLine));
        }
        ChatCombatParser.Result result = chatParser.parse(rawLine);
        switch (result) {
            case COMBAT_START:
                calibration.onServerCombatStart(engine.tick());
                engine.onSignal(new CombatSignal(CombatSignal.Type.SERVER_COMBAT_START, engine.tick(),
                        Confidence.HIGH, 0, 0, "chat pattern"));
                return;
            case COMBAT_END:
                calibration.onServerCombatEnd(engine.tick());
                engine.onSignal(new CombatSignal(CombatSignal.Type.SERVER_COMBAT_END, engine.tick(),
                        Confidence.HIGH, 0, 0, "chat pattern"));
                return;
            case DEATH:
                engine.onSignal(new CombatSignal(CombatSignal.Type.SERVER_DEATH, engine.tick(),
                        Confidence.HIGH, 0, 0, "chat pattern"));
                return;
            default:
                // none
        }
    }

    // ------------------------------------------------------------------ tick

    public void onClientTick() {
        tracker.tick();
        engine.onTick();
        EntityPlayerSP player = mc.thePlayer;
        WorldClient world = mc.theWorld;
        if (player == null || world == null) {
            return;
        }

        // single shared pass: projectile launches/impacts (§5.4) — hits inside
        // spawn are never evidence, and stale observations from before a
        // spawn entry carry no tick refresh
        List<ProjectileTracker.Observation> observations = projectiles.scan(world, mc, engine.tick());
        for (int i = 0; i < observations.size(); i++) {
            ProjectileTracker.Observation o = observations.get(i);
            switch (o.kind) {
                case LAUNCH:
                    engine.onSignal(CombatSignal.projectileLaunch(engine.tick(), o.track.entityId,
                            o.track.type + " owned launch"));
                    break;
                case ENTITY_HIT:
                    if (!spawnGate.isInsideSpawn()) {
                        engine.onSignal(CombatSignal.projectileHitPlayerCandidate(engine.tick(),
                                o.track.impactTargetId, o.track.entityId, o.track.impactConfidence,
                                o.track.type + " " + o.track.impactNote));
                    }
                    break;
                case BLOCK_HIT:
                    engine.onSignal(CombatSignal.projectileImpactCandidate(engine.tick(), o.track.entityId,
                            o.track.type + " block hit — miss"));
                    break;
                default:
                    AspDebugger.log("PROJECTILE: " + o.kind + " " + o.track.type + " id=" + o.track.entityId);
            }
        }

        // hurt-state polling for open melee windows (§4.1.2 step 2)
        int[] openTargets = engine.openAttemptTargets();
        for (int i = 0; i < openTargets.length; i++) {
            int id = openTargets[i];
            Entity e = world.getEntityByID(id);
            if (!(e instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) e;
            Integer last = lastHurtTimeByTarget.get(id);
            int prev = last == null ? 0 : last;
            lastHurtTimeByTarget.put(id, living.hurtTime);
            if (living.hurtTime > 0 && prev == 0) {
                engine.onSignal(CombatSignal.targetStateChange(engine.tick(), id,
                        living.getName() + " hurtTime 0->" + living.hurtTime));
            }
        }
        if (lastHurtTimeByTarget.size() > 16) {
            lastHurtTimeByTarget.clear(); // bounded (§5.4); refilled on demand
        }

        // health-delta poll (reliable on any server — §4.1.7 fallback path)
        float health = player.getHealth();
        if (lastHealth >= 0.0f && health < lastHealth - 0.01f && engine.tick() != lastDamageHandledTick) {
            // no LivingHurtEvent this tick: attribute via corroboration only
            boolean corroborated = engine.recentCombatActivity(ConfigCache.combatCorrelationTicks)
                    || projectiles.isHostileNearby();
            if (corroborated) {
                engine.onSignal(CombatSignal.incomingPvpDamage(engine.tick(), Confidence.MEDIUM,
                        String.format("health %.1f->%.1f + corroboration", lastHealth, health)));
            } else {
                engine.onSignal(CombatSignal.incomingGenericDamage(engine.tick(),
                        String.format("health %.1f->%.1f unattributed (fall/env likely)", lastHealth, health)));
            }
        }
        lastHealth = health;
    }

    public boolean isInCombat() {
        return tracker.isInCombat();
    }

    /**
     * True while player-directed evidence is recent enough to be plausible
     * but was not confirmed: the HUD's "evidence uncertain" state.
     */
    public boolean isEvidenceUncertain() {
        return !tracker.isInCombat() && engine.tick() < pendingUntilTick;
    }

    // ------------------------------------------------------------------ lifecycle (§5.1: clear on every row)

    private void resetAll() {
        tracker.clear();
        engine.reset();
        lastHurtTimeByTarget.clear();
        lastHealth = -1.0f;
        pendingUntilTick = 0;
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
