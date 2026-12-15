package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.enchant.TideMarkDamageScope;
import com.bslx.XueXiMod.shu.technique.enchant.TideMarkSuccess;
import com.bslx.XueXiMod.shu.technique.release.fire.ElementDamageScope;
import com.bslx.XueXiMod.status.WetnessState;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** 直接来源是攻击实体，造成者是道长。潮印只兑现一次正伤。 */
public final class DaozhangDamage {
    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "daozhang_spell"));

    private DaozhangDamage() {
    }

    public static DamageSource source(ServerLevel level, Entity projectile, Entity daozhang) {
        Holder<DamageType> type = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(TYPE);
        return new DamageSource(type, projectile, daozhang);
    }

    /**
     * 命中前已由调用方确认目标仍可伤害。
     * 返回值只表示原版是否接受这次伤害。确认的正伤由实际伤害和潮印各自补水势。
     */
    public static boolean hit(ServerLevel level, Entity direct, DaozhangEntity caster, LivingEntity target, float baseDamage) {
        return hit(level, direct, caster, target, baseDamage, false);
    }

    /**
     * 命中前已由调用方确认目标仍可伤害。
     * 只有水幕和水体把 {@code waterMarked} 设为真；符咒和火术保持原伤害。
     */
    public static boolean hit(ServerLevel level, Entity direct, DaozhangEntity caster, LivingEntity target,
                              float baseDamage, boolean waterMarked) {
        if (level == null || direct == null || caster == null || target == null || !(baseDamage > 0.0F)) {
            return false;
        }
        float amount = baseDamage;
        boolean armed = caster.tideMarkReady() && caster.ownsTideMark(direct.getUUID());
        if (armed) {
            amount += caster.castSnapshot().tideDamage();
        }
        TideMarkDamageScope.Token token = TideMarkDamageScope.watch(
                target, caster, TideMarkSuccess.NONE);
        ElementDamageScope.ElementArm water = waterMarked ? ElementDamageScope.armWater() : null;
        ElementDamageScope.Boundary boundary = waterMarked ? ElementDamageScope.mark() : null;
        boolean accepted;
        try {
            accepted = target.hurt(source(level, direct, caster), amount);
        } finally {
            if (waterMarked) {
                ElementDamageScope.restore(boundary);
                ElementDamageScope.disarm(water);
            }
        }
        TideMarkDamageScope.Reading reading = TideMarkDamageScope.finishReading(token, accepted);
        boolean positive = accepted && reading.accepted() && reading.amount() > 0.0F && !reading.canceled();
        if (positive) {
            DaozhangWaterArts.grantMomentum(caster, reading.amount());
        }
        if (armed && positive && caster.claimTideMark()) {
            if (target.isAlive() && caster.castSnapshot().tideWetness() > 0) {
                WetnessState.grant(target, caster.castSnapshot().tideWetness());
            }
            DaozhangWaterArts.grantMomentum(caster, caster.castSnapshot().tideMomentum());
        }
        return accepted;
    }

    /** 成功生成攻击之后、第一次命中之前调用。没有武装时什么都不做。 */
    public static void bindTideMark(DaozhangEntity caster, Entity direct) {
        if (caster == null || direct == null || !caster.tideMarkReady()) {
            return;
        }
        caster.bindTideMark(direct.getUUID());
    }
}
