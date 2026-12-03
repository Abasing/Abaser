package net.zaminmc.abaser.features.combat;

import java.util.ArrayList;
import java.util.List;

/**
 * One merged evidence record (plan §4.1.8): the signals that belong to one
 * probable hit, the verdict, and an explainable reason. Kept for debug
 * logging only — never retained after its window closes.
 */
public final class CombatEvidence {

    public enum Verdict { ACCEPTED, REJECTED }

    public final String key;
    public final int targetId;
    public final Integer projectileId;
    public final int openedAt;
    public final int closedAt;
    public final List<CombatSignal> signals;
    public final Verdict verdict;
    public final Confidence confidence;
    public final String reason;

    public CombatEvidence(String key, int targetId, Integer projectileId,
                           int openedAt, int closedAt, List<CombatSignal> signals,
                           Verdict verdict, Confidence confidence, String reason) {
        this.key = key;
        this.targetId = targetId;
        this.projectileId = projectileId;
        this.openedAt = openedAt;
        this.closedAt = closedAt;
        this.signals = new ArrayList<CombatSignal>(signals);
        this.verdict = verdict;
        this.confidence = confidence;
        this.reason = reason;
    }

    @Override
    public String toString() {
        return "evidence[" + key + " " + openedAt + ".." + closedAt + " " + verdict + " " + confidence + " " + reason + "]";
    }
}
