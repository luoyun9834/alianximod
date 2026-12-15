package com.bslx.XueXiMod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** 聚瓣已经取走的外观。不携带法力、冷却或伤害。 */
public final class PeachGatheredVisualPacket {
    public static final int BEGIN = 1;
    public static final int CLEAR = 2;
    public static final int LOT_LIMIT = 4;
    public static final int PIECE_LIMIT = 6;

    private final int kind;
    private final UUID gatherId;
    private final String dimensionId;
    private final double centerX;
    private final double centerY;
    private final double centerZ;
    private final double centerNormalX;
    private final double centerNormalY;
    private final double centerNormalZ;
    private final long startGameTime;
    private final int gatherTicks;
    private final List<LotFact> lots;

    public PeachGatheredVisualPacket(int kind, UUID gatherId, String dimensionId, Vec3 center, Vec3 centerNormal,
                                     long startGameTime, int gatherTicks, List<LotFact> lots) {
        this.kind = kind;
        this.gatherId = gatherId == null ? new UUID(0L, 0L) : gatherId;
        this.dimensionId = dimensionId == null ? "" : dimensionId;
        this.centerX = finite(center == null ? 0.0d : center.x);
        this.centerY = finite(center == null ? 0.0d : center.y);
        this.centerZ = finite(center == null ? 0.0d : center.z);
        Vec3 normal = unit(centerNormal);
        this.centerNormalX = normal.x;
        this.centerNormalY = normal.y;
        this.centerNormalZ = normal.z;
        this.startGameTime = startGameTime;
        this.gatherTicks = Math.max(0, gatherTicks);
        this.lots = List.copyOf(lots == null ? List.of() : lots);
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, PeachGatheredVisualPacket.class, PeachGatheredVisualPacket::encode,
                PeachGatheredVisualPacket::decode, PeachGatheredVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sendNear(ServerLevel level, Vec3 position, ServerPlayer owner, PeachGatheredVisualPacket packet) {
        if (level == null || position == null || packet == null) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                position.x, position.y, position.z, 80.0d, level.dimension())), packet);
        if (owner != null && owner.level() == level && owner.distanceToSqr(position) > 80.0d * 80.0d) {
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> owner), packet);
        }
    }

    public static void sendTo(ServerPlayer watcher, PeachGatheredVisualPacket packet) {
        if (watcher == null || packet == null) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> watcher), packet);
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeByte(this.kind);
        buffer.writeUUID(this.gatherId);
        buffer.writeUtf(this.dimensionId, 128);
        writeVec(buffer, this.centerX, this.centerY, this.centerZ);
        writeVec(buffer, this.centerNormalX, this.centerNormalY, this.centerNormalZ);
        buffer.writeLong(this.startGameTime);
        buffer.writeVarInt(this.gatherTicks);
        buffer.writeVarInt(this.lots.size());
        for (LotFact lot : this.lots) {
            lot.encode(buffer);
        }
    }

    public static PeachGatheredVisualPacket decode(FriendlyByteBuf buffer) {
        int kind = buffer.readByte();
        UUID gatherId = buffer.readUUID();
        String dimensionId = buffer.readUtf(128);
        Vec3 center = readVec(buffer);
        Vec3 normal = readVec(buffer);
        long startGameTime = buffer.readLong();
        int gatherTicks = buffer.readVarInt();
        int count = buffer.readVarInt();
        if ((kind != BEGIN && kind != CLEAR) || center == null || normal == null
                || count < 0 || count > LOT_LIMIT) {
            return new PeachGatheredVisualPacket(0, gatherId, dimensionId, Vec3.ZERO,
                    new Vec3(0.0d, 1.0d, 0.0d), 0L, 0, List.of());
        }
        List<LotFact> lots = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            LotFact lot = LotFact.decode(buffer);
            if (lot == null) {
                return new PeachGatheredVisualPacket(0, gatherId, dimensionId, Vec3.ZERO,
                        new Vec3(0.0d, 1.0d, 0.0d), 0L, 0, List.of());
            }
            lots.add(lot);
        }
        return new PeachGatheredVisualPacket(kind, gatherId, dimensionId, center, normal,
                startGameTime, gatherTicks, lots);
    }

    public static void handle(PeachGatheredVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> PeachGatheredVisualBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public int kind() {
        return this.kind;
    }

    public UUID gatherId() {
        return this.gatherId;
    }

    public String dimensionId() {
        return this.dimensionId;
    }

    public Vec3 center() {
        return new Vec3(this.centerX, this.centerY, this.centerZ);
    }

    public Vec3 centerNormal() {
        return new Vec3(this.centerNormalX, this.centerNormalY, this.centerNormalZ);
    }

    public long startGameTime() {
        return this.startGameTime;
    }

    public int gatherTicks() {
        return this.gatherTicks;
    }

    public List<LotFact> lots() {
        return this.lots;
    }

    private static void writeVec(FriendlyByteBuf buffer, double worldX, double worldY, double worldZ) {
        buffer.writeDouble(worldX);
        buffer.writeDouble(worldY);
        buffer.writeDouble(worldZ);
    }

    private static Vec3 readVec(FriendlyByteBuf buffer) {
        double worldX = buffer.readDouble();
        double worldY = buffer.readDouble();
        double worldZ = buffer.readDouble();
        if (!Double.isFinite(worldX) || !Double.isFinite(worldY) || !Double.isFinite(worldZ)) {
            return null;
        }
        return new Vec3(worldX, worldY, worldZ);
    }

    private static Vec3 unit(Vec3 vector) {
        if (vector == null || vector.lengthSqr() < 1.0E-8d) {
            return new Vec3(0.0d, 1.0d, 0.0d);
        }
        return vector.normalize();
    }

    private static double finite(double value) {
        return Double.isFinite(value) ? value : 0.0d;
    }

    public record LotFact(UUID fragmentId, int pieces, int lotIndex, int intervalLow, int intervalHigh,
                          int capacityUnits, boolean layoutKnown, Vec3 position, Vec3 normal,
                          double supportHalfAcross, double supportHalfAlong, UUID layoutRootId) {
        public LotFact {
            fragmentId = fragmentId == null ? new UUID(0L, 0L) : fragmentId;
            pieces = Math.max(0, Math.min(PIECE_LIMIT, pieces));
            lotIndex = Math.max(0, lotIndex);
            capacityUnits = Math.max(0, capacityUnits);
            position = position == null ? Vec3.ZERO : position;
            normal = unit(normal);
            supportHalfAcross = Math.max(0.0d, finite(supportHalfAcross));
            supportHalfAlong = Math.max(0.0d, finite(supportHalfAlong));
        }

        private void encode(FriendlyByteBuf buffer) {
            buffer.writeUUID(this.fragmentId);
            buffer.writeVarInt(this.pieces);
            buffer.writeVarInt(this.lotIndex);
            buffer.writeVarInt(this.intervalLow);
            buffer.writeVarInt(this.intervalHigh);
            buffer.writeVarInt(this.capacityUnits);
            buffer.writeBoolean(this.layoutKnown);
            writeVec(buffer, this.position.x, this.position.y, this.position.z);
            writeVec(buffer, this.normal.x, this.normal.y, this.normal.z);
            buffer.writeDouble(this.supportHalfAcross);
            buffer.writeDouble(this.supportHalfAlong);
            buffer.writeBoolean(this.layoutRootId != null);
            if (this.layoutRootId != null) {
                buffer.writeUUID(this.layoutRootId);
            }
        }

        private static LotFact decode(FriendlyByteBuf buffer) {
            UUID fragmentId = buffer.readUUID();
            int pieces = buffer.readVarInt();
            int lotIndex = buffer.readVarInt();
            int intervalLow = buffer.readVarInt();
            int intervalHigh = buffer.readVarInt();
            int capacityUnits = buffer.readVarInt();
            boolean layoutKnown = buffer.readBoolean();
            Vec3 position = readVec(buffer);
            Vec3 normal = readVec(buffer);
            double across = buffer.readDouble();
            double along = buffer.readDouble();
            UUID rootId = buffer.readBoolean() ? buffer.readUUID() : null;
            if (position == null || normal == null || pieces < 0 || pieces > PIECE_LIMIT) {
                return null;
            }
            return new LotFact(fragmentId, pieces, lotIndex, intervalLow, intervalHigh, capacityUnits,
                    layoutKnown, position, normal, across, along, rootId);
        }
    }
}
