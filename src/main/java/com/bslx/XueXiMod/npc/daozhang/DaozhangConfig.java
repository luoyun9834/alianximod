package com.bslx.XueXiMod.npc.daozhang;

import net.minecraftforge.common.ForgeConfigSpec;

/** 道长自己的服务端数值。施法时拍一次快照，不读玩家武器、法力或术式倍率。 */
public final class DaozhangConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    private static final ForgeConfigSpec.DoubleValue TALISMAN_DAMAGE = BUILDER
            .comment("灵符固定伤害。")
            .defineInRange("daozhang.talismanDamage", 6.0D, 0.0D, 1000.0D);
    private static final ForgeConfigSpec.DoubleValue FIRE_DAMAGE = BUILDER
            .comment("火系弹体固定伤害。")
            .defineInRange("daozhang.fireDamage", 7.0D, 0.0D, 1000.0D);
    private static final ForgeConfigSpec.DoubleValue PROJECTILE_SPEED = BUILDER
            .comment("弹体每刻速度，单位是方块。")
            .defineInRange("daozhang.projectileSpeed", 1.15D, 0.05D, 8.0D);
    private static final ForgeConfigSpec.IntValue CAST_COOLDOWN = BUILDER
            .comment("一次施法后的冷却，单位是刻。")
            .defineInRange("daozhang.castCooldownTicks", 36, 1, 1200);
    private static final ForgeConfigSpec.DoubleValue CAST_RANGE = BUILDER
            .comment("选敌和弹体最大射程，单位是方块。")
            .defineInRange("daozhang.castRange", 18.0D, 2.0D, 64.0D);
    private static final ForgeConfigSpec.IntValue PROJECTILE_LIFE = BUILDER
            .comment("弹体寿命，单位是刻。")
            .defineInRange("daozhang.projectileLifeTicks", 28, 1, 200);
    private static final ForgeConfigSpec.IntValue FIRE_SECONDS = BUILDER
            .comment("火系命中被接受后的着火秒数。")
            .defineInRange("daozhang.fireSeconds", 3, 0, 30);
    private static final ForgeConfigSpec.IntValue WINDUP_TICKS = BUILDER
            .comment("起手到释放的刻数。")
            .defineInRange("daozhang.windupTicks", 8, 1, 200);
    private static final ForgeConfigSpec.IntValue RECOVER_TICKS = BUILDER
            .comment("释放后的恢复刻数，计入同一次施法。")
            .defineInRange("daozhang.recoverTicks", 16, 1, 200);
    private static final ForgeConfigSpec.DoubleValue STOP_DISTANCE = BUILDER
            .comment("追击停步距离，单位是方块。")
            .defineInRange("daozhang.stopDistance", 1.2D, 0.2D, 8.0D);
    private static final ForgeConfigSpec.DoubleValue THRUST_LENGTH = BUILDER
            .comment("刺击纵深，单位是方块。")
            .defineInRange("daozhang.thrustLength", 3.0D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue THRUST_WIDTH = BUILDER
            .comment("刺击宽度，单位是方块。")
            .defineInRange("daozhang.thrustWidth", 1.0D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue THRUST_HEIGHT = BUILDER
            .comment("刺击高度，单位是方块。")
            .defineInRange("daozhang.thrustHeight", 1.0D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue THRUST_DAMAGE = BUILDER
            .comment("刺击固定伤害。")
            .defineInRange("daozhang.thrustDamage", 8.0D, 0.0D, 1000.0D);
    private static final ForgeConfigSpec.DoubleValue HORIZONTAL_LENGTH = BUILDER
            .comment("横劈纵深，单位是方块。")
            .defineInRange("daozhang.horizontalLength", 3.0D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue HORIZONTAL_WIDTH = BUILDER
            .comment("横劈宽度，单位是方块。")
            .defineInRange("daozhang.horizontalWidth", 5.0D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue HORIZONTAL_DAMAGE = BUILDER
            .comment("横劈固定伤害。")
            .defineInRange("daozhang.horizontalDamage", 7.0D, 0.0D, 1000.0D);
    private static final ForgeConfigSpec.DoubleValue VERTICAL_LENGTH = BUILDER
            .comment("竖劈纵深，单位是方块。")
            .defineInRange("daozhang.verticalLength", 1.5D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue VERTICAL_WIDTH = BUILDER
            .comment("竖劈宽度，单位是方块。")
            .defineInRange("daozhang.verticalWidth", 1.6D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue VERTICAL_HEIGHT = BUILDER
            .comment("竖劈高度，单位是方块。")
            .defineInRange("daozhang.verticalHeight", 2.0D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue VERTICAL_DAMAGE = BUILDER
            .comment("竖劈固定伤害。")
            .defineInRange("daozhang.verticalDamage", 10.0D, 0.0D, 1000.0D);
    private static final ForgeConfigSpec.DoubleValue WAVE_LENGTH = BUILDER
            .comment("浪的纵深，单位是方块。")
            .defineInRange("daozhang.waveLength", 4.0D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue WAVE_WIDTH = BUILDER
            .comment("浪的宽度，单位是方块。")
            .defineInRange("daozhang.waveWidth", 5.0D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue WAVE_HEIGHT = BUILDER
            .comment("浪的高度，单位是方块。")
            .defineInRange("daozhang.waveHeight", 1.5D, 0.2D, 16.0D);
    private static final ForgeConfigSpec.DoubleValue WAVE_DAMAGE = BUILDER
            .comment("浪的固定伤害。")
            .defineInRange("daozhang.waveDamage", 3.0D, 0.0D, 1000.0D);
    private static final ForgeConfigSpec.DoubleValue WAVE_PUSH = BUILDER
            .comment("浪在碰撞、可推动和抗性前的最大前推，单位是方块。")
            .defineInRange("daozhang.wavePushBlocks", 2.0D, 0.0D, 8.0D);
    private static final ForgeConfigSpec.IntValue VOLUME_LIFE = BUILDER
            .comment("三剑和浪的命中寿命，单位是刻。")
            .defineInRange("daozhang.volumeLifeTicks", 4, 1, 40);
    private static final ForgeConfigSpec.IntValue THRUST_WEIGHT = BUILDER
            .comment("刺击权重。0 表示不抽这招。")
            .defineInRange("daozhang.thrustWeight", 2, 0, 100);
    private static final ForgeConfigSpec.IntValue HORIZONTAL_WEIGHT = BUILDER
            .comment("横劈权重。0 表示不抽这招。")
            .defineInRange("daozhang.horizontalWeight", 2, 0, 100);
    private static final ForgeConfigSpec.IntValue VERTICAL_WEIGHT = BUILDER
            .comment("竖劈权重。0 表示不抽这招。")
            .defineInRange("daozhang.verticalWeight", 2, 0, 100);
    private static final ForgeConfigSpec.IntValue WAVE_WEIGHT = BUILDER
            .comment("浪的权重。0 表示不抽这招。")
            .defineInRange("daozhang.waveWeight", 2, 0, 100);
    private static final ForgeConfigSpec.IntValue WEEPING_WEIGHT = BUILDER
            .comment("垂丝权重。0 表示不抽这招。水线未接入前抽到也不生成。")
            .defineInRange("daozhang.weepingWeight", 2, 0, 100);
    private static final ForgeConfigSpec.IntValue TALISMAN_WEIGHT = BUILDER
            .comment("灵符权重。0 表示不抽这招。")
            .defineInRange("daozhang.talismanWeight", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue FIRE_WEIGHT = BUILDER
            .comment("火弹权重。0 表示不抽这招。")
            .defineInRange("daozhang.fireWeight", 1, 0, 100);
    private static final ForgeConfigSpec.DoubleValue SUPPORT_CHANCE = BUILDER
            .comment("每次进攻前尝试潮印或水幕的概率。")
            .defineInRange("daozhang.supportChance", 0.25D, 0.0D, 1.0D);
    private static final ForgeConfigSpec.IntValue TIDE_ARM_TICKS = BUILDER
            .comment("潮印武装最长保持的刻数。")
            .defineInRange("daozhang.tideArmTicks", 80, 1, 1200);
    private static final ForgeConfigSpec.DoubleValue TIDE_DAMAGE = BUILDER
            .comment("潮印兑现时加在基础伤害上的额外伤害。")
            .defineInRange("daozhang.tideDamage", 2.0D, 0.0D, 1000.0D);
    private static final ForgeConfigSpec.IntValue TIDE_WETNESS = BUILDER
            .comment("潮印兑现时给目标的湿度。")
            .defineInRange("daozhang.tideWetness", 5, 0, 100);
    private static final ForgeConfigSpec.DoubleValue TIDE_MOMENTUM = BUILDER
            .comment("潮印兑现时交给水线的水势。")
            .defineInRange("daozhang.tideMomentum", 2.0D, 0.0D, 1000.0D);

    public static final ForgeConfigSpec.IntValue HEALTH_STEP = growth("healthStep", 2, 1, 20, "每次固本增加的生命点");
    public static final ForgeConfigSpec.IntValue MORTAL_MANA = growth("mortalMana", 40, 1, 1000, "凡胎每次拓海法力");
    public static final ForgeConfigSpec.IntValue MYSTIC_MANA = growth("mysticMana", 60, 1, 1000, "通玄每次拓海法力");
    public static final ForgeConfigSpec.IntValue ADVANCED_MANA = growth("advancedMana", 90, 1, 1000, "化境每次拓海法力");
    public static final ForgeConfigSpec.IntValue BASE_REGEN = growth("baseRegen", 5, 0, 100, "基础法力每秒回复");
    public static final ForgeConfigSpec.IntValue REGEN_STEP = growth("regenStep", 1, 0, 100, "每完成一阶拓海增加的每秒回复");
    public static final ForgeConfigSpec.IntValue REST_DELAY = growth("restTicks", 100, 1, 1200, "调息等待刻数");
    public static final ForgeConfigSpec.IntValue REST_PERCENT = growth("restPercent", 3, 0, 100, "每秒额外回复人物上限的百分数");

    private static ForgeConfigSpec.IntValue growth(String key, int value, int lowerBound, int upperBound, String unit) {
        return BUILDER.comment(unit).defineInRange("daozhang.growth." + key, value, lowerBound, upperBound);
    }

    public static final ForgeConfigSpec SPEC = buildSpec();

    private DaozhangConfig() {
    }

    private static ForgeConfigSpec buildSpec() {
        DaozhangWaterConfig.define(BUILDER);
        return BUILDER.build();
    }

    public static float talismanDamage() {
        return TALISMAN_DAMAGE.get().floatValue();
    }

    public static float fireDamage() {
        return FIRE_DAMAGE.get().floatValue();
    }

    public static double projectileSpeed() {
        return PROJECTILE_SPEED.get();
    }

    public static int castCooldownTicks() {
        return CAST_COOLDOWN.get();
    }

    public static double castRange() {
        return CAST_RANGE.get();
    }

    public static int projectileLifeTicks() {
        return PROJECTILE_LIFE.get();
    }

    public static int fireSeconds() {
        return FIRE_SECONDS.get();
    }

    public static int windupTicks() {
        return WINDUP_TICKS.get();
    }

    public static int recoverTicks() {
        return RECOVER_TICKS.get();
    }

    public static double stopDistance() {
        return STOP_DISTANCE.get();
    }

    public static double thrustLength() {
        return THRUST_LENGTH.get();
    }

    public static double thrustWidth() {
        return THRUST_WIDTH.get();
    }

    public static double thrustHeight() {
        return THRUST_HEIGHT.get();
    }

    public static float thrustDamage() {
        return THRUST_DAMAGE.get().floatValue();
    }

    public static double horizontalLength() {
        return HORIZONTAL_LENGTH.get();
    }

    public static double horizontalWidth() {
        return HORIZONTAL_WIDTH.get();
    }

    public static float horizontalDamage() {
        return HORIZONTAL_DAMAGE.get().floatValue();
    }

    public static double verticalLength() {
        return VERTICAL_LENGTH.get();
    }

    public static double verticalWidth() {
        return VERTICAL_WIDTH.get();
    }

    public static double verticalHeight() {
        return VERTICAL_HEIGHT.get();
    }

    public static float verticalDamage() {
        return VERTICAL_DAMAGE.get().floatValue();
    }

    public static double waveLength() {
        return WAVE_LENGTH.get();
    }

    public static double waveWidth() {
        return WAVE_WIDTH.get();
    }

    public static double waveHeight() {
        return WAVE_HEIGHT.get();
    }

    public static float waveDamage() {
        return WAVE_DAMAGE.get().floatValue();
    }

    public static double wavePushBlocks() {
        return WAVE_PUSH.get();
    }

    public static int volumeLifeTicks() {
        return VOLUME_LIFE.get();
    }

    public static int thrustWeight() {
        return THRUST_WEIGHT.get();
    }

    public static int horizontalWeight() {
        return HORIZONTAL_WEIGHT.get();
    }

    public static int verticalWeight() {
        return VERTICAL_WEIGHT.get();
    }

    public static int waveWeight() {
        return WAVE_WEIGHT.get();
    }

    public static int weepingWeight() {
        return WEEPING_WEIGHT.get();
    }

    public static int talismanWeight() {
        return TALISMAN_WEIGHT.get();
    }

    public static int fireWeight() {
        return FIRE_WEIGHT.get();
    }

    public static double supportChance() {
        return SUPPORT_CHANCE.get();
    }

    public static int tideArmTicks() {
        return TIDE_ARM_TICKS.get();
    }

    public static float tideDamage() {
        return TIDE_DAMAGE.get().floatValue();
    }

    public static int tideWetness() {
        return TIDE_WETNESS.get();
    }

    public static double tideMomentum() {
        return TIDE_MOMENTUM.get();
    }

    public static Snapshot capture() {
        return new Snapshot(
                talismanDamage(), fireDamage(), projectileSpeed(), castCooldownTicks(), castRange(),
                projectileLifeTicks(), fireSeconds(), windupTicks(), recoverTicks(), stopDistance(),
                thrustLength(), thrustWidth(), thrustHeight(), thrustDamage(),
                horizontalLength(), horizontalWidth(), horizontalDamage(),
                verticalLength(), verticalWidth(), verticalHeight(), verticalDamage(),
                waveLength(), waveWidth(), waveHeight(), waveDamage(), wavePushBlocks(), volumeLifeTicks(),
                thrustWeight(), horizontalWeight(), verticalWeight(), waveWeight(), weepingWeight(),
                talismanWeight(), fireWeight(), supportChance(),
                tideArmTicks(), tideDamage(), tideWetness(), tideMomentum());
    }

    /** 一次施法读到的全部数值。释放途中配置再改，不改这一次。 */
    public record Snapshot(
            float talismanDamage,
            float fireDamage,
            double projectileSpeed,
            int castCooldownTicks,
            double castRange,
            int projectileLifeTicks,
            int fireSeconds,
            int windupTicks,
            int recoverTicks,
            double stopDistance,
            double thrustLength,
            double thrustWidth,
            double thrustHeight,
            float thrustDamage,
            double horizontalLength,
            double horizontalWidth,
            float horizontalDamage,
            double verticalLength,
            double verticalWidth,
            double verticalHeight,
            float verticalDamage,
            double waveLength,
            double waveWidth,
            double waveHeight,
            float waveDamage,
            double wavePushBlocks,
            int volumeLifeTicks,
            int thrustWeight,
            int horizontalWeight,
            int verticalWeight,
            int waveWeight,
            int weepingWeight,
            int talismanWeight,
            int fireWeight,
            double supportChance,
            int tideArmTicks,
            float tideDamage,
            int tideWetness,
            double tideMomentum) {
    }
}
