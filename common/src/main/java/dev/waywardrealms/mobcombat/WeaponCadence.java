package dev.waywardrealms.mobcombat;

import dev.waywardrealms.mobcombat.engine.Cadence;
import dev.waywardrealms.mobcombat.dungeon.DungeonEffects;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class WeaponCadence {
    private WeaponCadence() {}

    public static int interval(Mob mob, CombatConfig config) {
        var weaponRate = new AttributeInstance(Attributes.ATTACK_SPEED, ignored -> {});
        weaponRate.setBaseValue(4);
        Set<Identifier> weaponModifiers = new HashSet<>();
        mob.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_SPEED)) {
                weaponRate.addOrUpdateTransientModifier(modifier);
                weaponModifiers.add(modifier.id());
            }
        });

        var nativeRate = mob.getAttribute(Attributes.ATTACK_SPEED);
        var baseline = new AttributeInstance(Attributes.ATTACK_SPEED, ignored -> {});
        Integer override = config.override(mob);
        baseline.setBaseValue(override != null ? 4.0 * 20.0 / override
                : nativeRate != null ? nativeRate.getBaseValue() : 4.0);
        if (nativeRate != null) {
            nativeRate.getModifiers().stream()
                    .filter(modifier -> !weaponModifiers.contains(modifier.id()))
                    .forEach(baseline::addOrUpdateTransientModifier);
        } else {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if (slot != EquipmentSlot.MAINHAND) {
                    mob.getItemBySlot(slot).forEachModifier(slot, (attribute, modifier) -> {
                        if (attribute.equals(Attributes.ATTACK_SPEED)) {
                            baseline.addOrUpdateTransientModifier(modifier);
                        }
                    });
                }
            }
        }
        double baseWeaponRate = weaponModifiers.isEmpty() ? 20.0 / config.fallbackInterval() : weaponRate.getValue();
        int frenzy = DungeonEffects.FRENZIED.strength(mob);
        double rate = frenzy == 0 ? 1 : 1.05 + 0.1 * frenzy;
        return Cadence.intervalTicks(baseline.getValue() / 4.0 * rate, baseWeaponRate);
    }
}
