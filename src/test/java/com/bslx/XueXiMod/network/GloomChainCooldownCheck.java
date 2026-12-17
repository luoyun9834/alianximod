package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.ModTechniques;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.IndependentCooldown;
import com.bslx.XueXiMod.shu.technique.release.chain.ChainModifierPlan;
import com.bslx.XueXiMod.shu.technique.release.chain.GuidedReleasePlan;
import net.minecraft.world.phys.Vec3;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;

import net.minecraft.nbt.CompoundTag;

import java.util.List;
import java.util.UUID;

/**
 * 幽冥短间隔、长冷却和跳步的生产规则。
 * 不启动游戏，也不推进真实玩家游标。
 */
public final class GloomChainCooldownCheck {
    private static int assertionCount;

    private GloomChainCooldownCheck() {
    }

    public static void main(String[] arguments) {
        ModTechniques.registerAll();
        quotedIntervals();
        gloomReplacesHostCooldown();
        skipLandsOnNextAndAdvancesPastIt();
        skipTwoBlockedSteps();
        holdStopsAtFreshPress();
        allCoolingStaysPut();
        reverseFireChainKeepsRotating();
        originalCursorRejectsStaleCommit();
        assemblySlotStaysWithHost();
        placementCallbackCommitsOnce();
        dualGloomReservesOneOpening();
        separateGloomStepsStaySeparate();
        guidedCloseWaitsForScheduledShare();
        System.out.println("断言 " + assertionCount);
        System.out.println("幽冥冷却与跳步检查通过");
    }

    private static void quotedIntervals() {
        check(CastCooldown.carrierGap(ModTechniques.FIRE_NETHER_GLOOM, 0.0d) == 10, "零减免短间隔是 10");
        check(CastCooldown.carrierGap(ModTechniques.FIRE_NETHER_GLOOM, 0.10d) == 9, "一成减免短间隔是 9");
        check(CastCooldown.carrierGap(ModTechniques.FIRE_NETHER_GLOOM, 0.50d) == 5, "五成减免短间隔是 5");
        check(CastCooldown.carrierGap(ModTechniques.FIRE_NETHER_GLOOM, 0.90d) == 5, "超过五成不再继续缩短");
        check(IndependentCooldownRules.openingTicks(400, 200, 0.50d, 20) == 220, "五成长冷却取寿命加缓冲");
        check(IndependentCooldownRules.openingTicks(400, 100, 0.10d, 20) == 360, "一成长冷却取缩减后的基础");
        check(IndependentCooldownRules.openingTicks(400, 50, 0.0d, 20) == 400, "零减免长冷却保持 400");
        check(CastCooldown.carrierGap(ModTechniques.SWORD_THRUST, 0.50d) == 0, "普通招不改成短间隔");
    }

    private static void gloomReplacesHostCooldown() {
        Skill gloom = chain("幽冥", List.of(3), ModTechniques.FIRE_NETHER_GLOOM);
        check(ChainSteps.cooldown(gloom, List.of(0), 0.0d) == 10, "幽冥载体冷却不是 400");
        check(ChainSteps.cooldown(gloom, List.of(0), 0.10d) == 9, "幽冥一成只缩一次");
        check(ChainSteps.cooldown(gloom, List.of(0), 0.50d) == 5, "幽冥五成不再把 5 缩成 3");
        int thrust = ChainSteps.cooldown(chain("突刺", List.of(0), ModTechniques.SWORD_THRUST), List.of(0), 0.0d);
        check(thrust != 10 && thrust != 400, "下一招仍走自己的冷却");
    }

    private static void skipLandsOnNextAndAdvancesPastIt() {
        boolean[] cooling = {true, false, false};
        boolean[] freshPress = {false, false, false};
        int landed = CastStepGate.land(0, 3, cooling, freshPress, false);
        check(landed == 1, "首格冷却后落到第二格");
        ChainCursorBoard board = new ChainCursorBoard();
        String signature = "sword\nthree";
        check(board.commit("slot", signature, 0, landed, 3), "用原游标提交选中的第二格");
        check(board.current("slot", signature, 3) == 2, "成功后游标到第三格");
        check(!board.commit("slot", signature, 0, landed, 3), "原游标已经变了不能再按旧位置提交");
    }

