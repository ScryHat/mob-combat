package dev.waywardrealms.mobcombat;

import dev.waywardrealms.mobcombat.engine.AttackCycle;
import dev.waywardrealms.mobcombat.engine.AttackVolume;
import dev.waywardrealms.mobcombat.engine.Cadence;
import dev.waywardrealms.mobcombat.dungeon.Ability;
import dev.waywardrealms.mobcombat.dungeon.EncounterConfig;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class MobAttackState {
    private static final Identifier DAMAGE_SCALE = Identifier.fromNamespaceAndPath(MobCombat.ID, "attack_damage");
    private final AttackCycle cycle = new AttackCycle();
    private ItemStack weapon = ItemStack.EMPTY;
    private AttackProfile profile;
    private Ability.Cast cast;
    private LivingEntity intendedTarget;
    private UUID resolvingVictim;
    private float yaw;
    private float pitch;
    private int combo;
    private boolean invalidProfileReported;

    public boolean tryStart(Mob mob, LivingEntity target) {
        long now = mob.level().getGameTime();
        if (cast != null || !cycle.ready(now) || !MobCombat.eligibleTarget(mob, target) || !canAct(mob)) return false;
        if (tryAbility(mob)) return true;
        if (!cycle.ready(now)) return false;
        AttackProfile next;
        int duration;
        try {
            next = AttackProfile.forMob(mob, combo);
            duration = WeaponCadence.interval(mob, MobCombat.config());
        } catch (IllegalArgumentException exception) {
            reportInvalid(mob, exception);
            return false;
        }
        if (!withinReach(mob, target, next.reach()) || !mob.getSensing().hasLineOfSight(target)) return false;
        next = SwordAttacks.forCommittedStart(mob, next);
        if (next.heavy()) duration *= 2;
        boolean telegraph = next.heavy() && mob.getType() == EntityTypes.ZOMBIE;
        if (telegraph) duration *= 2;
        invalidProfileReported = false;
        Vec3 aim = target.getBoundingBox().getCenter().subtract(origin(mob));
        yaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z));
        pitch = (float) Math.clamp(-Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance())), -45, 45);
        int windup = Cadence.windupTicks(duration, next.windupRatio());
        if (!cycle.start(now, duration, windup)) return false;
        weapon = mob.getMainHandItem().copy();
        intendedTarget = target;
        profile = next;
        combo++;
        ((Combatant) mob).waywardVisual(now, duration, windup, next.shape().ordinal(), next.twoHanded(),
                yaw, pitch, telegraph ? next.reach() : 0);
        holdFacing(mob);
        return true;
    }

    public boolean tryAbility(Mob mob) {
        var rank = ((Combatant) mob).waywardDungeonRank();
        if (rank.ability() == null || !(mob.level() instanceof ServerLevel level) || cast != null || profile != null
                || !cycle.ready(level.getGameTime()) || level.getGameTime() < rank.nextAbility()
                || !MobCombat.manages(mob) || !canAct(mob)) return false;
        var target = MobCombat.currentTarget(mob);
        if (!Ability.hostile(mob, target)) return false;
        var config = EncounterConfig.current(level);
        var definition = config == null ? null : config.abilities().get(rank.ability());
        if (definition == null) return false;
        var selected = definition.prepare(mob);
        long now = level.getGameTime();
        if (selected == null || !selected.inRange(mob, target)) return false;
        var aim = target.getBoundingBox().getCenter().subtract(origin(mob));
        yaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z));
        pitch = selected.area() || selected.sweep() ? 0 : (float) -Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance()));
        if (!cycle.start(now, selected.delay() + selected.recovery(), selected.delay())) return false;
        cast = selected;
        weapon = mob.getMainHandItem().copy();
        intendedTarget = target;
        rank.nextAbility(now + definition.cooldown());
        holdFacing(mob);
        if (!selected.begin(mob, () -> cast == selected && validCast(mob))) {
            MobCombat.LOGGER.warn("Provider rejected ability {}", definition.id());
            cancel(mob);
            return false;
        }
        return true;
    }

    private boolean validCast(Mob mob) {
        if (cast == null || !(mob.level() instanceof ServerLevel level) || !canAct(mob) || !MobCombat.manages(mob)
                || MobCombat.currentTarget(mob) != intendedTarget || !Ability.hostile(mob, intendedTarget)
                || !ItemStack.matches(weapon, mob.getMainHandItem())) return false;
        var current = EncounterConfig.current(level);
        return current != null && current.abilities().get(cast.ability().id()) == cast.ability();
    }

    public void tick(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level)) return;
        var rank = ((Combatant) mob).waywardDungeonRank();
        if (rank.enrolled() && !rank.name().equals("normal")) rank.updateBonuses(mob, EncounterConfig.current(level));
        if (cast != null) {
            if (!validCast(mob)) cancel(mob);
            else holdFacing(mob);
        }
        if (profile != null && (!MobCombat.manages(mob) || !canAct(mob)
                || !ItemStack.matches(weapon, mob.getMainHandItem())
                || !MobCombat.eligibleTarget(mob, intendedTarget)
                || MobCombat.currentTarget(mob) != intendedTarget)) {
            cancel(mob);
        }
        AttackCycle.Event event = cycle.advance(mob.level().getGameTime());
        if (event == AttackCycle.Event.IMPACT && cast != null) {
            if (cast.area() || cast.inRange(mob, intendedTarget)) cast.release(mob, intendedTarget);
            else cancel(mob);
        } else if (event == AttackCycle.Event.IMPACT && profile != null) {
            if (profile.heavy() && mob.getType() == EntityTypes.ZOMBIE) holdFacing(mob);
            resolve(mob);
        } else if (event == AttackCycle.Event.FINISHED) {
            clear(mob);
        }
        if (profile != null) holdFacing(mob);
    }

    public int remaining(Mob mob) {
        return cycle.remaining(mob.level().getGameTime());
    }

    public boolean authorizes(Entity victim) {
        return resolvingVictim != null && resolvingVictim.equals(victim.getUUID());
    }

    public float impactDamage(float normalDamage) {
        return resolvingVictim != null && profile != null && profile.heavy() ? normalDamage * 2 : normalDamage;
    }

    public boolean withinReach(Mob mob, LivingEntity target) {
        try {
            return withinReach(mob, target, profile != null ? profile.reach() : AttackProfile.forMob(mob, combo).reach());
        } catch (IllegalArgumentException exception) {
            reportInvalid(mob, exception);
            return false;
        }
    }

    private static boolean withinReach(Mob mob, LivingEntity target, double reach) {
        Vec3 point = closestPoint(target.getBoundingBox(), origin(mob));
        return origin(mob).distanceToSqr(point) <= reach * reach;
    }

    private void resolve(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level)) return;
        Vec3 source = origin(mob);
        AttackVolume volume = new AttackVolume(new AttackVolume.Point(source.x, source.y, source.z),
                Math.toRadians(yaw), Math.toRadians(pitch), profile.reach(), profile.angle(), profile.shape());
        AABB search = new AABB(source, source).inflate(profile.reach() + 1);
        var victims = level.getEntitiesOfClass(LivingEntity.class, search, target -> MobCombat.eligibleTarget(mob, target));
        mob.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.5F, 0.8F);
        var damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage == null) {
            MobCombat.LOGGER.error("Managed mob {} has no attack damage attribute", mob.getUUID());
            cancel(mob);
            return;
        }
        var modifier = new AttributeModifier(DAMAGE_SCALE, profile.damageMultiplier() - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        damage.addTransientModifier(modifier);
        try {
            for (LivingEntity victim : victims) {
                AABB box = victim.getBoundingBox();
                if (!volume.intersects(new AttackVolume.Box(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ))
                        || !unobstructed(level, mob, source, closestPoint(box, source), box.getCenter())) continue;
                resolvingVictim = victim.getUUID();
                try {
                    mob.doHurtTarget(level, victim);
                } finally {
                    resolvingVictim = null;
                }
            }
        } finally {
            damage.removeModifier(DAMAGE_SCALE);
        }
    }

    private void cancel(Mob mob) {
        if (cast != null) cast.interrupt(mob);
        cycle.cancel();
        clear(mob);
    }

    private void clear(Mob mob) {
        cast = null;
        profile = null;
        intendedTarget = null;
        weapon = ItemStack.EMPTY;
        ((Combatant) mob).waywardVisual(-1, 0, 0, 0, false, 0, 0, 0);
    }

    private static boolean unobstructed(ServerLevel level, Mob mob, Vec3 from, Vec3 nearest, Vec3 center) {
        return level.clip(new ClipContext(from, nearest, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).getType() != HitResult.Type.BLOCK
                || level.clip(new ClipContext(from, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).getType() != HitResult.Type.BLOCK;
    }

    private void holdFacing(Mob mob) {
        mob.getNavigation().stop();
        mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setXRot(pitch);
    }

    private static boolean canAct(Mob mob) {
        return mob.isAlive() && !mob.isNoAi() && !mob.isUsingItem() && !mob.isPassenger() && !mob.isInWater();
    }

    private static Vec3 origin(Mob mob) {
        return mob.getEyePosition().subtract(0, mob.getBbHeight() * 0.15, 0);
    }

    private static Vec3 closestPoint(AABB box, Vec3 point) {
        return new Vec3(Math.clamp(point.x, box.minX, box.maxX),
                Math.clamp(point.y, box.minY, box.maxY), Math.clamp(point.z, box.minZ, box.maxZ));
    }

    private void reportInvalid(Mob mob, IllegalArgumentException exception) {
        if (!invalidProfileReported) {
            MobCombat.LOGGER.error("Cannot schedule mob combat for {}: {}", mob.getUUID(), exception.getMessage());
            invalidProfileReported = true;
        }
    }
}
