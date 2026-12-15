package com.bslx.XueXiMod.visual.sword;

/**
 * 飞锋 v2 「一线破空」的客户端比例。
 * 确认版以 16 模型单位为 1 格，锋尖在网格原点，尾迹沿负 X 向后。
 */
public final class FlyingEdgeV2Layout {
    public static final int VISUAL = 11;
    public static final double MODEL_UNITS_PER_BLOCK = 16.0D;
    /** 锋尖飞出 10 格时整道视觉第一次展至全长。 */
    public static final double FULL_TRAVEL_BLOCKS = 10.0D;
    /** 全长时最远顶点离锋尖 146 模型单位。 */
    public static final double FULL_LENGTH_BLOCKS = 146.0D / MODEL_UNITS_PER_BLOCK;
    /** 全长时上下各约 1.156 格，左右各约 0.508 格。 */
    public static final double FULL_HALF_HEIGHT_BLOCKS = 18.5D / MODEL_UNITS_PER_BLOCK;
    public static final double FULL_HALF_THICKNESS_BLOCKS = 8.125D / MODEL_UNITS_PER_BLOCK;
    /** 未飞满 10 格时的最短可见切片，不把完整尾迹压成一个点。 */
    public static final double MINIMUM_VISIBLE_SCALE = 0.08D;

    private FlyingEdgeV2Layout() {
    }

    /** 已飞距离占 10 格全长的比例。不超过 1，也不会因为刚出手而变成 0。 */
    public static double lengthScale(double traveledBlocks) {
        if (!Double.isFinite(traveledBlocks) || traveledBlocks <= 0.0D) {
            return MINIMUM_VISIBLE_SCALE;
        }
        double scale = traveledBlocks / FULL_TRAVEL_BLOCKS;
        if (scale < MINIMUM_VISIBLE_SCALE) {
            return MINIMUM_VISIBLE_SCALE;
        }
        return Math.min(1.0D, scale);
    }
}
