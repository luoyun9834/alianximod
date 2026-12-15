package com.bslx.XueXiMod.shu.technique.release.water.soak;

import com.bslx.XueXiMod.shu.ElementReaction;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.technique.EnchantmentAccumulator;
import com.bslx.XueXiMod.shu.technique.EnchantmentDefinition;
import com.bslx.XueXiMod.shu.technique.EnchantmentRegistry;

/**
 * 浸润。消耗型附魔，合格命中额外施潮湿。
 * 水波占位由宿主提供，本身不新增伤害、反应或水势。
 */
public final class SoakMarkRelease {
    public static final String TECHNIQUE_ID = "soak_mark";
    public static final int COOLDOWN_TICKS = 40;
    public static final int ADDED_WETNESS = 12;
    public static final int TARGET_INTERVAL_TICKS = 40;

    private SoakMarkRelease() {
    }

    public static void register() {
        Technique technique = new Technique(TECHNIQUE_ID, "浸润", TechniqueType.UNIVERSAL, 0.0F, COOLDOWN_TICKS, 20,
                "冷却 2 秒，附加后对同一目标每 2 秒最多触发一次",
                0, ShuAttribute.WATER, 1.0F, true);
        TechniqueManager.register(technique);
        EnchantmentRegistry.register(new SoakDefinition());
    }

    public static void declareBalance() {
        SoakMarkBalance.declare();
    }

    private static final class SoakDefinition implements EnchantmentDefinition {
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
    }
}
