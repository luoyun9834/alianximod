package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.ReleaseToken;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.SwingFee;
import com.bslx.XueXiMod.status.wood.spectrum.FlowerSpectrumKind;
import com.bslx.XueXiMod.playeranim.PeachZhuozhuoPlayerAnim;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 一刀绑定施术者和主手那一份 ItemStack。命中先冻结。
 * 只有正净损耗已经确定时才代付一次；本来不损耗的有效命中在攻击结束提交，不另收费。
 */
public final class PeachAttackGuard {
    private static final ThreadLocal<ArrayDeque<Swing>> FRAMES = ThreadLocal.withInitial(ArrayDeque::new);

    private PeachAttackGuard() {
    }

    public static void begin(ServerPlayer player) {
        Swing swing = new Swing();
        swing.player = player;
        if (player != null && !player.level().isClientSide() && PeachZhuozhuoState.holdsBoundSword(player)) {
            ItemStack held = player.getMainHandItem();
            swing.fee = PeachZhuozhuoState.beginSwing(player);
            if (swing.fee != SwingFee.INACTIVE) {
                swing.stack = held;
                swing.frozenCost = Math.max(0, PeachZhuozhuoBalance.attackMana());
            }
        }
        FRAMES.get().push(swing);
    }

    /**
     * 有效命中先入队，落空不入队。返回 true 时调用方不要再走通用花谱。
     * 这一刀已经按耐久结果结算后，后续目标返回 false。
     */
    public static boolean holdMelee(ServerPlayer player, LivingEntity target, UUID actionId, boolean landed) {
        Swing swing = current();
        if (swing == null || swing.player != player || swing.fee == SwingFee.INACTIVE) {
            return false;
        }
        if (swing.resolved || swing.paid) {
            return false;
        }
        if (landed && target != null && actionId != null) {
            ReleaseToken token = PeachBranchRuntime.takeArmed();
            if (token == null) {
                token = PeachBranchRuntime.prepareRelease(player, target);
            }
            swing.pending.add(new Pending(player, target, actionId, token));
        }
        return true;
    }

    /**
     * 主手栈已经进入 {@code hurtAndBreak}。创造和不可损耗也算，但这里不扣费。
     */
    public static void noteDurabilityAttempt(ItemStack stack, LivingEntity entity) {
        Swing swing = match(stack, entity);
        if (swing != null) {
            swing.durabilityAttempted = true;
        }
    }

    /**
     * 同一次挥击只让第一次正数 {@code hurt} 掷耐久。返回 true 时调用方应在掷骰前返回。
     */
    public static boolean blockRepeatDurabilityRoll(ItemStack stack, ServerPlayer player) {
        Swing swing = match(stack, player);
        if (swing == null) {
            return false;
        }
        if (swing.rollConsumed) {
            return true;
        }
        swing.rollConsumed = true;
        return false;
    }

    /**
     * 正净损耗已经确定、尚未写入耐久。代付成功才取消这一次写入。
     * 先提交已冻结的有效命中，再在恢复为零时解除。不足则清队并保留原损耗。
     */
    public static boolean suppressVanillaDurability(ItemStack stack, ServerPlayer player) {
        Swing swing = match(stack, player);
        if (swing == null) {
            return false;
        }
        if (swing.resolved) {
            return swing.paid;
        }
        swing.resolved = true;
        boolean covered = swing.fee == SwingFee.COVERED
                && PeachZhuozhuoState.payAttack(swing.player, swing.frozenCost);
        if (!covered) {
            PeachZhuozhuoState.spendShort(swing.player);
            swing.fee = SwingFee.SHORT;
            swing.pending.clear();
            return false;
        }
        swing.paid = true;
        commit(swing);
        PeachZhuozhuoState.closeIfDrained(swing.player);
        return true;
    }

    public static boolean hasUnsettledSwing(ServerPlayer player) {
        Swing swing = current();
        return swing != null && swing.player == player && !swing.resolved && swing.fee != SwingFee.INACTIVE;
    }

