package dev.waywardrealms.mobcombat.client;

import dev.waywardrealms.mobcombat.engine.AttackVolume;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import dev.waywardrealms.mobcombat.Combatant;
import net.minecraft.world.entity.LivingEntity;

public final class MobAttackPose {
    private MobAttackPose() {}

    public static void apply(HumanoidModel<?> model, HumanoidRenderState state) {
        apply(model.rightArm, model.leftArm, state.mainArm, (AttackRenderState) state);
    }

    public static void extract(LivingEntity entity, AttackRenderState pose, float partialTick) {
        pose.waywardAttackPose(-1, 0, 0, false);
        pose.waywardTelegraph(GroundTelegraph.Mesh.EMPTY);
        if (entity instanceof Combatant combatant && combatant.waywardStartedAt() >= 0 && combatant.waywardDuration() > 0) {
            float elapsed = Math.max(0, entity.level().getGameTime() - combatant.waywardStartedAt() + partialTick);
            if (combatant.waywardShape() == Combatant.NOVA) {
                pose.waywardTelegraph(GroundTelegraph.extract(entity, combatant, elapsed, partialTick));
                return;
            }
            pose.waywardAttackPose(elapsed / combatant.waywardDuration(),
                    (float) combatant.waywardWindup() / combatant.waywardDuration(),
                    combatant.waywardShape(), combatant.waywardTwoHanded());
            if (entity.isAlive() && combatant.waywardTelegraphReach() > 0 && elapsed < combatant.waywardDuration()) {
                if (pose instanceof LivingEntityRenderState state) {
                    state.bodyRot = combatant.waywardYaw();
                    state.yRot = 0;
                    state.xRot = combatant.waywardPitch();
                    state.walkAnimationSpeed = 0;
                }
                pose.waywardTelegraph(GroundTelegraph.extract(entity, combatant, elapsed, partialTick));
            }
        }
    }

    public static void apply(ModelPart rightArm, ModelPart leftArm, HumanoidArm mainArm, AttackRenderState pose) {
        float progress = pose.waywardProgress();
        if (progress < 0 || progress >= 1) return;
        float impact = pose.waywardWindupRatio();
        float liftEnd = impact * 0.7F;
        boolean lifting = progress < liftEnd;
        boolean striking = !lifting && progress < impact;
        float phase = lifting ? progress / liftEnd
                : striking ? (progress - liftEnd) / (impact - liftEnd)
                : (progress - impact) / (1 - impact);
        phase = (float) Mth.smoothstep(Mth.clamp(phase, 0, 1));
        float rotation = lifting ? Mth.lerp(phase, -0.5F, -2.6F)
                : striking ? Mth.lerp(phase, -2.6F, -0.4F)
                : Mth.lerp(phase, -0.4F, 0);
        ModelPart arm = mainArm == HumanoidArm.RIGHT ? rightArm : leftArm;
        float handed = mainArm == HumanoidArm.RIGHT ? 1 : -1;
        arm.xRot = rotation;
        arm.zRot = 0;
        arm.yRot = 0;
        if (pose.waywardShape() == AttackVolume.Shape.HORIZONTAL.ordinal()) {
            arm.yRot = handed * (lifting ? Mth.lerp(phase, 0, -0.9F)
                    : striking ? Mth.lerp(phase, -0.9F, 0.9F)
                    : Mth.lerp(phase, 0.9F, 0));
        } else if (pose.waywardShape() == AttackVolume.Shape.FORWARD.ordinal()) {
            arm.xRot = lifting ? Mth.lerp(phase, -0.5F, -0.9F)
                    : striking ? Mth.lerp(phase, -0.9F, -1.65F)
                    : Mth.lerp(phase, -1.65F, 0);
        }
        if (pose.waywardTwoHanded()) {
            ModelPart support = mainArm == HumanoidArm.RIGHT ? leftArm : rightArm;
            support.xRot = arm.xRot;
            support.yRot = arm.yRot + handed * 0.5F;
            support.zRot = -handed * 0.15F;
        }
    }
}
