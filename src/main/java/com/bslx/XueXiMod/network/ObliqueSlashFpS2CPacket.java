package com.bslx.XueXiMod.network;

import java.util.UUID;
import java.util.function.Supplier;

import com.bslx.XueXiMod.client.action.oblique.ObliqueSlashFpViews;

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

/**
 * 只向施放者发送普通斩击单放的第一人称事实：一次起播，以及每个真实受击目标一次位置。
 */
public final class ObliqueSlashFpS2CPacket {
    public static final int START = 1;
    public static final int HIT = 2;

    private final int kind;
    private final boolean valid;
    private final ResourceKey<Level> dimension;
    private final UUID ownerId;
    private final UUID castId;
    private final long sequence;
    private final int ownerEntityId;
    private final long serverStartTick;
    private final int retainTicks;
    private final UUID targetId;
    private final int targetEntityId;
    private final double hitX;
    private final double hitY;
    private final double hitZ;
    private final double offsetX;
    private final double offsetY;
    private final double offsetZ;

    private ObliqueSlashFpS2CPacket(
            int kind,
            boolean valid,
            ResourceKey<Level> dimension,
            UUID ownerId,
            UUID castId,
            long sequence,
            int ownerEntityId,
            long serverStartTick,
            int retainTicks,
            UUID targetId,
            int targetEntityId,
            double hitX,
            double hitY,
            double hitZ,
            double offsetX,
            double offsetY,
            double offsetZ) {
        this.kind = kind;
        this.valid = valid;
        this.dimension = dimension;
        this.ownerId = ownerId;
        this.castId = castId;
        this.sequence = sequence;
        this.ownerEntityId = ownerEntityId;
        this.serverStartTick = serverStartTick;
        this.retainTicks = retainTicks;
        this.targetId = targetId;
        this.targetEntityId = targetEntityId;
        this.hitX = hitX;
        this.hitY = hitY;
        this.hitZ = hitZ;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
    }

    public static ObliqueSlashFpS2CPacket start(
            ResourceKey<Level> dimension, UUID ownerId, UUID castId, long sequence,
            int ownerEntityId, long serverStartTick, int retainTicks) {
        boolean valid = dimension != null && ownerId != null && castId != null && sequence >= 1L
                && ownerEntityId >= 0 && serverStartTick >= 0L && retainTicks >= 1;
        return new ObliqueSlashFpS2CPacket(
                START, valid, dimension, ownerId, castId, sequence, ownerEntityId, serverStartTick,
                retainTicks, null, -1, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    public static ObliqueSlashFpS2CPacket hit(
            ResourceKey<Level> dimension, UUID ownerId, UUID castId, long sequence,
            UUID targetId, int targetEntityId, double hitX, double hitY, double hitZ,
            double offsetX, double offsetY, double offsetZ) {
        boolean finite = Double.isFinite(hitX) && Double.isFinite(hitY) && Double.isFinite(hitZ)
                && Double.isFinite(offsetX) && Double.isFinite(offsetY) && Double.isFinite(offsetZ);
        boolean valid = dimension != null && ownerId != null && castId != null && targetId != null
                && sequence >= 1L && targetEntityId >= 0 && finite;
        return new ObliqueSlashFpS2CPacket(
                HIT, valid, dimension, ownerId, castId, sequence, -1, 0L,
                0, targetId, targetEntityId, hitX, hitY, hitZ, offsetX, offsetY, offsetZ);
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(
                messageId,
                ObliqueSlashFpS2CPacket.class,
                ObliqueSlashFpS2CPacket::encode,
                ObliqueSlashFpS2CPacket::decode,
                ObliqueSlashFpS2CPacket::handle,
                java.util.Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeByte(this.kind);
        buffer.writeBoolean(this.valid);
        if (!this.valid || this.dimension == null || this.ownerId == null || this.castId == null) {
            return;
        }
        buffer.writeResourceLocation(this.dimension.location());
        buffer.writeUUID(this.ownerId);
        buffer.writeUUID(this.castId);
        buffer.writeLong(this.sequence);
        if (this.kind == START) {
            buffer.writeVarInt(this.ownerEntityId);
            buffer.writeLong(this.serverStartTick);
            buffer.writeVarInt(this.retainTicks);
            return;
        }
        buffer.writeUUID(this.targetId);
        buffer.writeVarInt(this.targetEntityId);
        buffer.writeDouble(this.hitX);
        buffer.writeDouble(this.hitY);
        buffer.writeDouble(this.hitZ);
        buffer.writeDouble(this.offsetX);
        buffer.writeDouble(this.offsetY);
        buffer.writeDouble(this.offsetZ);
    }

    public static ObliqueSlashFpS2CPacket decode(FriendlyByteBuf buffer) {
        int kind = buffer.readByte();
        if (!buffer.readBoolean() || (kind != START && kind != HIT)) {
            return invalid(kind);
        }
        ResourceLocation dimensionId = buffer.readResourceLocation();
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, dimensionId);
        UUID ownerId = buffer.readUUID();
        UUID castId = buffer.readUUID();
        long sequence = buffer.readLong();
        if (kind == START) {
            return start(dimension, ownerId, castId, sequence,
                    buffer.readVarInt(), buffer.readLong(), buffer.readVarInt());
        }
        return hit(dimension, ownerId, castId, sequence, buffer.readUUID(), buffer.readVarInt(),
                buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
                buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    public static void handle(ObliqueSlashFpS2CPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        if (packet == null || !packet.valid || context.getDirection() != NetworkDirection.PLAY_TO_CLIENT) {
            return;
        }
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ObliqueSlashFpViews.accept(packet)));
    }

    private static ObliqueSlashFpS2CPacket invalid(int kind) {
        return new ObliqueSlashFpS2CPacket(
                kind, false, null, null, null, 0L, -1, 0L, 0, null, -1,
                0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    public int kind() {
        return kind;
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

    public long serverStartTick() {
        return serverStartTick;
    }

    public int retainTicks() {
        return retainTicks;
    }

    public UUID targetId() {
        return targetId;
    }

    public int targetEntityId() {
        return targetEntityId;
    }

    public double hitX() {
        return hitX;
    }

    public double hitY() {
        return hitY;
    }

    public double hitZ() {
        return hitZ;
    }

    public double offsetX() {
        return offsetX;
    }

    public double offsetY() {
        return offsetY;
    }

    public double offsetZ() {
        return offsetZ;
    }
}
