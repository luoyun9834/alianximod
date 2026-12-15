package com.bslx.XueXiMod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

/** 递势短光只跟随已经成功发布的逻辑攻击。不改伤害、间隔或学习图。 */
public final class SequentialAmplifyVisualPacket {
    private final int entityId;
    private final int sequence;
    private final boolean mainHandLeft;

    public SequentialAmplifyVisualPacket(int entityId, int sequence, boolean mainHandLeft) {
        this.entityId = entityId;
        this.sequence = sequence;
        this.mainHandLeft = mainHandLeft;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, SequentialAmplifyVisualPacket.class, SequentialAmplifyVisualPacket::encode,
                SequentialAmplifyVisualPacket::decode, SequentialAmplifyVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerPlayer player, int sequence) {
        if (player == null || sequence < 1 || sequence > 4 || player.level() == null || player.level().isClientSide()) {
            return;
        }
        boolean mainHandLeft = player.getMainArm() == HumanoidArm.LEFT;
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new SequentialAmplifyVisualPacket(player.getId(), sequence, mainHandLeft));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.entityId);
        buffer.writeByte(this.sequence);
        buffer.writeBoolean(this.mainHandLeft);
    }

    public static SequentialAmplifyVisualPacket decode(FriendlyByteBuf buffer) {
        return new SequentialAmplifyVisualPacket(buffer.readVarInt(), buffer.readByte(), buffer.readBoolean());
    }

    public static void handle(SequentialAmplifyVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> SequentialAmplifyVisualBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public int entityId() {
        return this.entityId;
    }

    public int sequence() {
        return this.sequence;
    }

    public boolean mainHandLeft() {
        return this.mainHandLeft;
    }
}
