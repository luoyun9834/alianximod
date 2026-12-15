package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceRegistry;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.balance.TechniqueBalanceSpec;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;

/** 灼灼桃花只声明并读取这些专项。标准费用和冷却不冒充开启费或再开启冷却。 */
public final class PeachZhuozhuoBalance {
    public static final String TECHNIQUE_ID = "peach_zhuozhuo";
    public static final String OPEN_MANA = "openManaCost";
    public static final String UPKEEP_MANA = "upkeepManaCost";
    public static final String UPKEEP_INTERVAL = "upkeepIntervalTicks";
    public static final String ATTACK_MANA = "attackManaCost";
    public static final String REOPEN_COOLDOWN = "reopenCooldownTicks";
    public static final String BRANCH_LIFE = "branchLifetimeTicks";
    public static final String STUB_LIFE = "stubTicks";
    public static final String FALLEN_LIFE = "fallenLifetimeTicks";
    public static final String BLOOM_RADIUS = "bloomRadius";
    public static final String BLOOM_DAMAGE = "bloomDamage";
    public static final String CHARGE_DAMAGE = "chargeDamageStep";

    public static final int DEFAULT_OPEN_MANA = 10;
    public static final int DEFAULT_UPKEEP_MANA = 6;
    public static final int DEFAULT_UPKEEP_INTERVAL = 20;
    public static final int DEFAULT_ATTACK_MANA = 2;
    public static final int DEFAULT_REOPEN_COOLDOWN = 60;
    public static final int DEFAULT_BRANCH_LIFE = 240;
    public static final int DEFAULT_STUB_LIFE = 20;
    public static final int DEFAULT_FALLEN_LIFE = 400;
    public static final double DEFAULT_BLOOM_RADIUS = 3.5d;
    public static final double DEFAULT_BLOOM_DAMAGE = 8.0d;
    public static final double DEFAULT_CHARGE_DAMAGE = 2.0d;

    private PeachZhuozhuoBalance() {
    }

    public static void declare(BalanceRegistry registry) {
        registry.acceptSpecial(TechniqueBalanceSpec.builder(TECHNIQUE_ID)
                .integerParameter(OPEN_MANA, RawDefault.literal(DEFAULT_OPEN_MANA),
                        BalanceBound.mana(), BalanceUnit.MANA, "开启灼灼桃花的法力。")
                .integerParameter(UPKEEP_MANA, RawDefault.literal(DEFAULT_UPKEEP_MANA),
                        BalanceBound.mana(), BalanceUnit.MANA, "生效期间每个维持间隔扣除的法力。")
                .integerParameter(UPKEEP_INTERVAL, RawDefault.literal(DEFAULT_UPKEEP_INTERVAL),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "维持扣费间隔。")
                .integerParameter(ATTACK_MANA, RawDefault.literal(DEFAULT_ATTACK_MANA),
                        BalanceBound.mana(), BalanceUnit.MANA, "有效普攻代替木剑耐久的法力。")
                .integerParameter(REOPEN_COOLDOWN, RawDefault.literal(DEFAULT_REOPEN_COOLDOWN),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "解除后再次开启的冷却。")
                .integerParameter(BRANCH_LIFE, RawDefault.literal(DEFAULT_BRANCH_LIFE),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "桃枝、混种刷新和含桃成苞的基础时限。")
                .integerParameter(STUB_LIFE, RawDefault.literal(DEFAULT_STUB_LIFE),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "引动后拦截原施术者再插枝的短残枝。")
                .integerParameter(FALLEN_LIFE, RawDefault.literal(DEFAULT_FALLEN_LIFE),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "普通桃花落英自落地起的寿命。")
                .numberParameter(BLOOM_RADIUS, RawDefault.literal(DEFAULT_BLOOM_RADIUS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "桃花绽放的范围。")
                .numberParameter(BLOOM_DAMAGE, RawDefault.literal(DEFAULT_BLOOM_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "纯桃未蓄绽放的基础范围伤害。")
                .numberParameter(CHARGE_DAMAGE, RawDefault.literal(DEFAULT_CHARGE_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "纯桃绽放每提高一档蓄势增加的伤害。")
                .build());
    }

    public static int openMana() {
        return Math.max(0, SpecialBalance.mana(TECHNIQUE_ID, OPEN_MANA, DEFAULT_OPEN_MANA));
    }

    public static int upkeepMana() {
        return Math.max(0, SpecialBalance.mana(TECHNIQUE_ID, UPKEEP_MANA, DEFAULT_UPKEEP_MANA));
    }

    public static int upkeepInterval() {
        return Math.max(1, SpecialBalance.integer(TECHNIQUE_ID, UPKEEP_INTERVAL, DEFAULT_UPKEEP_INTERVAL));
    }

    public static int attackMana() {
        return Math.max(0, SpecialBalance.mana(TECHNIQUE_ID, ATTACK_MANA, DEFAULT_ATTACK_MANA));
    }

    public static int reopenCooldown() {
        return Math.max(1, SpecialBalance.integer(TECHNIQUE_ID, REOPEN_COOLDOWN, DEFAULT_REOPEN_COOLDOWN));
    }

    public static int branchLife() {
        return Math.max(1, SpecialBalance.integer(TECHNIQUE_ID, BRANCH_LIFE, DEFAULT_BRANCH_LIFE));
    }

    public static int stubLife() {
        return Math.max(1, SpecialBalance.integer(TECHNIQUE_ID, STUB_LIFE, DEFAULT_STUB_LIFE));
    }

    public static int fallenLife() {
        return Math.max(1, SpecialBalance.integer(TECHNIQUE_ID, FALLEN_LIFE, DEFAULT_FALLEN_LIFE));
    }

    public static double bloomRadius() {
        double radius = SpecialBalance.number(TECHNIQUE_ID, BLOOM_RADIUS, DEFAULT_BLOOM_RADIUS);
        return Double.isFinite(radius) && radius > 0.0d ? radius : DEFAULT_BLOOM_RADIUS;
    }

    public static double bloomDamage() {
        double damage = SpecialBalance.number(TECHNIQUE_ID, BLOOM_DAMAGE, DEFAULT_BLOOM_DAMAGE);
        return Double.isFinite(damage) && damage >= 0.0d ? damage : DEFAULT_BLOOM_DAMAGE;
    }

    public static double chargeDamage() {
        double damage = SpecialBalance.number(TECHNIQUE_ID, CHARGE_DAMAGE, DEFAULT_CHARGE_DAMAGE);
        return Double.isFinite(damage) && damage >= 0.0d ? damage : DEFAULT_CHARGE_DAMAGE;
    }
}
