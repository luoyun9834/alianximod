package com.bslx.XueXiMod.shu.technique.enchant.resource;

import java.util.ArrayList;
import java.util.List;

/**
 * 崩地浅碗的相对方块。只给出形状和顺序，不检查世界、不破坏方块。
 * 基础半径 2、深度 2：块心水平距离平方不超过 4，深度的两倍不超过 4 减该平方。
 * 聚能把半径和深度同乘一次，最多 32 块，先近后远，再按深度和坐标稳定排序。
 */
public final class BreakGroundShape {
    public static final int HORIZONTAL_LIMIT = 2;
    public static final int DEPTH_LIMIT = 2;
    public static final int BLOCK_CAP = 32;
    /** 聚能倍率的有限上界。超过后钳回，避免按术式编号另做一条无界链。 */
    public static final float SCALE_LIMIT = 16.0F;
    /** 1 倍仍是 32。放大后按水平面积增加名额，并停在倍率上界对应的有限块数。 */
    public static final int SCALED_BLOCK_LIMIT = 8192;
    private static final List<BreakOffset> OFFSETS = List.copyOf(build());

    private BreakGroundShape() {
    }

    /** 基础 1 倍浅碗。 */
    public static List<BreakOffset> offsets() {
        return OFFSETS;
    }

    /**
     * 按已冻结的几何倍率取浅碗。1 倍返回原来的 23 块和次序。
     * 非有限或非正倍率回到 1；超过 {@link #SCALE_LIMIT} 时钳到上限。
     */
    public static List<BreakOffset> offsets(float volumeScale) {
        float scale = usableScale(volumeScale);
        if (Math.abs(scale - 1.0F) <= 0.001F) {
            return OFFSETS;
        }
        return List.copyOf(build(scale));
    }

    /** 这次倍率下最远保留块的水平距离平方。 */
    public static long farthestSpan(float volumeScale) {
        long farthest = 0L;
        for (BreakOffset offset : offsets(volumeScale)) {
            farthest = Math.max(farthest, spanOf(offset));
        }
        return farthest;
    }

    private static List<BreakOffset> build() {
        return build(1.0F);
    }

    private static List<BreakOffset> build(float volumeScale) {
        float scale = usableScale(volumeScale);
        double radius = HORIZONTAL_LIMIT * (double) scale;
        double depth = DEPTH_LIMIT * (double) scale;
        double radiusSquared = radius * radius;
        int horizontalReach = (int) Math.floor(radius + 1.0E-8D);
        int depthReach = (int) Math.floor(depth + 1.0E-8D);
        ArrayList<BreakOffset> gathered = new ArrayList<>();
        for (int east = -horizontalReach; east <= horizontalReach; east++) {
            for (int south = -horizontalReach; south <= horizontalReach; south++) {
                long span = (long) east * east + (long) south * south;
                if (span > radiusSquared + 1.0E-8D) {
                    continue;
                }
                for (int down = 0; down <= depthReach; down++) {
                    double depthLimit = depth * (radiusSquared - span) / radiusSquared;
                    if (down <= depthLimit + 1.0E-8D) {
                        gathered.add(new BreakOffset(east, down, south));
                    }
                }
            }
        }
        gathered.sort(BreakGroundShape::nearer);
        int cap = blockCap(scale);
        if (gathered.size() > cap) {
            return new ArrayList<>(gathered.subList(0, cap));
        }
        return gathered;
    }

    /** 1 倍保持 32。更大的有限倍率按面积放大，但不超过 {@link #SCALED_BLOCK_LIMIT}。 */
    public static int blockCap(float volumeScale) {
        float scale = usableScale(volumeScale);
        if (scale <= 1.0F) {
            return BLOCK_CAP;
        }
        double grown = (double) BLOCK_CAP * (double) scale * (double) scale;
        if (grown >= SCALED_BLOCK_LIMIT) {
            return SCALED_BLOCK_LIMIT;
        }
        return (int) Math.ceil(grown);
    }

    private static float usableScale(float volumeScale) {
        if (!Float.isFinite(volumeScale) || volumeScale <= 0.0F) {
            return 1.0F;
        }
        if (volumeScale > SCALE_LIMIT) {
            return SCALE_LIMIT;
        }
        return volumeScale;
    }

    private static int nearer(BreakOffset left, BreakOffset right) {
        int spanOrder = Long.compare(spanOf(left), spanOf(right));
        if (spanOrder != 0) {
            return spanOrder;
        }
        if (left.downSteps() != right.downSteps()) {
            return Integer.compare(left.downSteps(), right.downSteps());
        }
        if (left.eastSteps() != right.eastSteps()) {
            return Integer.compare(left.eastSteps(), right.eastSteps());
        }
        return Integer.compare(left.southSteps(), right.southSteps());
    }

    private static long spanOf(BreakOffset offset) {
        return (long) offset.eastSteps() * offset.eastSteps() + (long) offset.southSteps() * offset.southSteps();
    }

    public record BreakOffset(int eastSteps, int downSteps, int southSteps) {
    }
}
