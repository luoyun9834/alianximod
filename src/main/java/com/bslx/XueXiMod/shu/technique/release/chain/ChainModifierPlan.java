package com.bslx.XueXiMod.shu.technique.release.chain;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseKind;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.ReleaseTag;
import com.bslx.XueXiMod.shu.technique.release.Trajectory;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastExpansion;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastMember;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 原始装配格上的贯穿、递势和引导绑定。
 * 编译保存合法绑定；不兼容、缺宿主或缺组时只让该修饰静默失效。
 */
public final class ChainModifierPlan {
    public static final String PIERCING_ID = "trajectory_piercing";
    public static final String SEQUENTIAL_ID = "rule_sequential_amplify";
    public static final String GUIDED_ID = "rule_guided_release";
    public static final int PIERCING_TARGET_LIMIT = 3;
    public static final int GRID_COLUMNS = 8;
    public static final int SWORD_COLUMNS = 12;
    public static final double DEFAULT_SEQUENTIAL_STEP = 0.7D;
    public static final int DEFAULT_SEQUENTIAL_CAP = 4;
    public static final int DEFAULT_GUIDED_OPENING_TICKS = 12;
    public static final int DEFAULT_GUIDED_INTERVAL_TICKS = 12;
    public static final String SEQUENTIAL_STEP_KEY = "sequentialStep";
    public static final String SEQUENTIAL_CAP_KEY = "sequentialCap";
    public static final String GUIDED_OPENING_KEY = "guidedOpeningTicks";
    public static final String GUIDED_INTERVAL_KEY = "guidedIntervalTicks";

