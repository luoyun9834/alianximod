package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.shu.technique.release.deflection.MomentumPurse;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

/** 道长基础水术对战斗 AI 的入口。潮印、浪和三剑不在这里。 */
public final class DaozhangWaterArts {
    private DaozhangWaterArts() {
    }

    public static boolean curtainCanCast(DaozhangEntity caster, LivingEntity target) {
        return DaozhangWaterCurtain.canCast(caster, target);
    }

    public static boolean curtainCast(DaozhangEntity caster, LivingEntity target) {
        return DaozhangWaterCurtain.cast(caster, target);
    }

    public static boolean barrierCanPlace(DaozhangEntity caster, LivingEntity target) {
        return DaozhangWaterBarrier.canPlace(caster, target);
    }

    public static boolean barrierPlace(DaozhangEntity caster, LivingEntity target) {
        return DaozhangWaterBarrier.place(caster, target);
    }

    public static void grantMomentum(DaozhangEntity caster, double amount) {
        DaozhangWaterAccount.grant(caster, amount);
    }

    public static void rememberMomentum(DaozhangEntity caster) {
        DaozhangWaterAccount.remember(caster);
    }

    public static void loadMomentum(DaozhangEntity caster, net.minecraft.nbt.CompoundTag tag) {
        DaozhangWaterAccount.load(caster, tag);
    }

    public static void saveMomentum(DaozhangEntity caster, net.minecraft.nbt.CompoundTag tag) {
        DaozhangWaterAccount.save(caster, tag);
    }

    public static void discardMomentum(DaozhangEntity caster) {
        DaozhangWaterAccount.discard(caster);
        DaozhangWaterBarrier.discard(caster);
    }

    public static MomentumPurse momentumPurse(ServerLevel level, UUID ownerId) {
        return DaozhangWaterAccount.purseFor(level, ownerId);
    }

    public static boolean momentumCanAfford(ServerLevel level, UUID ownerId, float required) {
        return DaozhangWaterAccount.canAfford(level, ownerId, required);
    }

    public static boolean momentumOwnerUsable(ServerLevel level, UUID ownerId) {
        return DaozhangWaterAccount.ownerUsable(level, ownerId);
    }
}
