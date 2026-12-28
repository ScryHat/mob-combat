package dev.waywardrealms.mobcombat.fabric;

import dev.waywardrealms.mobcombat.AttackSync;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class MobCombatFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(AttackSync.TYPE, (payload, context) ->
                context.client().execute(() -> payload.apply(context.player().level())));
    }
}
