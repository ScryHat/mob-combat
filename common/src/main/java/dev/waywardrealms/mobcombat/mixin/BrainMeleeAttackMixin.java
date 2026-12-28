package dev.waywardrealms.mobcombat.mixin;

import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.MobCombat;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.MeleeAttack;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.behavior.declarative.MemoryAccessor;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MeleeAttack.class)
public abstract class BrainMeleeAttackMixin {
    @Inject(method = "lambda$create$3", at = @At("HEAD"), cancellable = true)
    private static void wayward$schedule(BehaviorBuilder.Instance<Mob> instance, MemoryAccessor<?, ?> attackTarget,
                                         Predicate<Mob> predicate, MemoryAccessor<?, ?> nearest,
                                         MemoryAccessor<?, ?> lookTarget, MemoryAccessor<?, ?> cooldown,
                                         int vanillaInterval, ServerLevel level, Mob mob, long tick,
                                         CallbackInfoReturnable<Boolean> cir) {
        if (!MobCombat.manages(mob)) return;
        var brain = mob.getBrain();
        var target = brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
        var visible = brain.getMemory(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES).orElse(null);
        boolean started = false;
        if (predicate.test(mob) && target != null && visible != null && visible.contains(target)) {
            var state = ((Combatant) mob).waywardCombatState();
            started = state.tryStart(mob, target);
            if (started) {
                brain.setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(target, true));
                brain.setMemoryWithExpiry(MemoryModuleType.ATTACK_COOLING_DOWN, true, state.remaining(mob));
            }
        }
        cir.setReturnValue(started);
    }
}
