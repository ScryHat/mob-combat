package dev.waywardrealms.mobcombat.mixin.client;

import dev.waywardrealms.mobcombat.client.MobAttackPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkeletonModel.class)
public abstract class SkeletonModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/SkeletonRenderState;)V", at = @At("TAIL"))
    private void wayward$animate(SkeletonRenderState state, CallbackInfo ci) {
        MobAttackPose.apply((HumanoidModel<?>) (Object) this, state);
    }
}
