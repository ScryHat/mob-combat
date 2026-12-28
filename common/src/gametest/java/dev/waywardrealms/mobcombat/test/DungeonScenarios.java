package dev.waywardrealms.mobcombat.test;

import com.google.gson.JsonParser;
import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.dungeon.DungeonEffects;
import dev.waywardrealms.mobcombat.dungeon.DungeonEncounters;
import dev.waywardrealms.mobcombat.dungeon.DungeonRank;
import dev.waywardrealms.mobcombat.dungeon.EncounterConfig;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

public final class DungeonScenarios {
    private DungeonScenarios() {}

    public static void enrollment(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var config = new EncounterConfig.Source().get(server.getResourceManager());
        var pos = new BlockPos(2, 2, 2);
        var source = server.createCommandSourceStack().withLevel(level)
                .withPosition(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        server.getCommands().performPrefixedCommand(source, "execute summon minecraft:zombie run wrmobcombat enroll 5");
        var summoned = helper.getEntities(EntityTypes.ZOMBIE, pos, 1).getFirst();
        helper.assertTrue(rank(summoned).enrolled(), "Actual execute summon command must enroll @s");
        rejected(helper, () -> DungeonEncounters.enroll(summoned, 5, config));
        for (var reason : List.of(EntitySpawnReason.NATURAL, EntitySpawnReason.STRUCTURE, EntitySpawnReason.SPAWNER)) {
            var mob = EntityTypes.ZOMBIE.create(level, reason);
            mob.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 2, 5))));
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), reason, null);
            mob.addTag("fixture.display_only");
            mob.setNoAi(true);
            level.addFreshEntity(mob);
            server.getCommands().performPrefixedCommand(source.withEntity(mob), "wrmobcombat enroll 5");
            helper.assertFalse(rank(mob).enrolled(), "Ordinary " + reason + " mob must not enroll");
            helper.runAfterDelay(3, () -> {
                helper.assertTrue(!rank(mob).enrolled() && mob.getMaxHealth() == 20
                                && mob.entityTags().stream().noneMatch(tag -> tag.startsWith("wr."))
                                && !DungeonEffects.SWIFT.active(mob) && !DungeonEffects.ARMORED.active(mob)
                                && !DungeonEffects.BRUTAL.active(mob),
                        "No delayed wilderness enhancement or display-tag inference");
                rejected(helper, () -> DungeonEncounters.enroll(mob, 5, config));
            });
        }
        rejected(helper, () -> DungeonEncounters.enroll(EntityTypes.COW.create(level, EntitySpawnReason.COMMAND), 1, config));
        rejected(helper, () -> DungeonEncounters.enroll(EntityTypes.WITHER.create(level, EntitySpawnReason.COMMAND), 1, config));
        var boss = new Zombie(EntityTypes.ZOMBIE, level);
        boss.addTag("wr.boss");
        rejected(helper, () -> DungeonEncounters.enroll(boss, 1, config));
        var existing = new Zombie(EntityTypes.ZOMBIE, level);
        rank(existing).markExecuteSummon(level.getGameTime());
        existing.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.get(DungeonEffects.ARMORED.id).orElseThrow(), 100));
        rejected(helper, () -> DungeonEncounters.enroll(existing, 5, config));
        helper.assertTrue(existing.getMaxHealth() == 20 && existing.getActiveEffects().size() == 1 && !rank(existing).enrolled(),
                "Existing modifier must not be overwritten or stacked");
        helper.runAfterDelay(4, helper::succeed);
    }

    public static void statsAndPersistence(GameTestHelper helper) {
        var level = helper.getLevel();
        var config = EncounterConfig.parse(new StringReader(singleOffense(helper, DungeonEffects.BRUTAL)));
        for (int i = 0; i < 4; i++) {
            var mob = new Zombie(EntityTypes.ZOMBIE, level);
            double armor = mob.getAttributeValue(Attributes.ARMOR);
            double speed = mob.getAttributeValue(Attributes.MOVEMENT_SPEED);
            double kb = mob.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            mob.getRandom().setSeed(seedFor(config, i));
            rank(mob).markExecuteSummon(level.getGameTime());
            DungeonEncounters.enroll(mob, 5, config);
            var expected = config.tiers().get(i);
            helper.assertTrue(rank(mob).name().equals(expected.name()), "Incorrect dungeon rank");
            helper.assertTrue(i == 0 ? mob.entityTags().isEmpty() : mob.entityTags().equals(java.util.Set.of("wr." + expected.name())),
                    "Normal must have no visible rank; enhanced mobs need exactly their label");
            helper.assertTrue(mob.getActiveEffects().size() == i && mob.getActiveEffects().stream().allMatch(
                    effect -> effect.isInfiniteDuration() && effect.showIcon() && effect.isVisible()),
                    "Expected unique persistent visible effects");
            boolean armored = DungeonEffects.ARMORED.active(mob);
            boolean brutal = DungeonEffects.BRUTAL.active(mob);
            boolean swift = DungeonEffects.SWIFT.active(mob);
            helper.assertTrue(swift == (i >= 2) && (i == 0 || i == 3 || armored != brutal),
                    "Incorrect offensive/defensive/special composition");
            var restored = new Zombie(EntityTypes.ZOMBIE, level);
            restored.restoreFrom(mob);
            rank(restored).markExecuteSummon(level.getGameTime());
            rejected(helper, () -> DungeonEncounters.enroll(restored, 5, config));
            helper.assertTrue(rank(restored).name().equals(expected.name()) && restored.entityTags().equals(mob.entityTags())
                            && restored.getMaxHealth() == 20 * expected.health() && restored.getHealth() == restored.getMaxHealth()
                            && restored.getActiveEffects().size() == i,
                    "Save/load must preserve rank, permanent health and effects without stacking or rerolling");
            var armorEffect = BuiltInRegistries.MOB_EFFECT.get(DungeonEffects.ARMORED.id).orElseThrow();
            int bonus = armored ? 4 + 2 * mob.getEffect(armorEffect).getAmplifier() : 0;
            helper.assertTrue(restored.getAttributeValue(Attributes.ARMOR) == armor + bonus
                            && Math.abs(restored.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * (swift ? 1.2 : 1)) < 0.0001
                            && restored.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) == kb,
                    "Armor/speed bonuses must apply exactly once and knockback must not change");
            verifyDamage(helper, restored, expected.damage() * (1 + 0.1 * DungeonEffects.BRUTAL.strength(restored)));
            if (brutal) {
                restored.removeEffect(BuiltInRegistries.MOB_EFFECT.get(DungeonEffects.BRUTAL.id).orElseThrow());
                verifyDamage(helper, restored, expected.damage());
            }
            for (var effect : List.of(MobEffects.BLINDNESS, MobEffects.DARKNESS, MobEffects.MINING_FATIGUE,
                    MobEffects.SLOWNESS, MobEffects.WEAKNESS)) {
                var incoming = new MobEffectInstance(effect, 40, 1);
                restored.addEffect(incoming);
                boolean fixtureControl = effect != MobEffects.SLOWNESS && effect != MobEffects.WEAKNESS;
                helper.assertTrue(restored.getEffect(effect).getDuration() == (fixtureControl ? 40 - i * 10 : 40)
                                && incoming.getDuration() == 40 && restored.getEffect(effect).getAmplifier() == 1,
                        "Only incoming tagged control durations may change; never mutate shared instances");
            }
        }
        helper.succeed();
    }

    private static String packJson(GameTestHelper helper) {
        var resources = helper.getLevel().getServer().getResourceManager();
        try (var reader = resources.openAsReader(EncounterConfig.FILE)) {
            return JsonParser.parseReader(reader).toString();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }

    }

    private static String singleOffense(GameTestHelper helper, DungeonEffects kind) {
        var root = JsonParser.parseString(packJson(helper)).getAsJsonObject();
        var pool = new com.google.gson.JsonArray();
        pool.add(kind.id.toString());
        root.getAsJsonObject("pools").add("offensive", pool);
        return root.toString();
    }

    public static void configAndReload(GameTestHelper helper) {
        var source = new EncounterConfig.Source();
        var resources = helper.getLevel().getServer().getResourceManager();
        var config = source.get(resources);
        String json = packJson(helper);
        for (var invalid : List.of("0", "-1", "1e999", "null", "\"4\"")) {
            rejected(helper, () -> EncounterConfig.parse(new StringReader(json.replace("\"radius_blocks\":5",
                    "\"radius_blocks\":" + invalid))));
        }
        var changed = EncounterConfig.parse(new StringReader(json.replace("[25,25,25,25]", "[0,0,0,100]")
                .replace("wayward_realms_mob_combat:swift", "minecraft:speed")));
        helper.assertTrue(changed.roll(1, RandomSource.create(0)).name().equals("champion")
                        && changed.special().getFirst().effect().equals(MobEffects.SPEED),
                "Pack must control rank weights and eligible pools");
        rejected(helper, () -> EncounterConfig.parse(new StringReader(json.replace("[25,25,25,25]", "[90,17,3,0]"))));
        rejected(helper, () -> EncounterConfig.parse(new StringReader(json.replace(":swift", ":brutal"))));
        rejected(helper, () -> EncounterConfig.parse(new StringReader(json.replace(":swift", ":unknown"))));
        rejected(helper, () -> EncounterConfig.parse(new StringReader(json.replace("\"modifiers\":0", "\"modifiers\":1"))));
        for (int invalid : new int[]{0, 4}) {
            rejected(helper, () -> defenseConfig(json, DungeonEffects.ARMORED, invalid));
        }
        rejected(helper, () -> defenseConfig(json, DungeonEffects.SWIFT, 2));
        for (var invalid : List.of("null", "[]", "[70,30]", "[70,25,5,0]", "[70,25,4]", "[-1,96,5]",
                "[70.5,24.5,5]", "[\"70\",25,5]", "[false,95,5]")) {
            rejected(helper, () -> EncounterConfig.parse(new StringReader(json.replace("[70,25,5]", invalid))));
        }
        try (var empty = new MultiPackResourceManager(PackType.SERVER_DATA, List.of())) {
            rejected(helper, () -> source.get(empty));
            rejected(helper, () -> source.get(empty));
        }
        helper.assertTrue(source.get(resources).equals(config), "Valid resource replacement must recover after missing config");
        helper.succeed();
    }

    public static void globalStrengths(GameTestHelper helper) {
        var level = helper.getLevel();
        var json = singleOffense(helper, DungeonEffects.BRUTAL);
        var config = EncounterConfig.parse(new StringReader(json));
        var legacy = EncounterConfig.parse(new StringReader(json.replace("\"strength_weights\":[70,25,5],", "")));
        var multiple = EncounterConfig.parse(new StringReader(json.replace(":brutal", ":shielded").replace(":swift", ":grounded")));
        var fixed = defenseConfig(json.replace("[70,25,5]", "[0,0,100]")
                .replace("\"wayward_realms_mob_combat:brutal\"", "{\"effect\":\"wayward_realms_mob_combat:brutal\",\"strength\":1}"),
                DungeonEffects.ARMORED, 1);
        var probe = new Zombie(EntityTypes.ZOMBIE, level);
        var covered = new java.util.BitSet(100);
        for (int seed = 0; seed < 10000 && covered.cardinality() < 100; seed++) {
            var expected = RandomSource.create(seed);
            for (int slot = 0; slot < 3; slot++) expected.nextInt(1);
            int roll = expected.nextInt(100);
            if (covered.get(roll)) continue;
            covered.set(roll);
            probe.getRandom().setSeed(seed);
            var rolled = config.choose(3, probe);
            int second = expected.nextInt(100);
            helper.assertTrue(rolled.get(0).getAmplifier() == amplifier(roll) && rolled.get(1).getAmplifier() == amplifier(second)
                            && rolled.get(2).getAmplifier() == 0,
                    "Brutal and Armored must roll independently; Swift remains untiered at " + roll);
            probe.getRandom().setSeed(seed);
            var independent = multiple.choose(3, probe);
            helper.assertTrue(independent.get(0).getAmplifier() == amplifier(roll)
                            && independent.get(1).getAmplifier() == amplifier(second)
                            && independent.get(2).getAmplifier() == amplifier(expected.nextInt(100)),
                    "Each selected defense must draw its own global strength");
            for (var unweighted : List.of(legacy, fixed)) {
                probe.getRandom().setSeed(seed);
                helper.assertTrue(unweighted.choose(3, probe).stream().allMatch(effect -> effect.getAmplifier() == 0)
                                && probe.getRandom().nextInt(100) == roll,
                        "Legacy and explicit I must not consume strength rolls");
            }
        }
        helper.assertTrue(covered.cardinality() == 100, "Expected all 100 percentile buckets");

        // Force each rank in every difficulty, including Champion in I where its default weight is zero.
        for (int index = 0; index < 4; index++) {
            var root = JsonParser.parseString(json.replace(":brutal", ":shielded")).getAsJsonObject();
            for (var row : root.getAsJsonArray("weights")) {
                for (int i = 0; i < 4; i++) row.getAsJsonArray().set(i, new com.google.gson.JsonPrimitive(i == index ? 100 : 0));
            }
            var forced = EncounterConfig.parse(new StringReader(root.toString()));
            for (int difficulty = 1; difficulty <= 5; difficulty++) {
                for (int boundary : new int[]{0, 69, 70, 94, 95, 99}) {
                    var mob = new Zombie(EntityTypes.ZOMBIE, level);
                    mob.getRandom().setSeed(seedForStrength(index, boundary));
                    rank(mob).markExecuteSummon(level.getGameTime());
                    DungeonEncounters.enroll(mob, difficulty, forced);
                    var restored = new Zombie(EntityTypes.ZOMBIE, level);
                    restored.restoreFrom(mob);
                    helper.assertTrue(rank(restored).name().equals(config.tiers().get(index).name())
                                    && restored.getActiveEffects().size() == index, "Rank and slot counts must remain unchanged");
                    if (index == 0) continue;
                    var defense = index == 3 || DungeonEffects.SHIELDED.active(restored)
                            ? DungeonEffects.SHIELDED : DungeonEffects.ARMORED;
                    var holder = BuiltInRegistries.MOB_EFFECT.get(defense.id).orElseThrow();
                    helper.assertTrue(restored.getEffect(holder).getAmplifier() == amplifier(boundary)
                                    && restored.getEffect(holder).getAmplifier() == mob.getEffect(holder).getAmplifier(),
                            "Tier/rank changed global strength or save rerolled: " + difficulty + "/" + index + "/" + boundary);
                }
            }
        }
        helper.succeed();
    }

    private static int amplifier(int roll) {
        return roll < 70 ? 0 : roll < 95 ? 1 : 2;
    }

    private static int seedForStrength(int slots, int boundary) {
        if (slots == 0) return 0;
        for (int seed = 0; seed < 10000; seed++) {
            var random = RandomSource.create(seed);
            random.nextInt(100);
            if (slots < 3) random.nextBoolean();
            for (int i = 0; i < slots; i++) random.nextInt(1);
            if (random.nextInt(100) == boundary) return seed;
        }
        throw new AssertionError("Could not reach percentile " + boundary);
    }

    private static EncounterConfig defenseConfig(String json, DungeonEffects defense, int strength) {
        String setting = "{\"effect\":\"" + defense.id + "\",\"strength\":" + strength + "}";
        return EncounterConfig.parse(new StringReader(json.replace("\"" + DungeonEffects.ARMORED.id + "\"", setting)
                .replace("[25,25,25,25]", "[0,0,0,100]")));
    }

    private static Zombie champion(GameTestHelper helper, EncounterConfig config, DungeonEffects defense, int strength) {
        var level = helper.getLevel();
        var mob = new Zombie(EntityTypes.ZOMBIE, level);
        mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
        rank(mob).markExecuteSummon(level.getGameTime());
        DungeonEncounters.enroll(mob, 1, config);
        var effect = mob.getEffect(BuiltInRegistries.MOB_EFFECT.get(defense.id).orElseThrow());
        helper.assertTrue(mob.getMaxHealth() == 80 && effect != null && effect.getAmplifier() == strength - 1
                        && effect.showIcon() && effect.isInfiniteDuration(), "Wrong defense strength " + defense + " " + strength);
        return mob;
    }

    public static void armorAndShield(GameTestHelper helper) {
        var level = helper.getLevel();
        var json = packJson(helper);
        for (int strength = 1; strength <= 3; strength++) {
            var armor = defenseConfig(json, DungeonEffects.ARMORED, strength);
            var armored = champion(helper, armor, DungeonEffects.ARMORED, strength);
            var restored = new Zombie(EntityTypes.ZOMBIE, level);
            restored.restoreFrom(armored);
            helper.assertTrue(restored.getAttributeValue(Attributes.ARMOR) == 2 + 2 * strength,
                    "Armored must give exactly 4/6/8 after save/load");
            restored.removeEffect(BuiltInRegistries.MOB_EFFECT.get(DungeonEffects.ARMORED.id).orElseThrow());
            helper.assertTrue(restored.getAttributeValue(Attributes.ARMOR) == 0, "Armor must disappear with its effect");

            var shield = defenseConfig(json, DungeonEffects.SHIELDED, strength);
            var mob = champion(helper, shield, DungeonEffects.SHIELDED, strength);
            int buffer = 4 + 8 * strength;
            helper.assertTrue(mob.getAbsorptionAmount() == buffer && mob.getMaxAbsorption() == buffer,
                    "Shielded must grant exactly 12/20/28 on 80 rank-scaled health");
            mob.hurtServer(level, level.damageSources().generic(), 5);
            helper.assertTrue(mob.getHealth() == 80 && mob.getAbsorptionAmount() == buffer - 5,
                    "Incoming damage must consume native absorption before health");
            var effect = BuiltInRegistries.MOB_EFFECT.get(DungeonEffects.SHIELDED.id).orElseThrow();
            mob.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, strength - 1));
            var loaded = new Zombie(EntityTypes.ZOMBIE, level);
            loaded.restoreFrom(mob);
            helper.assertTrue(loaded.getMaxAbsorption() == buffer && loaded.getAbsorptionAmount() == buffer - 5
                            && loaded.getEffect(effect).getAmplifier() == strength - 1,
                    "Refresh and reload must not refill or stack Shielded");
            loaded.invulnerableTime = 0;
            loaded.hurtServer(level, level.damageSources().generic(), buffer);
            helper.assertTrue(loaded.getAbsorptionAmount() == 0 && loaded.getHealth() == 75,
                    "Breaking the shield must spill only the remaining damage into health");
            var depleted = new Zombie(EntityTypes.ZOMBIE, level);
            depleted.restoreFrom(loaded);
            depleted.tick();
            helper.assertTrue(depleted.getAbsorptionAmount() == 0, "Spent shield cannot refill on load or tick");
            depleted.removeEffect(effect);
            helper.assertTrue(depleted.getMaxAbsorption() == 0, "Removing Shielded must remove the capacity bonus");
        }
        helper.succeed();
    }

    public static void resistances(GameTestHelper helper) {
        var level = helper.getLevel();
        var json = packJson(helper);
        for (int strength = 1; strength <= 3; strength++) {
            var kind = DungeonEffects.GROUNDED;
            var config = defenseConfig(json, kind, strength);
            var mob = champion(helper, config, kind, strength);
            var attribute = mob.getAttribute(Attributes.FOLLOW_RANGE);
            rank(mob).updateBonuses(mob, config);
            helper.assertTrue(attribute.getModifier(kind.id).amount() == 25 * strength,
                    "Expected exactly one additive configured attribute modifier");
            mob.hurtServer(level, level.damageSources().lightningBolt(), 8);
            helper.assertTrue(mob.getHealth() == 72, "No independent elemental mitigation is allowed");
            mob.removeEffect(BuiltInRegistries.MOB_EFFECT.get(kind.id).orElseThrow());
            rank(mob).updateBonuses(mob, config);
            helper.assertTrue(attribute.getModifier(kind.id) == null, "Resistance outlived effect");
        }
        helper.succeed();
    }

    private static void verifyDamage(GameTestHelper helper, Mob attacker, double multiplier) {
        var level = helper.getLevel();
        var victim = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        float before = victim.getHealth();
        victim.hurtServer(level, level.damageSources().mobAttack(attacker), 8);
        helper.assertTrue(Math.abs(before - victim.getHealth() - 8 * multiplier) < 0.001,
                "Wrong rank or active Brutal damage scaling: " + (before - victim.getHealth()));
        var rangedVictim = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        var arrow = EntityTypes.ARROW.create(level, EntitySpawnReason.COMMAND);
        rangedVictim.hurtServer(level, level.damageSources().arrow(arrow, attacker), 8);
        helper.assertTrue(Math.abs(before - rangedVictim.getHealth() - 8 * multiplier) < 0.001,
                "Owned projectile damage must use the same rank and active Brutal multiplier");
    }

    private static DungeonRank rank(Mob mob) {
        return ((Combatant) mob).waywardDungeonRank();
    }

    private static long seedFor(EncounterConfig config, int index) {
        for (int i = 0; i < 10000; i++) {
            if (config.roll(5, RandomSource.create(i)).equals(config.tiers().get(index))) return i;
        }
        throw new AssertionError("Rank not reachable for difficulty V");
    }

    private static void rejected(GameTestHelper helper, Runnable operation) {
        try {
            operation.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        helper.fail("Expected invalid enrollment/configuration to be rejected");
    }
}
