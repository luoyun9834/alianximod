package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.ElementReaction;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.EnchantmentDefinition;
import com.bslx.XueXiMod.shu.technique.EnchantmentRegistry;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureCompiler;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureInspection;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureStatus;
import com.bslx.XueXiMod.shu.technique.release.capture.CapturedStructurePlan;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastExpansion;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastMember;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastParser;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastSpec;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainSpawnInheritance;
import com.bslx.XueXiMod.skill.Skill;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 一条链拆成依次释放的几发。多重按原始格展开的下一格分步，普通一发仍是一个宿主。 */
final class ChainSteps {
    private ChainSteps() {
    }

    static List<List<Integer>> list(Skill skill) {
        List<Technique> techniques = skill.getTechniques();
        CapturedStructurePlan capturePlan = capturedPlan(skill);
        Set<Integer> capturedIndexes = capturePlan == null
                ? Set.of() : new HashSet<>(capturePlan.consumedOriginalIndexes());
        List<List<Integer>> steps = new ArrayList<>();
        int techniqueIndex = 0;
        while (techniqueIndex < techniques.size()) {
            if (isRemoved(techniques, techniqueIndex)) {
                techniqueIndex++;
                continue;
            }
            if (capturePlan != null && techniqueIndex == capturePlan.captureOriginalIndex()) {
                List<Integer> captureStep = new ArrayList<>(capturePlan.consumedOriginalIndexes());
                captureStep.sort(Integer::compareTo);
                steps.add(captureStep);
                techniqueIndex++;
                continue;
            }
            if (capturedIndexes.contains(techniqueIndex)) {
                techniqueIndex++;
                continue;
            }
            MulticastHit multicastHit = findMulticast(techniques, techniqueIndex);
            if (multicastHit != null) {
                steps.add(multicastHit.stepIndexes);
                techniqueIndex = multicastHit.nextIndex > techniqueIndex ? multicastHit.nextIndex : techniqueIndex + 1;
                continue;
            }
            List<Integer> step = new ArrayList<>();
            boolean sawHost = false;
            while (techniqueIndex < techniques.size()) {
                Technique technique = techniques.get(techniqueIndex);
                if (isRemoved(techniques, techniqueIndex)) {
                    techniqueIndex++;
                    continue;
                }
                if (multicastSpec(technique) != null) {
                    break;
                }
                if (waitsForHost(technique)) {
                    step.add(techniqueIndex);
                    techniqueIndex++;
                    continue;
                }
                if (technique.isEnchantment() && laterHost(techniques, techniqueIndex + 1) >= 0) {
                    if (!isDomainHost(technique)) {
                    step.add(techniqueIndex);
                    techniqueIndex++;
                    continue;
                    }
                }
                step.add(techniqueIndex);
                techniqueIndex++;
                sawHost = true;
                break;
            }
            if (sawHost) {
                steps.add(step);
            }
        }
        return steps;
    }

    /**
     * 从这一格看是否打开一步多重。动作紧挨多重时，传入动作下标也能拿到它后面的展开。
     * 下标属于传入列表。没有多重时返回 null。
     */
    static MulticastExpansion expansionFrom(List<Technique> techniques, int fromIndex) {
        MulticastHit multicastHit = findMulticast(techniques, fromIndex);
        if (multicastHit == null) {
            return null;
        }
        return multicastHit.expansion;
    }

    /** 两个原始宿主是否落在同一次多重展开里。不再用 pullAfterA 的旧窗口。 */
    static boolean hostsShareExpansion(List<Technique> techniques, int leftIndex, int rightIndex) {
        if (techniques == null || leftIndex < 0 || rightIndex < 0 || leftIndex == rightIndex) {
            return false;
        }
        int techniqueIndex = 0;
        while (techniqueIndex < techniques.size()) {
            MulticastHit multicastHit = findMulticast(techniques, techniqueIndex);
            if (multicastHit == null) {
                techniqueIndex++;
                continue;
            }
            boolean leftFound = false;
            boolean rightFound = false;
            for (MulticastMember member : multicastHit.expansion.orderedMembers()) {
                if (member.hostIndex() == leftIndex) {
                    leftFound = true;
                }
                if (member.hostIndex() == rightIndex) {
                    rightFound = true;
                }
            }
            if (leftFound && rightFound) {
                return true;
            }
            techniqueIndex = multicastHit.nextIndex > techniqueIndex ? multicastHit.nextIndex : techniqueIndex + 1;
        }
        return false;
    }

