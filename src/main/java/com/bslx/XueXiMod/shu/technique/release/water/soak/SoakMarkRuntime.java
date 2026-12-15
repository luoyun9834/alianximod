package com.bslx.XueXiMod.shu.technique.release.water.soak;

import com.bslx.XueXiMod.status.WetnessState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.Iterator;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 浸润触发间隔。同一施术者对同一目标在间隔内只施湿一次。
 * 重施不重置剩余间隔；这项共享与重置边界按未确认规则落地。
 */
public final class SoakMarkRuntime {
    private static final ConcurrentHashMap<PairKey, Long> NEXT_READY = new ConcurrentHashMap<>();

    private SoakMarkRuntime() {
    }

    public static void offer(ServerPlayer caster, LivingEntity target, long nowTick) {
        if (caster == null || target == null || !target.isAlive() || target.level().isClientSide()) {
            return;
        }
        int addedWetness = SoakMarkBalance.addedWetness();
        if (addedWetness <= 0) {
            return;
        }
        PairKey key = new PairKey(caster.getUUID(), target.getUUID());
        int intervalTicks = SoakMarkBalance.targetIntervalTicks();
        long readyTick = NEXT_READY.getOrDefault(key, Long.MIN_VALUE);
        if (nowTick < readyTick) {
            return;
        }
        NEXT_READY.put(key, nowTick + Math.max(1, intervalTicks));
        WetnessState.grant(target, addedWetness);
        prune(nowTick);
    }

    private static void prune(long nowTick) {
        if (NEXT_READY.size() < 256) {
            return;
        }
        Iterator<Long> readyTicks = NEXT_READY.values().iterator();
        while (readyTicks.hasNext()) {
            Long readyTick = readyTicks.next();
            if (readyTick != null && readyTick <= nowTick) {
                readyTicks.remove();
            }
        }
    }

    private record PairKey(UUID casterId, UUID targetId) {
    }
}
