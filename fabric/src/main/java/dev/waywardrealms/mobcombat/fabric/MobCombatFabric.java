package dev.waywardrealms.mobcombat.fabric;

import dev.waywardrealms.mobcombat.MobCombat;
import dev.waywardrealms.mobcombat.AttackSync;
import dev.waywardrealms.mobcombat.dungeon.DungeonEffects;
import dev.waywardrealms.mobcombat.dungeon.DungeonEncounters;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Mob;

public final class MobCombatFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        for (var effect : DungeonEffects.values()) {
            Registry.register(BuiltInRegistries.MOB_EFFECT, effect.id, effect.create());
        }
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> DungeonEncounters.register(dispatcher));
        PayloadTypeRegistry.clientboundPlay().register(AttackSync.TYPE, AttackSync.CODEC);
        MobCombat.initialize(FabricLoader.getInstance().getConfigDir(), mob ->
                PlayerLookup.tracking(mob).forEach(player -> ServerPlayNetworking.send(player, AttackSync.of(mob))));
        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (entity instanceof Mob mob) ServerPlayNetworking.send(player, AttackSync.of(mob));
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!ServerPlayNetworking.canSend(handler.player, AttackSync.TYPE)) {
                handler.disconnect(Component.literal("Wayward Realms Mob Combat is required on the client."));
            }
        });
    }
}
