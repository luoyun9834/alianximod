package com.bslx.XueXiMod.shu.technique.effects;

import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;

/** 伏棘窗口、散布、触发伤害和落英潜力。键由 {@link ParasiteSeedEffect#declareBalance()} 声明。 */
public final class RoseSeedBalance {
    public static final String TECHNIQUE_ID = "parasite_seed";

    public static final String FALLEN_LIFETIME_TICKS = "fallenLifetimeTicks";
    public static final String FALLEN_UNITS = "fallenUnits";
    public static final String FIRST_POTENTIAL = "firstPotential";
    public static final String SECOND_POTENTIAL = "secondPotential";
    public static final String THIRD_POTENTIAL = "thirdPotential";
    public static final String BLEED_JUMP_COUNT = "bleedJumpCount";

    public static final int DEFAULT_WINDOW_TICKS = 200;
    public static final float DEFAULT_TRIGGER_DAMAGE = 2.0f;
    public static final double DEFAULT_SPREAD = 1.2d;
    public static final int DEFAULT_FALLEN_LIFETIME_TICKS = 120;
    public static final int DEFAULT_FALLEN_UNITS = 1;
    public static final int DEFAULT_FIRST_POTENTIAL = 6667;
    public static final int DEFAULT_SECOND_POTENTIAL = 6667;
    public static final int DEFAULT_THIRD_POTENTIAL = 6666;
    public static final int DEFAULT_BLEED_JUMP_COUNT = 3;
    public static final int SEED_COPIES = 3;

    private RoseSeedBalance() {
    }

    public static int windowTicks() {
        return SpecialBalance.integer(TECHNIQUE_ID, BalanceKeys.DURATION_TICKS, DEFAULT_WINDOW_TICKS);
    }

    public static float triggerDamage() {
        return SpecialBalance.decimal(TECHNIQUE_ID, BalanceKeys.TRIGGER_DAMAGE, DEFAULT_TRIGGER_DAMAGE);
    }

    public static double spreadRange() {
        return SpecialBalance.number(TECHNIQUE_ID, BalanceKeys.SPREAD_RANGE, DEFAULT_SPREAD);
    }

    public static int fallenLifetimeTicks() {
        return SpecialBalance.integer(TECHNIQUE_ID, FALLEN_LIFETIME_TICKS, DEFAULT_FALLEN_LIFETIME_TICKS);
    }

    public static int fallenUnits() {
        return SpecialBalance.integer(TECHNIQUE_ID, FALLEN_UNITS, DEFAULT_FALLEN_UNITS);
    }

    public static int potentialFor(int seedIndex) {
        return switch (seedIndex) {
            case 0 -> SpecialBalance.integer(TECHNIQUE_ID, FIRST_POTENTIAL, DEFAULT_FIRST_POTENTIAL);
            case 1 -> SpecialBalance.integer(TECHNIQUE_ID, SECOND_POTENTIAL, DEFAULT_SECOND_POTENTIAL);
            case 2 -> SpecialBalance.integer(TECHNIQUE_ID, THIRD_POTENTIAL, DEFAULT_THIRD_POTENTIAL);
            default -> 0;
        };
    }

    public static int bleedJumpCount() {
        return SpecialBalance.integer(TECHNIQUE_ID, BLEED_JUMP_COUNT, DEFAULT_BLEED_JUMP_COUNT);
    }
}
