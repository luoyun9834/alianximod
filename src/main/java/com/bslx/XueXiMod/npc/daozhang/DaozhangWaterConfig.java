package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.shu.technique.release.WeepingSettings;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 道长垂丝、水幕和水势的独立配置。
 * 挂到现有道长 TOML 的方式是在 {@code DaozhangConfig.SPEC = BUILDER.build()}
 * 之前调用 {@link #define(ForgeConfigSpec.Builder)} 一次。
 */
public final class DaozhangWaterConfig {
    public static final double CURTAIN_FORWARD = 2.2D;
    public static final double CURTAIN_REACH = 3.0D;
    public static final int CURTAIN_REACH_TICKS = 8;
    public static final double CURTAIN_SAG = 1.0D;
    public static final int CURTAIN_SAG_TICKS = 8;
    public static final int CURTAIN_FILL_TICKS = 8;
    public static final int CURTAIN_DRAIN_TICKS = 8;
    public static final double CURTAIN_WIDTH = 0.5D;
    public static final double CURTAIN_THICKNESS = 0.35D;
    public static final int CURTAIN_LIFETIME = 40;
    public static final double CURTAIN_FALL_LIMIT = 6.0D;
    public static final int CURTAIN_HIT_INTERVAL = 10;
    public static final double CURTAIN_DAMAGE = 2.0D;
    public static final int CURTAIN_WETNESS = 3;
    public static final double CURTAIN_MINIMUM_RANGE = 2.5D;
    public static final double CURTAIN_MAXIMUM_RANGE = 12.0D;

    public static final double BARRIER_FORWARD = 2.0D;
    public static final double BARRIER_WIDTH = 3.2D;
    public static final double BARRIER_HEIGHT = 2.8D;
    public static final double BARRIER_THICKNESS = 0.25D;
    public static final int BARRIER_LIFETIME = 80;
    public static final int BARRIER_COOLDOWN = 160;

    public static final double MOMENTUM_INITIAL = 20.0D;
    public static final double MOMENTUM_MAXIMUM = 100.0D;

    private static ForgeConfigSpec.DoubleValue curtainForward;
    private static ForgeConfigSpec.DoubleValue curtainReach;
    private static ForgeConfigSpec.IntValue curtainReachTicks;
    private static ForgeConfigSpec.DoubleValue curtainSag;
    private static ForgeConfigSpec.IntValue curtainSagTicks;
    private static ForgeConfigSpec.IntValue curtainFillTicks;
    private static ForgeConfigSpec.IntValue curtainDrainTicks;
    private static ForgeConfigSpec.DoubleValue curtainWidth;
    private static ForgeConfigSpec.DoubleValue curtainThickness;
    private static ForgeConfigSpec.IntValue curtainLifetime;
    private static ForgeConfigSpec.DoubleValue curtainFallLimit;
    private static ForgeConfigSpec.IntValue curtainHitInterval;
    private static ForgeConfigSpec.DoubleValue curtainDamage;
    private static ForgeConfigSpec.IntValue curtainWetness;
    private static ForgeConfigSpec.DoubleValue curtainMinimumRange;
    private static ForgeConfigSpec.DoubleValue curtainMaximumRange;
    private static ForgeConfigSpec.DoubleValue barrierForward;
    private static ForgeConfigSpec.DoubleValue barrierWidth;
    private static ForgeConfigSpec.DoubleValue barrierHeight;
    private static ForgeConfigSpec.DoubleValue barrierThickness;
    private static ForgeConfigSpec.IntValue barrierLifetime;
    private static ForgeConfigSpec.IntValue barrierCooldown;
    private static ForgeConfigSpec.DoubleValue momentumInitial;
    private static ForgeConfigSpec.DoubleValue momentumMaximum;

    private DaozhangWaterConfig() {
    }

    public static void define(ForgeConfigSpec.Builder builder) {
        builder.push("daozhangWater");
        curtainForward = builder.defineInRange("curtainForward", CURTAIN_FORWARD, 0.0D, 16.0D);
        curtainReach = builder.defineInRange("curtainReach", CURTAIN_REACH, 0.0D, 16.0D);
        curtainReachTicks = builder.defineInRange("curtainReachTicks", CURTAIN_REACH_TICKS, 1, 80);
        curtainSag = builder.defineInRange("curtainSag", CURTAIN_SAG, 0.0D, 8.0D);
        curtainSagTicks = builder.defineInRange("curtainSagTicks", CURTAIN_SAG_TICKS, 1, 80);
        curtainFillTicks = builder.defineInRange("curtainFillTicks", CURTAIN_FILL_TICKS, 1, 80);
        curtainDrainTicks = builder.defineInRange("curtainDrainTicks", CURTAIN_DRAIN_TICKS, 1, 80);
        curtainWidth = builder.defineInRange("curtainWidth", CURTAIN_WIDTH, 0.05D, 8.0D);
        curtainThickness = builder.defineInRange("curtainThickness", CURTAIN_THICKNESS, 0.05D, 4.0D);
        curtainLifetime = builder.defineInRange("curtainLifetime", CURTAIN_LIFETIME, 4, 400);
        curtainFallLimit = builder.defineInRange("curtainFallLimit", CURTAIN_FALL_LIMIT, 0.5D, 32.0D);
        curtainHitInterval = builder.defineInRange("curtainHitInterval", CURTAIN_HIT_INTERVAL, 1, 200);
        curtainDamage = builder.defineInRange("curtainDamage", CURTAIN_DAMAGE, 0.0D, 1000.0D);
        curtainWetness = builder.defineInRange("curtainWetness", CURTAIN_WETNESS, 0, 100);
        curtainMinimumRange = builder.defineInRange("curtainMinimumRange", CURTAIN_MINIMUM_RANGE, 0.0D, 64.0D);
        curtainMaximumRange = builder.defineInRange("curtainMaximumRange", CURTAIN_MAXIMUM_RANGE, 0.0D, 64.0D);
        barrierForward = builder.defineInRange("barrierForward", BARRIER_FORWARD, 0.0D, 16.0D);
        barrierWidth = builder.defineInRange("barrierWidth", BARRIER_WIDTH, 0.2D, 16.0D);
        barrierHeight = builder.defineInRange("barrierHeight", BARRIER_HEIGHT, 0.2D, 16.0D);
        barrierThickness = builder.defineInRange("barrierThickness", BARRIER_THICKNESS, 0.05D, 4.0D);
        barrierLifetime = builder.defineInRange("barrierLifetime", BARRIER_LIFETIME, 1, 1200);
        barrierCooldown = builder.defineInRange("barrierCooldown", BARRIER_COOLDOWN, 1, 12000);
        momentumInitial = builder.defineInRange("momentumInitial", MOMENTUM_INITIAL, 0.0D, 100.0D);
        momentumMaximum = builder.defineInRange("momentumMaximum", MOMENTUM_MAXIMUM, 1.0D, 100.0D);
        builder.pop();
    }

    public static double curtainForward() {
        return read(curtainForward, CURTAIN_FORWARD);
    }

    public static double curtainReach() {
        return read(curtainReach, CURTAIN_REACH);
    }

    public static int curtainReachTicks() {
        return read(curtainReachTicks, CURTAIN_REACH_TICKS);
    }

    public static double curtainSag() {
        return read(curtainSag, CURTAIN_SAG);
    }

    public static int curtainSagTicks() {
        return read(curtainSagTicks, CURTAIN_SAG_TICKS);
    }

    public static int curtainFillTicks() {
        return read(curtainFillTicks, CURTAIN_FILL_TICKS);
    }

    public static int curtainDrainTicks() {
        return read(curtainDrainTicks, CURTAIN_DRAIN_TICKS);
    }

    public static WeepingSettings.FlowWindow curtainFlow() {
        return new WeepingSettings.FlowWindow(curtainFillTicks(), curtainDrainTicks(), curtainFallLimit());
    }

    public static double curtainWidth() {
        return read(curtainWidth, CURTAIN_WIDTH);
    }

    public static double curtainThickness() {
        return read(curtainThickness, CURTAIN_THICKNESS);
    }

    public static int curtainLifetime() {
        return read(curtainLifetime, CURTAIN_LIFETIME);
    }

    public static double curtainFallLimit() {
        return read(curtainFallLimit, CURTAIN_FALL_LIMIT);
    }

    public static int curtainHitInterval() {
        return read(curtainHitInterval, CURTAIN_HIT_INTERVAL);
    }

    public static float curtainDamage() {
        return (float) read(curtainDamage, CURTAIN_DAMAGE);
    }

    public static int curtainWetness() {
        return read(curtainWetness, CURTAIN_WETNESS);
    }

    public static double curtainMinimumRange() {
        return read(curtainMinimumRange, CURTAIN_MINIMUM_RANGE);
    }

    public static double curtainMaximumRange() {
        return read(curtainMaximumRange, CURTAIN_MAXIMUM_RANGE);
    }

    public static double barrierForward() {
        return read(barrierForward, BARRIER_FORWARD);
    }

    public static double barrierWidth() {
        return read(barrierWidth, BARRIER_WIDTH);
    }

    public static double barrierHeight() {
        return read(barrierHeight, BARRIER_HEIGHT);
    }

    public static double barrierThickness() {
        return read(barrierThickness, BARRIER_THICKNESS);
    }

    public static int barrierLifetime() {
        return read(barrierLifetime, BARRIER_LIFETIME);
    }

    public static int barrierCooldown() {
        return read(barrierCooldown, BARRIER_COOLDOWN);
    }

    public static float momentumInitial() {
        return (float) read(momentumInitial, MOMENTUM_INITIAL);
    }

    public static float momentumMaximum() {
        return (float) read(momentumMaximum, MOMENTUM_MAXIMUM);
    }

    private static double read(ForgeConfigSpec.DoubleValue value, double fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return value.get();
        } catch (IllegalStateException unavailable) {
            return fallback;
        }
    }

    private static int read(ForgeConfigSpec.IntValue value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return value.get();
        } catch (IllegalStateException unavailable) {
            return fallback;
        }
    }
}
