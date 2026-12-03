package net.zaminmc.abaser.features.automations;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.feature.LifecycleAware;

/**
 * Coordinate automation (plan §4.5, spec §28-30) — pure state machine,
 * MC position access injected:
 *
 *   ARMED --false->true edge--> FIRE once --WAIT_EXIT-- condition false for
 *   rearmDelayTicks continuously --> ARMED again.
 *
 * - fire gate: cooldownTicks since the last fire;
 * - teleport guard: a single-tick jump larger than teleportGuardBlocks
 *   DISARMS (requires a full exit+delay cycle — conservative, §4.5);
 * - all conditions OFF or feature disabled -> idle;
 * - every lifecycle reset disarms (§5.1).
 */
public final class CoordAutomation implements LifecycleAware {

    /** Position probe. */
    public interface Probe {
        double x();

        double y();

        double z();
    }

    /** Trigger sink: fire the configured command once. */
    public interface Sink {
        void fire(String command, String conditionDescribe);
    }

    private enum State { IDLE, ARMED, WAIT_EXIT }

    private AxisCondition x;
    private AxisCondition y;
    private AxisCondition z;
    private String command;
    private final int rearmDelayTicks;
    private final int cooldownTicks;
    private final double teleportGuardBlocks;
    private final Probe probe;
    private final Sink sink;

    private boolean enabled = true;
    private State state = State.IDLE;
    private boolean everSeen;
    private double lastX;
    private double lastY;
    private double lastZ;
    private int falseStreak;
    private int lastFireTick = Integer.MIN_VALUE;
    private int now;

    public CoordAutomation(AxisCondition x, AxisCondition y, AxisCondition z,
                           String command, int rearmDelayTicks, int cooldownTicks,
                           double teleportGuardBlocks, Probe probe, Sink sink) {
        this.x = x == null ? AxisCondition.off() : x;
        this.y = y == null ? AxisCondition.off() : y;
        this.z = z == null ? AxisCondition.off() : z;
        this.command = command == null || command.trim().isEmpty() ? "/spawn" : command.trim();
        this.rearmDelayTicks = Math.max(0, rearmDelayTicks);
        this.cooldownTicks = Math.max(0, cooldownTicks);
        this.teleportGuardBlocks = Math.max(8, teleportGuardBlocks);
        this.probe = probe;
        this.sink = sink;
        state = State.ARMED; // fresh automation is armed; lifecycle resets disarm (§5.1)
    }

    // ------------------------------------------------------------------ runtime mutators (/abaser coords)

    public void setEnabled(boolean value) {
        this.enabled = value;
    }

    public void setCommand(String command) {
        if (command != null && !command.trim().isEmpty()) {
            this.command = command.trim();
        }
    }

    public void setAxis(String axis, AxisCondition cond) {
        if (cond == null) {
            return;
        }
        String a = axis == null ? "" : axis.toLowerCase();
        if ("x".equals(a)) {
            this.x = cond;
        } else if ("y".equals(a)) {
            this.y = cond;
        } else if ("z".equals(a)) {
            this.z = cond;
        }
    }

    // ------------------------------------------------------------------ queries

    public boolean isIdle() {
        return !enabled || (x.isOff() && y.isOff() && z.isOff());
    }

    public String describe() {
        return x.describe("X") + " " + y.describe("Y") + " " + z.describe("Z") + " -> " + command;
    }

    public int cooldownRemaining() {
        if (lastFireTick == Integer.MIN_VALUE) {
            return 0;
        }
        return Math.max(0, cooldownTicks - (now - lastFireTick));
    }

    // ------------------------------------------------------------------ tick

    public void onTick() {
        now++;
        if (isIdle()) {
            state = State.IDLE;
            return;
        }
        double px = probe.x();
        double py = probe.y();
        double pz = probe.z();

        // teleport guard (§4.5): big jump disarms, never fires
        if (everSeen) {
            double dx = px - lastX;
            double dy = py - lastY;
            double dz = pz - lastZ;
            double jump = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (jump > teleportGuardBlocks) {
                AspDebugger.log(String.format("COORDINATE DISARM: teleport jump %.1f blocks", jump));
                disarm();
            }
        }
        lastX = px;
        lastY = py;
        lastZ = pz;
        everSeen = true;

        boolean inside = x.evaluate(px) && y.evaluate(py) && z.evaluate(pz);

        switch (state) {
            case IDLE:
            case ARMED:
                state = State.ARMED;
                if (inside) {
                    if (lastFireTick != Integer.MIN_VALUE && now - lastFireTick < cooldownTicks) {
                        AspDebugger.log("COORDINATE SKIP: cooldown " + (now - lastFireTick) + "/" + cooldownTicks);
                    } else {
                        lastFireTick = now;
                        AspDebugger.log("COORDINATE TRIGGER: " + describe() + String.format(" @ (%.1f, %.1f, %.1f)", px, py, pz));
                        sink.fire(command, describe());
                        state = State.WAIT_EXIT;
                        falseStreak = 0;
                    }
                }
                break;
            case WAIT_EXIT:
            default:
                if (!inside) {
                    falseStreak++;
                    if (falseStreak >= rearmDelayTicks) {
                        state = State.ARMED;
                        falseStreak = 0;
                        AspDebugger.log("COORDINATE REARM: condition false for " + rearmDelayTicks + "t");
                    }
                } else {
                    falseStreak = 0; // boundary jitter never re-arms early (§4.5)
                }
                break;
        }
    }

    private void disarm() {
        state = State.WAIT_EXIT;
        falseStreak = 0;
    }

    // ------------------------------------------------------------------ lifecycle (§5.1: disarm on every row)

    private void resetAll() {
        disarm();
        everSeen = false;
        falseStreak = 0;
    }

    @Override
    public void onDeath() {
        resetAll();
    }

    @Override
    public void onRespawn() {
        resetAll();
    }

    @Override
    public void onWorldUnload() {
        resetAll();
    }

    @Override
    public void onDimensionChange() {
        resetAll();
    }

    @Override
    public void onServerChange() {
        resetAll();
    }
}
