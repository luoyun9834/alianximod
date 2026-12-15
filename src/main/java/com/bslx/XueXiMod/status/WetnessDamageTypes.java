package com.bslx.XueXiMod.status;

import com.bslx.XueXiMod.XueXiMod;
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

/** 潮湿反应与四级窒息的中性伤害类型。不读炉心，也不标成水、火或雷。 */
public final class WetnessDamageTypes {
    public static final ResourceKey<DamageType> STEAM_SCALD = key("wetness_steam_scald");
    public static final ResourceKey<DamageType> CONDUCT = key("wetness_conduct");
    public static final ResourceKey<DamageType> SUFFOCATION = key("wetness_suffocation");

    private static final Logger LOGGER = LogUtils.getLogger();

    private WetnessDamageTypes() {
    }

    public static boolean matchesReaction(DamageSource source) {
        return source != null && (source.is(STEAM_SCALD) || source.is(CONDUCT) || source.is(SUFFOCATION));
    }

    /** 有攻击者时记在伤害源上；没有在线攻击者时保持无来源。 */
    public static DamageSource source(ServerLevel level, ResourceKey<DamageType> type, LivingEntity attacker) {
        Registry<DamageType> registry = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        Holder<DamageType> holder = registry.getHolderOrThrow(type);
        if (attacker == null) {
            return new DamageSource(holder);
        }
        return new DamageSource(holder, attacker);
    }

    public static boolean strike(LivingEntity target, LivingEntity attacker, ResourceKey<DamageType> type, float amount) {
        if (target == null || target.level().isClientSide() || !target.isAlive() || target.isRemoved()) {
            return false;
        }
        if (!Float.isFinite(amount) || amount <= 0.0F || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        try {
            return target.hurt(source(level, type, attacker), amount);
        } catch (RuntimeException failure) {
            LOGGER.error("wetness reaction strike failed for {}", target.getUUID(), failure);
            return false;
        }
    }

    public static ServerPlayer findAttacker(ServerLevel level, UUID attackerId) {
        if (level == null || attackerId == null || level.getServer() == null) {
            return null;
        }
        return level.getServer().getPlayerList().getPlayer(attackerId);
    }

    private static ResourceKey<DamageType> key(String path) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(XueXiMod.MOD_ID, path));
    }
}
