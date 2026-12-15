package com.bslx.XueXiMod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

/** 引导姿态和拳面层的外观事件。只跟随真实引导组，不改变攻击结算。 */
public final class GuidedReleaseVisualPacket {
    public static final int BEGIN = 1;
    public static final int ATTACK = 2;
    public static final int COMPLETE = 3;
    public static final int CANCEL = 4;

    private final int entityId;
    private final int kind;
    private final int committedCount;
    private final int memberCount;
    private final int openingTicks;
    private final long token;
    private final int style;

    public GuidedReleaseVisualPacket(int entityId, int kind, int committedCount, int memberCount,
                                     int openingTicks, long token) {
        this(entityId, kind, committedCount, memberCount, openingTicks, token, 0);
    }

    public GuidedReleaseVisualPacket(int entityId, int kind, int committedCount, int memberCount,
                                     int openingTicks, long token, int style) {
        this.entityId = entityId;
        this.kind = kind;
        this.committedCount = committedCount;
        this.memberCount = memberCount;
        this.openingTicks = openingTicks;
        this.token = token;
        this.style = style == 1 ? 1 : 0;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, GuidedReleaseVisualPacket.class, GuidedReleaseVisualPacket::encode,
                GuidedReleaseVisualPacket::decode, GuidedReleaseVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerPlayer player, int kind, int committedCount, int memberCount,
                            int openingTicks, long token) {
        send(player, kind, committedCount, memberCount, openingTicks, token, 0);
    }

    public static void send(ServerPlayer player, int kind, int committedCount, int memberCount,
                            int openingTicks, long token, int style) {
        if (player == null || player.level() == null || player.level().isClientSide()) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new GuidedReleaseVisualPacket(player.getId(), kind, committedCount, memberCount, openingTicks, token, style));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.entityId);
        buffer.writeByte(this.kind);
        buffer.writeVarInt(this.committedCount);
        buffer.writeVarInt(this.memberCount);
        buffer.writeVarInt(this.openingTicks);
        buffer.writeLong(this.token);
        buffer.writeByte(this.style);
    }

    public static GuidedReleaseVisualPacket decode(FriendlyByteBuf buffer) {
        int entityId = buffer.readVarInt();
        int kind = buffer.readByte();
        int committedCount = buffer.readVarInt();
        int memberCount = buffer.readVarInt();
        int openingTicks = buffer.readVarInt();
        long token = buffer.readLong();
        int style = buffer.isReadable() ? buffer.readByte() : 0;
        return new GuidedReleaseVisualPacket(entityId, kind, committedCount, memberCount, openingTicks, token, style);
    }

    public static void handle(GuidedReleaseVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> GuidedReleaseVisualBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public int entityId() {
        return this.entityId;
    }

    public int kind() {
        return this.kind;
    }

    public int committedCount() {
        return this.committedCount;
    }

    public int memberCount() {
        return this.memberCount;
    }

    public int openingTicks() {
        return this.openingTicks;
    }

    public long token() {
        return this.token;
    }

    /** 0 是原引导拳面，1 是五指拳心剑。 */
    public int style() {
        return this.style;
    }
}
