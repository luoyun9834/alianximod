package com.bslx.XueXiMod.shu.technique.effects;

import com.bslx.XueXiMod.network.RoseThornDrawVisualPacket;
import com.bslx.XueXiMod.player.MagicPool;
import com.bslx.XueXiMod.player.ManaPaymentReceipt;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.balance.BalanceDisplay;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.technique.TechniqueCastContext;
import com.bslx.XueXiMod.shu.technique.TechniqueEffect;
import com.bslx.XueXiMod.shu.technique.query.LivingCandidateQueries;
import com.bslx.XueXiMod.shu.technique.release.bind.PublicationAttempt;
import com.bslx.XueXiMod.shu.technique.release.firecast.DamagePermission;
import com.bslx.XueXiMod.shu.technique.release.relations.HarmPolicy;
import com.bslx.XueXiMod.status.wood.resource.FlowerKind;
import com.bslx.XueXiMod.status.wood.resource.FragmentTake;
import com.bslx.XueXiMod.status.wood.resource.GroundConsumeReceipt;
import com.bslx.XueXiMod.status.wood.resource.GroundFragmentView;
import com.bslx.XueXiMod.status.wood.resource.GroundQueryResult;
import com.bslx.XueXiMod.status.wood.resource.WoodResourceService;
import com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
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
 * 曳棘的可失败连段。落英、法力和冷却只有这一段真实成功后才留下。
 * 条件释放调用 {@link #commit(ServerPlayer, UUID)}；动作接线没有独立操作号时不提交。
 */
public final class RoseThornDrawEffect implements TechniqueEffect {
    public static final String TECHNIQUE_ID = RoseThornBalance.DRAW_ID;
    private static final double STEP = 0.1d;
    private static final double EPSILON = 1.0E-4d;
    private static GroundFragmentView lastConsumed;
    private static int lastConsumedUnits;
    private static ManaPaymentReceipt lastCharged;
    private static int lastChargedAmount;

    @Override
    public void execute(ServerPlayer player, Technique technique, ItemStack weapon, TechniqueCastContext cast) {
        PublicationAttempt attempt = PublicationAttempt.current();
        if (attempt != null && !attempt.allowsPublication()) {
            return;
        }
        if (player == null || technique == null || !TECHNIQUE_ID.equals(technique.getId())) {
            return;
        }
        UUID operation = attempt == null ? null : attempt.roundId();
        if (!commit(player, operation)) {
            return;
        }
        if (attempt != null) {
            attempt.reportAccepted();
        }
    }

    /** 这一段真实成功时返回 true。失败时不消费落英，也不留下法力或冷却。 */
    public static boolean commit(ServerPlayer player) {
        return commit(player, null);
    }

    public static boolean commit(ServerPlayer player, UUID operationId) {
        clearPending();
        if (player == null || !player.isAlive() || player.level().isClientSide()
                || !(player.level() instanceof ServerLevel level) || operationId == null) {
            return false;
        }
        if (VineMarkRuntime.drawOperationCommitted(player.getUUID(), operationId)) {
            return true;
        }
        if (!VineMarkRuntime.spectrumAllowsInsertion(player)) {
            return false;
        }
        LivingEntity target = aimed(player, level);
        if (target == null || !canDraw(player, target)) {
            return false;
        }
        GroundFragmentView fragment = nearestFallen(player, level, target);
        if (fragment == null) {
            return false;
        }
        Vec3 anchor = new Vec3(fragment.coordX(), target.getY(), fragment.coordZ());
        Vec3 flat = new Vec3(anchor.x - target.getX(), 0.0d, anchor.z - target.getZ());
        double radius = Math.max(0.0d, RoseThornBalance.drawCircleRadius());
        double available = flat.length();
        if (!Double.isFinite(available)) {
            return false;
        }
        boolean inside = available <= radius + EPSILON;
        Vec3 direction = available <= EPSILON ? Vec3.ZERO : flat.scale(1.0d / available);
        double requested = Math.max(0.0d, RoseThornBalance.drawPullDistance());
        double planned = inside ? 0.0d : Math.min(requested, Math.max(0.0d, available - radius));
        Vec3 before = target.position();
        Vec3 velocity = target.getDeltaMovement();
        if (!stillCurrent(player, level, target, fragment)) {
            return false;
        }
        boolean continuation = VineMarkRuntime.continuesDraw(player, target, operationId, anchorIdentity(fragment));
        Vec3 after = inside || continuation || planned <= EPSILON
                ? before : collideHorizontal(level, target, direction, planned);
        double moved = horizontalDistance(before, after);
        boolean insideAfter = horizontalDistance(new Vec3(anchor.x, after.y, anchor.z), after) <= radius + EPSILON;
        if (!continuation && !inside && moved <= EPSILON) {
            restoreMotion(target, before, velocity);
            return false;
        }
        if (!stillCurrent(player, level, target, fragment)) {
            restoreMotion(target, before, velocity);
            return false;
        }
        int consumeUnits = 1;
        if (fragment.length() < consumeUnits) {
            restoreMotion(target, before, velocity);
            return false;
        }
        FragmentTake take = new FragmentTake(fragment.fragmentId(), fragment.revision(), consumeUnits);
        Optional<GroundConsumeReceipt> consumed = WoodResourceService.consumePrepared(player, List.of(take), preview ->
                player.getUUID().equals(preview.ownerId()) && preview.pieces().size() == 1
                        && preview.pieces().get(0).flower() == FlowerKind.ROSE);
        if (consumed.isEmpty()) {
            restoreMotion(target, before, velocity);
            return false;
        }
        lastConsumed = fragment;
        lastConsumedUnits = consumeUnits;
        int stage = VineMarkRuntime.commitDraw(player, target, operationId, anchorIdentity(fragment),
                inside, insideAfter);
        if (stage <= 0) {
            restoreLast(player);
            restoreMotion(target, before, velocity);
            return false;
        }
        if (stage == 1 && !inside && moved <= EPSILON) {
            restoreLast(player);
            restoreMotion(target, before, velocity);
            return false;
        }
        int mana = BalanceDisplay.mana(TECHNIQUE_ID, BalanceKeys.MANA_COST, 2);
        if (!MagicPool.canAfford(player, mana)) {
            restoreLast(player);
            restoreMotion(target, before, velocity);
            return false;
        }
        ManaPaymentReceipt charged = ManaPaymentReceipt.charge(player, mana, false);
        if (charged == null || (mana > 0 && !charged.retainDrawShare(mana))) {
            if (charged != null) {
                charged.refund(player);
            }
            restoreLast(player);
            restoreMotion(target, before, velocity);
            return false;
        }
        lastCharged = charged;
        lastChargedAmount = mana;
        if (!VineMarkRuntime.retainDraw(player, target, operationId)) {
            restoreLast(player);
            restoreMotion(target, before, velocity);
            return false;
        }
        if (inside) {
            target.setDeltaMovement(0.0d, velocity.y, 0.0d);
            target.hurtMarked = true;
        } else {
            target.setDeltaMovement(target.getDeltaMovement().multiply(0.0d, 1.0d, 0.0d));
            if (VineMarkRuntime.hasOwnBranch(player, target)) {
                VineMarkRuntime.recordExternalMove(target, before, after);
            }
        }
        int slot = consumedSlot(fragment);
        int outcome = inside ? RoseThornDrawVisualPacket.INSIDE
                : insideAfter ? RoseThornDrawVisualPacket.ENTERED
                : moved + EPSILON < planned ? RoseThornDrawVisualPacket.WALL
                : RoseThornDrawVisualPacket.OUTSIDE;
        RoseThornDrawVisualPacket.send(target, new RoseThornDrawVisualPacket(
                RoseThornDrawVisualPacket.COMMIT, stage, outcome, operationId, player.getUUID(), target.getUUID(),
                target.getId(), fragment.fragmentId(), slot, 0, VineMarkRuntime.drawBindAge(target),
                fragment.coordX(), fragment.coordY(), fragment.coordZ(), before.x, before.y, before.z,
                after.x, after.y, after.z, VineMarkRuntime.drawCrossed(target)));
        WoodResourceService.viewFragment(player.getServer(), fragment.fragmentId());
        return true;
    }

    /** 调用方整段失败时，退回刚刚消费的一截落英和这一段法力。 */
    public static void restoreLast(ServerPlayer player) {
        GroundFragmentView consumed = lastConsumed;
        int units = lastConsumedUnits;
        ManaPaymentReceipt charged = lastCharged;
        int amount = lastChargedAmount;
        clearPending();
        VineMarkRuntime.rollbackPendingDraw(player);
        if (player == null) {
            return;
        }
        if (consumed != null && units > 0) {
            WoodResourceService.restoreUnits(player, consumed.fragmentId(), units);
        }
        if (charged != null && amount > 0) {
            charged.releaseDrawShare(player, amount);
        }
    }

    private static void clearPending() {
        lastConsumed = null;
        lastConsumedUnits = 0;
        lastCharged = null;
        lastChargedAmount = 0;
    }

    private static boolean stillCurrent(ServerPlayer player, ServerLevel level, LivingEntity target,
                                        GroundFragmentView selected) {
        if (!target.isAlive() || target.isRemoved() || !canDraw(player, target)
                || !VineMarkRuntime.spectrumAllowsInsertion(player)) {
            return false;
        }
        GroundFragmentView current = nearestFallen(player, level, target);
        return current != null && current.fragmentId().equals(selected.fragmentId())
                && current.revision() == selected.revision() && current.length() > 0
                && current.dimensionId().equals(selected.dimensionId());
    }

    private static LivingEntity aimed(ServerPlayer player, ServerLevel level) {
        double range = Math.max(0.0d, RoseThornBalance.drawTargetRange());
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        BlockHitResult blockHit = level.clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 limit = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getLocation();
        AABB bounds = new AABB(eye, limit).inflate(1.0d);
        List<LivingEntity> candidates = LivingCandidateQueries.entityQuery(level, bounds,
                candidate -> legalVisible(player, candidate));
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            Optional<Vec3> clip = candidate.getBoundingBox().inflate(0.3d).clip(eye, limit);
            if (clip.isEmpty()) {
                continue;
            }
            double distance = eye.distanceToSqr(clip.get());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    private static boolean legalVisible(ServerPlayer player, LivingEntity target) {
        return canDraw(player, target) && player.hasLineOfSight(target);
    }

    private static boolean canDraw(ServerPlayer player, LivingEntity target) {
        return DamagePermission.allows(player, target) && !HarmPolicy.denies(player, target)
                && !VineMarkRuntime.controlImmune(target) && !controlExcluded(target) && !target.isPassenger();
    }

    private static boolean controlExcluded(LivingEntity target) {
        return target instanceof EnderDragon || target instanceof WitherBoss || target.getType() == EntityType.WARDEN;
    }

    private static GroundFragmentView nearestFallen(ServerPlayer player, ServerLevel level, LivingEntity target) {
        double radius = Math.max(0.0d, RoseThornBalance.drawFallenRadius());
        GroundQueryResult result = WoodResourceService.query(
                level, player.getUUID(), target.getBoundingBox().inflate(radius), Integer.MAX_VALUE);
        if (!result.accepted()) {
            return null;
        }
        ResourceLocation dimension = level.dimension().location();
        GroundFragmentView nearest = null;
        double bestDistance = radius * radius;
        for (GroundFragmentView view : result.fragments()) {
            if (view.flower() != FlowerKind.ROSE || view.length() <= 0
                    || !dimension.toString().equals(view.dimensionId())) {
                continue;
            }
            double deltaX = view.coordX() - target.getX();
            double deltaY = view.coordY() - target.getY();
            double deltaZ = view.coordZ() - target.getZ();
            double distance = deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ;
            if (distance <= bestDistance) {
                bestDistance = distance;
                nearest = view;
            }
        }
        return nearest;
    }

    private static Vec3 collideHorizontal(ServerLevel level, LivingEntity target, Vec3 direction, double distance) {
        double traveled = 0.0d;
        while (traveled + EPSILON < distance) {
            double stride = Math.min(STEP, distance - traveled);
            Vec3 current = target.position();
            target.move(MoverType.SELF, direction.scale(stride));
            Vec3 arrived = target.position();
            if (horizontalDistance(current, arrived) <= stride * 0.5d) {
                target.teleportTo(current.x, current.y, current.z);
                break;
            }
            if (!level.noCollision(target, target.getBoundingBox())) {
                target.teleportTo(current.x, current.y, current.z);
                break;
            }
            traveled += stride;
        }
        target.resetFallDistance();
        target.hurtMarked = true;
        return target.position();
    }

    private static void restoreMotion(LivingEntity target, Vec3 position, Vec3 velocity) {
        target.teleportTo(position.x, position.y, position.z);
        target.setDeltaMovement(velocity);
    }

    private static double horizontalDistance(Vec3 origin, Vec3 destination) {
        double deltaX = destination.x - origin.x;
        double deltaZ = destination.z - origin.z;
        return Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);
    }

    private static UUID anchorIdentity(GroundFragmentView fragment) {
        long packed = ((long) Math.floor(fragment.coordX()) << 42)
                ^ ((long) Math.floor(fragment.coordY()) << 21)
                ^ (long) Math.floor(fragment.coordZ());
        return new UUID(fragment.fragmentId().getMostSignificantBits() ^ packed,
                fragment.fragmentId().getLeastSignificantBits());
    }

    private static int consumedSlot(GroundFragmentView before) {
        int consumedLow = before.highExclusive() - 1;
        int rootLow = before.lowInclusive() - Math.floorMod(before.lowInclusive(), 3);
        int slot = consumedLow - rootLow;
        return slot >= 0 && slot < 3 ? slot : -1;
    }
}
