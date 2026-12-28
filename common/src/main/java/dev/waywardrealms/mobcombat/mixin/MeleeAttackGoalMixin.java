package dev.waywardrealms.mobcombat.mixin;

import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.MobCombat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MeleeAttackGoal.class)
public abstract class MeleeAttackGoalMixin {
    @Shadow @Final protected PathfinderMob mob;
    @Shadow private int ticksUntilNextAttack;

    @Inject(method = "checkAndPerformAttack", at = @At("HEAD"), cancellable = true)
    private void wayward$schedule(LivingEntity target, CallbackInfo ci) {
        if (!MobCombat.manages(mob)) return;
        var state = ((Combatant) mob).waywardCombatState();
        state.tryStart(mob, target);
        ticksUntilNextAttack = state.remaining(mob);
        ci.cancel();
    }
}
