package dev.waywardrealms.mobcombat.engine;

public final class Cadence {
    private Cadence() {}

    public static int intervalTicks(double intrinsicMobMultiplier, double weaponAttacksPerSecond) {
        requirePositive(intrinsicMobMultiplier, "Intrinsic mob attack-speed multiplier");
        requirePositive(weaponAttacksPerSecond, "Weapon attack speed");
        double effective = intrinsicMobMultiplier * weaponAttacksPerSecond;
        requirePositive(effective, "Combined attack speed");
        return (int) Math.clamp(Math.round(20.0 / effective), 2L, 1200L);
    }

    public static int windupTicks(int interval, double ratio) {
        if (!Double.isFinite(ratio) || ratio < 0 || ratio > 1 || interval < 2) {
            throw new IllegalArgumentException("Invalid interval or wind-up ratio");
        }
        return (int) Math.clamp(Math.round(interval * ratio), 1L, interval - 1L);
    }

    private static void requirePositive(double value, String name) {
        if (!Double.isFinite(value) || value <= 0) {
            throw new IllegalArgumentException(name + " must be finite and positive");
        }
    }
}
