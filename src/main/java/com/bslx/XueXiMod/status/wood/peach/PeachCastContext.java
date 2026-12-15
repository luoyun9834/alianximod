package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.shu.technique.release.ReleaseInput;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 一次条件桃花宿主冻结的链输入、落点、初瞄和接触附魔倍率。 */
public record PeachCastContext(ReleaseInput input, float multiplier, Vec3 anchor, LivingEntity initialAim,
                               float contactDamage, boolean entityLock) {
    private static final ThreadLocal<PeachCastContext> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> ENTITY_LOCK = new ThreadLocal<>();
    private static final ThreadLocal<Vec3> FROZEN_LANDING = new ThreadLocal<>();

    public static void freezeLanding(Vec3 landing) {
        if (landing == null) {
            FROZEN_LANDING.remove();
            return;
        }
        FROZEN_LANDING.set(landing);
    }

    public static Vec3 frozenLanding() {
        return FROZEN_LANDING.get();
    }

    public static void thawLanding() {
        FROZEN_LANDING.remove();
    }

    public static void bindEntityLock(boolean locked) {
        if (locked) {
            ENTITY_LOCK.set(Boolean.TRUE);
            return;
        }
        ENTITY_LOCK.remove();
    }

    public static void releaseEntityLock() {
        ENTITY_LOCK.remove();
    }

    public static boolean entityLockRequested() {
        return Boolean.TRUE.equals(ENTITY_LOCK.get());
    }

    public static PeachCastContext current() {
        PeachCastContext context = CURRENT.get();
        if (context != null) {
            return context;
        }
        return new PeachCastContext(ReleaseInput.BASE, 1f, null, null, 0f, false);
    }

    public static void bind(PeachCastContext context) {
        CURRENT.set(context);
    }

    public static void clear() {
        CURRENT.remove();
    }

    public int scale(int base) {
        if (base <= 0) {
            return base;
        }
        return input == null ? base : input.scaleDuration(base);
    }

    public double scale(double base) {
        if (!Double.isFinite(base) || base <= 0.0d) {
            return base;
        }
        double scaled = base * Math.max(0.0d, multiplier);
        return Double.isFinite(scaled) && scaled > 0.0d ? scaled : base;
    }
}
