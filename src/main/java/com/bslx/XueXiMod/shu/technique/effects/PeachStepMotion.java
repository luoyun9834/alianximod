package com.bslx.XueXiMod.shu.technique.effects;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Set;

/** 折芳、惊红都只在原高度平移一次，不走会自动上台阶的实体移动。 */
public final class PeachStepMotion {
    private static final double EPSILON = 1.0E-7d;

    private PeachStepMotion() {
    }

    public static Vec3 facing(ServerPlayer caster) {
        return Vec3.directionFromRotation(0.0f, caster.getYRot()).normalize();
    }

    /** 步行时服务端能看到的是已经接收的水平移动，不能用骑乘输入推断。 */
    public static Vec3 slideDirection(ServerPlayer caster) {
        // absMoveTo 每个移动包都会更新 xo/zo，xOld/zOld 才是本刻开始时的位置。
        Vec3 moved = new Vec3(caster.getX() - caster.xOld, 0.0d, caster.getZ() - caster.zOld);
        if (moved.lengthSqr() < 1.0E-8d) {
            Vec3 velocity = caster.getDeltaMovement();
            moved = new Vec3(velocity.x, 0.0d, velocity.z);
        }
        return moved.lengthSqr() < 1.0E-8d ? facing(caster).scale(-1.0d) : moved.normalize();
    }

    /** 用玩家整盒扫到第一个碰撞面，斜向同样按原方向截短，不绕角。 */
    public static Vec3 destination(ServerPlayer caster, Vec3 direction, double distance) {
        Vec3 origin = caster.position();
        if (distance <= 0.0d) {
            return origin;
        }
        Vec3 travel = direction.scale(distance);
        AABB body = caster.getBoundingBox();
        AABB swept = body.expandTowards(travel).deflate(EPSILON);
        double fraction = 1.0d;
        for (VoxelShape collision : caster.serverLevel().getCollisions(caster, swept)) {
            fraction = firstContact(body, travel, swept, collision, fraction);
        }
        var border = caster.serverLevel().getWorldBorder();
        if (swept.minX < border.getMinX() || swept.maxX > border.getMaxX()
                || swept.minZ < border.getMinZ() || swept.maxZ > border.getMaxZ()) {
            fraction = firstContact(body, travel, swept, border.getCollisionShape(), fraction);
        }
        double allowed = fraction < 1.0d ? Math.max(0.0d, distance * fraction - 2.0d * EPSILON) : distance;
        return origin.add(direction.scale(allowed));
    }

    private static double firstContact(AABB body, Vec3 travel, AABB swept, VoxelShape shape, double fraction) {
        for (AABB obstacle : shape.toAabbs()) {
            if (!obstacle.intersects(swept)) {
                continue;
            }
            double entry = BodySweep.entryAlong(body, travel, obstacle);
            if (entry >= 0.0d) {
                fraction = Math.min(fraction, entry);
            }
        }
        return fraction;
    }

    public static void move(ServerPlayer caster, Vec3 destination) {
        if (caster.position().distanceToSqr(destination) > EPSILON * EPSILON) {
            // 1.20.1 的 teleport 接收绝对坐标和角度，发包时才减去相对轴的当前值。
            // 高度和视角的增量均为零，客户端保留竖直速度和转动后的视角。
            caster.connection.teleport(destination.x, caster.getY(), destination.z,
                    caster.getYRot(), caster.getXRot(),
                    Set.of(RelativeMovement.Y, RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
        }
    }
}
