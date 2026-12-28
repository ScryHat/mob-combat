package dev.waywardrealms.mobcombat.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.dungeon.OffensiveModifiers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class DungeonLivingEntityMixin {
    @Unique private OffensiveModifiers.Cooldowns wayward$cooldowns;

    @ModifyVariable(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), argsOnly = true)
    private MobEffectInstance wayward$shortenControl(MobEffectInstance incoming) {
        if ((Object) this instanceof Mob mob && mob.level() instanceof ServerLevel) {
            return ((Combatant) mob).waywardDungeonRank().incoming(incoming);
        }
        return incoming;
    }

    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float wayward$dungeonDamage(float amount, ServerLevel level, DamageSource source, float original) {
        if (source.getEntity() instanceof Mob attacker && attacker != (Object) this) {
            amount = OffensiveModifiers.damage(attacker, (LivingEntity) (Object) this, source, amount);
        }
        return amount;
    }

    @ModifyExpressionValue(method = "hurtServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;applyItemBlocking(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float wayward$recordBlock(float blocked, @Share("blocked") LocalBooleanRef wasBlocked) {
        wasBlocked.set(blocked > 0);
        return blocked;
    }

    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void wayward$onHit(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> result,
                               @Share("blocked") LocalBooleanRef blocked) {
        var target = (LivingEntity) (Object) this;
        if (!result.getReturnValueZ() || blocked.get() || amount <= 0 || !(source.getEntity() instanceof Mob attacker)
                || attacker.getActiveEffects().isEmpty() || !OffensiveModifiers.isHit(source, target)) return;
        if (wayward$cooldowns == null) wayward$cooldowns = new OffensiveModifiers.Cooldowns();
        wayward$cooldowns.hit(level, attacker, target);
    }
}
