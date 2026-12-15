package com.bslx.XueXiMod.shu.technique.release.water.stillness;

import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainDefinition;

/** 止水·息澜的可调数值。法力和冷却仍走术式标准键。 */
public final class WaterStillnessBalance {
    public static final double RADIUS = 7.5D;
    public static final double HEIGHT = 6.0D;
    public static final int LIFETIME_TICKS = 140;
    public static final float OPENING_MOMENTUM = 15.0F;
    public static final int STILLNESS_TICKS = 10;
    public static final double POSITION_SLACK = 0.12D;
    public static final double ACTIVE_SPEED = 0.45D;
    public static final double JUMP_IMPULSE = 0.24D;
    public static final int RESOLVE_BASE = 18;
    public static final int RESOLVE_CAP = 25;
    public static final double RESOLVE_THRESHOLD = 16.0D;
    public static final double RESOLVE_SLOPE = 0.2D;
    public static final double HEAVY_THRESHOLD = 18.0D;
    public static final int LAG_TICKS = 10;
    public static final int LAG_AMPLIFIER = 4;

    private WaterStillnessBalance() {
    }

    public static void declare() {
        SpecialBalance.publish(SpecialBalance.ticks(
                SpecialBalance.blocks(
                        SpecialBalance.blocks(
                                SpecialBalance.life(SpecialBalance.begin(DomainDefinition.STILLNESS_ID), LIFETIME_TICKS,
                                        "止水·息澜存续。打开时读取"),
                                BalanceKeys.RADIUS, RADIUS, "水平半径。落地时读取，之后用落下的盒子"),
                        BalanceKeys.BOX_HEIGHT, HEIGHT, "从脚底起的高度。跳起仍留在域内，超出才离开"),
                BalanceKeys.STILLNESS_TICKS, STILLNESS_TICKS, "域内停止主动位移后进入静守的刻数")
                .numberParameter(BalanceKeys.OPENING_MOMENTUM, RawDefault.literal(OPENING_MOMENTUM),
                        BalanceBound.inclusive(0.0D, 100.0D), BalanceUnit.WATER_MOMENTUM, "展开时一次扣除的水势")
                .numberParameter(BalanceKeys.POSITION_SLACK, RawDefault.literal(POSITION_SLACK),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "不计入主动位移的水平抖动")
                .numberParameter(BalanceKeys.ACTIVE_SPEED, RawDefault.literal(ACTIVE_SPEED),
                        BalanceBound.positiveSpeed(), BalanceUnit.BLOCKS_PER_TICK, "没有受击硬直时，超过这个水平速度视为位移术")
                .numberParameter(BalanceKeys.JUMP_IMPULSE, RawDefault.literal(JUMP_IMPULSE),
                        BalanceBound.positiveSpeed(), BalanceUnit.BLOCKS_PER_TICK, "离地当刻向上速度达到这个值视为跳跃")
                .integerParameter(BalanceKeys.RESOLVE_BASE, RawDefault.literal(RESOLVE_BASE),
                        BalanceBound.count(0.0D, 100.0D), BalanceUnit.WATER_MOMENTUM, "化解基础水势")
                .integerParameter(BalanceKeys.RESOLVE_CAP, RawDefault.literal(RESOLVE_CAP),
                        BalanceBound.count(0.0D, 100.0D), BalanceUnit.WATER_MOMENTUM, "单次化解水势上限")
                .numberParameter(BalanceKeys.RESOLVE_THRESHOLD, RawDefault.literal(RESOLVE_THRESHOLD),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "超过这一段原伤才加价")
                .numberParameter(BalanceKeys.RESOLVE_SLOPE, RawDefault.literal(RESOLVE_SLOPE),
                        BalanceBound.inclusive(0.0D, 5.0D), BalanceUnit.MULTIPLIER, "超出阈值的原伤换算水势的比例")
                .numberParameter(BalanceKeys.HEAVY_THRESHOLD, RawDefault.literal(HEAVY_THRESHOLD),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "近战原伤达到这个值才让普通攻击者迟滞")
                .integerParameter(BalanceKeys.LAG_TICKS, RawDefault.literal(LAG_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "近战重击迟滞时长")
                .integerParameter(BalanceKeys.LAG_AMPLIFIER, RawDefault.literal(LAG_AMPLIFIER),
                        BalanceBound.count(0.0D, 10.0D), BalanceUnit.COUNT, "迟滞缓慢的等级，4 约为四分之一移速"));
    }

    public static float openingMomentum() {
        return (float) SpecialBalance.number(DomainDefinition.STILLNESS_ID, BalanceKeys.OPENING_MOMENTUM, OPENING_MOMENTUM);
    }

    public static int stillnessTicks() {
        return Math.max(1, SpecialBalance.integer(DomainDefinition.STILLNESS_ID, BalanceKeys.STILLNESS_TICKS, STILLNESS_TICKS));
    }

    public static double positionSlack() {
        return Math.max(0.0D, SpecialBalance.number(DomainDefinition.STILLNESS_ID, BalanceKeys.POSITION_SLACK, POSITION_SLACK));
    }

    public static double activeSpeed() {
        return Math.max(0.0D, SpecialBalance.number(DomainDefinition.STILLNESS_ID, BalanceKeys.ACTIVE_SPEED, ACTIVE_SPEED));
    }

    public static double jumpImpulse() {
        return Math.max(0.0D, SpecialBalance.number(DomainDefinition.STILLNESS_ID, BalanceKeys.JUMP_IMPULSE, JUMP_IMPULSE));
    }

    public static int resolveBase() {
        return Math.max(0, SpecialBalance.integer(DomainDefinition.STILLNESS_ID, BalanceKeys.RESOLVE_BASE, RESOLVE_BASE));
    }

    public static int resolveCap() {
        return Math.max(0, SpecialBalance.integer(DomainDefinition.STILLNESS_ID, BalanceKeys.RESOLVE_CAP, RESOLVE_CAP));
    }

    public static double resolveThreshold() {
        return SpecialBalance.number(DomainDefinition.STILLNESS_ID, BalanceKeys.RESOLVE_THRESHOLD, RESOLVE_THRESHOLD);
    }

    public static double resolveSlope() {
        return Math.max(0.0D, SpecialBalance.number(DomainDefinition.STILLNESS_ID, BalanceKeys.RESOLVE_SLOPE, RESOLVE_SLOPE));
    }

    public static double heavyThreshold() {
        return SpecialBalance.number(DomainDefinition.STILLNESS_ID, BalanceKeys.HEAVY_THRESHOLD, HEAVY_THRESHOLD);
    }

    public static int lagTicks() {
        return Math.max(1, SpecialBalance.integer(DomainDefinition.STILLNESS_ID, BalanceKeys.LAG_TICKS, LAG_TICKS));
    }

    public static int lagAmplifier() {
        return Math.max(0, SpecialBalance.integer(DomainDefinition.STILLNESS_ID, BalanceKeys.LAG_AMPLIFIER, LAG_AMPLIFIER));
    }
}
