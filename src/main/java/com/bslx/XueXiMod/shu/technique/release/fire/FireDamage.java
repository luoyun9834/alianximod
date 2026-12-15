package com.bslx.XueXiMod.shu.technique.release.fire;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.training.TrainingDamage;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * 资源火伤。正数金额只调用一次 hurt，不改无敌时间，也不点燃目标。
 * 已结算的 0 在目标和伤害类型都成立时记为命中，不再调用 hurt。
 */
public final class FireDamage {
    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            new ResourceLocation(XueXiMod.MOD_ID, FireChannels.FIRE_PATH));

    private static final Logger LOGGER = LogUtils.getLogger();

    private FireDamage() {
    }

    public static boolean matches(DamageSource source) {
        return source != null && source.is(TYPE);
    }

    public static boolean strikeOnce(LivingEntity target, UUID casterId, double damage, double fireBase,
                                     boolean furnaceSettled) {
        return deliver(target, casterId, damage, fireBase, furnaceSettled, null);
    }

    /**
     * 主动术式的本体火伤。根、术式或正数本体份缺失时仍打原伤害，但不补记账。
     * 周期段用已捕获的根、宿主和轮次派生稳定身份，不在命中现场新造根。
     */
    public static boolean strikeAttributed(LivingEntity target, UUID casterId, double damage, double fireBase,
                                           boolean furnaceSettled, UUID rootCastId, String techniqueId,
                                           float directAmount, UUID hostId, long roundIndex) {
        if (rootCastId == null || techniqueId == null || techniqueId.isBlank()
                || !Float.isFinite(directAmount) || directAmount <= 0.0F || casterId == null) {
            return deliver(target, casterId, damage, fireBase, furnaceSettled, null);
        }
        UUID reportCast = TrainingDamage.round(rootCastId, hostId == null ? casterId : hostId, roundIndex);
        return attribute(target, casterId, damage, fireBase, furnaceSettled, reportCast, techniqueId, directAmount);
    }

    /** 同一次主动招式的单段。直接使用施放根，不按宿主或轮次派生态。 */
    public static boolean strikeDirect(LivingEntity target, UUID casterId, double damage, double fireBase,
                                       boolean furnaceSettled, UUID rootCastId, String techniqueId,
                                       float directAmount) {
        return attribute(target, casterId, damage, fireBase, furnaceSettled, rootCastId, techniqueId, directAmount);
    }

    private static boolean attribute(LivingEntity target, UUID casterId, double damage, double fireBase,
                                     boolean furnaceSettled, UUID reportCastId, String techniqueId,
                                     float directAmount) {
        if (reportCastId == null || casterId == null || techniqueId == null || techniqueId.isBlank()
                || !Float.isFinite(directAmount) || directAmount <= 0.0F) {
            return deliver(target, casterId, damage, fireBase, furnaceSettled, null);
        }
        TrainingDamage.Part part = new TrainingDamage.Part(
                casterId, reportCastId, techniqueId, "fire", directAmount);
        return deliver(target, casterId, damage, fireBase, furnaceSettled, part);
    }

    private static boolean deliver(LivingEntity target, UUID casterId, double damage, double fireBase,
                                   boolean furnaceSettled, TrainingDamage.Part part) {
        if (target == null || target.level().isClientSide() || !target.isAlive() || target.isRemoved()) {
            return false;
        }
        if (!(target.level() instanceof ServerLevel serverLevel) || !FireLayer.acceptableSettled(damage)) {
            return false;
        }
        float amount = (float) damage;
        if (!Float.isFinite(amount) || amount < 0.0f) {
            return false;
        }
        DamageSource source;
        try {
            source = source(serverLevel, casterId);
        } catch (RuntimeException failure) {
            LOGGER.error("fire resource strike failed for {}", target.getUUID(), failure);
            return false;
        }
        if (amount == 0.0f) {
            return true;
        }
        ElementDamageScope.ElementArm arm = ElementDamageScope.armFire(casterId, fireBase, furnaceSettled);
        ElementDamageScope.Boundary boundary = ElementDamageScope.mark();
        try {
            if (part == null) {
                return target.hurt(source, amount);
            }
            return TrainingDamage.hurt(target, source, amount, part);
        } catch (RuntimeException failure) {
            LOGGER.error("fire resource strike failed for {}", target.getUUID(), failure);
            return false;
        } finally {
            ElementDamageScope.restore(boundary);
            ElementDamageScope.disarm(arm);
        }
    }

    private static DamageSource source(ServerLevel serverLevel, UUID casterId) {
        Registry<DamageType> registry = serverLevel.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        Holder<DamageType> holder = registry.getHolderOrThrow(TYPE);
        ServerPlayer caster = OnlineCaster.find(serverLevel, casterId);
        if (caster == null) {
            return new DamageSource(holder);
        }
        return new DamageSource(holder, caster);
    }
}
