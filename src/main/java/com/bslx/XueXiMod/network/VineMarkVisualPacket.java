package com.bslx.XueXiMod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** 一份缠枝的当前视觉快照。只供客户端显示，不回写技能账本。 */
public final class VineMarkVisualPacket {
    private final int entityId;
    private final UUID targetId;
    private final UUID casterId;
    private final int branches;
    private final boolean bud;
    private final boolean bound;
    private final boolean blooming;
    private final boolean woundVisible;
    private final int bleedPulse;
    private final int bleedLevel;
    private final boolean bleedFinishing;
    private final long revision;

    public VineMarkVisualPacket(int entityId, UUID targetId, UUID casterId, int branches, boolean bud,
                                boolean bound, boolean blooming, boolean woundVisible, int bleedPulse,
                                int bleedLevel, boolean bleedFinishing, long revision) {
        this.entityId = entityId;
        this.targetId = targetId;
        this.casterId = casterId;
        this.branches = branches;
        this.bud = bud;
        this.bound = bound;
        this.blooming = blooming;
        this.woundVisible = woundVisible;
        this.bleedPulse = bleedPulse;
        this.bleedLevel = bleedLevel;
        this.bleedFinishing = bleedFinishing;
        this.revision = revision;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, VineMarkVisualPacket.class, VineMarkVisualPacket::encode,
                VineMarkVisualPacket::decode, VineMarkVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.entityId);
        buffer.writeUUID(this.targetId);
        buffer.writeBoolean(this.casterId != null);
        if (this.casterId != null) {
            buffer.writeUUID(this.casterId);
        }
        buffer.writeVarInt(this.branches);
        buffer.writeBoolean(this.bud);
        buffer.writeBoolean(this.bound);
        buffer.writeBoolean(this.blooming);
        buffer.writeBoolean(this.woundVisible);
        buffer.writeVarInt(this.bleedPulse);
        buffer.writeVarInt(this.bleedLevel);
        buffer.writeBoolean(this.bleedFinishing);
        buffer.writeVarLong(this.revision);
    }

    public static VineMarkVisualPacket decode(FriendlyByteBuf buffer) {
        int entityId = buffer.readVarInt();
        UUID targetId = buffer.readUUID();
        UUID casterId = buffer.readBoolean() ? buffer.readUUID() : null;
        return new VineMarkVisualPacket(entityId, targetId, casterId, buffer.readVarInt(), buffer.readBoolean(),
                buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readBoolean(), buffer.readVarLong());
    }

    public static void handle(VineMarkVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> VineMarkVisualBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public int entityId() {
        return this.entityId;
    }

    public UUID targetId() {
        return this.targetId;
    }

    public UUID casterId() {
        return this.casterId;
    }

    public int branches() {
        return this.branches;
    }

    public boolean bud() {
        return this.bud;
    }

    public boolean bound() {
        return this.bound;
    }

    public boolean blooming() {
        return this.blooming;
    }

    public boolean woundVisible() {
        return this.woundVisible;
    }

    public int bleedPulse() {
        return this.bleedPulse;
    }

    public int bleedLevel() {
        return this.bleedLevel;
    }

    public boolean bleedFinishing() {
        return this.bleedFinishing;
    }

    public long revision() {
        return this.revision;
    }
}