    private static void skipTwoBlockedSteps() {
        boolean[] cooling = {true, true, false, false};
        int landed = CastStepGate.land(0, 4, cooling, new boolean[4], false);
        check(landed == 2, "连续两格冷却后落到第三格");
        ChainCursorBoard board = new ChainCursorBoard();
        check(board.commit("slot", "sword\nfour", 0, landed, 4), "跨过两格后的提交");
        check(board.current("slot", "sword\nfour", 4) == 3, "下一步是第四格");
    }

    private static void holdStopsAtFreshPress() {
        boolean[] cooling = {true, false, false};
        boolean[] freshPress = {false, true, false};
        check(CastStepGate.land(0, 3, cooling, freshPress, true) == CastStepGate.WAIT_PRESS,
                "按住不能越过升温或引导");
        check(CastStepGate.land(0, 3, cooling, freshPress, false) == 1,
                "新按可以落到升温，不吞这一格");
        Skill chain = chain("升温", List.of(0, 1), ModTechniques.FIRE_NETHER_GLOOM, ModTechniques.FIRE_HEAT_UP);
        check(CastStepGate.stepNeedsFreshPress(chain, List.of(1)), "升温这一步要求重新按下");
        check(!CastStepGate.stepNeedsFreshPress(chain, List.of(0)), "幽冥本身不要求重新按下");
    }

    private static void allCoolingStaysPut() {
        boolean[] cooling = {true};
        check(CastStepGate.land(0, 1, cooling, new boolean[] {false}, false) == CastStepGate.COOLING,
                "单格全冷却不选步");
        ChainCursorBoard board = new ChainCursorBoard();
        check(board.current("slot", "sword\nonly", 1) == 0, "全冷却不推进游标");
        check(CastStepGate.land(1, 3, new boolean[] {false, true, true}, new boolean[3], false) == 0,
                "后面都冷却时绕回仍然可用的第一格");
    }

    private static void reverseFireChainKeepsRotating() {
        Skill forward = chain("正向火", List.of(0, 1), ModTechniques.FIRE_NETHER_GLOOM, ModTechniques.SWORD_THRUST);
        Skill reverse = chain("反向火", List.of(0, 1), ModTechniques.SWORD_THRUST, ModTechniques.FIRE_NETHER_GLOOM);
        String forwardSignature = ChainSteps.assemblySignature(forward, "sword");
        String reverseSignature = ChainSteps.assemblySignature(reverse, "sword");
        check(!forwardSignature.equals(reverseSignature), "火链正反排不是同一进度");
        ChainCursorBoard board = new ChainCursorBoard();
        List<List<Integer>> forwardSteps = ChainSteps.list(forward);
        int first = CastStepGate.land(0, forwardSteps.size(), new boolean[forwardSteps.size()], new boolean[forwardSteps.size()], false);
        check(first == 0 && forward.getTechniques().get(forwardSteps.get(first).get(0)) == ModTechniques.FIRE_NETHER_GLOOM,
                "正向第一发仍是幽冥");
        check(board.commit("sword", forwardSignature, 0, first, forwardSteps.size()), "正向提交后继续转");
        int second = CastStepGate.land(board.current("sword", forwardSignature, forwardSteps.size()),
                forwardSteps.size(), new boolean[forwardSteps.size()], new boolean[forwardSteps.size()], false);
        check(second == 1, "第二拍转到突刺，不重复幽冥");
        check(board.commit("sword", forwardSignature, 1, second, forwardSteps.size()), "第二拍提交后回到幽冥");
        check(board.current("sword", forwardSignature, forwardSteps.size()) == 0, "两格链持续回转");
        check(board.current("sword", reverseSignature, forwardSteps.size()) == 0, "反向链没有被正向游标污染");
    }

    private static void originalCursorRejectsStaleCommit() {
        ChainCursorBoard board = new ChainCursorBoard();
        String signature = "staff\nstable";
        check(board.commit("staff", signature, 0, 1, 4), "从原游标 0 提交选中的第二格");
        check(board.current("staff", signature, 4) == 2, "提交结果是选中步的下一格");
        check(!board.commit("staff", signature, 1, 1, 4), "不能把跳步前的游标当成现在的原游标");
        check(board.current("other", signature, 4) == 0, "另一把法器不受影响");
    }

    private static void assemblySlotStaysWithHost() {
        Skill skill = chain("槽位", List.of(3), ModTechniques.FIRE_NETHER_GLOOM);
        List<IndependentCooldownRules.ProjectedStep> steps = IndependentCooldownRules.project(skill);
        check(steps.size() == 1 && steps.get(0).hosts().size() == 1, "幽冥单独成一步");
        check(steps.get(0).hosts().get(0).assemblySlot() == 3, "冷却记在原装配格");
        check("fire_nether_gloom".equals(steps.get(0).hosts().get(0).techniqueId()), "宿主是幽冥");
    }

