package com.bslx.XueXiMod.visual.fire;

/**
 * 热波裂锋环浪 v3 的确认几何。半径是视觉相位，不改命中时机。
 */
public final class ShockRingV3Layout {
    public static final int FRAME_COUNT = 16;
    public static final int SEGMENT_COUNT = 32;
    public static final int FLOOR_FRAME = 96;
    public static final int CREST_WIDTH = 256;
    public static final int CREST_FRAME = 8;
    public static final float FLOOR_CENTER = 48.0F;
    public static final float PLANE_ABOVE_BIRTH = 0.05F;
    public static final float LOWER_ABOVE_BASE = 0.006F;
    public static final float UPPER_ABOVE_BASE = 0.28725F;
    public static final float LOWER_INSET = 0.72F;
    public static final float UPPER_INSET = 2.80F;
    private static final float[] PHASE_RADIUS_PIXELS = {
            18.2F, 19.8F, 22.2F, 25.3F, 28.5F, 31.7F, 34.8F, 37.5F,
            39.9F, 42.0F, 43.7F, 45.0F, 45.9F, 46.75F, 47.35F, 47.9F
    };

    private ShockRingV3Layout() {
    }

    public static int frame(int ageTicks, float partialTick, int durationTicks) {
        if (durationTicks <= 0) {
            return -1;
        }
        float elapsed = ageTicks + partialTick;
        if (elapsed < 0.0F || elapsed >= durationTicks) {
            return -1;
        }
        int frame = (int) Math.floor(elapsed * FRAME_COUNT / durationTicks);
        if (frame < 0) {
            return 0;
        }
        return Math.min(frame, FRAME_COUNT - 1);
    }

    public static float phaseRadiusPixels(int frame) {
        if (frame < 0 || frame >= PHASE_RADIUS_PIXELS.length) {
            return 0.0F;
        }
        return PHASE_RADIUS_PIXELS[frame];
    }

    public static float pixelScale(float halfSpan) {
        return halfSpan / FLOOR_CENTER;
    }

    public static float lowerRadius(int frame, float halfSpan) {
        return (phaseRadiusPixels(frame) - LOWER_INSET) * pixelScale(halfSpan);
    }

    public static float upperRadius(int frame, float halfSpan) {
        return (phaseRadiusPixels(frame) - UPPER_INSET) * pixelScale(halfSpan);
    }

    public static float floorLeft() {
        return 0.0F;
    }

    public static float floorRight() {
        return 1.0F;
    }

    public static float floorTop(int frame) {
        return frame / (float) FRAME_COUNT;
    }

    public static float floorBottom(int frame) {
        return (frame + 1) / (float) FRAME_COUNT;
    }

    public static float floorTextureV(int frame, float localZ) {
        if (localZ >= 0.0F) {
            return floorTop(frame);
        }
        return floorBottom(frame);
    }

    public static double samplePlaneY(double birthY) {
        return birthY + PLANE_ABOVE_BIRTH;
    }

    public static float crestLeft(int segment) {
        return segment / (float) SEGMENT_COUNT;
    }

    public static float crestRight(int segment) {
        return (segment + 1) / (float) SEGMENT_COUNT;
    }

    public static float crestTop(int frame) {
        return frame / (float) FRAME_COUNT;
    }

    public static float crestBottom(int frame) {
        return (frame + 1) / (float) FRAME_COUNT;
    }
}
