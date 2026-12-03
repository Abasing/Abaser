package net.zaminmc.abaser.core.sched;

import net.zaminmc.abaser.core.feature.LifecycleAware;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Tick-based delayed task queue, client thread only (plan §3.1/§3.2).
 *
 * Contract:
 *  - a task scheduled this tick with delay 0 runs THIS tick if it was added
 *    before the scheduler's own pass (hub order guarantees that for repair
 *    and macro triggers);
 *  - tasks added while the scheduler is already running are due no earlier
 *    than the next tick (no re-entrancy);
 *  - everything is cancelled on lifecycle resets (§5.1).
 */
public final class TickScheduler implements LifecycleAware {

    private final List<ScheduledTask> tasks = new ArrayList<ScheduledTask>();
    private int tick;
    private boolean running;

    public int currentTick() {
        return tick;
    }

    public void schedule(int delayTicks, Runnable action) {
        schedule(delayTicks, action, null);
    }

    public ScheduledTask schedule(int delayTicks, Runnable action, String tag) {
        if (delayTicks < 0) {
            delayTicks = 0;
        }
        // due = next pass + delay: a 0-delay task added before the scheduler's own
        // pass fires THIS client tick; a d-delay task fires exactly d ticks later.
        ScheduledTask t = new ScheduledTask(tick + 1 + delayTicks, action, tag);
        tasks.add(t);
        return t;
    }

    public void onTick() {
        tick++;
        running = true;
        try {
            // snapshot: tasks scheduled from inside a running task go to the NEXT tick
            ScheduledTask[] snapshot = tasks.toArray(new ScheduledTask[tasks.size()]);
            for (int i = 0; i < snapshot.length; i++) {
                ScheduledTask t = snapshot[i];
                if (t.cancelled) {
                    continue;
                }
                if (t.dueTick <= tick) {
                    t.cancel(); // run at most once
                    t.action.run();
                }
            }
            purgeFinished();
        } finally {
            running = false;
        }
    }

    private void purgeFinished() {
        Iterator<ScheduledTask> it = tasks.iterator();
        while (it.hasNext()) {
            ScheduledTask t = it.next();
            if (t.cancelled) {
                it.remove();
            }
        }
    }

    /** True if any non-cancelled task with this tag is pending. */
    public boolean hasPending(String tag) {
        for (int i = 0; i < tasks.size(); i++) {
            ScheduledTask t = tasks.get(i);
            if (!t.cancelled && tag.equals(t.tag)) {
                return true;
            }
        }
        return false;
    }

    public void cancelByTag(String tag) {
        for (int i = 0; i < tasks.size(); i++) {
            ScheduledTask t = tasks.get(i);
            if (tag.equals(t.tag)) {
                t.cancel();
            }
        }
        purgeFinished();
    }

    public void cancelAll() {
        for (int i = 0; i < tasks.size(); i++) {
            tasks.get(i).cancel();
        }
        tasks.clear();
    }

    public int pendingCount() {
        int n = 0;
        for (int i = 0; i < tasks.size(); i++) {
            if (!tasks.get(i).cancelled) {
                n++;
            }
        }
        return n;
    }

    // ---------------- lifecycle (§5.1: queued macros/repair cancelled on every row)

    @Override
    public void onDeath() {
        cancelAll();
    }

    @Override
    public void onRespawn() {
        cancelAll();
    }

    @Override
    public void onWorldUnload() {
        cancelAll();
    }

    @Override
    public void onDimensionChange() {
        cancelAll();
    }

    @Override
    public void onServerChange() {
        cancelAll();
    }
}
