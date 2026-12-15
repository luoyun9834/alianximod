package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoAttach.RawBox;

/**
 * 灼灼桃花插枝的对侧木端。入体轴是第一段 WOOD 轴的本地 +Y，
 * 不是根到花托的弦线。只返回木端矩阵。
 */
public final class PeachZhuozhuoPierce {
    public static final float BACK_SCALE = 0.65F;

    private PeachZhuozhuoPierce() {
    }

    /**
     * 行主序 4×4，平移单位是部位局部格。{@code axisDegrees} 是 WOOD 轴节点的 XYZ 度，
     * 旋转顺序为 Rz·Ry·Rx。无有效交点或方向近零时返回 null。
     */
    public static float[] exitRoot(float[] frontRoot, float[] axisDegrees, RawBox box) {
        float[] direction = growthDirection(frontRoot, axisDegrees);
        if (direction == null || box == null) {
            return null;
        }
        float originX = frontRoot[3];
        float originY = frontRoot[7];
        float originZ = frontRoot[11];
        if (!finite(originX) || !finite(originY) || !finite(originZ)) {
            return null;
        }
        float[] exit = exitDistance(originX, originY, originZ, direction[0], direction[1], direction[2], box);
        if (exit == null) {
            return null;
        }
        float inset = Math.min(PeachZhuozhuoMath.INSET_BLOCKS, exit[1] * 0.45F);
        float travel = exit[0] - inset;
        if (!finite(travel) || travel <= 1.0E-5F) {
            return null;
        }
        float[] turned = turnAbout(frontRoot, direction[0], direction[1], direction[2]);
        if (turned == null) {
            return null;
        }
        float[] root = new float[16];
        System.arraycopy(turned, 0, root, 0, 3);
        System.arraycopy(turned, 3, root, 4, 3);
        System.arraycopy(turned, 6, root, 8, 3);
        root[3] = originX - travel * direction[0];
        root[7] = originY - travel * direction[1];
        root[11] = originZ - travel * direction[2];
        root[15] = 1.0F;
        return finiteMatrix(root) ? root : null;
    }

    /** D = normalize(Rfront · Rz·Ry·Rx · (0,1,0))。 */
    public static float[] growthDirection(float[] frontRoot, float[] axisDegrees) {
        if (frontRoot == null || frontRoot.length < 12 || axisDegrees == null || axisDegrees.length < 3) {
            return null;
        }
        float[] local = axisY(axisDegrees);
        float directionX = frontRoot[0] * local[0] + frontRoot[1] * local[1] + frontRoot[2] * local[2];
        float directionY = frontRoot[4] * local[0] + frontRoot[5] * local[1] + frontRoot[6] * local[2];
        float directionZ = frontRoot[8] * local[0] + frontRoot[9] * local[1] + frontRoot[10] * local[2];
        float directionLength = length(directionX, directionY, directionZ);
        if (!finite(directionLength) || directionLength < 1.0E-6F) {
            return null;
        }
        return new float[] {directionX / directionLength, directionY / directionLength, directionZ / directionLength};
    }

    /**
     * 从表面点沿入体反向求对侧交点。返回 {tPx, hPx, Dx, Dy, Dz}。
     * h = min(0.368 / dot(normal, D), 0.45t)；无效弦或法线不朝外时返回 null。
     */
    public static float[] placedChord(float[] surfacePx, float[] direction, float[] normal, RawBox box) {
        if (surfacePx == null || surfacePx.length < 3 || direction == null || direction.length < 3
                || normal == null || normal.length < 3 || box == null) {
            return null;
        }
        float[] unit = unitVector(direction[0], direction[1], direction[2]);
        if (unit == null) {
            return null;
        }
        float incidence = normal[0] * unit[0] + normal[1] * unit[1] + normal[2] * unit[2];
        if (!(incidence > 1.0E-4F)) {
            return null;
        }
        float[] span = exitDistance(surfacePx[0] / 16.0F, surfacePx[1] / 16.0F, surfacePx[2] / 16.0F,
                unit[0], unit[1], unit[2], box);
        if (span == null) {
            return null;
        }
        float leavePx = span[0] * 16.0F;
        float insetPx = Math.min(0.368F / incidence, leavePx * 0.45F);
        if (!finite(leavePx) || !finite(insetPx) || !(insetPx > 0.0F) || !(insetPx < leavePx)) {
            return null;
        }
        return new float[] {leavePx, insetPx, unit[0], unit[1], unit[2]};
    }