    private static void placementCallbackCommitsOnce() {
        DomainOpening opening = new DomainOpening(null, List.of(), UUID.randomUUID(), null);
        opening.expectDelayedPlacement();
        opening.finishSynchronously();
        check(!opening.settled(), "延迟开域还没落地时不能收口");
        opening.notePlaced(220);
        check(opening.settled(), "第一次真实寿命回调收口");
        opening.notePlaced(400);
        opening.abandonDelayed();
        check(opening.settled(), "重复回调和取消都不再打开");
        DomainOpening cancelled = new DomainOpening(null, List.of(), UUID.randomUUID(), null);
        cancelled.expectDelayedPlacement();
        cancelled.abandonDelayed();
        check(cancelled.settled(), "取消的延迟开域收口且不再等待");
        cancelled.notePlaced(220);
        check(cancelled.settled(), "取消后的迟到回调不能重新打开");
    }

    private static Skill chain(String name, List<Integer> assemblySlots, Technique... techniques) {
        java.util.ArrayList<Technique> listed = new java.util.ArrayList<>();
        java.util.ArrayList<ShuAttribute> embryos = new java.util.ArrayList<>();
        for (Technique technique : techniques) {
            listed.add(technique);
            embryos.add(technique.getAttribute());
        }
        return new Skill(name, SkillType.MAGIC, listed, embryos, assemblySlots, false);
    }

    private static void dualGloomReservesOneOpening() {
        Skill dual = chain("双重幽冥", List.of(0, 1, 2), ModTechniques.RULE_DUAL_RELEASE,
                ModTechniques.FIRE_NETHER_GLOOM, ModTechniques.FIRE_NETHER_GLOOM);
        List<IndependentCooldownRules.ProjectedStep> steps = IndependentCooldownRules.project(dual);
        check(steps.size() == 1, "双重幽冥仍是同一步，实际 " + steps.size());
        var expansion = ChainSteps.expansionFrom(dual.getTechniques(), 0);
        check(expansion != null && !expansion.releases() && expansion.chargedIndexes().isEmpty(),
                "当前多重解析跳过领域附魔，空展开不计费");
        check(steps.get(0).hosts().isEmpty(), "读过的格子不能冒充实际宿主");
        // 当前解析器不产生双幽冥，直接给预留入口传入两个不同原格的同名宿主。
        List<IndependentCooldownRules.HostRef> hosts = List.of(
                new IndependentCooldownRules.HostRef("fire_nether_gloom", 1, 1),
                new IndependentCooldownRules.HostRef("fire_nether_gloom", 2, 2));
        check("fire_nether_gloom".equals(hosts.get(0).techniqueId())
                && hosts.get(0).techniqueId().equals(hosts.get(1).techniqueId()), "两格都是幽冥");
        check(hosts.get(0).originalIndex() != hosts.get(1).originalIndex(), "两格没有被并成同一原始格");
        IndependentCooldownStore.CooldownOwner owner = owner();
        int[] commits = {0};
        UUID existing = UUID.randomUUID();
        check(IndependentCooldownStore.reserve(owner, "fire_nether_gloom", existing, 0L), "外部预留先占上");
        DomainCooldownClaim blocked = DomainCooldownClaim.reserve(hosts, 0.0d, port(owner, commits));
        check(blocked.denied(), "已被占住时这一次拒绝");
        blocked.release();
        check(commits[0] == 0, "拒绝没有提交长冷却");
        check(IndependentCooldownStore.reserved(owner, "fire_nether_gloom"), "拒绝不能清掉已有预留");
        IndependentCooldownStore.release(owner, existing);
        check(!IndependentCooldownStore.reserved(owner, "fire_nether_gloom"), "只放开那个外部标识");
        DomainCooldownClaim claim = DomainCooldownClaim.reserve(hosts, 0.50d, port(owner, commits));
        check(!claim.denied(), "同一候选的两个同名宿主不会相互拒绝");
        check(IndependentCooldownStore.reserved(owner, "fire_nether_gloom"), "同一术式只占一个标识");
        DomainOpening opening = new DomainOpening(null, List.of(0, 1, 2), UUID.randomUUID(), claim);
        opening.expectDelayedPlacement();
        opening.expectDelayedPlacement();
        opening.finishSynchronously();
        opening.abandonDelayed();
        check(!opening.settled() && IndependentCooldownStore.reserved(owner, "fire_nether_gloom"),
                "首份失败仍等待第二份真实开域");
        opening.notePlaced(200);
        check(commits[0] == 1, "同一波只提交一次长冷却");
        int expected = IndependentCooldownRules.openingTicks(
                IndependentCooldownRules.effectiveBaseTicks(ModTechniques.FIRE_NETHER_GLOOM), 200, 0.50d,
                IndependentCooldown.gloom().lifetimeBufferTicks());
        check(IndependentCooldownStore.remaining(owner, "fire_nether_gloom", 0L) == expected,
                "一次开域没有被第二次提交延长，期望 " + expected);
        opening.notePlaced(400);
        claim.placed(400);
        check(commits[0] == 1, "重复寿命回调不再提交");
        check(!IndependentCooldownStore.reserve(owner, "fire_nether_gloom", UUID.randomUUID(), 0L),
                "提交后的长冷却继续挡住下一发");
        IndependentCooldownStore.clearOwner(owner);
    }

