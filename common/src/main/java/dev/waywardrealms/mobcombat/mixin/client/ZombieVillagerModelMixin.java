package dev.waywardrealms.mobcombat.mixin.client;

import dev.waywardrealms.mobcombat.client.MobAttackPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.monster.zombie.ZombieVillagerModel;
import net.minecraft.client.renderer.entity.state.ZombieVillagerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ZombieVillagerModel.class)
public abstract class ZombieVillagerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/ZombieVillagerRenderState;)V", at = @At("TAIL"))
    private void wayward$animate(ZombieVillagerRenderState state, CallbackInfo ci) {
        MobAttackPose.apply((HumanoidModel<?>) (Object) this, state);
    }
}
