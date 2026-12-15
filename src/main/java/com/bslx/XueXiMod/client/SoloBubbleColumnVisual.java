package com.bslx.XueXiMod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** 气泡柱单独施放的 v3.2 确认视觉。八条错层轨迹从连通水底上浮，在实际水线收束；不改对象升速或组合漏斗。 */
public final class SoloBubbleColumnVisual {
    private static final double CYCLE_TICKS = 80.0D;
    private static final int BACK_LAYER_ALPHA = 116;
    private static final int MIDDLE_LAYER_ALPHA = 146;
    private static final int FRONT_LAYER_ALPHA = 170;
    private static final SoloLane[] LANES = {
            new SoloLane(-0.66D, -0.49D, 3.28D, 0.06D, 0.40D, -32.0D, 0.045D, BACK_LAYER_ALPHA),
            new SoloLane(0.18D, -0.88D, 2.72D, 0.55D, 0.36D, 38.0D, 0.032D, BACK_LAYER_ALPHA),
            new SoloLane(0.86D, -0.27D, 3.60D, 0.34D, 0.44D, -22.0D, 0.050D, BACK_LAYER_ALPHA),
            new SoloLane(-0.90D, 0.10D, 2.64D, 0.81D, 0.46D, 54.0D, 0.042D, MIDDLE_LAYER_ALPHA),
            new SoloLane(-0.25D, -0.13D, 3.84D, 0.45D, 0.60D, 6.0D, 0.047D, MIDDLE_LAYER_ALPHA),
            new SoloLane(0.48D, 0.24D, 2.88D, 0.11D, 0.42D, -49.0D, 0.032D, MIDDLE_LAYER_ALPHA),
            new SoloLane(-0.53D, 0.61D, 3.04D, 0.65D, 0.55D, 24.0D, 0.043D, FRONT_LAYER_ALPHA),
            new SoloLane(0.18D, 0.83D, 3.52D, 0.92D, 0.64D, -8.0D, 0.052D, FRONT_LAYER_ALPHA)
    };

    private SoloBubbleColumnVisual() {
    }

    /** 在柱底局部坐标里画八条直立双面泡膜。半径和高度只作为已生效配置的展示上限。 */
    public static void draw(VertexConsumer consumer, PoseStack pose, ClientLevel level, double axisX,
                            double axisZ, double columnBottom, double columnHeight, double columnRadius,
                            long gameTime) {
        if (level == null || columnHeight <= 0.0D || columnRadius <= 0.0D) {
            return;
        }
        float frameFraction = Minecraft.getInstance().getPartialTick();
        if (!Float.isFinite(frameFraction)) {
            frameFraction = 0.0F;
        }
        frameFraction = Mth.clamp(frameFraction, 0.0F, 1.0F);
        double cycleProgress = ((gameTime + frameFraction) % CYCLE_TICKS) / CYCLE_TICKS;
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        for (SoloLane lane : LANES) {
            drawLane(consumer, matrix, normalMatrix, level, axisX, axisZ, columnBottom, columnHeight,
                    columnRadius, lane, cycleProgress);
        }
    }

    private static void drawLane(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix,
                                 ClientLevel level, double axisX, double axisZ, double columnBottom,
                                 double columnHeight, double columnRadius, SoloLane lane,
                                 double cycleProgress) {
        double swayPhase = (lane.phase + cycleProgress) * Math.PI * 2.0D;
        double localX = lane.anchorX + lane.sway * Math.sin(swayPhase);
        double localZ = lane.anchorZ;
        if (localX * localX + localZ * localZ > columnRadius * columnRadius) {
            return;
        }
        double worldX = axisX + localX;
        double worldZ = axisZ + localZ;
        int columnBlockX = Mth.floor(worldX);
        int columnBlockZ = Mth.floor(worldZ);
        if (!columnReadable(level, columnBlockX, Mth.floor(columnBottom), columnBlockZ)) {
            return;
        }
        double waterFloor = connectedWaterFloor(level, columnBlockX, columnBlockZ, columnBottom, columnHeight);
        if (Double.isNaN(waterFloor)) {
            return;
        }
        double localFloor = waterFloor - columnBottom;
        double localSurface = connectedWaterSurface(level, columnBlockX, columnBlockZ, waterFloor,
                columnBottom + columnHeight) - columnBottom;
        if (!(localSurface > localFloor)) {
            return;
        }
        double waterHeight = localSurface - localFloor;
        double phaseOffset = (lane.phase + cycleProgress) * lane.spacing;
        int lowestCycle = Mth.floor((localFloor - phaseOffset) / lane.spacing) - 1;
        int highestCycle = Mth.ceil((localSurface - phaseOffset) / lane.spacing) + 1;
        double yawRadians = Math.toRadians(lane.yawDegrees);
        float facingX = (float) Math.sin(yawRadians);
        float facingZ = (float) Math.cos(yawRadians);
        for (int cycleIndex = lowestCycle; cycleIndex <= highestCycle; cycleIndex++) {
            double centerY = (cycleIndex + lane.phase + cycleProgress) * lane.spacing;
            drawFilm(consumer, matrix, normalMatrix, level, columnBottom, worldX, worldZ, localX, localZ,
                    centerY, localFloor, waterHeight, lane.faceWidth, facingX, facingZ, lane.alpha);
        }
    }

