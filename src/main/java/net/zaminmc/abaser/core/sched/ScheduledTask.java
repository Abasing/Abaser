package net.zaminmc.abaser.core.sched;

/**
 * One scheduled client-thread action (plan §3.1).
 */
public final class ScheduledTask {

    public final int dueTick;
    public final Runnable action;
    public final String tag; // owner tag, e.g. "repair" / "macro"; used for cancelByTag
    boolean cancelled;

    public ScheduledTask(int dueTick, Runnable action, String tag) {
        this.dueTick = dueTick;
        this.action = action;
        this.tag = tag;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void cancel() {
        cancelled = true;
    }
}
