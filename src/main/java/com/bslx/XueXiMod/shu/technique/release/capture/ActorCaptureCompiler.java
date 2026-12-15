package com.bslx.XueXiMod.shu.technique.release.capture;

import com.bslx.XueXiMod.debug.performance.PerfCounter;
import com.bslx.XueXiMod.debug.performance.PerformanceRecorder;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.technique.chain.ChainSegment;
import com.bslx.XueXiMod.shu.technique.chain.TechniqueChain;
import com.bslx.XueXiMod.shu.technique.ChainStructureEpoch;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseKind;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.chain.ChainModifierPlan;
import com.bslx.XueXiMod.shu.technique.release.clone.water.WaterPhantomPayloadPolicy;
import com.bslx.XueXiMod.skill.Skill;

import java.util.ArrayList;
import java.util.List;

/**
 * 按释放定义上的捕获声明检查原始整链。不读主人、位置或费用，也不按术式编号分支。
 */
public final class ActorCaptureCompiler {
    private ActorCaptureCompiler() {
    }

    public static ActorCaptureInspection inspect(Skill skill) {
        if (skill == null || skill.getTechniques() == null || skill.getTechniques().isEmpty()) {
            return notApplicable();
        }
        List<Technique> techniques = skill.getTechniques();
        int captureCount = 0;
        int captureIndex = -1;
        ActorCaptureContract captureContract = null;
        for (int techniqueIndex = 0; techniqueIndex < techniques.size(); techniqueIndex++) {
            Technique technique = techniques.get(techniqueIndex);
            if (technique == null) {
                continue;
            }
            ActorCaptureContract contract = contractOf(technique);
            if (contract.mode() == ActorCaptureMode.NONE) {
                continue;
            }
            captureCount++;
            captureIndex = techniqueIndex;
            captureContract = contract;
        }
        if (captureCount == 0) {
            return notApplicable();
        }
        PerformanceRecorder.add(PerfCounter.CAPTURE_PLAN_COMPILES, 1L);
        for (Technique technique : techniques) {
            if (technique == null) {
                return refused(CaptureRefusal.CAPTURE_COMPLEX_CHAIN, ActorCaptureTexts.STRUCTURE);
            }
        }
        if (captureCount != 1 || captureContract == null
                || captureContract.mode() != ActorCaptureMode.NEXT_SINGLE_ATTACK) {
            return refused(CaptureRefusal.CAPTURE_COMPLEX_CHAIN, ActorCaptureTexts.STRUCTURE);
        }
        if (captureContract.maximumEntries() != 1) {
            return refused(CaptureRefusal.CAPTURE_COMPLEX_CHAIN, ActorCaptureTexts.STRUCTURE);
        }
        List<ChainSegment> segments = TechniqueChain.split(skill);
        int captureSegment = segmentOf(segments, captureIndex);
        if (captureSegment < 0) {
            return refused(CaptureRefusal.CAPTURE_COMPLEX_CHAIN, ActorCaptureTexts.STRUCTURE);
        }
        PayloadRestore restored = restorePayload(techniques, captureIndex);
        if (restored.refusal != null) {
            return refused(restored.refusal, restored.playerText);
        }
        Technique payload = techniques.get(restored.payloadIndex);
        if (!WaterPhantomPayloadPolicy.accepts(payload)) {
            return refused(CaptureRefusal.CAPTURE_UNSUPPORTED_PAYLOAD, ActorCaptureTexts.STRUCTURE);
        }
        if (captureContract.rejectModifiers() && restored.restoredIndexes.size() > 1) {
            return refused(CaptureRefusal.CAPTURE_COMPLEX_CHAIN, ActorCaptureTexts.STRUCTURE);
        }
        ReleaseDefinition payloadDefinition = ReleaseRegistry.get(payload.getId());
        if (payloadDefinition == null || contractOf(payload).mode() != ActorCaptureMode.NONE) {
            return refused(CaptureRefusal.CAPTURE_UNSUPPORTED_PAYLOAD, ActorCaptureTexts.STRUCTURE);
        }
        List<Integer> consumed = new ArrayList<>();
        consumed.add(captureIndex);
        consumed.addAll(restored.restoredIndexes);
        consumed.sort(Integer::compareTo);
        int nextIndex = techniques.size();
        for (int techniqueIndex = 0; techniqueIndex < techniques.size(); techniqueIndex++) {
            if (!consumed.contains(techniqueIndex) && techniqueIndex > captureIndex) {
                nextIndex = techniqueIndex;
                break;
            }
        }
        CapturedStructurePlan plan = new CapturedStructurePlan(
                captureIndex,
                List.of(restored.payloadIndex),
                consumed,
                consumed,
                List.copyOf(restored.restoredIndexes),
                nextIndex,
                payload.getId(),
                payload.getId(),
                1,
                ChainStructureEpoch.current());
        return new ActorCaptureInspection(ActorCaptureStatus.PLAN, plan, null, "");
    }

