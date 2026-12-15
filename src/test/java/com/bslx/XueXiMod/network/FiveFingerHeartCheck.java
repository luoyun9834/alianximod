package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.technique.chain.TechniqueChain;
import com.bslx.XueXiMod.shu.technique.release.chain.ChainModifierPlan;
import com.bslx.XueXiMod.shu.technique.release.chain.FiveFingerHeartRecognition;
import com.bslx.XueXiMod.shu.ModTechniques;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;

import java.util.ArrayList;
import java.util.List;

/** 五指拳心剑的离线识别、贯穿继承和两入口计划检查。 */
public final class FiveFingerHeartCheck {
    private static int assertions;

    private FiveFingerHeartCheck() {
    }

    public static void main(String[] arguments) {
        ModTechniques.registerAll();
        canonical();
        prefixBeforeBoth();
        localAndMixed();
        piercingInsidePrefix();
        assemblySlots();
        rejects();
        System.out.println("断言 " + assertions);
        System.out.println("五指拳心剑识别通过");
    }

    private static void canonical() {
        Skill skill = skill(guide(), amplify(), exhaust(), pierce(), fly(), fly(), fly(), dense(), dense());
        expect(skill, true, false, 1);
    }

    private static void prefixBeforeBoth() {
        Skill skill = skill(pierce(), guide(), amplify(), exhaust(), fly(), fly(), fly(), dense(), dense());
        expect(skill, true, true, 1);
        ChainModifierPlan plan = ChainModifierPlan.compile(skill.getTechniques(), skill.assemblySlots());
        check(plan.piercingLinks().size() == 5, "组前一条给五把剑绑定");
        check(plan.piercingSlots().size() == 1, "组前只计一次费用槽");
    }

    private static void localAndMixed() {
        Skill one = skill(guide(), amplify(), exhaust(), pierce(), fly(), fly(), fly(), dense(), dense());
        expect(one, true, false, 1);
        Skill several = skill(pierce(), guide(), amplify(), exhaust(), pierce(), fly(), fly(), fly(), dense(), dense());
        expect(several, true, true, 2);
        Skill between = skill(guide(), pierce(), amplify(), exhaust(), fly(), fly(), fly(), dense(), dense());
        expect(between, true, true, 1);
        Skill after = skill(guide(), amplify(), pierce(), exhaust(), fly(), fly(), fly(), dense(), dense());
        expect(after, true, true, 1);
    }

    private static void piercingInsidePrefix() {
        Skill skill = skill(pierce(), exhaust(), guide(), amplify(), fly(), fly(), fly(), dense(), dense());
        expect(skill, true, true, 1);
    }

    private static void assemblySlots() {
        List<Technique> techniques = List.of(guide(), amplify(), exhaust(), fly(), fly(), fly(), pierce(), dense(), dense());
        List<Integer> slots = List.of(0, 1, 2, 3, 4, 5, 7, 8, 9);
        Skill skill = new Skill("跨格", SkillType.SWORD, techniques, empty(techniques.size()), slots);
        expect(skill, true, false, 1);
        ChainModifierPlan spellWidth = ChainModifierPlan.compile(techniques, slots, ChainModifierPlan.GRID_COLUMNS);
        check(FiveFingerHeartRecognition.match(techniques, spellWidth) == null, "8 列行界不把剑技 7、8 当成相邻");
    }

    private static void rejects() {
        expect(skill(guide(), amplify(), exhaust(), fly(), fly(), fly(), dense()), false, false, 0);
        expect(skill(guide(), amplify(), exhaust(), fly(), fly(), fly(), fly(), dense()), false, false, 0);
        expect(skill(guide(), amplify(), exhaust(), dense(), fly(), fly(), fly(), dense()), false, false, 0);
        expect(skill(guide(), amplify(), ModTechniques.RULE_QUADRUPLE_RELEASE, fly(), fly(), fly(), dense(), dense()),
                false, false, 0);
        expect(skill(guide(), amplify(), exhaust(), fly(), fly(), fly(), dense(), dense(), ModTechniques.RULE_TRIPLE_CAST),
                false, false, 0);
        expect(skill(pierce(), guide(), amplify(), exhaust(), ModTechniques.SWORD_THRUST, fly(), fly(), dense(), dense()),
                false, false, 0);
        ChainModifierPlan literal = ChainModifierPlan.compile(
                List.of(guide(), amplify(), exhaust(), fly(), fly(), fly(), dense(), dense()));
        check(FiveFingerHeartRecognition.match(List.of(
                guide(), amplify(), exhaust(), fly(), fly(), fly(), dense(), dense()), literal) == null,
                "没有有效贯穿不成组");
    }

