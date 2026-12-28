package dev.waywardrealms.mobcombat.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public class MobCombatGameTests {
    @GameTest(maxTicks = 80, padding = 16)
    public void nova(GameTestHelper helper) { AbilityScenarios.nova(helper); }

    @GameTest(maxTicks = 80, padding = 16)
    public void interrupt(GameTestHelper helper) { AbilityScenarios.interrupt(helper); }

    @GameTest(maxTicks = 50, padding = 16)
    public void cone(GameTestHelper helper) { AbilityScenarios.skills(helper, "cone", 20, false); }

    @GameTest(padding = 16)
    public void disk(GameTestHelper helper) { AbilityScenarios.skills(helper, "disk", 15, false); }

    @GameTest(padding = 16)
    public void slash(GameTestHelper helper) { AbilityScenarios.skills(helper, "slash", 6, false); }

    @GameTest(padding = 16)
    public void cancelledSlash(GameTestHelper helper) { AbilityScenarios.skills(helper, "slash", 6, true); }

    @GameTest(maxTicks = 50, padding = 16)
    public void cancelledCone(GameTestHelper helper) { AbilityScenarios.skills(helper, "cone", 20, true); }

    @GameTest(padding = 16)
    public void offenseDamage(GameTestHelper helper) { OffenseScenarios.damageAndCadence(helper); }

    @GameTest(maxTicks = 80, padding = 16)
    public void offenseCooldown(GameTestHelper helper) { OffenseScenarios.poisonAndCooldown(helper); }

    @GameTest(padding = 16)
    public void offensePools(GameTestHelper helper) { OffenseScenarios.eligiblePools(helper); }

    @GameTest(padding = 16)
    public void dungeonEnrollment(GameTestHelper helper) { DungeonScenarios.enrollment(helper); }

    @GameTest(padding = 16)
    public void dungeonStats(GameTestHelper helper) { DungeonScenarios.statsAndPersistence(helper); }

    @GameTest(padding = 16)
    public void dungeonConfig(GameTestHelper helper) { DungeonScenarios.configAndReload(helper); }

    @GameTest(padding = 16)
    public void globalStrengths(GameTestHelper helper) { DungeonScenarios.globalStrengths(helper); }

    @GameTest(padding = 16)
    public void armorAndShield(GameTestHelper helper) { DungeonScenarios.armorAndShield(helper); }

    @GameTest(padding = 16)
    public void resistances(GameTestHelper helper) { DungeonScenarios.resistances(helper); }

    @GameTest(maxTicks = 80, padding = 16)
    public void zombieGoal(GameTestHelper helper) { CombatScenarios.zombieGoalHasWindupAndOneImpact(helper); }

    @GameTest(maxTicks = 40, padding = 16)
    public void piglinBrain(GameTestHelper helper) { CombatScenarios.piglinBrainUsesControllerInterval(helper); }

    @GameTest(maxTicks = 30, padding = 16)
    public void cancellation(GameTestHelper helper) { CombatScenarios.dodgeAndWeaponSwapCancelDamage(helper); }

    @GameTest(maxTicks = 30, padding = 16)
    public void walls(GameTestHelper helper) { CombatScenarios.wallAddedDuringWindupBlocksImpact(helper); }

    @GameTest(maxTicks = 30, padding = 16)
    public void dodge(GameTestHelper helper) { CombatScenarios.movingBehindCommittedAttackDodges(helper); }

    @GameTest(maxTicks = 30, padding = 16)
    public void allies(GameTestHelper helper) { CombatScenarios.alliesAreExcludedFromSweep(helper); }

    @GameTest(maxTicks = 40, padding = 16)
    public void shield(GameTestHelper helper) { CombatScenarios.raisedShieldBlocksNormalSwordImpact(helper); }

    @GameTest(maxTicks = 80, padding = 16)
    public void skeletonGoal(GameTestHelper helper) { CombatScenarios.skeletonSwordUsesExistingMeleeGoal(helper); }

    @GameTest(maxTicks = 80, padding = 16)
    public void babyZombieGoal(GameTestHelper helper) { CombatScenarios.babyZombieSwordUsesExistingMeleeGoal(helper); }

    @GameTest(maxTicks = 80, padding = 16)
    public void vindicatorGoal(GameTestHelper helper) { CombatScenarios.vindicatorSwordUsesExistingMeleeGoal(helper); }

    @GameTest(maxTicks = 50, padding = 16)
    public void heavyShield(GameTestHelper helper) { CombatScenarios.raisedShieldBlocksHeavySwordImpact(helper); }

    @GameTest(maxTicks = 50, padding = 16)
    public void heavyDamage(GameTestHelper helper) { CombatScenarios.heavyDealsDoubleEnchantedDamageOnlyInFront(helper); }

    @GameTest(maxTicks = 50, padding = 16)
    public void babyHeavyDamage(GameTestHelper helper) { CombatScenarios.babySwordHeavyHasDelayedFrontalDamage(helper); }

    @GameTest(maxTicks = 30, padding = 16)
    public void heavySelection(GameTestHelper helper) { CombatScenarios.swordOnlyRollOnceAndRetainHeavyRecovery(helper); }

    @GameTest(maxTicks = 80, padding = 16)
    public void zombieTelegraph(GameTestHelper helper) { CombatScenarios.zombieHeavyLocksFacingAndAllowsCircling(helper); }

    @GameTest(maxTicks = 50, padding = 16)
    public void bruteBrain(GameTestHelper helper) { CombatScenarios.bruteBrainUsesHeavyInterval(helper); }

    @GameTest(padding = 16)
    public void cadence(GameTestHelper helper) { CombatScenarios.cadenceSeparatesWeaponAndIntrinsicAttributes(helper); }
}
