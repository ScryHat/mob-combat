package dev.waywardrealms.mobcombat;

import dev.waywardrealms.mobcombat.engine.AttackVolume;
import net.bettercombat.BetterCombatMod;
import net.bettercombat.api.WeaponAttributes;
import net.bettercombat.logic.WeaponRegistry;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;

public record AttackProfile(AttackVolume.Shape shape, double reach, double angle,
                            double windupRatio, double damageMultiplier, boolean twoHanded) {
    public boolean heavy() {
        return shape == AttackVolume.Shape.OVERHEAD;
    }

    public static AttackProfile forMob(Mob mob, int combo) {
        WeaponAttributes attributes = WeaponRegistry.getAttributes(mob.getMainHandItem());
        WeaponAttributes.Attack selected = null;
        if (attributes != null && attributes.attacks() != null) {
            var usable = java.util.Arrays.stream(attributes.attacks())
                    .filter(attack -> allowedConditions(attack.conditions(), mob)).toList();
            if (!usable.isEmpty()) {
                selected = usable.get(Math.floorMod(combo, usable.size()));
            }
        }
        if (selected == null) {
            return new AttackProfile(AttackVolume.Shape.FORWARD, 2.5, 90, 0.35, 1, false);
        }
        double reach = attributes.attackRange() > 0 ? attributes.attackRange() : 2.5 + attributes.rangeBonus();
        boolean[] itemRange = {false};
        mob.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ENTITY_INTERACTION_RANGE)) itemRange[0] = true;
        });
        if (itemRange[0]) {
            reach = mob.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        }
        reach *= selected.rangeMultiplier();
        if (!Double.isFinite(reach) || reach <= 0 || !Double.isFinite(selected.damageMultiplier())
                || selected.damageMultiplier() < 0 || !Double.isFinite(selected.angle())
                || !Double.isFinite(selected.upswing())) {
            throw new IllegalArgumentException("Invalid Better Combat profile for " + mob.getMainHandItem());
        }
        AttackVolume.Shape shape = selected.hitbox() == null ? AttackVolume.Shape.FORWARD : switch (selected.hitbox()) {
            case FORWARD_BOX -> AttackVolume.Shape.FORWARD;
            case HORIZONTAL_PLANE -> AttackVolume.Shape.HORIZONTAL;
            case VERTICAL_PLANE -> AttackVolume.Shape.VERTICAL;
        };
        return new AttackProfile(shape, Math.clamp(reach, 0.25, 16), Math.clamp(selected.angle(), 0, 360),
                Math.clamp(selected.upswing(), 0, 1) * BetterCombatMod.config.getUpswingMultiplier(),
                selected.damageMultiplier(), attributes.isTwoHanded());
    }

    private static boolean allowedConditions(WeaponAttributes.Condition[] conditions, Mob mob) {
        if (conditions == null) return true;
        for (var condition : conditions) {
            boolean allowed = switch (condition) {
                case NOT_DUAL_WIELDING, MAIN_HAND_ONLY -> true;
                case NO_OFFHAND_ITEM -> mob.getOffhandItem().isEmpty();
                case OFF_HAND_SHIELD -> mob.getOffhandItem().getItem() instanceof net.minecraft.world.item.ShieldItem;
                case NOT_MOUNTED -> !mob.isPassenger();
                case MOUNTED -> mob.isPassenger();
                case DUAL_WIELDING_ANY, DUAL_WIELDING_SAME, DUAL_WIELDING_SAME_CATEGORY, OFF_HAND_ONLY -> false;
            };
            if (!allowed) return false;
        }
        return true;
    }
}
