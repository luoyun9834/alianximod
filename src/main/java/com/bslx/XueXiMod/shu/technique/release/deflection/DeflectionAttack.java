package com.bslx.XueXiMod.shu.technique.release.deflection;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;

/**
 * 一次近战或弹体接触的身份。victim 可以空，表示这条线段还没有合法受击者。
 * 只描述谁在打，不改宿主几何。
 * rawDamage 是难度缩放前的原始伤害。箭矢没有单独原伤时与 direct 相同。
 * source 只给 AOE 穿透判定；近战预约时可以为空。
 */
public record DeflectionAttack(LivingEntity actor, Entity direct, LivingEntity victim, Kind kind,
                               float rawDamage, DamageSource source) {
    public DeflectionAttack(LivingEntity actor, Entity direct, LivingEntity victim, Kind kind) {
        this(actor, direct, victim, kind, 0f, null);
    }

    public enum Kind {
        MELEE,
        PROJECTILE
    }
}
