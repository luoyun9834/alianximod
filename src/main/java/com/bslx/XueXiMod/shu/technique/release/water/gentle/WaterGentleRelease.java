package com.bslx.XueXiMod.shu.technique.release.water.gentle;

import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantmentSnapshot;
import com.bslx.XueXiMod.shu.technique.release.ReleaseInput;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.WaterReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalEffect;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalResult;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * 若水。凡胎水属性开窗，窗口内首个合格近战或单体弹射物优先承接。
 * 正式水形和角色动作未制作，这里只用开窗占位。
 */
public final class WaterGentleRelease implements ConditionalEffect {
    public static final String TECHNIQUE_ID = "water_gentle";
    public static final int MANA_COST = 12;
    public static final int COOLDOWN_TICKS = 100;
    public static final int WINDOW_TICKS = 12;
    public static final float PARRY_MOMENTUM = 15.0F;
    public static final double ARC_WIDTH = 2.8D;
    public static final double ARC_RANGE = 6.0D;
    public static final int ARC_WETNESS = 15;
    public static final float EXPIRE_MOMENTUM = 8.0F;
    public static final double RIPPLE_RADIUS = 3.5D;
    public static final int RIPPLE_WETNESS = 8;

    public static final WaterGentleRelease INSTANCE = new WaterGentleRelease();

    private WaterGentleRelease() {
    }

    public static void register() {
        WaterReleaseDefinition definition = WaterReleaseDefinition.conditional(
                TECHNIQUE_ID, MANA_COST, INSTANCE);
        Technique technique = new Technique(TECHNIQUE_ID, "若水", TechniqueType.MAGIC, 0.0F, COOLDOWN_TICKS, 20,
                "短时间迎击一次近战或单体弹射物，减伤后朝来袭方向反击",
                0, ShuAttribute.WATER, 0.0F);
        TechniqueManager.register(technique);
        ReleaseRegistry.register(definition);
        WaterGentleClaim.register();
    }

    public static void declareBalance() {
        WaterGentleBalance.declare();
    }

    @Override
    public boolean copiesCoalesce() {
        return true;
    }

    @Override
    public ConditionalResult attempt(ServerPlayer caster, UUID operationId, EnchantmentSnapshot contact,
                                     ReleaseInput input) {
        if (caster == null || !caster.isAlive()) {
            return ConditionalResult.rejected("施法者已经离开");
        }
        WaterGentleWindow.open(caster);
        return ConditionalResult.committed();
    }
}
