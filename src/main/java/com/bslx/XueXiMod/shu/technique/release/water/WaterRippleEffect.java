package com.bslx.XueXiMod.shu.technique.release.water;

import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.TechniqueEffectRegistry;
import com.bslx.XueXiMod.shu.technique.effects.WaterFormEffect;
import com.bslx.XueXiMod.shu.technique.query.LivingCandidateQueries;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.TechniqueHits;
import com.bslx.XueXiMod.shu.technique.release.WaterReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalEffect;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalResult;
import com.bslx.XueXiMod.shu.technique.release.fire.ElementDamageScope;
import com.bslx.XueXiMod.shu.technique.release.firecast.DamagePermission;
import com.bslx.XueXiMod.shu.technique.release.momentum.MomentumCreditGate;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneCastGeometry;
import com.bslx.XueXiMod.shu.technique.release.statusquery.RelationPolicy;
import com.bslx.XueXiMod.status.WetnessReactionService;
import com.bslx.XueXiMod.status.WetnessState;
import com.bslx.XueXiMod.training.TrainingDamage;
import com.bslx.XueXiMod.training.TrainingDummyEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * 涟漪。先确认合格来源和水势，成功后才扣水势；扩散伤害是水伤且不回水势。
 */
public final class WaterRippleEffect implements ConditionalEffect {
    public static final String TECHNIQUE_ID = "water_ripple";
    public static final int COOLDOWN_TICKS = 40;
    public static final int MANA_COST = 8;
    public static final float MOMENTUM_COST = 15.0F;
    public static final int SOURCE_MINIMUM = 51;
    public static final double SPREAD_RADIUS = 6.0D;
    public static final int SPREAD_LIMIT = 3;
    public static final float RESONANCE_DAMAGE = 2.0F;
    public static final int INHERITED_MINIMUM = 51;
    public static final int INHERITED_MAXIMUM = 65;
    public static final double LOOK_RANGE = 20.0D;
    public static final double LOOK_SIDE = 8.0D;
    public static final double FALLBACK_RADIUS = 8.0D;
    private static final String SIDE_RANGE_KEY = BalanceKeys.EFFECT_RADIUS;

    public static final WaterRippleEffect INSTANCE = new WaterRippleEffect();

    private WaterRippleEffect() {
    }

    public static void register() {
        WaterReleaseDefinition definition = WaterReleaseDefinition.conditional(TECHNIQUE_ID, MANA_COST, INSTANCE);
        Technique technique = new Technique(TECHNIQUE_ID, "涟漪", TechniqueType.MAGIC, 0.0F, COOLDOWN_TICKS, 20,
                "消耗水势，把一个高潮湿敌人的潮湿扩散给周围最多三个敌人",
                0, ShuAttribute.WATER, 0.0F);
        TechniqueManager.register(technique);
        ReleaseRegistry.register(definition);
        TechniqueEffectRegistry.register(TECHNIQUE_ID, new WaterFormEffect());
    }

