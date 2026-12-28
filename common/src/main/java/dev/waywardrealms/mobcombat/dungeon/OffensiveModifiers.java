package dev.waywardrealms.mobcombat.dungeon;

import dev.waywardrealms.mobcombat.MobCombat;
import dev.waywardrealms.mobcombat.Combatant;
import java.util.EnumMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;

public final class OffensiveModifiers {
    private static final int COOLDOWN = 60;
    private static final TagKey<DamageType> PHYSICAL = TagKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(MobCombat.ID, "physical"));

    private OffensiveModifiers() {}

    static boolean eligible(DungeonEffects kind, Mob mob) {
        return switch (kind) {
            case FRENZIED -> MobCombat.manages(mob);
            case CRUSHING -> false;
            case DRAINING -> OptionalApis.hasEnergy();
            default -> true;
        };
    }

    public static float damage(Mob attacker, LivingEntity victim, DamageSource source, float amount) {
        var rank = ((Combatant) attacker).waywardDungeonRank();
        if (Payload.secondary() || (!rank.enrolled() && attacker.getActiveEffects().isEmpty())
                || !directAttack(attacker, source)) return amount;
        amount *= rank.damage();
        if (attacker.getActiveEffects().isEmpty()) return amount;
        int brutal = DungeonEffects.BRUTAL.strength(attacker);
        if (brutal > 0 && physical(attacker, source)) amount *= 1 + 0.1F * brutal;
        if (victim.getHealth() < victim.getMaxHealth() * 0.3F) {
            amount *= 1 + 0.25F * DungeonEffects.EXECUTIONER.strength(attacker);
        }
        return amount;
    }

    private static boolean physical(Mob attacker, DamageSource source) {
        if (attacker.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).get(PHYSICAL).isPresent()) {
            return source.is(PHYSICAL);
        }
        // Packs predating the physical tag still have saved Brutal mobs.
        return source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)
                || source.is(DamageTypes.ARROW) || source.is(DamageTypes.TRIDENT);
    }

    public static boolean isHit(DamageSource source, LivingEntity victim) {
        return !Payload.secondary() && source.getEntity() instanceof Mob attacker && victim != attacker && victim.isAlive()
                && !attacker.isAlliedTo(victim) && directAttack(attacker, source);
    }

    private static boolean directAttack(Mob attacker, DamageSource source) {
        return !source.is(DamageTypes.THORNS) && (source.getDirectEntity() instanceof Projectile
                || source.getDirectEntity() == attacker && physical(attacker, source));
    }

    // Owned by the victim, not the attacker: alternating mobs cannot bypass a target's cooldown.
    public static final class Cooldowns {
        private final EnumMap<DungeonEffects, Long> next = new EnumMap<>(DungeonEffects.class);

        public void hit(ServerLevel level, Mob attacker, LivingEntity target) {
            long now = level.getGameTime();
            for (var effect : attacker.getActiveEffects()) {
                if (!(effect.getEffect().value() instanceof DungeonEffects.Offensive offensive)) continue;
                var kind = offensive.kind;
                if (now < next.getOrDefault(kind, Long.MIN_VALUE)) continue;
                int strength = Math.min(3, effect.getAmplifier() + 1);
                boolean applied = switch (kind) {
                    case DRAINING -> OptionalApis.drain(target, strength);
                    case VENOMOUS, INCENDIARY, GLACIAL, ELECTRIFYING -> {
                        var config = EncounterConfig.current(level);
                        var payload = config == null ? null : config.payloads().get(kind.id);
                        yield payload != null && payload.apply(level, attacker, target, strength);
                    }
                    default -> false;
                };
                if (applied) next.put(kind, now + COOLDOWN);
            }
        }
    }
}
