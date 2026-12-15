package com.bslx.XueXiMod.client.playeranim;

import org.joml.Matrix4f;

/** 灼灼桃花第一人称投影补偿。只放大 x/y，不改视点和近远裁剪。 */
public final class PlayerAnimFpProjection {
    public static final double REFERENCE_HALF_DEGREES = 34.0D;
    private static final double UNCHANGED = 1.0E-3D;

    private PlayerAnimFpProjection() {
    }

    /** k = tan(fov/2) / tan(34°)。68° 时为 1。 */
    public static double scale(double verticalFovDegrees) {
        return Math.tan(Math.toRadians(verticalFovDegrees) * 0.5D)
                / Math.tan(Math.toRadians(REFERENCE_HALF_DEGREES));
    }

    public static boolean changes(double verticalFovDegrees) {
        return Math.abs(scale(verticalFovDegrees) - 1.0D) >= UNCHANGED;
    }

    public static Matrix4f scale(Matrix4f projection, double verticalFovDegrees) {
        float factor = (float) scale(verticalFovDegrees);
        return new Matrix4f().scaling(factor, factor, 1.0F).mul(projection, new Matrix4f());
    }

    public static Matrix4f forPass(boolean peachFirstPerson, Matrix4f projection, double verticalFovDegrees) {
        if (!peachFirstPerson || !changes(verticalFovDegrees)) {
            return new Matrix4f(projection);
        }
        return scale(projection, verticalFovDegrees);
    }
}
