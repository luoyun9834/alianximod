package com.bslx.XueXiMod.shu.technique.release.water.rapids;

import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import com.bslx.XueXiMod.shu.technique.release.water.consume.ConsumableMomentum;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 激流的施术者共享触发间隔和同一次结算计费。
 * 档位按扣费前水势确定，扣费不反降档位，宿主回势不提前抬档。
 */
public final class RapidsRuntime {
    private static final ConcurrentHashMap<UUID, Long> NEXT_READY = new ConcurrentHashMap<>();
    private static final ThreadLocal<Quote> OPEN_QUOTE = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> DELIVERING = new ThreadLocal<>();

    private RapidsRuntime() {
    }

    public static float bonusFor(ServerPlayer caster) {
        if (caster == null) {
            return 0.0F;
        }
        long nowTick = caster.level().getGameTime();
        long readyTick = NEXT_READY.getOrDefault(caster.getUUID(), Long.MIN_VALUE);
        if (nowTick < readyTick) {
            return 0.0F;
        }
        Quote quote = OPEN_QUOTE.get();
        if (quote != null && quote.casterId.equals(caster.getUUID())) {
            return quote.bonusDamage;
        }
        float cost = RapidsBalance.momentumCost();
        float momentum = PlayerShuData.get(caster).getWaterMomentum();
        if (!(cost > 0.0F) || !(momentum >= cost)) {
            return 0.0F;
        }
        float bonusDamage = RapidsBalance.damageFor(momentum);
        if (!(bonusDamage > 0.0F)) {
            return 0.0F;
        }
        quote = new Quote(caster.getUUID(), bonusDamage);
        OPEN_QUOTE.set(quote);
        return bonusDamage;
    }

    /** 同一结算只预留一份。档位按预留前余额确定，命中回势不会抬档。 */
    public static float beginHit(ServerPlayer caster, LivingEntity target, float hostDamage) {
        if (caster == null) {
            return 0.0F;
        }
        float quoted = bonusFor(caster);
        Quote quote = OPEN_QUOTE.get();
        if (quote == null || !quote.casterId.equals(caster.getUUID()) || !(quoted > 0.0F)) {
            return 0.0F;
        }
        if (quote.hold == null && !quote.committed) {
            float cost = RapidsBalance.momentumCost();
            WaterMomentum.Hold hold = WaterMomentum.reserve(caster, cost);
            if (hold == null || !hold.reserved()) {
                quote.bonusDamage = 0.0F;
                OPEN_QUOTE.remove();
                return 0.0F;
            }
            quote.hold = hold;
        }
        if (quote.committed || (quote.hold != null && quote.hold.reserved())) {
            ConsumableMomentum.arm(target, hostDamage, quote.bonusDamage);
            return quote.bonusDamage;
        }
        return 0.0F;
    }

    /** 第一次真正收下的正伤才提交预留并进入施术者共享间隔。 */
    public static void accept(ServerPlayer caster, boolean positiveDamage) {
        Quote quote = OPEN_QUOTE.get();
        if (!positiveDamage || caster == null || quote == null || !quote.casterId.equals(caster.getUUID())
                || quote.committed || quote.hold == null) {
            return;
        }
        if (WaterMomentum.commitReserved(caster, quote.hold)) {
            quote.committed = true;
            NEXT_READY.put(caster.getUUID(), caster.level().getGameTime() + RapidsBalance.triggerIntervalTicks());
        } else {
            WaterMomentum.release(quote.hold);
            quote.hold = null;
            quote.bonusDamage = 0.0F;
        }
    }

    /** 只有正在结算的附加伤才保护回势份额，不改宿主元素。 */
    public static boolean delivering() {
        return Boolean.TRUE.equals(DELIVERING.get());
    }

    /** 这一刀已经有附加伤时，在原版伤害期间拦住附加伤自己的回势。 */
    public static void deliver(LivingEntity target, Runnable hurt) {
        if (hurt == null) {
            return;
        }
        Quote quote = OPEN_QUOTE.get();
        boolean protectShare = quote != null && quote.bonusDamage > 0.0F
                && (quote.committed || (quote.hold != null && quote.hold.reserved()));
        if (protectShare) {
            DELIVERING.set(Boolean.TRUE);
        }
        try {
            hurt.run();
        } finally {
            if (protectShare) {
                DELIVERING.remove();
            }
            ConsumableMomentum.clear(target);
        }
    }

    public static void finish(ServerPlayer caster) {
        Quote quote = OPEN_QUOTE.get();
        if (caster == null || quote == null || !quote.casterId.equals(caster.getUUID())) {
            return;
        }
        if (!quote.committed && quote.hold != null) {
            WaterMomentum.release(quote.hold);
            quote.hold = null;
        }
        OPEN_QUOTE.remove();
        ConsumableMomentum.clearAll();
    }

    private static final class Quote {
        private final UUID casterId;
        private float bonusDamage;
        private WaterMomentum.Hold hold;
        private boolean committed;

        private Quote(UUID casterId, float bonusDamage) {
            this.casterId = casterId;
            this.bonusDamage = bonusDamage;
        }
    }
}
