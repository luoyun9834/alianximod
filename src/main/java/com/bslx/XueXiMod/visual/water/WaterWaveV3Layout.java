package com.bslx.XueXiMod.visual.water;

/**
 * 浪 v3 确认版的空间帧。实扣 1 和 20 点各有 17 帧，第 18 帧透明。
 * 中间档按同一帧号在两档之间等比例走，不改命中公式。
 */
public final class WaterWaveV3Layout {
    public static final int VISUAL = 10;
    public static final int FRAME_COUNT = 18;
    public static final int FRAME_MILLIS = 80;
    public static final int PLAY_MILLIS = FRAME_COUNT * FRAME_MILLIS;
    public static final float MINIMUM_SPENT = 1.0F;
    public static final float MAXIMUM_SPENT = 20.0F;
    /** 水根在脚前 0.375 格，确认版坐标里已经写成 6 模型单位。 */
    public static final float WATER_ROOT_BLOCKS = 6.0F / 16.0F;

    private WaterWaveV3Layout() {
    }

    /** 实扣小于 1 点不显示；1 点完全用小浪，20 点完全用大浪。 */
    public static float blend(float spent) {
        if (!(spent >= MINIMUM_SPENT)) {
            return 0.0F;
        }
        float clamped = Math.min(MAXIMUM_SPENT, spent);
        return (clamped - MINIMUM_SPENT) / (MAXIMUM_SPENT - MINIMUM_SPENT);
    }

    /** 一次播放里的帧号。超过 1.44 秒后不再返回可画帧。 */
    public static int frame(long ageMillis) {
        if (ageMillis < 0L || ageMillis >= PLAY_MILLIS) {
            return -1;
        }
        return (int) (ageMillis / FRAME_MILLIS);
    }
}
