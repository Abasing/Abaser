package net.zaminmc.abaser.features.combat;

import net.zaminmc.abaser.core.debug.AspDebugger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Combat detection engine core (plan §4.1) — pure logic, no Minecraft
 * classes: signals in, accepted/cleared estimates out.
 *
 * Pipeline: signal -> window (correlation) -> evidence -> confidence ->
 * mode policy -> accept/reject -> one tracker refresh per record.
 *
 * Window rules (§4.1.8):
 *  - a window opens on the first signal for a key ("melee:<target>" /
 *    "projhit:<target>") and closes correlationTicks later (no extension);
 *  - signals for the same key inside the window MERGE into one record;
 *  - every merge re-evaluates the record: if the confidence meets the mode's
 *    bar, the estimate is accepted exactly once for this record;
 *  - a new record for the same target forms only after the window closed;
 *  - signals older than the correlation window are dropped as STALE.
 *
 * Mode policy (§4.1.9):
 *  - HIGH enters/refreshes in every mode;
 *  - MEDIUM enters in balanced/aggressive; in strict it only refreshes an
 *    already-active combat;
 *  - LOW (unconfirmed melee attempts) enters only in aggressive.
 */
public final class CombatDetectionEngine {

    public enum Mode { STRICT, BALANCED, AGGRESSIVE }

    /** Engine output: accepted combat estimates and authoritative clears. */
    public interface Output {
        void onCombatEstimateAccepted(Confidence confidence, String reason);

        void onCombatCleared(String reason);

        /** Player-directed activity is building up but not confirmed yet. */
        default void onCombatPending(String reason) {
        }
    }

    private static final class Window {
        final String key;
        final int targetId;
        final Integer projectileId;
        final int openedAt;
        final int closesAt;
        final List<CombatSignal> signals = new ArrayList<CombatSignal>();
        boolean accepted;
        boolean closed;

        Window(String key, int targetId, Integer projectileId, int openedAt, int closesAt) {
            this.key = key;
            this.targetId = targetId;
            this.projectileId = projectileId;
            this.openedAt = openedAt;
            this.closesAt = closesAt;
        }
    }

    private final Mode mode;
    private final int correlationTicks;
    private final Output output;
    private final java.util.function.BooleanSupplier inCombat;

    private final Map<String, Window> windows = new HashMap<String, Window>();
    private int now;
    private int lastActivityTick = -1;

    public CombatDetectionEngine(Mode mode, int correlationTicks, Output output,
                                 java.util.function.BooleanSupplier inCombat) {
        this.mode = mode;
        this.correlationTicks = Math.max(1, correlationTicks);
        this.output = output;
        this.inCombat = inCombat;
    }

    public int tick() {
        return now;
    }

    public Mode mode() {
        return mode;
    }

    public static Mode parseMode(String value) {
        if (value == null) {
            return Mode.BALANCED;
        }
        String v = value.trim().toLowerCase();
        if ("strict".equals(v)) {
            return Mode.STRICT;
        }
        if ("aggressive".equals(v)) {
            return Mode.AGGRESSIVE;
        }
        return Mode.BALANCED;
    }

    // ------------------------------------------------------------------ tick

    public void onTick() {
        now++;
        // close windows whose time is up
        List<Window> toClose = null;
        for (Window w : windows.values()) {
            if (!w.closed && now > w.closesAt) {
                w.closed = true;
                if (toClose == null) {
                    toClose = new ArrayList<Window>();
                }
                toClose.add(w);
            }
        }
        if (toClose != null) {
            for (Window w : toClose) {
                finish(w);
                windows.remove(w.key);
            }
        }
    }

    // ------------------------------------------------------------------ signals

    public void onSignal(CombatSignal signal) {
        if (signal == null) {
            return;
        }
        // stale drop (§4.1.8)
        if (signal.tick < now - correlationTicks) {
            AspDebugger.log("COMBAT IGNORED: STALE " + signal);
            return;
        }
        if (signal.tick > now) {
            now = signal.tick; // adapter clock ahead: follow it
        }

        switch (signal.type) {
            case SERVER_COMBAT_START:
                lastActivityTick = now;
                output.onCombatEstimateAccepted(Confidence.HIGH, "server combat-start (" + signal.note + ")");
                return;
            case SERVER_COMBAT_END:
                output.onCombatCleared("server combat-end (" + signal.note + ")");
                return;
            case SERVER_DEATH:
                output.onCombatCleared("death (" + signal.note + ")");
                return;
            case LIFECYCLE_RESET:
                windows.clear();
                output.onCombatCleared("lifecycle reset");
                return;
            case INCOMING_PVP_DAMAGE:
                lastActivityTick = now;
                if (signal.suggested.atLeast(Confidence.HIGH) || canEnter(signal.suggested)) {
                    output.onCombatEstimateAccepted(signal.suggested, "incoming pvp damage (" + signal.note + ")");
                    AspDebugger.log("COMBAT ACCEPTED: INCOMING_PVP " + signal.suggested + " " + signal.note);
                } else {
                    AspDebugger.log("COMBAT IGNORED: INCOMING_PVP " + signal.suggested + " " + signal.note);
                }
                return;
            case INCOMING_GENERIC_DAMAGE:
                AspDebugger.log("COMBAT IGNORED: " + signal.type + " " + signal.note);
                return;
            case PROJECTILE_LAUNCH:
            case PROJECTILE_IMPACT_CANDIDATE:
                // launches and block impacts are never combat by themselves (§4.1.3/§4.1.4)
                AspDebugger.log("COMBAT SIGNAL: " + signal);
                return;
            default:
                break;
        }

        // windowed types: resolve by TARGET first (an open record for that target
        // exists in only one window at a time — §4.1.4: hurt correlation upgrades
        // a projectile-hit record, §4.1.2: state change confirms a melee record)
        String defaultKind;
        if (signal.type == CombatSignal.Type.MELEE_ATTEMPT || signal.type == CombatSignal.Type.MELEE_TARGET_STATE_CHANGE
                || signal.type == CombatSignal.Type.OUTGOING_DAMAGE_CONFIRMED) {
            defaultKind = "melee:";
        } else if (signal.type == CombatSignal.Type.PROJECTILE_HIT_PLAYER_CANDIDATE) {
            defaultKind = "projhit:";
        } else {
            AspDebugger.log("COMBAT SIGNAL: " + signal);
            return;
        }

        Window w = findOpenByTarget(signal.targetId);
        if (w == null || w.closed) {
            if (w != null) {
                windows.remove(w.key);
            }
            w = new Window(defaultKind + signal.targetId, signal.targetId, signal.projectileId, now, now + correlationTicks);
            windows.put(w.key, w);
        }
        w.signals.add(signal);
        lastActivityTick = now;

        // re-evaluate on every merge (§4.1.8: one refresh per record, upgrades fire early)
        evaluate(w);
    }

