package com.bslx.XueXiMod.network;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 服务端交给显示层的不可变冷却快照。时间统一是主世界 gameTime，区间按 [开始, 结束) 解读。
 */
public record CooldownSnapshot(long gameTime, long revision, List<Carrier> carriers,
                               Map<String, Window> independent) {
    public static final Window INACTIVE = new Window(0L, 0L);

    public CooldownSnapshot {
        carriers = carriers == null || carriers.isEmpty() ? List.of() : List.copyOf(carriers);
        independent = freeze(independent);
    }

    /** 一个载体上的短间隔、整链阻断和原装配格对应的独立宿主。 */
    public static record Carrier(boolean staff, UUID staffId, int inventorySlot, int logicalSlot, boolean peach,
                                 Window gap, Window allBlocked, boolean executing,
                                 Map<Integer, String> independentSlots) {
        public Carrier {
            staffId = Objects.requireNonNull(staffId, "载体身份不能为空");
            if (staff && peach) {
                throw new IllegalArgumentException("法器不能使用桃花混合链");
            }
            gap = gap == null ? INACTIVE : gap;
            allBlocked = allBlocked == null ? INACTIVE : allBlocked;
            independentSlots = freezeSlots(independentSlots);
        }
    }

    /** 一段冷却。不活动时两端都是 0。 */
    public static record Window(long startTick, long readyTick) {
    }

    private static Map<String, Window> freeze(Map<String, Window> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, Window> copied = new LinkedHashMap<>();
        for (Map.Entry<String, Window> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null) {
                continue;
            }
            copied.put(entry.getKey(), entry.getValue());
        }
        return Collections.unmodifiableMap(copied);
    }

    private static Map<Integer, String> freezeSlots(Map<Integer, String> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<Integer, String> copied = new LinkedHashMap<>();
        for (Map.Entry<Integer, String> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getKey() < 0 || entry.getValue() == null || entry.getValue().isBlank()) {
                continue;
            }
            copied.put(entry.getKey(), entry.getValue());
        }
        return Collections.unmodifiableMap(copied);
    }
}
