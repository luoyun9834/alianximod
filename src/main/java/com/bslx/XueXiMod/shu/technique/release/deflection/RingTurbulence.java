package com.bslx.XueXiMod.shu.technique.release.deflection;

import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.guard.GuardDefinition;
import com.bslx.XueXiMod.shu.technique.release.deflection.hosts.RingDeflectionHost;
import com.bslx.XueXiMod.status.WetnessTiers;
/**
 * 水环波纹紊乱。层数挂在主人 UUID，不跟随护体刷新销毁。
 * 报价先读受击前的层数；只有水环成交后才叠层并刷新恢复计时。
 */
public final class RingTurbulence {
    public static final int COMBO_WINDOW_TICKS = 50;
    public static final int RECOVERY_TICKS = 60;
    public static final int STACK_LIMIT = 4;
    public static final float STEP_RATIO = 0.25f;
    public static final float HEAVY_THRESHOLD = 18.0f;
    public static final float HEAVY_BASE_DAMAGE = 16.0f;
    public static final float HEAVY_COST_SLOPE = 1.0f;

    private static final java.util.HashMap<java.util.UUID, Ripple> RIPPLES = new java.util.HashMap<>();

    private RingTurbulence() {
    }

    /** 把波纹紊乱的七个键挂到水环专项声明上。只声明，不读快照。 */
    public static com.bslx.XueXiMod.shu.balance.TechniqueBalanceSpec.Builder declare(
            com.bslx.XueXiMod.shu.balance.TechniqueBalanceSpec.Builder builder) {
        return builder
                .integerParameter(BalanceKeys.TURBULENCE_COMBO_WINDOW_TICKS,
                        RawDefault.literal(COMBO_WINDOW_TICKS), BalanceBound.positiveTicks(), BalanceUnit.TICKS,
                        "水环连击窗口。第一次成交只开窗，窗内自第二次起每次 +1 层。")
                .integerParameter(BalanceKeys.TURBULENCE_RECOVERY_TICKS,
                        RawDefault.literal(RECOVERY_TICKS), BalanceBound.positiveTicks(), BalanceUnit.TICKS,
                        "水环波纹恢复。距最近一次成交满这些刻后一次性清零。")
                .integerParameter(BalanceKeys.TURBULENCE_STACK_LIMIT,
                        RawDefault.literal(STACK_LIMIT), BalanceBound.count(0.0d, 20.0d), BalanceUnit.COUNT,
                        "水环波纹层数上限。")
                .numberParameter(BalanceKeys.TURBULENCE_STEP_RATIO,
                        RawDefault.literal(STEP_RATIO), BalanceBound.unitRatio(), BalanceUnit.RATIO,
                        "水环波纹每层加价比例。消耗和起偏门槛同乘。")
                .numberParameter(BalanceKeys.TURBULENCE_HEAVY_THRESHOLD,
                        RawDefault.literal(HEAVY_THRESHOLD), BalanceBound.flatDamage(), BalanceUnit.DAMAGE,
                        "水环重击原始伤害门槛。难度缩放前达到则成交后 +2 层。")
                .numberParameter(BalanceKeys.TURBULENCE_HEAVY_BASE_DAMAGE,
                        RawDefault.literal(HEAVY_BASE_DAMAGE), BalanceBound.flatDamage(), BalanceUnit.DAMAGE,
                        "水环近战重击附加费的起算伤害。")
                .numberParameter(BalanceKeys.TURBULENCE_HEAVY_COST_SLOPE,
                        RawDefault.literal(HEAVY_COST_SLOPE), BalanceBound.multiplier(), BalanceUnit.RATIO,
                        "水环近战重击附加费斜率。先乘箭价比例，再乘层数倍率。");
    }

