package dev.waywardrealms.mobcombat.engine;

public final class AttackCycle {
    public enum Event { NONE, IMPACT, FINISHED }

    private long startedAt = Long.MIN_VALUE;
    private int duration;
    private int windup;
    private boolean resolved;

    public boolean start(long tick, int durationTicks, int windupTicks) {
        if (durationTicks < 2 || windupTicks < 1 || windupTicks >= durationTicks) {
            throw new IllegalArgumentException("Impact must be after startup and before recovery ends");
        }
        if (!ready(tick)) {
            return false;
        }
        startedAt = tick;
        duration = durationTicks;
        windup = windupTicks;
        resolved = false;
        return true;
    }

    public Event advance(long tick) {
        if (startedAt == Long.MIN_VALUE) {
            return Event.NONE;
        }
        if (tick >= startedAt + duration) {
            startedAt = Long.MIN_VALUE;
            return Event.FINISHED;
        }
        if (!resolved && tick >= startedAt + windup) {
            resolved = true;
            return Event.IMPACT;
        }
        return Event.NONE;
    }

    public void cancel() {
        // Keep recovery so changing equipment cannot reset the attack interval.
        resolved = true;
    }

    public boolean ready(long tick) {
        return startedAt == Long.MIN_VALUE || tick >= startedAt + duration;
    }

    public int remaining(long tick) {
        return ready(tick) ? 0 : (int) (startedAt + duration - tick);
    }
}
