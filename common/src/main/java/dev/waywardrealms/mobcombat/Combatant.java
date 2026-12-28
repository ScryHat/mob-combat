package dev.waywardrealms.mobcombat;

import dev.waywardrealms.mobcombat.dungeon.DungeonRank;

public interface Combatant {
    int NOVA = -1;
    DungeonRank waywardDungeonRank();
    MobAttackState waywardCombatState();
    void waywardVisual(long startedAt, int duration, int windup, int shape, boolean twoHanded,
                       float yaw, float pitch, double telegraphReach);
    long waywardStartedAt();
    int waywardDuration();
    int waywardWindup();
    int waywardShape();
    boolean waywardTwoHanded();
    float waywardYaw();
    float waywardPitch();
    double waywardTelegraphReach();
}
