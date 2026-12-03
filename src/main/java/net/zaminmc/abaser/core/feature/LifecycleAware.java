package net.zaminmc.abaser.core.feature;

/**
 * Lifecycle notifications for every stateful component (plan §5.1).
 *
 * Semantics per the §5.1 table:
 *  - onDeath          : local player died
 *  - onRespawn        : respawned after death
 *  - onWorldUnload    : the client world is being left (covers disconnects,
 *                       dimension swaps and death world-reloads; the follow-up
 *                       event disambiguates them)
 *  - onDimensionChange: same-server portal-like swap
 *  - onServerChange   : joined a different server/world after a disconnect
 *
 * Persistent state (config, macros.json) is NEVER reset by these events.
 */
public interface LifecycleAware {

    void onDeath();

    void onRespawn();

    void onWorldUnload();

    void onDimensionChange();

    void onServerChange();
}
