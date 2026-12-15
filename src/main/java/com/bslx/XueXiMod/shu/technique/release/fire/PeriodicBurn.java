package com.bslx.XueXiMod.shu.technique.release.fire;

import com.bslx.XueXiMod.carrier.BatchCarrierIds;
import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.balance.BalanceRegistry;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.status.fire.seed.FireSeedState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * 原版 {@code on_fire} 周期灼伤。只认服务端 {@code Entity.baseTick} 里那一次真实扣血，
 * 不认火方块、营火、熔岩或熔岩地面。直击的本体火种仍走命中去重。
 */
public final class PeriodicBurn {
    private static final ThreadLocal<Integer> VANILLA_TICK_DEPTH = ThreadLocal.withInitial(() -> 0);

    private PeriodicBurn() {
    }

    /** 原版实体周期入口开始。只有这一层里的 {@code on_fire} 才算周期灼伤。 */
    public static void enterVanillaTick() {
        VANILLA_TICK_DEPTH.set(VANILLA_TICK_DEPTH.get() + 1);
    }

    /** 和 {@link #enterVanillaTick()} 成对退出。异常路径也必须调用。 */
    public static void exitVanillaTick() {
        int depth = VANILLA_TICK_DEPTH.get() - 1;
        if (depth <= 0) {
            VANILLA_TICK_DEPTH.remove();
            return;
        }
        VANILLA_TICK_DEPTH.set(depth);
    }

    public static boolean insideVanillaTick() {
        return VANILLA_TICK_DEPTH.get() > 0;
    }

    /** 没有实体和世界时，只判断伤害类型、来源和是否处在原版周期里。 */
    public static boolean matchesCycle(boolean onFireDamage, boolean hasAttacker) {
        return insideVanillaTick() && onFireDamage && !hasAttacker;
    }

    public static void declareBalance() {
        BalanceRegistry.declareSpecial(SpecialBalance.begin(BatchCarrierIds.SPARK)
                .integerParameter(BalanceKeys.BURN_SECONDS,
                        RawDefault.literal(BatchCarrierIds.SPARK_BURN_SECONDS),
                        BalanceBound.count(1.0d, BalanceBound.TICK_UPPER),
                        BalanceUnit.COUNT, "火苗点燃秒数。只抬高较短的原版着火，火焰保护仍可缩短。")
                .integerParameter(BalanceKeys.EMBER_SEED_COUNT,
                        RawDefault.literal(BatchCarrierIds.SPARK_EMBER_SEEDS),
                        BalanceBound.count(0.0d, FireLimits.SEED_CAP),
                        BalanceUnit.COUNT, "原版周期灼伤每次真正扣血后的固定火种。")
                .build());
    }

    /** 配置后的点燃秒数。未封存时保持普通术式的 4 秒。 */
    public static int burnSeconds() {
        return Math.max(1, SpecialBalance.integer(BatchCarrierIds.SPARK, BalanceKeys.BURN_SECONDS,
                BatchCarrierIds.SPARK_BURN_SECONDS));
    }

    /** 配置后的每跳火种。未封存时保持 3。 */
    public static int emberSeeds() {
        return Math.max(0, SpecialBalance.integer(BatchCarrierIds.SPARK, BalanceKeys.EMBER_SEED_COUNT,
                BatchCarrierIds.SPARK_EMBER_SEEDS));
    }

    /**
     * 在原版伤害事件已经派发之后读取最终金额。
     * 攻击被取消、免疫、护盾挡完、冷却吞掉，或最终伤害不是正数，都不入账。
     */
    public static boolean accepts(LivingHurtEvent event) {
        if (event == null || event.isCanceled() || event.getAmount() <= 0.0F) {
            return false;
        }
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        if (target == null || source == null || !source.is(DamageTypes.ON_FIRE) || source.getEntity() != null) {
            return false;
        }
        if (!insideVanillaTick()) {
            return false;
        }
        if (!(target.level() instanceof ServerLevel) || target.level().isClientSide()) {
            return false;
        }
        if (!target.isAlive() || target.isRemoved() || target.isInvulnerable()) {
            return false;
        }
        if (target.isInvulnerableTo(source) || target.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE)) {
            return false;
        }
        return !target.isDamageSourceBlocked(source);
    }

    /**
     * 护甲、魔法和吸收都结束后，只有真正扣到生命或吸收才产种。
     * 原版 {@code on_fire} 没有攻击者，入账不写施法归属。
     */
    public static int deposit(LivingDamageEvent event) {
        if (event == null || event.isCanceled() || event.getAmount() <= 0.0F) {
            return 0;
        }
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        if (target == null || source == null || !source.is(DamageTypes.ON_FIRE) || source.getEntity() != null) {
            return 0;
        }
        if (!insideVanillaTick()) {
            return 0;
        }
        if (!(target.level() instanceof ServerLevel) || target.level().isClientSide() || !target.isAlive()) {
            return 0;
        }
        int points = emberSeeds();
        if (points <= 0) {
            return 0;
        }
        int increased = FireSeedState.depositUnscoped(target, points);
        return Math.max(0, increased);
    }
}
