package com.bslx.XueXiMod.shu.technique.release.water.soak;

import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;

/** 浸润的潮湿和同目标间隔。释放冷却走标准冷却键。 */
public final class SoakMarkBalance {
    public static final String ADDED_WETNESS = "addedWetness";
    public static final String TARGET_INTERVAL_TICKS = "targetIntervalTicks";

    private SoakMarkBalance() {
    }

    public static void declare() {
        SpecialBalance.publish(SpecialBalance.begin(SoakMarkRelease.TECHNIQUE_ID)
                .integerParameter(ADDED_WETNESS, RawDefault.literal(SoakMarkRelease.ADDED_WETNESS),
                        BalanceBound.count(0.0D, 100.0D), BalanceUnit.COUNT, "浸润合格命中额外潮湿")
                .integerParameter(TARGET_INTERVAL_TICKS, RawDefault.literal(SoakMarkRelease.TARGET_INTERVAL_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "浸润对同一目标的触发间隔"));
    }

    public static int addedWetness() {
        return count(ADDED_WETNESS, SoakMarkRelease.ADDED_WETNESS);
    }

    public static int targetIntervalTicks() {
        return ticks(TARGET_INTERVAL_TICKS, SoakMarkRelease.TARGET_INTERVAL_TICKS);
    }

    private static int count(String parameterKey, int fallback) {
        int value = SpecialBalance.integer(SoakMarkRelease.TECHNIQUE_ID, parameterKey, fallback);
        return value < 0 ? fallback : value;
    }

    private static int ticks(String parameterKey, int fallback) {
        int value = SpecialBalance.integer(SoakMarkRelease.TECHNIQUE_ID, parameterKey, fallback);
        return value < 1 ? fallback : value;
    }
}
