package com.bslx.XueXiMod.shu.technique.release.entity;

import com.bslx.XueXiMod.carrier.BatchCarrierHooks;
import com.bslx.XueXiMod.carrier.MeteorContactKind;
import com.bslx.XueXiMod.carrier.MeteorContactResult;
import com.bslx.XueXiMod.debug.DebugLog;
import com.bslx.XueXiMod.debug.performance.PerfCounter;
import com.bslx.XueXiMod.debug.performance.PerfMetric;
import com.bslx.XueXiMod.debug.performance.PerformanceRecorder;
import com.bslx.XueXiMod.shu.technique.chain.ChainScheduler;
import com.bslx.XueXiMod.shu.technique.query.LivingCandidateQueries;
import com.bslx.XueXiMod.shu.technique.release.TechniqueHits;
import com.bslx.XueXiMod.shu.technique.release.fire.ElementDamageScope;
import com.bslx.XueXiMod.shu.technique.release.cooperative.ObliqueSlashFpCue;
import com.bslx.XueXiMod.training.TrainingDamage;
import com.bslx.XueXiMod.shu.technique.release.batch.ContactSweep;
import com.bslx.XueXiMod.worldinteraction.WorldContacts;
import com.bslx.XueXiMod.worldinteraction.ContactOcclusion;
import com.bslx.XueXiMod.shu.technique.release.batch.HitVerdict;
import com.bslx.XueXiMod.shu.technique.release.chain.PiercingQuota;
import com.bslx.XueXiMod.shu.technique.release.domain.AttackEnchantmentContext;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainAuraResolver;
import com.bslx.XueXiMod.shu.technique.release.payload.FlowSuccessPayload;
import com.bslx.XueXiMod.shu.technique.release.payload.HitPayloads;
import com.bslx.XueXiMod.shu.technique.release.payload.WetPressure;
import com.bslx.XueXiMod.shu.technique.release.relations.HarmPolicy;
import com.bslx.XueXiMod.shu.technique.release.water.consume.ConsumableHit;
import com.bslx.XueXiMod.shu.technique.release.water.WaterArrowPierce;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.List;

import javax.annotation.Nullable;

/**
 * 命中体的去重和结算。调用前命中盒已经选好目标。
 * 间隔、一次性账本和共享命中钟在这里更新；无敌帧由所选的伤害入口决定，本类不直接清它。
 */
final class TechniqueHitSettle {
    /** 只排除死者、旁观者和施法者本人。共享钟、遮挡和分区不在这里判断。 */
    static boolean canHit(TechniqueHitEntity hitEntity, LivingEntity entity) {
        if (entity == null || !entity.isAlive() || entity.isSpectator()) {
            return false;
        }
        return hitEntity.casterUuid() == null || !hitEntity.casterUuid().equals(entity.getUUID());
    }

    /** 几何遮挡用的可命中范围。不含间隔、共享钟和伤害账。 */
    static boolean geometricTarget(TechniqueHitEntity hitEntity, LivingEntity entity) {
        return canHit(hitEntity, entity) && acceptsTarget(hitEntity, entity);
    }

    /**
     * 共享钟或本实体账本挡住时直接返回。持续接触按间隔记账，否则每个目标只进一次。
     * 爆裂命中只触发回调并移除；普通命中才进入伤害结算。
     */
    static void tryHit(TechniqueHitEntity hitEntity, ServerLevel level, LivingEntity target) {
        long settleStart = PerformanceRecorder.begin();
        try {
        if (HarmPolicy.denies(hitEntity.casterUuid(), target)) {
            return;
        }
        if (!acceptsTarget(hitEntity, target)) {
            return;
        }
        noteGeometry(hitEntity, target);
        if (hitEntity.hitClock != null
                && hitEntity.hitClock.occupied(target.getUUID(), level.getGameTime(), hitEntity.hitInterval)) {
            return;
        }
        if (hitEntity.hitInterval <= 0) {
            if (!hitEntity.hitOnce.add(target.getUUID())) {
                return;
            }
        } else {
            long now = level.getGameTime();
            Long last = hitEntity.lastHitTick.get(target.getUUID());
            if (last != null && now - last < hitEntity.hitInterval) {
                return;
            }
            hitEntity.lastHitTick.put(target.getUUID(), now);
        }
        WetPressure.note(hitEntity.getUUID(), hitEntity.settleTally, target);
        if (!hitEntity.persistentFlow) {
            HitPayloads.apply(hitEntity, target, hitEntity.getCaster());
        }
        if (hitEntity.burstOnImpact) {
            if (hitEntity.detonated) {
                return;
            }
            hitEntity.detonated = true;
            notifyHit(hitEntity, target);
            hitEntity.discard();
            HitPayloads.clear(hitEntity);
            return;
        }
        HitVerdict sharedVerdict = null;
        if (!Float.isNaN(hitEntity.settleDamage)) {
            sharedVerdict = settle(hitEntity, level, target);
        }
        if (hitEntity.hitClock != null && sharedVerdict != null && sharedVerdict.continues()) {
            hitEntity.hitClock.tryMark(target.getUUID(), level.getGameTime(), hitEntity.hitInterval);
        }
        notifyHit(hitEntity, target);
        Vec3 contact = entitySurface(target, hitEntity.previousPosition(), hitEntity.position());
        Vec3 normal = faceNormal(target, contact, hitEntity.forward());
        hitEntity.rememberContact(contact, normal);
        if (sharedVerdict != null && sharedVerdict.continues() && hitEntity.consumesOnEntityHit()
                && (hitEntity.settleTally == null
                || sharedVerdict != HitVerdict.PENDING)) {
            onExpire(hitEntity, level);
        }
        } finally {
            PerformanceRecorder.end(PerfMetric.HIT_SETTLE, settleStart);
        }
    }

