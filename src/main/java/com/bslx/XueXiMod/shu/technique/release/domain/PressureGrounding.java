package com.bslx.XueXiMod.shu.technique.release.domain;

import com.bslx.XueXiMod.status.WetnessFlight;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 深海重压的贴地禁飞。只处理完整入域的敌对目标，离域后不留新状态。
 * 水肺和免溺水不在这里放行；竖直上限沿用现有禁飞夹紧，不另设下压速度。
 */
public final class PressureGrounding {
    private PressureGrounding() {
    }

    /** 判断敌对目标是否被深海重压完整包住。主人、盟友、旁观或未完整入域都返回假。 */
    public static boolean qualified(Entity entity) {
        if (!(entity instanceof LivingEntity living) || !living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (living.level().isClientSide()) {
            return clientQualified(living);
        }
        for (DomainInstance domain : DomainService.active()) {
            if (pressureDomain(domain) && DomainNative.hostileInside(domain, living)) {
                return true;
            }
        }
        return false;
    }

    /** 每刻压住竖直速度并停掉玩家滑翔和创造飞行。不改飞行资格，也不改水平速度。 */
    public static void press(LivingEntity living) {
        if (living == null || living.level().isClientSide() || !qualified(living)) {
            return;
        }
        ServerPlayer player = living instanceof ServerPlayer serverPlayer ? serverPlayer : null;
        if (player != null) {
            if (player.isFallFlying()) {
                player.stopFallFlying();
            }
            if (player.getAbilities().flying) {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
        Vec3 motion = living.getDeltaMovement();
        double pinnedVertical = pinned(living, motion.y);
        if (pinnedVertical == motion.y) {
            return;
        }
        living.setDeltaMovement(motion.x, pinnedVertical, motion.z);
        if (player != null && player.connection != null) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    /** 流场合成后限制向上位移。只改本次位移，不向流场意图写入负的上升下限。 */
    public static Vec3 limitDisplacement(Entity mover, Vec3 displacement) {
        if (mover == null || displacement == null || !qualified(mover)) {
            return displacement;
        }
        double pinnedVertical = pinned(mover, displacement.y);
        if (pinnedVertical == displacement.y) {
            return displacement;
        }
        return new Vec3(displacement.x, pinnedVertical, displacement.z);
    }

    private static double pinned(Entity entity, double vertical) {
        if (entity instanceof LivingEntity living && living.onGround() && vertical <= 0.0D) {
            return vertical;
        }
        return WetnessFlight.limitedVertical(4, vertical);
    }

    private static boolean pressureDomain(DomainInstance domain) {
        return domain != null && domain.active() && domain.definition() != null
                && DomainDefinition.PRESSURE_ID.equals(domain.definition().balanceId());
    }

    private static boolean clientQualified(LivingEntity living) {
        AABB body = living.getBoundingBox();
        for (DomainBound bound : DomainClientBridge.targets(living)) {
            if (!bound.active() || bound.passes(living) || !bound.geometry().fits(body)
                    || !bound.geometry().fullyContains(body)) {
                continue;
            }
            if (pressureSight(bound.geometry().bounds())) {
                return true;
            }
        }
        return false;
    }

    private static boolean pressureSight(AABB body) {
        for (DomainSightStore.Sight sight : DomainSightStore.all()) {
            if (sight.visual() == DomainVisual.PRESSURE && sameBounds(sight.bounds(), body)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameBounds(AABB left, AABB right) {
        double tolerance = 1.0E-4D;
        return Math.abs(left.minX - right.minX) <= tolerance
                && Math.abs(left.minY - right.minY) <= tolerance
                && Math.abs(left.minZ - right.minZ) <= tolerance
                && Math.abs(left.maxX - right.maxX) <= tolerance
                && Math.abs(left.maxY - right.maxY) <= tolerance
                && Math.abs(left.maxZ - right.maxZ) <= tolerance;
    }
}
