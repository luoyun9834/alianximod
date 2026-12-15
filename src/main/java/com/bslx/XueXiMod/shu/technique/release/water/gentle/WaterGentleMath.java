package com.bslx.XueXiMod.shu.technique.release.water.gentle;

/**
 * 若水承伤与反击。输入是进入水系减伤和护甲前的实际来袭伤害。
 */
public final class WaterGentleMath {
    public static final float SOFT_CAP = 18.0F;
    public static final float BELOW_KEEP = 0.2F;
    public static final float ABOVE_KEEP = 0.7F;
    public static final float COUNTER_RATIO = 0.8F;
    public static final float COUNTER_FLAT = 2.0F;

    private WaterGentleMath() {
    }

    /** {@code belowKeep * min(D, cap) + aboveKeep * max(0, D - cap)}。 */
    public static float keptDamage(float incoming) {
        if (!Float.isFinite(incoming) || incoming <= 0.0F) {
            return 0.0F;
        }
        float cap = WaterGentleBalance.softCap();
        float below = Math.min(incoming, cap);
        float above = Math.max(0.0F, incoming - cap);
        return WaterGentleBalance.belowKeep() * below + WaterGentleBalance.aboveKeep() * above;
    }

    /** {@code counterRatio * D + counterFlat}，不封顶。 */
    public static float counterDamage(float incoming) {
        if (!Float.isFinite(incoming) || incoming <= 0.0F) {
            return 0.0F;
        }
        return WaterGentleBalance.counterRatio() * incoming + WaterGentleBalance.counterFlat();
    }
}
