package net.zaminmc.abaser.features.heal;

import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.feature.LifecycleAware;
import net.zaminmc.abaser.core.input.InputManager;
import net.zaminmc.abaser.util.ChatUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

/**
 * Heal Charge feature (plan §4.2, fixes A7).
 *
 * - F (real rebindable keybind, edge-detected): manual trigger, ALWAYS allowed
 *   when the cooldown is ready — the v1 "only when hurt" restriction was a
 *   bug, not intent. At full health it is a no-op that does not consume the
 *   cooldown.
 * - Auto: once per tick, health <= threshold (in hearts, single representation)
 *   and cooldown ready -> trigger once. No repeated calls while still low:
 *   the cooldown gate makes this structural.
 * - 60 s cooldown default = the usual server limit (1200 ticks).
 */
public final class HealFeature implements LifecycleAware {

    private static final int AUTO_FLASH_TICKS = 20;

    private final Minecraft mc;
    private final InputManager input;
    private final HealCooldown cooldown = new HealCooldown();
    private int autoFlash;

    public HealFeature(Minecraft mc, InputManager input) {
        this.mc = mc;
        this.input = input;
    }

    // ------------------------------------------------------------------ pure decisions (unit-tested)

    /** Threshold in HP = hearts * 2 (one heart = 2 HP; plan §4.2). */
    public static float thresholdHp(double hearts) {
        return (float) (hearts * 2.0);
    }

    /** Auto trigger decision (§4.2). */
    public static boolean shouldAutoTrigger(float health, float maxHealth, double thresholdHearts, boolean autoEnabled, boolean cooldownReady) {
        return autoEnabled && cooldownReady && health > 0.0f && health <= thresholdHp(thresholdHearts) && health < maxHealth;
    }

    /** At full health a trigger is a no-op that does not consume the cooldown. */
    public static boolean isNoOp(float health, float maxHealth) {
        return health >= maxHealth || health <= 0.0f;
    }

    // ------------------------------------------------------------------ tick

    public void onClientTick() {
        EntityPlayerSP player = mc.thePlayer;
        if (player == null || mc.theWorld == null) {
            return;
        }
        cooldown.tick();
        if (autoFlash > 0) {
            autoFlash--;
        }

        // manual F
        if (input.consumePress("heal")) {
            if (!cooldown.ready()) {
                AspDebugger.log("HEAL SKIP: manual press while cooldown=" + cooldown.remaining());
            } else if (isNoOp(player.getHealth(), player.getMaxHealth())) {
                AspDebugger.log("HEAL NO-OP: full health, cooldown not consumed");
            } else {
                trigger(player, "manual");
            }
        }

        // auto
        if (shouldAutoTrigger(player.getHealth(), player.getMaxHealth(),
                ConfigCache.healAutoThresholdHearts, ConfigCache.healAutoEnabled, cooldown.ready())) {
            trigger(player, "auto");
            autoFlash = AUTO_FLASH_TICKS;
        }
    }

    private void trigger(EntityPlayerSP player, String source) {
        ChatUtil.sendCommand(player, "/heal");
        cooldown.start(ConfigCache.healCooldownTicks);
        AspDebugger.log(String.format("HEAL TRIGGER: source=%s health=%.1f threshold=%.1f hearts", source, player.getHealth(), ConfigCache.healAutoThresholdHearts));
    }

    // ------------------------------------------------------------------ action bar view

    public boolean cooldownReady() {
        return cooldown.ready();
    }

    public int cooldownRemaining() {
        return cooldown.remaining();
    }

    public boolean isAutoFlashing() {
        return autoFlash > 0;
    }

    // ------------------------------------------------------------------ lifecycle (§5.1)

    @Override
    public void onDeath() {
        hardReset();
    }

    @Override
    public void onRespawn() {
        hardReset();
    }

    @Override
    public void onWorldUnload() {
        // deferred: a dimension swap keeps the cooldown; the disambiguating event
        // arrives with the next world (LifecycleManager classification)
        pendingReset = true;
    }

    @Override
    public void onDimensionChange() {
        pendingReset = false; // same-server swap: heal cooldown and flash survive
    }

    @Override
    public void onServerChange() {
        hardReset();
    }

    private boolean pendingReset;

    private void hardReset() {
        pendingReset = false;
        cooldown.reset();
        autoFlash = 0;
    }
}
