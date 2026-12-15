package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.training.TrainingDetailBridge;
import com.bslx.XueXiMod.training.TrainingDetailBudget;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** 试炼傀儡的可滚动伤害明细和资源。不走聊天栏。 */
public final class TrainingDetailPacket {
    private final List<Component> lines;

    public TrainingDetailPacket(List<Component> lines) {
        this.lines = TrainingDetailBudget.bound(lines);
    }

    public List<Component> lines() {
        return this.lines;
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, TrainingDetailPacket.class,
                TrainingDetailPacket::encode, TrainingDetailPacket::decode,
                TrainingDetailPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerPlayer player, List<Component> lines) {
        if (player == null) {
            return;
        }
        List<Component> bounded = TrainingDetailBudget.bound(lines);
        if (bounded.isEmpty()) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new TrainingDetailPacket(bounded));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.lines.size());
        for (Component line : this.lines) {
            buffer.writeComponent(line);
        }
    }

    public static TrainingDetailPacket decode(FriendlyByteBuf buffer) {
        int count = Math.min(buffer.readVarInt(), TrainingDetailBudget.MAXIMUM_LINES);
        List<Component> lines = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            lines.add(buffer.readComponent());
        }
        return new TrainingDetailPacket(lines);
    }

    private static void handle(TrainingDetailPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> TrainingDetailBridge.open(packet.lines));
        context.setPacketHandled(true);
    }
}
