package com.bslx.XueXiMod.shu.technique.release.water.gentle;

import com.bslx.XueXiMod.shu.technique.query.LivingCandidateQueries;
import com.bslx.XueXiMod.shu.technique.release.TechniqueHits;
import com.bslx.XueXiMod.shu.technique.release.deflection.GuardSkipMark;
import com.bslx.XueXiMod.shu.technique.release.deflection.IncomingStrikeOffer;
import com.bslx.XueXiMod.shu.technique.release.event.ResponseWindowService;
import com.bslx.XueXiMod.shu.technique.release.fire.ElementDamageScope;
import com.bslx.XueXiMod.shu.technique.release.firecast.DamagePermission;
import com.bslx.XueXiMod.shu.technique.release.momentum.MomentumCreditGate;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import com.bslx.XueXiMod.shu.technique.release.relations.HarmPolicy;
import com.bslx.XueXiMod.shu.technique.release.statusquery.RelationPolicy;
import com.bslx.XueXiMod.status.WetnessState;
import com.bslx.XueXiMod.training.TrainingDamage;
import com.bslx.XueXiMod.training.TrainingDummyEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * 若水窗口。首个合格攻击立即收窗；到期只在没有弹反时散水。
 * 成功和到期是两个互斥的动作触发点。
 */
public final class WaterGentleWindow {
    private static final ThreadLocal<Boolean> RESOLVING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private WaterGentleWindow() {
    }

