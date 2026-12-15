package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.training.TrainingDummyEntity;
import com.bslx.XueXiMod.training.TrainingDummyReportBridge;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** 向实际观察者发送一份假人报告。观察者可以不是伤害来源。 */
public final class TrainingDummyReportPacket {
    private static final int MAXIMUM_ROWS = 8;
    private static final int MAXIMUM_COMPONENT = 8192;
    private final int dummyId;
    private final UUID casterId;
    private final long castOrder;
    private final long roundOrder;
    private final UUID reportId;
    private final long revision;
    private final List<Component> lines;

    public int dummyId() {
        return this.dummyId;
    }

    public UUID viewerId() {
        return this.casterId;
    }

    public long castOrder() {
        return this.castOrder;
    }

    public long roundOrder() {
        return this.roundOrder;
    }

    public UUID reportId() {
        return this.reportId;
    }

    public long revision() {
        return this.revision;
    }

    public List<Component> lines() {
        return this.lines;
    }

    public TrainingDummyReportPacket(int dummyId, UUID casterId, long castOrder, long roundOrder,
                                     UUID reportId, long revision, List<Component> lines) {
        this.dummyId = dummyId;
        this.casterId = casterId;
        this.castOrder = castOrder;
        this.roundOrder = roundOrder;
        this.reportId = reportId;
        this.revision = revision;
        this.lines = clip(lines);
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, TrainingDummyReportPacket.class,
                TrainingDummyReportPacket::encode, TrainingDummyReportPacket::decode,
                TrainingDummyReportPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerLevel level, TrainingDummyEntity dummy, UUID casterId,
                            long castOrder, long roundOrder, UUID reportId, long revision, List<Component> lines) {
        ServerPlayer viewer = level == null || level.getServer() == null || casterId == null
                ? null : level.getServer().getPlayerList().getPlayer(casterId);
        send(viewer, dummy, casterId, castOrder, roundOrder, reportId, revision, lines);
    }

    public static void send(ServerPlayer viewer, TrainingDummyEntity dummy, UUID viewerId,
                            long castOrder, long roundOrder, UUID reportId, long revision, List<Component> lines) {
        if (viewer == null || dummy == null || viewer.level() != dummy.level() || viewerId == null || reportId == null
                || lines == null || lines.isEmpty()) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                new TrainingDummyReportPacket(dummy.getId(), viewerId, castOrder, roundOrder, reportId, revision, lines));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.dummyId);
        buffer.writeUUID(this.casterId);
        buffer.writeVarLong(this.castOrder);
        buffer.writeVarLong(this.roundOrder);
        buffer.writeUUID(this.reportId);
        buffer.writeVarLong(this.revision);
        buffer.writeVarInt(this.lines.size());
        for (Component line : this.lines) {
            buffer.writeComponent(line);
        }
    }

    public static TrainingDummyReportPacket decode(FriendlyByteBuf buffer) {
        int dummyId = buffer.readVarInt();
        UUID casterId = buffer.readUUID();
        long castOrder = buffer.readVarLong();
        long roundOrder = buffer.readVarLong();
        UUID reportId = buffer.readUUID();
        long revision = buffer.readVarLong();
        int count = Math.min(buffer.readVarInt(), MAXIMUM_ROWS);
        List<Component> lines = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            lines.add(buffer.readComponent());
        }
        return new TrainingDummyReportPacket(dummyId, casterId, castOrder, roundOrder, reportId, revision, lines);
    }

    private static void handle(TrainingDummyReportPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> TrainingDummyReportBridge.accept(
                packet.dummyId, packet.casterId, packet.castOrder, packet.roundOrder,
                packet.reportId, packet.revision, packet.lines));
        context.setPacketHandled(true);
    }

    private static List<Component> clip(List<Component> lines) {
        List<Component> clipped = new ArrayList<>();
        if (lines == null) {
            return clipped;
        }
        for (Component line : lines) {
            if (line == null || line.getString().isBlank() || clipped.size() >= MAXIMUM_ROWS) {
                continue;
            }
            String encoded = Component.Serializer.toJson(line);
            if (encoded != null && encoded.length() <= MAXIMUM_COMPONENT) {
                clipped.add(line);
            }
        }
        return List.copyOf(clipped);
    }
}
