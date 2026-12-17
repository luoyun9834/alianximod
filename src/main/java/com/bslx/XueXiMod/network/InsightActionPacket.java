package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.gui.DaozhangMenu;
import com.bslx.XueXiMod.gui.ImprintDeskMenu;
import com.bslx.XueXiMod.npc.daozhang.DaozhangRelation;
import com.bslx.XueXiMod.player.StudyService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** 被动页只提交编号和动作。材料、点数和容器都由服务端重查。 */
public final class InsightActionPacket {
    public enum Action {
        LEARN,
        ACTIVATE,
        REST
    }

    private final String insightId;
    private final Action action;

    public InsightActionPacket(String insightId, Action action) {
        this.insightId = insightId == null ? "" : insightId;
        this.action = action == null ? Action.LEARN : action;
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUtf(this.insightId, 128);
        buffer.writeEnum(this.action);
    }

    public static InsightActionPacket decode(FriendlyByteBuf buffer) {
        return new InsightActionPacket(buffer.readUtf(128), buffer.readEnum(Action.class));
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) {
                return;
            }
            if (player.containerMenu instanceof ImprintDeskMenu menu && menu.stillValid(player)) {
                apply(player, menu.getEmbryoStack());
                return;
            }
            if (player.containerMenu instanceof DaozhangMenu menu && menu.stillValid(player)) {
                if (menu.relation() != DaozhangRelation.APPRENTICE) {
                    player.displayClientMessage(
                            Component.translatable("message.xueximod.daozhang.study_denied"), true);
                    return;
                }
                if (this.action == Action.LEARN) {
                    StudyService.studyInsightFromInventory(player, this.insightId);
                } else {
                    StudyService.reselectInsight(player, this.insightId, this.action == Action.ACTIVATE);
                }
            }
        });
        context.setPacketHandled(true);
    }

    private void apply(ServerPlayer player, net.minecraft.world.item.ItemStack embryo) {
        if (this.action == Action.LEARN) {
            StudyService.studyInsight(player, this.insightId, embryo);
            return;
        }
        StudyService.reselectInsight(player, this.insightId, this.action == Action.ACTIVATE);
    }

    public static void register(SimpleChannel channel, int packetId) {
        channel.registerMessage(packetId,
                InsightActionPacket.class,
                InsightActionPacket::encode,
                InsightActionPacket::decode,
                InsightActionPacket::handle);
    }
}
