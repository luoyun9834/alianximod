package com.bslx.XueXiMod.shu.technique.release.chain;

import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;

/** 只声明贯穿链真正读取的四把键。缺键时读取口回代码默认。 */
public final class ChainModifierBalance {
    private ChainModifierBalance() {
    }

    public static void declareSpecials() {
        SpecialBalance.publish(SpecialBalance.begin(ChainModifierPlan.SEQUENTIAL_ID)
                .numberParameter(ChainModifierPlan.SEQUENTIAL_STEP_KEY,
                        RawDefault.literal(ChainModifierPlan.DEFAULT_SEQUENTIAL_STEP),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "递势每级加到原始基础伤害的数值")
                .integerParameter(ChainModifierPlan.SEQUENTIAL_CAP_KEY,
                        RawDefault.literal(ChainModifierPlan.DEFAULT_SEQUENTIAL_CAP),
                        BalanceBound.count(0.0D, 4.0D), BalanceUnit.COUNT, "递势最多累加的级数"));
        SpecialBalance.publish(SpecialBalance.begin(ChainModifierPlan.GUIDED_ID)
                .integerParameter(ChainModifierPlan.GUIDED_OPENING_KEY,
                        RawDefault.literal(ChainModifierPlan.DEFAULT_GUIDED_OPENING_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "引导首发距离开组的刻数")
                .integerParameter(ChainModifierPlan.GUIDED_INTERVAL_KEY,
                        RawDefault.literal(ChainModifierPlan.DEFAULT_GUIDED_INTERVAL_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "引导上一发实际提交后的间隔"));
    }
}