    static String signature(Skill skill) {
        StringBuilder builder = new StringBuilder();
        for (Technique technique : skill.getTechniques()) {
            if (builder.length() > 0) {
                builder.append('|');
            }
            builder.append(technique.getId());
        }
        return builder.toString();
    }

    /**
     * 完整原装配的进度身份。保留被绑定消费的格子，不随执行切片改变。
     * 通道区分法杖、普通剑技和灼灼混合链。
     */
    static String assemblySignature(Skill skill, String progressLane) {
        String laneName = progressLane == null || progressLane.isBlank() ? "sword" : progressLane;
        StringBuilder builder = new StringBuilder(laneName).append('\n');
        if (skill == null) {
            return builder.append("empty").toString();
        }
        builder.append(skill.getType() == null ? "NONE" : skill.getType().name()).append('\n');
        builder.append(skill.routesBySegment() ? '1' : '0').append('\n');
        List<Technique> techniques = skill.getTechniques();
        int techniqueCount = techniques == null ? 0 : techniques.size();
        for (int techniqueIndex = 0; techniqueIndex < techniqueCount; techniqueIndex++) {
            if (techniqueIndex > 0) {
                builder.append('|');
            }
            Technique technique = techniques.get(techniqueIndex);
            builder.append(technique == null || technique.getId() == null ? "missing" : technique.getId());
            builder.append('#').append(skill.getEmbryo(techniqueIndex).getId());
            builder.append('@').append(skill.assemblySlot(techniqueIndex));
        }
        return builder.toString();
    }

    static String progressLane(boolean staffCarrier, boolean peachMixed) {
        if (staffCarrier) {
            return "staff";
        }
        return peachMixed ? "peach" : "sword";
    }

    /** 完整原链上的捕获计划。没有可执行计划时仍按普通步拆开。 */
    private static CapturedStructurePlan capturedPlan(Skill skill) {
        ActorCaptureInspection inspection = ActorCaptureCompiler.inspect(skill);
        if (inspection.status() != ActorCaptureStatus.PLAN) {
            return null;
        }
        return inspection.plan();
    }

    /** 步进下标的不可变副本。缓存布局和未命中回退都从 {@link #list} 来，不推进游标。 */
    static List<List<Integer>> freezeListed(List<List<Integer>> listed) {
        List<List<Integer>> frozen = new ArrayList<>(listed.size());
        for (List<Integer> step : listed) {
            frozen.add(List.copyOf(step));
        }
        return List.copyOf(frozen);
    }

    static Skill slice(Skill skill, List<Integer> indexes) {
        List<Technique> techniques = new ArrayList<>();
        List<ShuAttribute> embryos = new ArrayList<>();
        List<Integer> assemblySlots = new ArrayList<>();
        for (int index : indexes) {
            techniques.add(skill.getTechniques().get(index));
            embryos.add(skill.getEmbryo(index));
            assemblySlots.add(skill.assemblySlot(index));
        }
        return new Skill(skill.getName(), skill.getType(), techniques, embryos, assemblySlots,
                skill.routesBySegment());
    }

    /**
     * 这一发的冷却。普通步仍是传入下标之和。
     * 多重步只加计费下标，再加前导动作和它前面的附魔。空展开只留这组动作冷却。
     */
    static int cooldown(Skill skill, List<Integer> indexes, double cooldownReduction) {
        int ordinaryTicks = 0;
        int independentGap = 0;
        for (int index : billedIndexes(skill, indexes)) {
            Technique technique = skill.getTechniques().get(index);
            if (IndependentCooldownRules.techniqueId(technique) != null) {
                independentGap += CastCooldown.carrierGap(technique, cooldownReduction);
                continue;
            }
            if (technique.isEnchantment()) {
                ordinaryTicks += enchantCooldown(skill, index, technique);
            } else {
                List<Integer> attached = enchantIndexes(indexes, index);
                ordinaryTicks += DomainSpawnInheritance.displayedAttackCooldown(technique,
                        DomainSpawnInheritance.matchedByOwn(technique.getAttribute(), skill, attached), null);
            }
        }
        return SkillSegmentMath.scaleCooldown(ordinaryTicks, cooldownReduction) + independentGap;
    }

