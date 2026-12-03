package net.zaminmc.abaser.features.combat;

/**
 * One combat signal (plan §4.1.1) — typed, ticked, with a confidence
 * suggestion and a small payload. Signals are created by the adapters
 * (event hub, projectile tracker, damage classifier, chat parser) and
 * consumed by {@link CombatDetectionEngine}.
 */
public final class CombatSignal {

    /** Signal vocabulary (plan §4.1.1). */
    public enum Type {
        MELEE_ATTEMPT,
        MELEE_TARGET_STATE_CHANGE,
        OUTGOING_DAMAGE_CONFIRMED,
        PROJECTILE_LAUNCH,
        PROJECTILE_IMPACT_CANDIDATE,
        PROJECTILE_HIT_PLAYER_CANDIDATE,
        INCOMING_PVP_DAMAGE,
        INCOMING_GENERIC_DAMAGE,
        SERVER_COMBAT_START,
        SERVER_COMBAT_END,
        SERVER_DEATH,
        LIFECYCLE_RESET
    }

    public final Type type;
    public final int tick;
    /** Suggested confidence carried by the adapter (0 = none). */
    public final Confidence suggested;
    /** Target entity id (player) or 0. */
    public final int targetId;
    /** Projectile entity id or 0. */
    public final int projectileId;
    /** Short human explanation for the debug log. */
    public final String note;

    public CombatSignal(Type type, int tick, Confidence suggested, int targetId, int projectileId, String note) {
        this.type = type;
        this.tick = tick;
        this.suggested = suggested == null ? Confidence.LOW : suggested;
        this.targetId = targetId;
        this.projectileId = projectileId;
        this.note = note == null ? "" : note;
    }

    public static CombatSignal meleeAttempt(int tick, int targetId, String note) {
        return new CombatSignal(Type.MELEE_ATTEMPT, tick, Confidence.LOW, targetId, 0, note);
    }

    public static CombatSignal targetStateChange(int tick, int targetId, String note) {
        return new CombatSignal(Type.MELEE_TARGET_STATE_CHANGE, tick, Confidence.MEDIUM, targetId, 0, note);
    }

    public static CombatSignal outgoingDamageConfirmed(int tick, int targetId, String note) {
        return new CombatSignal(Type.OUTGOING_DAMAGE_CONFIRMED, tick, Confidence.HIGH, targetId, 0, note);
    }

    public static CombatSignal projectileLaunch(int tick, int projectileId, String note) {
        return new CombatSignal(Type.PROJECTILE_LAUNCH, tick, Confidence.LOW, 0, projectileId, note);
    }

    public static CombatSignal projectileImpactCandidate(int tick, int projectileId, String note) {
        return new CombatSignal(Type.PROJECTILE_IMPACT_CANDIDATE, tick, Confidence.LOW, 0, projectileId, note);
    }

    public static CombatSignal projectileHitPlayerCandidate(int tick, int targetId, int projectileId, Confidence suggested, String note) {
        return new CombatSignal(Type.PROJECTILE_HIT_PLAYER_CANDIDATE, tick, suggested, targetId, projectileId, note);
    }

    public static CombatSignal incomingPvpDamage(int tick, Confidence suggested, String note) {
        return new CombatSignal(Type.INCOMING_PVP_DAMAGE, tick, suggested, 0, 0, note);
    }

    public static CombatSignal incomingGenericDamage(int tick, String note) {
        return new CombatSignal(Type.INCOMING_GENERIC_DAMAGE, tick, Confidence.LOW, 0, 0, note);
    }

    @Override
    public String toString() {
        return type + "(t=" + tick + " target=" + targetId + " proj=" + projectileId + " s=" + suggested + ")";
    }
}
