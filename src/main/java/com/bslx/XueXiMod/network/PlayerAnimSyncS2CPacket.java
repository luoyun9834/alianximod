package com.bslx.XueXiMod.network;

import java.util.Optional;
import java.util.function.Supplier;

import com.bslx.XueXiMod.playeranim.PlayerAnimLayer;
import com.bslx.XueXiMod.playeranim.PlayerAnimPacketSchema;
import com.bslx.XueXiMod.playeranim.PlayerAnimTempo;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

/** 服务端发给客户端的玩家动画指令。字段里没有客户端动画类。 */
public final class PlayerAnimSyncS2CPacket {
    private final boolean valid;
    private final int schema;
    private final int mode;
    private final int entityId;
    private final ResourceLocation animationId;
    private final PlayerAnimLayer layer;
    private final float playbackRate;
    private final int fadeTicks;
    private final boolean upperBodyOnly;
    private final int stopMask;

    private PlayerAnimSyncS2CPacket(
            boolean valid,
            int schema,
            int mode,
            int entityId,
            ResourceLocation animationId,
            PlayerAnimLayer layer,
            float playbackRate,
            int fadeTicks,
            boolean upperBodyOnly,
            int stopMask) {
        this.valid = valid;
        this.schema = schema;
        this.mode = mode;
        this.entityId = entityId;
        this.animationId = animationId;
        this.layer = layer;
        this.playbackRate = playbackRate;
        this.fadeTicks = fadeTicks;
        this.upperBodyOnly = upperBodyOnly;
        this.stopMask = stopMask;
    }

    public static PlayerAnimSyncS2CPacket play(
            int entityId,
            ResourceLocation animationId,
            PlayerAnimLayer layer,
            float playbackRate,
            int requestedFadeTicks,
            boolean upperBodyOnly) {
        boolean finite = Float.isFinite(playbackRate);
        boolean valid = entityId >= 0 && animationId != null && layer != null && finite;
        return new PlayerAnimSyncS2CPacket(
                valid,
                PlayerAnimPacketSchema.SCHEMA,
                PlayerAnimPacketSchema.PLAY,
                entityId,
                animationId,
                layer,
                PlayerAnimTempo.sanitizePlayback(playbackRate),
                Math.max(requestedFadeTicks, 0),
                upperBodyOnly,
                0);
    }

    public static PlayerAnimSyncS2CPacket stop(int entityId, int stopMask) {
        boolean known = stopMask == PlayerAnimPacketSchema.BOTH_BODY
                || PlayerAnimLayer.fromWire(stopMask) != null;
        boolean valid = entityId >= 0 && stopMask >= 0 && known;
        return new PlayerAnimSyncS2CPacket(
                valid,
                PlayerAnimPacketSchema.SCHEMA,
                PlayerAnimPacketSchema.STOP,
                entityId,
                null,
                null,
                1.0F,
                0,
                false,
                stopMask);
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(
                messageId,
                PlayerAnimSyncS2CPacket.class,
                PlayerAnimSyncS2CPacket::encode,
                PlayerAnimSyncS2CPacket::decode,
                PlayerAnimSyncS2CPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.schema);
        buffer.writeByte(this.mode);
        buffer.writeVarInt(this.entityId);
        if (this.mode == PlayerAnimPacketSchema.STOP) {
            buffer.writeVarInt(Math.max(this.stopMask, 0));
            return;
        }
        buffer.writeUtf(this.animationId == null ? "" : this.animationId.toString(), 256);
        buffer.writeByte(this.layer == null ? 0 : this.layer.wireCode());
        buffer.writeFloat(this.playbackRate);
        buffer.writeVarInt(Math.max(this.fadeTicks, 0));
        buffer.writeBoolean(this.upperBodyOnly);
    }

    public static PlayerAnimSyncS2CPacket decode(FriendlyByteBuf buffer) {
        int schema = buffer.readVarInt();
        int mode = buffer.readByte();
        int entityId = buffer.readVarInt();
        if (PlayerAnimPacketSchema.decide(schema, mode) == PlayerAnimPacketSchema.Decision.STOP) {
            int stopMask = buffer.readVarInt();
            boolean known = stopMask == PlayerAnimPacketSchema.BOTH_BODY
                    || PlayerAnimLayer.fromWire(stopMask) != null;
            boolean valid = entityId >= 0 && stopMask >= 0 && known;
            return new PlayerAnimSyncS2CPacket(
                    valid,
                    schema,
                    mode,
                    entityId,
                    null,
                    null,
                    1.0F,
                    0,
                    false,
                    stopMask);
        }
        if (PlayerAnimPacketSchema.decide(schema, mode) != PlayerAnimPacketSchema.Decision.PLAY) {
            return new PlayerAnimSyncS2CPacket(
                    false, schema, mode, entityId, null, null, 1.0F, 0, false, 0);
        }
        String animationText = buffer.readUtf(256);
        int wireCode = buffer.readByte();
        float playbackRate = buffer.readFloat();
        int fadeTicks = buffer.readVarInt();
        boolean upperBodyOnly = buffer.readBoolean();
        ResourceLocation animationId = ResourceLocation.tryParse(animationText);
        PlayerAnimLayer layer = PlayerAnimLayer.fromWire(wireCode);
        boolean valid = entityId >= 0 && animationId != null && layer != null
                && Float.isFinite(playbackRate) && fadeTicks >= 0;
        return new PlayerAnimSyncS2CPacket(
                valid,
                schema,
                mode,
                entityId,
                animationId,
                layer,
                PlayerAnimTempo.sanitizePlayback(playbackRate),
                Math.max(fadeTicks, 0),
                upperBodyOnly,
                0);
    }

    public static void handle(PlayerAnimSyncS2CPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        if (packet == null || !packet.valid || context.getDirection() != NetworkDirection.PLAY_TO_CLIENT) {
            return;
        }
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.bslx.XueXiMod.client.playeranim.PlayerAnimClient.accept(packet)));
    }

    public boolean valid() {
        return this.valid;
    }

    public int schema() {
        return this.schema;
    }

    public int mode() {
        return this.mode;
    }

    public int entityId() {
        return this.entityId;
    }

    public ResourceLocation animationId() {
        return this.animationId;
    }

    public PlayerAnimLayer layer() {
        return this.layer;
    }

    public float playbackRate() {
        return this.playbackRate;
    }

    public int fadeTicks() {
        return this.fadeTicks;
    }

    public boolean upperBodyOnly() {
        return this.upperBodyOnly;
    }

    public int stopMask() {
        return this.stopMask;
    }

    public boolean stop() {
        return PlayerAnimPacketSchema.decide(this.schema, this.mode) == PlayerAnimPacketSchema.Decision.STOP
                && this.valid;
    }
}
