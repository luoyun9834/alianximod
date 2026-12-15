package com.bslx.XueXiMod.shu.technique.release.chain;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 一次按键开启的引导发布计划。
 * 首发在开组后第 12 tick，其后每次实际提交后再隔 12 tick；同发复制共享当时准星。
 */
public final class GuidedReleasePlan {
    public static final int FIST_HEART_STYLE = 1;

    private final UUID pressId;
    private final int rootSlot;
    private final int style;
    private final int openingDelay;
    private final int intervalTicks;
    private final List<Integer> memberSlots;
    private final List<Beat> beats = new ArrayList<>();
    private int openedTick = -1;
    private int cursor;
    private boolean closed;

    public GuidedReleasePlan(UUID pressId, int rootSlot, List<Integer> memberSlots) {
        this(pressId, rootSlot, memberSlots,
                ChainModifierPlan.guidedOpeningTicks(), ChainModifierPlan.guidedIntervalTicks());
    }

    public GuidedReleasePlan(UUID pressId, int rootSlot, List<Integer> memberSlots,
                             int openingDelay, int intervalTicks) {
        this(pressId, rootSlot, memberSlots, openingDelay, intervalTicks, 0);
    }

    public GuidedReleasePlan(UUID pressId, int rootSlot, List<Integer> memberSlots,
                             int openingDelay, int intervalTicks, int style) {
        this.pressId = pressId == null ? new UUID(0L, 0L) : pressId;
        this.rootSlot = rootSlot;
        this.style = style == FIST_HEART_STYLE ? FIST_HEART_STYLE : 0;
        this.memberSlots = List.copyOf(memberSlots == null ? List.of() : memberSlots);
        this.openingDelay = Math.max(0, openingDelay);
        this.intervalTicks = Math.max(0, intervalTicks);
    }

    public UUID pressId() {
        return pressId;
    }

    public int rootSlot() {
        return rootSlot;
    }

    /** 0 是原引导，1 是五指拳心剑。两路径共用同一份计划。 */
    public int style() {
        return style;
    }

    public boolean fistHeart() {
        return style == FIST_HEART_STYLE;
    }

    public List<Integer> memberSlots() {
        return memberSlots;
    }

    public boolean closed() {
        return closed;
    }

    public int openedTick() {
        return openedTick;
    }

    public int remainingShares() {
        return Math.max(0, memberSlots.size() - cursor);
    }

    /** 服务端新按下边沿开组。同一按住周期不重复开。 */
    public void open(int serverTick) {
        if (closed || openedTick >= 0) {
            return;
        }
        openedTick = serverTick;
    }

    /** 首发前终止时释放全部预留。已出手的份额由调用方保留。 */
    public void closeBeforeFirst() {
        if (beats.isEmpty()) {
            closed = true;
        }
    }

    /** 松手、失资格、死亡、离线或换维时关闭，未提交份额不再发布。 */
    public void close() {
        closed = true;
    }

    /** 下一次可提交的服务器 tick。没有剩余份额时返回 -1。 */
    public int nextDueTick() {
        if (closed || openedTick < 0 || cursor >= memberSlots.size()) {
            return -1;
        }
        if (beats.isEmpty()) {
            return openedTick + openingDelay;
        }
        Beat previous = beats.get(beats.size() - 1);
        return previous.committedTick() + intervalTicks;
    }

    /**
     * 到点后发布下一份，并冻结当时准星。
     * 同一成员的复制份只读这一次冻结，不各自重新取准星。
     */
    public Beat commit(int serverTick, Vec3 aim) {
        int dueTick = nextDueTick();
        if (dueTick < 0 || serverTick < dueTick || cursor >= memberSlots.size()) {
            return null;
        }
        Vec3 frozenAim = aim == null || aim.lengthSqr() < 1.0E-8D ? new Vec3(0.0D, 0.0D, 1.0D) : aim.normalize();
        Beat beat = new Beat(cursor, memberSlots.get(cursor), serverTick, frozenAim);
        beats.add(beat);
        cursor++;
        if (cursor >= memberSlots.size()) {
            closed = true;
        }
        return beat;
    }

    public List<Beat> beats() {
        return List.copyOf(beats);
    }

    /** 一次实际提交。复制份共享这一拍的准星。 */
    public static final class Beat {
        private final int ordinal;
        private final int memberSlot;
        private final int committedTick;
        private final Vec3 aim;

        private Beat(int ordinal, int memberSlot, int committedTick, Vec3 aim) {
            this.ordinal = ordinal;
            this.memberSlot = memberSlot;
            this.committedTick = committedTick;
            this.aim = aim;
        }

        public int ordinal() {
            return ordinal;
        }

        public int memberSlot() {
            return memberSlot;
        }

        public int committedTick() {
            return committedTick;
        }

        public Vec3 aim() {
            return aim;
        }
    }
}
