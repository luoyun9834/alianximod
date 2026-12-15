package com.bslx.XueXiMod.shu.technique.release.deflection;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * 一次尚未进入护体偏转和卸伤的来袭攻击。
 * 优先承接只看这一份事实，不在公共结算里按术式编号分叉。
 */
public record IncomingStrikeOffer(LivingEntity defender, LivingEntity attacker, DamageSource source,
                                  float rawDamage, Kind kind, boolean settleNow) {
    public IncomingStrikeOffer(LivingEntity defender, LivingEntity attacker, DamageSource source,
                               float rawDamage, Kind kind) {
        this(defender, attacker, source, rawDamage, kind, false);
    }

    public enum Kind {
        MELEE,
        PROJECTILE
    }
}
