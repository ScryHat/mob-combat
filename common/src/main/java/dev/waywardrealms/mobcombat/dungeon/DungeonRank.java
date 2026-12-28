package dev.waywardrealms.mobcombat.dungeon;

import dev.waywardrealms.mobcombat.MobCombat;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import java.util.EnumMap;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class DungeonRank {
    private static final String KEY = MobCombat.ID + ":dungeon_rank";
    private static final TagKey<MobEffect> CONTROL = TagKey.create(Registries.MOB_EFFECT,
            Identifier.fromNamespaceAndPath(MobCombat.ID, "control"));
    private String name = "";
    private float damage = 1;
    private float resistance;
    private Identifier ability;
    private long nextAbility;
    private EnumMap<DungeonEffects, AttributeInstance> bonuses;
    private long summonedAt = Long.MIN_VALUE;

    public void markExecuteSummon(long tick) {
        summonedAt = tick;
    }

    boolean consumeSummon(long tick) {
        boolean fresh = summonedAt == tick;
        summonedAt = Long.MIN_VALUE;
        return fresh;
    }

    public boolean enrolled() { return !name.isEmpty(); }
    public String name() { return name; }
    public float damage() { return damage; }
    public Identifier ability() { return ability; }
    public long nextAbility() { return nextAbility; }
    public void nextAbility(long tick) { nextAbility = tick; }

    void commit(EncounterConfig.Rank rank, Identifier ability) {
        name = rank.name();
        this.ability = ability;
        damage = (float) rank.damage();
        resistance = (float) rank.resistance();
    }

    public void updateBonuses(Mob mob, EncounterConfig config) {
        if (bonuses != null) {
            bonuses.entrySet().removeIf(entry -> {
                var kind = entry.getKey();
                var payload = config == null ? null : config.payloads().get(kind.id);
                if (kind.active(mob) && payload != null && payload.resistance() != null
                        && entry.getValue().getAttribute().is(payload.resistance())) return false;
                entry.getValue().removeModifier(kind.id);
                return true;
            });
        }
        if (config == null) return;
        for (var status : mob.getActiveEffects()) {
            if (!(status.getEffect().value() instanceof DungeonEffects.Resistance resistance)) continue;
            var kind = resistance.kind;
            var payload = config.payloads().get(kind.id);
            if (payload == null || !payload.eligible(mob)) continue;
            var attr = mob.getAttribute(BuiltInRegistries.ATTRIBUTE.get(payload.resistance()).orElseThrow());
            double points = 25 * Math.min(3, status.getAmplifier() + 1);
            var current = attr.getModifier(kind.id);
            if (current == null || current.amount() != points) {
                attr.addOrUpdateTransientModifier(new AttributeModifier(kind.id, points, AttributeModifier.Operation.ADD_VALUE));
            }
            if (bonuses == null) bonuses = new EnumMap<>(DungeonEffects.class);
            bonuses.put(kind, attr);
        }
    }

    public MobEffectInstance incoming(MobEffectInstance effect) {
        if (resistance <= 0 || effect.getDuration() <= 0 || !effect.getEffect().is(CONTROL)) return effect;
        return effect.withScaledDuration(1 - resistance);
    }

    public void save(ValueOutput output) {
        if (!enrolled()) return;
        var data = output.child(KEY);
        data.putString("rank", name);
        data.putFloat("damage", damage);
        data.putFloat("control_resistance", resistance);
        if (ability != null) data.putString("ability", ability.toString());
        data.putLong("next_ability", nextAbility);
    }

    public void load(ValueInput input) {
        if (bonuses != null) {
            bonuses.forEach((kind, attribute) -> attribute.removeModifier(kind.id));
            bonuses.clear();
        }
        summonedAt = Long.MIN_VALUE;
        var data = input.childOrEmpty(KEY);
        name = data.getStringOr("rank", "");
        damage = data.getFloatOr("damage", 1);
        resistance = data.getFloatOr("control_resistance", 0);
        ability = data.getString("ability").map(Identifier::parse).orElse(null);
        nextAbility = data.getLongOr("next_ability", 0);
    }
}
