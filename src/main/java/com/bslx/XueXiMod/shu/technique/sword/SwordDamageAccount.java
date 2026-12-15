package com.bslx.XueXiMod.shu.technique.sword;

import com.bslx.XueXiMod.shu.technique.enchant.TideMarkSuccess;
import com.bslx.XueXiMod.shu.technique.release.TechniqueHits;
import com.bslx.XueXiMod.shu.technique.release.batch.HitVerdict;
import com.bslx.XueXiMod.shu.technique.release.domain.AttackEnchantmentContext;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainAuraResolver;
import com.bslx.XueXiMod.training.TrainingDamage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

/**
 * 飞剑的直接伤害身份。生成时取一次，命中时不再另造根。
 * 旧存档没有身份时保持原来的伤害，不补记训练账。
 */
final class SwordDamageAccount {
    private static final String PHANTOM_SWORD = "phantom_sword";
    private static final String SWORD_COME = "sword_come";
    private static final String SWORD_RETURN_ALL = "sword_return_all";
    private static final String PHANTOM_SWORD_SURGE = "phantom_sword_surge";

    private SwordDamageAccount() {
    }

    static void captureBirth(SwordEntity sword, String techniqueId) {
        if (sword == null || techniqueId == null || techniqueId.isBlank()) {
            return;
        }
        sword.rememberDirectCast(TrainingDamage.castId(), techniqueId);
    }

    static void captureRecall(SwordEntity sword) {
        if (sword == null) {
            return;
        }
        sword.rememberRecallCast(TrainingDamage.castId());
    }

    static void save(SwordEntity sword, CompoundTag tag) {
        if (sword.directCastId != null) {
            tag.putUUID("DirectCast", sword.directCastId);
        }
        if (sword.directTechniqueId != null && !sword.directTechniqueId.isBlank()) {
            tag.putString("DirectTechnique", sword.directTechniqueId);
        }
        if (sword.recallCastId != null) {
            tag.putUUID("RecallCast", sword.recallCastId);
        }
    }

    static void load(SwordEntity sword, CompoundTag tag) {
        sword.directCastId = tag.hasUUID("DirectCast") ? tag.getUUID("DirectCast") : null;
        String techniqueId = tag.contains("DirectTechnique") ? tag.getString("DirectTechnique") : "";
        sword.directTechniqueId = techniqueId == null || techniqueId.isBlank() ? null : techniqueId;
        sword.recallCastId = tag.hasUUID("RecallCast") ? tag.getUUID("RecallCast") : null;
    }

    static HitVerdict classify(SwordEntity sword, LivingEntity target, ServerPlayer owner,
                               float requestedAmount, TideMarkSuccess tide) {
        float deliveredAmount = deliveredAmount(sword, owner, requestedAmount);
        Strike strike = strikeOf(sword);
        UUID casterId = owner == null ? null : owner.getUUID();
        if (strike == null || casterId == null || !Float.isFinite(requestedAmount) || requestedAmount <= 0.0F) {
            return classifyVanilla(target, owner, deliveredAmount, sword != null && sword.surgeFlight, tide);
        }
        float directAmount = Math.min(requestedAmount, deliveredAmount);
        TechniqueHits.bindAttribution(casterId, strike.techniqueId, "physical", directAmount);
        try (TrainingDamage.Scope castScope = TrainingDamage.cast(strike.castId)) {
            return classifyVanilla(target, owner, deliveredAmount, sword.surgeFlight, tide);
        } finally {
            TechniqueHits.clearAttribution();
        }
    }

    static boolean hurtOffline(SwordEntity sword, LivingEntity target, DamageSource source, float requestedAmount) {
        Strike strike = strikeOf(sword);
        UUID casterId = sword == null ? null : sword.ownerUuid();
        if (strike == null || casterId == null || !Float.isFinite(requestedAmount) || requestedAmount <= 0.0F) {
            return target.hurt(source, requestedAmount);
        }
        try (TrainingDamage.Scope castScope = TrainingDamage.cast(strike.castId)) {
            return TrainingDamage.hurt(target, source, requestedAmount, casterId, strike.techniqueId, "physical");
        }
    }

    private static HitVerdict classifyVanilla(LivingEntity target, ServerPlayer owner, float amount,
                                              boolean respecting, TideMarkSuccess tide) {
        TideMarkSuccess contribution = tide == null ? TideMarkSuccess.NONE : tide;
        if (respecting) {
            return TechniqueHits.classifyRespecting(target, owner, amount, contribution);
        }
        return TechniqueHits.classifyHit(target, owner, amount,
                TechniqueHits.Landing.BYPASS_INVULNERABILITY, contribution);
    }

    private static float deliveredAmount(SwordEntity sword, ServerPlayer owner, float requestedAmount) {
        if (sword == null || sword.surgeFlight || owner == null) {
            return requestedAmount;
        }
        return DomainAuraResolver.merge(requestedAmount, owner, AttackEnchantmentContext.Kind.ROOT_TECHNIQUE);
    }

    private static Strike strikeOf(SwordEntity sword) {
        if (sword == null) {
            return null;
        }
        if (sword.state() == SwordEntity.RETURN) {
            return sword.recallCastId == null ? null : new Strike(sword.recallCastId, SWORD_COME);
        }
        if (sword.directCastId == null) {
            return null;
        }
        String techniqueId = sword.directTechniqueId;
        if (techniqueId == null || techniqueId.isBlank()) {
            if (sword.surgeFlight) {
                techniqueId = PHANTOM_SWORD_SURGE;
            } else if (sword.isPhantom()) {
                techniqueId = PHANTOM_SWORD;
            } else {
                return null;
            }
        }
        if (sword.state() == SwordEntity.VORTEX && PHANTOM_SWORD.equals(techniqueId)) {
            techniqueId = SWORD_RETURN_ALL;
        }
        if (sword.surgeFlight && (techniqueId == null || PHANTOM_SWORD.equals(techniqueId))) {
            techniqueId = PHANTOM_SWORD_SURGE;
        }
        return new Strike(sword.directCastId, techniqueId);
    }

    private record Strike(UUID castId, String techniqueId) {
    }
}
