package com.bslx.XueXiMod.shu.technique.release.prison;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.conditional.WaterPrisonEffect;
import com.bslx.XueXiMod.shu.technique.release.fire.ElementDamageScope;
import com.bslx.XueXiMod.training.TrainingDamage;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

import java.util.UUID;

/** 水牢环境伤害。没有攻击者，不走虚空，也不绕过无敌帧。 */
public final class PrisonPressure {
    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            new ResourceLocation(XueXiMod.MOD_ID, "water_prison_pressure"));
    public static final float AMOUNT = 4.0F;
    public static final int INTERVAL_TICKS = 20;

    private static final Logger LOGGER = LogUtils.getLogger();

    private PrisonPressure() {
    }

    /** 这一下是否属于水牢环境伤害。 */
    public static boolean matches(DamageSource source) {
        return source != null && source.is(TYPE);
    }

    /** 读取当前配置的脉冲间隔。没有覆盖时用固定间隔。 */
    public static int intervalTicks() {
        return SpecialBalance.integer(WaterPrisonEffect.TECHNIQUE_ID, BalanceKeys.PRESSURE_INTERVAL_TICKS, INTERVAL_TICKS);
    }

    /** 对活着的服务端目标打一次环境伤害。失败只记日志，不结束牢、不退款。 */
    public static void pulse(LivingEntity target) {
        pulse(target, null, null, null, 0L);
    }

    /**
     * 主动水牢的环境压强。施术者只记在份额里，伤害源仍无攻击者。
     * 缺少根、牢宿主或正数金额时仍打原伤，不补记账。
     */
    public static void pulse(LivingEntity target, UUID casterId, UUID rootCastId, UUID prisonId, long roundIndex) {
        if (target == null || target.level().isClientSide() || !target.isAlive()) {
            return;
        }
        try {
            DamageSource source = source(target.level());
            float amount = SpecialBalance.contributed(WaterPrisonEffect.TECHNIQUE_ID, AMOUNT);
            boolean attributable = casterId != null && rootCastId != null && prisonId != null
                    && Float.isFinite(amount) && amount > 0.0F;
            UUID reportCast = attributable
                    ? TrainingDamage.round(rootCastId, prisonId, roundIndex)
                    : null;
            TrainingDamage.Part part = attributable
                    ? new TrainingDamage.Part(casterId, reportCast, WaterPrisonEffect.TECHNIQUE_ID, "water", amount)
                    : null;
            ElementDamageScope.ElementArm water = ElementDamageScope.armWater();
            ElementDamageScope.Boundary boundary = ElementDamageScope.mark();
            try {
            if (target instanceof EnderDragon dragon && dragon.head != null) {
                hurt(dragon.head, source, amount, part);
                return;
            }
            hurt(target, source, amount, part);
            } finally {
                ElementDamageScope.restore(boundary);
                ElementDamageScope.disarm(water);
            }
        } catch (RuntimeException failure) {
            LOGGER.error("water prison pressure pulse failed for {}", target.getUUID(), failure);
        }
    }

    private static void hurt(Entity target, DamageSource source, float amount, TrainingDamage.Part part) {
        if (part != null && target instanceof LivingEntity living) {
            TrainingDamage.hurt(living, source, amount, part);
            return;
        }
        target.hurt(source, amount);
    }

    private static DamageSource source(Level level) {
        Registry<DamageType> registry = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        return new DamageSource(registry.getHolderOrThrow(TYPE));
    }
}
