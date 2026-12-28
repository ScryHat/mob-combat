package dev.waywardrealms.mobcombat.test;

import dev.waywardrealms.mobcombat.CombatConfig;
import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.MobCombat;
import dev.waywardrealms.mobcombat.WeaponCadence;
import dev.waywardrealms.mobcombat.SwordAttacks;
import dev.waywardrealms.mobcombat.dungeon.DungeonEffects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import dev.waywardrealms.mobcombat.engine.AttackVolume;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.MeleeAttack;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.NearestVisibleLivingEntities;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.enchantment.Enchantments;

public final class CombatScenarios {
    private CombatScenarios() {}

    public static void zombieGoalHasWindupAndOneImpact(GameTestHelper helper) {
        goalHasWindup(helper, EntityTypes.ZOMBIE, false);
    }

    public static void skeletonSwordUsesExistingMeleeGoal(GameTestHelper helper) {
        goalHasWindup(helper, EntityTypes.SKELETON, false);
    }

    public static void vindicatorSwordUsesExistingMeleeGoal(GameTestHelper helper) {
        goalHasWindup(helper, EntityTypes.VINDICATOR, false);
    }

    public static void babyZombieSwordUsesExistingMeleeGoal(GameTestHelper helper) {
        goalHasWindup(helper, EntityTypes.ZOMBIE, true);
    }

