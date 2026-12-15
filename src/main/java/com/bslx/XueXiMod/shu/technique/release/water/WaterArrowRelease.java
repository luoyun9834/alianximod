package com.bslx.XueXiMod.shu.technique.release.water;

import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.TechniqueEffectRegistry;
import com.bslx.XueXiMod.shu.technique.effects.WaterFormEffect;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.Trajectory;
import com.bslx.XueXiMod.shu.technique.release.WaterReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;

/**
 * 水矢。直线水伤命中体，复用现有水形，同一轮释放只额外回一次水势。
 */
public final class WaterArrowRelease {
    public static final String TECHNIQUE_ID = "water_arrow";
    public static final int DAMAGE = 5;
    public static final int COOLDOWN_TICKS = 15;
    public static final int MANA_COST = 10;
    public static final int WETNESS = 18;
    public static final String PIERCE_WETNESS = "pierceWetness";
    public static final int PIERCE_WETNESS_DEFAULT = 5;
    public static final String PIERCE_MOMENTUM = "pierceMomentum";
    public static final float PIERCE_MOMENTUM_DEFAULT = 2.0F;
    public static final int LIFETIME_TICKS = 20;
    public static final float SPEED = 1.2F;
    public static final float THICKNESS = 0.2F;
    public static final float MOMENTUM_REFUND = 3.0F;

    private WaterArrowRelease() {
    }

    public static void register() {
        WaterReleaseDefinition definition = WaterReleaseDefinition.shot(
                        TECHNIQUE_ID, Trajectory.STRAIGHT, LIFETIME_TICKS, SPEED, THICKNESS)
                .wetness(WETNESS)
                .releaseMomentumRefund(MOMENTUM_REFUND);
        Technique technique = new Technique(TECHNIQUE_ID, "水矢", TechniqueType.MAGIC, DAMAGE, COOLDOWN_TICKS, 20,
                "直线水矢。命中造成水伤并施加潮湿，同一轮释放额外回一次水势",
                0, ShuAttribute.WATER, SPEED);
        TechniqueManager.register(technique);
        ReleaseRegistry.register(definition);
        TechniqueEffectRegistry.register(TECHNIQUE_ID, new WaterArrowEffect());
    }

    /**
     * 标准伤害、法力和冷却由公共封存补齐。这里声明寿命、速度、厚度和一次性回势。
     * 回势数值在命中时读配置，不在结算里写死。
     */
    public static void declareBalance() {
        SpecialBalance.publish(SpecialBalance.blocks(
                SpecialBalance.speed(
                        SpecialBalance.life(SpecialBalance.begin(TECHNIQUE_ID), LIFETIME_TICKS, "水矢寿命"),
                        SPEED, "水矢速度"),
                BalanceKeys.THICKNESS, THICKNESS, "水矢厚度")
                .numberParameter(BalanceKeys.RELEASE_MOMENTUM_REFUND, RawDefault.literal(MOMENTUM_REFUND),
                        BalanceBound.inclusive(0.0D, 100.0D), BalanceUnit.WATER_MOMENTUM,
                        "本次释放第一次正伤只回一次的水势")
                .integerParameter(PIERCE_WETNESS, RawDefault.literal(PIERCE_WETNESS_DEFAULT),
                        BalanceBound.count(0.0D, 100.0D), BalanceUnit.COUNT,
                        "水矢穿过水幕或水领域后，实际命中额外施加的潮湿")
                .numberParameter(PIERCE_MOMENTUM, RawDefault.literal(PIERCE_MOMENTUM_DEFAULT),
                        BalanceBound.inclusive(0.0D, 100.0D), BalanceUnit.WATER_MOMENTUM,
                        "水矢穿过水幕或水领域后，同一次施放最多领取一次的额外水势"));
    }

    public static int pierceWetness() {
        return SpecialBalance.integer(TECHNIQUE_ID, PIERCE_WETNESS, PIERCE_WETNESS_DEFAULT);
    }

    public static float pierceMomentum() {
        return SpecialBalance.decimal(TECHNIQUE_ID, PIERCE_MOMENTUM, PIERCE_MOMENTUM_DEFAULT);
    }
}
