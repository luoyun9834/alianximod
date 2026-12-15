package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.shu.technique.release.barrier.AxisAlignedWall;
import com.bslx.XueXiMod.shu.technique.release.barrier.BarrierBody;
import com.bslx.XueXiMod.shu.technique.release.barrier.BarrierService;
import com.bslx.XueXiMod.shu.technique.release.entity.ReleaseEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 道长水幕。复用真实水墙实体和碰撞，不走玩家费用、冷却和提示。
 * 放不下时本次攻击仍可由战斗 AI 继续选择其他招式。
 */
public final class DaozhangWaterBarrier {
    private static final Map<UUID, Integer> READY_TICK = new HashMap<>();

    private DaozhangWaterBarrier() {
    }

    public static boolean canPlace(DaozhangEntity caster, LivingEntity target) {
        if (!ready(caster, target) || !(caster.level() instanceof ServerLevel level)) {
            return false;
        }
        return planned(caster, target) != null && level.getServer() != null;
    }

    public static boolean place(DaozhangEntity caster, LivingEntity target) {
        if (!canPlace(caster, target) || !(caster.level() instanceof ServerLevel level)) {
            return false;
        }
        AxisAlignedWall wall = planned(caster, target);
        if (wall == null || !safe(level, wall, caster)) {
            return false;
        }
        if (!BarrierService.planForNpc(level, wall, caster)) {
            return false;
        }
        BarrierBody body = ReleaseEntities.BARRIER.get().create(level);
        if (body == null) {
            return false;
        }
        int now = level.getServer().getTickCount();
        body.configure(caster.getUUID(), wall, now + DaozhangWaterConfig.barrierLifetime(),
                Integer.MAX_VALUE, 0, null, true);
        if (!level.addFreshEntity(body)) {
            return false;
        }
        BarrierService.track(body);
        body.openDeflection();
        READY_TICK.put(caster.getUUID(), now + DaozhangWaterConfig.barrierCooldown());
        return true;
    }

    public static void discard(DaozhangEntity caster) {
        if (caster != null) {
            READY_TICK.remove(caster.getUUID());
        }
    }

    static AxisAlignedWall planned(DaozhangEntity caster, LivingEntity target) {
        Vec3 look = target.position().subtract(caster.position());
        double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
        Vec3 ahead = horizontal < 1.0E-6
                ? DaozhangWaterCurtain.yawAhead(caster.getYRot())
                : new Vec3(look.x / horizontal, 0.0D, look.z / horizontal);
        boolean thinX = Math.abs(ahead.x) >= Math.abs(ahead.z);
        double faceX = thinX ? Math.signum(ahead.x == 0.0D ? 1.0D : ahead.x) : 0.0D;
        double faceZ = thinX ? 0.0D : Math.signum(ahead.z == 0.0D ? 1.0D : ahead.z);
        double centerX = caster.getX() + faceX * DaozhangWaterConfig.barrierForward();
        double centerZ = caster.getZ() + faceZ * DaozhangWaterConfig.barrierForward();
        double bottom = caster.getY();
        double halfWidth = DaozhangWaterConfig.barrierWidth() * 0.5D;
        double halfThick = DaozhangWaterConfig.barrierThickness() * 0.5D;
        double height = DaozhangWaterConfig.barrierHeight();
        AABB box = thinX
                ? new AABB(centerX - halfThick, bottom, centerZ - halfWidth, centerX + halfThick, bottom + height, centerZ + halfWidth)
                : new AABB(centerX - halfWidth, bottom, centerZ - halfThick, centerX + halfWidth, bottom + height, centerZ + halfThick);
        return new AxisAlignedWall(box);
    }

    private static boolean ready(DaozhangEntity caster, LivingEntity target) {
        if (caster == null || target == null || !caster.isAlive() || !target.isAlive() || caster.level().isClientSide()) {
            return false;
        }
        if (!caster.canHarmWithSpell(target) || !caster.getSensing().hasLineOfSight(target)) {
            return false;
        }
        if (!(caster.level() instanceof ServerLevel level) || level.getServer() == null) {
            return false;
        }
        int now = level.getServer().getTickCount();
        return now >= READY_TICK.getOrDefault(caster.getUUID(), Integer.MIN_VALUE);
    }

    private static boolean safe(ServerLevel level, AxisAlignedWall wall, DaozhangEntity caster) {
        AABB area = wall.box().inflate(1.0D);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, area, Entity::isAlive)) {
            Entity root = living.getRootVehicle();
            if (!root.getBoundingBox().intersects(wall.box())) {
                continue;
            }
            if (!DaozhangWaterPassage.mayPass(caster, root)) {
                return false;
            }
        }
        return true;
    }
}
