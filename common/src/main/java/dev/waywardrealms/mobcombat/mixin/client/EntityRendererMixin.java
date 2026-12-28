package dev.waywardrealms.mobcombat.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.client.AttackRenderState;
import dev.waywardrealms.mobcombat.client.GroundTelegraph;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "getBoundingBoxForCulling", at = @At("RETURN"), cancellable = true)
    private void wayward$telegraphBounds(Entity entity, CallbackInfoReturnable<AABB> cir) {
        if (entity instanceof Combatant attack && entity.isAlive() && attack.waywardStartedAt() >= 0
                && attack.waywardTelegraphReach() > 0
                && entity.level().getGameTime() - attack.waywardStartedAt() < attack.waywardWindup()) {
            double yaw = Math.toRadians(attack.waywardYaw());
            double reach = attack.waywardTelegraphReach();
            if (attack.waywardShape() == Combatant.NOVA) {
                cir.setReturnValue(cir.getReturnValue().inflate(reach, 1.5, reach));
                return;
            }
            cir.setReturnValue(cir.getReturnValue().expandTowards(-Math.sin(yaw) * reach, 0, Math.cos(yaw) * reach)
                    .inflate(0.35, 1.5, 0.35));
        }

    }

    @Inject(method = "submit", at = @At("TAIL"))
    private void wayward$telegraph(EntityRenderState state, PoseStack poses, SubmitNodeCollector collector,
                                    CameraRenderState camera, CallbackInfo ci) {
        if (state instanceof AttackRenderState attack) {
            GroundTelegraph.submit(attack.waywardTelegraph(), poses, collector);
        }
    }
}
