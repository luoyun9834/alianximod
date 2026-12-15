package com.bslx.XueXiMod.shu.technique.release.water.stillness;

import com.bslx.XueXiMod.shu.technique.release.deflection.IncomingStrikeOffer;
import com.bslx.XueXiMod.shu.technique.release.deflection.RingAoeBypass;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * 只接合格近战和单体弹射物。
 * 爆炸、音爆、龙息、药水、绕过无敌和持续伤害都直接放过。
 */
public final class WaterStillnessAdmission {
    private WaterStillnessAdmission() {
    }

    public static boolean admits(IncomingStrikeOffer offer) {
        if (offer == null || offer.defender() == null || offer.source() == null) {
            return false;
        }
        DamageSource source = offer.source();
        if (RingAoeBypass.matches(source) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        if (source.is(DamageTypeTags.IS_EXPLOSION)
                || source.is(DamageTypeTags.IS_FIRE)
                || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypeTags.IS_FALL)
                || source.is(DamageTypeTags.IS_FREEZING)) {
            return false;
        }
        if (offer.kind() == IncomingStrikeOffer.Kind.PROJECTILE) {
            return source.getDirectEntity() instanceof Projectile;
        }
        if (offer.kind() != IncomingStrikeOffer.Kind.MELEE) {
            return false;
        }
        LivingEntity attacker = offer.attacker();
        return attacker != null
                && attacker != offer.defender()
                && source.getDirectEntity() == attacker
                && source.getEntity() == attacker;
    }
}