    private static void separateGloomStepsStaySeparate() {
        Skill split = chain("分开幽冥", List.of(4, 5, 6), ModTechniques.FIRE_NETHER_GLOOM,
                ModTechniques.SWORD_THRUST, ModTechniques.FIRE_NETHER_GLOOM);
        List<IndependentCooldownRules.ProjectedStep> steps = IndependentCooldownRules.project(split);
        java.util.ArrayList<IndependentCooldownRules.HostRef> gloomSteps = new java.util.ArrayList<>();
        for (IndependentCooldownRules.ProjectedStep step : steps) {
            if (step.hosts().isEmpty() || !"fire_nether_gloom".equals(step.hosts().get(0).techniqueId())) {
                continue;
            }
            check(step.hosts().size() == 1, "独立步骤里的幽冥没有被并成多个宿主");
            gloomSteps.add(step.hosts().get(0));
        }
        check(gloomSteps.size() == 2, "幽冥和幽冥中间隔着突刺时仍是两步，实际 " + gloomSteps.size());
        check(gloomSteps.get(0).originalIndex() != gloomSteps.get(1).originalIndex(), "两步保留各自原始格");
        IndependentCooldownStore.CooldownOwner owner = owner();
        int[] commits = {0};
        DomainCooldownClaim first = DomainCooldownClaim.reserve(List.of(gloomSteps.get(0)), 0.0d, port(owner, commits));
        DomainCooldownClaim second = DomainCooldownClaim.reserve(List.of(gloomSteps.get(1)), 0.0d, port(owner, commits));
        check(!first.denied(), "第一步可以预留");
        check(second.denied(), "另一步不能并进同一次预留");
        second.release();
        check(IndependentCooldownStore.reserved(owner, "fire_nether_gloom"), "第二步拒绝后第一步预留还在");
        first.release();
        check(!IndependentCooldownStore.reserved(owner, "fire_nether_gloom"), "取消第一步才放开这一次预留");
        check(commits[0] == 0, "两步都没开成就不能提交");
        IndependentCooldownStore.clearOwner(owner);
    }

