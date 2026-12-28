package dev.waywardrealms.mobcombat.dungeon;

import dev.waywardrealms.mobcombat.MobCombat;
import java.util.function.BiConsumer;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;

public enum DungeonEffects {
    ARMORED("armored", 0x629DCB),
    BRUTAL("brutal", 0xD74A39),
    FRENZIED("frenzied", 0xE98A38),
    EXECUTIONER("executioner", 0xCF2857),
    CRUSHING("crushing", 0xBF824B),
    DRAINING("draining", 0xAD82DB),
    INCENDIARY("incendiary", 0xFF601D),
    GLACIAL("glacial", 0x70BEEF),
    ELECTRIFYING("electrifying", 0xFAD632),
    VENOMOUS("venomous", 0x84CB40),
    SWIFT("swift", 0x54CEC2),
    SHIELDED("shielded", 0xF6CF62),
    FLAMEPROOF("flameproof", 0xEC7731),
    FROSTBORN("frostborn", 0x91DFFF),
    GROUNDED("grounded", 0xFFE363),
    ARCANE_WARD("arcane_ward", 0xB88CFF);

    public final Identifier id;
    private final int color;

    DungeonEffects(String path, int color) {
        this.id = Identifier.fromNamespaceAndPath(MobCombat.ID, path);
        this.color = color;
    }

    public MobEffect create() {
        return switch (this) {
            case ARMORED, SHIELDED -> new Defense(this);
            case FLAMEPROOF, FROSTBORN, GROUNDED, ARCANE_WARD -> new Resistance(this);
            case SWIFT -> new MobEffect(MobEffectCategory.BENEFICIAL, color) {}
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, id, 0.2, Operation.ADD_MULTIPLIED_TOTAL);
            case BRUTAL, FRENZIED, EXECUTIONER, CRUSHING, DRAINING, INCENDIARY, GLACIAL, ELECTRIFYING, VENOMOUS ->
                    new Offensive(this);
        };
    }

    public boolean active(LivingEntity entity) {
        return entity.hasEffect(BuiltInRegistries.MOB_EFFECT.get(id).orElseThrow());
    }

    public int strength(LivingEntity entity) {
        var instance = entity.getEffect(BuiltInRegistries.MOB_EFFECT.get(id).orElseThrow());
        return instance == null ? 0 : Math.min(3, instance.getAmplifier() + 1);
    }

    public static boolean tiered(MobEffect effect) {
        return effect instanceof Defense || effect instanceof Resistance || effect instanceof Offensive;
    }

    static final class Offensive extends MobEffect {
        final DungeonEffects kind;

        Offensive(DungeonEffects kind) {
            super(MobEffectCategory.BENEFICIAL, kind.color);
            this.kind = kind;
        }
    }

    static boolean accepts(MobEffect effect, Payload payload) {
        if (effect instanceof Resistance) return payload.resistance() != null;
        return effect instanceof Offensive offense && offense.kind.usesPayload() && payload.resistance() == null;
    }

    private boolean usesPayload() {
        return this == INCENDIARY || this == GLACIAL || this == ELECTRIFYING || this == VENOMOUS;
    }

    static boolean eligible(MobEffect effect, Mob mob, Map<Identifier, Payload> payloads) {
        DungeonEffects kind;
        if (effect instanceof Resistance resistance) kind = resistance.kind;
        else if (effect instanceof Offensive offense) {
            kind = offense.kind;
            if (!kind.usesPayload()) return OffensiveModifiers.eligible(kind, mob);
        } else return true;
        var payload = payloads.get(kind.id);
        return payload != null && payload.eligible(mob);
    }

    static final class Resistance extends MobEffect {
        final DungeonEffects kind;

        Resistance(DungeonEffects kind) {
            super(MobEffectCategory.BENEFICIAL, kind.color);
            this.kind = kind;
        }
    }

    private static final class Defense extends MobEffect {
        private final DungeonEffects kind;
        private final Holder<Attribute> attribute;

        Defense(DungeonEffects kind) {
            super(MobEffectCategory.BENEFICIAL, kind.color);
            this.kind = kind;
            attribute = kind == ARMORED ? Attributes.ARMOR : Attributes.MAX_ABSORPTION;
        }

        private double amount(int amplifier, double maxHealth) {
            int tier = Math.clamp(amplifier, 0, 2);
            return kind == ARMORED ? 4 + tier * 2 : maxHealth * (15 + tier * 10) / 100;
        }

        @Override public void createModifiers(int amplifier, BiConsumer<Holder<Attribute>, AttributeModifier> consumer) {
            if (kind == ARMORED) {
                consumer.accept(attribute, new AttributeModifier(kind.id, amount(amplifier, 0), Operation.ADD_VALUE));
            }
        }

        @Override public void addAttributeModifiers(AttributeMap attributes, int amplifier) {
            var instance = attributes.getInstance(attribute);
            if (instance == null) return;
            double bonus = amount(amplifier, attributes.getValue(Attributes.MAX_HEALTH));
            instance.removeModifier(kind.id);
            instance.addPermanentModifier(new AttributeModifier(kind.id, bonus, Operation.ADD_VALUE));
        }

        @Override public void removeAttributeModifiers(AttributeMap attributes) {
            var instance = attributes.getInstance(attribute);
            if (instance != null) instance.removeModifier(kind.id);
        }

        @Override public void onEffectAdded(LivingEntity entity, int amplifier) {
            // Fresh insertion only: vanilla also calls onEffectStarted on duplicate applications.
            if (kind == SHIELDED && !entity.level().isClientSide()) {
                entity.setAbsorptionAmount(Math.max(entity.getAbsorptionAmount(), (float) amount(amplifier, entity.getMaxHealth())));
            }
        }
    }
}
