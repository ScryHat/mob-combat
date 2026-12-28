package dev.waywardrealms.mobcombat;

import dev.waywardrealms.mobcombat.engine.AttackVolume;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Mob;

public final class SwordAttacks {
    public static final float HEAVY_CHANCE = 0.2F;

    private SwordAttacks() {}

    public static boolean eligible(Mob mob) {
        return mob.getMainHandItem().is(ItemTags.SWORDS);
    }

    public static AttackProfile forCommittedStart(Mob mob, AttackProfile normal) {
        if (!eligible(mob) || mob.getRandom().nextFloat() >= HEAVY_CHANCE) return normal;
        return new AttackProfile(AttackVolume.Shape.OVERHEAD, normal.reach(), 45,
                0.6, normal.damageMultiplier(), normal.twoHanded());
    }
}
