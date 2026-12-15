package com.bslx.XueXiMod.shu.technique.release.batch;

import com.bslx.XueXiMod.shu.technique.query.LivingCandidateQueries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** 同一段位移上比较最早碰到的实体和地形。 */
public final class ContactSweep {
    public enum Kind {
        NONE,
        ENTITY,
        TERRAIN
    }

    public record Contact(Kind kind, LivingEntity entity, Vec3 point, BlockHitResult blockHit) {
        public static Contact none() {
            return new Contact(Kind.NONE, null, null, null);
        }
    }

    private ContactSweep() {
    }

    /** 同一段上取更近的实体或方块。都没有时为空接触。 */
    public static Contact earliest(ServerLevel level, Vec3 fromPoint, Vec3 toPoint, Predicate<LivingEntity> allowed,
                                   Set<UUID> rejectedTargets) {
        return earliest(level, fromPoint, toPoint, 0.0D, 0.0D, allowed, rejectedTargets);
    }

    /**
     * 按宽高形成的直线体积取最早接触。
     * 宽高都不是正数时退回固定容差中心线。同一距离上地形截断实体。
     */
    public static Contact earliest(ServerLevel level, Vec3 fromPoint, Vec3 toPoint, double widthBlocks,
                                   double heightBlocks, Predicate<LivingEntity> allowed,
                                   Set<UUID> rejectedTargets) {
        if (level == null || fromPoint == null || toPoint == null) {
            return Contact.none();
        }
        Vec3 travel = toPoint.subtract(fromPoint);
        if (travel.lengthSqr() < 1.0E-8) {
            return Contact.none();
        }
        double halfWidth = finitePositive(widthBlocks) * 0.5D;
        double halfHeight = finitePositive(heightBlocks) * 0.5D;
        boolean sized = halfWidth > 0.0D || halfHeight > 0.0D;
        BlockHitResult centerHit = sized ? null : colliderHit(level, fromPoint, toPoint);
        List<AABB> blockBoxes = sized
                ? collisionBoxes(level, fromPoint, toPoint, halfWidth, halfHeight)
                : List.of();
        AABB broad = new AABB(fromPoint, toPoint).inflate(Math.max(1.0D, halfWidth), Math.max(1.0D, halfHeight),
                Math.max(1.0D, halfWidth));
        List<LivingEntity> candidates = LivingCandidateQueries.entityQuery(level, broad, candidate -> true);
        List<BodySample> bodies = new ArrayList<>();
        for (LivingEntity candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            if (rejectedTargets != null && rejectedTargets.contains(candidate.getUUID())) {
                continue;
            }
            if (allowed != null && !allowed.test(candidate)) {
                continue;
            }
            AABB targetBox = candidate.getBoundingBox();
            if (targetBox == null) {
                continue;
            }
            bodies.add(new BodySample(candidate, targetBox));
        }
        return fromVolumes(fromPoint, toPoint, widthBlocks, heightBlocks, blockBoxes, bodies, centerHit);
    }

    /**
     * 用已经取到的碰撞盒比较最早接触。
     * 宽高不是正数时，方块只认中心线命中，实体仍加 0.05。
     */
    static Contact fromVolumes(Vec3 fromPoint, Vec3 toPoint, double widthBlocks, double heightBlocks,
                               Iterable<AABB> blockBoxes, Iterable<BodySample> bodies,
                               BlockHitResult centerHit) {
        if (fromPoint == null || toPoint == null) {
            return Contact.none();
        }
        Vec3 travel = toPoint.subtract(fromPoint);
        if (travel.lengthSqr() < 1.0E-8) {
            return Contact.none();
        }
        double halfAcross = finitePositive(widthBlocks) * 0.5D;
        double halfUp = finitePositive(heightBlocks) * 0.5D;
        boolean sized = halfAcross > 0.0D || halfUp > 0.0D;
        BlockContact blockContact = sized
                ? clipExpandedBlocks(fromPoint, toPoint, halfAcross, halfUp, blockBoxes)
                : centerContact(fromPoint, centerHit);
        double blockDistance = blockContact.distance;
        BlockHitResult blockHit = blockContact.hit;
        LivingEntity earliestEntity = null;
        double entityDistance = Double.POSITIVE_INFINITY;
        Vec3 entityPoint = null;
        boolean foundEntity = false;
        if (bodies != null) {
            for (BodySample sample : bodies) {
                if (sample == null || sample.bounds == null) {
                    continue;
                }
                AABB sweptBox = sized
                        ? sample.bounds.inflate(halfAcross, halfUp, halfAcross)
                        : sample.bounds.inflate(0.05D);
                Optional<Vec3> clipped = sweptBox.clip(fromPoint, toPoint);
                if (clipped.isEmpty() && sweptBox.contains(fromPoint)) {
                    clipped = Optional.of(fromPoint);
                }
                if (clipped.isEmpty()) {
                    continue;
                }
                double distance = fromPoint.distanceTo(clipped.get());
                if (distance + 1.0E-6D < entityDistance) {
                    entityDistance = distance;
                    earliestEntity = sample.body;
                    entityPoint = clipped.get();
                    foundEntity = true;
                }
            }
        }
        if (!foundEntity && blockDistance == Double.POSITIVE_INFINITY) {
            return Contact.none();
        }
        if (foundEntity && entityDistance + 1.0E-6D < blockDistance) {
            return new Contact(Kind.ENTITY, earliestEntity, entityPoint, null);
        }
        return new Contact(Kind.TERRAIN, null, blockHit.getLocation(), blockHit);
    }