    /**
     * 持续流走确认伤害并尊重无敌帧。共享账本只记录，不在这里打出伤害。
     * 无账本时，尊重落点走新入口，其余走默认绕过无敌帧的根结算。
     */
    static HitVerdict settle(TechniqueHitEntity hitEntity, ServerLevel level, LivingEntity target) {
        if (HarmPolicy.denies(hitEntity.casterUuid(), target)) {
            return HitVerdict.INVALID_OR_CANCELLED;
        }
        if (hitEntity.persistentFlow) {
            settleFlow(hitEntity, target);
            return null;
        }
        int burnSeconds = resolveBurnSeconds(hitEntity);
        if (burnSeconds > 0) {
            target.setSecondsOnFire(burnSeconds);
        }
        if (hitEntity.settleExtinguish) {
            target.clearFire();
        }
        if (hitEntity.settleControlTicks > 0) {
            com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.suppressLegacyControl(
                    hitEntity.casterUuid(), target);
        }
        if (hitEntity.settleKnockback > 0.0F) {
            ServerPlayer caster = hitEntity.getCaster();
            Vec3 from = caster != null ? caster.position() : hitEntity.position();
            Vec3 delta = target.position().subtract(from);
            target.knockback(hitEntity.settleKnockback, delta.x, delta.z);
        }
        if (hitEntity.settleTally != null) {
            if (hitEntity.respectLanding) {
                hitEntity.settleTally.respectLanding();
            }
            if (hitEntity.resourceCommit) {
                hitEntity.settleTally.armResource(hitEntity.rootCastId, hitEntity.resourceLoad,
                        hitEntity.bodyScaledBase, hitEntity.legacyFixedPoints);
            }
            recordFrozenShare(hitEntity, target);
            MinecraftServer server = level.getServer();
            if (server != null) {
                int feedbackTick = server.getTickCount() + hitEntity.settleCopyIndex * 2;
                if (feedbackTick < hitEntity.settleTally.flushTick()) {
                    ChainScheduler.schedule(server, feedbackTick, () -> {
                        if (!target.isAlive()) {
                            return;
                        }
                        long eventStart = PerformanceRecorder.begin();
                        try {
                            level.broadcastEntityEvent(target, (byte) 2);
                        } finally {
                            PerformanceRecorder.end(PerfMetric.EXPLICIT_SEND, eventStart);
                        }
                        if (PerformanceRecorder.isRecording()) {
                            PerformanceRecorder.add(PerfCounter.EXPLICIT_SEND_CALLS, 1L);
                        }
                        long soundStart = PerformanceRecorder.begin();
                        try {
                            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                                    SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, 0.6F,
                                    1.1F + 0.1F * hitEntity.settleCopyIndex);
                        } finally {
                            PerformanceRecorder.end(PerfMetric.EXPLICIT_SEND, soundStart);
                        }
                        if (PerformanceRecorder.isRecording()) {
                            PerformanceRecorder.add(PerfCounter.EXPLICIT_SEND_CALLS, 1L);
                        }
                        Vec3 direction = hitEntity.forward;
                        ServerPlayer caster = hitEntity.getCaster();
                        if (caster != null) {
                            Vec3 delta = target.position().subtract(caster.position());
                            if (delta.lengthSqr() > 1.0E-8) {
                                direction = delta.normalize();
                            }
                        }
                        target.knockback(0.08, direction.x, direction.z);
                        target.setDeltaMovement(target.getDeltaMovement().add(0.0, 0.02, 0.0));
                    });
                }
            }
            return HitVerdict.PENDING;
        } else {
            ServerPlayer caster = hitEntity.getCaster();
            if (caster != null && hitEntity.respectLanding) {
                TrainingDamage.Scope frozenCast = openFrozenAttribution(hitEntity, caster);
                WaterArm directWater = openWater(hitEntity, null);
                HitVerdict verdict;
                try {
                    com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.arm(caster, target);
                    verdict = ConsumableHit.classify(target, caster, hitEntity.settleDamage, hitEntity.settleTide,
                            hitEntity.settleEnchantments,
                            delivered -> TechniqueHits.classifyRespecting(
                                    target, caster, delivered, hitEntity.settleTide));
                } finally {
                    closeFrozenAttribution(frozenCast);
                    closeWater(directWater);
                }
                try {
                    ResourceSettlement.afterVerdict(hitEntity, target, caster, verdict, null);
                    WetPressure.afterDamage(hitEntity.getUUID(), target, verdict.grantsSeeds());
                    if (verdict.grantsSeeds()) {
                        ReleaseMomentumOnce.creditSolo(hitEntity, caster);
                    }
                    WaterArrowPierce.grantResolved(hitEntity, target, verdict.grantsSeeds());
                    ConsumableHit.afterQualified(caster, target, verdict.grantsSeeds(), hitEntity.settleEnchantments);
                    offerSoloVine(hitEntity, caster, target, verdict);
                    if (hitEntity.batchFollow != null && verdict != HitVerdict.PENDING) {
                        hitEntity.batchFollow.onVerdict(verdict, hitEntity.position(), hitEntity.forward, target);
                    }
                    return verdict;
                } finally {
                    com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.disarm();
                }
            } else if (caster != null) {
                TrainingDamage.Scope frozenCast = openFrozenAttribution(hitEntity, caster);
                WaterArm directWater = openWater(hitEntity, null);
                HitVerdict verdict;
                try {
                    com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.arm(caster, target);
                    verdict = ConsumableHit.classify(target, caster, hitEntity.settleDamage, hitEntity.settleTide,
                            hitEntity.settleEnchantments,
                            delivered -> TechniqueHits.classifyRoot(
                                    target, caster, delivered, hitEntity.settleTide));
                } finally {
                    closeFrozenAttribution(frozenCast);
                    closeWater(directWater);
                }
                try {
                    ResourceSettlement.afterVerdict(hitEntity, target, caster, verdict, null);
                    WetPressure.afterDamage(hitEntity.getUUID(), target, verdict.grantsSeeds());
                    if (verdict.grantsSeeds()) {
                        ReleaseMomentumOnce.creditSolo(hitEntity, caster);
                    }
                    WaterArrowPierce.grantResolved(hitEntity, target, verdict.grantsSeeds());
                    ConsumableHit.afterQualified(caster, target, verdict.grantsSeeds(), hitEntity.settleEnchantments);
                    offerSoloVine(hitEntity, caster, target, verdict);
                    return verdict;
                } finally {
                    com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.disarm();
                }
            }
        }
        return null;
    }

    /**
     * 沿上一位置到当前位置找最早接触。无效目标会记入拒绝名单后继续找。
     * 伤害尊重无敌帧；地形、爆裂或已被处理的接触可以结束实体。
     */
    static boolean sweepEarliest(TechniqueHitEntity hitEntity, ServerLevel level) {
        Vec3 fromPoint = hitEntity.previousPosition();
        if (fromPoint == null) {
            return false;
        }
        if (hitEntity.sizedSweep && hitEntity.sweepPasses > 0 && hitEntity.age() > hitEntity.sweepPasses) {
            return false;
        }
        PiercingQuota quota = hitEntity.pierceQuota;
        if (quota != null && quota.stopped()) {
            onExpire(hitEntity, level);
            return true;
        }
        ContactSweep.Contact contact = ContactSweep.earliest(
                level, fromPoint, hitEntity.position(),
                hitEntity.sizedSweep ? hitEntity.width() : 0.0D,
                hitEntity.sizedSweep ? hitEntity.height() : 0.0D,
                entity -> canHit(hitEntity, entity) && acceptsTarget(hitEntity, entity),
                hitEntity.rejectedTargets);
        if (contact.kind() == ContactSweep.Kind.TERRAIN
                && (hitEntity.burstOnImpact || hitEntity.clipsSolids())) {
            if (quota != null) {
                quota.stopAtWall();
            }
            if (contact.blockHit() != null && contact.blockHit().getDirection() != null) {
                hitEntity.rememberContact(contact.point(), outwardFace(contact.blockHit().getDirection()));
            }
            WorldContacts.releaseAlong(hitEntity, level, fromPoint, hitEntity.position(), contact.blockHit());
            expireTerrain(hitEntity, level, contact.point());
            return true;
        }
        if (contact.kind() != ContactSweep.Kind.ENTITY || contact.entity() == null) {
            return false;
        }
        LivingEntity target = contact.entity();
        ServerPlayer caster = hitEntity.getCaster();
        if (caster == null) {
            return false;
        }
        if (HarmPolicy.denies(caster, target)) {
            hitEntity.rejectedTargets.add(target.getUUID());
            return sweepEarliest(hitEntity, level);
        }
        Vec3 seenPoint = contact.point() == null ? target.getBoundingBox().getCenter() : contact.point();
        hitEntity.noteOcclusionDistance(fromPoint.distanceToSqr(seenPoint));
        if (quota != null && quota.acceptedCount() > 0 && !hitEntity.hitOnce.contains(target.getUUID())
                && quota.stopped()) {
            onExpire(hitEntity, level);
            return true;
        }
        Vec3 contactPoint = contact.point() == null ? hitEntity.position() : contact.point();
        MeteorContactResult carrierContact = BatchCarrierHooks.intercept(
                hitEntity, level, contactPoint, target, MeteorContactKind.ENTITY);
        if (carrierContact.handled()) {
            HitVerdict carrierVerdict = carrierContact.verdict();
            if (hitEntity.batchFollow != null && carrierVerdict != null
                    && carrierVerdict != HitVerdict.INVALID_OR_CANCELLED
                    && carrierVerdict != HitVerdict.PENDING
                    && carrierVerdict.continues()) {
                hitEntity.batchFollow.onVerdict(carrierVerdict, contactPoint, hitEntity.forward(), null);
            }
            if (hitEntity.burstOnImpact) {
                hitEntity.setPos(contactPoint.x, contactPoint.y, contactPoint.z);
                onExpire(hitEntity, level);
                return true;
            }
            return false;
        }
        if (hitEntity.hitClock != null
                && hitEntity.hitClock.occupied(target.getUUID(), level.getGameTime(), hitEntity.hitInterval)) {
            hitEntity.rejectedTargets.add(target.getUUID());
            return sweepEarliest(hitEntity, level);
        }
        TrainingDamage.Scope frozenCast = openFrozenAttribution(hitEntity, caster);
        WaterArm sweepWater = openWater(hitEntity, null);
        HitVerdict verdict;
        TechniqueHits.ConfirmedDamage attackWatch = new TechniqueHits.ConfirmedDamage();
        try {
            com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.arm(caster, target);
            verdict = ConsumableHit.classify(target, caster, hitEntity.settleDamage, hitEntity.settleTide,
                    hitEntity.settleEnchantments,
                    delivered -> TechniqueHits.classifyRespecting(
                            target, caster, delivered, hitEntity.settleTide, attackWatch));
        } finally {
            closeFrozenAttribution(frozenCast);
            closeWater(sweepWater);
        }
        if (verdict == HitVerdict.INVALID_OR_CANCELLED) {
            com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.disarm();
            hitEntity.rejectedTargets.add(target.getUUID());
            return sweepEarliest(hitEntity, level);
        }
        boolean legalContact = verdict == HitVerdict.DAMAGE_ACCEPTED
                || verdict == HitVerdict.ESTABLISHED_NO_DAMAGE
                || verdict == HitVerdict.PENDING;
        boolean newQuotaTarget = quota != null && legalContact && !hitEntity.hitOnce.contains(target.getUUID());
        if (newQuotaTarget && !quota.accept(target.getUUID())) {
            com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.disarm();
            onExpire(hitEntity, level);
            return true;
        }
        if (verdict == HitVerdict.PENDING) {
            com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.disarm();
            return false;
        }
        if (hitEntity.hitClock != null) {
            hitEntity.hitClock.tryMark(target.getUUID(), level.getGameTime(), hitEntity.hitInterval);
        }
        if (hitEntity.hitInterval <= 0) {
            hitEntity.hitOnce.add(target.getUUID());
        }
        ResourceSettlement.afterVerdict(hitEntity, target, caster, verdict, contactPoint);
        WetPressure.afterDamage(hitEntity.getUUID(), target, verdict.grantsSeeds());
        WaterArrowPierce.grantResolved(hitEntity, target, verdict.grantsSeeds());
        ConsumableHit.afterQualified(caster, target, verdict.grantsSeeds(), hitEntity.settleEnchantments);
        offerSoloVine(hitEntity, caster, target, verdict);
        com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.disarm();
        if (hitEntity.batchFollow != null) {
            hitEntity.batchFollow.onVerdict(verdict, contactPoint, hitEntity.forward, target);
        }
        if (hitEntity.burstOnImpact) {
            hitEntity.setPos(contactPoint.x, contactPoint.y, contactPoint.z);
            rememberEntityContact(hitEntity, target, contactPoint);
            onExpire(hitEntity, level);
            return true;
        }
        if (verdict.continues() && hitEntity.consumesOnEntityHit()) {
            hitEntity.setPos(contactPoint.x, contactPoint.y, contactPoint.z);
            onExpire(hitEntity, level);
            return true;
        }
        if (quota != null && quota.stopped()) {
            hitEntity.setPos(contactPoint.x, contactPoint.y, contactPoint.z);
            onExpire(hitEntity, level);
            return true;
        }
        if (quota != null) {
            hitEntity.rejectedTargets.add(target.getUUID());
            return sweepEarliest(hitEntity, level);
        }
        return false;
    }

    /** 分区排除优先。没有遮挡快照时其余目标都保留。 */
    private static boolean acceptsTarget(TechniqueHitEntity hitEntity, LivingEntity target) {
        if (target == null) {
            return false;
        }
        if (hitEntity.partition != null && hitEntity.partition.excludes(target.getUUID())) {
            return false;
        }
        return hitEntity.occlusion == null || hitEntity.occlusion.allows(target.getUUID());
    }

    /** 合法几何先记距离。共享钟、间隔、一次性账本和待结算都还没看。 */
    private static void noteGeometry(TechniqueHitEntity hitEntity, LivingEntity target) {
        if (hitEntity == null || target == null || target.getBoundingBox() == null) {
            return;
        }
        Vec3 from = hitEntity.previousPosition() != null ? hitEntity.previousPosition() : hitEntity.position();
        Vec3 to = hitEntity.position();
        AABB box = target.getBoundingBox();
        double distance = ContactOcclusion.segmentHitSqr(from, to, box, 0.0D, 0.0D);
        if (distance == Double.POSITIVE_INFINITY) {
            distance = ContactOcclusion.closestSqr(from, box);
        }
        hitEntity.noteOcclusionDistance(distance);
    }

    /** 有共享账本时只记录捕获的附带效果。没有账本才当场确认伤害，正伤被接受后才施加。 */
    private static void settleFlow(TechniqueHitEntity hitEntity, LivingEntity target) {
        long settleStart = PerformanceRecorder.begin();
        try {
        FlowSuccessPayload captured = strikePayload(hitEntity, target);
        if (hitEntity.settleTally != null) {
            recordFrozenShare(hitEntity, target, captured);
            return;
        }
        ServerPlayer caster = hitEntity.getCaster();
        if (!ownerReady(caster)) {
            return;
        }
        float mergedAmount = DomainAuraResolver.merge(hitEntity.settleDamage, caster,
                AttackEnchantmentContext.Kind.ROOT_TECHNIQUE);
        TrainingDamage.Scope frozenCast = openFrozenAttribution(hitEntity, caster);
        WaterArm flowWater = openWater(hitEntity, null);
        HitVerdict verdict;
        try {
            com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.arm(caster, target);
            verdict = ConsumableHit.classify(target, caster, mergedAmount, hitEntity.settleTide,
                    hitEntity.settleEnchantments,
                    delivered -> TechniqueHits.classifyConfirmed(
                            target, caster, delivered, TechniqueHits.Landing.RESPECT_INVULNERABILITY,
                            hitEntity.settleTide));
        } finally {
            closeFrozenAttribution(frozenCast);
            closeWater(flowWater);
        }
        if (verdict.grantsSeeds()) {
            captured.apply(target);
        }
        ResourceSettlement.afterVerdict(hitEntity, target, caster, verdict, null);
        WetPressure.afterDamage(hitEntity.getUUID(), target, verdict.grantsSeeds());
        WaterArrowPierce.grantResolved(hitEntity, target, verdict.grantsSeeds());
        ConsumableHit.afterQualified(caster, target, verdict.grantsSeeds(), hitEntity.settleEnchantments);
        offerSoloVine(hitEntity, caster, target, verdict);
        } finally {
            PerformanceRecorder.end(PerfMetric.HIT_SETTLE, settleStart);
            com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.disarm();
        }
    }

    /** 单份剑术没有共享账本，伤害被接受后用实体上的冻结资格提交一次。 */
    private static void offerSoloVine(TechniqueHitEntity hitEntity, ServerPlayer caster,
                                      LivingEntity target, HitVerdict verdict) {
        if (!hitEntity.vineArmed || hitEntity.vineActionId == null || hitEntity.settleTally != null || verdict == null) {
            return;
        }
        com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.offerQualifiedHit(
                caster, target, hitEntity.vineActionId,
                verdict == HitVerdict.INVALID_OR_CANCELLED,
                verdict == HitVerdict.DAMAGE_ACCEPTED,
                hitEntity.vineSpectrumEligible);
        com.bslx.XueXiMod.status.wood.spectrum.FlowerSpectrumHits.offer(
                caster, target, hitEntity.vineActionId,
                verdict == HitVerdict.INVALID_OR_CANCELLED,
                verdict == HitVerdict.DAMAGE_ACCEPTED,
                hitEntity.vineSpectrumEligible);
    }

    /** 施法者已死或已移除时，当场确认不能继续。 */
    private static boolean ownerReady(ServerPlayer caster) {
        return caster != null && caster.isAlive() && !caster.isRemoved();
    }

    /** 只捕获燃烧、减速、击退和灭火。这里不写目标状态，也不改账本。 */
    private static FlowSuccessPayload strikePayload(TechniqueHitEntity hitEntity, LivingEntity target) {
        int burnSeconds = resolveBurnSeconds(hitEntity);
        ServerPlayer caster = hitEntity.getCaster();
        Vec3 fromPoint = caster != null ? caster.position() : hitEntity.position();
        Vec3 separation = target.position().subtract(fromPoint);
        return HitPayloads.capture(hitEntity).withStrike(burnSeconds, hitEntity.settleControlTicks,
                hitEntity.settleKnockback, separation.x, separation.z, hitEntity.settleExtinguish);
    }

    /** 寿命结束先通知载体超时，再走统一移除。 */
    static void expireLifetime(TechniqueHitEntity hitEntity, ServerLevel level) {
        BatchCarrierHooks.intercept(hitEntity, level, hitEntity.position(), null, MeteorContactKind.TIMEOUT);
        onExpire(hitEntity, level);
    }

    /** 先把实体放到碰撞点。载体要求续发时才通知批次，无论如何都会移除。 */
    static void expireTerrain(TechniqueHitEntity hitEntity, ServerLevel level, Vec3 hitPoint) {
        Vec3 sweepPoint = hitPoint == null ? hitEntity.position() : hitPoint;
        hitEntity.setPos(sweepPoint.x, sweepPoint.y, sweepPoint.z);
        notifyBlock(hitEntity, level, sweepPoint);
        MeteorContactResult carrierContact = BatchCarrierHooks.intercept(
                hitEntity, level, sweepPoint, null, MeteorContactKind.TERRAIN);
        HitVerdict carrierVerdict = carrierContact.verdict();
        if (carrierContact.handled() && carrierContact.continueChildren() && hitEntity.batchFollow != null
                && carrierVerdict != null
                && carrierVerdict != HitVerdict.PENDING
                && carrierVerdict.continues()) {
            hitEntity.batchFollow.onVerdict(carrierVerdict, sweepPoint, hitEntity.forward(), null);
        }
        WorldContacts.dispatchAfterTerrain(hitEntity, level);
        onExpire(hitEntity, level);
    }


    /** 命中时恢复生成时冻结的根、本体份和实际属性。没有冻结根时不另造。 */
    private static TrainingDamage.Scope openFrozenAttribution(TechniqueHitEntity hitEntity, ServerPlayer caster) {
        UUID reportCast = reportCast(hitEntity);
        if (hitEntity == null || caster == null || reportCast == null
                || !Float.isFinite(hitEntity.trainingDirectAmount) || hitEntity.trainingDirectAmount < 0.0F) {
            return null;
        }
        UUID casterId = frozenCaster(hitEntity, caster);
        String techniqueId = frozenTechnique(hitEntity);
        TechniqueHits.bindAttribution(casterId, techniqueId,
                hitEntity.trainingElement, hitEntity.trainingDirectAmount,
                java.util.List.of(), reportCast);
        return TrainingDamage.cast(reportCast);
    }

    /** 共享账本也带上出生时的来源。未来结算没有线程作用域时不另造根。 */
    private static void recordFrozenShare(TechniqueHitEntity hitEntity, LivingEntity target) {
        recordFrozenShare(hitEntity, target, null);
    }

    private static void recordFrozenShare(TechniqueHitEntity hitEntity, LivingEntity target,
                                          com.bslx.XueXiMod.shu.technique.release.payload.FlowSuccessPayload payload) {
        ServerPlayer caster = hitEntity.getCaster();
        UUID casterId = frozenCaster(hitEntity, caster);
        String techniqueId = frozenTechnique(hitEntity);
        float baseAmount = Float.isFinite(hitEntity.trainingBaseAmount)
                ? hitEntity.trainingBaseAmount : hitEntity.trainingDirectAmount;
        Vec3 contact = ObliqueSlashFpCue.contact(hitEntity, target);
        boolean accepted;
        if (casterId == null || techniqueId.isBlank()
                || !Float.isFinite(baseAmount) || baseAmount < 0.0F) {
            accepted = hitEntity.settleTally.record(target, hitEntity.settleDamage, hitEntity.settleCopyIndex,
                    hitEntity.hitInterval, hitEntity.settleTide, payload, hitEntity.settleSeedPoints,
                    null, null, Float.NaN, contact);
        } else {
            accepted = hitEntity.settleTally.record(target, hitEntity.settleDamage, hitEntity.settleCopyIndex,
                    hitEntity.hitInterval, hitEntity.settleTide, payload, hitEntity.settleSeedPoints,
                    new TrainingDamage.DirectShare(hitEntity.trainingDirectAmount, techniqueId, hitEntity.trainingElement),
                    reportCast(hitEntity), baseAmount, contact);
        }
        if (accepted) {
            ReleaseMomentumOnce.noteShared(hitEntity);
            WaterArrowPierce.noteLedger(hitEntity.settleTally.settlementId(), hitEntity, target);
        }
    }

    /**
     * 单次命中沿用出生时冻结的训练根。
     * 有命中间隔的持续实体按宿主和轮次派生；同一轮的复制份共用这个报告身份。
     */
    private static UUID reportCast(TechniqueHitEntity hitEntity) {
        if (hitEntity == null || hitEntity.trainingCastId == null) {
            return null;
        }
        if (hitEntity.hitInterval <= 0 || !(hitEntity.level() instanceof ServerLevel level)) {
            return hitEntity.trainingCastId;
        }
        long now = level.getGameTime();
        if (hitEntity.trainingRoundOrigin == Long.MIN_VALUE) {
            hitEntity.trainingRoundOrigin = now;
        }
        long roundIndex = Math.max(0L, now - hitEntity.trainingRoundOrigin) / hitEntity.hitInterval;
        if (roundIndex <= 0L) {
            return hitEntity.trainingCastId;
        }
        return TrainingDamage.round(hitEntity.trainingCastId, hitEntity.getUUID(), roundIndex);
    }

    private static UUID frozenCaster(TechniqueHitEntity hitEntity, ServerPlayer caster) {
        if (hitEntity.trainingCasterId != null) {
            return hitEntity.trainingCasterId;
        }
        return caster == null ? hitEntity.casterUuid() : caster.getUUID();
    }

    private static String frozenTechnique(TechniqueHitEntity hitEntity) {
        if (hitEntity.trainingTechniqueId != null && !hitEntity.trainingTechniqueId.isBlank()) {
            return hitEntity.trainingTechniqueId;
        }
        String techniqueId = hitEntity.getTechniqueId();
        return techniqueId == null ? "" : techniqueId;
    }

    private static void closeFrozenAttribution(TrainingDamage.Scope scope) {
        TechniqueHits.clearAttribution();
        if (scope != null) {
            scope.close();
        }
    }

    /** 只有命中体本身或共享账本最后一份明确是水时才标记。物理、火、木和金都不进这里。 */
    @Nullable
    private static WaterArm openWater(TechniqueHitEntity hitEntity, @Nullable String ledgerElement) {
        if (!waterElement(hitEntity, ledgerElement)) {
            return null;
        }
        return new WaterArm(ElementDamageScope.armWater(), ElementDamageScope.mark());
    }

    private static void closeWater(@Nullable WaterArm waterArm) {
        if (waterArm == null) {
            return;
        }
        ElementDamageScope.restore(waterArm.boundary);
        ElementDamageScope.disarm(waterArm.arm);
    }

    private static boolean waterElement(TechniqueHitEntity hitEntity, @Nullable String ledgerElement) {
        String element = ledgerElement;
        if (element == null || element.isBlank() || "auto".equals(element)) {
            element = hitEntity == null ? "" : hitEntity.trainingElement;
        }
        if (element == null || element.isBlank() || "auto".equals(element)) {
            return registeredWater(hitEntity);
        }
        return "water".equals(element);
    }

    private static boolean registeredWater(TechniqueHitEntity hitEntity) {
        if (hitEntity == null) {
            return false;
        }
        com.bslx.XueXiMod.shu.Technique technique =
                com.bslx.XueXiMod.shu.TechniqueManager.getById(hitEntity.getTechniqueId());
        return technique != null && technique.getAttribute() == com.bslx.XueXiMod.shu.ShuAttribute.WATER;
    }

    private static final class WaterArm {
        private final ElementDamageScope.ElementArm arm;
        private final ElementDamageScope.Boundary boundary;

        private WaterArm(ElementDamageScope.ElementArm arm, ElementDamageScope.Boundary boundary) {
            this.arm = arm;
            this.boundary = boundary;
        }
    }
    /** 过期回调、移除、附带效果和湿压都在这里收束。回调异常不阻止移除。 */
    static void onExpire(TechniqueHitEntity hitEntity, ServerLevel level) {
        notifyExpire(hitEntity);
        hitEntity.discard();
        HitPayloads.clear(hitEntity);
        WetPressure.clear(hitEntity);
    }

    private static int resolveBurnSeconds(TechniqueHitEntity hitEntity) {
        if (hitEntity.settleBurnSeconds > 0) {
            return hitEntity.settleBurnSeconds;
        }
        if (hitEntity.settleEnchantments != null && hitEntity.settleEnchantments.has("fire")) {
            var fireEffect = hitEntity.settleEnchantments.effect("fire");
            if (fireEffect != null) {
                return fireEffect.durationSeconds();
            }
        }
        return 0;
    }

    private static void notifyHit(TechniqueHitEntity hitEntity, LivingEntity target) {
        if (hitEntity.listener == null) {
            return;
        }
        try {
            hitEntity.listener.onHit(target);
        } catch (Throwable throwable) {
            DebugLog.log("释放实体命中回调异常：" + throwable);
        }
    }

    private static void notifyExpire(TechniqueHitEntity hitEntity) {
        if (hitEntity.listener == null) {
            return;
        }
        try {
            hitEntity.listener.onExpire(hitEntity.position());
        } catch (Throwable throwable) {
            DebugLog.log("释放实体过期回调异常：" + throwable);
        }
    }

    private static void notifyBlock(TechniqueHitEntity hitEntity, ServerLevel level, Vec3 point) {
        if (hitEntity == null || !(hitEntity.listener instanceof TechniqueHitSpec.BlockHitListener blockListener)
                || point == null) {
            return;
        }
        Vec3 remembered = hitEntity.lastContactNormal();
        Vec3 normal = remembered != null && remembered.lengthSqr() > 1.0E-8d
                ? remembered : hitEntity.forward() == null ? new Vec3(0.0d, 1.0d, 0.0d) : hitEntity.forward().scale(-1.0d);
        try {
            blockListener.onBlock(point, normal);
        } catch (Throwable throwable) {
            DebugLog.log("释放实体方块回调异常：" + throwable);
        }
    }

    private static void rememberEntityContact(TechniqueHitEntity hitEntity, LivingEntity target, Vec3 point) {
        Vec3 normal = faceNormal(target, point, hitEntity.forward());
        hitEntity.rememberContact(point, normal);
    }

    private static Vec3 outwardFace(net.minecraft.core.Direction face) {
        if (face == null) {
            return new Vec3(0.0d, 1.0d, 0.0d);
        }
        double sign = face.getAxisDirection() == net.minecraft.core.Direction.AxisDirection.POSITIVE ? 1.0d : -1.0d;
        return switch (face.getAxis()) {
            case X -> new Vec3(sign, 0.0d, 0.0d);
            case Y -> new Vec3(0.0d, sign, 0.0d);
            case Z -> new Vec3(0.0d, 0.0d, sign);
        };
    }

    private static Vec3 entitySurface(LivingEntity target, Vec3 from, Vec3 to) {
        net.minecraft.world.phys.AABB bounds = target == null ? null : target.getBoundingBox();
        if (bounds == null) {
            return from == null ? to : from;
        }
        if (from != null && to != null) {
            java.util.Optional<Vec3> clipped = bounds.clip(from, to);
            if (clipped.isPresent()) {
                return clipped.get();
            }
            if (bounds.contains(from)) {
                return from;
            }
        }
        return bounds.getCenter();
    }

    private static Vec3 faceNormal(LivingEntity target, Vec3 point, Vec3 travel) {
        net.minecraft.world.phys.AABB bounds = target == null ? null : target.getBoundingBox();
        if (bounds != null && point != null) {
            double[] gaps = {
                    Math.abs(point.x - bounds.minX), Math.abs(bounds.maxX - point.x),
                    Math.abs(point.y - bounds.minY), Math.abs(bounds.maxY - point.y),
                    Math.abs(point.z - bounds.minZ), Math.abs(bounds.maxZ - point.z)
            };
            Vec3[] faces = {
                    new Vec3(-1.0d, 0.0d, 0.0d), new Vec3(1.0d, 0.0d, 0.0d),
                    new Vec3(0.0d, -1.0d, 0.0d), new Vec3(0.0d, 1.0d, 0.0d),
                    new Vec3(0.0d, 0.0d, -1.0d), new Vec3(0.0d, 0.0d, 1.0d)
            };
            int nearest = 0;
            for (int index = 1; index < gaps.length; index++) {
                if (gaps[index] < gaps[nearest]) {
                    nearest = index;
                }
            }
            if (gaps[nearest] <= 0.08d) {
                return faces[nearest];
            }
        }
        return travel == null || travel.lengthSqr() < 1.0E-8d
                ? new Vec3(0.0d, 1.0d, 0.0d) : travel.normalize().scale(-1.0d);
    }
}
