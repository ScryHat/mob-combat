package dev.waywardrealms.mobcombat.dungeon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import dev.waywardrealms.mobcombat.MobCombat;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Mob;

public record EncounterConfig(List<List<Integer>> weights, List<Integer> strengthWeights, List<Rank> tiers,
                              List<Modifier> offensive, List<Modifier> defensive, List<Modifier> special,
                              Map<Identifier, Payload> payloads, Map<Identifier, Ability> abilities) {
    public static final Identifier FILE = Identifier.fromNamespaceAndPath(MobCombat.ID, "dungeon/encounters.json");
    private static final Source CURRENT = new Source();
    private static final List<String> NAMES = List.of("normal", "veteran", "elite", "champion");

    public record Rank(String name, double health, double damage, double resistance, int modifiers) {}
    public record Modifier(Holder<MobEffect> effect, int amplifier, boolean rollStrength) {
        private MobEffectInstance instance(int level) {
            return new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, level, false, true, true);
        }
    }

    public static EncounterConfig current(ServerLevel level) {
        return CURRENT.resolve(level);
    }

    public static final class Source {
        private java.lang.ref.WeakReference<ResourceManager> loaded = new java.lang.ref.WeakReference<>(null);
        private EncounterConfig config;

        private EncounterConfig resolve(ServerLevel level) {
            var resources = level.getServer().getResourceManager();
            if (loaded.get() != resources) {
                load(resources);
                if (config != null) {
                    try {
                        config.validate(level);
                    } catch (IllegalArgumentException invalid) {
                        MobCombat.LOGGER.error("Invalid required encounter definition", invalid);
                        config = null;
                    }
                }
            }
            return config;
        }

        private void load(ResourceManager resources) {
            loaded = new java.lang.ref.WeakReference<>(resources);
            config = null;
            try (var reader = resources.openAsReader(FILE)) {
                config = parse(reader);
            } catch (IOException | IllegalArgumentException | JsonParseException ex) {
                config = null;
                MobCombat.LOGGER.error("Dungeon enrollment disabled: cannot load {}", FILE, ex);
            }
        }

        public EncounterConfig get(ResourceManager resources) {
            if (loaded.get() != resources) load(resources);
            if (config == null) throw new IllegalArgumentException("Missing or invalid " + FILE);
            return config;
        }
    }

    private void validate(ServerLevel level) {
        payloads.forEach((id, payload) -> check(id, payload.supported(level), payload.optional()));
        abilities.forEach((id, ability) -> check(id, ability.supported(level), ability.optional()));
    }

    private static void check(Identifier id, boolean supported, boolean optional) {
        if (supported) return;
        if (!optional) throw new IllegalArgumentException("Missing required provider or registry entry for " + id);
        MobCombat.LOGGER.warn("Skipping unavailable optional encounter definition {}", id);
    }

    public static EncounterConfig parse(Reader reader) {
        var json = new GsonBuilder().setStrictness(Strictness.STRICT).create().fromJson(reader, JsonElement.class);
        JsonObject root = fields(json, Set.of("weights", "tiers", "pools"), Set.of("strength_weights", "payloads", "abilities"));
        var strengths = root.has("strength_weights") ? percentages(root.get("strength_weights"), 3) : List.<Integer>of();
        var payloads = new HashMap<Identifier, Payload>();
        if (root.has("payloads")) {
            if (!root.get("payloads").isJsonObject()) throw new IllegalArgumentException("Expected payloads object");
            for (var entry : root.getAsJsonObject("payloads").entrySet()) {
                var key = Identifier.tryParse(entry.getKey());
                if (key == null || !entry.getValue().isJsonObject()) throw new IllegalArgumentException("Invalid payload " + entry.getKey());
                var payload = Payload.parse(entry.getValue().getAsJsonObject(), true);
                var effect = BuiltInRegistries.MOB_EFFECT.get(key).orElseThrow(() -> new IllegalArgumentException("Unknown modifier " + key));
                if (!DungeonEffects.accepts(effect.value(), payload)) throw new IllegalArgumentException("Wrong payload for " + key);
                payloads.put(key, payload);
            }
        }
        var abilities = new HashMap<Identifier, Ability>();
        if (root.has("abilities")) {
            if (!root.get("abilities").isJsonArray()) throw new IllegalArgumentException("Expected abilities array");
            for (var entry : root.getAsJsonArray("abilities")) {
                var ability = Ability.parse(entry);
                if (abilities.put(ability.id(), ability) != null) throw new IllegalArgumentException("Duplicate ability " + ability.id());
            }
        }
        var weights = new ArrayList<List<Integer>>();
        for (var row : array(root.get("weights"), 5)) weights.add(percentages(row, 4));
        var ranks = new ArrayList<Rank>();
        var tiers = object(root.get("tiers"), Set.copyOf(NAMES));
        for (String name : NAMES) {
            var rank = object(tiers.get(name), Set.of("health", "damage", "control_resistance", "modifiers"));
            ranks.add(new Rank(name, number(rank.get("health"), 1, 100), number(rank.get("damage"), 1, 100),
                    number(rank.get("control_resistance"), 0, 1), integer(rank.get("modifiers"), 3)));
        }
        if (!ranks.getFirst().equals(new Rank("normal", 1, 1, 0, 0))) {
            throw new IllegalArgumentException("Normal must not change stats or grant effects");
        }
        var pools = object(root.get("pools"), Set.of("offensive", "defensive", "special"));
        var seen = new HashSet<Identifier>();
        return new EncounterConfig(List.copyOf(weights), strengths, List.copyOf(ranks), pool(pools, "offensive", seen),
                pool(pools, "defensive", seen), pool(pools, "special", seen), Map.copyOf(payloads), Map.copyOf(abilities));
    }

    private static List<Integer> percentages(JsonElement row, int size) {
        var values = new ArrayList<Integer>();
        for (var value : array(row, size)) values.add(integer(value, 100));
        if (values.stream().mapToInt(Integer::intValue).sum() != 100) {
            throw new IllegalArgumentException("Each weight row must total 100");
        }
        return List.copyOf(values);
    }

    public Rank roll(int difficulty, RandomSource random) {
        if (difficulty < 1 || difficulty > 5) throw new IllegalArgumentException("Dungeon difficulty must be 1..5");
        return tiers.get(weightedIndex(weights.get(difficulty - 1), random));
    }

    private static int weightedIndex(List<Integer> row, RandomSource random) {
        int roll = random.nextInt(100);
        for (int i = 0; i < row.size(); i++) {
            roll -= row.get(i);
            if (roll < 0) return i;
        }
        throw new IllegalStateException("Invalid dungeon weight total");
    }

    public List<MobEffectInstance> choose(int count, Mob mob) {
        if (count == 0) return List.of();
        var random = mob.getRandom();
        var offense = eligible(offensive, mob);
        var defense = eligible(defensive, mob);
        var selected = new ArrayList<Modifier>(count);
        if (count == 3) {
            pick(offense, random, selected);
            pick(defense, random, selected);
        } else if (!offense.isEmpty() || !defense.isEmpty()) {
            boolean useOffense = defense.isEmpty() || (!offense.isEmpty() && random.nextBoolean());
            pick(useOffense ? offense : defense, random, selected);
        }
        if (count >= 2) pick(eligible(special, mob), random, selected);
        // Finish all pool choices first; strength rolls cannot perturb subsequent slots.
        return selected.stream().map(modifier -> modifier.instance(
                modifier.rollStrength() && !strengthWeights.isEmpty()
                        ? weightedIndex(strengthWeights, random) : modifier.amplifier())).toList();
    }

    private List<Modifier> eligible(List<Modifier> pool, Mob mob) {
        return pool.stream().filter(modifier -> !mob.hasEffect(modifier.effect()))
                .filter(modifier -> DungeonEffects.eligible(modifier.effect().value(), mob, payloads))
                .filter(modifier -> mob.canBeAffected(modifier.instance(modifier.amplifier()))).toList();
    }

    private static void pick(List<Modifier> pool, RandomSource random, List<Modifier> selected) {
        if (!pool.isEmpty()) selected.add(pool.get(random.nextInt(pool.size())));
    }

    private static List<Modifier> pool(JsonObject pools, String key, Set<Identifier> seen) {
        var entries = pools.get(key);
        if (!entries.isJsonArray()) throw new IllegalArgumentException("Expected " + key + " array");
        var effects = new ArrayList<Modifier>();
        for (var entry : entries.getAsJsonArray()) {
            int strength = 1;
            boolean fixed = entry.isJsonObject();
            boolean optional = false;
            if (fixed) {
                var modifier = fields(entry, Set.of("effect"), Set.of("strength", "optional"));
                optional = bool(modifier, "optional", false);
                fixed = modifier.has("strength");
                strength = fixed ? integer(modifier.get("strength"), 3) : 1;
                if (strength < 1) throw new IllegalArgumentException("Modifier strength must be 1..3");
                entry = modifier.get("effect");
            }
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Expected effect identifier in " + key);
            }
            var id = Identifier.tryParse(entry.getAsString());
            if (id == null || !seen.add(id)) throw new IllegalArgumentException("Invalid or duplicate effect " + entry);
            var found = BuiltInRegistries.MOB_EFFECT.get(id);
            if (found.isEmpty() && optional) {
                MobCombat.LOGGER.warn("Skipping missing optional modifier {}", id);
                continue;
            }
            var effect = found.orElseThrow(() -> new IllegalArgumentException("Unknown effect " + id));
            if (effect.value().isInstantaneous() || !effect.value().isBeneficial()) {
                throw new IllegalArgumentException("Expected persistent beneficial effect: " + id);
            }
            if (strength != 1 && !DungeonEffects.tiered(effect.value())) {
                throw new IllegalArgumentException("Effect does not support tiered strengths: " + id);
            }
            effects.add(new Modifier(effect, strength - 1, !fixed && DungeonEffects.tiered(effect.value())));
        }
        return List.copyOf(effects);
    }

    private static JsonObject object(JsonElement value, Set<String> keys) {
        return fields(value, keys, Set.of());
    }

    static JsonObject fields(JsonElement input, Set<String> required, Set<String> optional) {
        if (input == null || !input.isJsonObject() || !input.getAsJsonObject().keySet().containsAll(required)
                || input.getAsJsonObject().keySet().stream().anyMatch(k -> !required.contains(k) && !optional.contains(k))) {
            throw new IllegalArgumentException("Expected " + required + " with optional " + optional + ", got " + input);
        }
        return input.getAsJsonObject();
    }

    static Identifier id(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || Identifier.tryParse(value.getAsString()) == null) throw new IllegalArgumentException("Invalid ID " + value);
        return Identifier.parse(value.getAsString());
    }

    static boolean bool(JsonObject data, String key, boolean fallback) {
        if (!data.has(key)) return fallback;
        var value = data.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) throw new IllegalArgumentException("Invalid " + key);
        return value.getAsBoolean();
    }

    static Iterable<JsonElement> array(JsonElement value, int size) {
        if (!value.isJsonArray() || value.getAsJsonArray().size() != size) {
            throw new IllegalArgumentException("Expected " + size + " entries");
        }
        return value.getAsJsonArray();
    }

    static int integer(JsonElement value, int max) {
        double n = number(value, 0, max);
        if (n != Math.rint(n)) throw new IllegalArgumentException("Expected integer, got " + value);
        return (int) n;
    }

    static double number(JsonElement value, double min, double max) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                || !(value.getAsDouble() >= min && value.getAsDouble() <= max)) {
            throw new IllegalArgumentException("Expected number in " + min + ".." + max + ", got " + value);
        }
        return value.getAsDouble();
    }
}
