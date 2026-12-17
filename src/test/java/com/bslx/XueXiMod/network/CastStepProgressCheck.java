package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.ModTechniques;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout;
import com.bslx.XueXiMod.shu.technique.release.bind.BoundReleasePlan;
import com.bslx.XueXiMod.shu.technique.release.capture.CapturedStructurePlan;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 用生产选步、游标和提交对象核对施法链进度。
 * 不启动游戏。可选参数是已编译 class 根，用来核对没有人再对切片取游标。
 */
public final class CastStepProgressCheck {
    private static int assertionCount;

    private CastStepProgressCheck() {
    }

    public static void main(String[] arguments) throws Exception {
        ModTechniques.registerAll();
        forwardAndReverseStayOnFullChain();
        threeStepsWrapAndRejectStale();
        differentAssembliesDoNotShareCursor();
        commitIsSingleUse();
        oldReleaseCannotWriteReplacement();
        synchronousBatchCommitsBeforeCallback();
        delayedCancelDoesNotAdvance();
        captureStructureRejectsOverlapAndRepair();
        if (arguments.length > 0) {
            guardCompiledCalls(Path.of(arguments[0]));
        }
        System.out.println("断言 " + assertionCount);
        System.out.println("施法链选步和提交检查通过");
    }

    private static void forwardAndReverseStayOnFullChain() {
        Skill forward = chain("正向", ModTechniques.SWORD_THRUST, ModTechniques.TIDE_SEVER);
        Skill reverse = chain("反向", ModTechniques.TIDE_SEVER, ModTechniques.SWORD_THRUST);
        BindingLayout forwardLayout = identityLayout(forward);
        BindingLayout reverseLayout = identityLayout(reverse);
        CastStepSelection forwardFirst = select(forward, forwardLayout, 0);
        CastStepSelection forwardSecond = select(forward, forwardLayout, 1);
        CastStepSelection reverseFirst = select(reverse, reverseLayout, 0);
        check(forwardFirst.executionSkill().getTechniques().get(0) == ModTechniques.SWORD_THRUST, "正向第一格是突刺");
        check(forwardSecond.executionSkill().getTechniques().get(0) == ModTechniques.TIDE_SEVER, "正向第二格是断潮");
        check(reverseFirst.executionSkill().getTechniques().get(0) == ModTechniques.TIDE_SEVER, "反向第一格是断潮");
        check(forwardFirst.signature().equals(forwardSecond.signature()), "同一次装配的两格共用完整签名");
        check(!forwardFirst.signature().equals(reverseFirst.signature()), "正反排是两套进度身份");
        check(forwardFirst.signature().contains("sword_thrust") && forwardFirst.signature().contains("tide_sever"),
                "完整签名保留两格，不退回切片");
        check(!forwardFirst.signature().equals(ChainSteps.signature(forwardFirst.executionSkill())),
                "执行切片签名不能冒充原装配");
        String sliceSignature = ChainSteps.signature(forwardFirst.executionSkill());
        ChainCursorBoard board = new ChainCursorBoard();
        board.commit("sword", forwardFirst.signature(), 0, 0, 2);
        check(board.current("sword", sliceSignature, 1) == 0, "旧的切片签名读不到已经推进的原装配");
        check(board.current("sword", forwardFirst.signature(), 2) == 1, "完整签名推进到第二格");
    }

    private static void threeStepsWrapAndRejectStale() {
        Skill skill = chain("三步", ModTechniques.SWORD_THRUST, ModTechniques.TIDE_SEVER, ModTechniques.SWORD_COME);
        ChainCursorBoard board = new ChainCursorBoard();
        String signature = ChainSteps.assemblySignature(skill, "sword");
        check(board.commit("slot-0", signature, 0, 0, 3), "第一格提交");
        check(board.commit("slot-0", signature, 1, 1, 3), "第二格提交");
        check(board.commit("slot-0", signature, 2, 2, 3), "第三格回到第一格");
        check(board.current("slot-0", signature, 3) == 0, "三步绕回");
        check(!board.commit("slot-0", signature, 2, 2, 3), "过期游标不能再写");
        check(ChainCursorBoard.nextCursor(0, 0, -1, 3) < 0, "越界选步被拒绝");
        check(board.current("slot-1", signature, 3) == 0, "另一个逻辑槽不受影响");
    }

    private static void differentAssembliesDoNotShareCursor() {
        Skill plain = chain("普通", ModTechniques.SWORD_THRUST, ModTechniques.TIDE_SEVER);
        Skill mixed = new Skill("混合", SkillType.SWORD,
                List.of(ModTechniques.SWORD_THRUST, ModTechniques.TIDE_SEVER),
                List.of(ShuAttribute.NONE, ShuAttribute.WATER), List.of(0, 1), true);
        String sword = ChainSteps.assemblySignature(plain, "sword");
        String peach = ChainSteps.assemblySignature(plain, "peach");
        String staff = ChainSteps.assemblySignature(plain, "staff");
        String routed = ChainSteps.assemblySignature(mixed, "sword");
        check(!sword.equals(peach) && !sword.equals(staff) && !sword.equals(routed), "通道、胚和分段模式分开");
        ChainCursorBoard board = new ChainCursorBoard();
        check(board.commit("carrier", sword, 0, 0, 2), "普通槽推进");
        check(board.current("carrier", peach, 2) == 0, "混合链不继承普通槽游标");
        check(board.current("carrier", staff, 2) == 0, "法杖不继承剑技游标");
    }

