package com.bslx.XueXiMod.shu.technique.release.water.stillness;

/** 静守化解水势：`min(cap, base + ceil(max(0, rawDamage - threshold) * slope))`。 */
public final class WaterStillnessMath {
    private WaterStillnessMath() {
    }

    public static int resolveCost(float rawDamage) {
        int baseCost = WaterStillnessBalance.resolveBase();
        int cappedCost = WaterStillnessBalance.resolveCap();
        if (!Float.isFinite(rawDamage) || rawDamage <= 0.0F) {
            return clampCost(baseCost, cappedCost);
        }
        double threshold = WaterStillnessBalance.resolveThreshold();
        double overflow = Math.max(0.0D, rawDamage - threshold);
        double scaled = overflow * WaterStillnessBalance.resolveSlope();
        int extraCost = (int) Math.ceil(scaled - 1.0E-9D);
        if (extraCost < 0) {
            extraCost = 0;
        }
        long quoted = (long) baseCost + extraCost;
        if (quoted > Integer.MAX_VALUE) {
            return clampCost(Integer.MAX_VALUE, cappedCost);
        }
        return clampCost((int) quoted, cappedCost);
    }

    public static boolean heavyMelee(float rawDamage) {
        return Float.isFinite(rawDamage) && rawDamage >= WaterStillnessBalance.heavyThreshold();
    }

    private static int clampCost(int quoted, int cappedCost) {
        int quotedCost = Math.max(0, quoted);
        if (cappedCost <= 0) {
            return 0;
        }
        return Math.min(cappedCost, quotedCost);
    }
}
