package dev.waywardrealms.mobcombat.mixin;

import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.MobAttackState;
import dev.waywardrealms.mobcombat.MobCombat;
import dev.waywardrealms.mobcombat.dungeon.DungeonRank;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class MobMixin implements Combatant {
    @Unique private long wayward$start = -1;
    @Unique private int wayward$duration;
    @Unique private int wayward$windup;
    @Unique private int wayward$shape;
    @Unique private boolean wayward$twoHanded;
    @Unique private float wayward$yaw;
    @Unique private float wayward$pitch;
    @Unique private double wayward$telegraphReach;
    @Unique private final MobAttackState wayward$state = new MobAttackState();
    @Unique private final DungeonRank wayward$rank = new DungeonRank();

    @Override public DungeonRank waywardDungeonRank() { return wayward$rank; }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void wayward$saveRank(ValueOutput output, CallbackInfo ci) {
        wayward$rank.save(output);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void wayward$loadRank(ValueInput input, CallbackInfo ci) {
        wayward$rank.load(input);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void wayward$tick(CallbackInfo ci) {
        wayward$state.tick((Mob) (Object) this);
    }

    @Inject(method = "serverAiStep", at = @At("HEAD"))
    private void wayward$chooseAbility(CallbackInfo ci) {
        if (wayward$rank.ability() != null) wayward$state.tryAbility((Mob) (Object) this);
    }

    @Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
    private void wayward$guardDamage(ServerLevel level, Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (MobCombat.manages((Mob) (Object) this) && !wayward$state.authorizes(target)) {
            cir.setReturnValue(false);
        }

    }

    @ModifyArg(method = "doHurtTarget", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"), index = 2)
    private float wayward$heavyDamage(float damage) {
        return wayward$state.impactDamage(damage);
    }

    @Inject(method = "isWithinMeleeAttackRange", at = @At("HEAD"), cancellable = true)
    private void wayward$weaponReach(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        var mob = (Mob) (Object) this;
        if (MobCombat.manages(mob)) {
            cir.setReturnValue(wayward$state.withinReach(mob, target));
        }
    }

    @Override public MobAttackState waywardCombatState() { return wayward$state; }
    @Override public void waywardVisual(long start, int duration, int windup, int shape, boolean twoHanded,
                                         float yaw, float pitch, double telegraphReach) {
        wayward$duration = duration;
        wayward$windup = windup;
        wayward$shape = shape;
        wayward$twoHanded = twoHanded;
        wayward$yaw = yaw;
        wayward$pitch = pitch;
        wayward$telegraphReach = telegraphReach;
        wayward$start = start;
        var mob = (Mob) (Object) this;
        if (mob.level() instanceof ServerLevel) MobCombat.synchronize(mob);
    }
    @Override public long waywardStartedAt() { return wayward$start; }
    @Override public int waywardDuration() { return wayward$duration; }
    @Override public int waywardWindup() { return wayward$windup; }
    @Override public int waywardShape() { return wayward$shape; }
    @Override public boolean waywardTwoHanded() { return wayward$twoHanded; }
    @Override public float waywardYaw() { return wayward$yaw; }
    @Override public float waywardPitch() { return wayward$pitch; }
    @Override public double waywardTelegraphReach() { return wayward$telegraphReach; }
}