    /** 只有水环宿主读取层数。满恢复刻数时先清零，再按受击前层数报价。 */
    public static DeflectionEconomy.Quote quote(DeflectionHost host, float available, float direct, float rawDamage,
                                                int fullCount, boolean melee, WetnessTiers.Profile profile,
                                                long gameTick) {
        if (!(host instanceof RingDeflectionHost) || host == null || host.ownerId() == null) {
            return DeflectionEconomy.quote(available, direct, fullCount, melee, profile);
        }
        Ripple ripple = prepared(host.ownerId(), gameTick);
        Rules rules = rules();
        float multiplier = rules.multiplier(ripple.stacks);
        WetnessTiers.Profile locked = profile == null ? WetnessTiers.ofValue(0) : profile;
        float meleeCost = locked.meleeCost();
        if (melee) {
            meleeCost = meleeCharge(rawDamage, meleeCost, locked.arrowCostRatio(), rules);
        }
        WetnessTiers.Profile charging = new WetnessTiers.Profile(locked.tier(), locked.movementReduction(),
                locked.attackReward(), locked.qualifyingFunds(), meleeCost, locked.arrowCostRatio(),
                locked.breathMultiplier());
        return DeflectionEconomy.quote(available, direct, fullCount, melee, raised(charging, multiplier));
    }

    /** 水环当前层数倍率。非水环或没有主人时为 1。 */
    public static float multiplier(DeflectionHost host, long gameTick) {
        if (!(host instanceof RingDeflectionHost) || host.ownerId() == null) {
            return 1f;
        }
        Ripple ripple = prepared(host.ownerId(), gameTick);
        return rules().multiplier(ripple.stacks);
    }

    /**
     * 水环成交后叠层。第一次只开窗；窗内普通成交 +1，重击 +2，两者不相加。
     * 非水环或未成交不改层数。
     */
    public static void commit(DeflectionHost host, DeflectionEconomy.Quote quote, float rawDamage, long gameTick) {
        if (!(host instanceof RingDeflectionHost) || host.ownerId() == null || quote == null || !quote.engages()) {
            return;
        }
        Rules rules = rules();
        Ripple ripple = prepared(host.ownerId(), gameTick);
        int gained = gain(ripple, rawDamage, rules, gameTick);
        ripple.stacks = clamp(ripple.stacks + gained, rules.stackLimit);
        ripple.lastCommitTick = gameTick;
        ripple.windowOpen = true;
        RIPPLES.put(host.ownerId(), ripple);
    }

    /** 玩家死亡、登出或停服时清掉他的波纹。 */
    public static void forget(java.util.UUID ownerId) {
        if (ownerId != null) {
            RIPPLES.remove(ownerId);
        }
    }

    /** 停服时清掉全部波纹。不写盘。 */
    public static void clear() {
        RIPPLES.clear();
    }

    /** 测试用的当前层数。满恢复刻数时先清零。 */
    static int stacks(java.util.UUID ownerId, long gameTick) {
        Ripple ripple = RIPPLES.get(ownerId);
        if (ripple == null) {
            return 0;
        }
        if (expired(ripple, gameTick, rules())) {
            RIPPLES.remove(ownerId);
            return 0;
        }
        return ripple.stacks;
    }

    private static Ripple prepared(java.util.UUID ownerId, long gameTick) {
        Ripple ripple = RIPPLES.get(ownerId);
        Rules rules = rules();
        if (ripple == null) {
            return new Ripple();
        }
        if (expired(ripple, gameTick, rules)) {
            RIPPLES.remove(ownerId);
            return new Ripple();
        }
        return ripple;
    }

    private static int gain(Ripple ripple, float rawDamage, Rules rules, long gameTick) {
        boolean combo = ripple.windowOpen && gameTick - ripple.lastCommitTick < rules.comboWindowTicks;
        boolean heavy = Float.isFinite(rawDamage) && rawDamage >= rules.heavyThreshold;
        if (!combo) {
            return heavy ? 2 : 0;
        }
        return heavy ? 2 : 1;
    }

    private static boolean expired(Ripple ripple, long gameTick, Rules rules) {
        return gameTick != Long.MIN_VALUE && ripple.windowOpen
                && gameTick - ripple.lastCommitTick >= rules.recoveryTicks;
    }

