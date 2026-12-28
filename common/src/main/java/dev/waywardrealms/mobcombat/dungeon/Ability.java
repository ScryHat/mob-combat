package dev.waywardrealms.mobcombat.dungeon;

import com.google.gson.JsonElement;
import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.MobCombat;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/** One explicitly bound encounter ability. Only the provider executes a skill. */
public record Ability(Identifier id, Identifier skill, Payload nova, float radius, double power,
                      int windup, int cooldown, boolean optional) {
    static Ability parse(JsonElement entry) {
        var data = EncounterConfig.fields(entry, Set.of("id", "action", "cooldown_ticks"),
                Set.of("optional", "skill", "power", "windup_ticks", "radius_blocks", "damage", "on_hit", "ignite"));
        var id = EncounterConfig.id(data.get("id"));
        int cooldown = EncounterConfig.integer(data.get("cooldown_ticks"), 72000);
        if (cooldown < 1) throw new IllegalArgumentException("Zero cooldown for " + id);
        boolean optional = EncounterConfig.bool(data, "optional", false);
        int windup = data.has("windup_ticks") ? EncounterConfig.integer(data.get("windup_ticks"), 1200) : 0;
        if (!data.get("action").isJsonPrimitive()) throw new IllegalArgumentException("Invalid action " + id);
        return switch (data.get("action").getAsString()) {
            case "nova" -> {
                if (windup < 1 || !data.has("radius_blocks") || data.has("skill") || data.has("power")) {
                    throw new IllegalArgumentException("Invalid nova " + id);
                }
                float radius = (float) EncounterConfig.number(data.get("radius_blocks"), 0.5, 16);
                var payload = data.deepCopy();
                for (String key : Set.of("id", "action", "cooldown_ticks", "windup_ticks", "radius_blocks")) payload.remove(key);
                yield new Ability(id, null, Payload.parse(payload, false), radius, 0, windup, cooldown, optional);
            }
            case "skill" -> {
                EncounterConfig.fields(data, Set.of("id", "action", "cooldown_ticks", "skill"),
                        Set.of("optional", "power", "windup_ticks"));
                double power = data.has("power") ? EncounterConfig.number(data.get("power"), 0, 100000) : 0;
                yield new Ability(id, EncounterConfig.id(data.get("skill")), null, 0, power, windup, cooldown, optional);
            }
            default -> throw new IllegalArgumentException("Unknown ability action " + id);
        };
    }

    public boolean supported(ServerLevel level) {
        return skill == null ? nova.supported(level) : OptionalApis.hasSkills();
    }

    public Cast prepare(Mob caster) {
        if (!supported((ServerLevel) caster.level())) return null;
        if (skill == null) return new Cast(this, radius, windup, 1, false, true);
        int duration = OptionalApis.duration(caster, skill);
        if (duration < 0) return null;
        float range = OptionalApis.range(caster, skill);
        if (!(range > 0 && range <= 64)) return null;
        int delay = OptionalApis.windup(caster, skill);
        int recovery = OptionalApis.recovery(caster, skill);
        boolean sweep = delay > 0 || recovery > 0;
        int ticks = sweep ? delay : windup > 0 ? windup : duration;
        if (ticks > 72000 || recovery > 72000) return null;
        return new Cast(this, range, Math.max(1, ticks), Math.max(1, recovery),
                sweep, !sweep && OptionalApis.angle(caster, skill) > 0);
    }

    public static boolean hostile(Mob caster, LivingEntity target) {
        return target != null && target.level() == caster.level() && MobCombat.eligibleTarget(caster, target)
                && (target == MobCombat.currentTarget(caster) || target instanceof Player && MobCombat.currentTarget(caster) instanceof Player
                    || target instanceof Mob other && MobCombat.currentTarget(other) == caster)
                && caster.hasLineOfSight(target);
    }

    public record Cast(Ability ability, float range, int delay, int recovery, boolean sweep, boolean area) {
        public boolean inRange(Mob mob, LivingEntity target) {
            return target != null && mob.distanceToSqr(target) <= range * range;
        }

        public boolean begin(Mob mob, BooleanSupplier active) {
            if (ability.skill == null) {
                ((Combatant) mob).waywardVisual(mob.level().getGameTime(), delay + recovery, delay,
                        Combatant.NOVA, false, mob.getYRot(), 0, range);
                return true;
            }
            if (sweep) return OptionalApis.sweep(mob, ability.skill, ability.power, active, victim -> hostile(mob, victim));
            return !area || OptionalApis.warn(mob, ability.skill, delay, range);
        }

        public void release(Mob mob, LivingEntity target) {
            if (sweep) return;
            if (ability.skill != null) {
                if (!OptionalApis.cast(mob, ability.skill, target, ability.power, range,
                        victim -> hostile(mob, victim) && inRange(mob, victim))) {
                    OptionalApis.clear(mob);
                }
                return;
            }
            var level = (ServerLevel) mob.level();
            for (var victim : level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(range),
                    candidate -> hostile(mob, candidate) && inRange(mob, candidate))) {
                ability.nova.apply(level, mob, victim, 1);
            }
        }

        public void interrupt(Mob mob) {
            if (ability.skill != null) OptionalApis.clear(mob);
        }
    }
}
