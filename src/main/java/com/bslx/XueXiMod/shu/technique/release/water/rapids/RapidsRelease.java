package com.bslx.XueXiMod.shu.technique.release.water.rapids;

import com.bslx.XueXiMod.shu.ElementReaction;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.technique.EnchantmentAccumulator;
import com.bslx.XueXiMod.shu.technique.EnchantmentDefinition;
import com.bslx.XueXiMod.shu.technique.EnchantmentRegistry;

/**
 * 激流，别名暗涌。消耗水势换可防御基础水伤的通用附魔。
 * 水波占位跟随宿主，本身不施湿、不触发反应，附加伤不产势。
 */
public final class RapidsRelease {
    public static final String TECHNIQUE_ID = "water_rapids";
    public static final int MANA_COST = 8;
    public static final int COOLDOWN_TICKS = 40;
    public static final float MOMENTUM_COST = 8.0F;
    public static final int TRIGGER_INTERVAL_TICKS = 20;
    public static final float LOW_TIER_DAMAGE = 3.0F;
    public static final float MID_TIER_DAMAGE = 5.0F;
    public static final float HIGH_TIER_DAMAGE = 7.0F;
    public static final float LOW_TIER_UPPER = 50.0F;
    public static final float MID_TIER_UPPER = 80.0F;

    private RapidsRelease() {
    }

    public static void register() {
        Technique technique = new Technique(TECHNIQUE_ID, "激流", TechniqueType.UNIVERSAL, 0.0F, COOLDOWN_TICKS, 20,
                "消耗水势，为下一次合格命中附加基础水伤",
                0, ShuAttribute.WATER, 1.0F, true);
        TechniqueManager.register(technique);
        EnchantmentRegistry.register(new RapidsDefinition());
    }

    public static void declareBalance() {
        RapidsBalance.declare();
    }

    private static final class RapidsDefinition implements EnchantmentDefinition {
        @Override
        public String id() {
            return TECHNIQUE_ID;
        }

        @Override
        public ShuAttribute element() {
            return ShuAttribute.WATER;
        }

        @Override
        public EnchantmentAccumulator createAccumulator() {
            return new EnchantmentAccumulator(TECHNIQUE_ID, 0, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public EnchantmentAccumulator fold(ElementReaction reaction, EnchantmentAccumulator current) {
            EnchantmentAccumulator base = current != null ? current : createAccumulator();
            return new EnchantmentAccumulator(base.effectId(), base.layers() + 1, base.radiusBase(), base.durationBase(),
                    1.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public int magicDamage(ElementReaction reaction) {
            return 0;
        }

        @Override
        public int explicitManaCost() {
            return MANA_COST;
        }
    }
}
