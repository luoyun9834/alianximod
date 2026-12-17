package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.balance.BalanceService;
import com.bslx.XueXiMod.shu.balance.BalanceSide;
import com.bslx.XueXiMod.shu.technique.release.IndependentCooldown;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastExpansion;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastMember;
import com.bslx.XueXiMod.skill.Skill;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 独立冷却的纯计算和结构投影。选步、计时和显示共用这一份，不编译整条施法计划。
 */
public final class IndependentCooldownRules {
    private IndependentCooldownRules() {
    }

    /** 把已生效基础冷却、实际寿命和合计减免收成一次长冷却。全局倍率由基础值只消费一次。 */
    public static int openingTicks(int effectiveBaseTicks, int actualLifeTicks, double reduction,
                                   int lifetimeBufferTicks) {
        int lifeFloor = Math.max(0, actualLifeTicks) + Math.max(0, lifetimeBufferTicks);
        long scaled = Math.round(Math.max(0, effectiveBaseTicks) * (1.0d - clampReduction(reduction)));
        if (scaled > Integer.MAX_VALUE) {
            scaled = Integer.MAX_VALUE;
        }
        return (int) Math.max(lifeFloor, scaled);
    }

    /** 只吃法器减免的短间隔。未声明独立冷却的术式返回 0，保持普通冷却路径。 */
    public static int carrierGap(Technique host, double reduction) {
        IndependentCooldown capability = capability(host);
        if (capability == null) {
            return 0;
        }
        int minimumGap = Math.max(0, readGap(capability, true));
        long scaled = Math.round(Math.max(0, readGap(capability, false)) * (1.0d - clampReduction(reduction)));
        if (scaled > Integer.MAX_VALUE) {
            scaled = Integer.MAX_VALUE;
        }
        return (int) Math.max(minimumGap, scaled);
    }

    /** 已声明独立冷却时返回稳定术式编号，否则返回 null。 */
    public static String techniqueId(Technique technique) {
        IndependentCooldown capability = capability(technique);
        return capability == null ? null : technique.getId();
    }

    /** 按稳定术式编号读取短间隔。未登记或未声明时返回 0。 */
    public static int carrierGap(String techniqueId, double reduction) {
        com.bslx.XueXiMod.shu.Technique registered = com.bslx.XueXiMod.shu.TechniqueManager.getById(techniqueId);
        if (registered != null) {
            return carrierGap(registered, reduction);
        }
        if (!"fire_nether_gloom".equals(techniqueId)) {
            return 0;
        }
        long scaled = Math.round(IndependentCooldown.CARRIER_GAP_TICKS * (1.0d - clampReduction(reduction)));
        return (int) Math.max(IndependentCooldown.MINIMUM_GAP_TICKS, scaled);
    }

    /**
     * 把绑定投影切成有效步骤。结构编译失败时不猜步骤。
     * 多重按实际成员找宿主，被消费但没有成员的格子不单独成为宿主。
     */
    public static List<ProjectedStep> project(Skill rawSkill) {
        if (rawSkill == null || rawSkill.getTechniques() == null || rawSkill.getTechniques().isEmpty()) {
            return List.of();
        }
        com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout layout = compile(rawSkill);
        if (layout == null || layout.failed() || layout.projectedSkill() == null) {
            return List.of();
        }
        Skill projected = layout.projectedSkill();
        List<List<Integer>> listed = ChainSteps.list(projected);
        List<ProjectedStep> steps = new ArrayList<>(listed.size());
        for (List<Integer> projectedIndexes : listed) {
            steps.add(projectStep(rawSkill, projected, layout, projectedIndexes));
        }
        return List.copyOf(steps);
    }

    /** 原装配格到实际独立宿主的稳定映射。同一格重复时保留先出现的宿主。 */
    public static Map<Integer, String> independentSlots(Skill rawSkill) {
        Map<Integer, String> slots = new LinkedHashMap<>();
        for (ProjectedStep step : project(rawSkill)) {
            for (HostRef host : step.hosts()) {
                slots.putIfAbsent(host.assemblySlot(), host.techniqueId());
            }
        }
        return Map.copyOf(slots);
    }

    /** 已生效基础冷却。配置未封存时退回术式代码默认，避免给显示造一份存档。 */
    public static int effectiveBaseTicks(Technique technique) {
        if (technique == null) {
            return 0;
        }
        try {
            return BalanceService.cooldownTicks(BalanceSide.SERVER, technique.getId(), technique.getBaseCooldown());
        } catch (RuntimeException unsealed) {
            return Math.max(0, technique.getBaseCooldown());
        }
    }

