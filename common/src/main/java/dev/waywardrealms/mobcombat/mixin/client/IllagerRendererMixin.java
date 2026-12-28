package dev.waywardrealms.mobcombat.mixin.client;

import dev.waywardrealms.mobcombat.client.AttackRenderState;
import dev.waywardrealms.mobcombat.client.MobAttackPose;
import net.minecraft.client.renderer.entity.IllagerRenderer;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IllagerRenderer.class)
public abstract class IllagerRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/monster/illager/AbstractIllager;Lnet/minecraft/client/renderer/entity/state/IllagerRenderState;F)V",
            at = @At("TAIL"))
    private void wayward$extract(AbstractIllager entity, IllagerRenderState state, float partialTick, CallbackInfo ci) {
        MobAttackPose.extract(entity, (AttackRenderState) state, partialTick);
    }
}
