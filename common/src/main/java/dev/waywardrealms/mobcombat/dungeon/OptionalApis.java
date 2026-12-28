package dev.waywardrealms.mobcombat.dungeon;

import dev.waywardrealms.mobcombat.MobCombat;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

final class OptionalApis {
    private static final String SKILLS = "com.scryhat.entityskills.EntitySkills";
    private static final Method DRAIN = find("dev.scryhat.skillgems.api.EnergyApi", "drain", double.class,
            ServerPlayer.class, double.class);
    private static final Method IGNITE = find("com.scryhat.damagetypes.Burning", "ignite", boolean.class,
            LivingEntity.class, Entity.class, float.class, float.class);
    private static final Method DURATION = query("duration", int.class);
    private static final Method RANGE = query("range", float.class);
    private static final Method ANGLE = query("angle", float.class);
    private static final Method WINDUP = query("windup", int.class);
    private static final Method RECOVERY = query("recovery", int.class);
    private static final Method WARN = find(SKILLS, "warn", boolean.class,
            LivingEntity.class, Identifier.class, int.class, float.class);
    private static final Method CLEAR = find(SKILLS, "clear", void.class, LivingEntity.class);
    private static final Method CAST = find(SKILLS, "cast", boolean.class, LivingEntity.class, Identifier.class,
            LivingEntity.class, double.class, float.class, Predicate.class);
    private static final Method SWEEP = find(SKILLS, "sweep", boolean.class, LivingEntity.class, Identifier.class,
            double.class, BooleanSupplier.class, Predicate.class);

    private OptionalApis() {}

    private record Extra(Object kind, Method method) {}
    private static final Map<Identifier, Extra> EXTRAS = extras();

    private static Map<Identifier, Extra> extras() {
        try {
            var type = Class.forName("com.scryhat.damagetypes.DamageKind");
            var id = type.getMethod("id");
            var method = type.getMethod("extra", ServerLevel.class, Entity.class);
            var result = new HashMap<Identifier, Extra>();
            for (var kind : type.getEnumConstants()) {
                result.put(Identifier.fromNamespaceAndPath("damagetypes", id.invoke(kind) + "_attack"), new Extra(kind, method));
            }
            return Map.copyOf(result);
        } catch (ClassNotFoundException absent) {
            return Map.of();
        } catch (ReflectiveOperationException | LinkageError incompatible) {
            MobCombat.LOGGER.warn("Incompatible extra damage API", incompatible);
            return Map.of();
        }
    }

    static boolean hasExtra(Identifier type) { return EXTRAS.containsKey(type); }
    static DamageSource extra(Identifier type, ServerLevel level, Mob attacker) {
        var extra = EXTRAS.get(type);
        try {
            return (DamageSource) extra.method.invoke(extra.kind, level, attacker);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Failed to construct extra damage source " + type, failure);
        }
    }

    static boolean hasIgnite() { return IGNITE != null; }
    static boolean ignite(LivingEntity target, Mob attacker, float dps, float seconds) {
        return (boolean) call(IGNITE, target, attacker, dps, seconds);
    }

    private static Method query(String name, Class<?> result) {
        return find(SKILLS, name, result, LivingEntity.class, Identifier.class);
    }

    private static Method find(String type, String name, Class<?> result, Class<?>... params) {
        try {
            var api = Class.forName(type, false, OptionalApis.class.getClassLoader());
            var method = api.getMethod(name, params);
            if (method.getReturnType() != result || !Modifier.isStatic(method.getModifiers())) {
                throw new NoSuchMethodException(method.toString());
            }
            return method;
        } catch (ClassNotFoundException absent) {
            return null;
        } catch (NoSuchMethodException | LinkageError incompatible) {
            MobCombat.LOGGER.warn("Incompatible optional API {}.{}", type, name, incompatible);
            return null;
        }
    }

    private static Object call(Method method, Object... args) {
        try {
            return method.invoke(null, args);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Optional provider failed: " + method, failure);
        }
    }

    static boolean hasEnergy() { return DRAIN != null; }

    static boolean drain(LivingEntity victim, int strength) {
        if (DRAIN == null || !(victim instanceof ServerPlayer player)) return false;
        double amount = switch (strength) {
            case 1 -> 3;
            case 2 -> 5;
            case 3 -> 8;
            default -> throw new IllegalArgumentException("Invalid strength " + strength);
        };
        return (double) call(DRAIN, player, amount) > 0;
    }

    static boolean hasSkills() {
        return DURATION != null && RANGE != null && ANGLE != null && WINDUP != null && RECOVERY != null
                && CAST != null && SWEEP != null && WARN != null && CLEAR != null;
    }

    static int duration(Mob mob, Identifier id) { return (int) call(DURATION, mob, id); }
    static int windup(Mob mob, Identifier id) { return (int) call(WINDUP, mob, id); }
    static int recovery(Mob mob, Identifier id) { return (int) call(RECOVERY, mob, id); }
    static float range(Mob mob, Identifier id) { return (float) call(RANGE, mob, id); }
    static float angle(Mob mob, Identifier id) { return (float) call(ANGLE, mob, id); }
    static boolean warn(Mob mob, Identifier id, int ticks, float range) {
        return (boolean) call(WARN, mob, id, ticks, range);
    }
    static void clear(Mob mob) { call(CLEAR, mob); }
    static boolean sweep(Mob mob, Identifier id, double power, BooleanSupplier active, Predicate<LivingEntity> filter) {
        return (boolean) call(SWEEP, mob, id, power, active, filter);
    }
    static boolean cast(Mob mob, Identifier id, LivingEntity target, double power, float range,
                        Predicate<LivingEntity> filter) {
        return (boolean) call(CAST, mob, id, target, power, range, filter);
    }
}
