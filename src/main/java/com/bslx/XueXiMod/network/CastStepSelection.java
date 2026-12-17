package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout;
import com.bslx.XueXiMod.skill.Skill;

import java.util.List;

/** 一次按键选定的原链身份、投影步和执行切片。选定后不再重读游标。 */
final class CastStepSelection {
    private final Skill rawSkill;
    private final Skill projectedSkill;
    private final Skill executionSkill;
    private final BindingLayout layout;
    private final String signature;
    private final int stepCount;
    private final int initialCursor;
    private final int selectedCursor;
    private final List<Integer> projectedIndexes;
    private final List<Integer> originalIndexes;
    private final CastPlanContext planContext;
    private final boolean captureStep;

    CastStepSelection(Skill rawSkill, Skill projectedSkill, Skill executionSkill, BindingLayout layout,
                      String signature, int stepCount, int initialCursor, int selectedCursor,
                      List<Integer> projectedIndexes, List<Integer> originalIndexes,
                      CastPlanContext planContext, boolean captureStep) {
        this.rawSkill = rawSkill;
        this.projectedSkill = projectedSkill;
        this.executionSkill = executionSkill;
        this.layout = layout;
        this.signature = signature;
        this.stepCount = stepCount;
        this.initialCursor = initialCursor;
        this.selectedCursor = selectedCursor;
        this.projectedIndexes = projectedIndexes == null ? List.of() : List.copyOf(projectedIndexes);
        this.originalIndexes = originalIndexes == null ? List.of() : List.copyOf(originalIndexes);
        this.planContext = planContext;
        this.captureStep = captureStep;
    }

    Skill rawSkill() {
        return rawSkill;
    }

    Skill projectedSkill() {
        return projectedSkill;
    }

    Skill executionSkill() {
        return executionSkill;
    }

    BindingLayout layout() {
        return layout;
    }

    String signature() {
        return signature;
    }

    int stepCount() {
        return stepCount;
    }

    int initialCursor() {
        return initialCursor;
    }

    int selectedCursor() {
        return selectedCursor;
    }

    List<Integer> projectedIndexes() {
        return projectedIndexes;
    }

    List<Integer> originalIndexes() {
        return originalIndexes;
    }

    CastPlanContext planContext() {
        return planContext;
    }

    boolean captureStep() {
        return captureStep;
    }
}
