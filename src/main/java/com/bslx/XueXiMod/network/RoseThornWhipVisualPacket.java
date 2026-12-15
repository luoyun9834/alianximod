package com.bslx.XueXiMod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** 一次棘鞭释放当时的绘制快照。不改命中、插枝或法力账本。 */
public final class RoseThornWhipVisualPacket {
    public static final int MISS = 0;
    public static final int BLOCK = 1;
    public static final int RETRACT = 2;
    public static final int GROWTH = 3;

    private final int casterEntityId;
    private final UUID castId;
    private final double handX;
    private final double handY;
    private final double handZ;
    private final float aimX;
    private final float aimY;
    private final float aimZ;
    private final double limitX;
    private final double limitY;
    private final double limitZ;
    private final int targetEntityId;
    private final UUID targetId;
    private final double surfaceX;
    private final double surfaceY;
    private final double surfaceZ;
    private final int outcome;
    private final int addedBranch;

    public RoseThornWhipVisualPacket(int casterEntityId, UUID castId, double handX, double handY, double handZ,
                                     float aimX, float aimY, float aimZ, double limitX, double limitY, double limitZ,
                                     int targetEntityId, UUID targetId, double surfaceX, double surfaceY,
                                     double surfaceZ, int outcome, int addedBranch) {
        this.casterEntityId = casterEntityId;
        this.castId = castId;
        this.handX = handX;
        this.handY = handY;
        this.handZ = handZ;
        this.aimX = aimX;
        this.aimY = aimY;
        this.aimZ = aimZ;
        this.limitX = limitX;
        this.limitY = limitY;
        this.limitZ = limitZ;
        this.targetEntityId = targetEntityId;
        this.targetId = targetId;
        this.surfaceX = surfaceX;
        this.surfaceY = surfaceY;
        this.surfaceZ = surfaceZ;
        this.outcome = outcome;
        this.addedBranch = addedBranch;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, RoseThornWhipVisualPacket.class, RoseThornWhipVisualPacket::encode,
                RoseThornWhipVisualPacket::decode, RoseThornWhipVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerPlayer caster, UUID castId, double handX, double handY, double handZ,
                            float aimX, float aimY, float aimZ, double limitX, double limitY, double limitZ,
                            int targetEntityId, UUID targetId, double surfaceX, double surfaceY, double surfaceZ,
                            int outcome, int addedBranch) {
        if (caster == null || caster.level() == null || caster.level().isClientSide() || castId == null) {
            return;
        }
        RoseThornWhipVisualPacket packet = new RoseThornWhipVisualPacket(caster.getId(), castId,
                handX, handY, handZ, aimX, aimY, aimZ, limitX, limitY, limitZ,
                targetEntityId, targetId, surfaceX, surfaceY, surfaceZ, outcome, addedBranch);
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> caster), packet);
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.casterEntityId);
        buffer.writeUUID(this.castId);
        buffer.writeDouble(this.handX);
        buffer.writeDouble(this.handY);
        buffer.writeDouble(this.handZ);
        buffer.writeFloat(this.aimX);
        buffer.writeFloat(this.aimY);
        buffer.writeFloat(this.aimZ);
        buffer.writeDouble(this.limitX);
        buffer.writeDouble(this.limitY);
        buffer.writeDouble(this.limitZ);
        buffer.writeVarInt(this.targetEntityId);
        buffer.writeBoolean(this.targetId != null);
        if (this.targetId != null) {
            buffer.writeUUID(this.targetId);
        }
        buffer.writeDouble(this.surfaceX);
        buffer.writeDouble(this.surfaceY);
        buffer.writeDouble(this.surfaceZ);
        buffer.writeByte(this.outcome);
        buffer.writeByte(this.addedBranch);
    }

    public static RoseThornWhipVisualPacket decode(FriendlyByteBuf buffer) {
        int casterEntityId = buffer.readVarInt();
        UUID castId = buffer.readUUID();
        double handX = buffer.readDouble();
        double handY = buffer.readDouble();
        double handZ = buffer.readDouble();
        float aimX = buffer.readFloat();
        float aimY = buffer.readFloat();
        float aimZ = buffer.readFloat();
        double limitX = buffer.readDouble();
        double limitY = buffer.readDouble();
        double limitZ = buffer.readDouble();
        int targetEntityId = buffer.readVarInt();
        UUID targetId = buffer.readBoolean() ? buffer.readUUID() : null;
        return new RoseThornWhipVisualPacket(casterEntityId, castId, handX, handY, handZ, aimX, aimY, aimZ,
                limitX, limitY, limitZ, targetEntityId, targetId, buffer.readDouble(), buffer.readDouble(),
                buffer.readDouble(), buffer.readByte(), buffer.readByte());
    }

    public static void handle(RoseThornWhipVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> RoseThornWhipVisualBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public int casterEntityId() {
        return this.casterEntityId;
    }

    public UUID castId() {
        return this.castId;
    }

    public double handX() {
        return this.handX;
    }

    public double handY() {
        return this.handY;
    }

    public double handZ() {
        return this.handZ;
    }

    public float aimX() {
        return this.aimX;
    }

    public float aimY() {
        return this.aimY;
    }

    public float aimZ() {
        return this.aimZ;
    }

    public double limitX() {
        return this.limitX;
    }

    public double limitY() {
        return this.limitY;
    }

    public double limitZ() {
        return this.limitZ;
    }

    public int targetEntityId() {
        return this.targetEntityId;
    }

    public UUID targetId() {
        return this.targetId;
    }

    public double surfaceX() {
        return this.surfaceX;
    }

    public double surfaceY() {
        return this.surfaceY;
    }

    public double surfaceZ() {
        return this.surfaceZ;
    }

    public int outcome() {
        return this.outcome;
    }

    public int addedBranch() {
        return this.addedBranch;
    }
}
