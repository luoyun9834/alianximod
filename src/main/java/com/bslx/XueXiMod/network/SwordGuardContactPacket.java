package com.bslx.XueXiMod.network;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** 架剑已经弹开这一次正面攻击。客户端只在这一刻亮一次刃缘，不延长窗口。 */
public final class SwordGuardContactPacket {
    private final UUID casterId;
    private final long contactTick;

    public SwordGuardContactPacket(UUID casterId, long contactTick) {
        this.casterId = casterId;
        this.contactTick = contactTick;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, SwordGuardContactPacket.class, SwordGuardContactPacket::encode,
                SwordGuardContactPacket::decode, SwordGuardContactPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** 发给正在看这位招架者的客户端，包括招架者自己。 */
    public static void send(ServerPlayer player) {
        if (player == null || player.level() == null || player.level().isClientSide()) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new SwordGuardContactPacket(player.getUUID(), player.level().getGameTime()));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUUID(this.casterId);
        buffer.writeLong(this.contactTick);
    }

    public static SwordGuardContactPacket decode(FriendlyByteBuf buffer) {
        return new SwordGuardContactPacket(buffer.readUUID(), buffer.readLong());
    }

    public static void handle(SwordGuardContactPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> SwordGuardContactBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public UUID casterId() {
        return this.casterId;
    }

    public long contactTick() {
        return this.contactTick;
    }
}
