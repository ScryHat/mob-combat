package dev.waywardrealms.mobcombat.client;

public interface AttackRenderState {
    void waywardAttackPose(float progress, float windup, int shape, boolean twoHanded);
    float waywardProgress();
    float waywardWindupRatio();
    int waywardShape();
    boolean waywardTwoHanded();
    void waywardTelegraph(GroundTelegraph.Mesh mesh);
    GroundTelegraph.Mesh waywardTelegraph();
}
