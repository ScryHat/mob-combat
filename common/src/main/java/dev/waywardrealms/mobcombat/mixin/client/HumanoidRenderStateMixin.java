package dev.waywardrealms.mobcombat.mixin.client;

import dev.waywardrealms.mobcombat.client.AttackRenderState;
import dev.waywardrealms.mobcombat.client.GroundTelegraph;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({HumanoidRenderState.class, IllagerRenderState.class})
public abstract class HumanoidRenderStateMixin implements AttackRenderState {
    @Unique private float wayward$progress = -1;
    @Unique private float wayward$windup;
    @Unique private int wayward$shape;
    @Unique private boolean wayward$twoHanded;
    @Unique private GroundTelegraph.Mesh wayward$telegraph = GroundTelegraph.Mesh.EMPTY;

    @Override public void waywardAttackPose(float progress, float windup, int shape, boolean twoHanded) {
        wayward$progress = progress;
        wayward$windup = windup;
        wayward$shape = shape;
        wayward$twoHanded = twoHanded;
    }
    @Override public float waywardProgress() { return wayward$progress; }
    @Override public float waywardWindupRatio() { return wayward$windup; }
    @Override public int waywardShape() { return wayward$shape; }
    @Override public boolean waywardTwoHanded() { return wayward$twoHanded; }
    @Override public void waywardTelegraph(GroundTelegraph.Mesh mesh) { wayward$telegraph = mesh; }
    @Override public GroundTelegraph.Mesh waywardTelegraph() { return wayward$telegraph; }
}
