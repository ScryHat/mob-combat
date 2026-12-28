package dev.waywardrealms.mobcombat.test;

import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.dungeon.DungeonEncounters;
import dev.waywardrealms.mobcombat.dungeon.EncounterConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class AbilityScenarios {
    private AbilityScenarios() {}

    private static final class Caster extends Zombie {
        Caster(GameTestHelper helper) {
            super(EntityTypes.ZOMBIE, helper.getLevel());
            setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 2))));
            removeFreeWill();
            targetSelector.removeAllGoals(goal -> true);
            setInvulnerable(true);
            setNoGravity(true);
            helper.getLevel().addFreshEntity(this);
        }
    }

    private static Zombie caster(GameTestHelper helper, String ability) {
        Zombie caster = new Caster(helper);
        var level = helper.getLevel();
        ((Combatant) caster).waywardDungeonRank().markExecuteSummon(level.getGameTime());
        DungeonEncounters.enroll(caster, 4, EncounterConfig.current(level), Identifier.parse("fixture:" + ability));
        return caster;
    }

    public static void nova(GameTestHelper helper) {
        var mob = caster(helper, "ring");
        var state = (Combatant) mob;
        var target = helper.spawn(EntityTypes.VILLAGER, 3, 2, 6);
        var neutral = helper.spawn(EntityTypes.VILLAGER, 2, 2, 3);
        var ally = helper.spawn(EntityTypes.CREEPER, 4, 2, 3);
        var board = helper.getLevel().getScoreboard();
        var team = board.addPlayerTeam("ring" + mob.getId());
        board.addPlayerToTeam(mob.getScoreboardName(), team);
        board.addPlayerToTeam(ally.getScoreboardName(), team);
        ally.setTarget(mob);
        for (var victim : java.util.List.of(target, neutral, ally)) {
            victim.setNoAi(true);
            victim.setNoGravity(true);
            victim.setRemainingFireTicks(0);
        }
        var allyHealth = ally.getHealth();
        mob.setTarget(target);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(state.waywardShape() == Combatant.NOVA, "AI never started nova"))
                .thenExecute(() -> {
                    long start = state.waywardStartedAt();
                    helper.assertTrue(state.waywardWindup() == 12 && state.waywardTelegraphReach() == 5,
                            "Warning must use the configured radius and deadline");
                    helper.runAfterDelay(10, () -> helper.assertTrue(target.getHealth() == 20, "Early pulse"));
                    helper.runAfterDelay(14, () -> {
                        helper.assertTrue(target.getHealth() == 17 && target.hasEffect(MobEffects.SLOWNESS),
                                "Exactly one configured pulse should land");
                        helper.assertTrue(neutral.getHealth() == 20 && !neutral.hasEffect(MobEffects.SLOWNESS)
                                && ally.getHealth() == allyHealth && !ally.hasEffect(MobEffects.SLOWNESS), "Bystander or ally hit");
                        helper.assertTrue(state.waywardStartedAt() == -1 && !state.waywardCombatState().tryAbility(mob),
                                "Recovery and cooldown must not recast");
                        var restored = new Zombie(EntityTypes.ZOMBIE, helper.getLevel());
                        restored.restoreFrom(mob);
                        var rank = ((Combatant) restored).waywardDungeonRank();
                        helper.assertTrue(rank.ability().equals(Identifier.parse("fixture:ring")) && rank.nextAbility() == start + 36,
                                "Save/load forgot ability binding or cooldown");
                        board.removePlayerTeam(team);
                        helper.succeed();
                    });
                });
    }

    public static void interrupt(GameTestHelper helper) {
        var mob = caster(helper, "blind");
        var state = (Combatant) mob;
        var target = helper.spawn(EntityTypes.VILLAGER, 3, 2, 6);
        target.setNoAi(true);
        target.setNoGravity(true);
        mob.setTarget(target);
        for (int y = 2; y <= 4; y++) helper.setBlock(3, y, 4, Blocks.STONE);
        helper.assertFalse(state.waywardCombatState().tryAbility(mob), "Started through wall");
        for (int y = 2; y <= 4; y++) helper.setBlock(3, y, 4, Blocks.AIR);
        helper.assertTrue(state.waywardCombatState().tryAbility(mob), "Could not begin effect-only pulse");
        helper.runAfterDelay(3, () -> {
            for (int y = 2; y <= 4; y++) helper.setBlock(3, y, 4, Blocks.STONE);
        });
        helper.runAfterDelay(11, () -> {
            helper.assertTrue(state.waywardStartedAt() == -1 && !target.hasEffect(MobEffects.BLINDNESS), "Lost LOS did not cancel");
            for (int y = 2; y <= 4; y++) helper.setBlock(3, y, 4, Blocks.AIR);
            helper.assertFalse(state.waywardCombatState().tryAbility(mob), "Cancel reset cooldown");
        });
        helper.runAfterDelay(51, () -> {
            helper.assertTrue(target.getHealth() == 20 && target.hasEffect(MobEffects.BLINDNESS),
                    "Effect-only pulse should resume after cooldown without damage");
            helper.succeed();
        });
    }

    public static void skills(GameTestHelper helper, String name, int windup, boolean interrupted) {
        var mob = caster(helper, name);
        var state = (Combatant) mob;
        var victim = helper.spawn(EntityTypes.CREEPER, 3, 2, 5);
        victim.setNoAi(true);
        victim.setNoGravity(true);
        mob.setTarget(victim);
        if (!Boolean.getBoolean("mobcombat.testSkills")) {
            helper.assertTrue(state.waywardDungeonRank().ability() == null && !state.waywardCombatState().tryAbility(mob),
                    "Missing optional provider must not suppress normal combat");
            helper.succeed();
            return;
        }
        helper.assertTrue(state.waywardCombatState().tryAbility(mob), "Skill did not begin: " + name);
        helper.assertFalse(state.waywardCombatState().tryStart(mob, victim), "Melee overlapped skill windup");
        if (interrupted) helper.runAfterDelay(2, () -> mob.setTarget(null));
        helper.runAfterDelay(windup - 1, () -> helper.assertTrue(victim.getHealth() == 20, "Skill damaged early"));
        helper.runAfterDelay(windup + 3, () -> {
            helper.assertTrue(interrupted ? victim.getHealth() == 20 : victim.getHealth() < 20,
                    "Unexpected " + name + " outcome, interrupted=" + interrupted + ", health=" + victim.getHealth());
            helper.assertFalse(state.waywardCombatState().tryAbility(mob), "Skill cooldown reset");
            helper.succeed();
        });
    }
}
