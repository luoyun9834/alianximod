package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.ModTechniques;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoBalance;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState;

import net.minecraft.nbt.CompoundTag;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** 单独灼灼桃花应离开批量缺父段，混装和普通附魔仍走原拒绝。不启动世界。 */
public final class PeachSoloToggleCheck {
    private static final String MISSING_PARENT = "gui.xueximod.batch.missing_parent";
    private static int assertions;

    private PeachSoloToggleCheck() {
    }

    public static void main(String[] arguments) throws Exception {
        ModTechniques.registerAll();
        soloPeach();
        mixedAndRules();
        attackBoundary();
        sharedEntryOrder();
        reopenClock();
        System.out.println("断言 " + assertions);
        System.out.println("单独灼灼桃花分流通过");
        System.out.println("未跑：游戏内开关、扣费、武器校验、编译和打包");
    }

    private static void soloPeach() throws Exception {
        Skill solo = skill(ModTechniques.PEACH_ZHUOZHUO);
        check(SkillUsePacket.routesPeachToggle(solo), "单独桃花走开关");
        check(compile(solo) == null, "单独桃花不再报缺父段");
        check(ChainSteps.list(solo).size() == 1, "单独桃花仍会被旧分步算成一步");
        Skill repeated = skill(ModTechniques.PEACH_ZHUOZHUO, ModTechniques.PEACH_ZHUOZHUO);
        check(SkillUsePacket.routesPeachToggle(repeated) && compile(repeated) == null, "只有桃花的重复项仍是开关");
        Technique removed = new Technique("rule_interleave", "已移除", TechniqueType.UNIVERSAL,
                0f, 0, 20, "旧规则");
        Skill withRemoved = skill(removed, ModTechniques.PEACH_ZHUOZHUO);
        check(SkillUsePacket.routesPeachToggle(withRemoved) && compile(withRemoved) == null,
                "已移除规则不改变单独桃花");
        check(SkillSegmentMath.quotedMana(ModTechniques.PEACH_ZHUOZHUO) == 0, "批量报价不含开启费");
        check(PeachZhuozhuoBalance.DEFAULT_OPEN_MANA == 10, "开启费仍是状态里的 10");
        check(PeachZhuozhuoBalance.DEFAULT_REOPEN_COOLDOWN == 60, "再开启冷却仍是 60");
        check(!SkillUsePacket.routesPeachToggle(null), "空技能不是开关");
    }

    private static void mixedAndRules() {
        Skill flame = skill(ModTechniques.FIRE_FLAME_TRAIL);
        check(!SkillUsePacket.routesPeachToggle(flame), "普通附魔不能单独开关");
        check(MISSING_PARENT.equals(refusal(flame)), "普通附魔仍报缺父段");
        Skill twoEnchants = skill(ModTechniques.PEACH_ZHUOZHUO, ModTechniques.FIRE_FLAME_TRAIL);
        check(!SkillUsePacket.routesPeachToggle(twoEnchants), "桃花加其他附魔不是单独开关");
        check(MISSING_PARENT.equals(refusal(twoEnchants)), "附魔组合仍报缺父段");
        Skill continued = skill(ModTechniques.PEACH_ZHUOZHUO, ModTechniques.RULE_HIT_CONTINUE);
        check(!SkillUsePacket.routesPeachToggle(continued), "桃花加规则不是单独开关");
        check(MISSING_PARENT.equals(refusal(continued)), "命中接续仍报缺父段");
        Skill spell = skill(ModTechniques.PEACH_ZHUOZHUO, ModTechniques.PEACH_FLYING_PETALS);
        check(!SkillUsePacket.routesPeachToggle(spell), "桃花加飞花不冒充单独开关");
        check("gui.xueximod.batch.unsupported_host".equals(refusal(spell)), "无宿主的混装仍拒绝");
        BatchReleasePlan gloom = compile(skill(ModTechniques.FIRE_NETHER_GLOOM));
        check(gloom == null || gloom.refusalKey() == null, "领域附魔不被这次改成缺父段");
    }

