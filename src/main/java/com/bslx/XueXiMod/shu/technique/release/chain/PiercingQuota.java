package com.bslx.XueXiMod.shu.technique.release.chain;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 一条复制轨迹的贯穿名额。
 * 同一轨迹最多三个不同目标；同发复制份各自计数，不在份之间串名额。
 */
public final class PiercingQuota {
    private final int hostSlot;
    private final int limit;
    private final Set<UUID> acceptedTargets = new LinkedHashSet<>();
    private boolean stopped;

    public PiercingQuota(int hostSlot) {
        this(hostSlot, ChainModifierPlan.PIERCING_TARGET_LIMIT);
    }

    public PiercingQuota(int hostSlot, int limit) {
        this.hostSlot = hostSlot;
        this.limit = Math.max(0, limit);
    }

    public int hostSlot() {
        return hostSlot;
    }

    public int limit() {
        return limit;
    }

    public boolean stopped() {
        return stopped || acceptedTargets.size() >= limit;
    }

    public int acceptedCount() {
        return acceptedTargets.size();
    }

    /** 碰墙后这条轨迹不再接受新目标。 */
    public void stopAtWall() {
        stopped = true;
    }

    /**
     * 记录一次合法接触。
     * 无敌帧挡住也占名额；阵营拒绝、无效或取消由调用方不要调用这里。
     */
    public boolean accept(UUID targetId) {
        if (targetId == null || stopped() || acceptedTargets.contains(targetId)) {
            return false;
        }
        if (acceptedTargets.size() >= limit) {
            stopped = true;
            return false;
        }
        acceptedTargets.add(targetId);
        if (acceptedTargets.size() >= limit) {
            stopped = true;
        }
        return true;
    }
}
