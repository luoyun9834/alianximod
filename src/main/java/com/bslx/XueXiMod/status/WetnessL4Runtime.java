package com.bslx.XueXiMod.status;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.fire.ElementDamageScope;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/** 四级潮湿的快速窒息、Boss 禁飞减速，以及普通免溺亡灵的锁身和下沉。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class WetnessL4Runtime {
    public static final int AIR_INTERVAL_TICKS = 10;
    public static final int AIR_LOSS = 30;
    public static final float SUFFOCATION_DAMAGE = 2.0F;
    public static final double BOSS_SPEED_REDUCTION = -0.60D;
    public static final double PROJECTILE_SPEED_SCALE = 0.5D;
    public static final double SINK_SPEED = -0.08D;

    public static final UUID BOSS_SPEED_MODIFIER = UUID.fromString("9c4e2a71-6d18-4b05-8f37-1a0e5c9d2b64");
    public static final UUID UNDEAD_SPEED_MODIFIER = UUID.fromString("3f7a91c2-8e54-4d6b-b210-6c5d8a1e4f93");

    private static final String SCALED_PROJECTILE = "xueximod_wetness_l4_projectile_scaled";

    private WetnessL4Runtime() {
    }

    public static boolean levelFour(LivingEntity target) {
        return target != null && target.isAlive() && !target.level().isClientSide()
                && WetnessState.tierOf(WetnessState.read(target)) >= 4;
    }

    public static boolean boss(LivingEntity target) {
        return target instanceof EnderDragon
                || target instanceof WitherBoss
                || target.getType() == EntityType.WARDEN;
    }

    /** 旁观、创造和水下呼吸不走快速窒息；不能溺水的生物也不走。 */
    public static boolean canSuffocate(LivingEntity target) {
        if (target == null || target.isSpectator()) {
            return false;
        }
        if (target instanceof Player player && player.getAbilities().invulnerable) {
            return false;
        }
        if (net.minecraft.world.effect.MobEffectUtil.hasWaterBreathing(target)) {
            return false;
        }
        return target.canDrownInFluidType(ForgeMod.WATER_TYPE.get());
    }

    public static boolean pinsUndead(LivingEntity target) {
        return levelFour(target) && !boss(target) && target.getMobType() == MobType.UNDEAD && !canSuffocate(target);
    }

    public static boolean pinsBossFlight(LivingEntity target) {
        return levelFour(target) && boss(target);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity target = event.getEntity();
        if (target == null || target.level().isClientSide()) {
            return;
        }
        boolean active = levelFour(target);
        maintainSpeed(target, active);
        if (!active) {
            return;
        }
        if (canSuffocate(target)) {
            drainAir(target);
        }
        if (pinsUndead(target)) {
            sinkUndead(target);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onProjectileJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Projectile projectile)) {
            return;
        }
        CompoundTag data = projectile.getPersistentData();
        if (data.getBoolean(SCALED_PROJECTILE)) {
            return;
        }
        Entity owner = projectile.getOwner();
        if (!(owner instanceof LivingEntity living) || !pinsUndead(living)) {
            return;
        }
        Vec3 movement = projectile.getDeltaMovement();
        projectile.setDeltaMovement(movement.scale(PROJECTILE_SPEED_SCALE));
        data.putBoolean(SCALED_PROJECTILE, true);
    }

    private static void drainAir(LivingEntity target) {
        if (target.tickCount % AIR_INTERVAL_TICKS != 0) {
            return;
        }
        int air = Math.max(0, target.getAirSupply() - AIR_LOSS);
        target.setAirSupply(air);
        if (air > 0) {
            return;
        }
        ElementDamageScope.ElementArm neutral = ElementDamageScope.armNeutral();
        ElementDamageScope.Boundary boundary = ElementDamageScope.mark();
        try {
            WetnessDamageTypes.strike(target, null, WetnessDamageTypes.SUFFOCATION, SUFFOCATION_DAMAGE);
        } finally {
            ElementDamageScope.restore(boundary);
            ElementDamageScope.disarm(neutral);
        }
    }

    private static void maintainSpeed(LivingEntity target, boolean levelFour) {
        if (levelFour && boss(target)) {
            applySpeed(target, BOSS_SPEED_MODIFIER, "xueximod.wetness_l4_boss_speed", BOSS_SPEED_REDUCTION);
        } else {
            removeSpeed(target, BOSS_SPEED_MODIFIER);
        }
        if (levelFour && pinsUndead(target)) {
            applySpeed(target, UNDEAD_SPEED_MODIFIER, "xueximod.wetness_l4_undead_speed", -1.0D);
        } else {
            removeSpeed(target, UNDEAD_SPEED_MODIFIER);
        }
    }

    private static void sinkUndead(LivingEntity target) {
        Vec3 movement = target.getDeltaMovement();
        double vertical = movement.y;
        if (!target.onGround() || target.isInWater() || target.isInFluidType()) {
            vertical = Math.min(vertical, SINK_SPEED);
        }
        target.setDeltaMovement(0.0D, vertical, 0.0D);
        target.hurtMarked = true;
    }

    private static void applySpeed(LivingEntity target, UUID modifierId, String name, double amount) {
        AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        AttributeModifier existing = speed.getModifier(modifierId);
        if (existing != null && existing.getAmount() == amount) {
            return;
        }
        speed.removeModifier(modifierId);
        speed.addPermanentModifier(new AttributeModifier(
                modifierId, name, amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    private static void removeSpeed(LivingEntity target, UUID modifierId) {
        AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(modifierId);
        }
    }
}
