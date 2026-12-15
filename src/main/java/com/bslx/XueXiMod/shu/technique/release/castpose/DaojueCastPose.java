package com.bslx.XueXiMod.shu.technique.release.castpose;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import com.bslx.XueXiMod.animation.runtime.ActionRuntime;
import com.bslx.XueXiMod.animation.runtime.DaojueActionIds;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionCatalog;
import com.bslx.XueXiMod.network.CastExecutionSession;
import com.bslx.XueXiMod.player.ManaPaymentReceipt;
import com.bslx.XueXiMod.shu.technique.release.CastFrame;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneSourceScope;
import com.bslx.XueXiMod.shu.technique.release.bind.PublicationAttempt;
import com.bslx.XueXiMod.shu.technique.release.bind.ReleaseExecutionContext;
import com.bslx.XueXiMod.shu.technique.release.entity.HostCast;
import com.bslx.XueXiMod.shu.technique.release.entity.HostGroupContext;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * 一次真实玩家施法的视觉标记。复制份、宿主组和延迟段共用同一个标记。
 * 自动领域、分身代放、拒绝、取消和失败不播放。
 */
public final class DaojueCastPose {
    private static final ThreadLocal<Mark> MARK = new ThreadLocal<>();
    private static final java.util.concurrent.ConcurrentHashMap<Integer, Mark> CARRIED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final AtomicInteger MARKS = new AtomicInteger();

    private DaojueCastPose() {
    }

    public static int open(ServerPlayer player) {
        if (!manualPlayer(player) || MARK.get() != null || occupied(player) || suppressed()) {
            return 0;
        }
        int markId = MARKS.incrementAndGet();
        Mark mark = new Mark(markId, player.getUUID(), false);
        MARK.set(mark);
        CARRIED.put(markId, mark);
        return markId;
    }

    /** 只有外层还没有标记时，已验证的蓄满松手才新建敕出标记。 */
    public static int openRelease(ServerPlayer player) {
        Mark current = MARK.get();
        if (current != null) {
            return current.release ? current.markId : 0;
        }
        if (!manualPlayer(player) || occupied(player) || suppressed()) {
            return 0;
        }
        int markId = MARKS.incrementAndGet();
        Mark mark = new Mark(markId, player.getUUID(), true);
        MARK.set(mark);
        CARRIED.put(markId, mark);
        return markId;
    }

    public static void close(int markId) {
        Mark mark = MARK.get();
        if (mark != null && mark.markId == markId) {
            mark.closed = true;
            MARK.remove();
            if (mark.holders == 0) {
                CARRIED.remove(markId);
            }
        }
    }

    /** 延迟任务带走当前标记。没有标记时返回 0。 */
    public static int capture() {
        Mark mark = MARK.get();
        if (mark == null) {
            return 0;
        }
        mark.holders++;
        return mark.markId;
    }

    /** 把这一次发布的扣费收据记在标记上。失败、拒绝和仅排队不记。 */
    public static void noteCharge(int markId, ManaPaymentReceipt receipt) {
        Mark mark = mark(markId);
        if (mark != null && receipt != null) {
            mark.receipt = receipt;
        }
    }

    /** 延迟任务执行前恢复同一次标记。 */
    public static void resume(int markId) {
        if (markId == 0) {
            MARK.remove();
            return;
        }
        Mark mark = CARRIED.get(markId);
        if (mark != null) {
            MARK.set(mark);
        }
    }

    public static int currentMark() {
        Mark mark = MARK.get();
        return mark == null ? 0 : mark.markId;
    }

    public static int holders(int markId) {
        Mark mark = mark(markId);
        return mark == null ? 0 : mark.holders;
    }

    /** 延迟任务结束后退出恢复的标记，但不丢掉还没结束的原施法。 */
    public static void release(int markId) {
        Mark mark = CARRIED.get(markId);
        if (mark == null) {
            return;
        }
        if (mark.holders > 0) {
            mark.holders--;
        }
        if (MARK.get() == mark) {
            MARK.remove();
        }
        if (mark.closed && mark.holders == 0) {
            CARRIED.remove(markId);
        }
    }

    /** 这一发已经有专属骨骼动作时，道诀不再覆盖。 */
    public static void keepSpecial() {
        Mark mark = MARK.get();
        if (mark != null) {
            mark.special = true;
        }
    }

    public static void published(ServerPlayer player) {
        if (HostGroupContext.current() != null) {
            return;
        }
        Mark mark = MARK.get();
        if (mark == null) {
            return;
        }
        published(player, mark.release ? DaojueActionIds.RELEASE : DaojueActionIds.TAP);
    }

    /** 同一次真实发布只播一次。敕出模式只播敕出，普通模式只播点诀。 */
    public static void published(ServerPlayer player, net.minecraft.resources.ResourceLocation actionId) {
        Mark mark = MARK.get();
        if (mark == null || mark.played || mark.special || player == null || actionId == null
                || !mark.ownerId.equals(player.getUUID())) {
            return;
        }
        if (DaojueActionIds.RELEASE.equals(actionId) != mark.release) {
            return;
        }
        if (!manualPlayer(player) || suppressed() || !trackReady(actionId)) {
            return;
        }
        try {
            ActionRuntime.Receipt receipt = ActionRuntime.play(
                    player, actionId, 1.0F, false, player.getYRot(), null);
            mark.played = receipt.accepted();
        } catch (RuntimeException ignored) {
            mark.played = false;
        }
    }

    public static boolean releaseMode(int markId) {
        Mark mark = MARK.get();
        if (mark == null || mark.markId != markId) {
            mark = CARRIED.get(markId);
        }
        return mark != null && mark.release;
    }

    public static ManaPaymentReceipt receipt(int markId) {
        Mark mark = mark(markId);
        return mark == null ? null : mark.receipt;
    }

    public static boolean played(int markId) {
        Mark current = MARK.get();
        if (current != null && current.markId == markId) {
            return current.played;
        }
        Mark carried = CARRIED.get(markId);
        return carried != null && carried.played;
    }

    private static Mark mark(int markId) {
        Mark current = MARK.get();
        if (current != null && current.markId == markId) {
            return current;
        }
        return CARRIED.get(markId);
    }

    private static boolean manualPlayer(ServerPlayer player) {
        return player != null && player.isAlive() && !player.level().isClientSide();
    }

    private static boolean occupied(ServerPlayer player) {
        return CastExecutionSession.current(player) != null
                || HostCast.currentOwned(player.getUUID()) != null
                || HostGroupContext.current() != null
                || ReleaseExecutionContext.current() != null
                || PublicationAttempt.current() != null;
    }

    private static boolean suppressed() {
        CastFrame frame = CastFrame.current();
        return frame != null && frame.automaticSource() || CloneSourceScope.blocksResponse();
    }

    private static boolean trackReady(net.minecraft.resources.ResourceLocation actionId) {
        if (!SkeletalActionCatalog.registered(actionId)) {
            return false;
        }
        if (!FMLEnvironment.dist.isClient()) {
            return true;
        }
        return com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary.bound(actionId);
    }

    private static final class Mark {
        private final int markId;
        private final UUID ownerId;
        private boolean played;
        private boolean special;
        private boolean release;
        private boolean closed;
        private int holders;
        private ManaPaymentReceipt receipt;

        private Mark(int markId, UUID ownerId, boolean release) {
            this.markId = markId;
            this.ownerId = ownerId;
            this.release = release;
        }
    }
}
