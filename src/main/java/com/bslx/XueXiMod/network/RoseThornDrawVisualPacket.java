package com.bslx.XueXiMod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** 一次已提交曳棘的绘制事实。失败不发。不回写落英、法力或束缚账本。 */
public final class RoseThornDrawVisualPacket {
    public static final int COMMIT = 1;
    public static final int RELEASE = 2;
    public static final int DISMISS = 3;

    public static final int INSIDE = 0;
    public static final int ENTERED = 1;
    public static final int WALL = 2;
    public static final int OUTSIDE = 3;

    private final int kind;
    private final int stage;
    private final int outcome;
    private final UUID eventId;
    private final UUID casterId;
    private final UUID targetId;
    private final int targetEntityId;
    private final UUID fragmentId;
    private final int slot;
    private final int ageTicks;
    private final int bindAgeTicks;
    private final double anchorX;
    private final double anchorY;
    private final double anchorZ;
    private final double fromX;
    private final double fromY;
    private final double fromZ;
    private final double toX;
    private final double toY;
    private final double toZ;
    private final boolean crossed;

    public RoseThornDrawVisualPacket(int kind, int stage, int outcome, UUID eventId, UUID casterId, UUID targetId,
                                     int targetEntityId, UUID fragmentId, int slot, int ageTicks, int bindAgeTicks,
                                     double anchorX, double anchorY, double anchorZ, double fromX, double fromY,
                                     double fromZ, double toX, double toY, double toZ, boolean crossed) {
        this.kind = kind;
        this.stage = stage;
        this.outcome = outcome;
        this.eventId = eventId;
        this.casterId = casterId;
        this.targetId = targetId;
        this.targetEntityId = targetEntityId;
        this.fragmentId = fragmentId;
        this.slot = slot;
        this.ageTicks = ageTicks;
        this.bindAgeTicks = bindAgeTicks;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.fromX = fromX;
        this.fromY = fromY;
        this.fromZ = fromZ;
        this.toX = toX;
        this.toY = toY;
        this.toZ = toZ;
        this.crossed = crossed;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, RoseThornDrawVisualPacket.class, RoseThornDrawVisualPacket::encode,
                RoseThornDrawVisualPacket::decode, RoseThornDrawVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(Entity target, RoseThornDrawVisualPacket packet) {
        if (packet == null || target == null || target.level().isClientSide() || !target.isAddedToWorld()) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target), packet);
    }

    public static void send(ServerLevel level, RoseThornDrawVisualPacket packet) {
        if (packet == null || level == null) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), packet);
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.kind);
        buffer.writeVarInt(this.stage);
        buffer.writeVarInt(this.outcome);
        buffer.writeUUID(this.eventId);
        buffer.writeBoolean(this.casterId != null);
        if (this.casterId != null) {
            buffer.writeUUID(this.casterId);
        }
        buffer.writeBoolean(this.targetId != null);
        if (this.targetId != null) {
            buffer.writeUUID(this.targetId);
        }
        buffer.writeVarInt(this.targetEntityId);
        buffer.writeBoolean(this.fragmentId != null);
        if (this.fragmentId != null) {
            buffer.writeUUID(this.fragmentId);
        }
        buffer.writeVarInt(this.slot);
        buffer.writeVarInt(this.ageTicks);
        buffer.writeVarInt(this.bindAgeTicks);
        buffer.writeDouble(this.anchorX);
        buffer.writeDouble(this.anchorY);
        buffer.writeDouble(this.anchorZ);
        buffer.writeDouble(this.fromX);
        buffer.writeDouble(this.fromY);
        buffer.writeDouble(this.fromZ);
        buffer.writeDouble(this.toX);
        buffer.writeDouble(this.toY);
        buffer.writeDouble(this.toZ);
        buffer.writeBoolean(this.crossed);
    }

    public static RoseThornDrawVisualPacket decode(FriendlyByteBuf buffer) {
        int kind = buffer.readVarInt();
        int stage = buffer.readVarInt();
        int outcome = buffer.readVarInt();
        UUID eventId = buffer.readUUID();
        UUID casterId = buffer.readBoolean() ? buffer.readUUID() : null;
        UUID targetId = buffer.readBoolean() ? buffer.readUUID() : null;
        int targetEntityId = buffer.readVarInt();
        UUID fragmentId = buffer.readBoolean() ? buffer.readUUID() : null;
        return new RoseThornDrawVisualPacket(kind, stage, outcome, eventId, casterId, targetId, targetEntityId,
                fragmentId, buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readDouble(),
                buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
                buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
                buffer.readBoolean());
    }

    public static void handle(RoseThornDrawVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> RoseThornDrawVisualBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public int kind() {
        return this.kind;
    }

    public int stage() {
        return this.stage;
    }

    public int outcome() {
        return this.outcome;
    }

    public UUID eventId() {
        return this.eventId;
    }

    public UUID casterId() {
        return this.casterId;
    }

    public UUID targetId() {
        return this.targetId;
    }

    public int targetEntityId() {
        return this.targetEntityId;
    }

    public UUID fragmentId() {
        return this.fragmentId;
    }

    public int slot() {
        return this.slot;
    }

    public int ageTicks() {
        return this.ageTicks;
    }

    public int bindAgeTicks() {
        return this.bindAgeTicks;
    }

    public double anchorX() {
        return this.anchorX;
    }

    public double anchorY() {
        return this.anchorY;
    }

    public double anchorZ() {
        return this.anchorZ;
    }

    public double fromX() {
        return this.fromX;
    }

    public double fromY() {
        return this.fromY;
    }

    public double fromZ() {
        return this.fromZ;
    }

    public double toX() {
        return this.toX;
    }

    public double toY() {
        return this.toY;
    }

    public double toZ() {
        return this.toZ;
    }

    public boolean crossed() {
        return this.crossed;
    }

    public RoseThornDrawVisualPacket aged(int ageTicks) {
        return new RoseThornDrawVisualPacket(this.kind, this.stage, this.outcome, this.eventId, this.casterId,
                this.targetId, this.targetEntityId, this.fragmentId, this.slot, ageTicks, this.bindAgeTicks,
                this.anchorX, this.anchorY, this.anchorZ, this.fromX, this.fromY, this.fromZ, this.toX, this.toY,
                this.toZ, this.crossed);
    }
}
