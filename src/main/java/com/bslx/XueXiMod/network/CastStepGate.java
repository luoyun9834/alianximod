package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.skill.Skill;

import java.util.List;

/** 从原游标最多走一轮。只跳过独立冷却步，按住时停在仍要重新按下或引导的候选前。 */
final class CastStepGate {
    static final int COOLING = -1;
    static final int WAIT_PRESS = -2;

    private CastStepGate() {
    }

    static int land(int cursor, int stepCount, boolean[] cooling, boolean[] freshPress, boolean holdContinuation) {
        if (stepCount <= 0) {
            return 0;
        }
        int storedCursor = cursor >= 0 && cursor < stepCount ? cursor : 0;
        for (int offset = 0; offset < stepCount; offset++) {
            int stepIndex = (storedCursor + offset) % stepCount;
            if (holdContinuation && needsPress(freshPress, stepIndex)) {
                return WAIT_PRESS;
            }
            if (cooling != null && stepIndex < cooling.length && cooling[stepIndex]) {
                continue;
            }
            return stepIndex;
        }
        return COOLING;
    }

    static boolean stepNeedsFreshPress(Skill projectedSkill, List<Integer> projectedIndexes) {
        if (projectedSkill == null || projectedIndexes == null || projectedSkill.getTechniques() == null) {
            return false;
        }
        List<Technique> techniques = projectedSkill.getTechniques();
        for (int projectedIndex : projectedIndexes) {
            if (projectedIndex < 0 || projectedIndex >= techniques.size()) {
                continue;
            }
            Technique technique = techniques.get(projectedIndex);
            ReleaseDefinition definition = technique == null ? null : ReleaseRegistry.get(technique.getId());
            if (definition == null) {
                continue;
            }
            if (definition.requiresFreshPress() || definition.role() == ChainRole.RULE_GUIDED_RELEASE) {
                return true;
            }
        }
        return false;
    }

    private static boolean needsPress(boolean[] freshPress, int stepIndex) {
        return freshPress != null && stepIndex >= 0 && stepIndex < freshPress.length && freshPress[stepIndex];
    }
}