    private static void commitIsSingleUse() {
        ChainCursorBoard board = new ChainCursorBoard();
        String signature = "sword\nstable";
        CastStepCommit commit = commitFor(board, signature, 0, 0, 2);
        commit.allowCursor();
        check(commit.commitSuccess(signature), "真实提交写下游标");
        check(!commit.commitSuccess(signature), "同一次提交不能写两次");
        check(board.current("carrier", signature, 2) == 1, "游标只加一格");
        CastStepCommit skipped = commitFor(board, signature, 1, 1, 2);
        check(!skipped.commitSuccess(signature), "没有真实发布或跳步许可时不推进");
        check(board.current("carrier", signature, 2) == 1, "失败提交保持原游标");
    }

    private static void oldReleaseCannotWriteReplacement() {
        ChainCursorBoard board = new ChainCursorBoard();
        String original = "sword\noriginal";
        String replacement = "sword\nreplacement";
        CastStepCommit oldRelease = commitFor(board, original, 0, 0, 2);
        oldRelease.allowCursor();
        check(!oldRelease.commitSuccess(replacement), "旧释放不能改新装配");
        check(board.current("carrier", replacement, 2) == 0, "新装配仍从第一格开始");
        check(board.current("carrier", original, 2) == 0, "身份失效也不改旧游标");
    }

    private static void synchronousBatchCommitsBeforeCallback() {
        ChainCursorBoard board = new ChainCursorBoard();
        String signature = "staff\nbatch";
        CastStepCommit prepared = commitFor(board, signature, 0, 0, 2);
        Runnable synchronousBirth = () -> {
            prepared.allowCursor();
            check(prepared.commitSuccess(signature), "零延迟出生前已经有提交对象");
        };
        synchronousBirth.run();
        check(!prepared.open(), "同步批量只收口一次");
        CastStepCommit cancelled = commitFor(board, signature, 1, 1, 2);
        cancelled.cancel();
        cancelled.allowCursor();
        check(!cancelled.commitSuccess(signature), "批量取消不能借收尾推进");
        check(board.current("carrier", signature, 2) == 1, "取消后停在已成功的下一格");
    }

    private static void delayedCancelDoesNotAdvance() {
        ChainCursorBoard board = new ChainCursorBoard();
        String signature = "sword\ndelayed";
        CastStepCommit delayed = commitFor(board, signature, 0, 1, 4);
        delayed.cancel();
        check(!delayed.commitSuccess(signature), "延迟取消优先于后来的成功标记");
        check(board.current("carrier", signature, 4) == 0, "取消没有写入游标");
    }

    private static void captureStructureRejectsOverlapAndRepair() {
        Skill raw = chain("捕获", ModTechniques.SWORD_THRUST, ModTechniques.TIDE_SEVER, ModTechniques.SWORD_COME);
        Skill projected = chain("投影", ModTechniques.SWORD_COME);
        BindingLayout removedCapture = BindingLayout.ready(projected, new int[] {2}, java.util.Map.of());
        CapturedStructurePlan capture = new CapturedStructurePlan(
                0, List.of(1), List.of(0, 1), List.of(0), List.of(), 2, "payload", "adapter", 1, 0L);
        check(CastStepSelector.OVERLAP_TEXT.equals(CastStepSelector.captureConflict(raw, removedCapture, capture)),
                "绑定删掉捕获格时拒绝");
        CapturedStructurePlan retainedCapture = new CapturedStructurePlan(
                0, List.of(1), List.of(0), List.of(0), List.of(), 2, "payload", "adapter", 1, 0L);
        BoundReleasePlan repaired = BoundReleasePlan.create(0, 1, List.of(), List.of(ModTechniques.TIDE_SEVER),
                List.of(ShuAttribute.WATER), false, SkillType.SWORD, "重配", List.of(1), 2, List.of(1), List.of(1));
        BindingLayout rebound = BindingLayout.ready(raw, new int[] {0, 1, 2}, java.util.Map.of(0, repaired));
        check(CastStepSelector.REPAIRED_TEXT.equals(CastStepSelector.captureConflict(raw, rebound, retainedCapture)),
                "领域绑定不能重新拿走捕获载荷");
        check(CastStepSelector.captureConflict(raw, identityLayout(raw), null) == null, "没有捕获计划时保持普通链");
    }

