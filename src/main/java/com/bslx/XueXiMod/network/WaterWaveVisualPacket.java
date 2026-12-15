package com.bslx.XueXiMod.network;

import java.util.Optional;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** 一次实扣后的浪外观。只发给看见施术者的客户端，不延长判定。 */
public final class WaterWaveVisualPacket {
    private final double feetX;
    private final double feetY;
    private final double feetZ;
    private final float forwardX;
    private final float forwardZ;
    private final float spent;
    private final long castToken;

    public WaterWaveVisualPacket(
            double feetX, double feetY, double feetZ, float forwardX, float forwardZ, float spent, long castToken) {
        this.feetX = feetX;
        this.feetY = feetY;
        this.feetZ = feetZ;
        this.forwardX = forwardX;
        this.forwardZ = forwardZ;
        this.spent = spent;
        this.castToken = castToken;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, WaterWaveVisualPacket.class, WaterWaveVisualPacket::encode,
                WaterWaveVisualPacket::decode, WaterWaveVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** 施术者和正在追踪他的旁观者各收到这一次。 */
    public static void send(ServerPlayer player, double feetX, double feetY, double feetZ,
                            float forwardX, float forwardZ, float spent) {
        if (player == null || player.level() == null || player.level().isClientSide() || !(spent >= 1.0F)) {
            return;
        }
        long castToken = player.getUUID().getMostSignificantBits()
                ^ (player.level().getGameTime() << 17)
                ^ Float.floatToIntBits(spent);
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new WaterWaveVisualPacket(feetX, feetY, feetZ, forwardX, forwardZ, spent, castToken));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeDouble(this.feetX);
        buffer.writeDouble(this.feetY);
        buffer.writeDouble(this.feetZ);
        buffer.writeFloat(this.forwardX);
        buffer.writeFloat(this.forwardZ);
        buffer.writeFloat(this.spent);
        buffer.writeLong(this.castToken);
    }

    public static WaterWaveVisualPacket decode(FriendlyByteBuf buffer) {
        return new WaterWaveVisualPacket(buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readLong());
    }

    public static void handle(WaterWaveVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> WaterWaveVisualBridge.accept(packet));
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

    public float spent() {
        return this.spent;
    }

    public long castToken() {
        return this.castToken;
    }
}
