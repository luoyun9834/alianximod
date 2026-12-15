package com.bslx.XueXiMod.carrier;

import com.bslx.XueXiMod.shu.technique.enchant.TideMarkSuccess;
import com.bslx.XueXiMod.shu.technique.release.TechniqueHits;
import com.bslx.XueXiMod.shu.technique.release.batch.HitVerdict;
import com.bslx.XueXiMod.training.TrainingDamage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

/**
 * 飞行载体自己打出的直接伤害。没有出生根时不在命中现场补造。
 * 留焰火径打出的仍是宿主直伤，记火苗或陨岩，不另记 fire_flame_trail。
 * 火迹等加成才产生的独立伤害不走这里，宿主和留焰都不取这段读数。
 */
public final class CarrierDamageAccount {
    private CarrierDamageAccount() {
    }

    public static HitVerdict classify(LivingEntity target, ServerPlayer owner,
                                      UUID rootCastId, UUID hostId, String techniqueId,
                                      String element, float directAmount, float deliveredAmount,
                                      TideMarkSuccess tide, long roundIndex) {
        return classify(target, owner, rootCastId, hostId, techniqueId, element,
                directAmount, deliveredAmount, tide, roundIndex, true);
    }

    /**
     * 单次攻击传 false，全部副本共用创建时的根。
     * 持续接触才传 true，按宿主和轮次派生稳定身份。
     */
    public static HitVerdict classify(LivingEntity target, ServerPlayer owner,
                                      UUID rootCastId, UUID hostId, String techniqueId,
                                      String element, float directAmount, float deliveredAmount,
                                      TideMarkSuccess tide, long roundIndex, boolean periodic) {
        if (owner == null || rootCastId == null || techniqueId == null || techniqueId.isBlank()
                || !Float.isFinite(directAmount) || directAmount <= 0.0F) {
            return TechniqueHits.classifyRespecting(target, owner, deliveredAmount, tide);
        }
        UUID reportCast = periodic
                ? TrainingDamage.round(rootCastId, hostId == null ? owner.getUUID() : hostId, roundIndex)
                : rootCastId;
        String actualElement = element == null || element.isBlank() ? "auto" : element;
        TechniqueHits.bindAttribution(owner.getUUID(), techniqueId, actualElement, directAmount);
        try (TrainingDamage.Scope castScope = TrainingDamage.cast(reportCast)) {
            return TechniqueHits.classifyRespecting(target, owner, deliveredAmount, tide);
        } finally {
            TechniqueHits.clearAttribution();
        }
    }
}