    private static final ChainModifierPlan EMPTY = new ChainModifierPlan(
            List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

    private final List<Integer> piercingSlots;
    private final List<Integer> sequentialSlots;
    private final List<Integer> guidedSlots;
    private final List<PiercingLink> piercingLinks;
    private final List<GroupBinding> groupBindings;
    private final List<Integer> assemblySlots;

    private ChainModifierPlan(List<Integer> piercingSlots, List<Integer> sequentialSlots, List<Integer> guidedSlots,
                              List<PiercingLink> piercingLinks, List<GroupBinding> groupBindings,
                              List<Integer> assemblySlots) {
        this.piercingSlots = List.copyOf(piercingSlots);
        this.sequentialSlots = List.copyOf(sequentialSlots);
        this.guidedSlots = List.copyOf(guidedSlots);
        this.piercingLinks = List.copyOf(piercingLinks);
        this.groupBindings = List.copyOf(groupBindings);
        this.assemblySlots = List.copyOf(assemblySlots);
    }

    /** 空链或没有三种修饰时的空计划。 */
    public static ChainModifierPlan empty() {
        return EMPTY;
    }

    /** 按原始格编译。结果只保留合法绑定，不改原链。 */
    public static ChainModifierPlan compile(List<Technique> techniques) {
        return compile(techniques, List.of());
    }

    /**
     * 按保存时的原始装配格编译。
     * 槽位表与术式等长时，贯穿相邻看这些原始格；旧装配没有这列时仍按压缩顺序。
     */
    public static ChainModifierPlan compile(List<Technique> techniques, List<Integer> assemblySlots) {
        return compile(techniques, assemblySlots, GRID_COLUMNS);
    }

    /** 剑技 12 格一行，术法仍按 8 列。列数只影响贯穿的物理相邻。 */
    public static ChainModifierPlan compile(List<Technique> techniques, List<Integer> assemblySlots, int columns) {
        if (techniques == null || techniques.isEmpty()) {
            return empty();
        }
        int layoutColumns = columns < 1 ? GRID_COLUMNS : columns;
        List<Integer> layout = layoutOf(techniques, assemblySlots);
        List<Integer> piercingSlots = new ArrayList<>();
        List<Integer> sequentialSlots = new ArrayList<>();
        List<Integer> guidedSlots = new ArrayList<>();
        List<Integer> prefixSlots = new ArrayList<>();
        boolean groupBroken = false;
        boolean actionOpened = false;
        boolean hitGateOpened = false;
        boolean staggerOpened = false;
        boolean independentOpened = false;
        int rootSlot = -1;
        for (int slotIndex = 0; slotIndex < techniques.size(); slotIndex++) {
            Technique technique = techniques.get(slotIndex);
            ReleaseDefinition definition = definitionOf(technique);
            ChainRole role = definition == null ? ChainRole.ATTACK : definition.role();
            if (role == ChainRole.TRAJECTORY_PIERCING) {
                piercingSlots.add(slotIndex);
                continue;
            }
            if (role == ChainRole.RULE_SEQUENTIAL_AMPLIFY) {
                sequentialSlots.add(slotIndex);
                if (!groupBroken) {
                    prefixSlots.add(slotIndex);
                }
                continue;
            }
            if (role == ChainRole.RULE_GUIDED_RELEASE) {
                guidedSlots.add(slotIndex);
                if (!groupBroken) {
                    prefixSlots.add(slotIndex);
                }
                continue;
            }
            if (role == ChainRole.RULE_HIT_CONTINUE) {
                hitGateOpened = true;
                groupBroken = true;
                continue;
            }
            if (role == ChainRole.RULE_STAGGER) {
                staggerOpened = true;
                groupBroken = true;
                continue;
            }
            if (role == ChainRole.ACTION) {
                actionOpened = true;
                groupBroken = true;
                continue;
            }
            if (definition != null && definition.multicastSpec() != null) {
                if (rootSlot < 0) {
                    rootSlot = slotIndex;
                }
                continue;
            }
            if (isExecutable(technique, definition)) {
                if (!isStandardAttack(technique, definition)) {
                    independentOpened = true;
                }
                groupBroken = true;
            }
        }
        List<PiercingLink> piercingLinks = bindPiercing(techniques, layout, piercingSlots, layoutColumns);
        piercingLinks = inheritPiercing(techniques, layout, piercingLinks, layoutColumns);
        List<GroupBinding> groupBindings = bindGroups(techniques, prefixSlots, rootSlot, layout,
                actionOpened, hitGateOpened, staggerOpened, independentOpened);
        return new ChainModifierPlan(piercingSlots, sequentialSlots, guidedSlots, piercingLinks, groupBindings, layout);
    }

    public List<Integer> piercingSlots() {
        return piercingSlots;
    }

    public List<Integer> sequentialSlots() {
        return sequentialSlots;
    }

    public List<Integer> guidedSlots() {
        return guidedSlots;
    }

    public List<PiercingLink> piercingLinks() {
        return piercingLinks;
    }

    public List<GroupBinding> groupBindings() {
        return groupBindings;
    }

    /** 按宿主原始格取贯穿绑定。没有时返回空。 */
    public PiercingLink piercingForHost(int hostSlot) {
        int chainSlot = chainSlot(hostSlot);
        for (PiercingLink link : piercingLinks) {
            if (link.hostSlot() == chainSlot) {
                return link;
            }
        }
        return null;
    }

    /** 发布传入的原始装配格换回编译链下标。旧计划没有映射时仍按传入值查。 */
    public int chainSlot(int assemblySlot) {
        if (assemblySlots.isEmpty()) {
            return assemblySlot;
        }
        for (int chainSlot = 0; chainSlot < assemblySlots.size(); chainSlot++) {
            if (assemblySlots.get(chainSlot) == assemblySlot) {
                return chainSlot;
            }
        }
        return -1;
    }

    /** 按多重根格取递势绑定。没有时返回空。 */
    public GroupBinding sequentialForRoot(int rootSlot) {
        for (GroupBinding binding : groupBindings) {
            if (binding.sequential() && binding.rootSlot() == rootSlot) {
                return binding;
            }
        }
        return null;
    }

    /** 按多重根格取引导绑定。没有时返回空。 */
    public GroupBinding guidedForRoot(int rootSlot) {
        for (GroupBinding binding : groupBindings) {
            if (binding.guided() && binding.rootSlot() == rootSlot) {
                return binding;
            }
        }
        return null;
    }

    /** 宿主是否显式声明可接受贯穿。飞锋和凝锋由后续定义声明这个能力。 */
    public static boolean acceptsPiercing(ReleaseDefinition definition) {
        return definition != null && definition.acceptsPiercing();
    }

    /** 移动的攻击命中体，最终仍是固定方向直线，并支持尺寸扫掠、去重和碰墙停止。 */
    public static boolean straightPiercingHost(Technique technique, ReleaseDefinition definition) {
        if (technique == null || definition == null || technique.getBaseDamage() <= 0f || technique.isEnchantment()) {
            return false;
        }
        if (definition.role() != ChainRole.ATTACK || definition.kind() != ReleaseKind.HIT_VOLUME) {
            return false;
        }
        if (!definition.moving() || definition.trajectory() != Trajectory.STRAIGHT || definition.trajectoryMutable()) {
            return false;
        }
        if (definition.usesArcBand() || definition.tag() == ReleaseTag.SUSTAINED) {
            return false;
        }
        if (definition.endBurstDamage() > 0f || definition.burstOnImpact()) {
            return false;
        }
        if (definition.domain() != null || definition.barrier() != null || definition.guard() != null
                || definition.conditionalEffect() != null || definition.selfStatus() != null
                || definition.fieldRadius() > 0f) {
            return false;
        }
        return definition.prefersEarliestContact() || definition.acceptsSizedSweep();
    }

    /** 标准基础伤害攻击：正伤害的攻击命中体，不是条件、领域、屏障或护体。 */
    public static boolean isStandardAttack(Technique technique, ReleaseDefinition definition) {
        if (technique == null || definition == null || technique.getBaseDamage() <= 0f || technique.isEnchantment()) {
            return false;
        }
        if (definition.role() != ChainRole.ATTACK || definition.kind() != ReleaseKind.HIT_VOLUME) {
            return false;
        }
        return definition.conditionalEffect() == null && definition.domain() == null
                && definition.barrier() == null && definition.guard() == null
                && definition.selfStatus() == null;
    }

    /** 两格在装配网格上横向或纵向相邻，不跨行寻找。 */
    public static boolean physicallyAdjacent(int leftSlot, int rightSlot) {
        return physicallyAdjacent(leftSlot, rightSlot, GRID_COLUMNS);
    }

    public static boolean physicallyAdjacent(int leftSlot, int rightSlot, int columns) {
        if (leftSlot < 0 || rightSlot < 0 || leftSlot == rightSlot) {
            return false;
        }
        int width = columns < 1 ? GRID_COLUMNS : columns;
        int leftRow = leftSlot / width;
        int rightRow = rightSlot / width;
        int leftColumn = leftSlot % width;
        int rightColumn = rightSlot % width;
        int rowDistance = Math.abs(leftRow - rightRow);
        int columnDistance = Math.abs(leftColumn - rightColumn);
        return rowDistance + columnDistance == 1;
    }

    /** 剑技按 12 格一行，其余载体保持原来的 8 列。 */
    public static int layoutColumns(Skill skill) {
        return skill != null && skill.getType() == SkillType.SWORD ? SWORD_COLUMNS : GRID_COLUMNS;
    }

    /** 递势加成。序号先截到上限，再乘每级步长。 */
    public static double sequentialBonus(int sequenceIndex) {
        int capped = Math.min(Math.max(0, sequenceIndex), sequentialCap());
        return sequentialStep() * capped;
    }

    /** 缺配置时回 0.7。 */
    public static double sequentialStep() {
        return SpecialBalance.number(SEQUENTIAL_ID, SEQUENTIAL_STEP_KEY, DEFAULT_SEQUENTIAL_STEP);
    }

    /** 缺配置时最多加 4 级。 */
    public static int sequentialCap() {
        return Math.max(0, SpecialBalance.integer(SEQUENTIAL_ID, SEQUENTIAL_CAP_KEY, DEFAULT_SEQUENTIAL_CAP));
    }

    /** 缺配置时首发第 12 tick 提交。 */
    public static int guidedOpeningTicks() {
        return Math.max(0, SpecialBalance.integer(GUIDED_ID, GUIDED_OPENING_KEY, DEFAULT_GUIDED_OPENING_TICKS));
    }

    /** 缺配置时每次实际提交后再隔 12 tick。 */
    public static int guidedIntervalTicks() {
        return Math.max(0, SpecialBalance.integer(GUIDED_ID, GUIDED_INTERVAL_KEY, DEFAULT_GUIDED_INTERVAL_TICKS));
    }

    private static List<Integer> layoutOf(List<Technique> techniques, List<Integer> assemblySlots) {
        if (assemblySlots == null || assemblySlots.size() != techniques.size()) {
            List<Integer> packed = new ArrayList<>();
            for (int slotIndex = 0; slotIndex < techniques.size(); slotIndex++) {
                packed.add(slotIndex);
            }
            return packed;
        }
        List<Integer> layout = new ArrayList<>();
        for (int slotIndex = 0; slotIndex < assemblySlots.size(); slotIndex++) {
            Integer sourceSlot = assemblySlots.get(slotIndex);
            layout.add(sourceSlot == null || sourceSlot < 0 ? slotIndex : sourceSlot);
        }
        return layout;
    }

    private static List<PiercingLink> bindPiercing(List<Technique> techniques, List<Integer> layout,
                                                    List<Integer> piercingSlots, int columns) {
        Map<Integer, List<Integer>> links = new LinkedHashMap<>();
        for (int modifierSlot : piercingSlots) {
            int hostSlot = adjacentHost(techniques, layout, modifierSlot, columns);
            if (hostSlot < 0) {
                continue;
            }
            links.computeIfAbsent(hostSlot, ignored -> new ArrayList<>()).add(modifierSlot);
        }
        List<PiercingLink> compiled = new ArrayList<>();
        for (Map.Entry<Integer, List<Integer>> entry : links.entrySet()) {
            compiled.add(new PiercingLink(entry.getKey(), entry.getValue()));
        }
        return compiled;
    }

    /**
     * 组前贯穿按展开继承给每个已接受宿主；局部贯穿仍要链上紧邻且装配格相邻。
     * 同一个贯穿格只保留一份，不按宿主重复计费。
     */
    private static List<PiercingLink> inheritPiercing(List<Technique> techniques, List<Integer> layout,
                                                       List<PiercingLink> adjacent, int columns) {
        Map<Integer, List<Integer>> links = new LinkedHashMap<>();
        for (PiercingLink link : adjacent) {
            links.put(link.hostSlot(), new ArrayList<>(link.modifierSlots()));
        }
        for (int slotIndex = 0; slotIndex < techniques.size(); slotIndex++) {
            ReleaseDefinition definition = definitionOf(techniques.get(slotIndex));
            if (definition == null || definition.multicastSpec() == null) {
                continue;
            }
            MulticastExpansion expansion = MulticastParser.parse(techniques, slotIndex);
            if (expansion == null || !expansion.applicable() || !expansion.releases()) {
                continue;
            }
            for (MulticastMember member : expansion.orderedMembers()) {
                if (member == null || member.independentEnchant()) {
                    continue;
                }
                List<Integer> accepted = new ArrayList<>();
                collectEffectivePiercing(techniques, layout, expansion.startIndex(), member, columns, accepted);
                if (accepted.isEmpty()) {
                    continue;
                }
                List<Integer> existing = links.computeIfAbsent(member.hostIndex(), ignored -> new ArrayList<>());
                for (int modifierSlot : accepted) {
                    if (!existing.contains(modifierSlot)) {
                        existing.add(modifierSlot);
                    }
                }
            }
        }
        List<PiercingLink> compiled = new ArrayList<>();
        for (Map.Entry<Integer, List<Integer>> entry : links.entrySet()) {
            compiled.add(new PiercingLink(entry.getKey(), entry.getValue()));
        }
        return compiled;
    }

    private static void collectEffectivePiercing(List<Technique> techniques, List<Integer> layout, int rootSlot,
                                                  MulticastMember member, int columns, List<Integer> accepted) {
        collectEffectivePiercing(techniques, layout, rootSlot, member.hostIndex(),
                member.inheritedModifierIndexes(), columns, accepted);
        collectEffectivePiercing(techniques, layout, rootSlot, member.hostIndex(),
                member.localModifierIndexes(), columns, accepted);
    }

    private static void collectEffectivePiercing(List<Technique> techniques, List<Integer> layout, int rootSlot,
                                                  int hostSlot, List<Integer> modifierSlots, int columns,
                                                  List<Integer> accepted) {
        for (int modifierSlot : modifierSlots) {
            if (modifierSlot < 0 || modifierSlot >= techniques.size() || accepted.contains(modifierSlot)) {
                continue;
            }
            ReleaseDefinition definition = definitionOf(techniques.get(modifierSlot));
            if (definition == null || definition.role() != ChainRole.TRAJECTORY_PIERCING) {
                continue;
            }
            boolean prefix = modifierSlot < rootSlot;
            boolean local = hostSlot == modifierSlot + 1
                    && physicallyAdjacent(layout.get(modifierSlot), layout.get(hostSlot), columns);
            if (prefix || local) {
                accepted.add(modifierSlot);
            }
        }
    }

    private static int adjacentHost(List<Technique> techniques, List<Integer> layout, int modifierSlot, int columns) {
        int nextSlot = modifierSlot + 1;
        if (nextSlot < techniques.size()
                && physicallyAdjacent(layout.get(modifierSlot), layout.get(nextSlot), columns)) {
            Technique candidate = techniques.get(nextSlot);
            ReleaseDefinition definition = definitionOf(candidate);
            if (straightPiercingHost(candidate, definition) && acceptsPiercing(definition)
                    && definition.acceptsSizedSweep()) {
                return nextSlot;
            }
        }
        return -1;
    }

    private static List<GroupBinding> bindGroups(List<Technique> techniques, List<Integer> prefixSlots, int rootSlot,
                                                 List<Integer> layout,
                                                 boolean actionOpened, boolean hitGateOpened, boolean staggerOpened,
                                                 boolean independentOpened) {
        if (prefixSlots.isEmpty() || rootSlot < 0) {
            return List.of();
        }
        boolean guidedRequested = false;
        boolean sequentialRequested = false;
        for (int slotIndex : prefixSlots) {
            ReleaseDefinition definition = definitionOf(techniques.get(slotIndex));
            ChainRole role = definition == null ? null : definition.role();
            if (role == ChainRole.RULE_GUIDED_RELEASE) {
                guidedRequested = true;
            } else if (role == ChainRole.RULE_SEQUENTIAL_AMPLIFY) {
                sequentialRequested = true;
            }
        }
        if (!guidedRequested && !sequentialRequested) {
            return List.of();
        }
        MulticastExpansion expansion = MulticastParser.parse(techniques, rootSlot);
        if (expansion == null || !expansion.applicable() || !expansion.releases()) {
            return List.of();
        }
        List<Integer> inheritedPiercing = inheritedPiercing(techniques, expansion);
        if (!inheritedPiercing.isEmpty()) {
            prefixSlots = withoutSlots(prefixSlots, inheritedPiercing);
        }
        boolean standardAttack = false;
        boolean guidedBlocked = actionOpened || hitGateOpened || staggerOpened || independentOpened;
        List<Integer> memberSlots = new ArrayList<>();
        List<Integer> guidedSlots = new ArrayList<>();
        for (MulticastMember member : expansion.orderedMembers()) {
            int hostSlot = member.hostIndex();
            if (hostSlot < 0 || hostSlot >= techniques.size()) {
                continue;
            }
            Technique host = techniques.get(hostSlot);
            ReleaseDefinition definition = definitionOf(host);
            if (isStandardAttack(host, definition)) {
                standardAttack = true;
                memberSlots.add(hostSlot);
            }
            if (!guidedBlocked && guidedMember(member, host, definition)) {
                guidedSlots.add(hostSlot);
            } else if (guidedRequested) {
                guidedBlocked = true;
                guidedSlots.clear();
            }
        }
        if (!standardAttack) {
            sequentialRequested = false;
        }
        if (guidedBlocked || guidedSlots.isEmpty()) {
            guidedRequested = false;
        }
        if (!guidedRequested && !sequentialRequested) {
            return List.of();
        }
        List<GroupBinding> bindings = new ArrayList<>();
        if (sequentialRequested) {
            bindings.add(new GroupBinding(rootSlot, prefixSlots, memberSlots, true, false));
        }
        if (guidedRequested) {
            bindings.add(new GroupBinding(rootSlot, prefixSlots, guidedSlots, false, true));
        }
        return bindings;
    }

    /** 真正进入成员继承表的贯穿。只出现在展开里、没有宿主接住时不算。 */
    private static List<Integer> inheritedPiercing(List<Technique> techniques, MulticastExpansion expansion) {
        List<Integer> inherited = new ArrayList<>();
        for (MulticastMember member : expansion.orderedMembers()) {
            if (member == null || member.independentEnchant()) {
                continue;
            }
            collectPiercing(techniques, member.inheritedModifierIndexes(), inherited);
            collectPiercing(techniques, member.localModifierIndexes(), inherited);
        }
        return inherited;
    }

    private static void collectPiercing(List<Technique> techniques, List<Integer> modifierSlots,
                                         List<Integer> inherited) {
        for (int modifierSlot : modifierSlots) {
            if (modifierSlot < 0 || modifierSlot >= techniques.size() || inherited.contains(modifierSlot)) {
                continue;
            }
            ReleaseDefinition definition = definitionOf(techniques.get(modifierSlot));
            if (definition != null && definition.role() == ChainRole.TRAJECTORY_PIERCING) {
                inherited.add(modifierSlot);
            }
        }
    }

    private static List<Integer> withoutSlots(List<Integer> prefixSlots, List<Integer> removedSlots) {
        List<Integer> kept = new ArrayList<>();
        for (int slotIndex : prefixSlots) {
            if (!removedSlots.contains(slotIndex)) {
                kept.add(slotIndex);
            }
        }
        return kept;
    }

    /** 本次按键能一起提交的标准攻击。独立附魔、动作、命中门和错时不进引导。 */
    private static boolean guidedMember(MulticastMember member, Technique host, ReleaseDefinition definition) {
        if (member == null || member.independentEnchant() || !isStandardAttack(host, definition)) {
            return false;
        }
        return true;
    }

    private static boolean isExecutable(Technique technique, ReleaseDefinition definition) {
        if (technique == null || definition == null || technique.isEnchantment()) {
            return false;
        }
        if (definition.multicastSpec() != null || definition.replication() != null) {
            return false;
        }
        ChainRole role = definition.role();
        return role == ChainRole.ATTACK || role == ChainRole.ACTION
                || role == ChainRole.EVENT_RESPONSE || role == ChainRole.TRAJECTORY_MANIPULATION;
    }

    private static ReleaseDefinition definitionOf(Technique technique) {
        if (technique == null) {
            return null;
        }
        return ReleaseRegistry.get(technique.getId());
    }

    /** 一条贯穿只绑定一个物理相邻宿主。同一宿主的多条修饰仍共用 3 个目标名额。 */
    public static final class PiercingLink {
        private final int hostSlot;
        private final List<Integer> modifierSlots;

        private PiercingLink(int hostSlot, List<Integer> modifierSlots) {
            this.hostSlot = hostSlot;
            this.modifierSlots = List.copyOf(modifierSlots);
        }

        public int hostSlot() {
            return hostSlot;
        }

        public List<Integer> modifierSlots() {
            return modifierSlots;
        }
    }

    /** 一个独立多重展开根上的递势或引导。两者可以绑同一个根。 */
    public static final class GroupBinding {
        private final int rootSlot;
        private final List<Integer> prefixSlots;
        private final List<Integer> memberSlots;
        private final boolean sequential;
        private final boolean guided;

        private GroupBinding(int rootSlot, List<Integer> prefixSlots, List<Integer> memberSlots,
                             boolean sequential, boolean guided) {
            this.rootSlot = rootSlot;
            this.prefixSlots = List.copyOf(prefixSlots);
            this.memberSlots = List.copyOf(memberSlots);
            this.sequential = sequential;
            this.guided = guided;
        }

        public int rootSlot() {
            return rootSlot;
        }

        public List<Integer> prefixSlots() {
            return prefixSlots;
        }

        public List<Integer> memberSlots() {
            return memberSlots;
        }

        public boolean sequential() {
            return sequential;
        }

        public boolean guided() {
            return guided;
        }

        public boolean containsMember(int hostSlot) {
            return memberSlots.contains(hostSlot);
        }
    }
}