    private static void goalHasWindup(GameTestHelper helper, EntityType<? extends Mob> type, boolean baby) {
        floor(helper);
        Mob zombie = helper.spawn(type, 2, 2, 2);
        if (zombie instanceof Zombie ageable) ageable.setBaby(baby);
        if (baby) {
            zombie.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            helper.assertTrue(zombie.isBaby() && !MobCombat.manages(zombie),
                    "Unarmed baby baseline must remain unchanged");
        }
        var victim = helper.spawn(EntityTypes.VILLAGER, 2, 2, 4);
        victim.setNoAi(true);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        helper.assertTrue(MobCombat.manages(zombie), "Sword humanoid must qualify regardless of age");
        zombie.setTarget(victim);
        float initialHealth = victim.getHealth();
        var combatant = (Combatant) zombie;
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(combatant.waywardStartedAt() >= 0, "Goal must start a managed attack"))
                .thenExecute(() -> {
                    helper.assertTrue(victim.getHealth() == initialHealth, "Starting Goal swing must not hurt");
                    helper.assertFalse(zombie.doHurtTarget(helper.getLevel(), victim), "Unscheduled vanilla melee must be blocked");
                    double multiplier = combatant.waywardShape() == AttackVolume.Shape.OVERHEAD.ordinal() ? 2 : 1;
                    double maximum = zombie.getAttributeValue(Attributes.ATTACK_DAMAGE) * multiplier;
                    helper.runAfterDelay(combatant.waywardWindup() + 1, () -> {
                        helper.assertTrue(victim.getHealth() < initialHealth, "Impact must damage an in-range target");
                        helper.assertTrue(victim.getHealth() >= initialHealth - maximum, "One swing must not damage twice");
                        helper.succeed();
                    });
                });
    }

    public static void piglinBrainUsesControllerInterval(GameTestHelper helper) {
        floor(helper);
        var piglin = helper.spawn(EntityTypes.PIGLIN, 2, 2, 2);
        piglin.setImmuneToZombification(true);
        var victim = helper.spawn(EntityTypes.WITHER_SKELETON, 2, 2, 4);
        victim.setNoAi(true);
        piglin.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
        var brain = piglin.getBrain();
        brain.setMemory(MemoryModuleType.NEAREST_VISIBLE_NEMESIS, victim);
        brain.setMemory(MemoryModuleType.ANGRY_AT, victim.getUUID());
        brain.setMemory(MemoryModuleType.ATTACK_TARGET, victim);
        brain.setMemory(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES,
                new NearestVisibleLivingEntities(helper.getLevel(), piglin, List.of(victim)));
        float initialHealth = victim.getHealth();
        piglin.getRandom().setSeed(seedFor(false));
        boolean began = MeleeAttack.<net.minecraft.world.entity.monster.piglin.Piglin>create(20)
                .trigger(helper.getLevel(), piglin, helper.getLevel().getGameTime());
        helper.assertTrue(began, "Brain melee must begin the controller swing");
        helper.assertTrue(victim.getHealth() == initialHealth, "Brain swing startup must not hurt");
        helper.assertTrue(brain.getTimeUntilExpiry(MemoryModuleType.ATTACK_COOLING_DOWN) == 13,
                "Brain memory must use weapon cycle, not vanilla 20-tick cooldown");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(victim.getHealth() < initialHealth, "Brain impact missing: visualStart="
                    + ((Combatant) piglin).waywardStartedAt() + ", remaining="
                    + ((Combatant) piglin).waywardCombatState().remaining(piglin)
                    + ", target=" + MobCombat.currentTarget(piglin) + ", position=" + piglin.position()
                    + ", held=" + piglin.getMainHandItem() + ", using=" + piglin.isUsingItem());
            helper.succeed();
        });
    }

    public static void dodgeAndWeaponSwapCancelDamage(GameTestHelper helper) {
        floor(helper);
        var zombie = helper.spawn(EntityTypes.ZOMBIE, 2, 2, 2);
        var victim = helper.spawn(EntityTypes.VILLAGER, 2, 2, 4);
        victim.setNoAi(true);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        zombie.setTarget(victim);
        var state = ((Combatant) zombie).waywardCombatState();
        helper.assertTrue(startAttack(zombie, victim, false), "Test swing must start");
        float initialHealth = victim.getHealth();
        var escape = helper.absolutePos(new BlockPos(2, 2, 0));
        victim.setPos(escape.getX() + 0.5, escape.getY(), escape.getZ() + 0.5);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(victim.getHealth() == initialHealth, "Dodged/cancelled swing must not hurt");
            helper.assertTrue(((Combatant) zombie).waywardStartedAt() == -1, "Cancellation must clear synced telegraph");
            helper.assertTrue(state.remaining(zombie) > 0, "Weapon swapping must retain original recovery");
            helper.succeed();
        });
    }

    public static void wallAddedDuringWindupBlocksImpact(GameTestHelper helper) {
        floor(helper);
        var zombie = helper.spawn(EntityTypes.ZOMBIE, 2, 2, 2);
        var victim = helper.spawn(EntityTypes.VILLAGER, 2, 2, 4);
        victim.setNoAi(true);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        zombie.setTarget(victim);
        helper.assertTrue(startAttack(zombie, victim, false), "Test swing must start");
        float health = victim.getHealth();
        helper.setBlock(2, 2, 3, Blocks.STONE);
        helper.setBlock(2, 3, 3, Blocks.STONE);
        helper.setBlock(2, 4, 3, Blocks.STONE);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(victim.getHealth() == health, "Impact must not pass through a wall added after startup");
            helper.succeed();
        });
    }

    public static void movingBehindCommittedAttackDodges(GameTestHelper helper) {
        floor(helper);
        var zombie = helper.spawn(EntityTypes.ZOMBIE, 2, 2, 2);
        zombie.removeFreeWill();
        var victim = helper.spawn(EntityTypes.VILLAGER, 2, 2, 4);
        victim.setNoAi(true);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        zombie.setTarget(victim);
        helper.assertTrue(startAttack(zombie, victim, false), "Test swing must start");
        float health = victim.getHealth();
        var escape = helper.absolutePos(new BlockPos(2, 2, 0));
        victim.setPos(escape.getX() + 0.5, escape.getY(), escape.getZ() + 0.5);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(((Combatant) zombie).waywardStartedAt() >= 0, "Dodge must test geometry, not cancellation");
            helper.assertTrue(victim.getHealth() == health, "Moving behind a committed swing must avoid damage");
            helper.succeed();
        });
    }

    public static void alliesAreExcludedFromSweep(GameTestHelper helper) {
        floor(helper);
        var zombie = helper.spawn(EntityTypes.ZOMBIE, 2, 2, 2);
        zombie.removeFreeWill();
        var victim = helper.spawn(EntityTypes.VILLAGER, 2, 2, 4);
        victim.setNoAi(true);
        var ally = helper.spawn(EntityTypes.VILLAGER, 2, 2, 3);
        ally.setNoAi(true);
        var scoreboard = helper.getLevel().getScoreboard();
        var team = scoreboard.addPlayerTeam("combat-" + zombie.getId());
        team.setAllowFriendlyFire(false);
        scoreboard.addPlayerToTeam(zombie.getScoreboardName(), team);
        scoreboard.addPlayerToTeam(ally.getScoreboardName(), team);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        zombie.setTarget(victim);
        float health = victim.getHealth();
        float allyHealth = ally.getHealth();
        helper.assertTrue(startAttack(zombie, victim, false), "Test swing must start");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(victim.getHealth() < health, "Sweep must still hit its hostile target");
            helper.assertTrue(ally.getHealth() == allyHealth, "Sweep must not hurt a teammate inside its volume");
            scoreboard.removePlayerTeam(team);
            helper.succeed();
        });
    }

    public static void raisedShieldBlocksNormalSwordImpact(GameTestHelper helper) {
        shieldBlocksImpact(helper, false);
    }

    public static void raisedShieldBlocksHeavySwordImpact(GameTestHelper helper) {
        shieldBlocksImpact(helper, true);
    }

    private static void shieldBlocksImpact(GameTestHelper helper, boolean heavy) {
        floor(helper);
        var zombie = helper.spawn(EntityTypes.ZOMBIE, 2, 2, 2);
        zombie.removeFreeWill();
        var victim = new BlockingVillager(helper.getLevel());
        victim.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 4))));
        helper.getLevel().addFreshEntity(victim);
        victim.setNoAi(true);
        victim.setYRot(180);
        victim.setYHeadRot(180);
        var shield = new ItemStack(Items.SHIELD);
        victim.setItemSlot(EquipmentSlot.OFFHAND, shield);
        victim.startUsingItem(InteractionHand.OFF_HAND);
        zombie.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.get(DungeonEffects.VENOMOUS.id).orElseThrow(), 200, 2));
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        zombie.setTarget(victim);
        float health = victim.getHealth();
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(victim.isBlocking(), "Fixture shield must be raised before swing");
            helper.assertTrue(startAttack(zombie, victim, heavy), "Test swing must start");
            helper.runAfterDelay(((Combatant) zombie).waywardWindup() + 1, () -> {
                helper.assertTrue(victim.getHealth() == health, "Sword impact must respect shield blocking");
                helper.assertTrue(victim.blockedDamage > 0, "Native blocking callback must prove an actual blocked impact");
                helper.assertFalse(victim.hasEffect(MobEffects.POISON), "Native shield block must suppress on-hit effects");
                helper.succeed();
            });
        });
    }

    public static void heavyDealsDoubleEnchantedDamageOnlyInFront(GameTestHelper helper) {
        heavyDamageScenario(helper, false);
    }

    public static void babySwordHeavyHasDelayedFrontalDamage(GameTestHelper helper) {
        heavyDamageScenario(helper, true);
    }

    private static void heavyDamageScenario(GameTestHelper helper, boolean baby) {
        floor(helper);
        var normal = committedZombie(helper, new BlockPos(1, 2, 2));
        var heavy = committedZombie(helper, new BlockPos(6, 2, 2));
        normal.setBaby(baby);
        heavy.setBaby(baby);
        var normalVictim = helper.spawn(EntityTypes.VILLAGER, 1, 2, 4);
        var heavyVictim = helper.spawn(EntityTypes.VILLAGER, 6, 2, 4);
        var side = helper.spawn(EntityTypes.VILLAGER, 4, 2, 3);
        var behind = helper.spawn(EntityTypes.VILLAGER, 6, 2, 0);
        for (var victim : List.of(normalVictim, heavyVictim, side, behind)) {
            victim.setNoAi(true);
            victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
            victim.setHealth(100);
        }
        var sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SHARPNESS), 3);
        normal.setItemSlot(EquipmentSlot.MAINHAND, sword.copy());
        heavy.setItemSlot(EquipmentSlot.MAINHAND, sword.copy());
        normal.setTarget(normalVictim);
        heavy.setTarget(heavyVictim);
        helper.assertTrue(startAttack(normal, normalVictim, false), "Normal comparison must start");
        helper.assertTrue(startAttack(heavy, heavyVictim, true), "Heavy attack must start");
        var normalState = (Combatant) normal;
        var heavyState = (Combatant) heavy;
        helper.assertTrue(normalState.waywardDuration() == 13 && normalState.waywardTelegraphReach() == 0,
                "Normal sword cadence and visuals must remain unchanged");
        helper.assertTrue(heavyState.waywardDuration() == normalState.waywardDuration() * 4,
                "Telegraphed zombie heavy must take twice the previous heavy interval");
        helper.assertTrue(heavyState.waywardWindup() == Math.round(heavyState.waywardDuration() * 0.6),
                "Heavy impact must be at 60 percent of the full heavy interval");
        helper.runAfterDelay(heavyState.waywardWindup() - 1, () ->
                helper.assertTrue(heavyVictim.getHealth() == 100, "Heavy must not damage during its wind-up"));
        helper.runAfterDelay(heavyState.waywardWindup() + 1, () -> {
            float normalDamage = 100 - normalVictim.getHealth();
            float heavyDamage = 100 - heavyVictim.getHealth();
            helper.assertTrue(normalDamage > 0 && Math.abs(heavyDamage - 2 * normalDamage) < 0.001,
                    "Heavy must double normal pre-armor damage including enchantment bonuses: normal="
                            + normalDamage + ", heavy=" + heavyDamage + ", visual=" + heavyState.waywardStartedAt()
                            + ", remaining=" + heavyState.waywardCombatState().remaining(heavy)
                            + ", target=" + MobCombat.currentTarget(heavy) + ", expected=" + heavyVictim
                            + ", attackerPos=" + heavy.position() + ", targetPos=" + heavyVictim.position());
            helper.assertTrue(side.getHealth() == 100 && behind.getHealth() == 100,
                    "Heavy must not sweep side or rear victims");
            helper.succeed();
        });
    }

    public static void swordOnlyRollOnceAndRetainHeavyRecovery(GameTestHelper helper) {
        floor(helper);
        var zombie = helper.spawn(EntityTypes.ZOMBIE, 2, 2, 2);
        zombie.removeFreeWill();
        var victim = helper.spawn(EntityTypes.VILLAGER, 2, 2, 4);
        victim.setNoAi(true);
        zombie.setTarget(victim);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        long seed = seedFor(true);
        zombie.getRandom().setSeed(seed);
        var originalPosition = victim.position();
        victim.setPos(originalPosition.add(0, 0, 10));
        helper.assertFalse(((Combatant) zombie).waywardCombatState().tryStart(zombie, victim), "Out-of-reach attempt must not commit");
        helper.assertTrue(zombie.getRandom().nextFloat() == RandomSource.create(seed).nextFloat(),
                "Uncommitted attempts must not roll heavy selection");
        victim.setPos(originalPosition);
        var expected = RandomSource.create(seed);
        expected.nextFloat();
        helper.assertTrue(startAttack(zombie, victim, true), "Heavy sword roll must commit");
        var state = ((Combatant) zombie).waywardCombatState();
        helper.assertTrue(((Combatant) zombie).waywardShape() == AttackVolume.Shape.OVERHEAD.ordinal(), "Heavy visual identity missing");
        helper.assertFalse(state.tryStart(zombie, victim), "Active cycle must reject repeated starts");
        helper.assertTrue(zombie.getRandom().nextFloat() == expected.nextFloat(), "Rejected starts must not reroll selection");
        zombie.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        state.tick(zombie);
        helper.assertTrue(((Combatant) zombie).waywardStartedAt() == -1 && state.remaining(zombie) == 52
                        && ((Combatant) zombie).waywardTelegraphReach() == 0,
                "Interrupting heavy must clear telegraph/facing state but retain its full recovery");
        var axeMob = helper.spawn(EntityTypes.ZOMBIE, 5, 2, 2);
        axeMob.removeFreeWill();
        var axeVictim = helper.spawn(EntityTypes.VILLAGER, 5, 2, 4);
        axeVictim.setNoAi(true);
        axeMob.setTarget(axeVictim);
        axeMob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        helper.assertTrue(startAttack(axeMob, axeVictim, true), "Axe comparison must start");
        helper.assertTrue(((Combatant) axeMob).waywardShape() != AttackVolume.Shape.OVERHEAD.ordinal()
                && ((Combatant) axeMob).waywardDuration() == 22, "Non-sword must never choose sword heavy");
        var archer = helper.spawn(EntityTypes.SKELETON, 5, 2, 6);
        archer.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        helper.assertFalse(MobCombat.manages(archer), "Ranged equipment must retain vanilla behavior");
        var creeper = helper.spawn(EntityTypes.CREEPER, 2, 2, 6);
        creeper.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        helper.assertFalse(MobCombat.manages(creeper), "A sword alone must not opt non-humanoids into melee AI");
        helper.succeed();
    }

    public static void bruteBrainUsesHeavyInterval(GameTestHelper helper) {
        floor(helper);
        var brute = helper.spawn(EntityTypes.PIGLIN_BRUTE, 2, 2, 2);
        brute.setImmuneToZombification(true);
        var victim = helper.spawn(EntityTypes.WITHER_SKELETON, 2, 2, 4);
        victim.setNoAi(true);
        brute.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        var brain = brute.getBrain();
        brain.setMemory(MemoryModuleType.ANGRY_AT, victim.getUUID());
        brain.setMemory(MemoryModuleType.ATTACK_TARGET, victim);
        brain.setMemory(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES,
                new NearestVisibleLivingEntities(helper.getLevel(), brute, List.of(victim)));
        float health = victim.getHealth();
        brute.getRandom().setSeed(seedFor(true));
        helper.assertTrue(MeleeAttack.<net.minecraft.world.entity.monster.piglin.PiglinBrute>create(20)
                .trigger(helper.getLevel(), brute, helper.getLevel().getGameTime()), "Brute Brain must start heavy");
        helper.assertTrue(brain.getTimeUntilExpiry(MemoryModuleType.ATTACK_COOLING_DOWN) == 26,
                "Brain must use heavy full interval, not vanilla or normal cooldown");
        helper.assertTrue(((Combatant) brute).waywardTelegraphReach() == 0,
                "Initial zombie telegraph iteration must not alter brute heavies");
        helper.assertTrue(victim.getHealth() == health, "Heavy Brain start must not hurt");
        helper.runAfterDelay(17, () -> {
            helper.assertTrue(victim.getHealth() < health, "Brute heavy Brain impact must resolve");
            helper.succeed();
        });
    }

    public static void zombieHeavyLocksFacingAndAllowsCircling(GameTestHelper helper) {
        floor(helper);
        var zombie = committedZombie(helper, new BlockPos(2, 2, 2));
        var victim = helper.spawn(EntityTypes.VILLAGER, 2, 2, 4);
        victim.setNoAi(true);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        zombie.setTarget(victim);
        helper.assertTrue(startAttack(zombie, victim, true), "Telegraphed zombie heavy must start");
        var visual = (Combatant) zombie;
        var state = visual.waywardCombatState();
        helper.assertTrue(visual.waywardDuration() == 52 && visual.waywardWindup() == 31
                        && visual.waywardTelegraphReach() > 0,
                "Zombie sword heavy must synchronize 52-tick cycle, tick-31 impact and telegraph reach");
        float yaw = visual.waywardYaw();
        float pitch = visual.waywardPitch();
        float health = victim.getHealth();
        victim.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 2))));
        zombie.getLookControl().setLookAt(victim, 360, 360);
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(zombie.getYRot() == yaw && zombie.yHeadRot == yaw && zombie.yBodyRot == yaw
                            && zombie.getXRot() == pitch,
                    "AI look control must not turn a committed zombie heavy toward a circling target");
            helper.assertTrue(victim.getHealth() == health && visual.waywardStartedAt() >= 0,
                    "Telegraph must retain a real winding-up attack without early damage");
        });
        helper.runAfterDelay(32, () -> {
            helper.assertTrue(visual.waywardStartedAt() >= 0 && state.remaining(zombie) > 0,
                    "Circling must test committed impact geometry, not attack cancellation");
            helper.assertTrue(victim.getHealth() == health, "Circling outside the locked frontal volume must escape damage");
            helper.assertTrue(zombie.getYRot() == yaw, "Recovery must not retarget the heavy facing");
            helper.assertFalse(state.tryStart(zombie, victim), "Heavy recovery must not allow a second swing");
        });
        helper.runAfterDelay(53, () -> {
            helper.assertTrue(visual.waywardStartedAt() == -1 && visual.waywardTelegraphReach() == 0,
                    "Cycle end must clear telegraph and client-facing restriction");
            zombie.setYRot(yaw + 90);
            state.tick(zombie);
            helper.assertTrue(zombie.getYRot() == yaw + 90, "Finished cycle must release server facing");
            helper.succeed();
        });
    }

    private static boolean startAttack(Mob mob, LivingEntity target, boolean heavy) {
        mob.getRandom().setSeed(seedFor(heavy));
        return ((Combatant) mob).waywardCombatState().tryStart(mob, target);
    }

    private static long seedFor(boolean heavy) {
        for (long seed = 0; seed < 100000; seed++) {
            if ((RandomSource.create(seed).nextFloat() < SwordAttacks.HEAVY_CHANCE) == heavy) return seed;
        }
        throw new AssertionError("Could not find deterministic selection seed");
    }

    public static void cadenceSeparatesWeaponAndIntrinsicAttributes(GameTestHelper helper) {
        var config = new CombatConfig(true, 20, Map.of());
        var zombie = new SpeedZombie(helper.getLevel());
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        helper.assertTrue(WeaponCadence.interval(zombie, config) == 13, "Missing native speed must be neutral for a sword");
        zombie.speed = new AttributeInstance(Attributes.ATTACK_SPEED, ignored -> {});
        zombie.speed.setBaseValue(4);
        zombie.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_SPEED)) zombie.speed.addTransientModifier(modifier);
        });
        helper.assertTrue(WeaponCadence.interval(zombie, config) == 13, "Already-equipped sword modifier must not apply twice");
        zombie.speed.setBaseValue(8);
        helper.assertTrue(WeaponCadence.interval(zombie, config) == 6, "Double intrinsic speed must halve normal weapon interval");
        zombie.speed.setBaseValue(2);
        helper.assertTrue(WeaponCadence.interval(zombie, config) == 25, "Half intrinsic speed must double normal weapon interval");
        zombie.speed.setBaseValue(4);
        zombie.speed.addTransientModifier(new AttributeModifier(Identifier.fromNamespaceAndPath(MobCombat.ID, "test_haste"),
                1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        helper.assertTrue(WeaponCadence.interval(zombie, config) == 6, "Non-weapon effects must remain in intrinsic speed");
        var override = new CombatConfig(true, 20, Map.of("minecraft.zombie", 40));
        helper.assertTrue(WeaponCadence.interval(zombie, override) == 13, "Explicit half-speed baseline and double-speed effect must cancel");
        zombie.speed = null;
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        helper.assertTrue(WeaponCadence.interval(zombie, config) == 22, "Iron axe must use its normal 0.9 APS cooldown");
        zombie.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        helper.assertTrue(WeaponCadence.interval(zombie, config) == 20, "Missing unarmed speed must use one-second fallback");
        helper.succeed();
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) helper.setBlock(x, 1, z, Blocks.STONE);
        }
    }

    private static Zombie committedZombie(GameTestHelper helper, BlockPos position) {
        var zombie = new CommittedZombie(helper.getLevel());
        zombie.setPos(Vec3.atBottomCenterOf(helper.absolutePos(position)));
        helper.getLevel().addFreshEntity(zombie);
        return zombie;
    }

    private static final class CommittedZombie extends Zombie {
        CommittedZombie(Level level) {
            super(EntityTypes.ZOMBIE, level);
            removeFreeWill();
            targetSelector.removeAllGoals(goal -> true);
        }
    }

    private static final class SpeedZombie extends Zombie {
        private AttributeInstance speed;

        SpeedZombie(Level level) {
            super(EntityTypes.ZOMBIE, level);
        }

        @Override
        public AttributeInstance getAttribute(Holder<Attribute> attribute) {
            return attribute.equals(Attributes.ATTACK_SPEED) ? speed : super.getAttribute(attribute);
        }

    }

    private static final class BlockingVillager extends Villager {
        private float blockedDamage;

        BlockingVillager(Level level) {
            super(EntityTypes.VILLAGER, level);
        }

        @Override
        public float applyItemBlocking(ServerLevel level, DamageSource source, float damage) {
            float blocked = super.applyItemBlocking(level, source, damage);
            blockedDamage += blocked;
            return blocked;
        }
    }
}