    private static float meleeCharge(float rawDamage, float meleeCost, float arrowRatio, Rules rules) {
        float base = Float.isFinite(meleeCost) && meleeCost >= 0f ? meleeCost : 0f;
        if (!Float.isFinite(rawDamage) || rawDamage < rules.heavyThreshold) {
            return base;
        }
        float ratio = Float.isFinite(arrowRatio) && arrowRatio > 0f ? arrowRatio : 0f;
        float slope = Float.isFinite(rules.heavySlope) && rules.heavySlope >= 0f ? rules.heavySlope : 0f;
        float extra = slope * Math.max(0f, rawDamage - rules.heavyBase) * ratio;
        return Float.isFinite(extra) ? base + extra : base;
    }

    private static WetnessTiers.Profile raised(WetnessTiers.Profile locked, float multiplier) {
        float scale = Float.isFinite(multiplier) && multiplier > 0f ? multiplier : 1f;
        return new WetnessTiers.Profile(
                locked.tier(),
                locked.movementReduction(),
                locked.attackReward(),
                locked.qualifyingFunds() * scale,
                locked.meleeCost() * scale,
                locked.arrowCostRatio() * scale,
                locked.breathMultiplier());
    }

    private static int clamp(int stacks, int stackLimit) {
        if (stacks < 0) {
            return 0;
        }
        return Math.min(stacks, Math.max(0, stackLimit));
    }

    private static Rules rules() {
        String ringId = GuardDefinition.RING_ID;
        int comboWindow = positive(SpecialBalance.integer(ringId, BalanceKeys.TURBULENCE_COMBO_WINDOW_TICKS, COMBO_WINDOW_TICKS),
                COMBO_WINDOW_TICKS);
        int recovery = positive(SpecialBalance.integer(ringId, BalanceKeys.TURBULENCE_RECOVERY_TICKS, RECOVERY_TICKS),
                RECOVERY_TICKS);
        int stackLimit = bounded(SpecialBalance.integer(ringId, BalanceKeys.TURBULENCE_STACK_LIMIT, STACK_LIMIT), 0, 20, STACK_LIMIT);
        float step = unit(SpecialBalance.decimal(ringId, BalanceKeys.TURBULENCE_STEP_RATIO, STEP_RATIO), STEP_RATIO);
        float heavyThreshold = damage(SpecialBalance.decimal(ringId, BalanceKeys.TURBULENCE_HEAVY_THRESHOLD, HEAVY_THRESHOLD),
                HEAVY_THRESHOLD);
        float heavyBase = damage(SpecialBalance.decimal(ringId, BalanceKeys.TURBULENCE_HEAVY_BASE_DAMAGE, HEAVY_BASE_DAMAGE),
                HEAVY_BASE_DAMAGE);
        float heavySlope = slope(SpecialBalance.decimal(ringId, BalanceKeys.TURBULENCE_HEAVY_COST_SLOPE, HEAVY_COST_SLOPE),
                HEAVY_COST_SLOPE);
        return new Rules(comboWindow, recovery, stackLimit, step, heavyThreshold, heavyBase, heavySlope);
    }

    private static int positive(int configured, int fallback) {
        return configured >= 1 ? configured : fallback;
    }

    private static int bounded(int configured, int lower, int upper, int fallback) {
        if (configured < lower || configured > upper) {
            return fallback;
        }
        return configured;
    }

    private static float unit(float configured, float fallback) {
        return Float.isFinite(configured) && configured >= 0f && configured <= 1f ? configured : fallback;
    }

    private static float damage(float configured, float fallback) {
        return Float.isFinite(configured) && configured >= 0f ? configured : fallback;
    }

    private static float slope(float configured, float fallback) {
        return Float.isFinite(configured) && configured >= 0f && configured <= BalanceBound.MULTIPLIER_UPPER
                ? configured : fallback;
    }

    private static final class Ripple {
        private int stacks;
        private long lastCommitTick;
        private boolean windowOpen;
    }

    private record Rules(int comboWindowTicks, int recoveryTicks, int stackLimit, float stepRatio,
                         float heavyThreshold, float heavyBase, float heavySlope) {
        private float multiplier(int stacks) {
            int capped = clamp(stacks, stackLimit);
            float scale = 1f + capped * stepRatio;
            return Float.isFinite(scale) && scale > 0f ? scale : 1f;
        }
    }
}
