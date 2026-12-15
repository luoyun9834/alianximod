package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.balance.BalanceRegistry;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.balance.TechniqueBalanceSpec;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;

/** 桃花条件宿主的专项。标准费用、冷却和伤害倍率由统一目录补齐。 */
public final class PeachCastBalance {
    public static final String SNAP = "peach_snap_blossom";
    public static final String STARTLED = "peach_startled_petals";
    public static final String FLYING = "peach_flying_petals";
    public static final String GATHERED = "peach_gathered_petals";
    public static final String CRIMSON = "peach_crimson_wave";
    public static final String RETURNING = "peach_returning_wind";
    public static final String WULING = "peach_wuling_spring";
    public static final String KURONG = "suisui_kurong";

    public static final String STEP_DISTANCE = "stepDistance";
    public static final String AIR_STEP_DISTANCE = "airStepDistance";
    public static final String SLASH_WIDTH = "slashWidth";
    public static final String DEATH_WINDOW = "deathWindowTicks";
    public static final String PETALS_PER_LOT = "petalsPerLot";
    public static final String GROUND_TOLERANCE = "groundTolerance";
    public static final String SLIDE_DISTANCE = "slideDistance";
    public static final String PICKUP_RADIUS = "pickupRadius";
    public static final String TRAVEL_RANGE = "travelRange";
    public static final String DAMAGE_PER_PETAL = "damagePerPetal";
    public static final String CENTER_RANGE = "centerRange";
    public static final String GROUND_SEARCH = "groundSearch";
    public static final String LOWER_LOTS = "minLots";
    public static final String UPPER_LOTS = "maxLots";
    public static final String GATHER_DELAY = "gatherDelayTicks";
    public static final String BLAST_RADIUS = "blastRadius";
    public static final String LOWER_WAVE_LOTS = "minWaveLots";
    public static final String UPPER_WAVE_LOTS = "maxWaveLots";
    public static final String WAVE_GROUP = "waveGroupLots";
    public static final String WAVE_GAP = "waveGapTicks";
    public static final String WAVE_REACH = "waveReach";
    public static final String WAVE_WIDTH = "waveWidth";
    public static final String WAVE_SPEED = "waveSpeed";
    public static final String RETURN_LIFE = "returnLifetimeTicks";
    public static final String RETURN_REACH = "returnReach";
    public static final String RETURN_HALF_WIDTH = "returnHalfWidth";
    public static final String RETURN_PASSES = "returnPasses";
    public static final String CAST_RANGE = "castRange";
    public static final String CROWN_RADIUS = "crownRadius";
    public static final String BLOOM_LIFE = "bloomLifetimeTicks";
    public static final String FALLEN_INTERVAL = "fallenIntervalTicks";
    public static final String FALLEN_LOTS = "fallenLots";
    public static final String FALLEN_LIFE = "fallenLifetimeTicks";
    public static final String LOWER_PETALS = "minPetals";
    public static final String UPPER_PETALS = "maxPetals";
    public static final String BLOOM_RADIUS = "bloomRadius";
    public static final String PURE_DAMAGE = "pureDamage";
    public static final String MARKED_DAMAGE = "markedDamage";
    public static final String LOTS_PER_DEGREE = "lotsPerDegree";
    public static final String ENHANCED_PETALS = "enhancedPetals";

    public static final int DEFAULT_SNAP_MANA = 10;
    public static final int DEFAULT_SNAP_COOLDOWN = 30;
    public static final float DEFAULT_SNAP_DAMAGE = 5.0f;
    public static final double DEFAULT_STEP_DISTANCE = 1.5d;
    public static final double DEFAULT_AIR_STEP_DISTANCE = 1.0d;
    public static final double DEFAULT_SLASH_WIDTH = 3.5d;
    public static final int DEFAULT_DEATH_WINDOW = 10;
    public static final int DEFAULT_SNAP_LOTS = 2;
    public static final int DEFAULT_PETALS_PER_LOT = 4;