    public static void open(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level) || !player.isAlive()) {
            return;
        }
        long startTick = level.getGameTime();
        ResponseWindowService.open(player.getUUID(), WaterGentleRelease.TECHNIQUE_ID, startTick,
                WaterGentleBalance.windowTicks(), () -> ready(player, level),
                elapsed -> finish(player, elapsed), null);
        WaterGentleActions.playOpen(player);
    }

    public static boolean claim(IncomingStrikeOffer offer) {
        if (RESOLVING.get() || !WaterGentleAdmission.admits(offer)) {
            return false;
        }
        if (!(offer.defender() instanceof ServerPlayer player)
                || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        if (!windowReady(player, level)) {
            return false;
        }
        float incoming = offer.rawDamage();
        if (!Float.isFinite(incoming) || incoming <= 0.0F) {
            return false;
        }
        float kept = WaterGentleMath.keptDamage(incoming);
        if (!Float.isFinite(kept) || kept < 0.0F) {
            return false;
        }
        ResponseWindowService.close(player.getUUID());
        counter(player, offer, incoming);
        WaterMomentum.credit(player, WaterGentleBalance.parryMomentum());
        WaterGentleActions.playParry(player);
        if (offer.settleNow()) {
            settleResidual(player, offer, kept);
            return true;
        }
        GuardSkipMark.stage(player, offer.source(), kept);
        return true;
    }

    /** 只确认窗口还在且这一击合格。不收窗、不反击、不回势。 */
    public static boolean available(IncomingStrikeOffer offer) {
        if (RESOLVING.get() || !WaterGentleAdmission.admits(offer)) {
            return false;
        }
        if (!(offer.defender() instanceof ServerPlayer player)
                || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        if (!windowReady(player, level)) {
            return false;
        }
        float incoming = offer.rawDamage();
        if (!Float.isFinite(incoming) || incoming <= 0.0F) {
            return false;
        }
        float kept = WaterGentleMath.keptDamage(incoming);
        return Float.isFinite(kept) && kept >= 0.0F;
    }

    private static void finish(ServerPlayer player, boolean elapsed) {
        if (!elapsed || player == null || !player.isAlive() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        WaterMomentum.credit(player, WaterGentleBalance.expireMomentum());
        wetAround(level, player);
        WaterGentleActions.playDisperse(player);
    }

    private static void counter(ServerPlayer player, IncomingStrikeOffer offer, float incoming) {
        float delivered = WaterGentleMath.counterDamage(incoming);
        if (delivered <= 0.0F) {
            return;
        }
        RESOLVING.set(Boolean.TRUE);
        try {
            sweep(player, offer, delivered);
        } finally {
            RESOLVING.set(Boolean.FALSE);
        }
    }

    private static void sweep(ServerPlayer player, IncomingStrikeOffer offer, float damage) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 facing = incomingDirection(player, offer);
        double range = WaterGentleBalance.arcRange();
        double halfWidth = WaterGentleBalance.arcWidth() * 0.5D;
        AABB box = player.getBoundingBox().expandTowards(facing.scale(range)).inflate(halfWidth, 1.0D, halfWidth);
        List<LivingEntity> candidates = LivingCandidateQueries.targetQuery(level, box,
                candidate -> candidate != player && accepts(player, candidate));
        int wetness = WaterGentleBalance.arcWetness();
        for (LivingEntity candidate : candidates) {
            if (!insideArc(player, facing, candidate, range, halfWidth)) {
                continue;
            }
            if (strike(player, candidate, damage)) {
                WetnessState.grant(candidate, wetness);
            }
        }
    }

    /** 自承伤标记只包住这一次结算，结束时撤掉，不碰到外层另一击。 */
    private static void settleResidual(ServerPlayer player, IncomingStrikeOffer offer, float kept) {
        if (kept <= 0.0F) {
            return;
        }
        GuardSkipMark.Hold hold = GuardSkipMark.open(player, offer.source(), kept);
        try {
            player.hurt(offer.source(), kept);
        } finally {
            GuardSkipMark.release(hold);
        }
    }

    private static boolean strike(ServerPlayer player, LivingEntity target, float damage) {
        if (!accepts(player, target)) {
            return false;
        }
        UUID castId = TrainingDamage.castId();
        MomentumCreditGate.Token gate = MomentumCreditGate.suppress(target);
        ElementDamageScope.ElementArm water = ElementDamageScope.armWater();
        ElementDamageScope.Boundary boundary = ElementDamageScope.mark();
        try {
            TechniqueHits.bindAttribution(player.getUUID(), WaterGentleRelease.TECHNIQUE_ID, "water", damage, castId);
            try (TrainingDamage.Scope castScope = TrainingDamage.cast(castId)) {
                return TechniqueHits.hurtRoot(target, player, damage);
            }
        } finally {
            TechniqueHits.clearAttribution();
            ElementDamageScope.restore(boundary);
            ElementDamageScope.disarm(water);
            gate.close();
        }
    }

    private static void wetAround(ServerLevel level, ServerPlayer player) {
        double radius = WaterGentleBalance.rippleRadius();
        int wetness = WaterGentleBalance.rippleWetness();
        AABB box = player.getBoundingBox().inflate(radius);
        List<LivingEntity> nearby = LivingCandidateQueries.targetQuery(level, box,
                candidate -> accepts(player, candidate) && candidate.distanceToSqr(player) <= radius * radius);
        for (LivingEntity candidate : nearby) {
            WetnessState.grant(candidate, wetness);
        }
    }

    private static boolean accepts(ServerPlayer player, LivingEntity target) {
        if (!DamagePermission.allows(player, target) || HarmPolicy.denies(player, target)) {
            return false;
        }
        return RelationPolicy.hostileCapture().accepts(player, target) || target instanceof TrainingDummyEntity;
    }

    private static boolean insideArc(ServerPlayer player, Vec3 facing, LivingEntity target,
                                     double range, double halfWidth) {
        Vec3 delta = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        double along = delta.dot(facing);
        if (along < 0.0D || along > range) {
            return false;
        }
        Vec3 lateral = delta.subtract(facing.scale(along));
        return lateral.horizontalDistance() <= halfWidth + target.getBbWidth() * 0.5D;
    }

    private static Vec3 incomingDirection(ServerPlayer player, IncomingStrikeOffer offer) {
        Entity direct = offer.source().getDirectEntity();
        Vec3 origin = direct == null ? null : direct.position();
        if (origin == null && offer.attacker() != null) {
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

    private static boolean ready(ServerPlayer player, ServerLevel level) {
        return player.isAlive() && !player.isRemoved() && player.level() == level;
    }

    private static boolean windowReady(ServerPlayer player, ServerLevel level) {
        return ResponseWindowService.open(player.getUUID(), WaterGentleRelease.TECHNIQUE_ID, level.getGameTime());
    }
}
