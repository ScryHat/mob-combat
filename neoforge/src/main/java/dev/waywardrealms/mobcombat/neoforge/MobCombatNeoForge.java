package dev.waywardrealms.mobcombat.neoforge;

import dev.waywardrealms.mobcombat.MobCombat;
import dev.waywardrealms.mobcombat.AttackSync;
import dev.waywardrealms.mobcombat.dungeon.DungeonEffects;
import dev.waywardrealms.mobcombat.dungeon.DungeonEncounters;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

@Mod(MobCombat.ID)
public final class MobCombatNeoForge {
    public MobCombatNeoForge(IEventBus bus) {
        DeferredRegister<MobEffect> effects = DeferredRegister.create(Registries.MOB_EFFECT, MobCombat.ID);
        for (var effect : DungeonEffects.values()) effects.register(effect.id.getPath(), effect::create);
        effects.register(bus);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> DungeonEncounters.register(event.getDispatcher()));
        bus.addListener(MobCombatNeoForge::registerPayload);
        NeoForge.EVENT_BUS.addListener(MobCombatNeoForge::startTracking);
        MobCombat.initialize(FMLPaths.CONFIGDIR.get(), mob ->
                PacketDistributor.sendToPlayersTrackingEntity(mob, AttackSync.of(mob)));
    }

    private static void registerPayload(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(AttackSync.TYPE, AttackSync.CODEC, (payload, context) ->
                context.enqueueWork(() -> payload.apply(context.player().level())));
    }

    private static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof Mob mob && event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, AttackSync.of(mob));
        }
    }
}
