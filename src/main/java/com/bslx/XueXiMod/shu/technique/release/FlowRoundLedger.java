package com.bslx.XueXiMod.shu.technique.release;

import com.bslx.XueXiMod.shu.technique.release.payload.FlowSuccessPayload;
import com.bslx.XueXiMod.training.TrainingDamage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 一份账本里已经收下的持续接触。同一目标、同一轮、同一复制序号只收一次。
 * 战斗伤害仍按最后一份乘接受份数。每份收下的术式、属性和直接金额分别保留。
 * 非伤害载荷合并成一份。结算后清掉本轮数字和载荷，已经见过的轮次留着。
 */
public final class FlowRoundLedger {
    public static final int FLUSH_DELAY = 6;

    private final TideMarkCopies tideCopies = new TideMarkCopies();
    private final Map<UUID, Integer> counts = new HashMap<>();
    private final Map<UUID, Float> damages = new HashMap<>();
    private final Map<UUID, FlowSuccessPayload> payloads = new HashMap<>();
    private final Map<UUID, List<Contribution>> contributions = new HashMap<>();

    /** 一份已被账本收下的直接来源。 */
    public record Contribution(UUID castId, String techniqueId, String element,
                               float directAmount, float baseAmount) {
        public Contribution(UUID castId, String techniqueId, String element, float directAmount) {
            this(castId, techniqueId, element, directAmount, directAmount);
        }
    }

    public static int roundIndex(int hitInterval, int originTick, int nowTick) {
        if (hitInterval <= 0) {
            return 0;
        }
        int elapsed = Math.max(0, nowTick - originTick);
        return elapsed / hitInterval;
    }

    public boolean accept(UUID targetId, int roundIndex, int copyIndex, float damage, int marks,
                          FlowSuccessPayload flowPayload) {
        return accept(targetId, roundIndex, copyIndex, damage, marks, flowPayload,
                TrainingDamage.DirectShare.NONE, null);
    }

    /**
     * 直接份额只随真正收下的复制份保留。后来的同目标战斗金额覆盖前一份，
     * 但每份来源、根、实际属性和直接金额都留下。
     */
    public boolean accept(UUID targetId, int roundIndex, int copyIndex, float damage, int marks,
                          FlowSuccessPayload flowPayload, float directShare, String techniqueId, String element) {
        TrainingDamage.DirectShare share = new TrainingDamage.DirectShare(directShare, techniqueId, element);
        return accept(targetId, roundIndex, copyIndex, damage, marks, flowPayload, share, null);
    }

    public boolean accept(UUID targetId, int roundIndex, int copyIndex, float damage, int marks,
                          FlowSuccessPayload flowPayload, TrainingDamage.DirectShare directShare, UUID castId) {
        float baseAmount = directShare == null ? 0.0F : directShare.amount();
        return accept(targetId, roundIndex, copyIndex, damage, marks, flowPayload, directShare, castId, baseAmount);
    }

    public boolean accept(UUID targetId, int roundIndex, int copyIndex, float damage, int marks,
                          FlowSuccessPayload flowPayload, TrainingDamage.DirectShare directShare,
                          UUID castId, float baseAmount) {
        if (!this.tideCopies.accept(targetId, roundIndex, copyIndex, marks)) {
            return false;
        }
        this.counts.merge(targetId, 1, Integer::sum);
        this.damages.put(targetId, damage);
        TrainingDamage.DirectShare share = directShare == null ? TrainingDamage.DirectShare.NONE : directShare;
        if (share.techniqueId() != null && !share.techniqueId().isBlank()
                && Float.isFinite(share.amount()) && share.amount() >= 0.0F) {
            String element = share.element() == null || share.element().isBlank() ? "physical" : share.element();
            float storedBase = Float.isFinite(baseAmount) ? Math.max(0.0F, baseAmount) : share.amount();
            this.contributions.computeIfAbsent(targetId, ignored -> new ArrayList<>())
                    .add(new Contribution(castId, share.techniqueId(), element, share.amount(), storedBase));
        }
        if (flowPayload != null) {
            FlowSuccessPayload stored = this.payloads.get(targetId);
            this.payloads.put(targetId, stored == null ? flowPayload : stored.mergedWith(flowPayload));
        }
        return true;
    }

    public Set<UUID> targets() {
        return new HashSet<>(this.counts.keySet());
    }

    public int count(UUID targetId) {
        Integer stored = this.counts.get(targetId);
        return stored == null ? 0 : stored;
    }

    public Float damage(UUID targetId) {
        return this.damages.get(targetId);
    }

    public float aggregatedDamage(UUID targetId) {
        Float stored = this.damage(targetId);
        if (stored == null) {
            return 0f;
        }
        return stored * this.count(targetId);
    }

    /** 全部收下的直接来源。没有时返回空列表。 */
    public List<Contribution> contributions(UUID targetId) {
        List<Contribution> stored = this.contributions.get(targetId);
        return stored == null ? List.of() : List.copyOf(stored);
    }

    /** 最后一次收下的直接金额乘接受份数。没有直接份额时返回 0。 */
    public float directShare(UUID targetId) {
        List<Contribution> stored = this.contributions.get(targetId);
        if (stored == null || stored.isEmpty()) {
            return 0.0F;
        }
        float last = stored.get(stored.size() - 1).directAmount();
        if (!Float.isFinite(last) || last <= 0.0F) {
            return 0.0F;
        }
        return last * this.count(targetId);
    }

    public String techniqueId(UUID targetId) {
        List<Contribution> stored = this.contributions.get(targetId);
        if (stored == null || stored.isEmpty()) {
            return "";
        }
        return stored.get(stored.size() - 1).techniqueId();
    }

    public String element(UUID targetId) {
        List<Contribution> stored = this.contributions.get(targetId);
        if (stored == null || stored.isEmpty() || stored.get(stored.size() - 1).element() == null) {
            return "physical";
        }
        return stored.get(stored.size() - 1).element();
    }

    public FlowSuccessPayload payload(UUID targetId) {
        return this.payloads.get(targetId);
    }

    public int takeMarks(UUID targetId) {
        return this.tideCopies.take(targetId);
    }

    /** 清掉已经交出的本轮数字和载荷。见过的轮次和复制序号不动。 */
    public void clearSettled() {
        this.counts.clear();
        this.damages.clear();
        this.contributions.clear();
        this.payloads.clear();
    }
}
