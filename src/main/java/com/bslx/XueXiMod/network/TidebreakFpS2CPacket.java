package com.bslx.XueXiMod.network;

import java.util.UUID;
import java.util.function.Supplier;

import com.bslx.XueXiMod.client.action.tidebreak.TidebreakFpViews;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

/** 只向断潮施放者发送一次第一人称起播。世界浅弧仍由已生成的水实体绘制。 */
public final class TidebreakFpS2CPacket {
    private final boolean valid;
    private final ResourceKey<Level> dimension;
    private final UUID ownerId;
    private final UUID castId;
    private final long sequence;
    private final int ownerEntityId;

    private TidebreakFpS2CPacket(
            boolean valid, ResourceKey<Level> dimension, UUID ownerId, UUID castId, long sequence, int ownerEntityId) {
        this.valid = valid;
        this.dimension = dimension;
        this.ownerId = ownerId;
        this.castId = castId;
        this.sequence = sequence;
        this.ownerEntityId = ownerEntityId;
    }

    public static TidebreakFpS2CPacket start(
            ResourceKey<Level> dimension, UUID ownerId, UUID castId, long sequence, int ownerEntityId) {
        boolean valid = dimension != null && ownerId != null && castId != null && sequence >= 1L && ownerEntityId >= 0;
        return new TidebreakFpS2CPacket(valid, dimension, ownerId, castId, sequence, ownerEntityId);
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(
                messageId,
                TidebreakFpS2CPacket.class,
                TidebreakFpS2CPacket::encode,
                TidebreakFpS2CPacket::decode,
                TidebreakFpS2CPacket::handle,
                java.util.Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(valid);
        if (!valid || dimension == null || ownerId == null || castId == null) {
            return;
        }
        buffer.writeResourceLocation(dimension.location());
        buffer.writeUUID(ownerId);
        buffer.writeUUID(castId);
        buffer.writeLong(sequence);
        buffer.writeVarInt(ownerEntityId);
    }

    public static TidebreakFpS2CPacket decode(FriendlyByteBuf buffer) {
        if (!buffer.readBoolean()) {
            return start(null, null, null, 0L, -1);
        }
        ResourceLocation dimensionId = buffer.readResourceLocation();
        return start(
                ResourceKey.create(Registries.DIMENSION, dimensionId),
                buffer.readUUID(), buffer.readUUID(), buffer.readLong(), buffer.readVarInt());
    }

    public static void handle(TidebreakFpS2CPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        if (packet == null || !packet.valid || context.getDirection() != NetworkDirection.PLAY_TO_CLIENT) {
            return;
        }
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TidebreakFpViews.accept(packet)));
    }

    public boolean valid() {
        return valid;
    }

    public ResourceKey<Level> dimension() {
        return dimension;
    }

    public UUID ownerId() {
        return ownerId;
    }

    public UUID castId() {
        return castId;
    }

    public long sequence() {
        return sequence;
    }

    public int ownerEntityId() {
        return ownerEntityId;
    }
}