    private static void guidedCloseWaitsForScheduledShare() {
        Skill guided = chain("引导两式", List.of(0, 1, 2, 3), ModTechniques.RULE_GUIDED_RELEASE,
                ModTechniques.RULE_DUAL_RELEASE, ModTechniques.SWORD_THRUST, ModTechniques.SWORD_THRUST);
        BatchReleasePlan plan = BatchReleaseCompiler.compile(guided, 0.0d);
        check(plan != null && plan.refusalKey() == null,
                "两名成员的引导可以编译 " + (plan == null ? "null" : plan.refusalKey()));
        int guidedMembers = 0;
        for (ChainModifierPlan.GroupBinding binding : plan.modifierPlan().groupBindings()) {
            if (binding.guided()) {
                guidedMembers = binding.memberSlots().size();
            }
        }
        check(guidedMembers == 2, "引导仍是两名成员，实际 " + guidedMembers);
        BatchReleasePlan.ParentBirth opened = null;
        int openedCount = 0;
        for (BatchReleasePlan.ParentBirth birth : plan.parents) {
            if (!BatchCastSession.opensGuidedShare(birth)) {
                continue;
            }
            openedCount++;
            opened = birth;
        }
        check(openedCount == 1 && opened != null, "开组只排成员序号 0 的首份，实际 " + openedCount);
        check(opened.memberOrdinal == 0 && opened.copyOrdinal == 0, "开组不改看列表下标");
        BatchReleasePlan.ParentBirth nextShare = null;
        for (BatchReleasePlan.ParentBirth birth : plan.parents) {
            if (BatchCastSession.continuesGuidedShare(birth, opened.memberOrdinal)) {
                nextShare = birth;
                break;
            }
        }
        check(nextShare != null, "下一拍按下一成员序号，不按父份下标");
        BatchReleasePlan.ParentBirth laterOrdinal = new BatchReleasePlan.ParentBirth(
                9, 0, 1, 0, null, 4, 30, 0, false, false, false, false, null, 1, false);
        BatchReleasePlan.ParentBirth firstOrdinal = new BatchReleasePlan.ParentBirth(
                8, 0, 1, 0, null, 0, 10, 0, false, false, false, false, null, 1, false);
        BatchReleasePlan.ParentBirth sameBeatCopy = new BatchReleasePlan.ParentBirth(
                8, 1, 2, 4, null, 0, 10, 0, false, false, false, false, null, 1, false);
        check(!BatchCastSession.opensGuidedShare(laterOrdinal), "序号 4 排在列表前面也不当开组份");
        check(BatchCastSession.opensGuidedShare(firstOrdinal), "序号 0 不在列表开头仍是开组份");
        check(!BatchCastSession.continuesGuidedShare(laterOrdinal, 0), "缺号的序号 4 不是第 0 拍的下一拍");
        check(BatchCastSession.copiesGuidedShare(sameBeatCopy, firstOrdinal), "同一序号的复制份跟随这一拍");
        check(!BatchCastSession.copiesGuidedShare(laterOrdinal, firstOrdinal), "别的序号不算复制份");

        GuidedReleasePlan beats = new GuidedReleasePlan(UUID.randomUUID(), 0, List.of(2, 3), 12, 12);
        beats.open(0);
        check(BatchCastSession.copyAim(beats, sameBeatCopy) == null, "未发布时复制份没有准星");
        Vec3 firstAim = beats.commit(12, new Vec3(1, 0, 0)).aim();
        beats.commit(24, new Vec3(0, 0, 1));
        check(beats.closed() && firstAim.equals(BatchCastSession.copyAim(beats, sameBeatCopy))
                && beats.beats().size() == 2, "末拍后错时复制仍读原拍，不消耗第三拍");
        GuidedParentLedger synchronous = new GuidedParentLedger();
        check(synchronous.markScheduled(opened) && !synchronous.noteFinished()
                && !synchronous.ready(0), "首份同步完成时不能提前收尾");
        check(synchronous.markScheduled(nextShare) && !synchronous.markScheduled(nextShare),
                "另一份可以登记，同一份不能重复登记");
        check(!synchronous.endOpening() && synchronous.noteFinished() && !synchronous.ready(1),
                "父份全结仍须等命中回调");
        synchronous.beginChildren(2);
        check(!synchronous.childFinished() && !synchronous.ready(0), "同步子份不能提前结清延迟子份");
        check(synchronous.childFinished() && synchronous.ready(0), "最后一份回调后可以收尾");
        synchronous.markSettled();
        check(!synchronous.ready(0) && !synchronous.childFinished(), "旧回调不能再次收尾");
        GuidedParentLedger published = new GuidedParentLedger();
        check(published.markScheduled(firstOrdinal), "首份入账");
        check(!published.endOpening(), "等待首份执行");
        check(published.markScheduled(sameBeatCopy), "已发布后才排出的复制份算在途");
        check(!published.noteFinished(), "首份返回时已排出的复制仍在途");
        published.closeScheduling();
        check(!published.markScheduled(laterOrdinal), "松手后未排到的序号不能再排");
        check(published.pending() == 1, "复制份在途时执行锁不能放，待结 " + published.pending());
        check(!published.ready(0), "在途父份还没归零");
        check(published.noteFinished() && published.ready(0), "在途复制结清后才进入收尾");
        check(GuidedParentLedger.advancesCursor(false, false, true, true), "已发布后的松手推进一格");
        check(!GuidedParentLedger.advancesCursor(true, false, true, true), "显式取消不借收尾写游标");
        check(!GuidedParentLedger.advancesCursor(false, true, false, true), "首拍失败不推进");
        check(!GuidedParentLedger.advancesCursor(false, false, true, false), "装配已经变了不写新进度");
        ChainCursorBoard board = new ChainCursorBoard();
        String signature = "sword\nguided-release";
        CastStepCommit advanced = new CastStepCommit(signature, 0, 0, 0, 3,
                (expectedCursor, selectedCursor, stepCount) -> board.commit(
                        "sword", signature, expectedCursor, selectedCursor, stepCount));
        if (GuidedParentLedger.advancesCursor(false, false, true, true)) {
            advanced.allowCursor();
            check(advanced.commitSuccess(signature), "已发部分按原游标提交");
        }
        check(board.current("sword", signature, 3) == 1, "游标从第一格进到第二格");
        int publishedPrice = opened.hostPrice + Math.max(0, opened.retainedPrice);
        int refundable = plan.reservedTotal - publishedPrice;
        GroupBudget partial = GroupBudget.reserve(null, plan.reservedTotal, false);
        partial.commit(opened.hostPrice);
        partial.commit(opened.retainedPrice);
        check(refundable > 0 && partial.openShare == refundable, "首拍发布后只退未用预留");
        partial.settle(null);
        partial.settle(null);
        check(partial.settled && partial.openShare == 0, "部分成功重复收尾不再退款");
        GroupBudget failed = GroupBudget.reserve(null, plan.reservedTotal, false);
        check(failed.openShare == plan.reservedTotal, "未发任何一拍时全额待退");
        failed.settle(null);
        check(failed.settled && failed.openShare == 0, "未发收尾不遗留预留");

        GuidedParentLedger early = new GuidedParentLedger();
        check(early.markScheduled(opened), "失败前首份已经排上");
        early.endOpening();
        early.closeScheduling();
        check(!early.ready(0), "未发布的松手还要等这一份回调");
        check(early.pending() == 1, "旧锁要等已排的首份回来");
        check(early.noteFinished() && early.ready(0), "首份失败回调后才收口");
        early.markSettled();
        check(!early.noteFinished() && early.pending() == 0, "收口后的旧回调不能再改账");
        ChainCursorBoard held = new ChainCursorBoard();
        String earlySignature = "sword\nguided-early";
        CastStepCommit heldCommit = new CastStepCommit(earlySignature, 0, 0, 0, 3,
                (expectedCursor, selectedCursor, stepCount) -> held.commit(
                        "sword", earlySignature, expectedCursor, selectedCursor, stepCount));
        if (!GuidedParentLedger.stallsCursor(false, false, true)) {
            heldCommit.allowCursor();
        } else {
            heldCommit.cancel();
        }
        check(!heldCommit.commitSuccess(earlySignature), "未发布不能提交游标");
        check(held.current("sword", earlySignature, 3) == 0, "未发布的松手或失败停在原格");
        Object finishedSession = new Object();
        Object replacement = new Object();
        check(GuidedParentLedger.releasesOwnLock(finishedSession, finishedSession), "自己的收尾可以放锁");
        check(!GuidedParentLedger.releasesOwnLock(replacement, finishedSession), "旧回调不能放开新会话的锁");
        check(!GuidedParentLedger.releasesOwnLock(null, finishedSession), "名额已经换走时不再乱放");
    }

