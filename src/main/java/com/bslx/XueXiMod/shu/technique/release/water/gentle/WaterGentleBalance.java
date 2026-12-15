package com.bslx.XueXiMod.shu.technique.release.water.gentle;

import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;

/**
 * 若水的可调数值。标准法力和冷却由公共封存补齐，这里只声明真实消费者。
 */
public final class WaterGentleBalance {
    public static final String WINDOW_TICKS = "windowTicks";
    public static final String SOFT_CAP = "softCapDamage";
    public static final String BELOW_CAP_KEEP = "belowCapKeepRatio";
    public static final String ABOVE_CAP_KEEP = "aboveCapKeepRatio";
    public static final String COUNTER_RATIO = "counterRatio";
    public static final String COUNTER_FLAT = "counterFlatDamage";
    public static final String PARRY_MOMENTUM = "parryMomentum";
    public static final String ARC_WIDTH = "arcWidth";
    public static final String ARC_RANGE = "arcRange";
    public static final String ARC_WETNESS = "arcWetness";
    public static final String EXPIRE_MOMENTUM = "expireMomentum";
    public static final String RIPPLE_RADIUS = "rippleRadius";
    public static final String RIPPLE_WETNESS = "rippleWetness";

    private WaterGentleBalance() {
    }

    public static void declare() {
        SpecialBalance.publish(SpecialBalance.begin(WaterGentleRelease.TECHNIQUE_ID)
                .integerParameter(WINDOW_TICKS, RawDefault.literal(WaterGentleRelease.WINDOW_TICKS),
                        BalanceBound.count(1.0D, 200.0D), BalanceUnit.TICKS, "若水开窗时长")
                .numberParameter(SOFT_CAP, RawDefault.literal(WaterGentleMath.SOFT_CAP),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "若水分段减伤阈值")
                .numberParameter(BELOW_CAP_KEEP, RawDefault.literal(WaterGentleMath.BELOW_KEEP),
                        BalanceBound.inclusive(0.0D, 1.0D), BalanceUnit.RATIO, "阈值内自承比例")
                .numberParameter(ABOVE_CAP_KEEP, RawDefault.literal(WaterGentleMath.ABOVE_KEEP),
                        BalanceBound.inclusive(0.0D, 1.0D), BalanceUnit.RATIO, "超出阈值后的自承比例")
                .numberParameter(COUNTER_RATIO, RawDefault.literal(WaterGentleMath.COUNTER_RATIO),
                        BalanceBound.inclusive(0.0D, 10.0D), BalanceUnit.RATIO, "反击按来袭伤害计的比例")
                .numberParameter(COUNTER_FLAT, RawDefault.literal(WaterGentleMath.COUNTER_FLAT),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "反击基础水伤的固定加值")
                .numberParameter(PARRY_MOMENTUM, RawDefault.literal(WaterGentleRelease.PARRY_MOMENTUM),
                        BalanceBound.inclusive(0.0D, 100.0D), BalanceUnit.WATER_MOMENTUM, "弹反成功回水势")
                .numberParameter(ARC_WIDTH, RawDefault.literal(WaterGentleRelease.ARC_WIDTH),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "穿透水弧宽度")
                .numberParameter(ARC_RANGE, RawDefault.literal(WaterGentleRelease.ARC_RANGE),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "穿透水弧射程")
                .integerParameter(ARC_WETNESS, RawDefault.literal(WaterGentleRelease.ARC_WETNESS),
                        BalanceBound.count(0.0D, 100.0D), BalanceUnit.COUNT, "水弧命中潮湿")
                .numberParameter(EXPIRE_MOMENTUM, RawDefault.literal(WaterGentleRelease.EXPIRE_MOMENTUM),
                        BalanceBound.inclusive(0.0D, 100.0D), BalanceUnit.WATER_MOMENTUM, "到期未弹反回水势")
                .numberParameter(RIPPLE_RADIUS, RawDefault.literal(WaterGentleRelease.RIPPLE_RADIUS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "到期轻波半径")
                .integerParameter(RIPPLE_WETNESS, RawDefault.literal(WaterGentleRelease.RIPPLE_WETNESS),
                        BalanceBound.count(0.0D, 100.0D), BalanceUnit.COUNT, "到期轻波潮湿"));
    }

    public static int windowTicks() {
        int ticks = SpecialBalance.integer(WaterGentleRelease.TECHNIQUE_ID, WINDOW_TICKS,
                WaterGentleRelease.WINDOW_TICKS);
        return ticks < 1 ? WaterGentleRelease.WINDOW_TICKS : ticks;
    }

    public static float softCap() {
        return finite(SpecialBalance.decimal(WaterGentleRelease.TECHNIQUE_ID, SOFT_CAP, WaterGentleMath.SOFT_CAP),
                WaterGentleMath.SOFT_CAP);
    }

    public static float belowKeep() {
        return ratio(BELOW_CAP_KEEP, WaterGentleMath.BELOW_KEEP);
    }

    public static float aboveKeep() {
        return ratio(ABOVE_CAP_KEEP, WaterGentleMath.ABOVE_KEEP);
    }

    public static float counterRatio() {
        float ratio = SpecialBalance.decimal(WaterGentleRelease.TECHNIQUE_ID, COUNTER_RATIO,
                WaterGentleMath.COUNTER_RATIO);
        return Float.isFinite(ratio) && ratio >= 0.0F ? ratio : WaterGentleMath.COUNTER_RATIO;
    }

    public static float counterFlat() {
        return finite(SpecialBalance.decimal(WaterGentleRelease.TECHNIQUE_ID, COUNTER_FLAT,
                WaterGentleMath.COUNTER_FLAT), WaterGentleMath.COUNTER_FLAT);
    }

    public static float parryMomentum() {
        return finite(SpecialBalance.decimal(WaterGentleRelease.TECHNIQUE_ID, PARRY_MOMENTUM,
                WaterGentleRelease.PARRY_MOMENTUM), WaterGentleRelease.PARRY_MOMENTUM);
    }

    public static double arcWidth() {
        return positive(SpecialBalance.number(WaterGentleRelease.TECHNIQUE_ID, ARC_WIDTH,
                WaterGentleRelease.ARC_WIDTH), WaterGentleRelease.ARC_WIDTH);
    }

    public static double arcRange() {
        return positive(SpecialBalance.number(WaterGentleRelease.TECHNIQUE_ID, ARC_RANGE,
                WaterGentleRelease.ARC_RANGE), WaterGentleRelease.ARC_RANGE);
    }

    public static int arcWetness() {
        return count(ARC_WETNESS, WaterGentleRelease.ARC_WETNESS);
    }

    public static float expireMomentum() {
        return finite(SpecialBalance.decimal(WaterGentleRelease.TECHNIQUE_ID, EXPIRE_MOMENTUM,
                WaterGentleRelease.EXPIRE_MOMENTUM), WaterGentleRelease.EXPIRE_MOMENTUM);
    }

    public static double rippleRadius() {
        return positive(SpecialBalance.number(WaterGentleRelease.TECHNIQUE_ID, RIPPLE_RADIUS,
                WaterGentleRelease.RIPPLE_RADIUS), WaterGentleRelease.RIPPLE_RADIUS);
    }

    public static int rippleWetness() {
        return count(RIPPLE_WETNESS, WaterGentleRelease.RIPPLE_WETNESS);
    }

    private static float ratio(String key, float fallback) {
        float ratio = SpecialBalance.decimal(WaterGentleRelease.TECHNIQUE_ID, key, fallback);
        if (!Float.isFinite(ratio) || ratio < 0.0F || ratio > 1.0F) {
            return fallback;
        }
        return ratio;
    }

    private static float finite(float value, float fallback) {
        return Float.isFinite(value) && value >= 0.0F ? value : fallback;
    }

    private static double positive(double value, double fallback) {
        return Double.isFinite(value) && value > 0.0D ? value : fallback;
    }

    private static int count(String key, int fallback) {
        int value = SpecialBalance.integer(WaterGentleRelease.TECHNIQUE_ID, key, fallback);
        return value < 0 ? fallback : value;
    }
}
