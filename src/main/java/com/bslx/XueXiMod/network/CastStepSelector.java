package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout;
import com.bslx.XueXiMod.shu.technique.release.bind.BoundReleasePlan;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureCompiler;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureInspection;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureStatus;
import com.bslx.XueXiMod.shu.technique.release.capture.CapturedStructurePlan;
import com.bslx.XueXiMod.skill.Skill;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** 对完整投影只读一次游标。缓存命中和分步回退共用这次选择，不再对切片取游标。 */
final class CastStepSelector {
    static final String OVERLAP_TEXT = "捕获和领域绑定不能消费同一格";
    static final String REPAIRED_TEXT = "领域绑定不能重新配对捕获载荷";

    private CastStepSelector() {
    }

    static CastStepSelection select(ServerPlayer player, ItemStack carrier, int slot, Skill rawSkill,
                                    Skill projectedSkill, BindingLayout layout, CompiledCastPlan castPlan,
                                    String progressLane) {
        return choose(player, carrier, slot, rawSkill, projectedSkill, layout, castPlan, progressLane, false).selection();
    }

    static CastStepChoice choose(ServerPlayer player, ItemStack carrier, int slot, Skill rawSkill,
                                 Skill projectedSkill, BindingLayout layout, CompiledCastPlan castPlan,
                                 String progressLane, boolean holdContinuation) {
        List<List<Integer>> listedSteps = listedSteps(projectedSkill, castPlan);
        String signature = ChainSteps.assemblySignature(rawSkill, progressLane);
        int stepCount = listedSteps.size();
        int initialCursor = stepCount == 0
                ? 0
                : ChainProgress.current(player, carrier, slot, signature, stepCount);
        List<IndependentCooldownRules.ProjectedStep> projectedSteps = IndependentCooldownRules.project(rawSkill);
        boolean aligned = projectedSteps.size() == stepCount;
        boolean[] cooling = new boolean[stepCount];
        boolean[] freshPress = new boolean[stepCount];
        for (int stepIndex = 0; stepIndex < stepCount; stepIndex++) {
            freshPress[stepIndex] = CastStepGate.stepNeedsFreshPress(projectedSkill, listedSteps.get(stepIndex));
            cooling[stepIndex] = aligned && stepCooling(player, projectedSteps.get(stepIndex).hosts());
        }
        int landed = CastStepGate.land(initialCursor, stepCount, cooling, freshPress, holdContinuation);
        if (landed == CastStepGate.COOLING) {
            return CastStepChoice.cooling();
        }
        if (landed == CastStepGate.WAIT_PRESS) {
            return CastStepChoice.waitForPress();
        }
        CastStepSelection selection = compose(rawSkill, projectedSkill, layout, castPlan, listedSteps, signature,
                initialCursor, landed, captureHost(rawSkill));
        List<IndependentCooldownRules.HostRef> hosts = aligned && landed >= 0 && landed < projectedSteps.size()
                ? projectedSteps.get(landed).hosts()
                : List.of();
        return CastStepChoice.ready(selection, hosts);
    }

    /** 按住续发停在当前候选前。新按下不调用这里。 */
    static boolean holdWaits(ServerPlayer player, ItemStack carrier, int slot, Skill rawSkill) {
        if (player == null || rawSkill == null) {
            return false;
        }
        BindingLayout layout;
        try {
            layout = BindingLayout.compile(rawSkill);
        } catch (RuntimeException compilerMissing) {
            return false;
        }
        if (layout.failed() || layout.projectedSkill() == null) {
            return false;
        }
        boolean peachMixed = slot == 0 && !StaffItem.holds(carrier)
                && com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.readsMixedChain(player);
        CompiledCastPlan castPlan = player.getServer() == null
                ? null
                : CastPlanCache.lookup(player.getServer(), layout.projectedSkill());
        CastStepChoice choice = choose(player, carrier, slot, rawSkill, layout.projectedSkill(), layout, castPlan,
                ChainSteps.progressLane(StaffItem.holds(carrier), peachMixed), true);
        return choice.kind() == CastStepChoice.WAIT_PRESS;
    }

    static CastStepSelection compose(Skill rawSkill, Skill projectedSkill, BindingLayout layout,
                                     CompiledCastPlan castPlan, List<List<Integer>> listedSteps, String signature,
                                     int initialCursor, int captureHostIndex) {
        int stepCount = listedSteps == null ? 0 : listedSteps.size();
        int storedCursor = stepCount == 0 || initialCursor < 0 || initialCursor >= stepCount ? 0 : initialCursor;
        return compose(rawSkill, projectedSkill, layout, castPlan, listedSteps, signature, storedCursor, storedCursor,
                captureHostIndex);
    }