    private static IndependentCooldownStore.CooldownOwner owner() {
        return new IndependentCooldownStore.CooldownOwner(UUID.randomUUID(), new CompoundTag(), null);
    }

    private static DomainCooldownClaim.ReservationPort port(IndependentCooldownStore.CooldownOwner owner, int[] commits) {
        return new DomainCooldownClaim.ReservationPort() {
            @Override
            public boolean tryReserve(String techniqueId, UUID castId) {
                return IndependentCooldownStore.reserve(owner, techniqueId, castId, 0L);
            }

            @Override
            public void release(UUID castId) {
                IndependentCooldownStore.release(owner, castId);
            }

            @Override
            public void commit(String techniqueId, UUID castId, int actualLife, double reduction) {
                commits[0]++;
                int duration = IndependentCooldownRules.openingTicks(
                        IndependentCooldownRules.effectiveBaseTicks(ModTechniques.FIRE_NETHER_GLOOM),
                        Math.max(0, actualLife), reduction, IndependentCooldown.gloom().lifetimeBufferTicks());
                IndependentCooldownStore.commit(owner, techniqueId, castId, 0L, duration);
            }
        };
    }

    private static void check(boolean passed, String label) {
        assertionCount++;
        if (!passed) {
            throw new IllegalStateException(label);
        }
    }
}