    private static void drawFilm(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix,
                                 ClientLevel level, double columnBottom, double worldX, double worldZ,
                                 double localX, double localZ, double centerY, double localFloor,
                                 double waterHeight, double faceWidth, float facingX, float facingZ, int alpha) {
        double distanceAboveFloor = centerY - localFloor;
        double distanceBelowSurface = localFloor + waterHeight - centerY;
        if (distanceAboveFloor <= 0.0D || distanceBelowSurface <= 0.0D) {
            return;
        }
        double boundaryScale = Math.min(1.0D, 2.0D * Math.min(distanceAboveFloor, distanceBelowSurface) / faceWidth);
        if (boundaryScale <= 0.0D) {
            return;
        }
        double renderedWidth = faceWidth * boundaryScale;
        double halfWidth = renderedWidth * 0.5D;
        double worldCenterY = columnBottom + centerY;
        if (filmBlocked(level, worldX, worldZ, worldCenterY, halfWidth, facingX, facingZ)) {
            return;
        }
        float centerLocalX = (float) localX;
        float centerLocalY = (float) centerY;
        float centerLocalZ = (float) localZ;
        float sideX = facingZ * (float) halfWidth;
        float sideZ = -facingX * (float) halfWidth;
        float halfHeight = (float) halfWidth;
        filmVertex(consumer, matrix, normalMatrix, centerLocalX - sideX, centerLocalY - halfHeight,
                centerLocalZ - sideZ, 0.0F, 1.0F, facingX, facingZ, alpha);
        filmVertex(consumer, matrix, normalMatrix, centerLocalX + sideX, centerLocalY - halfHeight,
                centerLocalZ + sideZ, 1.0F, 1.0F, facingX, facingZ, alpha);
        filmVertex(consumer, matrix, normalMatrix, centerLocalX + sideX, centerLocalY + halfHeight,
                centerLocalZ + sideZ, 1.0F, 0.0F, facingX, facingZ, alpha);
        filmVertex(consumer, matrix, normalMatrix, centerLocalX - sideX, centerLocalY + halfHeight,
                centerLocalZ - sideZ, 0.0F, 0.0F, facingX, facingZ, alpha);
        filmVertex(consumer, matrix, normalMatrix, centerLocalX - sideX, centerLocalY + halfHeight,
                centerLocalZ - sideZ, 0.0F, 0.0F, -facingX, -facingZ, alpha);
        filmVertex(consumer, matrix, normalMatrix, centerLocalX + sideX, centerLocalY + halfHeight,
                centerLocalZ + sideZ, 1.0F, 0.0F, -facingX, -facingZ, alpha);
        filmVertex(consumer, matrix, normalMatrix, centerLocalX + sideX, centerLocalY - halfHeight,
                centerLocalZ + sideZ, 1.0F, 1.0F, -facingX, -facingZ, alpha);
        filmVertex(consumer, matrix, normalMatrix, centerLocalX - sideX, centerLocalY - halfHeight,
                centerLocalZ - sideZ, 0.0F, 1.0F, -facingX, -facingZ, alpha);
    }

    private static double connectedWaterFloor(ClientLevel level, int blockX, int blockZ, double columnBottom,
                                              double columnHeight) {
        int lowestBlock = Mth.floor(columnBottom);
        int highestBlock = Mth.floor(columnBottom + columnHeight - 1.0E-6D);
        int minimumBuild = level.getMinBuildHeight();
        int maximumBuild = level.getMaxBuildHeight() - 1;
        lowestBlock = Math.max(lowestBlock, minimumBuild);
        highestBlock = Math.min(highestBlock, maximumBuild);
        if (highestBlock < lowestBlock) {
            return Double.NaN;
        }
        int waterBlock = highestBlock;
        boolean foundWater = false;
        while (waterBlock >= lowestBlock) {
            BlockPos cell = new BlockPos(blockX, waterBlock, blockZ);
            if (!level.isInWorldBounds(cell)) {
                return Double.NaN;
            }
            if (waterTagged(level, cell)) {
                foundWater = true;
                break;
            }
            if (solidBlocked(level, cell)) {
                return Double.NaN;
            }
            waterBlock--;
        }
        if (!foundWater) {
            return Double.NaN;
        }
        while (waterBlock > minimumBuild) {
            BlockPos below = new BlockPos(blockX, waterBlock - 1, blockZ);
            if (!level.isInWorldBounds(below) || !waterTagged(level, below)) {
                break;
            }
            waterBlock--;
        }
        return waterBlock;
    }

