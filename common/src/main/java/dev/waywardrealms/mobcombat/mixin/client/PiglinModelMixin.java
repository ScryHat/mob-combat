package dev.waywardrealms.mobcombat.mixin.client;

import dev.waywardrealms.mobcombat.client.MobAttackPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.monster.piglin.PiglinModel;
import net.minecraft.client.renderer.entity.state.PiglinRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PiglinModel.class)
public abstract class PiglinModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/PiglinRenderState;)V", at = @At("TAIL"))
    private void wayward$animate(PiglinRenderState state, CallbackInfo ci) {
        MobAttackPose.apply((HumanoidModel<?>) (Object) this, state);
    }
}