    /** 标准法力和冷却由公共封存补齐。零基础伤害，不声明伤害倍率。 */
    public static void declareBalance() {
        SpecialBalance.publish(SpecialBalance.begin(TECHNIQUE_ID)
                .numberParameter(BalanceKeys.ENTRY_COST, RawDefault.literal(MOMENTUM_COST),
                        BalanceBound.positiveSize(), BalanceUnit.WATER_MOMENTUM, "涟漪水势消耗")
                .numberParameter(BalanceKeys.SPREAD_RANGE, RawDefault.literal(SPREAD_RADIUS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "涟漪扩散半径")
                .integerParameter(BalanceKeys.SEGMENT_COUNT, RawDefault.literal(SPREAD_LIMIT),
                        BalanceBound.count(0.0D, BalanceBound.COUNT_UPPER), BalanceUnit.COUNT, "涟漪扩散人数")
                .numberParameter(BalanceKeys.TRIGGER_DAMAGE, RawDefault.literal(RESONANCE_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "涟漪共鸣伤害")
                .numberParameter(BalanceKeys.SEARCH_RANGE, RawDefault.literal(LOOK_RANGE),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "涟漪准星距离")
                .numberParameter(SIDE_RANGE_KEY, RawDefault.literal(LOOK_SIDE),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "涟漪准星侧距")
                .numberParameter(BalanceKeys.SCAN_RANGE, RawDefault.literal(FALLBACK_RADIUS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "涟漪近身来源半径"));
    }

    @Override
    public boolean copiesCoalesce() {
        return true;
    }

    @Override
    public ConditionalResult attempt(ServerPlayer caster, UUID operationId,
                                     com.bslx.XueXiMod.shu.technique.enchant.EnchantmentSnapshot contact,
                                     com.bslx.XueXiMod.shu.technique.release.ReleaseInput input) {
        if (caster == null || !(caster.level() instanceof ServerLevel level) || !caster.isAlive()) {
            return ConditionalResult.rejected("没有合格的潮湿来源");
        }
        float momentumCost = (float) SpecialBalance.number(TECHNIQUE_ID, BalanceKeys.ENTRY_COST, MOMENTUM_COST);
        if (!Float.isFinite(momentumCost) || momentumCost <= 0.0F) {
            momentumCost = MOMENTUM_COST;
        }
        LivingEntity source = selectSource(caster);
        if (source == null || !qualifiedSource(caster, source)) {
            return ConditionalResult.rejected("没有合格的潮湿来源");
        }
        double radius = SpecialBalance.number(TECHNIQUE_ID, BalanceKeys.SPREAD_RANGE, SPREAD_RADIUS);
        int limit = SpecialBalance.integer(TECHNIQUE_ID, BalanceKeys.SEGMENT_COUNT, SPREAD_LIMIT);
        if (!Double.isFinite(radius) || radius <= 0.0D) {
            radius = SPREAD_RADIUS;
        }
        if (limit < 0) {
            limit = 0;
        }
        List<LivingEntity> candidates = spreadCandidates(level, caster, source, radius, limit);
        if (limit <= 0 || candidates.isEmpty()) {
            return ConditionalResult.rejected("没有可扩散的目标");
        }
        if (!(WaterMomentum.available(caster) >= momentumCost)) {
            return ConditionalResult.rejected("水势不足");
        }
        WaterMomentum.Settlement settlement = WaterMomentum.settle(caster, momentumCost, 0.0F);
        if (!settlement.paid()) {
            return ConditionalResult.rejected("水势不足");
        }
        int delivered = spreadPrepared(caster, source, candidates, limit);
        if (delivered <= 0) {
            return ConditionalResult.rejected("没有可扩散的目标");
        }
        return ConditionalResult.committed();
    }

    private static List<LivingEntity> spreadCandidates(ServerLevel level, ServerPlayer caster, LivingEntity source,
                                                       double radius, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        List<LivingEntity> candidates = new ArrayList<>();
        for (LivingEntity target : nearbyEnemies(level, caster, source, radius)) {
            if (candidates.size() >= limit) {
                break;
            }
            if (!DamagePermission.allows(caster, target) || target == source) {
                continue;
            }
            candidates.add(target);
        }
        return candidates;
    }

    private static int spreadPrepared(ServerPlayer caster, LivingEntity source, List<LivingEntity> candidates, int limit) {
        int inherited = inheritedWetness(source);
        boolean locked = WetnessReactionService.reactionLocked(source);
        float damage = SpecialBalance.decimal(TECHNIQUE_ID, BalanceKeys.TRIGGER_DAMAGE, RESONANCE_DAMAGE);
        if (!Float.isFinite(damage) || damage < 0.0F) {
            damage = 0.0F;
        }
        int delivered = 0;
        for (LivingEntity target : candidates) {
            if (delivered >= limit) {
                break;
            }
            if (!DamagePermission.allows(caster, target) || target == source) {
                continue;
            }
            applyInheritedWetness(target, source, inherited, locked);
            if (damage > 0.0F) {
                strike(caster, target, damage);
            }
            delivered++;
        }
        return delivered;
    }

    private static void strike(ServerPlayer caster, LivingEntity target, float damage) {
        float delivered = SpecialBalance.contributed(TECHNIQUE_ID, damage);
        UUID castId = TrainingDamage.castId();
        MomentumCreditGate.Token gate = MomentumCreditGate.suppress(target);
        ElementDamageScope.ElementArm water = ElementDamageScope.armWater();
        ElementDamageScope.Boundary boundary = ElementDamageScope.mark();
        try {
            TechniqueHits.bindAttribution(caster.getUUID(), TECHNIQUE_ID, "water", delivered, castId);
            try (TrainingDamage.Scope castScope = TrainingDamage.cast(castId)) {
                TechniqueHits.hurtRoot(target, caster, delivered);
            }
        } finally {
            TechniqueHits.clearAttribution();
            ElementDamageScope.restore(boundary);
            ElementDamageScope.disarm(water);
            gate.close();
        }
    }

    private static LivingEntity selectSource(ServerPlayer caster) {
        LivingEntity looked = aimedSource(caster);
        if (looked != null && qualifiedSource(caster, looked) && withinLook(caster, looked)) {
            return looked;
        }
        double fallback = SpecialBalance.number(TECHNIQUE_ID, BalanceKeys.SCAN_RANGE, FALLBACK_RADIUS);
        if (!Double.isFinite(fallback) || fallback <= 0.0D) {
            fallback = FALLBACK_RADIUS;
        }
        Vec3 feet = aimFeet(caster);
        CloneCastGeometry geometry = CloneCastGeometry.frozenResponse();
        AABB box = geometry == null ? caster.getBoundingBox().inflate(fallback) : new AABB(feet, feet).inflate(fallback);
        List<LivingEntity> nearby = LivingCandidateQueries.targetQuery(caster.level(), box,
                candidate -> qualifiedSource(caster, candidate));
        LivingEntity nearest = null;
        double bestDistance = fallback * fallback;
        for (LivingEntity candidate : nearby) {
            double distance = candidate.distanceToSqr(feet);
            if (distance <= bestDistance) {
                bestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    /** 只读准星附近，不写公共索敌标记。 */
    private static LivingEntity aimedSource(ServerPlayer caster) {
        double lookRange = SpecialBalance.number(TECHNIQUE_ID, BalanceKeys.SEARCH_RANGE, LOOK_RANGE);
        double sideRange = SpecialBalance.number(TECHNIQUE_ID, SIDE_RANGE_KEY, LOOK_SIDE);
        if (!Double.isFinite(lookRange) || lookRange <= 0.0D) {
            lookRange = LOOK_RANGE;
        }
        if (!Double.isFinite(sideRange) || sideRange <= 0.0D) {
            sideRange = LOOK_SIDE;
        }
        Vec3 eye = aimEye(caster);
        Vec3 end = eye.add(aimLook(caster).scale(lookRange));
        AABB box = new AABB(eye, end).inflate(sideRange);
        List<LivingEntity> candidates = LivingCandidateQueries.targetQuery(caster.level(), box,
                candidate -> qualifiedSource(caster, candidate));
        LivingEntity best = null;
        double bestDistance = sideRange * sideRange;
        for (LivingEntity candidate : candidates) {
            Vec3 center = candidate.getBoundingBox().getCenter();
            double distance = distanceToSegment(center, eye, end);
            double squared = distance * distance;
            if (squared <= bestDistance) {
                bestDistance = squared;
                best = candidate;
            }
        }
        return best;
    }

    private static boolean withinLook(ServerPlayer caster, LivingEntity target) {
        double lookRange = SpecialBalance.number(TECHNIQUE_ID, BalanceKeys.SEARCH_RANGE, LOOK_RANGE);
        if (!Double.isFinite(lookRange) || lookRange <= 0.0D) {
            lookRange = LOOK_RANGE;
        }
        Vec3 eye = aimEye(caster);
        Vec3 end = eye.add(aimLook(caster).scale(lookRange));
        Vec3 center = target.getBoundingBox().getCenter();
        double along = distanceAlong(center, eye, end);
        double sideRange = SpecialBalance.number(TECHNIQUE_ID, SIDE_RANGE_KEY, LOOK_SIDE);
        if (!Double.isFinite(sideRange) || sideRange <= 0.0D) {
            sideRange = LOOK_SIDE;
        }
        double side = distanceToSegment(center, eye, end);
        return along <= lookRange && side <= sideRange;
    }

    private static boolean qualifiedSource(ServerPlayer caster, LivingEntity target) {
        if (!DamagePermission.allows(caster, target)) {
            return false;
        }
        if (!RelationPolicy.hostileCapture().accepts(caster, target)
                && !(target instanceof TrainingDummyEntity)) {
            return false;
        }
        return WetnessState.read(target) >= SOURCE_MINIMUM;
    }

    private static List<LivingEntity> nearbyEnemies(ServerLevel level, ServerPlayer caster,
                                                    LivingEntity source, double radius) {
        AABB box = source.getBoundingBox().inflate(radius);
        List<LivingEntity> found = new ArrayList<>(LivingCandidateQueries.targetQuery(level, box, candidate ->
                candidate != source && DamagePermission.allows(caster, candidate)
                        && (RelationPolicy.hostileCapture().accepts(caster, candidate)
                        || candidate instanceof TrainingDummyEntity)
                        && candidate.distanceToSqr(source) <= radius * radius));
        found.sort(Comparator.comparingDouble(candidate -> candidate.distanceToSqr(source)));
        return found;
    }

    private static int inheritedWetness(LivingEntity source) {
        int current = WetnessState.read(source);
        int inherited = Math.floorDiv(current * 80, 100);
        if (inherited < INHERITED_MINIMUM) {
            inherited = INHERITED_MINIMUM;
        }
        if (inherited > INHERITED_MAXIMUM) {
            inherited = INHERITED_MAXIMUM;
        }
        return inherited;
    }

    /**
     * 来源被锁时，潮湿仍取八成并夹在 51 到 65，且不降低目标原值。
     * 目标已是四级则不改、不上锁。未到四级时，只把来源剩余锁定刻原样传过去。
     */
    private static void applyInheritedWetness(LivingEntity target, LivingEntity source, int inherited, boolean locked) {
        int current = WetnessState.read(target);
        if (locked) {
            if (current >= 76) {
                return;
            }
            int next = Math.max(current, inherited);
            if (next > current) {
                int duration = WetnessState.remainingDuration(target);
                if (duration <= 0) {
                    duration = WetnessState.DURATION_TICKS;
                }
                WetnessState.replaceExact(target, next, duration);
            }
            int remaining = WetnessReactionService.remainingLockTicks(source);
            if (remaining > 0) {
                WetnessReactionService.inheritLock(target, remaining);
            }
            return;
        }
        int next = Math.max(current, inherited);
        int added = next - current;
        if (added > 0) {
            WetnessState.grant(target, added);
        }
    }

    private static double distanceAlong(Vec3 point, Vec3 start, Vec3 end) {
        Vec3 span = end.subtract(start);
        double spanLength = span.length();
        if (spanLength <= 1.0E-6D) {
            return point.distanceTo(start);
        }
        double projection = point.subtract(start).dot(span) / (spanLength * spanLength);
        projection = Math.max(0.0D, Math.min(1.0D, projection));
        return projection * spanLength;
    }

    private static Vec3 aimEye(ServerPlayer caster) {
        CloneCastGeometry geometry = CloneCastGeometry.frozenResponse();
        return geometry == null ? caster.getEyePosition() : geometry.eyeOrigin();
    }

    private static Vec3 aimLook(ServerPlayer caster) {
        CloneCastGeometry geometry = CloneCastGeometry.frozenResponse();
        return geometry == null ? caster.getLookAngle() : geometry.lookUnit();
    }

    private static Vec3 aimFeet(ServerPlayer caster) {
        CloneCastGeometry geometry = CloneCastGeometry.frozenResponse();
        return geometry == null ? caster.position() : geometry.feetPosition();
    }

    private static double distanceToSegment(Vec3 point, Vec3 start, Vec3 end) {
        Vec3 span = end.subtract(start);
        double spanSquared = span.lengthSqr();
        if (spanSquared <= 1.0E-8D) {
            return point.distanceTo(start);
        }
        double projection = point.subtract(start).dot(span) / spanSquared;
        projection = Math.max(0.0D, Math.min(1.0D, projection));
        return point.distanceTo(start.add(span.scale(projection)));
    }
}
