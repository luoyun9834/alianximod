package com.bslx.XueXiMod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** 飞花已经成立的外观。不携带法力、冷却或伤害。 */
public final class PeachFlyingVisualPacket {
    public static final int BEGIN = 1;
    public static final int IMPACT = 2;
    public static final int MISS = 3;
    public static final int PIECE_LIMIT = 256;

    private final int kind;
    private final UUID shotId;
    private final int entityId;
    private final UUID fragmentId;
    private final int pieceCount;
    private final int lotIndex;
    private final int intervalLow;
    private final int intervalHigh;
    private final int capacityUnits;
    private final boolean layoutKnown;
    private final double lotX;
    private final double lotY;
    private final double lotZ;
    private final double normalX;
    private final double normalY;
    private final double normalZ;
    private final double supportHalfAcross;
    private final double supportHalfAlong;
    private final double spawnX;
    private final double spawnY;
    private final double spawnZ;
    private final double directionX;
    private final double directionY;
    private final double directionZ;
    private final double sideX;
    private final double sideY;
    private final double sideZ;
    private final double speed;
    private final int lifetimeTicks;
    private final long startGameTime;
    private final double hitX;
    private final double hitY;
    private final double hitZ;
    private final double hitNormalX;
    private final double hitNormalY;
    private final double hitNormalZ;
    private final long eventGameTime;
    private final UUID layoutRootId;

    public PeachFlyingVisualPacket(int kind, UUID shotId, int entityId, UUID fragmentId, int pieceCount,
                                   int lotIndex, int intervalLow, int intervalHigh, int capacityUnits,
                                   boolean layoutKnown, Vec3 lot, Vec3 normal, double supportHalfAcross,
                                   double supportHalfAlong, Vec3 spawn, Vec3 direction, Vec3 side,
                                   double speed, int lifetimeTicks, long startGameTime, Vec3 hit, Vec3 hitNormal,
                                   long eventGameTime) {
        this(kind, shotId, entityId, fragmentId, pieceCount, lotIndex, intervalLow, intervalHigh, capacityUnits,
                layoutKnown, lot, normal, supportHalfAcross, supportHalfAlong, spawn, direction, side, speed,
                lifetimeTicks, startGameTime, hit, hitNormal, eventGameTime, null);
    }

