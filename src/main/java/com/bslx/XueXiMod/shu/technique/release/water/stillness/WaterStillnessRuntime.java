package com.bslx.XueXiMod.shu.technique.release.water.stillness;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.mixin.StillnessJumpAccess;
import com.bslx.XueXiMod.shu.technique.release.deflection.IncomingStrikeOffer;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 域内停止主动位移满指定刻数后进入静守。
 * 水平锚点只在进入、出域、主动越界和跳跃时重置；受击硬直里的推移跟着人走，不退出。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class WaterStillnessRuntime {
    private static final Map<UUID, Stand> STANDS = new HashMap<>();

    private WaterStillnessRuntime() {
    }

    public static void tick(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            refresh(player);
        }
        Iterator<Map.Entry<UUID, Stand>> entries = STANDS.entrySet().iterator();
        while (entries.hasNext()) {
            UUID playerId = entries.next().getKey();
            if (server.getPlayerList().getPlayer(playerId) == null) {
                entries.remove();
            }
        }
    }

    public static void reset(ServerPlayer player) {
        if (player != null) {
            STANDS.remove(player.getUUID());
        }
    }

    /** 实际冲刺或跳跃已经发生。只打断已有静守，并挡住同一刻重新累计。 */
    public static void interruptActiveMovement(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        Stand stand = STANDS.get(player.getUUID());
        if (stand == null) {
            return;
        }
        stand.still = false;
        stand.stillTicks = 0;
        stand.interruptedTick = level.getGameTime();
        stand.capture(player);
    }

    public static boolean standing(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        Stand stand = STANDS.get(player.getUUID());
        return stand != null && stand.still;
    }

    /** 认领前只读当前水平锚点。域拍还没刷新时，越界也不再算静守。 */
    public static boolean movedPastRecordedAnchor(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        return movedPastAnchor(player, STANDS.get(player.getUUID()));
    }

    /** 普通步行玩家的跳跃输入已经真正生效。受击硬直里的上抛不在这里打断。 */
    @SubscribeEvent
    public static void onLivingJump(LivingEvent.LivingJumpEvent event) {
        if (event == null || !(event.getEntity() instanceof ServerPlayer player)
                || player.level().isClientSide() || player.hurtTime > 0) {
            return;
        }
        interruptActiveMovement(player);
    }

    /** 只确认仍在静守。不扣水势、不减速、不播放反馈。 */
    public static boolean available(IncomingStrikeOffer offer) {
        if (!WaterStillnessAdmission.admits(offer) || !(offer.defender() instanceof ServerPlayer player)) {
            return false;
        }
        if (!standing(player)) {
            return false;
        }
        float rawDamage = offer.rawDamage();
        return Float.isFinite(rawDamage) && rawDamage > 0.0F;
    }

    public static void lag(LivingEntity attacker) {
        if (attacker == null || !attacker.isAlive() || boss(attacker)) {
            return;
        }
        int duration = WaterStillnessBalance.lagTicks();
        int amplifier = WaterStillnessBalance.lagAmplifier();
        MobEffectInstance current = attacker.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if (current != null && current.getAmplifier() > amplifier) {
            return;
        }
        if (current != null && current.getAmplifier() == amplifier && current.getDuration() >= duration) {
            return;
        }
        attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, amplifier));
    }

    public static void feedback(ServerPlayer player, IncomingStrikeOffer offer) {
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 facing = incomingDirection(player, offer);
        double splashX = player.getX() + facing.x * 0.8D;
        double splashY = player.getY() + player.getBbHeight() * 0.55D;
        double splashZ = player.getZ() + facing.z * 0.8D;
        level.sendParticles(ParticleTypes.SPLASH, splashX, splashY, splashZ, 12, 0.25D, 0.15D, 0.25D, 0.02D);
        level.sendParticles(ParticleTypes.BUBBLE, splashX, splashY, splashZ, 6, 0.15D, 0.1D, 0.15D, 0.01D);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.PLAYERS, 0.45F, 0.8F);
    }

    private static void refresh(ServerPlayer player) {
        Stand stand = STANDS.computeIfAbsent(player.getUUID(), ignored -> new Stand(player));
        DomainInstance domain = WaterStillnessDomains.ownedBy(player);
        if (domain == null || !player.isAlive() || !WaterStillnessDomains.covers(domain, player)) {
            stand.still = false;
            stand.stillTicks = 0;
            stand.capture(player);
            return;
        }
        if (interruptedThisTick(player, stand) || voluntary(player, stand, movedPastAnchor(player, stand))) {
            stand.still = false;
            stand.stillTicks = 0;
            stand.capture(player);
            return;
        }
        stand.captureGround(player);
        if (player.hurtTime > 0) {
            stand.anchorX = player.getX();
            stand.anchorZ = player.getZ();
        }
        if (!stand.still && settled(player) && !interruptedThisTick(player, stand)) {
            stand.stillTicks++;
            if (stand.stillTicks >= WaterStillnessBalance.stillnessTicks()) {
                stand.still = true;
            }
        } else if (!stand.still) {
            stand.stillTicks = 0;
        }
    }

    /** 脚着地，或在水里且没有明显上冲，才累计静守。 */
    private static boolean settled(ServerPlayer player) {
        if (player.onGround()) {
            return true;
        }
        if (!player.isInWater() && !player.isInLava()) {
            return false;
        }
        return player.getDeltaMovement().y <= WaterStillnessBalance.jumpImpulse();
    }

    private static boolean beyondSlack(ServerPlayer player, Stand stand) {
        double slack = WaterStillnessBalance.positionSlack();
        double movedX = player.getX() - stand.anchorX;
        double movedZ = player.getZ() - stand.anchorZ;
        return movedX * movedX + movedZ * movedZ > slack * slack;
    }

    private static boolean movedPastAnchor(ServerPlayer player, Stand stand) {
        return stand != null && beyondSlack(player, stand);
    }

    private static boolean interruptedThisTick(ServerPlayer player, Stand stand) {
        return stand != null && player.level() instanceof ServerLevel level
                && stand.interruptedTick == level.getGameTime();
    }

    private static boolean voluntary(ServerPlayer player, Stand stand, boolean beyondSlack) {
        if (player.getAbilities().flying || player.isFallFlying()) {
            return true;
        }
        if (player instanceof StillnessJumpAccess jumpAccess && jumpAccess.xuexiStillnessJumping()) {
            return true;
        }
        Vec3 motion = player.getDeltaMovement();
        boolean knocked = player.hurtTime > 0;
        if (!knocked && stand.onGroundBefore && !player.onGround() && motion.y >= WaterStillnessBalance.jumpImpulse()) {
            return true;
        }
        if (!knocked && motion.y >= WaterStillnessBalance.activeSpeed()) {
            return true;
        }
        return !knocked && beyondSlack;
    }

    private static boolean boss(LivingEntity attacker) {
        return attacker instanceof EnderDragon
                || attacker instanceof WitherBoss
                || attacker.getType() == EntityType.WARDEN;
    }

    private static Vec3 incomingDirection(ServerPlayer player, IncomingStrikeOffer offer) {
        Entity direct = offer == null || offer.source() == null ? null : offer.source().getDirectEntity();
        Vec3 origin = direct == null ? null : direct.position();
        if (origin == null && offer != null && offer.attacker() != null) {
            origin = offer.attacker().position();
        }
        Vec3 delta = origin == null ? player.getLookAngle() : origin.subtract(player.position());
        Vec3 flat = new Vec3(delta.x, 0.0D, delta.z);
        if (flat.lengthSqr() < 1.0E-6D) {
            flat = new Vec3(player.getLookAngle().x, 0.0D, player.getLookAngle().z);
        }
        if (flat.lengthSqr() < 1.0E-6D) {
            return new Vec3(0.0D, 0.0D, 1.0D);
        }
        return flat.normalize();
    }

    private static final class Stand {
        private double anchorX;
        private double anchorZ;
        private boolean onGroundBefore;
        private int stillTicks;
        private boolean still;
        private long interruptedTick = Long.MIN_VALUE;

        private Stand(ServerPlayer player) {
            capture(player);
        }

        private void capture(ServerPlayer player) {
            anchorX = player.getX();
            anchorZ = player.getZ();
            captureGround(player);
        }

        private void captureGround(ServerPlayer player) {
            onGroundBefore = player.onGround();
        }
    }
}
