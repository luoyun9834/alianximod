package com.bslx.XueXiMod.shu.technique.release.water.gentle;

import com.bslx.XueXiMod.shu.technique.release.deflection.IncomingStrikeOffer;
import com.bslx.XueXiMod.shu.technique.release.deflection.PriorityStrikeClaim;
import com.bslx.XueXiMod.shu.technique.release.deflection.PriorityStrikeClaims;

/**
 * 若水登记到优先承接表。静守息澜以后用更小的 priority 排在前面。
 */
public final class WaterGentleClaim implements PriorityStrikeClaim {
    public static final WaterGentleClaim INSTANCE = new WaterGentleClaim();
    public static final int PRIORITY = 100;

    private WaterGentleClaim() {
    }

    public static void register() {
        PriorityStrikeClaims.register(INSTANCE);
    }

    @Override
    public int priority() {
        return PRIORITY;
    }

    @Override
    public boolean available(IncomingStrikeOffer offer) {
        return WaterGentleWindow.available(offer);
    }

    @Override
    public boolean claim(IncomingStrikeOffer offer) {
        return WaterGentleWindow.claim(offer);
    }
}
