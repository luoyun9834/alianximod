package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.player.MagicPool;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.playeranim.PeachZhuozhuoPlayerAnim;
import com.bslx.XueXiMod.status.wood.spectrum.FlowerSpectrumKind;
import com.bslx.XueXiMod.status.wood.spectrum.FlowerSpectrumRecord;
import com.bslx.XueXiMod.status.wood.spectrum.FlowerSpectrumStore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 灼灼桃花的持续附魔、木剑绑定和再开启冷却。花谱本身由共用花谱存档保存。 */
public final class PeachZhuozhuoState {
    public static final String ITEM_KEY = "minecraft:wooden_sword";
    private static final String ROOT = "xueximod_peach_zhuozhuo";
    private static final String ACTIVE = "Active";
    private static final String NEXT_UPKEEP = "NextUpkeep";
    private static final String COOLDOWN_UNTIL = "CooldownUntil";
    private static final String STARTED = "StartedGameTime";

    private PeachZhuozhuoState() {
    }

    public static boolean active(Player player) {
        return player instanceof ServerPlayer serverPlayer && tag(serverPlayer).getBoolean(ACTIVE)
                && FlowerSpectrumStore.active(serverPlayer, FlowerSpectrumKind.PEACH);
    }

    public static boolean cooling(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        if (player.getServer() == null) {
            return false;
        }
        return cooldownPending(tag(player), cooldownClock(player));
    }

    /**
     * 只认 long 型世界时间截止点。旧 int 是服务器 tick，一律丢弃；
     * 已写下的 long 截止点直接比较，配置变短也不提前取消。
     */
    public static boolean cooldownPending(CompoundTag data, long now) {
        if (data == null || !data.contains(COOLDOWN_UNTIL, Tag.TAG_LONG)) {
            return false;
        }
        return now < data.getLong(COOLDOWN_UNTIL);
    }

    private static long cooldownClock(ServerPlayer player) {
        return player.getServer().overworld().getGameTime();
    }

    /** 开启或主动关闭的一次结果。扣满后因归零解除也算已受理，不能再当成拒绝。 */
    public enum ToggleResult {
        REFUSED,
        CLOSED,
        OPENED,
        OPENED_THEN_RELEASED
    }

    public static ToggleResult tryToggle(ServerPlayer player) {
        if (player == null || player.level().isClientSide()) {
            return ToggleResult.REFUSED;
        }
        if (active(player)) {
            close(player);
            return ToggleResult.CLOSED;
        }
        if (!holdsBoundSword(player) || cooling(player) || availableMana(player) <= 0) {
            return ToggleResult.REFUSED;
        }
        int cost = PeachZhuozhuoBalance.openMana();
        if (!MagicPool.canAfford(player, cost) || !MagicPool.trySpend(player, cost, true)) {
            return ToggleResult.REFUSED;
        }
        long now = player.serverLevel().getGameTime();
        FlowerSpectrumStore.replace(player, new FlowerSpectrumRecord(
                FlowerSpectrumKind.PEACH, now, Long.MAX_VALUE, ITEM_KEY));
        CompoundTag data = tag(player);
        data.putBoolean(ACTIVE, true);
        data.putLong(STARTED, now);
        data.putLong(NEXT_UPKEEP, now + PeachZhuozhuoBalance.upkeepInterval());
        data.remove(COOLDOWN_UNTIL);
        save(player, data);
        if (cost > 0) {
            MagicPool.showBalance(player);
        }
        if (availableMana(player) <= 0) {
            close(player);
            return ToggleResult.OPENED_THEN_RELEASED;
        }
        PeachZhuozhuoVisuals.activate(player);
        PeachZhuozhuoPlayerAnim.playPresent(player);
        return ToggleResult.OPENED;
    }

    public static void close(ServerPlayer player) {
        if (player == null || player.level().isClientSide() || !tag(player).getBoolean(ACTIVE)) {
            FlowerSpectrumStore.clear(player, FlowerSpectrumKind.PEACH);
            return;
        }
        FlowerSpectrumStore.clear(player, FlowerSpectrumKind.PEACH);
        CompoundTag data = tag(player);
        data.putBoolean(ACTIVE, false);
        data.remove(NEXT_UPKEEP);
        data.putLong(COOLDOWN_UNTIL, cooldownClock(player) + PeachZhuozhuoBalance.reopenCooldown());
        save(player, data);
        PeachZhuozhuoVisuals.clear(player);
        PeachZhuozhuoPlayerAnim.stop(player);
    }