    public static boolean hostsCapture(Technique technique) {
        return contractOf(technique).mode() != ActorCaptureMode.NONE;
    }

    private static int segmentOf(List<ChainSegment> segments, int actionIndex) {
        for (int segmentIndex = 0; segmentIndex < segments.size(); segmentIndex++) {
            if (segments.get(segmentIndex).actionIndex() == actionIndex) {
                return segmentIndex;
            }
        }
        return -1;
    }

    /**
     * 从捕获者后面取第一个可伤害载荷，并保留它原本支持的索敌、弹道、规则和攻击附魔。
     * 不跳过中间的独立动作，也不把载荷不接受的修饰做成例外链。
     */
    private static PayloadRestore restorePayload(List<Technique> techniques, int captureIndex) {
        List<Integer> pending = new ArrayList<>();
        for (int techniqueIndex = captureIndex + 1; techniqueIndex < techniques.size(); techniqueIndex++) {
            Technique technique = techniques.get(techniqueIndex);
            if (technique == null || technique.getId() == null) {
                return PayloadRestore.refused(CaptureRefusal.CAPTURE_COMPLEX_CHAIN, ActorCaptureTexts.STRUCTURE);
            }
            if (removedRule(technique)) {
                continue;
            }
            ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
            if (technique.isEnchantment()) {
                if (definition != null && (definition.domain() != null || definition.explicitDomainHost())) {
                    return PayloadRestore.refused(CaptureRefusal.CAPTURE_COMPLEX_CHAIN, ActorCaptureTexts.STRUCTURE);
                }
                pending.add(techniqueIndex);
                continue;
            }
            if (isCaptureModifier(definition)) {
                pending.add(techniqueIndex);
                continue;
            }
            if (!WaterPhantomPayloadPolicy.accepts(technique) || definition == null) {
                return PayloadRestore.refused(CaptureRefusal.CAPTURE_UNSUPPORTED_PAYLOAD, ActorCaptureTexts.STRUCTURE);
            }
            for (int modifierIndex : pending) {
                if (!payloadSupports(technique, definition, techniques.get(modifierIndex))) {
                    return PayloadRestore.refused(CaptureRefusal.CAPTURE_COMPLEX_CHAIN, ActorCaptureTexts.STRUCTURE);
                }
            }
            return PayloadRestore.ready(techniqueIndex, orderedReplay(techniques, pending, techniqueIndex));
        }
        return PayloadRestore.refused(CaptureRefusal.CAPTURE_MISSING_PAYLOAD, ActorCaptureTexts.MISSING_NEXT);
    }

    private static List<Integer> orderedReplay(List<Technique> techniques, List<Integer> modifiers, int payloadIndex) {
        List<Integer> ordered = new ArrayList<>(modifiers);
        ordered.add(payloadIndex);
        ordered.sort((left, right) -> {
            int rank = Integer.compare(replayRank(techniques.get(left), left, payloadIndex),
                    replayRank(techniques.get(right), right, payloadIndex));
            return rank != 0 ? rank : Integer.compare(left, right);
        });
        return List.copyOf(ordered);
    }

    private static int replayRank(Technique technique, int index, int payloadIndex) {
        if (index == payloadIndex) {
            return 4;
        }
        if (technique != null && technique.isEnchantment()) {
            return 3;
        }
        ReleaseDefinition definition = technique == null || technique.getId() == null
                ? null : ReleaseRegistry.get(technique.getId());
        ChainRole role = definition == null ? ChainRole.ATTACK : definition.role();
        if (role == ChainRole.SEEK_SPACE || role == ChainRole.SEEK_ENTITY || role == ChainRole.SEEK_SURFACE) {
            return 0;
        }
        if (role == ChainRole.TRAJECTORY_TRACKING || role == ChainRole.TRAJECTORY_DROP
                || role == ChainRole.TRAJECTORY_PARALLEL || role == ChainRole.TRAJECTORY_SCATTER
                || role == ChainRole.TRAJECTORY_UPWELL || role == ChainRole.TRAJECTORY_PIERCING) {
            return 1;
        }
        return 2;
    }

