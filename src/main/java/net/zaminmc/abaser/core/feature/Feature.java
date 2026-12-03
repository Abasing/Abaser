package net.zaminmc.abaser.core.feature;

/**
 * Base contract for ASPA features (plan §3.1).
 */
public interface Feature extends LifecycleAware {

    /** Stable feature id, e.g. "combat". */
    String id();

    /** Whether this feature currently participates in the tick loop. */
    boolean isEnabled();

    /** Per-tick call, routed by the tick hub in fixed order. */
    void onClientTick();
}