    private static void attackBoundary() {
        Skill leading = skill(ModTechniques.PEACH_ZHUOZHUO, ModTechniques.SWORD_THRUST);
        BatchReleasePlan attached = compile(leading);
        check(!SkillUsePacket.routesPeachToggle(leading), "攻击加桃花不走单独开关");
        check(attached != null && attached.refusalKey() == null && attached.parents.size() == 1,
                "桃花在前仍挂到攻击");
        check(attached.reservedTotal == SkillSegmentMath.quotedMana(ModTechniques.SWORD_THRUST),
                "挂载桃花不加开启费");
        List<List<Integer>> steps = ChainSteps.list(leading);
        check(steps.size() == 1 && steps.get(0).size() == 2, "桃花和攻击同一步");
        Skill trailing = skill(ModTechniques.SWORD_THRUST, ModTechniques.PEACH_ZHUOZHUO);
        BatchReleasePlan existing = compile(trailing);
        check(!SkillUsePacket.routesPeachToggle(trailing), "攻击后的桃花不改判成整链开关");
        check(existing != null && existing.refusalKey() == null, "攻击在前仍留在原批量计划");
        Skill flameAttack = skill(ModTechniques.FIRE_FLAME_TRAIL, ModTechniques.SWORD_THRUST);
        BatchReleasePlan flamePlan = compile(flameAttack);
        check(!SkillUsePacket.routesPeachToggle(flameAttack)
                        && flamePlan != null && flamePlan.refusalKey() == null,
                "普通附魔加攻击仍是批量宿主");
    }

    private static void sharedEntryOrder() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/network/SkillUsePacket.java"));
        int route = source.indexOf("if (routesPeachToggle(skill))");
        int compile = source.indexOf("BatchReleasePlan batchPlan = BatchReleaseCompiler.compile");
        int steppedGate = source.indexOf("if (!stepped && peachToggleOnly(techniques))");
        check(route >= 0 && compile > route, "施放在同一入口的批量编译前交给开关");
        check(steppedGate > compile, "旧的分步后开关仍留在，不改判切片");
        int slotBypass = source.indexOf("PeachZhuozhuoState.readsMixedChain");
        int mixedCall = source.indexOf("return castPeachMixed(player, mainHand);");
        check(slotBypass >= 0 && mixedCall > slotBypass, "生效槽位零仍先走混合链");
    }

    /** 2026-12-11 「新的世界」存档的旧 int 截止点是 246035，世界时间是 9587395。 */
    private static void reopenClock() {
        CompoundTag legacy = new CompoundTag();
        legacy.putInt("CooldownUntil", 246_035);
        check(!PeachZhuozhuoState.cooldownPending(legacy, 245_990L), "旧 int 落在配置窗口内也丢弃");
        check(!PeachZhuozhuoState.cooldownPending(legacy, 9_587_395L), "旧 int 不按世界时间继续比较");
        CompoundTag current = new CompoundTag();
        current.putLong("CooldownUntil", 9_587_455L);
        check(PeachZhuozhuoState.cooldownPending(current, 9_587_395L), "long 截止点直接比较");
        check(PeachZhuozhuoState.cooldownPending(current, 9_587_000L), "配置缩短不取消已写下的截止点");
        check(!PeachZhuozhuoState.cooldownPending(current, 9_587_455L), "到达截止点即可再开启");
        check(!PeachZhuozhuoState.cooldownPending(new CompoundTag(), 9_587_395L), "没有截止点不算冷却");
        check(!PeachZhuozhuoState.cooldownPending(null, 9_587_395L), "空存档不算冷却");
    }

    private static BatchReleasePlan compile(Skill skill) {
        return BatchReleaseCompiler.compile(skill, 0.0d);
    }

    private static String refusal(Skill skill) {
        BatchReleasePlan plan = compile(skill);
        return plan == null ? null : plan.refusalKey();
    }

    private static Skill skill(Technique... techniques) {
        List<ShuAttribute> embryos = new ArrayList<>();
        for (int index = 0; index < techniques.length; index++) {
            embryos.add(ShuAttribute.NONE);
        }
        return new Skill("桃花分流", SkillType.SWORD, List.of(techniques), embryos);
    }

    private static void check(boolean passed, String label) {
        assertions++;
        if (!passed) {
            throw new IllegalStateException(label);
        }
    }
}
