package com.bslx.XueXiMod.shu.technique.release.entity;

import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本次释放的一次性水势。
 * 只看释放定义上的正数，不比较术式编号。没有共享账本时按释放根去重，有账本时只把数值记给账本。
 */
public final class ReleaseMomentumOnce {
    private static final ConcurrentHashMap<RoundKey, Boolean> GRANTED = new ConcurrentHashMap<>();

    private ReleaseMomentumOnce() {
    }

    public static float amountOf(TechniqueHitEntity hitEntity) {
        if (hitEntity == null) {
            return 0f;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(hitEntity.getTechniqueId());
        if (definition == null) {
            return 0f;
        }
        float amount = definition.releaseMomentumRefund();
        if (!Float.isFinite(amount) || amount <= 0f) {
            return 0f;
        }
        return amount;
    }

    /** 没有共享账本、并且本次释放要回势时，按释放根只入账一次。 */
    public static void creditSolo(TechniqueHitEntity hitEntity, ServerPlayer caster) {
        if (hitEntity == null || caster == null || hitEntity.settleTally != null) {
            return;
        }
        float amount = amountOf(hitEntity);
        if (!(amount > 0f)) {
            return;
        }
        UUID castId = hitEntity.trainingCastId;
        RoundKey key = castId != null
                ? new RoundKey(caster.getUUID(), "cast", castId.hashCode())
                : new RoundKey(caster.getUUID(), "body", System.identityHashCode(hitEntity));
        if (GRANTED.putIfAbsent(key, Boolean.TRUE) != null) {
            return;
        }
        WaterMomentum.credit(caster, amount);
    }

    /** 共享账本只记下正数。是否入账由账本在正伤冲刷时决定。 */
    public static void noteShared(TechniqueHitEntity hitEntity) {
        if (hitEntity == null || hitEntity.settleTally == null) {
            return;
        }
        float amount = amountOf(hitEntity);
        if (amount > 0f) {
            hitEntity.settleTally.noteReleaseMomentum(amount);
        }
    }

    private record RoundKey(UUID casterId, String family, int identity) {
    }
}
