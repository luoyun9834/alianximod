package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.shu.technique.release.WeepingCurtain;
import com.bslx.XueXiMod.shu.technique.release.WaterSegment;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 道长垂丝。目标只决定出手方向，不要求先站在尚未生成的水帘里。 */
public final class DaozhangWaterCurtain {
    private DaozhangWaterCurtain() {
    }

    public static boolean canCast(DaozhangEntity caster, LivingEntity target) {
        if (!usable(caster, target)) {
            return false;
        }
        if (!(caster.level() instanceof ServerLevel level)) {
            return false;
        }
        Vec3 mouth = mouth(caster, target);
        if (mouth == null || !mouthOpen(level, mouth)) {
            return false;
        }
        Vec3 ahead = horizontalAhead(mouth, target.position());
        double casterDistance = horizontalDistance(caster, target);
        if (casterDistance < DaozhangWaterConfig.curtainMinimumRange()
                || casterDistance > DaozhangWaterConfig.curtainMaximumRange()) {
            return false;
        }
        AABB body = target.getBoundingBox();
        double centerAlong = centerAlong(mouth, ahead, body);
        double targetHalfAlong = axisExtent(body, ahead);
        double halfThick = Math.max(DaozhangWaterConfig.curtainThickness(), 0.0D) * 0.5D;
        double reach = Math.max(DaozhangWaterConfig.curtainReach(), 0.0D);
        if (!intervalsOverlap(centerAlong - targetHalfAlong, centerAlong + targetHalfAlong,
                -halfThick, reach + halfThick)) {
            return false;
        }
        double targetHalfSide = axisExtent(body, lateral(ahead));
        double sideLimit = Math.max(DaozhangWaterConfig.curtainWidth(), 0.0D) * 0.5D + targetHalfSide;
        if (Math.abs(centerAcross(mouth, ahead, body)) > sideLimit) {
            return false;
        }
        if (!heightCanMeet(mouth, target.getBoundingBox())) {
            return false;
        }
        return pathOpen(level, caster, mouth, target);
    }

    public static boolean cast(DaozhangEntity caster, LivingEntity target) {
        if (!canCast(caster, target) || !(caster.level() instanceof ServerLevel level)) {
            return false;
        }
        Vec3 mouth = mouth(caster, target);
        if (mouth == null) {
            return false;
        }
        Vec3 look = target.getEyePosition().subtract(mouth);
        if (look.lengthSqr() < 1.0E-8) {
            look = caster.getLookAngle();
        }
        DaozhangWaterCurtainEntity curtain = new DaozhangWaterCurtainEntity(level, caster, mouth, look);
        if (!level.addFreshEntity(curtain)) {
            return false;
        }
        DaozhangDamage.bindTideMark(caster, curtain);
        curtain.refreshWater();
        return curtain.isAlive();
    }

    static Vec3 mouth(DaozhangEntity caster, LivingEntity target) {
        Vec3 look = target.position().subtract(caster.position());
        double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
        Vec3 ahead = horizontal < 1.0E-6
                ? yawAhead(caster.getYRot())
                : new Vec3(look.x / horizontal, 0.0D, look.z / horizontal);
        Vec3 feet = caster.position().add(ahead.scale(DaozhangWaterConfig.curtainForward()));
        return new Vec3(feet.x, caster.getEyeY(), feet.z);
    }

    static Vec3 yawAhead(float bodyYaw) {
        float radians = bodyYaw * ((float) Math.PI / 180.0F);
        return new Vec3(-Mth.sin(radians), 0.0D, Mth.cos(radians));
    }

    static boolean bodyHits(WeepingCurtain.FootClip clip, WaterSegment current,
                            WaterSegment previous, AABB body) {
        if (clip == null || body == null || current == null || !current.present()) {
            return false;
        }
        return sheetHits(current, body) || sheetHits(previous, body);
    }

    static boolean terrainBlocks(ServerLevel level, WaterSegment segment, AABB body, Entity subject) {
        if (level == null || segment == null || !segment.present() || body == null) {
            return true;
        }
        Vec3 from = segment.center();
        Vec3 toward = new Vec3((body.minX + body.maxX) * 0.5D, Mth.clamp(from.y, body.minY, body.maxY),
                (body.minZ + body.maxZ) * 0.5D);
        if (from.distanceToSqr(toward) < 1.0E-6) {
            return false;
        }
        BlockHitResult hit = level.clip(new ClipContext(from, toward, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, subject));
        return hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceToSqr(from) + 1.0E-4 < from.distanceToSqr(toward);
    }

