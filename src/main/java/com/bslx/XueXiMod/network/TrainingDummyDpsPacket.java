package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.training.TrainingDummyDpsBridge;
import com.bslx.XueXiMod.training.TrainingDummyEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

/** 只携带服务端已经算好的 DPS。客户端不从聊天或本地化文本反推。 */
public final class TrainingDummyDpsPacket {
    final int dummyId;
    final long revision;
    final double perSecond;

    public TrainingDummyDpsPacket(int dummyId, long revision, double perSecond) {
        this.dummyId = dummyId;
        this.revision = revision;
        this.perSecond = perSecond;
    }

    public int dummyId() {
        return this.dummyId;
    }

    public long revision() {
        return this.revision;
    }

    public double perSecond() {
        return this.perSecond;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, TrainingDummyDpsPacket.class,
                TrainingDummyDpsPacket::encode, TrainingDummyDpsPacket::decode,
                TrainingDummyDpsPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerPlayer viewer, TrainingDummyEntity dummy, long revision, double perSecond) {
        if (viewer == null || dummy == null || viewer.level() != dummy.level()
                || !Double.isFinite(perSecond) || perSecond <= 0.0D) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                new TrainingDummyDpsPacket(dummy.getId(), revision, perSecond));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.dummyId);
        buffer.writeVarLong(this.revision);
        buffer.writeDouble(this.perSecond);
    }

    public static TrainingDummyDpsPacket decode(FriendlyByteBuf buffer) {
        return new TrainingDummyDpsPacket(buffer.readVarInt(), buffer.readVarLong(), buffer.readDouble());
    }

    private static void handle(TrainingDummyDpsPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> TrainingDummyDpsBridge.accept(packet.dummyId, packet.revision, packet.perSecond));
        context.setPacketHandled(true);
    }
}