    public static final int DEFAULT_STARTLED_MANA = 12;
    public static final int DEFAULT_STARTLED_COOLDOWN = 120;
    public static final double DEFAULT_GROUND_TOLERANCE = 1.0d;
    public static final double DEFAULT_SLIDE_DISTANCE = 2.5d;
    public static final int DEFAULT_STARTLED_LOTS = 2;
    public static final int DEFAULT_STARTLED_LOWER_PETALS = 4;
    public static final int DEFAULT_STARTLED_UPPER_PETALS = 5;

    public static final int DEFAULT_FLYING_MANA = 6;
    public static final int DEFAULT_FLYING_COOLDOWN = 20;
    public static final double DEFAULT_FLYING_PICKUP = 6.0d;
    public static final double DEFAULT_FLYING_RANGE = 12.0d;
    public static final double DEFAULT_FLYING_SPEED = 1.2d;
    public static final double DEFAULT_FLYING_DAMAGE = 1.0d;

    public static final int DEFAULT_GATHERED_MANA = 20;
    public static final int DEFAULT_GATHERED_COOLDOWN = 100;
    public static final double DEFAULT_CENTER_RANGE = 10.0d;
    public static final double DEFAULT_GROUND_SEARCH = 4.0d;
    public static final double DEFAULT_GATHERED_PICKUP = 6.0d;
    public static final int DEFAULT_LOWER_LOTS = 2;
    public static final int DEFAULT_UPPER_LOTS = 4;
    public static final int DEFAULT_GATHER_DELAY = 8;
    public static final double DEFAULT_BLAST_RADIUS = 3.0d;
    public static final double DEFAULT_GATHERED_DAMAGE = 1.25d;

    public static final int DEFAULT_SWORD_MANA = 32;
    public static final int DEFAULT_SWORD_COOLDOWN = 240;
    public static final int DEFAULT_LOWER_WAVE_LOTS = 6;
    public static final int DEFAULT_UPPER_WAVE_LOTS = 12;
    public static final int DEFAULT_WAVE_GROUP = 4;
    public static final int DEFAULT_WAVE_GAP = 10;
    public static final double DEFAULT_WAVE_REACH = 8.0d;
    public static final double DEFAULT_WAVE_WIDTH = 5.0d;
    public static final double DEFAULT_WAVE_SPEED = 0.8d;
    public static final int DEFAULT_RETURN_LIFE = 60;
    public static final double DEFAULT_RETURN_REACH = 8.0d;
    public static final double DEFAULT_RETURN_HALF_WIDTH = 1.25d;
    public static final int DEFAULT_RETURN_PASSES = 3;

    public static final int DEFAULT_WULING_MANA = 48;
    public static final int DEFAULT_WULING_COOLDOWN = 900;
    public static final double DEFAULT_CAST_RANGE = 12.0d;
    public static final double DEFAULT_CROWN_RADIUS = 8.0d;
    public static final int DEFAULT_TREE_LIFE = 600;
    public static final int DEFAULT_BLOOM_LIFE = 240;
    public static final int DEFAULT_FALLEN_INTERVAL = 20;
    public static final int DEFAULT_FALLEN_LOTS = 12;
    public static final int DEFAULT_FALLEN_LIFE = 400;
    public static final int DEFAULT_LOWER_PETALS = 4;
    public static final int DEFAULT_UPPER_PETALS = 6;

    public static final int DEFAULT_KURONG_MANA = 64;
    public static final int DEFAULT_KURONG_COOLDOWN = 600;
    public static final double DEFAULT_KURONG_RANGE = 12.0d;
    public static final double DEFAULT_BLOOM_RADIUS = 8.0d;
    public static final double DEFAULT_PURE_DAMAGE = 16.0d;
    public static final double DEFAULT_MARKED_DAMAGE = 24.0d;
    public static final int DEFAULT_LOTS_PER_DEGREE = 4;
    public static final int DEFAULT_ENHANCED_PETALS = 6;

    private PeachCastBalance() {
    }

