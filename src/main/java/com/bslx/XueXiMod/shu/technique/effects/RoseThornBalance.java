package com.bslx.XueXiMod.shu.technique.effects;

import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceRegistry;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.balance.TechniqueBalanceSpec;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;

/** 棘鞭与曳棘的触及、牵引和校验距离。法力与冷却仍走标准键。 */
public final class RoseThornBalance {
    public static final String WHIP_ID = "rose_thorn_whip";
    public static final String DRAW_ID = "rose_thorn_draw";

    public static final String WHIP_REACH = "whipReach";
    public static final String DRAW_TARGET_RANGE = "drawTargetRange";
    public static final String DRAW_FALLEN_RADIUS = "drawFallenRadius";
    public static final String DRAW_PULL_DISTANCE = "drawPullDistance";
    public static final String DRAW_CIRCLE_RADIUS = "drawCircleRadius";
    public static final String DRAW_LINK_TICKS = "drawLinkTicks";
    public static final String DRAW_BIND_TICKS = "drawBindTicks";
    public static final String DRAW_BIND_EXTEND_TICKS = "drawBindExtendTicks";
    public static final String DRAW_OPENING_LOCK_TICKS = "drawOpeningLockTicks";
    public static final String DRAW_CONTROL_IMMUNE_TICKS = "drawControlImmuneTicks";
    public static final String DRAW_BLEED_CREDIT = "drawBleedCredit";

    public static final double DEFAULT_WHIP_REACH = 6.0d;
    public static final double DEFAULT_DRAW_TARGET_RANGE = 8.0d;
    public static final double DEFAULT_DRAW_FALLEN_RADIUS = 4.0d;
    public static final double DEFAULT_DRAW_PULL_DISTANCE = 2.5d;
    public static final double DEFAULT_DRAW_CIRCLE_RADIUS = 2.0d;
    public static final int DEFAULT_DRAW_LINK_TICKS = 30;
    public static final int DEFAULT_DRAW_BIND_TICKS = 20;
    public static final int DEFAULT_DRAW_BIND_EXTEND_TICKS = 20;
    public static final int DEFAULT_DRAW_OPENING_LOCK_TICKS = 20;
    public static final int DEFAULT_DRAW_CONTROL_IMMUNE_TICKS = 40;
    public static final int DEFAULT_DRAW_BLEED_CREDIT = 1;

    private RoseThornBalance() {
    }

    public static void declare(BalanceRegistry registry) {
        registry.acceptSpecial(TechniqueBalanceSpec.builder(WHIP_ID)
                .numberParameter(WHIP_REACH, RawDefault.literal(DEFAULT_WHIP_REACH),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "棘鞭沿冻结准星的最大触及距离。")
                .build());
        registry.acceptSpecial(TechniqueBalanceSpec.builder(DRAW_ID)
                .numberParameter(DRAW_TARGET_RANGE, RawDefault.literal(DEFAULT_DRAW_TARGET_RANGE),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "曳棘选取合法敌人的视线距离。不要求目标带枝印。")
                .numberParameter(DRAW_FALLEN_RADIUS, RawDefault.literal(DEFAULT_DRAW_FALLEN_RADIUS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "曳棘选取目标附近本人落英的半径。")
                .numberParameter(DRAW_PULL_DISTANCE, RawDefault.literal(DEFAULT_DRAW_PULL_DISTANCE),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "曳棘首段横向牵引的最大距离。")
                .numberParameter(DRAW_CIRCLE_RADIUS, RawDefault.literal(DEFAULT_DRAW_CIRCLE_RADIUS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "曳棘锚圈的水平作用半径。")
                .integerParameter(DRAW_LINK_TICKS, RawDefault.literal(DEFAULT_DRAW_LINK_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "同一串上次成功后的衔接窗。超过才断开。")
                .integerParameter(DRAW_BIND_TICKS, RawDefault.literal(DEFAULT_DRAW_BIND_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "第二段施加的蔷薇束缚。")
                .integerParameter(DRAW_BIND_EXTEND_TICKS, RawDefault.literal(DEFAULT_DRAW_BIND_EXTEND_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "第三段从原束缚结束顺延的刻数。")
                .integerParameter(DRAW_OPENING_LOCK_TICKS, RawDefault.literal(DEFAULT_DRAW_OPENING_LOCK_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "首段成功后不能另起一串的时限。")
                .integerParameter(DRAW_CONTROL_IMMUNE_TICKS, RawDefault.literal(DEFAULT_DRAW_CONTROL_IMMUNE_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "曳棘束缚实际解绑后的蔷薇控制免疫。")
                .integerParameter(DRAW_BLEED_CREDIT, RawDefault.literal(DEFAULT_DRAW_BLEED_CREDIT),
                        BalanceBound.count(0.0d, 256.0d), BalanceUnit.COUNT, "第二段和第三段各自尝试补的流血跳数。与催花、伏棘共用上限。")
                .build());
    }

    public static double whipReach() {
        return SpecialBalance.number(WHIP_ID, WHIP_REACH, DEFAULT_WHIP_REACH);
    }

    public static double drawTargetRange() {
        return SpecialBalance.number(DRAW_ID, DRAW_TARGET_RANGE, DEFAULT_DRAW_TARGET_RANGE);
    }

    public static double drawFallenRadius() {
        return SpecialBalance.number(DRAW_ID, DRAW_FALLEN_RADIUS, DEFAULT_DRAW_FALLEN_RADIUS);
    }

    public static double drawPullDistance() {
        return SpecialBalance.number(DRAW_ID, DRAW_PULL_DISTANCE, DEFAULT_DRAW_PULL_DISTANCE);
    }

    public static double drawCircleRadius() {
        return SpecialBalance.number(DRAW_ID, DRAW_CIRCLE_RADIUS, DEFAULT_DRAW_CIRCLE_RADIUS);
    }

    public static int drawLinkTicks() {
        return SpecialBalance.integer(DRAW_ID, DRAW_LINK_TICKS, DEFAULT_DRAW_LINK_TICKS);
    }

    public static int drawBindTicks() {
        return SpecialBalance.integer(DRAW_ID, DRAW_BIND_TICKS, DEFAULT_DRAW_BIND_TICKS);
    }

    public static int drawBindExtendTicks() {
        return SpecialBalance.integer(DRAW_ID, DRAW_BIND_EXTEND_TICKS, DEFAULT_DRAW_BIND_EXTEND_TICKS);
    }

    public static int drawOpeningLockTicks() {
        return SpecialBalance.integer(DRAW_ID, DRAW_OPENING_LOCK_TICKS, DEFAULT_DRAW_OPENING_LOCK_TICKS);
    }

    public static int drawControlImmuneTicks() {
        return SpecialBalance.integer(DRAW_ID, DRAW_CONTROL_IMMUNE_TICKS, DEFAULT_DRAW_CONTROL_IMMUNE_TICKS);
    }

    public static int drawBleedCredit() {
        return SpecialBalance.integer(DRAW_ID, DRAW_BLEED_CREDIT, DEFAULT_DRAW_BLEED_CREDIT);
    }
}