    /** 法器只取自己的减免；剑和混合链不吃法器减免。 */
    public static double carrierReduction(net.minecraft.world.item.ItemStack carrier) {
        if (!StaffItem.holds(carrier)) {
            return 0.0d;
        }
        return clampReduction(((StaffItem) carrier.getItem()).data().cooldownReduction());
    }

    /** 合计减免只封顶 50%，非法数值按 0。 */
    public static double clampReduction(double reduction) {
        if (!Double.isFinite(reduction) || reduction <= 0.0d) {
            return 0.0d;
        }
        return Math.min(0.50d, reduction);
    }

    private static ProjectedStep projectStep(Skill rawSkill, Skill projected,
                                             com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout layout,
                                             List<Integer> projectedIndexes) {
        List<Integer> originalIndexes = new ArrayList<>();
        for (int projectedIndex : projectedIndexes) {
            int originalIndex = layout.originalIndex(projectedIndex);
            originalIndexes.add(originalIndex >= 0 ? originalIndex : projectedIndex);
        }
        int anchor = projectedIndexes.isEmpty() ? -1 : projectedIndexes.get(0);
        for (int projectedIndex : projectedIndexes) {
            if (projectedIndex < anchor) {
                anchor = projectedIndex;
            }
        }
        MulticastExpansion expansion = anchor < 0 ? null : ChainSteps.expansionFrom(projected.getTechniques(), anchor);
        List<HostRef> hosts = new ArrayList<>();
        if (expansion != null && expansion.applicable()) {
            if (expansion.releases()) {
                for (MulticastMember member : expansion.orderedMembers()) {
                    addHost(hosts, rawSkill, layout, member.hostIndex());
                }
            }
        } else {
            for (int projectedIndex : projectedIndexes) {
                addHost(hosts, rawSkill, layout, projectedIndex);
            }
        }
        return new ProjectedStep(List.copyOf(originalIndexes), List.copyOf(hosts));
    }

    private static com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout compile(Skill rawSkill) {
        try {
            return com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout.compile(rawSkill);
        } catch (RuntimeException compilerUnavailable) {
            return directLayout(rawSkill);
        }
    }

    /** 编译器尚未安装时保持原链。真正的结构错误仍由已安装编译器返回失败，不在这里猜测。 */
    private static com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout directLayout(Skill rawSkill) {
        int techniqueCount = rawSkill.getTechniques().size();
        int[] originalIndexes = new int[techniqueCount];
        for (int techniqueIndex = 0; techniqueIndex < techniqueCount; techniqueIndex++) {
            originalIndexes[techniqueIndex] = techniqueIndex;
        }
        return com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout.ready(rawSkill, originalIndexes, Map.of());
    }

    private static void addHost(List<HostRef> hosts, Skill rawSkill,
                                com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout layout,
                                int projectedIndex) {
        if (projectedIndex < 0) {
            return;
        }
        Skill projected = layout.projectedSkill();
        if (projected == null || projectedIndex >= projected.getTechniques().size()) {
            return;
        }
        Technique technique = projected.getTechniques().get(projectedIndex);
        String techniqueId = techniqueId(technique);
        if (techniqueId == null) {
            return;
        }
        int originalIndex = layout.originalIndex(projectedIndex);
        if (originalIndex < 0) {
            originalIndex = projectedIndex;
        }
        int assemblySlot = rawSkill.assemblySlot(originalIndex);
        if (assemblySlot < 0) {
            assemblySlot = originalIndex;
        }
        hosts.add(new HostRef(techniqueId, assemblySlot, originalIndex));
    }

    static IndependentCooldown capability(Technique technique) {
        if (technique == null || technique.getId() == null) {
            return null;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        IndependentCooldown declared = definition == null ? null : definition.independentCooldown();
        if (declared == null && "fire_nether_gloom".equals(technique.getId())) {
            return IndependentCooldown.gloom();
        }
        return declared;
    }

    private static int readGap(IndependentCooldown capability, boolean minimum) {
        try {
            return minimum ? capability.minimumGapTicks() : capability.carrierGapTicks();
        } catch (RuntimeException unavailable) {
            return minimum ? IndependentCooldown.MINIMUM_GAP_TICKS : IndependentCooldown.CARRIER_GAP_TICKS;
        }
    }

    /** 一个有效步骤里真正会发布的独立宿主。 */
    public record ProjectedStep(List<Integer> originalIndexes, List<HostRef> hosts) {
        public ProjectedStep {
            originalIndexes = originalIndexes == null ? List.of() : List.copyOf(originalIndexes);
            hosts = hosts == null ? List.of() : List.copyOf(hosts);
        }
    }

    /** 原装配格上的一个独立宿主。 */
    public record HostRef(String techniqueId, int assemblySlot, int originalIndex) {
    }
}