    /** 与正面同比例的木端尺寸。不传给花托或落点。 */
    public static float backScale(float frontSprigScale) {
        if (!finite(frontSprigScale) || frontSprigScale <= PeachZhuozhuoNodePose.HIDDEN_SCALE) {
            return 0.0F;
        }
        return frontSprigScale;
    }

    private static float[] unitVector(float x, float y, float z) {
        float length = length(x, y, z);
        if (!finite(length) || length < 1.0E-6F) {
            return null;
        }
        return new float[] {x / length, y / length, z / length};
    }

    private static float[] exitDistance(float originX, float originY, float originZ, float directionX,
                                        float directionY, float directionZ, RawBox box) {
        float minX = Math.min(box.minX(), box.maxX()) / 16.0F;
        float minY = Math.min(box.minY(), box.maxY()) / 16.0F;
        float minZ = Math.min(box.minZ(), box.maxZ()) / 16.0F;
        float maxX = Math.max(box.minX(), box.maxX()) / 16.0F;
        float maxY = Math.max(box.minY(), box.maxY()) / 16.0F;
        float maxZ = Math.max(box.minZ(), box.maxZ()) / 16.0F;
        float[] spanX = slab(originX, -directionX, minX, maxX);
        float[] spanY = slab(originY, -directionY, minY, maxY);
        float[] spanZ = slab(originZ, -directionZ, minZ, maxZ);
        if (spanX == null || spanY == null || spanZ == null) {
            return null;
        }
        float enter = Math.max(spanX[0], Math.max(spanY[0], spanZ[0]));
        float leave = Math.min(spanX[1], Math.min(spanY[1], spanZ[1]));
        if (!finite(enter) || !finite(leave) || leave < enter - 1.0E-5F || leave <= 1.0E-5F) {
            return null;
        }
        if (enter > 0.03F) {
            return null;
        }
        float chord = leave - enter;
        return chord <= 1.0E-5F ? null : new float[] {leave, chord};
    }

    private static float[] slab(float origin, float direction, float minimum, float maximum) {
        if (!finite(origin) || !finite(direction) || !finite(minimum) || !finite(maximum)) {
            return null;
        }
        if (Math.abs(direction) < 1.0E-8F) {
            return origin < minimum - 1.0E-5F || origin > maximum + 1.0E-5F ? null : new float[] {
                    Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY};
        }
        float near = (minimum - origin) / direction;
        float far = (maximum - origin) / direction;
        return near <= far ? new float[] {near, far} : new float[] {far, near};
    }

    /** Q 绕 normalize(D × 部位 +Y) 转 π，再左乘正面旋转。 */
    private static float[] turnAbout(float[] frontRoot, float directionX, float directionY, float directionZ) {
        float axisX = -directionZ;
        float axisY = 0.0F;
        float axisZ = directionX;
        float axisLength = length(axisX, axisY, axisZ);
        if (axisLength < 1.0E-6F) {
            axisX = 0.0F;
            axisY = directionZ;
            axisZ = -directionY;
            axisLength = length(axisX, axisY, axisZ);
        }
        if (!finite(axisLength) || axisLength < 1.0E-6F) {
            return null;
        }
        axisX /= axisLength;
        axisY /= axisLength;
        axisZ /= axisLength;
        float[] turned = new float[9];
        for (int column = 0; column < 3; column++) {
            float sourceX = frontRoot[column];
            float sourceY = frontRoot[4 + column];
            float sourceZ = frontRoot[8 + column];
            float across = sourceX * axisX + sourceY * axisY + sourceZ * axisZ;
            turned[column] = 2.0F * across * axisX - sourceX;
            turned[3 + column] = 2.0F * across * axisY - sourceY;
            turned[6 + column] = 2.0F * across * axisZ - sourceZ;
        }
        return finiteMatrix(turned) ? turned : null;
    }

    private static float[] axisY(float[] degrees) {
        double x = Math.toRadians(degrees[0]);
        double y = Math.toRadians(degrees[1]);
        double z = Math.toRadians(degrees[2]);
        double rx1 = Math.cos(x);
        double rx2 = Math.sin(x);
        double ry0 = Math.sin(y) * rx2;
        double ry1 = rx1;
        double ry2 = Math.cos(y) * rx2;
        return new float[] {
                (float) (Math.cos(z) * ry0 - Math.sin(z) * ry1),
                (float) (Math.sin(z) * ry0 + Math.cos(z) * ry1),
                (float) ry2
        };
    }

    private static boolean finiteMatrix(float[] values) {
        for (float value : values) {
            if (!finite(value)) {
                return false;
            }
        }
        return true;
    }

    private static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static float length(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
}
