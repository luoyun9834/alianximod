package com.bslx.XueXiMod.shu.technique.release.water.stillness;

import com.bslx.XueXiMod.shu.technique.release.deflection.GuardSkipMark;
import com.bslx.XueXiMod.shu.technique.release.deflection.IncomingStrikeOffer;
import com.bslx.XueXiMod.shu.technique.release.deflection.PriorityStrikeClaim;
import com.bslx.XueXiMod.shu.technique.release.deflection.PriorityStrikeClaims;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import net.minecraft.server.level.ServerPlayer;

/**
 * 静守息澜登记在若水之后。
 * 若水窗口先认下时这里不会被问到；水势不足或尚未静守时返回假，交给水环。
 */
public final class WaterStillnessClaim implements PriorityStrikeClaim {
    public static final WaterStillnessClaim INSTANCE = new WaterStillnessClaim();
    public static final int PRIORITY = 200;

    private WaterStillnessClaim() {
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
        if (!WaterStillnessRuntime.available(offer) || !(offer.defender() instanceof ServerPlayer player)) {
            return false;
        }
        return !WaterStillnessRuntime.movedPastRecordedAnchor(player);
    }

    @Override
    public boolean claim(IncomingStrikeOffer offer) {
        if (!available(offer) || !(offer.defender() instanceof ServerPlayer player)) {
            return false;
        }
        float rawDamage = offer.rawDamage();
        int quotedCost = WaterStillnessMath.resolveCost(rawDamage);
        if (quotedCost > 0) {
            WaterMomentum.Settlement settlement = WaterMomentum.settle(player, quotedCost, 0.0F);
            if (!settlement.paid()) {
                return false;
            }
        }
        if (offer.kind() == IncomingStrikeOffer.Kind.MELEE && WaterStillnessMath.heavyMelee(rawDamage)) {
            WaterStillnessRuntime.lag(offer.attacker());
        }
        WaterStillnessRuntime.feedback(player, offer);
        if (!offer.settleNow()) {
            GuardSkipMark.stage(player, offer.source(), 0.0F);
        }
        return true;
    }
}