    private static boolean sheetHits(WaterSegment segment, AABB body) {
        if (segment == null || !segment.present()) {
            return false;
        }
        Vec3 center = segment.center();
        double halfHeight = segment.activeHeight() * 0.5D;
        if (body.maxY < center.y - halfHeight || body.minY > center.y + halfHeight) {
            return false;
        }
        Vec3 ahead = segment.ahead();
        Vec3 right = new Vec3(ahead.z, 0.0D, -ahead.x);
        double centerX = (body.minX + body.maxX) * 0.5D;
        double centerZ = (body.minZ + body.maxZ) * 0.5D;
        double halfX = (body.maxX - body.minX) * 0.5D;
        double halfZ = (body.maxZ - body.minZ) * 0.5D;
        double offsetX = centerX - center.x;
        double offsetZ = centerZ - center.z;
        double aheadGap = Math.abs(offsetX * ahead.x + offsetZ * ahead.z);
        double aheadReach = halfX * Math.abs(ahead.x) + halfZ * Math.abs(ahead.z) + segment.thick() * 0.5D;
        if (aheadGap > aheadReach) {
            return false;
        }
        double rightGap = Math.abs(offsetX * right.x + offsetZ * right.z);
        double rightReach = halfX * Math.abs(right.x) + halfZ * Math.abs(right.z) + segment.across() * 0.5D;
        return rightGap <= rightReach;
    }

    private static Vec3 horizontalAhead(Vec3 from, Vec3 toward) {
        double offsetX = toward.x - from.x;
        double offsetZ = toward.z - from.z;
        double horizontal = Math.sqrt(offsetX * offsetX + offsetZ * offsetZ);
        if (horizontal < 1.0E-6) {
            return new Vec3(0.0D, 0.0D, 1.0D);
        }
        return new Vec3(offsetX / horizontal, 0.0D, offsetZ / horizontal);
    }

    private static double centerAlong(Vec3 mouth, Vec3 ahead, AABB body) {
        double centerX = (body.minX + body.maxX) * 0.5D;
        double centerZ = (body.minZ + body.maxZ) * 0.5D;
        return (centerX - mouth.x) * ahead.x + (centerZ - mouth.z) * ahead.z;
    }

    private static double centerAcross(Vec3 mouth, Vec3 ahead, AABB body) {
        Vec3 right = lateral(ahead);
        double centerX = (body.minX + body.maxX) * 0.5D;
        double centerZ = (body.minZ + body.maxZ) * 0.5D;
        return (centerX - mouth.x) * right.x + (centerZ - mouth.z) * right.z;
    }

    private static Vec3 lateral(Vec3 ahead) {
        return new Vec3(ahead.z, 0.0D, -ahead.x);
    }

    private static double axisExtent(AABB body, Vec3 axis) {
        double halfX = (body.maxX - body.minX) * 0.5D;
        double halfZ = (body.maxZ - body.minZ) * 0.5D;
        return halfX * Math.abs(axis.x) + halfZ * Math.abs(axis.z);
    }

    private static boolean intervalsOverlap(double firstLower, double firstUpper, double secondLower, double secondUpper) {
        return firstUpper >= secondLower && secondUpper >= firstLower;
    }

    private static boolean mouthOpen(ServerLevel level, Vec3 mouth) {
        net.minecraft.core.BlockPos cell = net.minecraft.core.BlockPos.containing(mouth);
        return level.getBlockState(cell).getCollisionShape(level, cell).isEmpty();
    }

    private static boolean heightCanMeet(Vec3 mouth, AABB body) {
        double fall = Math.max(DaozhangWaterConfig.curtainSag(), 0.0D) + Math.max(DaozhangWaterConfig.curtainFallLimit(), 0.0D);
        double lowest = mouth.y - fall;
        double highest = mouth.y;
        return body.maxY >= lowest && body.minY <= highest;
    }

    private static boolean pathOpen(ServerLevel level, DaozhangEntity caster, Vec3 mouth, LivingEntity target) {
        Vec3 eye = caster.getEyePosition();
        if (solidBetween(level, caster, eye, mouth)) {
            return false;
        }
        Vec3 aim = target.getEyePosition();
        double distance = mouth.distanceTo(aim);
        if (distance < 1.0E-4) {
            return true;
        }
        double halfThick = Math.max(DaozhangWaterConfig.curtainThickness(), 0.0D) * 0.5D;
        double sample = Math.min(distance, Math.max(DaozhangWaterConfig.curtainReach(), 0.0D) + halfThick);
        Vec3 sampled = mouth.add(aim.subtract(mouth).scale(sample / distance));
        return !solidBetween(level, caster, mouth, sampled);
    }

    private static boolean solidBetween(ServerLevel level, Entity subject, Vec3 from, Vec3 toward) {
        BlockHitResult hit = level.clip(new ClipContext(from, toward, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, subject));
        return hit.getType() == HitResult.Type.BLOCK;
    }

    private static boolean usable(DaozhangEntity caster, LivingEntity target) {
        return caster != null && target != null && caster.isAlive() && target.isAlive()
                && !caster.level().isClientSide() && caster.canHarmWithSpell(target);
    }

    private static double horizontalDistance(Entity from, Entity toward) {
        double offsetX = toward.getX() - from.getX();
        double offsetZ = toward.getZ() - from.getZ();
        return Math.sqrt(offsetX * offsetX + offsetZ * offsetZ);
    }
}
