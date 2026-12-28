package dev.waywardrealms.mobcombat.mixin.client;

import dev.waywardrealms.mobcombat.client.MobAttackPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.monster.piglin.ZombifiedPiglinModel;
import net.minecraft.client.renderer.entity.state.ZombifiedPiglinRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ZombifiedPiglinModel.class)
public abstract class ZombifiedPiglinModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/ZombifiedPiglinRenderState;)V", at = @At("TAIL"))
    private void wayward$animate(ZombifiedPiglinRenderState state, CallbackInfo ci) {
        MobAttackPose.apply((HumanoidModel<?>) (Object) this, state);
    }
}
