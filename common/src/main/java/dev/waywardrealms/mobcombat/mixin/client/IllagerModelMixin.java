package dev.waywardrealms.mobcombat.mixin.client;

import dev.waywardrealms.mobcombat.client.AttackRenderState;
import dev.waywardrealms.mobcombat.client.MobAttackPose;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IllagerModel.class)
public abstract class IllagerModelMixin {
    @Shadow @Final private ModelPart rightArm;
    @Shadow @Final private ModelPart leftArm;
    @Shadow @Final private ModelPart arms;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/IllagerRenderState;)V", at = @At("TAIL"))
    private void wayward$animate(IllagerRenderState state, CallbackInfo ci) {
        var pose = (AttackRenderState) state;
        if (pose.waywardProgress() >= 0 && pose.waywardProgress() < 1) {
            arms.visible = false;
            rightArm.visible = true;
            leftArm.visible = true;
            MobAttackPose.apply(rightArm, leftArm, state.mainArm, pose);
        }
    }
}