    private static List<Integer> billedIndexes(Skill skill, List<Integer> indexes) {
        if (skill == null || indexes == null || indexes.isEmpty()) {
            return List.of();
        }
        int anchor = indexes.get(0);
        for (int index : indexes) {
            if (index < anchor) {
                anchor = index;
            }
        }
        MulticastHit multicastHit = findMulticast(skill.getTechniques(), anchor);
        if (multicastHit == null) {
            return indexes;
        }
        if (!multicastHit.expansion.releases()) {
            List<Integer> actionIndexes = new ArrayList<>();
            for (int index : indexes) {
                if (belongsToLeadingAction(skill, multicastHit.actionSlot, index)) {
                    actionIndexes.add(index);
                }
            }
            return actionIndexes;
        }
        Set<Integer> chargedSlots = new HashSet<>(multicastHit.expansion.chargedIndexes());
        List<Integer> kept = new ArrayList<>();
        for (int index : indexes) {
            if (chargedSlots.contains(index) || belongsToLeadingAction(skill, multicastHit.actionSlot, index)) {
                kept.add(index);
            }
        }
        return kept;
    }

    private static boolean belongsToLeadingAction(Skill skill, int actionSlot, int index) {
        if (actionSlot < 0 || index < 0 || index >= skill.getTechniques().size()) {
            return false;
        }
        if (index == actionSlot) {
            return true;
        }
        return index < actionSlot && skill.getTechniques().get(index).isEnchantment();
    }

    private static int enchantCooldown(Skill skill, int index, Technique technique) {
        EnchantmentDefinition definition = EnchantmentRegistry.get(technique.getId());
        if (definition == null) {
            return SkillSegmentMath.configuredBaseCooldown(technique);
        }
        ElementReaction reaction = ElementReaction.of(skill.getEmbryo(index), definition.element());
        int configured = SkillSegmentMath.configuredBaseCooldown(technique);
        int cooldown = (int) Math.round(configured * reaction.cooldownMultiplier());
        return configured > 0 ? Math.max(1, cooldown) : 0;
    }

    private static List<Integer> enchantIndexes(List<Integer> indexes, int hostIndex) {
        List<Integer> enchantIndexes = new ArrayList<>();
        for (int index : indexes) {
            if (index < hostIndex) {
                enchantIndexes.add(index);
            }
        }
        return enchantIndexes;
    }

    private static MulticastHit findMulticast(List<Technique> techniques, int fromIndex) {
        if (techniques == null || fromIndex < 0 || fromIndex >= techniques.size()) {
            return null;
        }
        int probed = indexAfterPrefixes(techniques, fromIndex);
        int actionSlot = -1;
        int opened = -1;
        if (probed < techniques.size() && opensActionWindow(techniques.get(probed))) {
            int afterAction = MulticastParser.openingIndex(techniques, probed + 1);
            if (afterAction >= 0) {
                actionSlot = probed;
                opened = afterAction;
            }
        }
        if (opened < 0) {
            opened = MulticastParser.openingIndex(techniques, fromIndex);
        }
        if (opened < 0) {
            return null;
        }
        MulticastExpansion expansion = MulticastParser.parse(techniques, opened);
        if (expansion == null || !expansion.applicable()) {
            return null;
        }
        List<Integer> stepIndexes = new ArrayList<>();
        if (actionSlot >= 0) {
            for (int slotIndex = fromIndex; slotIndex <= actionSlot && slotIndex < techniques.size(); slotIndex++) {
                if (!isRemoved(techniques, slotIndex)) {
                    stepIndexes.add(slotIndex);
                }
            }
        }
        for (int consumedIndex : expansion.consumedIndexes()) {
            if (consumedIndex >= fromIndex && (actionSlot < 0 || consumedIndex > actionSlot)) {
                stepIndexes.add(consumedIndex);
            }
        }
        if (stepIndexes.isEmpty()) {
            return null;
        }
        int nextIndex = expansion.nextIndex();
        if (nextIndex < fromIndex) {
            nextIndex = fromIndex;
        }
        return new MulticastHit(expansion, List.copyOf(stepIndexes), nextIndex, actionSlot);
    }

    private static int indexAfterPrefixes(List<Technique> techniques, int fromIndex) {
        int probeIndex = fromIndex;
        while (probeIndex < techniques.size() && prefixBeforeHost(techniques.get(probeIndex))) {
            probeIndex++;
        }
        return probeIndex;
    }

