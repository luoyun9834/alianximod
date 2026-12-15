package com.bslx.XueXiMod.shu.technique.release.deflection;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.guard.GuardDefinition;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.DragonFireball;

/**
 * 只绕过水环的 AOE 伤害。爆炸标签、音爆、龙息，以及喷溅药水、效果云、龙火球直接穿透。
 * 不改场地卸伤，也不把普通近战和单体箭算进去。
 */
public final class RingAoeBypass {
    public static final TagKey<DamageType> AOE_BYPASSES_RING = TagKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "aoe_bypasses_ring"));

    private RingAoeBypass() {
    }

    /** 伤害来源为空时不穿透。标签或直接载体命中时返回真。 */
    public static boolean matches(DamageSource source) {
        if (source == null) {
            return false;
        }
        if (source.is(AOE_BYPASSES_RING)) {
            return true;
        }
        Entity direct = source.getDirectEntity();
        return direct instanceof ThrownPotion
                || direct instanceof AreaEffectCloud
                || direct instanceof DragonFireball;
    }

    /** 偏转身份里的直接载体是否属于 AOE 穿透。没有伤害类型时只认载体。 */
    public static boolean matches(DeflectionAttack attack) {
        if (attack == null) {
            return false;
        }
        if (attack.source() != null && attack.source().is(AOE_BYPASSES_RING)) {
            return true;
        }
        Entity direct = attack.direct();
        return direct instanceof ThrownPotion
                || direct instanceof AreaEffectCloud
                || direct instanceof DragonFireball;
    }

    /** 当前护体是水环时才让 AOE 绕过卸伤。 */
    public static boolean bypassesGuard(String typeKey) {
        return "personal_ring".equals(typeKey) || GuardDefinition.RING_ID.equals(typeKey);
    }
}