    private static boolean payloadSupports(Technique payload, ReleaseDefinition payloadDefinition, Technique modifier) {
        if (modifier != null && modifier.isEnchantment()) {
            return true;
        }
        ReleaseDefinition modifierDefinition = modifier == null || modifier.getId() == null
                ? null : ReleaseRegistry.get(modifier.getId());
        if (payload == null || payloadDefinition == null || modifierDefinition == null) {
            return false;
        }
        boolean conditional = payload.getBaseDamage() <= 0.0F && payloadDefinition.conditionalEffect() != null;
        boolean operationHost = payloadDefinition.role() == ChainRole.EVENT_RESPONSE
                || payloadDefinition.role() == ChainRole.TRAJECTORY_MANIPULATION;
        return switch (modifierDefinition.role()) {
            case SEEK_ENTITY -> payloadDefinition.acceptsInitialAim() || payloadDefinition.acceptsTargetOverride();
            case SEEK_SPACE -> !conditional && !operationHost;
            case TRAJECTORY_DROP, TRAJECTORY_PARALLEL, TRAJECTORY_TRACKING, TRAJECTORY_SCATTER, TRAJECTORY_UPWELL ->
                    !conditional && !operationHost
                            && (payloadDefinition.acceptsPathOverride() || payloadDefinition.trajectoryMutable());
            case TRAJECTORY_PIERCING -> ChainModifierPlan.acceptsPiercing(payloadDefinition);
            case RULE_TRIPLE -> !conditional && !operationHost && modifierDefinition.replication() != null;
            default -> energyModifier(modifierDefinition) && acceptsChainEnergy(payload, payloadDefinition);
        };
    }

    private static boolean isCaptureModifier(ReleaseDefinition definition) {
        if (definition == null || definition.domain() != null || definition.explicitDomainHost()) {
            return false;
        }
        ChainRole role = definition.role();
        if (role == ChainRole.SEEK_SPACE || role == ChainRole.SEEK_ENTITY || role == ChainRole.SEEK_SURFACE
                || role == ChainRole.TRAJECTORY_TRACKING || role == ChainRole.TRAJECTORY_DROP
                || role == ChainRole.TRAJECTORY_PARALLEL || role == ChainRole.TRAJECTORY_UPWELL
                || role == ChainRole.TRAJECTORY_SCATTER || role == ChainRole.TRAJECTORY_PIERCING
                || role == ChainRole.RULE_TRIPLE || role == ChainRole.RULE_DUAL
                || role == ChainRole.RULE_STAGGER || role == ChainRole.RULE_HIT_CONTINUE
                || role == ChainRole.RULE_SEQUENTIAL_AMPLIFY || role == ChainRole.RULE_GUIDED_RELEASE
                || role == ChainRole.RULE_COOPERATIVE || role == ChainRole.RULE_DOMAIN_BIND) {
            return true;
        }
        return energyModifier(definition);
    }

    private static boolean energyModifier(ReleaseDefinition definition) {
        float supplied = definition.chainEnergyScale();
        return Float.isFinite(supplied) && supplied > 0.0F && Math.abs(supplied - 1.0F) > 0.001F;
    }

    private static boolean acceptsChainEnergy(Technique payload, ReleaseDefinition definition) {
        if (payload.getType() != TechniqueType.MAGIC || payload.isEnchantment()) {
            return false;
        }
        ShuAttribute attribute = payload.getAttribute();
        return attribute != null && attribute != ShuAttribute.NONE
                && definition.kind() == ReleaseKind.HIT_VOLUME;
    }

    private static boolean removedRule(Technique technique) {
        String techniqueId = technique.getId();
        return "rule_interleave".equals(techniqueId) || "rule_damage_tally".equals(techniqueId);
    }

    private static final class PayloadRestore {
        private final int payloadIndex;
        private final List<Integer> restoredIndexes;
        private final CaptureRefusal refusal;
        private final String playerText;

        private PayloadRestore(int payloadIndex, List<Integer> restoredIndexes,
                               CaptureRefusal refusal, String playerText) {
            this.payloadIndex = payloadIndex;
            this.restoredIndexes = restoredIndexes == null ? List.of() : restoredIndexes;
            this.refusal = refusal;
            this.playerText = playerText == null ? "" : playerText;
        }

        private static PayloadRestore ready(int payloadIndex, List<Integer> restoredIndexes) {
            return new PayloadRestore(payloadIndex, restoredIndexes, null, "");
        }

        private static PayloadRestore refused(CaptureRefusal refusal, String playerText) {
            return new PayloadRestore(-1, List.of(), refusal, playerText);
        }
    }

    private static ActorCaptureContract contractOf(Technique technique) {
        if (technique == null || technique.getId() == null) {
            return ActorCaptureContract.NONE;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        if (definition == null || definition.actorCapture() == null) {
            return ActorCaptureContract.NONE;
        }
        return definition.actorCapture();
    }

    private static ActorCaptureInspection notApplicable() {
        return new ActorCaptureInspection(ActorCaptureStatus.NOT_APPLICABLE, null, null, "");
    }

    private static ActorCaptureInspection refused(CaptureRefusal refusal, String playerText) {
        return new ActorCaptureInspection(ActorCaptureStatus.REFUSED, null, refusal, playerText);
    }
}
