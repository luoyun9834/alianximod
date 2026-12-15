package com.bslx.XueXiMod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** 一处真实落点的伏棘外观快照。不改伤害、去重或落英账本。 */
public final class RoseBriarBloomVisualPacket {
    public static final int PRESENT = 0;
    public static final int STRIKE = 1;
    public static final int NATURAL_END = 2;
    public static final int REMOVE = 3;

    private final int kind;
    private final UUID windowId;
    private final int seedIndex;
    private final String dimensionId;
    private final double x;
    private final double y;
    private final double z;
    private final long eventTick;
    private final long naturalEndTick;

    public RoseBriarBloomVisualPacket(int kind, UUID windowId, int seedIndex, String dimensionId,
                                      double x, double y, double z, long eventTick, long naturalEndTick) {
        this.kind = kind;
        this.windowId = windowId;
        this.seedIndex = seedIndex;
        this.dimensionId = dimensionId == null ? "" : dimensionId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.eventTick = eventTick;
        this.naturalEndTick = naturalEndTick;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, RoseBriarBloomVisualPacket.class, RoseBriarBloomVisualPacket::encode,
                RoseBriarBloomVisualPacket::decode, RoseBriarBloomVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerLevel level, int kind, UUID windowId, int seedIndex,
                            double x, double y, double z, long eventTick, long naturalEndTick) {
        if (level == null || windowId == null || seedIndex < 0 || seedIndex > 2) {
            return;
        }
        RoseBriarBloomVisualPacket packet = new RoseBriarBloomVisualPacket(kind, windowId, seedIndex,
                level.dimension().location().toString(), x, y, z, eventTick, naturalEndTick);
        for (ServerPlayer watcher : level.players()) {
            ModNetwork.sendToPlayer(watcher, packet);
        }
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeByte(this.kind);
        buffer.writeUUID(this.windowId);
        buffer.writeByte(this.seedIndex);
        buffer.writeUtf(this.dimensionId, 256);
        buffer.writeDouble(this.x);
        buffer.writeDouble(this.y);
        buffer.writeDouble(this.z);
        buffer.writeVarLong(this.eventTick);
        buffer.writeVarLong(this.naturalEndTick);
    }

    public static RoseBriarBloomVisualPacket decode(FriendlyByteBuf buffer) {
        return new RoseBriarBloomVisualPacket(buffer.readByte(), buffer.readUUID(), buffer.readByte(),
                buffer.readUtf(256), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
                buffer.readVarLong(), buffer.readVarLong());
    }

    public static void handle(RoseBriarBloomVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> RoseBriarBloomVisualBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public int kind() {
        return this.kind;
    }

    public UUID windowId() {
        return this.windowId;
    }

    public int seedIndex() {
        return this.seedIndex;
    }

    public String dimensionId() {
        return this.dimensionId;
    }

    public double x() {
        return this.x;
    }

    public double y() {
        return this.y;
    }

    public double z() {
        return this.z;
    }

    public long eventTick() {
        return this.eventTick;
    }

    public long naturalEndTick() {
        return this.naturalEndTick;
    }
}
