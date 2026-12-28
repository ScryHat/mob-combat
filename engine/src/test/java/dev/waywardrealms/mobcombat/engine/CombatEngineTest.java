package dev.waywardrealms.mobcombat.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CombatEngineTest {
    @Test
    void delayedImpactIsOnceAndRecoveryIsPartOfWholeCycle() {
        var cycle = new AttackCycle();
        assertTrue(cycle.start(100, 20, 6));
        assertEquals(AttackCycle.Event.NONE, cycle.advance(100));
        assertEquals(AttackCycle.Event.NONE, cycle.advance(105));
        assertEquals(AttackCycle.Event.IMPACT, cycle.advance(106));
        assertEquals(AttackCycle.Event.NONE, cycle.advance(107));
        assertFalse(cycle.start(119, 20, 6));
        assertTrue(cycle.start(120, 20, 6));
    }

    @Test
    void cancellationDoesNotAllowEquipmentSwapSpamOrLateDamage() {
        var cycle = new AttackCycle();
        cycle.start(0, 20, 5);
        cycle.cancel();
        assertEquals(AttackCycle.Event.NONE, cycle.advance(5));
        assertFalse(cycle.start(5, 20, 5));
        assertEquals(AttackCycle.Event.FINISHED, cycle.advance(20));
        assertTrue(cycle.start(20, 20, 5));
        assertEquals(AttackCycle.Event.FINISHED, cycle.advance(50));
    }

    @Test
    void normalWeaponCadenceIsScaledByIntrinsicMobSpeedWithUnarmedFallback() {
        assertEquals(20, Cadence.intervalTicks(1, 1));
        assertEquals(13, Cadence.intervalTicks(1, 1.6));
        assertEquals(20, Cadence.intervalTicks(1, 1));
        assertEquals(6, Cadence.intervalTicks(2, 1.6));
        assertEquals(25, Cadence.intervalTicks(0.5, 1.6));
        assertEquals(40, Cadence.intervalTicks(0.5, 1));
        assertThrows(IllegalArgumentException.class, () -> Cadence.intervalTicks(1, -1.4));
        assertThrows(IllegalArgumentException.class, () -> Cadence.intervalTicks(Double.NaN, 4));
        assertEquals(1, Cadence.windupTicks(2, 0));
        assertEquals(19, Cadence.windupTicks(20, 1));
    }

    @Test
    void collisionMissesBehindBeyondReachAndOutsideNarrowStab() {
        var volume = new AttackVolume(new AttackVolume.Point(0, 1, 0), 0, 0, 3, 90, AttackVolume.Shape.FORWARD);
        assertTrue(volume.intersects(box(0, 1, 2)));
        assertFalse(volume.intersects(box(0, 1, -2)));
        assertFalse(volume.intersects(box(0, 1, 4)));
        assertFalse(volume.intersects(box(2, 1, 2)));
        var turned = new AttackVolume(new AttackVolume.Point(0, 1, 0), -Math.PI / 2, 0, 3, 90, AttackVolume.Shape.FORWARD);
        assertTrue(turned.intersects(box(2, 1, 0)));
        assertFalse(turned.intersects(box(0, 1, 2)));
    }

    @Test
    void collisionUsesTargetBoundsAndSupportsPitchedAndSpinAttacks() {
        var origin = new AttackVolume.Point(0, 1, 0);
        var slash = new AttackVolume(origin, 0, 0, 3, 120, AttackVolume.Shape.HORIZONTAL);
        assertTrue(slash.intersects(new AttackVolume.Box(1, 0, 1, 4, 2, 4)));
        assertFalse(slash.intersects(box(0, 3, 1)));
        var spin = new AttackVolume(origin, 0, 0, 3, 360, AttackVolume.Shape.HORIZONTAL);
        assertTrue(spin.intersects(box(0, 1, -2)));
        var pitched = new AttackVolume(origin, 0, -Math.PI / 4, 3, 60, AttackVolume.Shape.FORWARD);
        assertTrue(pitched.intersects(box(0, 2.5, 1.5)));
    }

    private static AttackVolume.Box box(double x, double y, double z) {
        return new AttackVolume.Box(x - 0.2, y - 0.2, z - 0.2, x + 0.2, y + 0.2, z + 0.2);
    }
}