    public static boolean unsettledAllowsBranch(ServerPlayer player) {
        Swing swing = current();
        return swing != null && swing.player == player && !swing.resolved && swing.fee == SwingFee.COVERED;
    }

    public static boolean admitsBranches() {
        Swing swing = current();
        return swing != null && swing.paid && swing.fee == SwingFee.COVERED;
    }

    /** 正净损耗且不足额时，通用入口不引动。免耐久的有效命中仍由本守卫提交。 */
    public static boolean allowsStoredRelease() {
        Swing swing = current();
        return swing == null || swing.fee != SwingFee.SHORT;
    }

    public static void clear() {
        ArrayDeque<Swing> frames = FRAMES.get();
        if (frames.isEmpty()) {
            return;
        }
        Swing swing = frames.pop();
        if (swing.paid || (!swing.resolved && swing.durabilityAttempted)) {
            commit(swing);
        } else {
            swing.pending.clear();
        }
        if (frames.isEmpty()) {
            FRAMES.remove();
        }
    }

    private static Swing current() {
        ArrayDeque<Swing> frames = FRAMES.get();
        return frames.isEmpty() ? null : frames.peek();
    }

    private static Swing match(ItemStack stack, LivingEntity entity) {
        if (stack == null || !(entity instanceof ServerPlayer)) {
            return null;
        }
        for (Swing swing : FRAMES.get()) {
            if (swing.player == entity && swing.stack == stack && swing.fee != SwingFee.INACTIVE) {
                return swing;
            }
        }
        return null;
    }

    private static void commit(Swing swing) {
        List<Pending> hits = List.copyOf(swing.pending);
        swing.pending.clear();
        Pending primary = hits.isEmpty() ? null : hits.get(0);
        if (primary == null || primary.actionId == null) {
            commitHits(hits);
            return;
        }
        int peachBefore = PeachBranchRuntime.livePeachCount(primary.player, primary.target);
        boolean budBefore = PeachBranchRuntime.canRelease(primary.player, primary.target);
        commitHits(hits);
        int peachAfter = PeachBranchRuntime.livePeachCount(primary.player, primary.target);
        int form = budBefore && !PeachBranchRuntime.canRelease(primary.player, primary.target)
                ? com.bslx.XueXiMod.network.PeachFirstPersonSwingPacket.BLOOM
                : peachAfter > peachBefore
                ? com.bslx.XueXiMod.network.PeachFirstPersonSwingPacket.BRANCH
                : com.bslx.XueXiMod.network.PeachFirstPersonSwingPacket.MISS;
        if (form != com.bslx.XueXiMod.network.PeachFirstPersonSwingPacket.MISS) {
            PeachZhuozhuoPlayerAnim.playAttack(primary.player, primary.actionId, peachBefore,
                    form == com.bslx.XueXiMod.network.PeachFirstPersonSwingPacket.BLOOM);
            return;
        }
        com.bslx.XueXiMod.network.PeachFirstPersonSwingPacket.send(primary.player, primary.actionId, form,
                Math.max(0, Math.min(3, peachBefore)));
    }

    private static void commitHits(List<Pending> hits) {
        for (Pending hit : hits) {
            if (hit.token != null) {
                PeachBranchRuntime.releasePrepared(hit.player, hit.target, hit.actionId, hit.token);
            } else {
                PeachBranchRuntime.offer(hit.player, hit.target, hit.actionId, FlowerSpectrumKind.PEACH, false);
            }
        }
    }

    private static final class Swing {
        private ServerPlayer player;
        private ItemStack stack;
        private SwingFee fee = SwingFee.INACTIVE;
        private int frozenCost;
        private boolean paid;
        private boolean resolved;
        private boolean durabilityAttempted;
        private boolean rollConsumed;
        private final List<Pending> pending = new ArrayList<>();
    }

    private record Pending(ServerPlayer player, LivingEntity target, UUID actionId, ReleaseToken token) {
    }
}
