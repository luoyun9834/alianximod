package com.bslx.XueXiMod.shu.technique.release.water.gentle;

import com.bslx.XueXiMod.shu.technique.release.deflection.IncomingStrikeOffer;
import com.bslx.XueXiMod.shu.technique.release.deflection.RingAoeBypass;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * 合格的近战直击和单体弹射物才能占窗口。
 * 爆炸、音爆、龙息、药水云、环境伤和持续伤既不触发也不收窗。
 */
public final class WaterGentleAdmission {
    private WaterGentleAdmission() {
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
            return source.getDirectEntity() instanceof Projectile
                    && !RingAoeBypass.matches(source);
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
