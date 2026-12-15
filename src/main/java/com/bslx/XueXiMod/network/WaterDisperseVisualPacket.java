package com.bslx.XueXiMod.network;

import java.util.Optional;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** 一次成功排澜的外观。只发给看见施术者的客户端，不延长判定。 */
public final class WaterDisperseVisualPacket {
    private final double feetX;
    private final double feetY;
    private final double feetZ;
    private final float forwardX;
    private final float forwardZ;
    private final long castToken;

    public WaterDisperseVisualPacket(
            double feetX, double feetY, double feetZ, float forwardX, float forwardZ, long castToken) {
        this.feetX = feetX;
        this.feetY = feetY;
        this.feetZ = feetZ;
        this.forwardX = forwardX;
        this.forwardZ = forwardZ;
        this.castToken = castToken;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, WaterDisperseVisualPacket.class, WaterDisperseVisualPacket::encode,
                WaterDisperseVisualPacket::decode, WaterDisperseVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** 施术者和正在追踪他的旁观者各收到这一次。 */
    public static void send(ServerPlayer player, double feetX, double feetY, double feetZ,
                            float forwardX, float forwardZ) {
        if (player == null || player.level() == null || player.level().isClientSide()) {
            return;
        }
        long castToken = player.getUUID().getMostSignificantBits()
                ^ (player.level().getGameTime() << 17)
                ^ 0x57445632L;
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new WaterDisperseVisualPacket(feetX, feetY, feetZ, forwardX, forwardZ, castToken));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeDouble(this.feetX);
        buffer.writeDouble(this.feetY);
        buffer.writeDouble(this.feetZ);
        buffer.writeFloat(this.forwardX);
        buffer.writeFloat(this.forwardZ);
        buffer.writeLong(this.castToken);
    }

    public static WaterDisperseVisualPacket decode(FriendlyByteBuf buffer) {
        return new WaterDisperseVisualPacket(buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
                buffer.readFloat(), buffer.readFloat(), buffer.readLong());
    }

    public static void handle(WaterDisperseVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> WaterDisperseVisualBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public double feetX() {
        return this.feetX;
    }

    public double feetY() {
        return this.feetY;
    }

    public double feetZ() {
        return this.feetZ;
    }

    public float forwardX() {
        return this.forwardX;
    }

    public float forwardZ() {
        return this.forwardZ;
    }

    public long castToken() {
        return this.castToken;
    }
}
