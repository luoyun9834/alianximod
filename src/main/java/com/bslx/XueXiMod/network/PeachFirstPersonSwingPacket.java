package com.bslx.XueXiMod.network;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import com.bslx.XueXiMod.client.peach.PeachFirstPersonAction;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * 只给施术者本人的一次灼灼桃花普攻视觉事实。
 * 事件号就是服务端这一次普通攻击的动作号，重发不能再选一次动作。
 */
public final class PeachFirstPersonSwingPacket {
    public static final int MISS = 0;
    public static final int BRANCH = 1;
    public static final int BLOOM = 2;

    private final boolean valid;
    private final UUID ownerId;
    private final UUID actionId;
    private final int form;
    private final int branches;

    private PeachFirstPersonSwingPacket(boolean valid, UUID ownerId, UUID actionId, int form, int branches) {
        this.valid = valid;
        this.ownerId = ownerId;
        this.actionId = actionId;
        this.form = form;
        this.branches = branches;
    }

    public static PeachFirstPersonSwingPacket of(ServerPlayer player, UUID actionId, int form, int branches) {
        boolean known = form == MISS || form == BRANCH || form == BLOOM;
        boolean valid = player != null && actionId != null && known && branches >= 0 && branches <= 3;
        return new PeachFirstPersonSwingPacket(valid, valid ? player.getUUID() : null, actionId, form, branches);
    }

    public static void send(ServerPlayer player, UUID actionId, int form, int branches) {
        PeachFirstPersonSwingPacket packet = of(player, actionId, form, branches);
        if (packet.valid) {
            ModNetwork.sendToPlayer(player, packet);
        }
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, PeachFirstPersonSwingPacket.class, PeachFirstPersonSwingPacket::encode,
                PeachFirstPersonSwingPacket::decode, PeachFirstPersonSwingPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(this.valid);
        if (!this.valid) {
            return;
        }
        buffer.writeUUID(this.ownerId);
        buffer.writeUUID(this.actionId);
        buffer.writeByte(this.form);
        buffer.writeByte(this.branches);
    }

    public static PeachFirstPersonSwingPacket decode(FriendlyByteBuf buffer) {
        if (!buffer.readBoolean()) {
            return new PeachFirstPersonSwingPacket(false, null, null, -1, 0);
        }
        UUID ownerId = buffer.readUUID();
        UUID actionId = buffer.readUUID();
        int form = buffer.readByte();
        int branches = buffer.readByte();
        boolean known = form == MISS || form == BRANCH || form == BLOOM;
        boolean valid = ownerId != null && actionId != null && known && branches >= 0 && branches <= 3;
        return new PeachFirstPersonSwingPacket(valid, ownerId, actionId, form, branches);
    }

    public static void handle(PeachFirstPersonSwingPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        if (packet == null || !packet.valid || context.getDirection() != NetworkDirection.PLAY_TO_CLIENT) {
            return;
        }
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> PeachFirstPersonAction.accept(packet)));
    }

    public boolean valid() {
        return this.valid;
    }

    public UUID ownerId() {
        return this.ownerId;
    }

    public UUID actionId() {
        return this.actionId;
    }

    public int form() {
        return this.form;
    }

    public int branches() {
        return this.branches;
    }
}
