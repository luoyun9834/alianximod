package com.bslx.XueXiMod.shu.technique.release.deflection;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * 可注册的优先承接表。先按优先级，再按登记顺序询问，第一个认下的停止后续护体。
 */
public final class PriorityStrikeClaims {
    private static final ArrayList<PriorityStrikeClaim> CLAIMS = new ArrayList<>();

    private PriorityStrikeClaims() {
    }

    /** 同一实例只登记一次。空实现忽略。 */
    public static void register(PriorityStrikeClaim claim) {
        if (claim == null || CLAIMS.contains(claim)) {
            return;
        }
        CLAIMS.add(claim);
        CLAIMS.sort(Comparator.comparingInt(PriorityStrikeClaim::priority));
    }

    /**
     * 只看有没有优先候选。不调用真正的认领，因此不会提前收窗、扣势或反击。
     */
    public static boolean available(IncomingStrikeOffer offer) {
        if (offer == null || offer.defender() == null || offer.source() == null) {
            return false;
        }
        for (PriorityStrikeClaim claim : CLAIMS) {
            try {
                if (claim.available(offer)) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // 一个坏实现不能挡住后面的候选查询。
            }
        }
        return false;
    }

    /** 有承接者认下时返回真。承接者抛错时跳过，继续问后面的。 */
    public static boolean claim(IncomingStrikeOffer offer) {
        if (offer == null || offer.defender() == null || offer.source() == null) {
            return false;
        }
        for (PriorityStrikeClaim claim : CLAIMS) {
            try {
                if (claim.claim(offer)) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // 一个坏实现不能挡住后面的承接者，也不能让护体误接。
            }
        }
        return false;
    }
}
