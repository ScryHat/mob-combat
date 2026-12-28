package dev.waywardrealms.mobcombat;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Mob;

public record CombatConfig(boolean enabled, int fallbackInterval, Map<String, Integer> mobIntervals) {
    public CombatConfig {
        validateInterval(fallbackInterval);
        mobIntervals = Map.copyOf(mobIntervals);
        mobIntervals.values().forEach(CombatConfig::validateInterval);
    }

    public static CombatConfig load(Path configDirectory) {
        Path file = configDirectory.resolve("wayward-realms-mob-combat.properties");
        Properties values = new Properties();
        try {
            if (Files.exists(file)) {
                try (Reader reader = Files.newBufferedReader(file)) {
                    values.load(reader);
                }
            } else {
                values.setProperty("enabled", "true");
                values.setProperty("fallback_interval_ticks", "20");
                Files.createDirectories(configDirectory);
                try (Writer writer = Files.newBufferedWriter(file)) {
                    values.store(writer, "Normal weapon cooldown scaled by intrinsic speed (reference 4). Unarmed fallback: 20 ticks. Per-type intrinsic override: minecraft.zombie.interval_ticks=20");
                }
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read/write mob combat config " + file, exception);
        }
        String enabled = values.getProperty("enabled", "true");
        if (!enabled.equals("true") && !enabled.equals("false")) {
            throw new IllegalArgumentException("enabled must be true or false in " + file);
        }
        Map<String, Integer> intervals = new HashMap<>();
        for (String key : values.stringPropertyNames()) {
            if (key.endsWith(".interval_ticks")) {
                intervals.put(key.substring(0, key.length() - ".interval_ticks".length()), Integer.parseInt(values.getProperty(key)));
            } else if (!key.equals("enabled") && !key.equals("fallback_interval_ticks")) {
                throw new IllegalArgumentException("Unknown mob combat setting: " + key);
            }
        }
        return new CombatConfig(Boolean.parseBoolean(enabled),
                Integer.parseInt(values.getProperty("fallback_interval_ticks", "20")), intervals);
    }

    public Integer override(Mob mob) {
        return mobIntervals.get(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString().replace(':', '.'));
    }

    private static void validateInterval(int value) {
        if (value < 2 || value > 1200) {
            throw new IllegalArgumentException("Mob baseline interval must be between 2 and 1200 ticks");
        }
    }
}