    private static double connectedWaterSurface(ClientLevel level, int blockX, int blockZ, double waterFloor,
                                                double columnTop) {
        int floorBlock = Mth.floor(waterFloor);
        int highestAllowed = Math.min(level.getMaxBuildHeight() - 1, Mth.floor(columnTop - 1.0E-6D));
        int surfaceBlock = floorBlock;
        while (surfaceBlock < highestAllowed) {
            BlockPos above = new BlockPos(blockX, surfaceBlock + 1, blockZ);
            if (!level.isInWorldBounds(above) || !waterTagged(level, above)) {
                break;
            }
            surfaceBlock++;
        }
        BlockPos surfaceCell = new BlockPos(blockX, surfaceBlock, blockZ);
        double cellSurface = surfaceBlock + fluidSurfaceFraction(level, surfaceCell);
        return Math.min(columnTop, cellSurface);
    }

    private static double fluidSurfaceFraction(ClientLevel level, BlockPos cell) {
        FluidState fluid = level.getFluidState(cell);
        if (fluid.isEmpty()) {
            return 0.0D;
        }
        float ownHeight = fluid.getOwnHeight();
        if (!Float.isFinite(ownHeight)) {
            return fluid.isSource() ? 1.0D : 0.0D;
        }
        return Mth.clamp(ownHeight, 0.0F, 1.0F);
    }

    private static boolean filmBlocked(ClientLevel level, double worldX, double worldZ, double worldCenterY,
                                       double halfWidth, float facingX, float facingZ) {
        double[] sampleAlong = {-halfWidth, 0.0D, halfWidth};
        double[] sampleAcross = {-0.02D, 0.02D};
        for (double along : sampleAlong) {
            for (double across : sampleAcross) {
                double sampleX = worldX + facingZ * along + facingX * across;
                double sampleZ = worldZ - facingX * along + facingZ * across;
                double sampleY = worldCenterY;
                int sampleBlockX = Mth.floor(sampleX);
                int sampleBlockY = Mth.floor(sampleY);
                int sampleBlockZ = Mth.floor(sampleZ);
                if (!columnReadable(level, sampleBlockX, sampleBlockY, sampleBlockZ)) {
                    return true;
                }
                BlockPos cell = new BlockPos(sampleBlockX, sampleBlockY, sampleBlockZ);
                if (!waterTagged(level, cell) || collisionBlocks(level, cell, sampleX, sampleY, sampleZ)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean waterTagged(ClientLevel level, BlockPos cell) {
        return level.getFluidState(cell).is(FluidTags.WATER);
    }

    private static boolean columnReadable(ClientLevel level, int blockX, int blockY, int blockZ) {
        if (blockY < level.getMinBuildHeight() || blockY >= level.getMaxBuildHeight()) {
            return false;
        }
        if (blockX <= -30000000 || blockZ <= -30000000 || blockX >= 30000000 || blockZ >= 30000000) {
            return false;
        }
        if (!level.getWorldBorder().isWithinBounds((double) blockX, (double) blockZ)) {
            return false;
        }
        return level.getChunkSource().getChunk(blockX >> 4, blockZ >> 4, false) != null;
    }

    private static boolean solidBlocked(ClientLevel level, BlockPos cell) {
        BlockState state = level.getBlockState(cell);
        return state.isSolidRender(level, cell) || !state.getCollisionShape(level, cell).isEmpty();
    }

    private static boolean collisionBlocks(ClientLevel level, BlockPos cell, double worldX, double worldY,
                                           double worldZ) {
        VoxelShape collision = level.getBlockState(cell).getCollisionShape(level, cell);
        if (collision.isEmpty()) {
            return false;
        }
        double localX = worldX - cell.getX();
        double localY = worldY - cell.getY();
        double localZ = worldZ - cell.getZ();
        for (AABB box : collision.toAabbs()) {
            if (localX >= box.minX && localX <= box.maxX
                    && localY >= box.minY && localY <= box.maxY
                    && localZ >= box.minZ && localZ <= box.maxZ) {
                return true;
            }
        }
        return false;
    }

    private static void filmVertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix,
                                   float pointX, float pointY, float pointZ, float textureU, float textureV,
                                   float normalX, float normalZ, int alpha) {
        consumer.vertex(matrix, pointX, pointY, pointZ).color(170, 220, 255, alpha)
                .uv(textureU, textureV).overlayCoords(0).uv2(0x00F000F0)
                .normal(normalMatrix, normalX, 0.0F, normalZ).endVertex();
    }

    private record SoloLane(double anchorX, double anchorZ, double spacing, double phase, double faceWidth,
                            double yawDegrees, double sway, int alpha) {
    }
}