    /** 没有尺寸时仍走碰撞器中心线，保持旧的细扫掠。 */
    static BlockHitResult colliderHit(BlockGetter world, Vec3 fromPoint, Vec3 toPoint) {
        if (world == null || fromPoint == null || toPoint == null) {
            return null;
        }
        BlockHitResult blockHit = world.clip(new ClipContext(fromPoint, toPoint, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, null));
        if (blockHit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        return blockHit;
    }

    /** 收集扫掠体碰到的世界碰撞盒。缺块区的方块仍跳过。 */
    static List<AABB> collisionBoxes(CollisionGetter world, Vec3 fromPoint, Vec3 toPoint,
                                     double halfAcross, double halfUp) {
        List<AABB> gathered = new ArrayList<>();
        if (world == null || fromPoint == null || toPoint == null) {
            return gathered;
        }
        AABB swept = new AABB(fromPoint, toPoint).inflate(halfAcross, halfUp, halfAcross);
        for (VoxelShape shape : world.getBlockCollisions(null, swept)) {
            if (shape == null || shape.isEmpty()) {
                continue;
            }
            for (AABB box : shape.toAabbs()) {
                if (box == null) {
                    continue;
                }
                BlockPos owner = shapeOwner(box);
                if (world instanceof Level worldLevel
                        && !worldLevel.hasChunk(owner.getX() >> 4, owner.getZ() >> 4)) {
                    continue;
                }
                gathered.add(box);
            }
        }
        return gathered;
    }

    private static BlockContact centerContact(Vec3 fromPoint, BlockHitResult centerHit) {
        if (centerHit == null || centerHit.getType() != HitResult.Type.BLOCK || centerHit.getLocation() == null) {
            return BlockContact.none();
        }
        return new BlockContact(centerHit, fromPoint.distanceTo(centerHit.getLocation()));
    }

    /** 把方块真实碰撞盒按横截面扩开，再用中心线取第一次交叉。 */
    private static BlockContact clipExpandedBlocks(Vec3 fromPoint, Vec3 toPoint, double halfAcross, double halfUp,
                                                   Iterable<AABB> blockBoxes) {
        if (blockBoxes == null) {
            return BlockContact.none();
        }
        BlockHitResult earliestHit = null;
        double earliestDistance = Double.POSITIVE_INFINITY;
        Vec3 travel = toPoint.subtract(fromPoint);
        for (AABB box : blockBoxes) {
            if (box == null) {
                continue;
            }
            AABB expanded = box.inflate(halfAcross, halfUp, halfAcross);
            Optional<Vec3> clipped = expanded.clip(fromPoint, toPoint);
            if (clipped.isEmpty() && expanded.contains(fromPoint)) {
                clipped = Optional.of(fromPoint);
            }
            if (clipped.isEmpty()) {
                continue;
            }
            double distance = fromPoint.distanceTo(clipped.get());
            if (distance + 1.0E-6D >= earliestDistance) {
                continue;
            }
            earliestDistance = distance;
            Direction face = Direction.getNearest(-travel.x, -travel.y, -travel.z);
            earliestHit = new BlockHitResult(clipped.get(), face, shapeOwner(box), false);
        }
        if (earliestHit == null) {
            return BlockContact.none();
        }
        return new BlockContact(earliestHit, earliestDistance);
    }

    /** 越格形状已在世界坐标里，按它的中心回到实际所属方块。 */
    private static BlockPos shapeOwner(AABB worldBox) {
        return BlockPos.containing(
                (worldBox.minX + worldBox.maxX) * 0.5D,
                (worldBox.minY + worldBox.maxY) * 0.5D,
                (worldBox.minZ + worldBox.maxZ) * 0.5D);
    }

    private static double finitePositive(double value) {
        return Double.isFinite(value) && value > 0.0D ? value : 0.0D;
    }

    /** 一份已经通过过滤的实体身体。身体可以为空，只用来比较几何。 */
    record BodySample(LivingEntity body, AABB bounds) {
    }

    private record BlockContact(BlockHitResult hit, double distance) {
        private static BlockContact none() {
            return new BlockContact(null, Double.POSITIVE_INFINITY);
        }
    }
}
