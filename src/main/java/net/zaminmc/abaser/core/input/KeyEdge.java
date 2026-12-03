package net.zaminmc.abaser.core.input;

/**
 * Per-tick key transition (plan §3.1 input).
 */
public enum KeyEdge {
    /** Key was up last tick and is up now. */
    NONE,
    /** Press edge: up last tick, down now. */
    DOWN,
    /** Still held (down last tick, down now). */
    HOLD,
    /** Release edge: down last tick, up now. */
    UP
}