    public static void tick(ServerPlayer player) {
        if (!active(player)) {
            return;
        }
        if (!holdsBoundSword(player) || availableMana(player) <= 0) {
            PeachZhuozhuoPlayerAnim.stop(player);
            close(player);
            return;
        }
        long now = player.serverLevel().getGameTime();
        CompoundTag data = tag(player);
        if (now < data.getLong(NEXT_UPKEEP)) {
            return;
        }
        int cost = PeachZhuozhuoBalance.upkeepMana();
        if (!MagicPool.canAfford(player, cost) || !MagicPool.trySpend(player, cost, false)) {
            close(player);
            return;
        }
        data.putLong(NEXT_UPKEEP, now + PeachZhuozhuoBalance.upkeepInterval());
        save(player, data);
        if (availableMana(player) <= 0) {
            close(player);
        }
    }

    /**
     * 普攻入口先看余额。已经是零就解除，这一刀不再代付；
     * 费用配置为 0 且仍有余额只记一次代付，不按目标数放大。
     */
    public enum SwingFee {
        INACTIVE,
        COVERED,
        SHORT
    }

    public static SwingFee beginSwing(ServerPlayer player) {
        if (!fundedSword(player)) {
            return SwingFee.INACTIVE;
        }
        int cost = PeachZhuozhuoBalance.attackMana();
        return cost > 0 && availableMana(player) < cost ? SwingFee.SHORT : SwingFee.COVERED;
    }

    /**
     * 普攻插新枝资格。混合链读取另看 {@link #readsMixedChain}，不要求灼灼开启。
     * 避免恰付上下文被提前清掉。
     */
    public static boolean admitsFreshBranch(ServerPlayer player) {
        if (PeachAttackGuard.hasUnsettledSwing(player)) {
            return PeachAttackGuard.unsettledAllowsBranch(player);
        }
        return fundedSword(player);
    }

    /**
     * 16 槽混合链只在灼灼生效期间临时覆盖木剑右键。未开启或已经结束时回到四槽。
     * 插枝资格仍看 {@link #admitsFreshBranch}，飞花和聚瓣本身不要求灼灼开启。
     */
    public static boolean readsMixedChain(ServerPlayer player) {
        return active(player) && holdsBoundSword(player);
    }

    private static boolean fundedSword(ServerPlayer player) {
        if (player == null || player.level().isClientSide() || !active(player)) {
            return false;
        }
        if (!holdsBoundSword(player) || availableMana(player) <= 0) {
            close(player);
            return false;
        }
        return true;
    }

    /** 正净损耗上的一次代付。成功后先提交已冻结命中，再在余额归零时解除。 */
    public static boolean payAttack(ServerPlayer player, int frozenCost) {
        if (player == null || !active(player)) {
            return false;
        }
        int cost = Math.max(0, frozenCost);
        return cost <= 0 || MagicPool.trySpend(player, cost, false);
    }

    public static void closeIfDrained(ServerPlayer player) {
        if (player != null && active(player) && availableMana(player) <= 0) {
            close(player);
        }
    }

    /** 不足额的有效结算：扣空剩余法力并解除，原版耐久继续。 */
    public static void spendShort(ServerPlayer player) {
        if (player == null || !active(player)) {
            return;
        }
        int held = availableMana(player);
        if (held > 0) {
            MagicPool.trySpend(player, held, false);
        }
        close(player);
    }

    public static void resend(ServerPlayer source, ServerPlayer watcher) {
        if (source == null || watcher == null) {
            return;
        }
        boolean open = active(source);
        java.util.UUID casterId = source.getUUID();
        long version = com.bslx.XueXiMod.network.PeachZhuozhuoVisualPacket.casterVersion(casterId);
        if (version <= 0L) {
            version = com.bslx.XueXiMod.network.PeachZhuozhuoVisualPacket.nextCasterVersion(casterId);
        }
        String dimension = source.serverLevel().dimension().location().toString();
        com.bslx.XueXiMod.network.PeachZhuozhuoVisualPacket.sendTo(watcher,
                com.bslx.XueXiMod.network.PeachZhuozhuoVisualPacket.enchant(
                        open, casterId, source.getId(), dimension, version,
                        open ? tag(source).getLong(STARTED) : 0L, false));
        if (open && holdsBoundSword(source)) {
            com.bslx.XueXiMod.playeranim.PeachZhuozhuoPlayerAnim.resendIdle(source, watcher);
        }
    }

    private static int availableMana(ServerPlayer player) {
        int stored = com.bslx.XueXiMod.item.StaffItem.holds(player.getMainHandItem())
                ? com.bslx.XueXiMod.item.StaffItem.storedMana(player.getMainHandItem()) : 0;
        return PlayerShuData.get(player).getMagic() + stored;
    }

    public static boolean holdsBoundSword(Player player) {
        return player != null && itemKey(player.getItemInHand(InteractionHand.MAIN_HAND)).equals(ITEM_KEY);
    }

    public static String itemKey(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem() != Items.WOODEN_SWORD) {
            return "";
        }
        return ITEM_KEY;
    }

    private static CompoundTag tag(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        return root.contains(ROOT) ? root.getCompound(ROOT) : new CompoundTag();
    }

    private static void save(ServerPlayer player, CompoundTag data) {
        player.getPersistentData().put(ROOT, data);
    }
}
