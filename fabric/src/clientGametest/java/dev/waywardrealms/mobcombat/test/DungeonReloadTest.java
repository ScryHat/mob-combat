package dev.waywardrealms.mobcombat.test;

import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.dungeon.DungeonEffects;
import dev.waywardrealms.mobcombat.dungeon.EncounterConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Objects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

final class DungeonReloadTest {
    private DungeonReloadTest() {}

    static void verify(MinecraftServer server, ServerLevel level) {
        server.setDifficulty(Difficulty.NORMAL, true);
        var repository = server.getPackRepository();
        var initial = new ArrayList<>(repository.getSelectedIds());
        try (var input = Objects.requireNonNull(DungeonReloadTest.class.getResourceAsStream("/fixtures/encounters.json"))) {
            var fixture = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            var root = Files.createTempDirectory(Files.createDirectories(server.getWorldPath(LevelResource.DATAPACK_DIR)), "ranks-");
            Files.writeString(root.resolve("pack.mcmeta"),
                    "{\"pack\":{\"description\":\"Rank reload test\",\"min_format\":[107,1],\"max_format\":[107,1]}}");
            var file = root.resolve("data").resolve(EncounterConfig.FILE.getNamespace()).resolve(EncounterConfig.FILE.getPath());
            Files.createDirectories(file.getParent());
            var champions = fixture.replace("[25, 25, 25, 25]", "[0, 0, 0, 100]");
            Files.writeString(file, champions.replace("[70, 25, 5]", "[0, 0, 100]"));
            repository.reload();
            var packs = new ArrayList<>(initial);
            packs.add("file/" + root.getFileName());
            server.reloadResources(packs).join();
            var champion = enroll(server, level);
            var armor = BuiltInRegistries.MOB_EFFECT.get(DungeonEffects.ARMORED.id).orElseThrow();
            if (champion.getMaxHealth() != 80 || champion.getActiveEffects().size() != 3
                    || champion.getEffect(armor).getAmplifier() != 2) {
                throw new AssertionError("Reloaded pack did not force Champion");
            }
            Files.writeString(file, champions.replace("[70, 25, 5]", "[100, 0, 0]"));
            server.reloadResources(packs).join();
            if (enroll(server, level).getEffect(armor).getAmplifier() != 0 || champion.getEffect(armor).getAmplifier() != 2) {
                throw new AssertionError("Reloaded strength weights must affect new modifiers only");
            }
            Files.writeString(file, fixture.replace("[25, 25, 25, 25]", "[100, 0, 0, 0]"));
            server.reloadResources(packs).join();
            var normal = enroll(server, level);
            if (!((Combatant) normal).waywardDungeonRank().name().equals("normal")
                    || normal.getMaxHealth() != 20 || champion.getMaxHealth() != 80) {
                throw new AssertionError("Reload must affect new encounters only");
            }
            server.reloadResources(initial).join();
            if (((Combatant) enroll(server, level)).waywardDungeonRank().enrolled()) {
                throw new AssertionError("Removing the pack must disable enrollment, not retain stale weights");
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static Zombie enroll(MinecraftServer server, ServerLevel level) {
        var position = level.players().getFirst().position().add(4, 0, 0);
        var bounds = new AABB(position, position).inflate(1);
        var existing = level.getEntities(EntityTypes.ZOMBIE, bounds, Zombie::isAlive);
        var source = server.createCommandSourceStack().withLevel(level).withPosition(position);
        server.getCommands().performPrefixedCommand(source, "execute summon minecraft:zombie run wrmobcombat enroll 1");
        return level.getEntities(EntityTypes.ZOMBIE, bounds, zombie -> !existing.contains(zombie)).getFirst();
    }
}