    public static void declare(BalanceRegistry registry) {
        declareSteps(registry);
        registry.acceptSpecial(TechniqueBalanceSpec.builder(FLYING)
                .numberParameter(PICKUP_RADIUS, RawDefault.literal(DEFAULT_FLYING_PICKUP),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "飞花取瓣半径。")
                .numberParameter(TRAVEL_RANGE, RawDefault.literal(DEFAULT_FLYING_RANGE),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "飞花花束最远飞行距离。")
                .numberParameter(BalanceKeys.MOTION_SPEED, RawDefault.literal(DEFAULT_FLYING_SPEED),
                        BalanceBound.positiveSpeed(), BalanceUnit.BLOCKS_PER_TICK, "飞花花束速度。")
                .numberParameter(DAMAGE_PER_PETAL, RawDefault.literal(DEFAULT_FLYING_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "飞花每片木伤。")
                .build());
        registry.acceptSpecial(TechniqueBalanceSpec.builder(GATHERED)
                .numberParameter(CENTER_RANGE, RawDefault.literal(DEFAULT_CENTER_RANGE),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "聚瓣选爆心距离。")
                .numberParameter(GROUND_SEARCH, RawDefault.literal(DEFAULT_GROUND_SEARCH),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "聚瓣半空向下找地面的距离。")
                .numberParameter(PICKUP_RADIUS, RawDefault.literal(DEFAULT_GATHERED_PICKUP),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "聚瓣取瓣半径。")
                .integerParameter(LOWER_LOTS, RawDefault.literal(DEFAULT_LOWER_LOTS),
                        BalanceBound.count(1.0d, 64.0d), BalanceUnit.COUNT, "聚瓣最少份数。")
                .integerParameter(UPPER_LOTS, RawDefault.literal(DEFAULT_UPPER_LOTS),
                        BalanceBound.count(1.0d, 64.0d), BalanceUnit.COUNT, "聚瓣最多份数。")
                .integerParameter(GATHER_DELAY, RawDefault.literal(DEFAULT_GATHER_DELAY),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "聚瓣旋聚前摇。")
                .numberParameter(BLAST_RADIUS, RawDefault.literal(DEFAULT_BLAST_RADIUS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "聚瓣爆心范围。")
                .numberParameter(DAMAGE_PER_PETAL, RawDefault.literal(DEFAULT_GATHERED_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "聚瓣每片木伤。")
                .build());
        declareSword(registry, CRIMSON, "满庭");
        declareSword(registry, RETURNING, "散春");
        registry.acceptSpecial(TechniqueBalanceSpec.builder(WULING)
                .numberParameter(CAST_RANGE, RawDefault.literal(DEFAULT_CAST_RANGE),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "武陵春指地距离。")
                .numberParameter(CROWN_RADIUS, RawDefault.literal(DEFAULT_CROWN_RADIUS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "武陵春树冠名义半径。")
                .integerParameter(BalanceKeys.LIFETIME_TICKS, RawDefault.literal(DEFAULT_TREE_LIFE),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "武陵春树和碰撞寿命。")
                .integerParameter(BLOOM_LIFE, RawDefault.literal(DEFAULT_BLOOM_LIFE),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "武陵春盛放时长。")
                .integerParameter(FALLEN_INTERVAL, RawDefault.literal(DEFAULT_FALLEN_INTERVAL),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "武陵春落英间隔。")
                .integerParameter(FALLEN_LOTS, RawDefault.literal(DEFAULT_FALLEN_LOTS),
                        BalanceBound.count(1.0d, 64.0d), BalanceUnit.COUNT, "武陵春一棵树的落英份数。")
                .integerParameter(FALLEN_LIFE, RawDefault.literal(DEFAULT_FALLEN_LIFE),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "武陵春每份落英寿命。")
                .integerParameter(LOWER_PETALS, RawDefault.literal(DEFAULT_LOWER_PETALS),
                        BalanceBound.count(1.0d, 64.0d), BalanceUnit.COUNT, "武陵春每份最少片数。")
                .integerParameter(UPPER_PETALS, RawDefault.literal(DEFAULT_UPPER_PETALS),
                        BalanceBound.count(1.0d, 64.0d), BalanceUnit.COUNT, "武陵春每份最多片数。")
                .build());
        registry.acceptSpecial(TechniqueBalanceSpec.builder(KURONG)
                .numberParameter(CAST_RANGE, RawDefault.literal(DEFAULT_KURONG_RANGE),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "岁岁枯荣选地距离。")
                .numberParameter(BLOOM_RADIUS, RawDefault.literal(DEFAULT_BLOOM_RADIUS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "岁岁枯荣盛放半径。")
                .numberParameter(PURE_DAMAGE, RawDefault.literal(DEFAULT_PURE_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "纯桃三度每目标木伤。")
                .numberParameter(MARKED_DAMAGE, RawDefault.literal(DEFAULT_MARKED_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "已有枝印或含苞目标的木伤。")
                .integerParameter(LOTS_PER_DEGREE, RawDefault.literal(DEFAULT_LOTS_PER_DEGREE),
                        BalanceBound.count(0.0d, 64.0d), BalanceUnit.COUNT, "每一度桃花铺出的强化落英份数。")
                .integerParameter(ENHANCED_PETALS, RawDefault.literal(DEFAULT_ENHANCED_PETALS),
                        BalanceBound.count(1.0d, 64.0d), BalanceUnit.COUNT, "强化桃花落英每份片数。")
                .integerParameter(FALLEN_LIFE, RawDefault.literal(DEFAULT_FALLEN_LIFE),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "强化桃花落英寿命。")
                .build());
    }

    private static void declareSteps(BalanceRegistry registry) {
        registry.acceptSpecial(TechniqueBalanceSpec.builder(SNAP)
                .numberParameter(STEP_DISTANCE, RawDefault.literal(DEFAULT_STEP_DISTANCE),
                        BalanceBound.nonNegativeSize(), BalanceUnit.BLOCKS, "折芳地面步距。")
                .numberParameter(AIR_STEP_DISTANCE, RawDefault.literal(DEFAULT_AIR_STEP_DISTANCE),
                        BalanceBound.nonNegativeSize(), BalanceUnit.BLOCKS, "折芳空中步距。")
                .numberParameter(SLASH_WIDTH, RawDefault.literal(DEFAULT_SLASH_WIDTH),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "折芳横斩全宽。")
                .integerParameter(DEATH_WINDOW, RawDefault.literal(DEFAULT_DEATH_WINDOW),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "折芳从命中到死亡的最长间隔。")
                .integerParameter(UPPER_LOTS, RawDefault.literal(DEFAULT_SNAP_LOTS),
                        BalanceBound.count(1, 64), BalanceUnit.COUNT, "折芳每剑合计最多震落份数。")
                .integerParameter(PETALS_PER_LOT, RawDefault.literal(DEFAULT_PETALS_PER_LOT),
                        BalanceBound.count(1, 64), BalanceUnit.COUNT, "折芳每份落英片数。")
                .build());
        registry.acceptSpecial(TechniqueBalanceSpec.builder(STARTLED)
                .numberParameter(GROUND_TOLERANCE, RawDefault.literal(DEFAULT_GROUND_TOLERANCE),
                        BalanceBound.nonNegativeSize(), BalanceUnit.BLOCKS, "惊红施法时脚底到地面的最大落差。")
                .numberParameter(SLIDE_DISTANCE, RawDefault.literal(DEFAULT_SLIDE_DISTANCE),
                        BalanceBound.nonNegativeSize(), BalanceUnit.BLOCKS, "惊红水平滑行距离。")
                .integerParameter(FALLEN_LOTS, RawDefault.literal(DEFAULT_STARTLED_LOTS),
                        BalanceBound.count(1, 64), BalanceUnit.COUNT, "惊红起点散瓣份数。")
                .integerParameter(LOWER_PETALS, RawDefault.literal(DEFAULT_STARTLED_LOWER_PETALS),
                        BalanceBound.count(1, 64), BalanceUnit.COUNT, "惊红每份最少片数。")
                .integerParameter(UPPER_PETALS, RawDefault.literal(DEFAULT_STARTLED_UPPER_PETALS),
                        BalanceBound.count(1, 64), BalanceUnit.COUNT, "惊红每份最多片数。")
                .integerParameter(FALLEN_LIFE, RawDefault.literal(DEFAULT_FALLEN_LIFE),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "惊红散瓣寿命。")
                .build());
    }

    private static void declareSword(BalanceRegistry registry, String techniqueId, String name) {
        boolean crimson = CRIMSON.equals(techniqueId);
        TechniqueBalanceSpec.Builder builder = TechniqueBalanceSpec.builder(techniqueId)
                .integerParameter(LOWER_WAVE_LOTS, RawDefault.literal(DEFAULT_LOWER_WAVE_LOTS),
                        BalanceBound.count(1.0d, 64.0d), BalanceUnit.COUNT, name + "最少取瓣份数。")
                .integerParameter(UPPER_WAVE_LOTS, RawDefault.literal(DEFAULT_UPPER_WAVE_LOTS),
                        BalanceBound.count(1.0d, 64.0d), BalanceUnit.COUNT, name + "最多取瓣份数。")
                .integerParameter(WAVE_GROUP, RawDefault.literal(DEFAULT_WAVE_GROUP),
                        BalanceBound.count(1.0d, 64.0d), BalanceUnit.COUNT, name + "每道满浪份数。")
                .integerParameter(WAVE_GAP, RawDefault.literal(DEFAULT_WAVE_GAP),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, name + "相邻花浪间隔。")
                .numberParameter(WAVE_REACH, RawDefault.literal(DEFAULT_WAVE_REACH),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, name + "剑路长度。");
        if (crimson) {
            builder.numberParameter(WAVE_WIDTH, RawDefault.literal(DEFAULT_WAVE_WIDTH),
                            BalanceBound.positiveSize(), BalanceUnit.BLOCKS, name + "浪宽。")
                    .numberParameter(WAVE_SPEED, RawDefault.literal(DEFAULT_WAVE_SPEED),
                            BalanceBound.positiveSpeed(), BalanceUnit.BLOCKS_PER_TICK, name + "花浪推进速度。");
        } else {
            builder.integerParameter(RETURN_LIFE, RawDefault.literal(DEFAULT_RETURN_LIFE),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, name + "花流时长。")
                .numberParameter(RETURN_REACH, RawDefault.literal(DEFAULT_RETURN_REACH),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, name + "花流长度。")
                .numberParameter(RETURN_HALF_WIDTH, RawDefault.literal(DEFAULT_RETURN_HALF_WIDTH),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, name + "花流半宽。")
                .integerParameter(RETURN_PASSES, RawDefault.literal(DEFAULT_RETURN_PASSES),
                        BalanceBound.count(1.0d, 16.0d), BalanceUnit.COUNT, name + "单瓣单目标最多擦中次数。");
        }
        registry.acceptSpecial(builder.build());
    }

    public static int count(String techniqueId, String key, int fallback) {
        int value = SpecialBalance.integer(techniqueId, key, fallback);
        return value > 0 ? value : fallback;
    }

    public static int nonNegative(String techniqueId, String key, int fallback) {
        int value = SpecialBalance.integer(techniqueId, key, fallback);
        return value >= 0 ? value : fallback;
    }

    public static double size(String techniqueId, String key, double fallback) {
        double value = SpecialBalance.number(techniqueId, key, fallback);
        return Double.isFinite(value) && value > 0.0d ? value : fallback;
    }

    public static double amount(String techniqueId, String key, double fallback) {
        double value = SpecialBalance.number(techniqueId, key, fallback);
        return Double.isFinite(value) && value >= 0.0d ? value : fallback;
    }
}
