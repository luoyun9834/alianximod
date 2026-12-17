package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout;
import com.bslx.XueXiMod.shu.technique.release.bind.BoundReleasePlan;

import java.util.List;
import java.util.UUID;

/** 同一次按键共用的捕获布局、投影步下标和声明后缀。 */
final class DomainOpening {
    private final BindingLayout layout;
    private final List<Integer> projectedStepIndexes;
    private final UUID releaseIdentity;
    private final DomainCooldownClaim cooldownClaim;
    private int pendingPlacements;
    private boolean settlementClosed;

    DomainOpening(BindingLayout layout, List<Integer> projectedStepIndexes, UUID releaseIdentity) {
        this(layout, projectedStepIndexes, releaseIdentity, null);
    }

    DomainOpening(BindingLayout layout, List<Integer> projectedStepIndexes, UUID releaseIdentity,
                  DomainCooldownClaim cooldownClaim) {
        this.layout = layout;
        this.projectedStepIndexes = projectedStepIndexes == null ? List.of() : List.copyOf(projectedStepIndexes);
        this.releaseIdentity = releaseIdentity;
        this.cooldownClaim = cooldownClaim;
    }

    UUID releaseIdentity() {
        return releaseIdentity;
    }

    String laneToken() {
        return this.releaseIdentity == null ? "none" : this.releaseIdentity.toString();
    }

    /** 延迟开域还没落地。同步收尾不能提前放开这次预留。 */
    void expectDelayedPlacement() {
        pendingPlacements++;
    }

    /** 首个真实开域回传寿命。重复回调不再刷新长冷却。 */
    void notePlaced(int actualLife) {
        if (pendingPlacements > 0) {
            pendingPlacements--;
        }
        if (settlementClosed || cooldownClaim == null) {
            settlementClosed = true;
            return;
        }
        settlementClosed = true;
        cooldownClaim.placed(actualLife);
    }

    /** 这一发延迟开域取消或失败。还有其他延迟份时先不放预留。 */
    void abandonDelayed() {
        if (pendingPlacements > 0) {
            pendingPlacements--;
        }
        finishSynchronously();
    }

    /** 同步路径结束。已经提交、或仍有延迟开域时什么都不做。 */
    void finishSynchronously() {
        if (pendingPlacements > 0 || settlementClosed) {
            return;
        }
        settlementClosed = true;
        if (cooldownClaim != null) {
            cooldownClaim.release();
        }
    }

    boolean settled() {
        return settlementClosed;
    }

    BoundReleasePlan planFor(int localActionIndex) {
        if (layout == null || layout.failed()) {
            return null;
        }
        int originalIndex = layout.originalFromStep(projectedStepIndexes, localActionIndex);
        if (originalIndex < 0) {
            return null;
        }
        return layout.planAtDomain(originalIndex);
    }

    String claimFor(BoundReleasePlan plan) {
        if (plan == null || releaseIdentity == null) {
            return null;
        }
        return "bind:" + plan.originalDomainIndex() + ":" + releaseIdentity;
    }
}
