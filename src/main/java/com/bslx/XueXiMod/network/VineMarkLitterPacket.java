package com.bslx.XueXiMod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** 一份已发布落英的三截权威视图。客户端只按片段范围显示，不参与消费。 */
public final class VineMarkLitterPacket {
    private final boolean present;
    private final UUID fragmentId;
    private final int revision;
    private final UUID ownerId;
    private final int lowInclusive;
    private final int highExclusive;
    private final long expireGameTime;
    private final String dimensionId;
    private final double anchorX;
    private final double anchorY;
    private final double anchorZ;
    private final float yaw;

    public VineMarkLitterPacket(boolean present, UUID fragmentId, int revision, UUID ownerId, int lowInclusive,
                                int highExclusive, long expireGameTime, String dimensionId, double anchorX,
                                double anchorY, double anchorZ, float yaw) {
        this.present = present;
        this.fragmentId = fragmentId;
        this.revision = revision;
        this.ownerId = ownerId;
        this.lowInclusive = lowInclusive;
        this.highExclusive = highExclusive;
        this.expireGameTime = expireGameTime;
        this.dimensionId = dimensionId;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.yaw = yaw;
    }

    public static VineMarkLitterPacket removed(UUID fragmentId) {
        return new VineMarkLitterPacket(false, fragmentId, 0, null, 0, 0, 0L, "", 0.0d, 0.0d, 0.0d, 0.0f);
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, VineMarkLitterPacket.class, VineMarkLitterPacket::encode,
                VineMarkLitterPacket::decode, VineMarkLitterPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(this.present);
        buffer.writeUUID(this.fragmentId);
        if (!this.present) {
            return;
        }
        buffer.writeVarInt(this.revision);
        buffer.writeUUID(this.ownerId);
        buffer.writeVarInt(this.lowInclusive);
        buffer.writeVarInt(this.highExclusive);
        buffer.writeVarLong(this.expireGameTime);
        buffer.writeUtf(this.dimensionId == null ? "" : this.dimensionId, 256);
        buffer.writeDouble(this.anchorX);
        buffer.writeDouble(this.anchorY);
        buffer.writeDouble(this.anchorZ);
        buffer.writeFloat(this.yaw);
    }

    public static VineMarkLitterPacket decode(FriendlyByteBuf buffer) {
        boolean present = buffer.readBoolean();
        UUID fragmentId = buffer.readUUID();
        if (!present) {
            return removed(fragmentId);
        }
        return new VineMarkLitterPacket(true, fragmentId, buffer.readVarInt(), buffer.readUUID(),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readVarLong(), buffer.readUtf(256),
                buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readFloat());
    }

    public static void handle(VineMarkLitterPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> VineMarkLitterBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public boolean present() {
        return this.present;
    }

    public UUID fragmentId() {
        return this.fragmentId;
    }

    public int revision() {
        return this.revision;
    }

    public UUID ownerId() {
        return this.ownerId;
    }

    public int lowInclusive() {
        return this.lowInclusive;
    }

    public int highExclusive() {
        return this.highExclusive;
    }

    public long expireGameTime() {
        return this.expireGameTime;
    }

    public String dimensionId() {
        return this.dimensionId;
    }

    public double anchorX() {
        return this.anchorX;
    }

    public double anchorY() {
        return this.anchorY;
    }

    public double anchorZ() {
        return this.anchorZ;
    }

    public float yaw() {
        return this.yaw;
    }
}
