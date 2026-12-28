package dev.waywardrealms.mobcombat.test;

import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.MobCombat;
import dev.waywardrealms.mobcombat.WeaponCadence;
import dev.waywardrealms.mobcombat.dungeon.DungeonEffects;
import dev.waywardrealms.mobcombat.dungeon.DungeonEncounters;
import dev.waywardrealms.mobcombat.dungeon.EncounterConfig;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;

public final class OffenseScenarios {
    private OffenseScenarios() {}

    private static Zombie attacker(ServerLevel level, DungeonEffects kind, int strength) {
        var mob = new Zombie(EntityTypes.ZOMBIE, level);
        var effect = BuiltInRegistries.MOB_EFFECT.get(kind.id).orElseThrow();
        mob.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, strength - 1));
        return mob;
    }

    public static void damageAndCadence(GameTestHelper helper) {
        var level = helper.getLevel();
        var sources = level.damageSources();
        for (int tier = 1; tier <= 3; tier++) {
            var brutal = attacker(level, DungeonEffects.BRUTAL, tier);
            var arrow = EntityTypes.ARROW.create(level, EntitySpawnReason.COMMAND);
            damage(helper, sources.mobAttack(brutal), 20, 2 + 0.2F * tier);
            damage(helper, sources.arrow(arrow, brutal), 20, 2 + 0.2F * tier);
            damage(helper, sources.indirectMagic(brutal, brutal), 20, 2);
            damage(helper, sources.thorns(brutal), 20, 2);
            var executioner = attacker(level, DungeonEffects.EXECUTIONER, tier);
            damage(helper, sources.mobAttack(executioner), 6, 2);
            damage(helper, sources.mobAttack(executioner), 5, 2 + 0.5F * tier);
            var frenzy = attacker(level, DungeonEffects.FRENZIED, tier);
            helper.assertTrue(WeaponCadence.interval(frenzy, MobCombat.config()) == 18 - tier,
                    "Frenzied must speed up the full managed attack cycle exactly once");
        }
        helper.succeed();
    }

    private static void damage(GameTestHelper helper, DamageSource source, float initial, float expected) {
        var target = new Villager(EntityTypes.VILLAGER, helper.getLevel());
        target.setHealth(initial);
        target.hurtServer(helper.getLevel(), source, 2);
        helper.assertTrue(Math.abs(initial - target.getHealth() - expected) < 0.0001,
                "Expected " + expected + " damage from " + source + " at " + initial + " HP; got " + (initial - target.getHealth()));
    }

    public static void poisonAndCooldown(GameTestHelper helper) {
        var level = helper.getLevel();
        for (int tier = 1; tier <= 3; tier++) {
            var attacker = attacker(level, DungeonEffects.VENOMOUS, tier);
            var victim = new Villager(EntityTypes.VILLAGER, level);
            var hit = level.damageSources().mobAttack(attacker);
            victim.hurtServer(level, hit, 1);
            var poison = victim.getEffect(MobEffects.POISON);
            helper.assertTrue(poison != null && poison.getDuration() == 20 + 20 * tier && poison.getAmplifier() == 0,
                    "The configured payload must control duration and amplifier independently");
            victim.removeEffect(MobEffects.POISON);
            var other = new Villager(EntityTypes.VILLAGER, level);
            other.hurtServer(level, hit, 1);
            helper.assertTrue(other.hasEffect(MobEffects.POISON), "Another victim has a separate cooldown");
            var blocked = new Villager(EntityTypes.VILLAGER, level) {
                @Override public float applyItemBlocking(ServerLevel server, DamageSource source, float damage) {
                    return damage / 2;
                }
            };
            blocked.hurtServer(level, hit, 2);
            helper.assertTrue(blocked.getHealth() == 19 && !blocked.hasEffect(MobEffects.POISON),
                    "Even a partial block must suppress on-hit effects");
            var otherHit = level.damageSources().mobAttack(attacker(level, DungeonEffects.VENOMOUS, tier));
            helper.runAfterDelay(59, () -> {
                victim.invulnerableTime = 0;
                victim.hurtServer(level, otherHit, 1);
                helper.assertFalse(victim.hasEffect(MobEffects.POISON), "Changing attackers must not bypass the target cooldown");
            });
            helper.runAfterDelay(60, () -> {
                victim.invulnerableTime = 0;
                victim.hurtServer(level, hit, 1);
                helper.assertTrue(victim.hasEffect(MobEffects.POISON), "Target must be eligible exactly at tick 60");
            });
        }
        helper.runAfterDelay(61, helper::succeed);
    }

    public static void eligiblePools(GameTestHelper helper) {
        var level = helper.getLevel();
        var pack = new EncounterConfig.Source().get(level.getServer().getResourceManager());
        var zombie = new Zombie(EntityTypes.ZOMBIE, level);
        var skeleton = EntityTypes.SKELETON.create(level, EntitySpawnReason.COMMAND);
        for (Mob mob : List.of(zombie, skeleton)) {
            var seen = EnumSet.noneOf(DungeonEffects.class);
            for (int seed = 0; seed < 300; seed++) {
                mob.getRandom().setSeed(seed * 7919L);
                var selection = pack.choose(3, mob).getFirst();
                for (var effect : DungeonEffects.values()) {
                    if (selection.getEffect().is(effect.id)) seen.add(effect);
                }
            }
            helper.assertTrue(seen.containsAll(List.of(DungeonEffects.BRUTAL, DungeonEffects.EXECUTIONER, DungeonEffects.VENOMOUS)),
                    "Default offensive effects missing: " + seen);
            helper.assertTrue(seen.contains(DungeonEffects.FRENZIED) == (mob == zombie),
                    "Only supported melee routes may roll Frenzied: " + seen);
            helper.assertFalse(seen.contains(DungeonEffects.CRUSHING), "No shield Energy cost provider");
            if (!Boolean.getBoolean("mobcombat.testSkills")) {
                helper.assertFalse(seen.contains(DungeonEffects.GLACIAL) || seen.contains(DungeonEffects.ELECTRIFYING)
                                || seen.contains(DungeonEffects.INCENDIARY) || seen.contains(DungeonEffects.DRAINING),
                        "Unavailable provider modifiers must not enter rolls");
            } else {
                helper.assertTrue(seen.containsAll(List.of(DungeonEffects.GLACIAL, DungeonEffects.ELECTRIFYING,
                        DungeonEffects.INCENDIARY, DungeonEffects.DRAINING)), "Missing optional modifiers: " + seen);
            }
        }
        var state = ((Combatant) zombie).waywardDungeonRank();
        state.markExecuteSummon(level.getGameTime());
        DungeonEncounters.enroll(zombie, 1, pack);
        helper.assertTrue(state.enrolled(), "Updated real pack must enroll eligible zombies");
        if (Boolean.getBoolean("mobcombat.testSkills")) {
            extraHits(helper);
            drain(helper);
        }
        helper.succeed();
    }

    private static void extraHits(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var kind : List.of(DungeonEffects.GLACIAL, DungeonEffects.ELECTRIFYING)) {
            for (int tier = 1; tier <= 3; tier++) {
                var mob = attacker(level, kind, tier);
                var hits = new java.util.ArrayList<Float>();
                var victim = new Villager(EntityTypes.VILLAGER, level) {
                    @Override public boolean hurtServer(ServerLevel world, DamageSource source, float damage) {
                        hits.add(damage);
                        return super.hurtServer(world, source, damage);
                    }
                };
                victim.hurtServer(level, level.damageSources().mobAttack(mob), 1);
                helper.assertTrue(hits.equals(List.of(1F, (float) tier)) && victim.getHealth() < 19,
                        "Expected one physical and one provider hit for " + kind + " " + tier + ", got " + hits);
            }
        }
        for (int tier = 1; tier <= 3; tier++) {
            var mob = attacker(level, DungeonEffects.INCENDIARY, tier);
            var target = new Villager(EntityTypes.VILLAGER, level);
            target.hurtServer(level, level.damageSources().mobAttack(mob), 1);
            helper.assertTrue(target.getRemainingFireTicks() == (tier == 1 ? 40 : 60), "Unexpected ignite duration");
        }
    }

    @SuppressWarnings("removal")
    private static void drain(GameTestHelper helper) {
        var level = helper.getLevel();
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new io.netty.channel.embedded.EmbeddedChannel(connection);
        try {
            var api = Class.forName("dev.scryhat.skillgems.api.EnergyApi");
            var current = api.getMethod("current", ServerPlayer.class);
            for (int tier = 1; tier <= 3; tier++) {
                var player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
                player.connection = new ServerGamePacketListenerImpl(level.getServer(), connection, player,
                        CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
                    @Override public void send(Packet<?> packet) {}
                    @Override public boolean hasClientLoaded() { return true; }
                };
                double before = (double) current.invoke(null, player);
                var source = level.damageSources().mobAttack(attacker(level, DungeonEffects.DRAINING, tier));
                helper.assertTrue(player.hurtServer(level, source, 1), "Unlocked mock player must receive a real hit");
                double expected = before - List.of(3, 5, 8).get(tier - 1);
                helper.assertTrue((double) current.invoke(null, player) == expected,
                        "Wrong native Energy drain for tier " + tier + ": " + current.invoke(null, player));
                player.invulnerableTime = 0;
                player.hurtServer(level, source, 1);
                helper.assertTrue((double) current.invoke(null, player) == expected, "Draining bypassed target cooldown");
            }
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError("Skill Gems Energy contract missing", ex);
        } finally {
            channel.finishAndReleaseAll();
        }
    }
}
