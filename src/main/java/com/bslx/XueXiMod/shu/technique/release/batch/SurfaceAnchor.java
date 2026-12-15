package com.bslx.XueXiMod.shu.technique.release.batch;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * 视线 32 格内第一个向上的承托面。净空不够则整组拒绝，调用方不得扣费或进入冷却。
 */
public final class SurfaceAnchor {
    public static final double REACH = 32.0D;
    public static final double CLEARANCE_PAD = 0.125D;
    /** 只放过贴住支撑顶面的数值误差，不缩短批准的净空高度。 */
    private static final double CONTACT_SLOP = 1.0E-4D;

    private SurfaceAnchor() {
    }

    public record Sample(Vec3 point, Vec3 direction, BlockPos support) {
    }

    /** 视线 32 格内第一个朝上的承托面。净空不够则整组不能用。 */
    public static Sample resolve(ServerPlayer player, double halfWidth, double halfHeight) {
        if (player == null) {
            return null;
        }
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() < 1.0E-8) {
            return null;
        }
        Vec3 end = eye.add(look.normalize().scale(REACH));
        BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        if (blockHit.getType() != HitResult.Type.BLOCK || blockHit.getDirection() != Direction.UP) {
            return null;
        }
        BlockPos support = blockHit.getBlockPos();
        BlockState supportState = level.getBlockState(support);
        if (supportState.getCollisionShape(level, support).isEmpty()) {
            return null;
        }
        Vec3 point = blockHit.getLocation();
        double width = Math.max(0.0D, halfWidth);
        double height = Math.max(0.0D, halfHeight) + CLEARANCE_PAD;
        ClearanceVolume volume = ClearanceVolume.above(point, width, height);
        if (volume == null || !volume.fits(collisionParts(level, volume))) {
            return null;
        }
        return new Sample(point, look.normalize(), support);
    }

    /**
     * 命中点上方的本体体积是否避开这些世界碰撞盒。
     * 端面相接不算重叠；零宽度只有严格进入形状内部才拒绝。
     */
    static boolean fits(Vec3 point, double halfWidth, double height, Iterable<AABB> occupiedParts) {
        ClearanceVolume volume = ClearanceVolume.above(point, halfWidth, height);
        return volume != null && volume.fits(occupiedParts);
    }

    private static List<AABB> collisionParts(ServerLevel level, ClearanceVolume volume) {
        List<AABB> gathered = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        CollisionContext emptyContext = CollisionContext.empty();
        for (int columnX = volume.westIndex(); columnX <= volume.eastIndex(); columnX++) {
            for (int layerY = volume.lowIndex(); layerY <= volume.highIndex(); layerY++) {
                for (int columnZ = volume.northIndex(); columnZ <= volume.southIndex(); columnZ++) {
                    cursor.set(columnX, layerY, columnZ);
                    BlockState state = level.getBlockState(cursor);
                    if (state.isAir()) {
                        continue;
                    }
                    VoxelShape shape = state.getCollisionShape(level, cursor, emptyContext);
                    if (shape == null || shape.isEmpty()) {
                        continue;
                    }
                    gathered.addAll(shape.move(columnX, layerY, columnZ).toAabbs());
                }
            }
        }
        return gathered;
    }

    /** 命中点上方、水平半宽与批准净空高度围出的本体体积。 */
    private static final class ClearanceVolume {
        private final double west;
        private final double east;
        private final double bottom;
        private final double top;
        private final double north;
        private final double south;

        private ClearanceVolume(double west, double east, double bottom, double top, double north, double south) {
            this.west = west;
            this.east = east;
            this.bottom = bottom;
            this.top = top;
            this.north = north;
            this.south = south;
        }

        private static ClearanceVolume above(Vec3 point, double halfWidth, double height) {
            if (point == null
                    || !Double.isFinite(point.x) || !Double.isFinite(point.y) || !Double.isFinite(point.z)
                    || !Double.isFinite(halfWidth) || halfWidth < 0.0D
                    || !Double.isFinite(height) || height < 0.0D) {
                return null;
            }
            double raisedBottom = height > CONTACT_SLOP ? point.y + CONTACT_SLOP : point.y;
            return new ClearanceVolume(
                    point.x - halfWidth, point.x + halfWidth,
                    raisedBottom, point.y + height,
                    point.z - halfWidth, point.z + halfWidth);
        }

        private boolean fits(Iterable<AABB> occupiedParts) {
            if (occupiedParts == null) {
                return false;
            }
            for (AABB occupied : occupiedParts) {
                if (occupied != null && intervalsCross(west, east, occupied.minX, occupied.maxX)
                        && intervalsCross(bottom, top, occupied.minY, occupied.maxY)
                        && intervalsCross(north, south, occupied.minZ, occupied.maxZ)) {
                    return false;
                }
            }
            return true;
        }

        private int westIndex() {
            return (int) Math.floor(west);
        }

        private int eastIndex() {
            return (int) Math.floor(east);
        }

        private int lowIndex() {
            return (int) Math.floor(bottom);
        }

        private int highIndex() {
            return (int) Math.floor(top);
        }

        private int northIndex() {
            return (int) Math.floor(north);
        }

        private int southIndex() {
            return (int) Math.floor(south);
        }

        /** 两端相接为假。零厚度只有严格落在对方内部才为真。 */
        private static boolean intervalsCross(double bodyStart, double bodyEnd, double shapeStart, double shapeEnd) {
            return bodyStart < shapeEnd && bodyEnd > shapeStart;
        }
    }
}
