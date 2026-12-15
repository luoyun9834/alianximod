package com.bslx.XueXiMod.shu.technique.effects;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.TechniqueCastContext;
import com.bslx.XueXiMod.shu.technique.TechniqueEffect;
import com.bslx.XueXiMod.shu.technique.query.LivingCandidateQueries;
import com.bslx.XueXiMod.shu.technique.release.bind.PublicationAttempt;
import com.bslx.XueXiMod.shu.technique.release.firecast.DamagePermission;
import com.bslx.XueXiMod.shu.technique.release.relations.HarmPolicy;
import com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime;
import com.bslx.XueXiMod.network.RoseThornWhipVisualPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 棘鞭的单次插枝入口。落点、复制、跟随和能量缩放都不能改变 6 格上限或同次次数。
 * 公共命中接线调用 {@link VineMarkRuntime#offerWhip(ServerPlayer, LivingEntity, UUID)}。
 * 视觉另读同一次 {@link VineMarkRuntime#settleWhip}，不把布尔接受当成新增枝。
 */
public final class RoseThornWhipEffect implements TechniqueEffect {
    public static final String TECHNIQUE_ID = RoseThornBalance.WHIP_ID;
    private static final double HAND_SIDE = 0.45d;
    private static final double HAND_DROP = 0.35d;

    @Override
    public void execute(ServerPlayer player, Technique technique, ItemStack weapon, TechniqueCastContext cast) {
        PublicationAttempt attempt = PublicationAttempt.current();
        if (attempt != null && !attempt.allowsPublication()) {
            return;
        }
        if (player == null || technique == null || !TECHNIQUE_ID.equals(technique.getId())
                || !(player.level() instanceof ServerLevel level) || !player.isAlive()) {
            return;
        }
        if (!VineMarkRuntime.spectrumAllowsInsertion(player)) {
            return;
        }
        Vec3 aim = frozenAim(player, cast);
        if (aim.lengthSqr() <= 1.0E-8d) {
            return;
        }
        Vec3 unitAim = aim.normalize();
        Vec3 hand = handPoint(player, unitAim);
        double reach = Math.min(RoseThornBalance.DEFAULT_WHIP_REACH, Math.max(0.0d, RoseThornBalance.whipReach()));
        if (reach <= 0.0d) {
            return;
        }
        Vec3 limit = blockLimit(level, player, hand, unitAim, reach);
        LivingEntity target = nearestAlong(level, player, hand, limit);
        VineMarkRuntime.WhipResult result = VineMarkRuntime.WhipResult.REJECTED;
        if (target != null) {
            result = VineMarkRuntime.settleWhip(player, target,
                    attempt == null ? null : attempt.roundId());
            if (!result.accepted()) {
                return;
            }
        }
        Vec3 tip = target == null ? limit : surfacePoint(hand, limit, target);
        int kind = target == null
                ? (hand.distanceTo(limit) + 1.0E-4d >= reach
                ? RoseThornWhipVisualPacket.MISS : RoseThornWhipVisualPacket.BLOCK)
                : result.addedBranch() > 0
                ? RoseThornWhipVisualPacket.GROWTH : RoseThornWhipVisualPacket.RETRACT;
        showLash(player, hand, unitAim, limit, target, tip, kind, result.addedBranch());
        if (attempt != null && result.accepted()) {
            attempt.reportAccepted();
        }
    }

    private static Vec3 frozenAim(ServerPlayer player, TechniqueCastContext cast) {
        Vec3 look = cast == null ? null : cast.getLook();
        if (look == null || look.lengthSqr() <= 1.0E-8d) {
            look = player.getLookAngle();
        }
        return new Vec3(look.x, look.y, look.z);
    }

    private static Vec3 handPoint(ServerPlayer player, Vec3 unitAim) {
        Vec3 side = new Vec3(-unitAim.z, 0.0d, unitAim.x);
        if (side.lengthSqr() <= 1.0E-8d) {
            side = new Vec3(1.0d, 0.0d, 0.0d);
        } else {
            side = side.normalize();
        }
        return player.getEyePosition().add(side.scale(HAND_SIDE)).add(0.0d, -HAND_DROP, 0.0d);
    }

    private static Vec3 blockLimit(ServerLevel level, ServerPlayer player, Vec3 hand, Vec3 unitAim, double reach) {
        Vec3 end = hand.add(unitAim.scale(reach));
        BlockHitResult hit = level.clip(new ClipContext(
                hand, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
    }

    private static LivingEntity nearestAlong(ServerLevel level, ServerPlayer player, Vec3 hand, Vec3 limit) {
        AABB bounds = new AABB(hand, limit).inflate(0.6d);
        List<LivingEntity> candidates = LivingCandidateQueries.entityQuery(level, bounds,
                candidate -> legalTarget(player, candidate));
        LivingEntity nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            if (!legalTarget(player, candidate)) {
                continue;
            }
            if (!VineMarkRuntime.whipAdmits(player, candidate)) {
                continue;
            }
            Optional<Vec3> entry = candidate.getBoundingBox().clip(hand, limit);
            if (entry.isEmpty()) {
                continue;
            }
            double distance = hand.distanceToSqr(entry.get());
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private static boolean legalTarget(ServerPlayer player, LivingEntity target) {
        return DamagePermission.allows(player, target) && !HarmPolicy.denies(player, target);
    }

    /** 只给绘制用。表面截点夹在方块截点和本次实际射程内，不回写命中。 */
    private static Vec3 surfacePoint(Vec3 hand, Vec3 limit, LivingEntity target) {
        if (target == null) {
            return limit;
        }
        Optional<Vec3> entry = target.getBoundingBox().clip(hand, limit);
        Vec3 point = entry.orElseGet(() -> target.getBoundingBox().clip(limit, hand).orElse(limit));
        double span = limit.subtract(hand).length();
        double along = point.subtract(hand).dot(limit.subtract(hand));
        if (span <= 1.0E-8d || along <= 0.0d) {
            return hand;
        }
        if (along >= span * span) {
            return limit;
        }
        return point;
    }

    private static void showLash(ServerPlayer player, Vec3 hand, Vec3 unitAim, Vec3 limit, LivingEntity target,
                                 Vec3 tip, int outcome, int addedBranch) {
        RoseThornWhipVisualPacket.send(player, UUID.randomUUID(), hand.x, hand.y, hand.z,
                (float) unitAim.x, (float) unitAim.y, (float) unitAim.z,
                limit.x, limit.y, limit.z,
                target == null ? -1 : target.getId(), target == null ? null : target.getUUID(),
                tip.x, tip.y, tip.z, outcome, Math.max(0, addedBranch));
    }
}
