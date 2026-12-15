package com.bslx.XueXiMod.client;

import org.joml.Vector4f;

/** 列剑接入里可离线验证的高度、图格和护手计算。运行渲染直接调用这里。 */
final class SwordArrayMath {
    static final int LIFT_ROW = 0;
    static final int SEAT_ROW = 1;
    static final int RISE_MILLIS = 480;
    static final int LIFT_DELAY_MILLIS = 480;
    static final int[] ROW_CELL_MILLIS = {80, 40};
    private static final int LIVE_CELLS = 5;
    private static final float MODEL_UNIT = 1.0F / 16.0F;
    private static final float[] ITEM_SOCKET = {-2.325F, -2.325F, 0.62F};
    private static final int HOVER = 0;

    private SwordArrayMath() {
    }

    static final class Cue {
        boolean rising;
        long startedMillis = -1L;
        double sourceY;
        double targetY;
    }

    static boolean selectable(int state) {
        return state == HOVER || state == 1 || state == 2;
    }

    static boolean begin(Cue cue, int fromState, double sourceY, double targetY, long now) {
        if (cue == null || !selectable(fromState)) {
            return false;
        }
        cue.startedMillis = now;
        cue.rising = fromState != HOVER;
        cue.sourceY = sourceY;
        cue.targetY = targetY;
        if (cue.rising && Math.abs(targetY - sourceY - 2.0D) > 0.05D) {
            cue.rising = false;
        }
        return true;
    }

    static double displayedY(Cue cue, double interpolatedY, float progress) {
        if (cue == null || !cue.rising || cue.startedMillis < 0L) {
            return interpolatedY;
        }
        float clamped = Math.max(0.0F, Math.min(1.0F, progress));
        float smooth = clamped * clamped * (3.0F - 2.0F * clamped);
        double originalY = cue.targetY - 2.0D;
        if (Math.abs(cue.sourceY - originalY) <= 0.05D) {
            originalY = cue.sourceY;
        }
        return originalY + (cue.targetY - originalY) * smooth;
    }

    static int inkRow(Cue cue, long age) {
        if (cue == null || cue.startedMillis < 0L) {
            return -1;
        }
        int row = !cue.rising || age >= LIFT_DELAY_MILLIS ? SEAT_ROW : LIFT_ROW;
        long rowAge = row == LIFT_ROW ? age : age - (cue.rising ? LIFT_DELAY_MILLIS : 0L);
        int cellMillis = ROW_CELL_MILLIS[row];
        if (rowAge < 0L || rowAge >= (long) LIVE_CELLS * cellMillis) {
            return -1;
        }
        return row;
    }

    static float[] transformedGuard(
            float rotationX, float rotationY, float rotationZ,
            float translationX, float translationY, float translationZ,
            float scaleX, float scaleY, float scaleZ,
            float rightRotationX, float rightRotationY, float rightRotationZ) {
        Vector4f point = new Vector4f(
                ITEM_SOCKET[0] * MODEL_UNIT,
                ITEM_SOCKET[1] * MODEL_UNIT,
                ITEM_SOCKET[2] * MODEL_UNIT,
                1.0F);
        point.add(translationX, translationY, translationZ, 0.0F);
        point.rotate(rotation(rotationX, rotationY, rotationZ));
        point.mul(new Vector4f(scaleX, scaleY, scaleZ, 1.0F));
        point.rotate(rotation(rightRotationX, rightRotationY, rightRotationZ));
        point.add(-0.5F, -0.5F, -0.5F, 0.0F);
        return new float[] {point.x(), point.y(), point.z()};
    }

    private static org.joml.Quaternionf rotation(float degreesX, float degreesY, float degreesZ) {
        return new org.joml.Quaternionf().rotationXYZ(
                degreesX * ((float) Math.PI / 180.0F),
                degreesY * ((float) Math.PI / 180.0F),
                degreesZ * ((float) Math.PI / 180.0F));
    }
}