    public PeachFlyingVisualPacket(int kind, UUID shotId, int entityId, UUID fragmentId, int pieceCount,
                                   int lotIndex, int intervalLow, int intervalHigh, int capacityUnits,
                                   boolean layoutKnown, Vec3 lot, Vec3 normal, double supportHalfAcross,
                                   double supportHalfAlong, Vec3 spawn, Vec3 direction, Vec3 side,
                                   double speed, int lifetimeTicks, long startGameTime, Vec3 hit, Vec3 hitNormal,
                                   long eventGameTime, UUID layoutRootId) {
        this.kind = kind;
        this.shotId = shotId == null ? new UUID(0L, 0L) : shotId;
        this.entityId = entityId;
        this.fragmentId = fragmentId == null ? new UUID(0L, 0L) : fragmentId;
        this.pieceCount = Math.max(0, Math.min(PIECE_LIMIT, pieceCount));
        this.lotIndex = Math.max(0, lotIndex);
        this.intervalLow = intervalLow;
        this.intervalHigh = intervalHigh;
        this.capacityUnits = Math.max(0, capacityUnits);
        this.layoutKnown = layoutKnown;
        this.lotX = finite(lot == null ? 0.0d : lot.x);
        this.lotY = finite(lot == null ? 0.0d : lot.y);
        this.lotZ = finite(lot == null ? 0.0d : lot.z);
        this.normalX = finite(normal == null ? 0.0d : normal.x);
        this.normalY = finite(normal == null ? 1.0d : normal.y);
        this.normalZ = finite(normal == null ? 0.0d : normal.z);
        this.supportHalfAcross = Math.max(0.0d, finite(supportHalfAcross));
        this.supportHalfAlong = Math.max(0.0d, finite(supportHalfAlong));
        this.spawnX = finite(spawn == null ? 0.0d : spawn.x);
        this.spawnY = finite(spawn == null ? 0.0d : spawn.y);
        this.spawnZ = finite(spawn == null ? 0.0d : spawn.z);
        this.directionX = finite(direction == null ? 0.0d : direction.x);
        this.directionY = finite(direction == null ? 0.0d : direction.y);
        this.directionZ = finite(direction == null ? 1.0d : direction.z);
        this.sideX = finite(side == null ? 1.0d : side.x);
        this.sideY = finite(side == null ? 0.0d : side.y);
        this.sideZ = finite(side == null ? 0.0d : side.z);
        this.speed = Math.max(0.0d, finite(speed));
        this.lifetimeTicks = Math.max(0, lifetimeTicks);
        this.startGameTime = startGameTime;
        this.hitX = finite(hit == null ? 0.0d : hit.x);
        this.hitY = finite(hit == null ? 0.0d : hit.y);
        this.hitZ = finite(hit == null ? 0.0d : hit.z);
        this.hitNormalX = finite(hitNormal == null ? 0.0d : hitNormal.x);
        this.hitNormalY = finite(hitNormal == null ? 1.0d : hitNormal.y);
        this.hitNormalZ = finite(hitNormal == null ? 0.0d : hitNormal.z);
        this.eventGameTime = eventGameTime;
        this.layoutRootId = layoutRootId;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, PeachFlyingVisualPacket.class, PeachFlyingVisualPacket::encode,
                PeachFlyingVisualPacket::decode, PeachFlyingVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerPlayer player, Entity body, PeachFlyingVisualPacket packet) {
        if (packet == null || player == null || player.level() == null || player.level().isClientSide()) {
            return;
        }
        if (body != null && body.isAddedToWorld() && !body.level().isClientSide()) {
            ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> body), packet);
            if (!player.getUUID().equals(body.getUUID())) {
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
            return;
        }
        Vec3 position = body == null ? packet.hit() : body.position();
        if (player.level() instanceof ServerLevel level && position != null) {
            ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                    position.x, position.y, position.z, 80.0d, level.dimension())), packet);
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendNear(ServerLevel level, Vec3 position, ServerPlayer player, PeachFlyingVisualPacket packet) {
        send(player, null, packet);
        if (level == null || position == null || packet == null) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                position.x, position.y, position.z, 80.0d, level.dimension())), packet);
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeByte(this.kind);
        buffer.writeUUID(this.shotId);
        buffer.writeVarInt(this.entityId);
        buffer.writeUUID(this.fragmentId);
        buffer.writeVarInt(this.pieceCount);
        buffer.writeVarInt(this.lotIndex);
        buffer.writeVarInt(this.intervalLow);
        buffer.writeVarInt(this.intervalHigh);
        buffer.writeVarInt(this.capacityUnits);
        buffer.writeBoolean(this.layoutKnown);
        writeVec(buffer, this.lotX, this.lotY, this.lotZ);
        writeVec(buffer, this.normalX, this.normalY, this.normalZ);
        buffer.writeDouble(this.supportHalfAcross);
        buffer.writeDouble(this.supportHalfAlong);
        writeVec(buffer, this.spawnX, this.spawnY, this.spawnZ);
        writeVec(buffer, this.directionX, this.directionY, this.directionZ);
        writeVec(buffer, this.sideX, this.sideY, this.sideZ);
        buffer.writeDouble(this.speed);
        buffer.writeVarInt(this.lifetimeTicks);
        buffer.writeLong(this.startGameTime);
        writeVec(buffer, this.hitX, this.hitY, this.hitZ);
        writeVec(buffer, this.hitNormalX, this.hitNormalY, this.hitNormalZ);
        buffer.writeLong(this.eventGameTime);
        buffer.writeBoolean(this.layoutRootId != null);
        if (this.layoutRootId != null) {
            buffer.writeUUID(this.layoutRootId);
        }
    }

    public static PeachFlyingVisualPacket decode(FriendlyByteBuf buffer) {
        int kind = buffer.readByte();
        UUID shotId = buffer.readUUID();
        int entityId = buffer.readVarInt();
        UUID fragmentId = buffer.readUUID();
        int pieceCount = buffer.readVarInt();
        int lotIndex = buffer.readVarInt();
        int intervalLow = buffer.readVarInt();
        int intervalHigh = buffer.readVarInt();
        int capacityUnits = buffer.readVarInt();
        boolean layoutKnown = buffer.readBoolean();
        Vec3 lot = readVec(buffer);
        Vec3 normal = readVec(buffer);
        double supportHalfAcross = buffer.readDouble();
        double supportHalfAlong = buffer.readDouble();
        Vec3 spawn = readVec(buffer);
        Vec3 direction = readVec(buffer);
        Vec3 side = readVec(buffer);
        double speed = buffer.readDouble();
        int lifetimeTicks = buffer.readVarInt();
        long startGameTime = buffer.readLong();
        Vec3 hit = readVec(buffer);
        Vec3 hitNormal = readVec(buffer);
        long eventGameTime = buffer.readLong();
        UUID layoutRootId = buffer.isReadable() && buffer.readBoolean() ? buffer.readUUID() : null;
        if ((kind != BEGIN && kind != IMPACT && kind != MISS) || pieceCount < 0 || pieceCount > PIECE_LIMIT
                || lot == null || normal == null || spawn == null || direction == null || side == null
                || hit == null || hitNormal == null) {
            return new PeachFlyingVisualPacket(0, shotId, entityId, fragmentId, 0, 0, 0, 0, 0, false,
                    Vec3.ZERO, new Vec3(0.0d, 1.0d, 0.0d), 0.0d, 0.0d, Vec3.ZERO, new Vec3(0.0d, 0.0d, 1.0d),
                    new Vec3(1.0d, 0.0d, 0.0d), 0.0d, 0, 0L, Vec3.ZERO, new Vec3(0.0d, 1.0d, 0.0d), 0L, null);
        }
        return new PeachFlyingVisualPacket(kind, shotId, entityId, fragmentId, pieceCount, lotIndex, intervalLow,
                intervalHigh, capacityUnits, layoutKnown, lot, normal, supportHalfAcross, supportHalfAlong,
                spawn, direction, side, speed, lifetimeTicks, startGameTime, hit, hitNormal, eventGameTime,
                layoutRootId);
    }

    public static void handle(PeachFlyingVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> PeachFlyingVisualBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public int kind() {
        return this.kind;
    }

    public UUID shotId() {
        return this.shotId;
    }

    public int entityId() {
        return this.entityId;
    }

    public UUID fragmentId() {
        return this.fragmentId;
    }

    public int pieceCount() {
        return this.pieceCount;
    }

    public int lotIndex() {
        return this.lotIndex;
    }

    public int intervalLow() {
        return this.intervalLow;
    }

    public int intervalHigh() {
        return this.intervalHigh;
    }

    public int capacityUnits() {
        return this.capacityUnits;
    }

    public boolean layoutKnown() {
        return this.layoutKnown;
    }

    public Vec3 lot() {
        return new Vec3(this.lotX, this.lotY, this.lotZ);
    }

    public Vec3 normal() {
        return new Vec3(this.normalX, this.normalY, this.normalZ);
    }

    public double supportHalfAcross() {
        return this.supportHalfAcross;
    }

    public double supportHalfAlong() {
        return this.supportHalfAlong;
    }

    public Vec3 spawn() {
        return new Vec3(this.spawnX, this.spawnY, this.spawnZ);
    }

    public Vec3 direction() {
        return new Vec3(this.directionX, this.directionY, this.directionZ);
    }

    public Vec3 side() {
        return new Vec3(this.sideX, this.sideY, this.sideZ);
    }

    public double speed() {
        return this.speed;
    }

    public int lifetimeTicks() {
        return this.lifetimeTicks;
    }

    public long startGameTime() {
        return this.startGameTime;
    }

    public Vec3 hit() {
        return new Vec3(this.hitX, this.hitY, this.hitZ);
    }

    public Vec3 hitNormal() {
        return new Vec3(this.hitNormalX, this.hitNormalY, this.hitNormalZ);
    }

    public long eventGameTime() {
        return this.eventGameTime;
    }

    public UUID layoutRootId() {
        return this.layoutRootId;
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

    private static double finite(double value) {
        return Double.isFinite(value) ? value : 0.0d;
    }
}
