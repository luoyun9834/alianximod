package com.bslx.XueXiMod.shu.technique.release.cooperative;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CancelReason;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 已经降好、还没扣费的一次释放。拒绝和魔力不足都停在扣费之前。 */
public final class CooperativeCastBuild {
    private final @Nullable ExecutionFamilyPlan plan;
    private final @Nullable CooperativeCastRecipe recipe;
    private final @Nullable String refusalKey;
    private final boolean insufficientMana;
    private final boolean deferredCooldown;
    private final int quotedCooldownTicks;
    private final List<Technique> fired;
    private final @Nullable CancelReason soloReason;

    private CooperativeCastBuild(@Nullable ExecutionFamilyPlan plan, @Nullable CooperativeCastRecipe recipe,
                                 @Nullable String refusalKey, boolean insufficientMana, boolean deferredCooldown,
                                 int quotedCooldownTicks, List<Technique> fired, @Nullable CancelReason soloReason) {
        this.plan = plan;
        this.recipe = recipe;
        this.refusalKey = refusalKey;
        this.insufficientMana = insufficientMana;
        this.deferredCooldown = deferredCooldown;
        this.quotedCooldownTicks = quotedCooldownTicks;
        this.fired = fired;
        this.soloReason = soloReason;
    }

    public static CooperativeCastBuild ready(ExecutionFamilyPlan plan, CooperativeCastRecipe recipe,
                                             boolean deferredCooldown, int quotedCooldownTicks, List<Technique> fired,
                                             @Nullable CancelReason soloReason) {
        return new CooperativeCastBuild(plan, recipe, null, false, deferredCooldown, quotedCooldownTicks,
                List.copyOf(fired), soloReason);
    }

    public static CooperativeCastBuild refused(String refusalKey) {
        return new CooperativeCastBuild(null, null, refusalKey, false, false, 0, List.of(), null);
    }

    public static CooperativeCastBuild unaffordable() {
        return new CooperativeCastBuild(null, null, null, true, false, 0, List.of(), null);
    }

    public boolean accepted() {
        return plan != null && recipe != null;
    }

    public @Nullable CancelReason soloReason() {
        return soloReason;
    }

    public @Nullable ExecutionFamilyPlan plan() {
        return plan;
    }

    public @Nullable CooperativeCastRecipe recipe() {
        return recipe;
    }

    public @Nullable String refusalKey() {
        return refusalKey;
    }

    public boolean insufficientMana() {
        return insufficientMana;
    }

    public boolean deferredCooldown() {
        return deferredCooldown;
    }

    public int quotedCooldownTicks() {
        return quotedCooldownTicks;
    }

    public List<Technique> fired() {
        return fired;
    }
}
