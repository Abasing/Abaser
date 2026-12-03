package net.zaminmc.abaser.core.sched;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8: repair/macro sequencing via the scheduler harness — delays honored
 * exactly, one-shot tasks, cancel semantics, same-tick zero-delay execution.
 */
public class TickSchedulerTest {

    @Test
    public void zeroDelayTaskRunsSameTickWhenScheduledBeforeThePass() {
        TickScheduler scheduler = new TickScheduler();
        final List<String> log = new ArrayList<String>();
        scheduler.schedule(0, new Runnable() {
            public void run() {
                log.add("t0");
            }
        });
        scheduler.onTick(); // pass runs the task scheduled before it
        assertEquals(1, log.size());
        assertEquals("t0", log.get(0));
    }

    @Test
    public void delaysHonoredExactly() {
        TickScheduler scheduler = new TickScheduler();
        final List<Integer> firedAt = new ArrayList<Integer>();
        for (final int d : new int[]{0, 4, 4, 8}) {
            scheduler.schedule(d, new Runnable() {
                public void run() {
                    firedAt.add(d);
                }
            });
        }
        // registration happens before any pass; due = next pass + delay:
        // pass1 -> delay0 fires; pass5 -> delay4 fires (both); pass9 -> delay8 fires
        scheduler.onTick(); // pass 1: due(1)<=1 fires delay0
        assertEquals(1, firedAt.size());
        assertEquals(0, (int) firedAt.get(0));
        scheduler.onTick(); // 2
        scheduler.onTick(); // 3
        scheduler.onTick(); // 4
        assertEquals(1, firedAt.size());
        scheduler.onTick(); // 5: due(5)<=5 fires both delay-4 tasks
        assertEquals(3, firedAt.size());
        assertEquals(4, (int) firedAt.get(1));
        assertEquals(4, (int) firedAt.get(2));
        scheduler.onTick(); // 6
        scheduler.onTick(); // 7
        scheduler.onTick(); // 8
        assertEquals(3, firedAt.size());
        scheduler.onTick(); // 9: due(9)<=9 fires delay8
        assertEquals(4, firedAt.size());
        assertEquals(8, (int) firedAt.get(3));
    }

    @Test
    public void tasksRunAtMostOnce() {
        TickScheduler scheduler = new TickScheduler();
        final int[] count = {0};
        scheduler.schedule(0, new Runnable() {
            public void run() {
                count[0]++;
            }
        });
        scheduler.onTick();
        scheduler.onTick();
        scheduler.onTick();
        assertEquals(1, count[0]);
    }

    @Test
    public void cancelAllClearsPending() {
        TickScheduler scheduler = new TickScheduler();
        final int[] count = {0};
        scheduler.schedule(3, new Runnable() {
            public void run() {
                count[0]++;
            }
        }, "repair");
        assertTrue(scheduler.hasPending("repair"));
        scheduler.onDeath(); // lifecycle reset cancels queued tasks (§5.1)
        scheduler.onTick();
        scheduler.onTick();
        scheduler.onTick();
        assertEquals(0, count[0]);
        assertEquals(0, scheduler.pendingCount());
    }

    @Test
    public void cancelByTagSparesOtherTags() {
        TickScheduler scheduler = new TickScheduler();
        final List<String> log = new ArrayList<String>();
        scheduler.schedule(1, new Runnable() {
            public void run() {
                log.add("repair");
            }
        }, "repair");
        scheduler.schedule(1, new Runnable() {
            public void run() {
                log.add("macro");
            }
        }, "macro");
        scheduler.cancelByTag("repair");
        scheduler.onTick(); // pass 1: due(2)>1, nothing yet
        assertEquals(0, log.size());
        scheduler.onTick(); // pass 2: macro fires, repair was cancelled
        assertEquals(1, log.size());
        assertEquals("macro", log.get(0));
    }
}
