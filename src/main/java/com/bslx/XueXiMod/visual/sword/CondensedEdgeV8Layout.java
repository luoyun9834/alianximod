package com.bslx.XueXiMod.visual.sword;

/**
 * 凝锋 v8 的客户端比例。
 * 确认版以 16 模型单位为 1 格，锋尖在网格原点，主锋和两尾沿负 X 展开。
 */
public final class CondensedEdgeV8Layout {
    public static final int VISUAL = 12;
    public static final double MODEL_UNITS_PER_BLOCK = 16.0D;
    /** 三件全展的最远顶点离锋尖 180.36 模型单位。 */
    public static final double FULL_LENGTH_BLOCKS = 180.36D / MODEL_UNITS_PER_BLOCK;
    /** 全展上下各约 1.177 格，左右各约 1.032 格。 */
    public static final double FULL_HALF_HEIGHT_BLOCKS = 18.8299D / MODEL_UNITS_PER_BLOCK;
    public static final double FULL_HALF_THICKNESS_BLOCKS = 21.42657D / MODEL_UNITS_PER_BLOCK;
    /** 视觉样机的刀上出手点，只用于近眼挡位，不改命中体起点。 */
    public static final double EYE_RELEASE_BLOCKS = 0.75591D;
    /** 长程携带组满展的时刻。实际终止更早时按已飞距离截断。 */
    public static final double FULL_OPEN_SECONDS = 0.147D;
    public static final double BACK_OPEN_SECONDS = 0.050D;
    public static final double UNDER_OPEN_SECONDS = 0.125D;

    private CondensedEdgeV8Layout() {
    }

    /** 按已飞距离和当前速度推算离手时间。终止当下仍可以把尾裁掉。 */
    public static double flightSeconds(double traveledBlocks, double speedBlocksPerTick) {
        if (!Double.isFinite(traveledBlocks) || traveledBlocks <= 0.0D
                || !Double.isFinite(speedBlocksPerTick) || speedBlocksPerTick <= 0.0D) {
            return 0.0D;
        }
        return traveledBlocks / (speedBlocksPerTick * 20.0D);
    }

    public static double lengthScale(double flightSeconds) {
        return segment(flightSeconds, new double[] {0.0D, 0.020D, 0.050D, 0.075D, 0.100D, 0.125D, 0.147D},
                new double[] {0.001D, 0.116D, 0.315D, 0.505D, 0.675D, 0.855D, 1.0D});
    }

    public static double crossScale(double flightSeconds) {
        return segment(flightSeconds, new double[] {0.0D, 0.020D, 0.050D, 0.075D, 0.100D, 0.125D, 0.147D},
                new double[] {0.12D, 0.64D, 0.98D, 1.035D, 1.035D, 1.012D, 1.0D});
    }

    public static double tailLength(double flightSeconds, boolean upperTail) {
        return upperTail
                ? segment(flightSeconds, new double[] {0.0D, 0.020D, 0.050D}, new double[] {0.48D, 0.82D, 1.0D})
                : segment(flightSeconds, new double[] {0.0D, 0.020D, 0.050D, 0.075D, 0.100D, 0.125D},
                        new double[] {0.21D, 0.36D, 0.65D, 0.85D, 0.965D, 1.0D});
    }

    public static double tailCross(double flightSeconds, boolean upperTail) {
        return upperTail
                ? segment(flightSeconds, new double[] {0.0D, 0.020D, 0.050D}, new double[] {0.90D, 0.96D, 1.0D})
                : segment(flightSeconds, new double[] {0.0D, 0.020D, 0.050D, 0.075D, 0.100D, 0.125D},
                        new double[] {0.78D, 0.83D, 0.90D, 0.96D, 1.0D, 1.0D});
    }

    public static double tailRollDegrees(double flightSeconds, boolean upperTail) {
        return upperTail
                ? segment(flightSeconds, new double[] {0.0D, 0.020D, 0.050D}, new double[] {7.0D, 4.0D, 0.0D})
                : segment(flightSeconds, new double[] {0.0D, 0.020D, 0.050D, 0.075D, 0.100D, 0.125D},
                        new double[] {-11.0D, -8.0D, -5.0D, -2.0D, -0.8D, 0.0D});
    }

    private static double segment(double time, double[] times, double[] values) {
        if (!Double.isFinite(time) || time <= times[0]) {
            return values[0];
        }
        if (time >= times[times.length - 1]) {
            return values[values.length - 1];
        }
        for (int index = 1; index < times.length; index++) {
            if (time <= times[index]) {
                double span = times[index] - times[index - 1];
                double amount = span <= 1.0E-8D ? 0.0D : (time - times[index - 1]) / span;
                return values[index - 1] + (values[index] - values[index - 1]) * amount;
            }
        }
        return values[values.length - 1];
    }
}
