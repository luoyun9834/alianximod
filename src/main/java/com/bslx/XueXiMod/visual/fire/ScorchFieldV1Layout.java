package com.bslx.XueXiMod.visual.fire;

/**
 * 灼地确认版的地表、矮火和收星映射。姿态只跟场龄走，不改宿主寿命。
 */
public final class ScorchFieldV1Layout {
    public static final int SOURCE_FRAMES = 51;
    public static final int POSE_COUNT = 21;
    public static final int ATLAS_COLUMNS = 8;
    public static final int FIELD_FRAME = 64;
    public static final int VENT_WIDTH = 16;
    public static final int VENT_HEIGHT = 12;
    public static final int VENT_ATLAS_HEIGHT = 252;
    public static final float GROUND_LIFT = 0.04F;
    public static final float PRIMARY_WIDTH = 16.0F / 16.0F;
    public static final float PRIMARY_HEIGHT = 12.0F / 16.0F;
    public static final float SECONDARY_WIDTH = 6.8F / 16.0F;
    public static final float SECONDARY_HEIGHT = 7.2F / 16.0F;
    public static final float SECONDARY_LIFT = 0.08F / 16.0F;
    public static final float SECONDARY_YAW = 67.0F;
    public static final int[] ROOT_U = {24, 43, 13, 49};
    public static final int[] ROOT_V = {39, 26, 20, 44};
    public static final float[] ROOT_YAW = {-17.0F, 14.0F, 34.0F, -33.0F};
    public static final int[] LAUNCH_DELAY = {0, 1, 2};
    public static final int[] FLIGHT_TICKS = {6, 7, 6};
    public static final float[] ARCH = {3.2F, 3.66F, 4.12F};
    public static final float[] CINDER_WIDTH = {0.244F, 0.219F, 0.206F};
    public static final int[] CINDER_SLOT = {0, 1, 0};

    private static final int[] POSE = {
            1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13,
            6, 7, 8, 9, 10, 11, 12, 13,
            6, 7, 8, 9, 10, 11, 12, 13,
            6, 7, 8, 9, 10, 11, 12, 13,
            6, 7, 8, 9, 10, 11,
            14, 15, 16, 17, 18, 19, 20,
            0
    };

    private ScorchFieldV1Layout() {
    }

    /** 默认 100 tick 的姿态。0 是空场，寿命末帧不再画火。 */
    public static int pose(double age, long lifeSpan) {
        if (!(age >= 0.0D) || lifeSpan < 1L) {
            return 0;
        }
        double scaled = age * (SOURCE_FRAMES - 1) / lifeSpan;
        int sourceFrame = (int) Math.floor(scaled);
        if (sourceFrame < 0) {
            sourceFrame = 0;
        }
        if (sourceFrame >= POSE.length) {
            sourceFrame = POSE.length - 1;
        }
        return POSE[sourceFrame];
    }

    public static float fieldLeft(int poseIndex) {
        return (poseIndex % ATLAS_COLUMNS) * FIELD_FRAME / 512.0F;
    }

    public static float fieldTop(int poseIndex) {
        return (poseIndex / ATLAS_COLUMNS) * FIELD_FRAME / 192.0F;
    }

    public static float ventLeft(int rootIndex) {
        return rootIndex * VENT_WIDTH / 64.0F;
    }

    public static float ventTop(int poseIndex) {
        return poseIndex * VENT_HEIGHT / (float) VENT_ATLAS_HEIGHT;
    }
}
