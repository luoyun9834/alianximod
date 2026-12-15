package com.bslx.XueXiMod.shu.technique.release.water.consume;

import com.bslx.XueXiMod.shu.technique.EnchantmentResolution;
import com.bslx.XueXiMod.shu.technique.enchant.TideMarkSuccess;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantmentSnapshot;
import com.bslx.XueXiMod.shu.technique.release.ReleaseBatch;
import com.bslx.XueXiMod.shu.technique.release.batch.HitVerdict;
import com.bslx.XueXiMod.shu.technique.release.water.rapids.RapidsRelease;
import com.bslx.XueXiMod.shu.technique.release.water.rapids.RapidsRuntime;
import com.bslx.XueXiMod.shu.technique.release.water.soak.SoakMarkRelease;
import com.bslx.XueXiMod.shu.technique.release.water.soak.SoakMarkRuntime;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * 消耗型附魔的命中入口。激流在伤害前并入同一刀，浸润只在合格命中后施湿。
 * 不按术式编号改宿主结算，只认快照里是否带这两种附魔。
 */
public final class ConsumableHit {
    private ConsumableHit() {
    }

    public static HitVerdict classify(LivingEntity target, ServerPlayer caster, float hostDamage,
                                      TideMarkSuccess tide,
                                      EnchantmentSnapshot snapshot, HitCall call) {
        return classify(target, caster, hostDamage, tide, carriesSoak(snapshot), carriesRapids(snapshot), call);
    }

    public static HitVerdict classify(LivingEntity target, ServerPlayer caster, float hostDamage,
                                      TideMarkSuccess tide,
                                      EnchantmentResolution resolution, HitCall call) {
        boolean soak = carriesSoak(resolution);
        boolean rapids = carriesRapids(resolution);
        return classify(target, caster, hostDamage, tide, soak, rapids, call);
    }

    public static HitVerdict classify(LivingEntity target, ServerPlayer caster, float hostDamage,
                                      TideMarkSuccess tide,
                                      boolean soak, boolean rapids, HitCall call) {
        return classifyShared(target, caster, hostDamage, tide, soak, rapids, call);
    }

    public static void afterQualified(ServerPlayer caster, LivingEntity target, boolean qualified,
                                      EnchantmentSnapshot snapshot) {
        if (!qualified || !armed(caster, snapshot, SoakMarkRelease.TECHNIQUE_ID) || target == null) {
            return;
        }
        SoakMarkRuntime.offer(caster, target, target.level().getGameTime());
    }

    public static void afterQualified(ServerPlayer caster, LivingEntity target, boolean qualified,
                                      EnchantmentResolution resolution) {
        if (!qualified || caster == null || target == null || resolution == null
                || !resolution.has(SoakMarkRelease.TECHNIQUE_ID)) {
            return;
        }
        SoakMarkRuntime.offer(caster, target, target.level().getGameTime());
    }

    /** 共享账本结算时使用出生时记下的浸润标记。 */
    public static void afterQualified(ServerPlayer caster, LivingEntity target, boolean qualified, boolean soakArmed) {
        ReleaseBatch batch = ReleaseBatch.current();
        boolean armed = soakArmed || (batch != null && batch.soakArmed());
        if (!qualified || !armed || caster == null || target == null) {
            return;
        }
        SoakMarkRuntime.offer(caster, target, target.level().getGameTime());
    }

    private static HitVerdict classifyShared(LivingEntity target, ServerPlayer caster, float hostDamage,
                                             TideMarkSuccess tide,
                                             boolean soak, boolean rapids, HitCall call) {
        float bonusDamage = 0.0F;
        if (rapids) {
            bonusDamage = RapidsRuntime.beginHit(caster, target, hostDamage);
        }
        float delivered = hostDamage + Math.max(0.0F, bonusDamage);
        final HitVerdict[] verdictHolder = {HitVerdict.INVALID_OR_CANCELLED};
        RapidsRuntime.deliver(target, () -> verdictHolder[0] = call.classify(delivered));
        HitVerdict verdict = verdictHolder[0];
        if (verdict != null && verdict.grantsSeeds()) {
            RapidsRuntime.accept(caster, true);
        }
        return verdict;
    }

    public static void finish(ServerPlayer caster) {
        RapidsRuntime.finish(caster);
    }

    private static boolean carriesSoak(EnchantmentSnapshot snapshot) {
        return snapshot != null && snapshot.basicTypeIds().contains(SoakMarkRelease.TECHNIQUE_ID);
    }

    private static boolean carriesSoak(EnchantmentResolution resolution) {
        return resolution != null && resolution.has(SoakMarkRelease.TECHNIQUE_ID);
    }

    private static boolean carriesRapids(EnchantmentSnapshot snapshot) {
        return snapshot != null && snapshot.basicTypeIds().contains(RapidsRelease.TECHNIQUE_ID);
    }

    private static boolean carriesRapids(EnchantmentResolution resolution) {
        return resolution != null && resolution.has(RapidsRelease.TECHNIQUE_ID);
    }

    private static boolean armed(ServerPlayer caster, EnchantmentSnapshot snapshot, String techniqueId) {
        return caster != null && snapshot != null && snapshot.basicTypeIds().contains(techniqueId);
    }

    @FunctionalInterface
    public interface HitCall {
        HitVerdict classify(float deliveredDamage);
    }
}