    /** The open (non-closed) window for this target, whatever its kind. */
    private Window findOpenByTarget(int targetId) {
        for (Window w : windows.values()) {
            if (w.targetId == targetId && !w.closed) {
                return w;
            }
        }
        return null;
    }

    private void evaluate(Window w) {
        Confidence best = recordConfidence(w);
        String reason = explain(w, best);
        if (!w.accepted && canEnter(best)) {
            w.accepted = true;
            output.onCombatEstimateAccepted(best, reason);
            AspDebugger.log("COMBAT ACCEPTED: " + reason + " signals=" + w.signals.size());
        } else if (w.accepted) {
            AspDebugger.log("COMBAT SIGNAL: merged into accepted record " + w.key + " (already refreshed)");
        } else {
            output.onCombatPending(explain(w, best));
            AspDebugger.log("COMBAT SIGNAL: " + w.key + " pending, confidence=" + best);
        }
    }

    private void finish(Window w) {
        if (!w.accepted) {
            Confidence best = recordConfidence(w);
            String reason = explain(w, best);
            AspDebugger.log("COMBAT IGNORED: " + reason + " (window closed, " + w.signals.size() + " signals)");
        }
    }

    /** Record confidence from its signals (§4.1.2 tiers + §4.1.4 upgrade). */
    private Confidence recordConfidence(Window w) {
        boolean hasOutgoingConfirmed = false;
        boolean hasTargetStateChange = false;
        boolean hasProjectileCandidate = false;
        Confidence candidateSuggested = Confidence.LOW;
        for (CombatSignal s : w.signals) {
            switch (s.type) {
                case OUTGOING_DAMAGE_CONFIRMED:
                    hasOutgoingConfirmed = true;
                    break;
                case MELEE_TARGET_STATE_CHANGE:
                    hasTargetStateChange = true;
                    break;
                case PROJECTILE_HIT_PLAYER_CANDIDATE:
                    hasProjectileCandidate = true;
                    if (s.suggested.rank() > candidateSuggested.rank()) {
                        candidateSuggested = s.suggested;
                    }
                    break;
                default:
                    break;
            }
        }
        if (hasOutgoingConfirmed) {
            return Confidence.HIGH;
        }
        if (hasProjectileCandidate && hasTargetStateChange) {
            return Confidence.HIGH; // §4.1.4: proximity hit + hurt animation
        }
        if (hasProjectileCandidate) {
            return candidateSuggested; // arrow proximity=MEDIUM; snowball/egg=MEDIUM; correlated=HIGH
        }
        if (hasTargetStateChange) {
            return Confidence.MEDIUM;
        }
        return Confidence.LOW; // attempts only
    }

    private String explain(Window w, Confidence c) {
        String kind = w.key.startsWith("melee:") ? "MELEE" : "PROJECTILE";
        return kind + " target=" + w.targetId + " confidence=" + c + " mode=" + mode;
    }

    private boolean canEnter(Confidence c) {
        switch (c) {
            case HIGH:
                return true;
            case MEDIUM:
                return mode == Mode.BALANCED || mode == Mode.AGGRESSIVE
                        || (mode == Mode.STRICT && inCombat.getAsBoolean());
            default:
                return mode == Mode.AGGRESSIVE;
        }
    }

    // ------------------------------------------------------------------ queries for adapters

    /** Targets with an open (unaccepted) melee window — the hurt-state poller
     *  watches exactly these (§4.1.2 step 2). */
    public int[] openAttemptTargets() {
        List<Integer> out = new ArrayList<Integer>();
        for (Window w : windows.values()) {
            if (w.key.startsWith("melee:") && !w.closed && !w.accepted) {
                out.add(w.targetId);
            }
        }
        int[] ids = new int[out.size()];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = out.get(i);
        }
        return ids;
    }

    /** Recent player-directed activity (attempts or accepted evidence) within
     *  the window — used to corroborate unattributed incoming damage (§4.1.7). */
    public boolean recentCombatActivity(int withinTicks) {
        return lastActivityTick >= 0 && now - lastActivityTick <= withinTicks;
    }

    /** Lifecycle: drop everything (§5.1 combat evidence clear). */
    public void reset() {
        windows.clear();
        lastActivityTick = -1;
    }
}
