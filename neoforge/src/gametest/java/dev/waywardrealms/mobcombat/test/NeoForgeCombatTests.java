package dev.waywardrealms.mobcombat.test;

import java.util.Map;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(NeoForgeCombatTests.ID)
public final class NeoForgeCombatTests {
    public static final String ID = "wayward_realms_mob_combat_tests";
    private static final Map<String, Consumer<GameTestHelper>> SCENARIOS = Map.ofEntries(
            Map.entry("nova", AbilityScenarios::nova),
            Map.entry("interrupt", AbilityScenarios::interrupt),
            Map.entry("cone", h -> AbilityScenarios.skills(h, "cone", 20, false)),
            Map.entry("disk", h -> AbilityScenarios.skills(h, "disk", 15, false)),
            Map.entry("slash", h -> AbilityScenarios.skills(h, "slash", 6, false)),
            Map.entry("cancelled_slash", h -> AbilityScenarios.skills(h, "slash", 6, true)),
            Map.entry("cancelled_cone", h -> AbilityScenarios.skills(h, "cone", 20, true)),
            Map.entry("offense_damage", OffenseScenarios::damageAndCadence),
            Map.entry("offense_cooldown", OffenseScenarios::poisonAndCooldown),
            Map.entry("offense_pools", OffenseScenarios::eligiblePools),
            Map.entry("dungeon_enrollment", DungeonScenarios::enrollment),
            Map.entry("dungeon_stats", DungeonScenarios::statsAndPersistence),
            Map.entry("dungeon_config", DungeonScenarios::configAndReload),
            Map.entry("global_strengths", DungeonScenarios::globalStrengths),
            Map.entry("armor_and_shield", DungeonScenarios::armorAndShield),
            Map.entry("resistances", DungeonScenarios::resistances),
            Map.entry("zombie_goal", CombatScenarios::zombieGoalHasWindupAndOneImpact),
            Map.entry("baby_zombie_goal", CombatScenarios::babyZombieSwordUsesExistingMeleeGoal),
            Map.entry("piglin_brain", CombatScenarios::piglinBrainUsesControllerInterval),
            Map.entry("cancellation", CombatScenarios::dodgeAndWeaponSwapCancelDamage),
            Map.entry("walls", CombatScenarios::wallAddedDuringWindupBlocksImpact),
            Map.entry("dodge", CombatScenarios::movingBehindCommittedAttackDodges),
            Map.entry("allies", CombatScenarios::alliesAreExcludedFromSweep),
            Map.entry("shield", CombatScenarios::raisedShieldBlocksNormalSwordImpact),
            Map.entry("skeleton_goal", CombatScenarios::skeletonSwordUsesExistingMeleeGoal),
            Map.entry("vindicator_goal", CombatScenarios::vindicatorSwordUsesExistingMeleeGoal),
            Map.entry("heavy_shield", CombatScenarios::raisedShieldBlocksHeavySwordImpact),
            Map.entry("heavy_damage", CombatScenarios::heavyDealsDoubleEnchantedDamageOnlyInFront),
            Map.entry("baby_heavy_damage", CombatScenarios::babySwordHeavyHasDelayedFrontalDamage),
            Map.entry("heavy_selection", CombatScenarios::swordOnlyRollOnceAndRetainHeavyRecovery),
            Map.entry("zombie_telegraph", CombatScenarios::zombieHeavyLocksFacingAndAllowsCircling),
            Map.entry("brute_brain", CombatScenarios::bruteBrainUsesHeavyInterval),
            Map.entry("cadence", CombatScenarios::cadenceSeparatesWeaponAndIntrinsicAttributes));

    public NeoForgeCombatTests(IEventBus bus) {
        StructureUtils.testStructuresSourceDir = Path.of(System.getProperty("wayward.testStructureRoot"));
        DeferredRegister<Consumer<GameTestHelper>> functions = DeferredRegister.create(Registries.TEST_FUNCTION, ID);
        SCENARIOS.forEach((name, scenario) -> functions.register(name, () -> scenario));
        functions.register(bus);
        bus.addListener(NeoForgeCombatTests::registerInstances);
    }

    private static void registerInstances(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(Identifier.fromNamespaceAndPath(ID, "default"));
        SCENARIOS.forEach((name, scenario) -> {
            Identifier id = Identifier.fromNamespaceAndPath(ID, name);
            var data = new TestData<>(environment, Identifier.fromNamespaceAndPath(ID, "empty"),
                    80, 0, true, Rotation.NONE, false, 1, 1, false, 16);
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
        });
    }
}