    private static void expect(Skill skill, boolean matched, boolean prefix, int chargedPiercing) {
        List<com.bslx.XueXiMod.shu.technique.chain.ChainSegment> segments = TechniqueChain.split(skill);
        CompiledReleaseStep ordinary = CompiledReleaseStep.compile(skill, skill.getTechniques(), segments, 0.0D, null);
        BatchReleasePlan batch = BatchReleaseCompiler.compile(skill, 0.0D);
        FiveFingerHeartRecognition.Match ordinaryMatch =
                FiveFingerHeartRecognition.match(skill.getTechniques(), ordinary.modifierPlan());
        FiveFingerHeartRecognition.Match batchMatch = batch == null
                ? null : FiveFingerHeartRecognition.match(skill.getTechniques(), batch.modifierPlan());
        if ((ordinaryMatch != null) != matched) {
            throw new IllegalStateException("ordinary links=" + ordinary.modifierPlan().piercingLinks()
                    + " groups=" + ordinary.modifierPlan().groupBindings().size()
                    + " guided=" + ordinary.modifierPlan().guidedSlots()
                    + " seq=" + ordinary.modifierPlan().sequentialSlots());
        }
        check((ordinaryMatch != null) == matched, "普通入口识别");
        if ((batchMatch != null) != matched) {
            String batchDetail = batch == null ? "batch-null"
                    : ("refusal=" + batch.refusalKey() + " parents=" + batch.parents.size()
                    + " links=" + batch.modifierPlan().piercingLinks().size()
                    + " groups=" + batch.modifierPlan().groupBindings().size());
            throw new IllegalStateException("批量入口识别 " + batchDetail);
        }
        if (!matched) {
            return;
        }
        check(ordinaryMatch.memberSlots().size() == 5, "五个成员");
        check(ordinaryMatch.memberSlots().equals(batchMatch.memberSlots()), "两入口成员一致");
        check(ordinaryMatch.prefixPiercing() == prefix, "组前贯穿");
        check(batch.sharedExpansion() != null && batch.sharedExpansion().releases(), "批量保留展开");
        int charged = 0;
        for (int slotIndex = 0; slotIndex < skill.getTechniques().size(); slotIndex++) {
            if (skill.getTechniques().get(slotIndex) == ModTechniques.TRAJECTORY_PIERCING
                    && ordinary.chargesTechnique(slotIndex)) {
                charged++;
            }
        }
        check(charged == chargedPiercing, "贯穿计费次数 " + charged + "/" + chargedPiercing);
    }

    private static Skill skill(Technique... techniques) {
        List<Technique> listed = List.of(techniques);
        return new Skill("五指", SkillType.SWORD, listed, empty(listed.size()));
    }

    private static List<com.bslx.XueXiMod.shu.ShuAttribute> empty(int count) {
        List<com.bslx.XueXiMod.shu.ShuAttribute> embryos = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            embryos.add(com.bslx.XueXiMod.shu.ShuAttribute.NONE);
        }
        return embryos;
    }

    private static Technique guide() {
        return ModTechniques.RULE_GUIDED_RELEASE;
    }

    private static Technique amplify() {
        return ModTechniques.RULE_SEQUENTIAL_AMPLIFY;
    }

    private static Technique exhaust() {
        return ModTechniques.RULE_EXHAUSTIVE_RELEASE;
    }

    private static Technique pierce() {
        return ModTechniques.TRAJECTORY_PIERCING;
    }

    private static Technique fly() {
        return ModTechniques.SWORD_FLYING_EDGE;
    }

    private static Technique dense() {
        return ModTechniques.SWORD_CONDENSED_EDGE;
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) {
            throw new IllegalStateException(label);
        }
    }
}