    private static void guardCompiledCalls(Path classRoot) throws Exception {
        ClassNode packet = readClass(classRoot, "com/bslx/XueXiMod/network/SkillUsePacket.class");
        ClassNode selector = readClass(classRoot, "com/bslx/XueXiMod/network/CastStepSelector.class");
        ClassNode batch = readClass(classRoot, "com/bslx/XueXiMod/network/BatchCastSession.class");
        ClassNode execution = readClass(classRoot, "com/bslx/XueXiMod/network/CastExecutionSession.class");
        check(countCalls(packet, "executeSkill", "com/bslx/XueXiMod/network/ChainProgress", "current") == 0,
                "原执行入口不能在切片后重读游标");
        check(countCalls(packet, "executeSkill", "com/bslx/XueXiMod/network/CastStepSelector", "choose") == 1,
                "完整链只选择一次");
        check(countCalls(selector, "choose", "com/bslx/XueXiMod/network/ChainProgress", "current") == 1,
                "游标只在唯一选步入口读取");
        check(countCalls(batch, "finish", "com/bslx/XueXiMod/network/ChainProgress", "advance") == 0,
                "批量收尾不再按旧游标加一");
        check(countCalls(execution, "tryFinish", "com/bslx/XueXiMod/network/ChainProgress", "advance") == 0,
                "多重收尾不再按旧游标加一");
        check(countCalls(batch, "settleCursor", "com/bslx/XueXiMod/network/CastStepCommit", "commitSuccess") == 1,
                "批量成功走冻结提交");
        check(countCalls(batch, "closeGuidedNow", "com/bslx/XueXiMod/network/BatchCastSession", "releaseExecutionOnce") == 0,
                "引导提前关闭不能先放执行锁");
        check(countCalls(batch, "closeGuidedNow", "com/bslx/XueXiMod/network/CastCooldown", "release") == 0,
                "引导提前关闭不能直接清执行锁");
        check(countCalls(batch, "closeGuidedNow", "com/bslx/XueXiMod/network/GuidedParentLedger", "closeScheduling") == 1,
                "关闭引导后不得再登记父份");
        check(countCalls(batch, "closeGuidedNow", "com/bslx/XueXiMod/network/BatchCastSession", "maybeFinish") == 1,
                "在途父份归零后仍要进入收尾");
        check(countCalls(batch, "finish", "com/bslx/XueXiMod/network/BatchCastSession", "releaseExecutionOnce") == 1,
                "执行锁只在收尾放开");
        check(countCalls(batch, "finish", "com/bslx/XueXiMod/network/GroupBudget", "settle") == 1,
                "收尾才退还没提交的预留");
        check(countCalls(execution, "settleCursor", "com/bslx/XueXiMod/network/CastStepCommit", "commitSuccess") == 1,
                "多重成功走冻结提交");
    }

    private static CastStepSelection select(Skill skill, BindingLayout layout, int cursor) {
        return CastStepSelector.compose(skill, skill, layout, null, ChainSteps.list(skill),
                ChainSteps.assemblySignature(skill, "sword"), cursor, -1);
    }

    private static CastStepCommit commitFor(ChainCursorBoard board, String signature, int expectedCursor,
                                            int selectedCursor, int stepCount) {
        return new CastStepCommit(signature, 0, expectedCursor, selectedCursor, stepCount,
                (storedCursor, chosenCursor, countedSteps) -> board.commit(
                        "carrier", signature, storedCursor, chosenCursor, countedSteps));
    }

    private static Skill chain(String name, com.bslx.XueXiMod.shu.Technique... techniques) {
        java.util.ArrayList<com.bslx.XueXiMod.shu.Technique> listed = new java.util.ArrayList<>();
        java.util.ArrayList<ShuAttribute> embryos = new java.util.ArrayList<>();
        java.util.ArrayList<Integer> slots = new java.util.ArrayList<>();
        for (int techniqueIndex = 0; techniqueIndex < techniques.length; techniqueIndex++) {
            listed.add(techniques[techniqueIndex]);
            embryos.add(techniques[techniqueIndex].getAttribute());
            slots.add(techniqueIndex);
        }
        return new Skill(name, SkillType.SWORD, listed, embryos, slots, false);
    }

    private static BindingLayout identityLayout(Skill skill) {
        int[] originalIndexes = new int[skill.getTechniques().size()];
        for (int techniqueIndex = 0; techniqueIndex < originalIndexes.length; techniqueIndex++) {
            originalIndexes[techniqueIndex] = techniqueIndex;
        }
        return BindingLayout.ready(skill, originalIndexes, java.util.Map.of());
    }

    private static ClassNode readClass(Path classRoot, String relativePath) throws Exception {
        Path classFile = classRoot.resolve(relativePath);
        check(Files.isRegularFile(classFile), "缺少 class：" + relativePath);
        ClassNode classNode = new ClassNode();
        new ClassReader(Files.readAllBytes(classFile)).accept(classNode, ClassReader.SKIP_DEBUG);
        return classNode;
    }

    private static int countCalls(ClassNode classNode, String methodName, String owner, String calledName) {
        int calls = 0;
        for (MethodNode method : classNode.methods) {
            if (!methodName.equals(method.name) || method.instructions == null) {
                continue;
            }
            for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; instruction = instruction.getNext()) {
                if (instruction instanceof MethodInsnNode methodCall
                        && owner.equals(methodCall.owner) && calledName.equals(methodCall.name)) {
                    calls++;
                }
            }
        }
        return calls;
    }

    private static void check(boolean passed, String label) {
        assertionCount++;
        if (!passed) {
            throw new IllegalStateException(label);
        }
    }
}
