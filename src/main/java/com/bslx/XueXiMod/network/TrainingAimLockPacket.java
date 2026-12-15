package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.training.TrainingAimClient;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** 只发给锁定者本人。开或清都带维度、UUID 和当前实体编号。 */
public final class TrainingAimLockPacket {
    private final boolean active;
    private final ResourceKey<Level> dimension;
    private final UUID targetId;
    private final int entityId;

    public TrainingAimLockPacket(boolean active, ResourceKey<Level> dimension, UUID targetId, int entityId) {
        this.active = active;
        this.dimension = dimension;
        this.targetId = targetId;
        this.entityId = entityId;
    }

    public static void register(SimpleChannel channel, int messageIndex) {
        channel.registerMessage(messageIndex, TrainingAimLockPacket.class,
                TrainingAimLockPacket::encode, TrainingAimLockPacket::decode,
                TrainingAimLockPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    private void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(this.active);
        buffer.writeResourceLocation(this.dimension.location());
        buffer.writeUUID(this.targetId);
        buffer.writeVarInt(this.entityId);
    }

    private static TrainingAimLockPacket decode(FriendlyByteBuf buffer) {
        boolean active = buffer.readBoolean();
        ResourceLocation location = buffer.readResourceLocation();
        UUID targetId = buffer.readUUID();
        int entityId = buffer.readVarInt();
        return new TrainingAimLockPacket(active,
                ResourceKey.create(Registries.DIMENSION, location), targetId, entityId);
    }

    private static void handle(TrainingAimLockPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> TrainingAimClient.accept(
                packet.active, packet.dimension, packet.targetId, packet.entityId));
        context.setPacketHandled(true);
    }
}