    static CastStepSelection compose(Skill rawSkill, Skill projectedSkill, BindingLayout layout,
                                     CompiledCastPlan castPlan, List<List<Integer>> listedSteps, String signature,
                                     int storedCursor, int selectedCursor, int captureHostIndex) {
        List<List<Integer>> steps = listedSteps == null ? List.of() : listedSteps;
        int stepCount = steps.size();
        int chosenCursor = 0;
        List<Integer> projectedIndexes;
        Skill executionSkill;
        CastPlanContext planContext = null;
        if (stepCount == 0) {
            projectedIndexes = identityIndexes(projectedSkill);
            executionSkill = projectedSkill;
            if (castPlan != null) {
                planContext = new CastPlanContext(projectedSkill, castPlan.slice(-1));
            }
        } else {
            chosenCursor = selectedCursor >= 0 && selectedCursor < stepCount ? selectedCursor : 0;
            projectedIndexes = steps.get(chosenCursor);
            executionSkill = ChainSteps.slice(projectedSkill, projectedIndexes);
            if (castPlan != null) {
                CompiledCastPlan.Slice selectedSlice = castPlan.slice(chosenCursor);
                if (selectedSlice != null) {
                    planContext = new CastPlanContext(executionSkill, selectedSlice);
                }
            }
        }
        List<Integer> originalIndexes = new ArrayList<>(projectedIndexes.size());
        boolean captureStep = false;
        for (int projectedIndex : projectedIndexes) {
            int originalIndex = layout == null ? projectedIndex : layout.originalIndex(projectedIndex);
            if (originalIndex < 0) {
                originalIndex = projectedIndex;
            }
            originalIndexes.add(originalIndex);
            if (captureHostIndex >= 0 && originalIndex == captureHostIndex) {
                captureStep = true;
            }
        }
        int frozenCursor = stepCount == 0 || storedCursor < 0 || storedCursor >= Math.max(stepCount, 1) ? 0 : storedCursor;
        if (stepCount == 0) {
            frozenCursor = 0;
        }
        return new CastStepSelection(rawSkill, projectedSkill, executionSkill, layout, signature, stepCount,
                frozenCursor, chosenCursor, projectedIndexes, originalIndexes, planContext, captureStep);
    }

    private static boolean stepCooling(ServerPlayer player, List<IndependentCooldownRules.HostRef> hosts) {
        if (player == null || hosts == null || hosts.isEmpty()) {
            return false;
        }
        for (IndependentCooldownRules.HostRef host : hosts) {
            if (host == null || host.techniqueId() == null) {
                continue;
            }
            if (CastCooldown.remaining(player, host.techniqueId()) > 0L
                    || IndependentCooldownStore.reserved(player, host.techniqueId())) {
                return true;
            }
        }
        return false;
    }

    static String captureConflict(Skill rawSkill, BindingLayout layout, CapturedStructurePlan capturePlan) {
        if (rawSkill == null || rawSkill.getTechniques() == null || layout == null || layout.failed()
                || capturePlan == null) {
            return null;
        }
        int rawCount = rawSkill.getTechniques().size();
        boolean[] retained = new boolean[rawCount];
        Skill projectedSkill = layout.projectedSkill();
        int projectedCount = projectedSkill == null || projectedSkill.getTechniques() == null
                ? 0
                : projectedSkill.getTechniques().size();
        for (int projectedIndex = 0; projectedIndex < projectedCount; projectedIndex++) {
            int originalIndex = layout.originalIndex(projectedIndex);
            if (originalIndex >= 0 && originalIndex < retained.length) {
                retained[originalIndex] = true;
            }
        }
        for (int consumedIndex : capturePlan.consumedOriginalIndexes()) {
            if (consumedIndex >= 0 && consumedIndex < retained.length && !retained[consumedIndex]) {
                return OVERLAP_TEXT;
            }
        }
        for (int domainIndex = 0; domainIndex < rawCount; domainIndex++) {
            BoundReleasePlan boundPlan = layout.planAtDomain(domainIndex);
            if (boundPlan == null) {
                continue;
            }
            for (int consumedIndex : capturePlan.consumedOriginalIndexes()) {
                if (boundPlan.consumedOriginalIndexes().contains(consumedIndex)) {
                    return OVERLAP_TEXT;
                }
            }
            for (int payloadIndex : capturePlan.payloadOriginalIndexes()) {
                if (boundPlan.consumedOriginalIndexes().contains(payloadIndex)) {
                    return REPAIRED_TEXT;
                }
            }
        }
        return null;
    }

    private static List<List<Integer>> listedSteps(Skill projectedSkill, CompiledCastPlan castPlan) {
        if (castPlan != null && castPlan.stepCount() > 0) {
            List<List<Integer>> copied = new ArrayList<>(castPlan.stepCount());
            for (int stepIndex = 0; stepIndex < castPlan.stepCount(); stepIndex++) {
                copied.add(List.copyOf(castPlan.stepIndexes(stepIndex)));
            }
            return List.copyOf(copied);
        }
        if (castPlan != null || projectedSkill == null) {
            return List.of();
        }
        return ChainSteps.list(projectedSkill);
    }

    private static int captureHost(Skill rawSkill) {
        ActorCaptureInspection inspection = ActorCaptureCompiler.inspect(rawSkill);
        if (inspection.status() != ActorCaptureStatus.PLAN || inspection.plan() == null) {
            return -1;
        }
        return inspection.plan().captureOriginalIndex();
    }

    private static List<Integer> identityIndexes(Skill skill) {
        int techniqueCount = skill == null || skill.getTechniques() == null ? 0 : skill.getTechniques().size();
        List<Integer> indexes = new ArrayList<>(techniqueCount);
        for (int techniqueIndex = 0; techniqueIndex < techniqueCount; techniqueIndex++) {
            indexes.add(techniqueIndex);
        }
        return indexes;
    }
}
