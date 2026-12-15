package com.bslx.XueXiMod.visual.water;

/**
 * 排澜 v2 确认版的可见水壳。看稿留白不进运行；成功施放后立刻出水，退尽后清掉。
 */
public final class WaterDisperseV2Layout {
    public static final int FRAME_COUNT = 22;
    public static final int[] FRAME_MILLIS = {
            120, 100, 90, 90, 90, 100, 100, 100, 110, 110, 120,
            140, 190, 170, 150, 140, 130, 120, 120, 130, 140, 200
    };
    public static final int PLAY_MILLIS = sum(FRAME_MILLIS);
    public static final double PATH_LENGTH = 8.0D;
    public static final double PATH_WIDTH = 3.0D;

    private WaterDisperseV2Layout() {
    }

    /** 一次播放里的可见帧。超过 2.76 秒后不再返回可画帧。 */
    public static int frame(long ageMillis) {
        if (ageMillis < 0L || ageMillis >= PLAY_MILLIS) {
            return -1;
        }
        long cursor = ageMillis;
        for (int frameIndex = 0; frameIndex < FRAME_COUNT; frameIndex++) {
            if (cursor < FRAME_MILLIS[frameIndex]) {
                return frameIndex;
            }
            cursor -= FRAME_MILLIS[frameIndex];
        }
        return -1;
    }

    private static int sum(int[] durations) {
        int total = 0;
        for (int duration : durations) {
            total += duration;
        }
        return total;
    }
}
