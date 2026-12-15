package com.bslx.XueXiMod.status.wood.resource;

import java.util.EnumMap;
import java.util.Map;

/** 当前维度内一次只读的落英汇总。数量按花谱累加实际剩余，不区分归属。 */
public record PetalCensus(boolean accepted, WoodReject reject, Map<FlowerKind, Integer> totals) {
    public PetalCensus {
        EnumMap<FlowerKind, Integer> copy = new EnumMap<>(FlowerKind.class);
        if (totals != null) {
            for (Map.Entry<FlowerKind, Integer> entry : totals.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
        }
        totals = Map.copyOf(copy);
    }

    public static PetalCensus rejected(WoodReject reject) {
        return new PetalCensus(false, reject == null ? WoodReject.VALIDATION : reject, Map.of());
    }
}
