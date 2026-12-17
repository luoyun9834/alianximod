package com.bslx.XueXiMod.player;

import com.bslx.XueXiMod.item.ShuEmbryoItem;
import com.bslx.XueXiMod.item.StudySlipItem;
import com.bslx.XueXiMod.gui.ImprintDeskMenu;
import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.network.ShuSyncPacket;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.worldinteraction.WorldInsights;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 刻印台参悟。父亲、阶段简和属性原胚都在服务端再查一次。 */
public final class StudyService {
    private StudyService() {
    }

    public static boolean study(Player player, String techniqueId, ItemStack embryo) {
        if (player == null || player.level().isClientSide) {
            return false;
        }
        Technique technique = TechniqueManager.getById(techniqueId);
        PlayerShuData data = PlayerShuData.get(player);
        LearningGraph.Node node = LearningGraph.node(techniqueId);
        if (technique == null || node == null || !LearningGraph.canStudy(data, techniqueId)) {
            player.displayClientMessage(Component.translatable("message.xueximod.study.unavailable"), true);
            return false;
        }
        if (embryo.isEmpty() || !(embryo.getItem() instanceof ShuEmbryoItem)
                || ShuEmbryoItem.getAttribute(embryo) != LearningGraph.embryo(technique)) {
            player.displayClientMessage(Component.translatable("message.xueximod.study.embryo"), true);
            return false;
        }
        Item slip = LearningGraph.slip(node.stage());
        Inventory inventory = player.getInventory();
        int slipSlot = find(inventory, slip);
        if (slipSlot < 0) {
            player.displayClientMessage(Component.translatable("message.xueximod.study.slip"), true);
            return false;
        }
        data.learnTechnique(techniqueId);
        PlayerShuData.save(player, data);
        if (player instanceof ServerPlayer serverPlayer) {
            ModNetwork.sendToPlayer(serverPlayer, new ShuSyncPacket(data));
        }
        embryo.shrink(1);
        inventory.getItem(slipSlot).shrink(1);
        inventory.setChanged();
        player.displayClientMessage(
                Component.translatable("message.xueximod.study.learned", technique.getName()), true);
        return true;
    }

    /** 首次领悟被动。阶段、学习点和材料都在这里重查。 */
    public static boolean studyInsight(Player player, String insightId, ItemStack embryo) {
        if (player == null || player.level().isClientSide) {
            return false;
        }
        return commitInsightStudy(player, PlayerShuData.get(player), player.getInventory(), insightId, embryo,
                imprintCrafts(player));
    }

    /** 道长处没有台面槽，原胚从玩家背包查找。 */
    public static boolean studyInsightFromInventory(Player player, String insightId) {
        WorldInsights.Insight insight = WorldInsights.insight(insightId);
        if (player == null || insight == null) {
            return false;
        }
        return studyInsight(player, insightId, findEmbryo(player, insight.attribute()));
    }

    /** 刻印台使用台面 crafts；道长处传入空容器，只通知背包。 */
    static Container imprintCrafts(Player player) {
        if (player != null && player.containerMenu instanceof ImprintDeskMenu menu && !menu.slots.isEmpty()) {
            return menu.slots.get(0).container;
        }
        return null;
    }

    static boolean commitInsightStudy(Player player, PlayerShuData data, Inventory inventory, String insightId,
                                      ItemStack embryo, Container materials) {
        if (data == null || inventory == null) {
            return false;
        }
        WorldInsights.Insight insight = WorldInsights.insight(insightId);
        if (insight == null || !WorldInsights.canLearn(data, insightId)) {
            tell(player, WorldInsights.messageUnavailable());
            return false;
        }
        if (!embryoMatches(embryo, insight.attribute())) {
            tell(player, "message.xueximod.study.embryo");
            return false;
        }
        int slipSlot = findSlip(inventory, insight.stage());
        if (slipSlot < 0) {
            tell(player, "message.xueximod.study.slip");
            return false;
        }
        if (!data.comprehendInsight(insightId)) {
            tell(player, WorldInsights.messageUnavailable());
            return false;
        }
        if (player != null) {
            saveAndSync(player, data);
        }
        embryo.shrink(1);
        inventory.getItem(slipSlot).shrink(1);
        inventory.setChanged();
        if (materials != null) {
            materials.setChanged();
        }
        if (player != null) {
            player.displayClientMessage(WorldInsights.messageLearned(insight), true);
        }
        return true;
    }

    /** 已参悟的被动免费换上或换下，不消耗材料。 */
    public static boolean reselectInsight(Player player, String insightId, boolean active) {
        if (player == null || player.level().isClientSide) {
            return false;
        }
        WorldInsights.Insight insight = WorldInsights.insight(insightId);
        PlayerShuData data = PlayerShuData.get(player);
        if (insight == null || data == null || !data.hasInsight(insightId)) {
            player.displayClientMessage(WorldInsights.messageUnavailable(), true);
            return false;
        }
        if (data.insightActive(insightId) == active) {
            return true;
        }
        if (active && !WorldInsights.canResume(data, insightId)) {
            player.displayClientMessage(WorldInsights.messagePoints(), true);
            return false;
        }
        if (!data.setInsightActive(insightId, active)) {
            player.displayClientMessage(WorldInsights.messageUnavailable(), true);
            return false;
        }
        saveAndSync(player, data);
        player.displayClientMessage(active
                ? WorldInsights.messageResumed(insight)
                : WorldInsights.messageRested(insight), true);
        return true;
    }

    private static boolean embryoMatches(ItemStack embryo, com.bslx.XueXiMod.shu.ShuAttribute attribute) {
        return embryo != null
                && !embryo.isEmpty()
                && embryo.getItem() instanceof ShuEmbryoItem
                && ShuEmbryoItem.getAttribute(embryo) == attribute;
    }

    private static ItemStack findEmbryo(Player player, ShuAttribute attribute) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (embryoMatches(stack, attribute)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void saveAndSync(Player player, PlayerShuData data) {
        PlayerShuData.save(player, data);
        if (player instanceof ServerPlayer serverPlayer) {
            ModNetwork.sendToPlayer(serverPlayer, new ShuSyncPacket(data));
        }
    }

    private static int find(Inventory inventory, Item item) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.getItem() instanceof StudySlipItem && stack.is(item)) {
                return slot;
            }
        }
        return -1;
    }

    private static int findSlip(Inventory inventory, LearningGraph.Stage stage) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.getItem() instanceof StudySlipItem slip && slip.stage() == stage) {
                return slot;
            }
        }
        return -1;
    }

    private static void tell(Player player, String key) {
        tell(player, Component.translatable(key));
    }

    private static void tell(Player player, Component message) {
        if (player != null && message != null) {
            player.displayClientMessage(message, true);
        }
    }
}
