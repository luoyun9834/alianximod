package com.bslx.XueXiMod.shu.technique.release.water.rapids;

import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;

/** 激流的水势、档位伤和施术者共享触发间隔。法力与释放冷却走标准键。 */
public final class RapidsBalance {
    public static final String MOMENTUM_COST = "momentumCost";
    public static final String TRIGGER_INTERVAL_TICKS = "triggerIntervalTicks";
    public static final String LOW_TIER_DAMAGE = "lowTierDamage";
    public static final String MID_TIER_DAMAGE = "midTierDamage";
    public static final String HIGH_TIER_DAMAGE = "highTierDamage";
    public static final String LOW_TIER_UPPER = "lowTierUpperMomentum";
    public static final String MID_TIER_UPPER = "midTierUpperMomentum";

    private RapidsBalance() {
    }

    public static void declare() {
        SpecialBalance.publish(SpecialBalance.begin(RapidsRelease.TECHNIQUE_ID)
                .numberParameter(MOMENTUM_COST, RawDefault.literal(RapidsRelease.MOMENTUM_COST),
                        BalanceBound.inclusive(0.0D, 100.0D), BalanceUnit.WATER_MOMENTUM, "激流单次触发水势")
                .integerParameter(TRIGGER_INTERVAL_TICKS, RawDefault.literal(RapidsRelease.TRIGGER_INTERVAL_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "激流施术者共享触发间隔")
                .numberParameter(LOW_TIER_DAMAGE, RawDefault.literal(RapidsRelease.LOW_TIER_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "激流低档附加基础水伤")
                .numberParameter(MID_TIER_DAMAGE, RawDefault.literal(RapidsRelease.MID_TIER_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "激流中档附加基础水伤")
                .numberParameter(HIGH_TIER_DAMAGE, RawDefault.literal(RapidsRelease.HIGH_TIER_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "激流高档附加基础水伤")
                .numberParameter(LOW_TIER_UPPER, RawDefault.literal(RapidsRelease.LOW_TIER_UPPER),
                        BalanceBound.inclusive(0.0D, 100.0D), BalanceUnit.WATER_MOMENTUM, "激流低档上界，不含该值")
                .numberParameter(MID_TIER_UPPER, RawDefault.literal(RapidsRelease.MID_TIER_UPPER),
                        BalanceBound.inclusive(0.0D, 100.0D), BalanceUnit.WATER_MOMENTUM, "激流中档上界，不含该值"));
    }

    public static float momentumCost() {
        return finite(MOMENTUM_COST, RapidsRelease.MOMENTUM_COST);
    }

    public static int triggerIntervalTicks() {
        int ticks = SpecialBalance.integer(RapidsRelease.TECHNIQUE_ID, TRIGGER_INTERVAL_TICKS,
                RapidsRelease.TRIGGER_INTERVAL_TICKS);
        return ticks < 1 ? RapidsRelease.TRIGGER_INTERVAL_TICKS : ticks;
    }

    public static float damageFor(float momentumBeforeCost) {
        if (!Float.isFinite(momentumBeforeCost)) {
            return 0.0F;
        }
        float cost = momentumCost();
        if (!(momentumBeforeCost >= cost)) {
            return 0.0F;
        }
        float lowUpper = finite(LOW_TIER_UPPER, RapidsRelease.LOW_TIER_UPPER);
        float midUpper = finite(MID_TIER_UPPER, RapidsRelease.MID_TIER_UPPER);
        if (momentumBeforeCost < lowUpper) {
            return finite(LOW_TIER_DAMAGE, RapidsRelease.LOW_TIER_DAMAGE);
        }
        if (momentumBeforeCost < midUpper) {
            return finite(MID_TIER_DAMAGE, RapidsRelease.MID_TIER_DAMAGE);
        }
        return finite(HIGH_TIER_DAMAGE, RapidsRelease.HIGH_TIER_DAMAGE);
    }

    private static float finite(String parameterKey, float fallback) {
        float value = SpecialBalance.decimal(RapidsRelease.TECHNIQUE_ID, parameterKey, fallback);
        return Float.isFinite(value) && value >= 0.0F ? value : fallback;
    }
}
