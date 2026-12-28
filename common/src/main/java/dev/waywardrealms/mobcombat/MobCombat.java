package dev.waywardrealms.mobcombat;

import com.mojang.logging.LogUtils;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;

public final class MobCombat {
    public static final String ID = "wayward_realms_mob_combat";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final TagKey<EntityType<?>> HUMANOID_MELEE =
            TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(ID, "humanoid_melee"));
    private static CombatConfig configuration = new CombatConfig(false, 20, java.util.Map.of());
    private static Consumer<Mob> synchronizer = mob -> {
        throw new IllegalStateException("Mob combat networking was not initialized");
    };

    private MobCombat() {}

    public static void initialize(Path configDirectory, Consumer<Mob> sync) {
        synchronizer = sync;
        configuration = CombatConfig.load(configDirectory);
        LOGGER.info("Wayward Realms Mob Combat: adult zombie/piglin baseline and tagged sword humanoids; normal weapon cooldown scaled by intrinsic mob speed; enabled={}", configuration.enabled());
    }

    public static CombatConfig config() {
        return configuration;
    }

    public static void synchronize(Mob mob) {
        synchronizer.accept(mob);
    }

    public static boolean manages(Mob mob) {
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        boolean baseline = !mob.isBaby() && (type.equals("minecraft:zombie") || type.equals("minecraft:piglin"));
        boolean swordHumanoid = mob.is(HUMANOID_MELEE) && SwordAttacks.eligible(mob);
        return configuration.enabled() && (baseline || swordHumanoid)
                && !mob.isPassenger() && !mob.isInWater() && !mob.isUsingItem()
                && !mob.isHolding(mob::canUseNonMeleeWeapon);
    }

    public static LivingEntity currentTarget(Mob mob) {
        LivingEntity target = mob.getTarget();
        return target != null ? target : mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                ? mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) : null;
    }

    public static boolean eligibleTarget(Mob mob, LivingEntity target) {
        return target != null && target != mob && target.isAlive() && !target.isSpectator()
                && !target.isInvulnerable() && !mob.isAlliedTo(target)
                && (target.getType() != mob.getType())
                && !(target instanceof Player player && player.isCreative())
                && mob.canAttack(target);
    }
}
