package com.bslx.XueXiMod.player;

import com.bslx.XueXiMod.item.EmbryoConversionService;
import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.network.ShuSyncPacket;
import com.bslx.XueXiMod.npc.daozhang.DaozhangConfig;
import com.bslx.XueXiMod.worldinteraction.WorldInsights;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class PermanentGrowth {
    private static final UUID BODY = UUID.fromString("91a83a07-91a4-49d7-b25b-56e87b566942");

    private PermanentGrowth() {}

    public static void reconcile(ServerPlayer player, PlayerShuData data) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        AttributeModifier old = health.getModifier(BODY);
        int bonus = data.healthBonus();
        if (old == null && bonus == 0) return;
        if (old != null && old.getOperation() == AttributeModifier.Operation.ADDITION
                && old.getAmount() == bonus && bonus > 0) return;
        if (old != null) health.removeModifier(BODY);
        if (bonus > 0) {
            health.addPermanentModifier(new AttributeModifier(BODY, "xueximod.body_growth",
                    bonus, AttributeModifier.Operation.ADDITION));
        }
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    public enum Status { UNKNOWN, READY, LOCKED, SHORT, FULL, LIMIT }

    public record Offer(int steps, int gain, Status status) {
        public String quote() { return steps + "/" + gain; }
    }

    public static int tier(boolean body, int steps) {
        if (body) return steps < 3 ? 0 : steps < 6 ? 1 : steps < 10 ? 2 : 3;
        return steps < 2 ? 0 : steps < 5 ? 1 : steps < 9 ? 2 : 3;
    }

    private record Debit(int slot, ItemStack stack, int count) {}

    // 每一项的物品种类互斥。全数备齐才在同一服务器任务中扣除。
    private static boolean reserve(Inventory inventory, List<Debit> plan, Item item, int count) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || !(item == null ? EmbryoConversionService.isBlankEmbryo(stack) : stack.is(item))) continue;
            int take = Math.min(count, stack.getCount());
            plan.add(new Debit(slot, stack, take));
            count -= take;
            if (count == 0) return true;
        }
        return false;
    }

    public static Offer preview(ServerPlayer player, boolean body) {
        return prepare(player, PlayerShuData.get(player), body, new ArrayList<>());
    }

    private static Offer prepare(ServerPlayer player, PlayerShuData data, boolean body, List<Debit> plan) {
        int steps = body ? data.bodySteps() : data.seaSteps();
        int tier = tier(body, steps);
        if (tier == 3) return new Offer(steps, 0, Status.FULL);
        int gain = body ? DaozhangConfig.HEALTH_STEP.get() : switch (tier) {
            case 0 -> DaozhangConfig.MORTAL_MANA.get();
            case 1 -> DaozhangConfig.MYSTIC_MANA.get();
            default -> DaozhangConfig.ADVANCED_MANA.get();
        };
        if (tier > 0 && !WorldInsights.stageReached(data, LearningGraph.Stage.TRANSCENDENT)
                && (tier == 2 || !WorldInsights.stageReached(data, LearningGraph.Stage.MYSTIC))) {
            return new Offer(steps, gain, Status.LOCKED);
        }
        if (body ? player.getAttribute(Attributes.MAX_HEALTH) == null
                : Math.max(data.getMagicMax(), data.getMagic()) > Integer.MAX_VALUE - gain) {
            return new Offer(steps, gain, Status.LIMIT);
        }
        Inventory inv = player.getInventory();
        boolean ready = reserve(inv, plan, null, tier + 1) && (body
                ? reserve(inv, plan, switch (tier) {
                    case 0 -> Items.GOLDEN_APPLE;
                    case 1 -> Items.GHAST_TEAR;
                    default -> Items.SHULKER_SHELL;
                }, 1)
                : switch (tier) {
                    case 0 -> reserve(inv, plan, Items.LAPIS_BLOCK, 1);
                    case 1 -> reserve(inv, plan, Items.BLAZE_ROD, 2);
                    default -> reserve(inv, plan, Items.ENDER_EYE, 2) && reserve(inv, plan, Items.CHORUS_FRUIT, 8);
                });
        return new Offer(steps, gain, ready ? Status.READY : Status.SHORT);
    }

    public static boolean commit(ServerPlayer player, boolean body, String quote) {
        PlayerShuData data = PlayerShuData.get(player);
        List<Debit> plan = new ArrayList<>();
        Offer offer = prepare(player, data, body, plan);
        if (offer.status != Status.READY || !offer.quote().equals(quote)) return false;
        reconcile(player, data);
        float previousHealthLimit = player.getMaxHealth();
        data.grow(body, offer.gain);
        for (Debit debit : plan) debit.stack.shrink(debit.count);
        PlayerShuData.save(player, data);
        if (body) {
            reconcile(player, data);
            player.setHealth(player.getHealth() + Math.max(0, player.getMaxHealth() - previousHealthLimit));
        }
        player.getInventory().setChanged();
        // 道长菜单没有背包槽。-2 按玩家背包原始索引更新，也覆盖副手。
        for (Debit debit : plan) {
            player.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, debit.slot, debit.stack));
        }
        player.inventoryMenu.broadcastChanges();
        ModNetwork.sendToPlayer(player, new ShuSyncPacket(data));
        return true;
    }
}
