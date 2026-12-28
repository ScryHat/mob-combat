package dev.waywardrealms.mobcombat.dungeon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import static dev.waywardrealms.mobcombat.dungeon.EncounterConfig.*;

/** A validated, registry-addressed payload. No class or method names come from data. */
public record Payload(Damage damage, List<Status> effects, Ignite ignite, Identifier resistance, boolean optional) {
    public record Damage(Identifier type, Values amount, boolean extra) {}
    public record Status(Identifier effect, Values duration, Values amplifier) {}
    public record Ignite(Values dps, Values seconds) {}
    public record Values(float first, float second, float third) {
        float at(int tier) { return tier == 1 ? first : tier == 2 ? second : third; }
    }

    private static final ScopedValue<Boolean> SECONDARY = ScopedValue.newInstance();
    public static boolean secondary() { return SECONDARY.isBound(); }

    private static Values values(JsonElement input, double min, int max, boolean integral) {
        var row = new ArrayList<Float>();
        for (var value : input.isJsonArray() ? array(input, 3) : List.of(input)) {
            double parsed = number(value, min, max);
            if (integral && parsed != Math.rint(parsed)) throw new IllegalArgumentException("Expected integer " + value);
            row.add((float) parsed);
        }
        return row.size() == 1 ? new Values(row.getFirst(), row.getFirst(), row.getFirst())
                : new Values(row.getFirst(), row.get(1), row.getLast());
    }

    static Payload parse(JsonObject data, boolean defaultOptional) {
        fields(data, Set.of(), Set.of("damage", "on_hit", "ignite", "resistance_attribute", "optional"));
        var optional = bool(data, "optional", defaultOptional);
        Damage damage = null;
        if (data.has("damage")) {
            var hit = fields(data.get("damage"), Set.of("type", "amount"), Set.of("extra"));
            damage = new Damage(id(hit.get("type")), values(hit.get("amount"), Float.MIN_VALUE, 100000, false),
                    bool(hit, "extra", false));
        }
        var effects = new ArrayList<Status>();
        if (data.has("on_hit")) {
            if (!data.get("on_hit").isJsonArray()) throw new IllegalArgumentException("Expected on_hit array");
            for (var entry : data.getAsJsonArray("on_hit")) {
                var status = fields(entry, Set.of("effect", "duration_ticks", "amplifier"), Set.of());
                var effect = id(status.get("effect"));
                if (effects.stream().anyMatch(previous -> previous.effect().equals(effect))) {
                    throw new IllegalArgumentException("Duplicate on_hit effect " + effect);
                }
                effects.add(new Status(effect, values(status.get("duration_ticks"), 1, 72000, true),
                        values(status.get("amplifier"), 0, 255, true)));
            }
        }
        Ignite ignite = null;
        if (data.has("ignite")) {
            var fire = fields(data.get("ignite"), Set.of("damage_per_second", "seconds"), Set.of());
            ignite = new Ignite(values(fire.get("damage_per_second"), Float.MIN_VALUE, 10000, false),
                    values(fire.get("seconds"), Float.MIN_VALUE, 3600, false));
        }
        Identifier resistance = data.has("resistance_attribute") ? id(data.get("resistance_attribute")) : null;
        boolean active = damage != null || ignite != null || !effects.isEmpty();
        if (active == (resistance != null)) throw new IllegalArgumentException("Expected hit payload or resistance attribute");
        return new Payload(damage, List.copyOf(effects), ignite, resistance, optional);
    }

    boolean supported(ServerLevel level) {
        if (resistance != null) return BuiltInRegistries.ATTRIBUTE.get(resistance).isPresent();
        if (damage != null && (level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).get(damage.type).isEmpty()
                || damage.extra && !OptionalApis.hasExtra(damage.type))) return false;
        return (ignite == null || OptionalApis.hasIgnite())
                && effects.stream().allMatch(status -> BuiltInRegistries.MOB_EFFECT.get(status.effect).isPresent());
    }

    boolean eligible(Mob mob) {
        return supported((ServerLevel) mob.level()) && (resistance == null ||
                mob.getAttribute(BuiltInRegistries.ATTRIBUTE.get(resistance).orElseThrow()) != null);
    }

    public boolean apply(ServerLevel level, Mob attacker, LivingEntity target, int tier) {
        if (!supported(level) || resistance != null || !target.isAlive() || attacker == target
                || attacker.isAlliedTo(target)) return false;
        return ScopedValue.where(SECONDARY, true).call(() -> {
            boolean applied = false;
            if (damage != null) {
                var source = damage.extra ? OptionalApis.extra(damage.type, level, attacker)
                        : new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                                .get(damage.type).orElseThrow(), attacker);
                float before = target.getHealth() + target.getAbsorptionAmount();
                if (!target.hurtServer(level, source, damage.amount.at(tier))
                        || target.getHealth() + target.getAbsorptionAmount() >= before) return false;
                applied = true;
            }
            if (!target.isAlive()) return applied;
            if (ignite != null) applied |= OptionalApis.ignite(target, attacker, ignite.dps.at(tier), ignite.seconds.at(tier));
            for (var status : effects) {
                var effect = BuiltInRegistries.MOB_EFFECT.get(status.effect).orElseThrow();
                applied |= target.addEffect(new MobEffectInstance(effect,
                        (int) status.duration.at(tier), (int) status.amplifier.at(tier)), attacker);
            }
            return applied;
        });
    }
}