    private static boolean prefixBeforeHost(Technique technique) {
        if (technique == null) {
            return false;
        }
        if (SkillSegmentMath.isRemovedRule(technique.getId()) || technique.isEnchantment()) {
            return !isDomainHost(technique);
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        if (definition == null || definition.multicastSpec() != null) {
            return false;
        }
        if (definition.replication() != null) {
            return true;
        }
        ChainRole role = definition.role();
        if (role == ChainRole.SEEK_SPACE || role == ChainRole.SEEK_ENTITY
                || role == ChainRole.TRAJECTORY_TRACKING || role == ChainRole.TRAJECTORY_DROP
                || role == ChainRole.TRAJECTORY_PARALLEL || role == ChainRole.TRAJECTORY_SCATTER
                || role == ChainRole.TRAJECTORY_PIERCING
                || role == ChainRole.RULE_SEQUENTIAL_AMPLIFY
                || role == ChainRole.RULE_GUIDED_RELEASE) {
            return true;
        }
        float supplied = definition.chainEnergyScale();
        return Float.isFinite(supplied) && Math.abs(supplied - 1f) > 0.001f;
    }

    private static int laterHost(List<Technique> techniques, int from) {
        for (int techniqueIndex = from; techniqueIndex < techniques.size(); techniqueIndex++) {
            Technique technique = techniques.get(techniqueIndex);
            if (isRemoved(techniques, techniqueIndex) || technique.isEnchantment() || waitsForHost(technique)) {
                if (technique == null || !technique.isEnchantment() || !isDomainHost(technique)) {
                    continue;
                }
            }
            if (multicastSpec(technique) != null) {
                return -1;
            }
            return techniqueIndex;
        }
        return -1;
    }

    private static boolean waitsForHost(Technique technique) {
        if ((technique.isEnchantment() && !isDomainHost(technique)) || multicastSpec(technique) != null) {
            return false;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        if (definition == null) {
            return false;
        }
        ChainRole role = definition.role();
        if (role == ChainRole.SEEK_SPACE || role == ChainRole.SEEK_ENTITY
                || role == ChainRole.TRAJECTORY_TRACKING || role == ChainRole.TRAJECTORY_DROP
                || role == ChainRole.TRAJECTORY_PARALLEL || role == ChainRole.TRAJECTORY_SCATTER
                || role == ChainRole.TRAJECTORY_PIERCING
                || role == ChainRole.RULE_SEQUENTIAL_AMPLIFY
                || role == ChainRole.RULE_GUIDED_RELEASE
                || role == ChainRole.RULE_TRIPLE || definition.replication() != null) {
            return true;
        }
        float supplied = definition.chainEnergyScale();
        return Float.isFinite(supplied) && Math.abs(supplied - 1f) > 0.001f;
    }

    /** 自带领域或显式领域宿主标记。普通附魔两者都没有。 */
    private static boolean isDomainHost(Technique technique) {
        if (technique == null) {
            return false;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        return definition != null && (definition.domain() != null || definition.explicitDomainHost());
    }

    /** 条件动作按自己的提交结果结算，不占用后续宿主，也不等待冲刺接触。 */
    static boolean opensActionWindow(Technique technique) {
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        return definition != null && definition.role() == ChainRole.ACTION
                && !SkillSegmentMath.isConditionalRelease(technique);
    }

    private static boolean isRemoved(List<Technique> techniques, int techniqueIndex) {
        Technique technique = techniques.get(techniqueIndex);
        return technique != null && SkillSegmentMath.isRemovedRule(technique.getId());
    }

    private static MulticastSpec multicastSpec(Technique technique) {
        if (technique == null) {
            return null;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        if (definition == null) {
            return null;
        }
        return definition.multicastSpec();
    }

    private static final class MulticastHit {
        private final MulticastExpansion expansion;
        private final List<Integer> stepIndexes;
        private final int nextIndex;
        private final int actionSlot;

        private MulticastHit(MulticastExpansion expansion, List<Integer> stepIndexes, int nextIndex, int actionSlot) {
            this.expansion = expansion;
            this.stepIndexes = stepIndexes;
            this.nextIndex = nextIndex;
            this.actionSlot = actionSlot;
        }
    }
}
