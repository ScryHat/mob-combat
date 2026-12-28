package dev.waywardrealms.mobcombat;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

public record AttackSync(int entityId, long startedAt, int duration, int windup,
                         int shape, boolean twoHanded, float yaw, float pitch,
                         double telegraphReach) implements CustomPacketPayload {
    public static final Type<AttackSync> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MobCombat.ID, "attack_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AttackSync> CODEC =
            StreamCodec.ofMember(AttackSync::write, AttackSync::read);

    public static AttackSync of(Mob mob) {
        Combatant state = (Combatant) mob;
        return new AttackSync(mob.getId(), state.waywardStartedAt(), state.waywardDuration(),
                state.waywardWindup(), state.waywardShape(), state.waywardTwoHanded(),
                state.waywardYaw(), state.waywardPitch(), state.waywardTelegraphReach());
    }

    public void apply(Level level) {
        if (level.getEntity(entityId) instanceof Combatant state) {
            state.waywardVisual(startedAt, duration, windup, shape, twoHanded, yaw, pitch, telegraphReach);
        } else {
            MobCombat.LOGGER.warn("Received mob combat state before tracked entity {} exists", entityId);
        }
    }

    private static AttackSync read(RegistryFriendlyByteBuf buffer) {
        return new AttackSync(buffer.readVarInt(), buffer.readLong(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(),
                buffer.readFloat(), buffer.readFloat(), buffer.readDouble());
    }

    private void write(RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeLong(startedAt);
        buffer.writeVarInt(duration);
        buffer.writeVarInt(windup);
        buffer.writeVarInt(shape);
        buffer.writeBoolean(twoHanded);
        buffer.writeFloat(yaw);
        buffer.writeFloat(pitch);
        buffer.writeDouble(telegraphReach);
    }

    @Override public Type<AttackSync> type() { return TYPE; }
}
