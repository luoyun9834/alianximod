package com.bslx.XueXiMod.shu.technique.release.water;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.barrier.AxisAlignedWall;
import com.bslx.XueXiMod.shu.technique.release.barrier.BarrierBody;
import com.bslx.XueXiMod.shu.technique.release.barrier.BarrierDefinition;
import com.bslx.XueXiMod.shu.technique.release.barrier.BarrierService;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainDefinition;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainInstance;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainService;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import com.bslx.XueXiMod.shu.technique.release.relations.Relations;
import com.bslx.XueXiMod.status.WetnessState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 水矢穿过水幕或水领域后，只在实际命中时发放额外收益。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class WaterArrowPierce {
    private static final ConcurrentHashMap<UUID, Vec3> SAMPLES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Boolean> REINFORCED = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, UUID> RELEASES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Boolean> PAID_ARROWS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, ReleaseTrack> RELEASE_TRACKS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, ConcurrentHashMap<UUID, List<PierceReward>>> LEDGER_NOTES =
            new ConcurrentHashMap<>();

    private WaterArrowPierce() {
    }

    public static void watch(TechniqueHitEntity arrow, UUID releaseId) {
        if (arrow == null || !WaterArrowRelease.TECHNIQUE_ID.equals(arrow.getTechniqueId())) {
            return;
        }
        SAMPLES.put(arrow.getUUID(), arrow.position());
        REINFORCED.put(arrow.getUUID(), Boolean.FALSE);
        if (releaseId != null) {
            RELEASES.put(arrow.getUUID(), releaseId);
            RELEASE_TRACKS.computeIfAbsent(releaseId, ignored -> new ReleaseTrack()).liveArrows++;
        }
    }

    /** 实体更新后补记这一拍。命中回调里还会再采样当前这一段。 */
    @SubscribeEvent
    public static void afterServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (REINFORCED.isEmpty()) {
            return;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (UUID arrowId : java.util.List.copyOf(REINFORCED.keySet())) {
                if (level.getEntity(arrowId) instanceof TechniqueHitEntity arrow) {
                    sample(arrow);
                }
            }
        }
    }

    /** 单发命中已经有裁决时按这一支兑现。没有正伤或这一支没穿水就不发。 */
    public static void grantResolved(TechniqueHitEntity arrow, LivingEntity target, boolean grantsSeeds) {
        if (!rememberCrossing(arrow, target) || !grantsSeeds) {
            return;
        }
        UUID arrowId = arrow.getUUID();
        if (!Boolean.TRUE.equals(REINFORCED.get(arrowId)) || PAID_ARROWS.putIfAbsent(arrowId, Boolean.TRUE) != null) {
            return;
        }
        pay(target, arrow.casterUuid(), RELEASES.getOrDefault(arrowId, arrowId));
        releasePaidArrow(arrowId);
    }

    /** 账本收下这一支时只登记穿水，等这一次冲刷的正伤裁决再发。 */
    public static void noteLedger(UUID settlementId, TechniqueHitEntity arrow, LivingEntity target) {
        if (settlementId == null || !rememberCrossing(arrow, target)) {
            return;
        }
        UUID arrowId = arrow.getUUID();
        if (!Boolean.TRUE.equals(REINFORCED.get(arrowId))) {
            return;
        }
        UUID releaseId = RELEASES.getOrDefault(arrowId, arrowId);
        LEDGER_NOTES.computeIfAbsent(settlementId, ignored -> new ConcurrentHashMap<>())
                .computeIfAbsent(target.getUUID(), ignored -> new ArrayList<>())
                .add(new PierceReward(arrowId, arrow.casterUuid(), releaseId));
    }

    public static void resolveLedger(UUID settlementId, UUID targetId, LivingEntity target, boolean grantsSeeds) {
        List<PierceReward> rewards = takeLedger(settlementId, targetId);
        if (grantsSeeds && target != null) {
            for (PierceReward reward : rewards) {
                if (reward.arrowId == null || PAID_ARROWS.putIfAbsent(reward.arrowId, Boolean.TRUE) != null) {
                    continue;
                }
                pay(target, reward.casterId, reward.releaseId);
                releasePaidArrow(reward.arrowId);
            }
        }
        for (PierceReward reward : rewards) {
            pruneRelease(reward.releaseId);
        }
    }

    public static void discardLedger(UUID settlementId) {
        if (settlementId == null) {
            return;
        }
        ConcurrentHashMap<UUID, List<PierceReward>> removed = LEDGER_NOTES.remove(settlementId);
        if (removed == null) {
            return;
        }
        for (List<PierceReward> rewards : removed.values()) {
            if (rewards == null) {
                continue;
            }
            for (PierceReward reward : rewards) {
                pruneRelease(reward.releaseId);
            }
        }
    }

    public static void sample(TechniqueHitEntity arrow) {
        if (arrow == null || arrow.level().isClientSide()
                || !WaterArrowRelease.TECHNIQUE_ID.equals(arrow.getTechniqueId())) {
            return;
        }
        UUID arrowId = arrow.getUUID();
        if (Boolean.TRUE.equals(REINFORCED.get(arrowId))) {
            SAMPLES.put(arrowId, arrow.position());
            return;
        }
        Vec3 from = SAMPLES.getOrDefault(arrowId, arrow.previousPosition());
        Vec3 finish = arrow.position();
        if (crossesQualifiedWater(arrow, from, finish)) {
            REINFORCED.put(arrowId, Boolean.TRUE);
        }
        SAMPLES.put(arrowId, finish);
    }

    public static void forget(TechniqueHitEntity arrow) {
        if (arrow == null) {
            return;
        }
        UUID arrowId = arrow.getUUID();
        SAMPLES.remove(arrowId);
        REINFORCED.remove(arrowId);
        UUID releaseId = RELEASES.remove(arrowId);
        PAID_ARROWS.remove(arrowId);
        if (releaseId != null) {
            ReleaseTrack track = RELEASE_TRACKS.get(releaseId);
            if (track != null && track.liveArrows > 0) {
                track.liveArrows--;
            }
            pruneRelease(releaseId);
        }
    }

    private static boolean rememberCrossing(TechniqueHitEntity arrow, LivingEntity target) {
        if (arrow == null || target == null || arrow.level().isClientSide()
                || !WaterArrowRelease.TECHNIQUE_ID.equals(arrow.getTechniqueId())) {
            return false;
        }
        sample(arrow);
        return true;
    }

    private static void pay(LivingEntity target, UUID casterId, UUID releaseId) {
        int wetness = WaterArrowRelease.pierceWetness();
        if (wetness > 0) {
            WetnessState.grant(target, wetness);
        }
        float momentum = WaterArrowRelease.pierceMomentum();
        if (!(momentum > 0.0F) || casterId == null || releaseId == null) {
            return;
        }
        ReleaseTrack track = RELEASE_TRACKS.computeIfAbsent(releaseId, ignored -> new ReleaseTrack());
        if (track.momentumClaimed) {
            return;
        }
        track.momentumClaimed = true;
        if (!(target.level() instanceof ServerLevel level)) {
            track.momentumClaimed = false;
            return;
        }
        if (level.getPlayerByUUID(casterId) instanceof ServerPlayer caster && caster.isAlive()) {
            WaterMomentum.credit(caster, momentum);
        } else {
            track.momentumClaimed = false;
        }
    }

    private static List<PierceReward> takeLedger(UUID settlementId, UUID targetId) {
        if (settlementId == null || targetId == null) {
            return List.of();
        }
        ConcurrentHashMap<UUID, List<PierceReward>> byTarget = LEDGER_NOTES.get(settlementId);
        if (byTarget == null) {
            return List.of();
        }
        List<PierceReward> rewards = byTarget.remove(targetId);
        if (byTarget.isEmpty()) {
            LEDGER_NOTES.remove(settlementId, byTarget);
        }
        return rewards == null ? List.of() : rewards;
    }

    private static void releasePaidArrow(UUID arrowId) {
        if (arrowId != null && !SAMPLES.containsKey(arrowId) && !REINFORCED.containsKey(arrowId)
                && !RELEASES.containsKey(arrowId)) {
            PAID_ARROWS.remove(arrowId);
        }
    }

    private static void pruneRelease(UUID releaseId) {
        if (releaseId == null) {
            return;
        }
        ReleaseTrack track = RELEASE_TRACKS.get(releaseId);
        if (track == null || track.liveArrows > 0 || ledgerContains(releaseId)) {
            return;
        }
        RELEASE_TRACKS.remove(releaseId, track);
    }

    private static boolean ledgerContains(UUID releaseId) {
        for (ConcurrentHashMap<UUID, List<PierceReward>> byTarget : LEDGER_NOTES.values()) {
            for (List<PierceReward> rewards : byTarget.values()) {
                if (rewards == null) {
                    continue;
                }
                for (PierceReward reward : rewards) {
                    if (reward != null && releaseId.equals(reward.releaseId)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean crossesQualifiedWater(TechniqueHitEntity arrow, Vec3 from, Vec3 finish) {
        if (from == null || finish == null || !(arrow.level() instanceof ServerLevel level)) {
            return false;
        }
        for (BarrierBody curtain : BarrierService.active()) {
            if (curtain.hostLevel() != level || !curtain.active() || curtain.wall() == null) {
                continue;
            }
            if (!eligible(arrow, curtain.ownerId())
                    || curtain.wall().interiorLength(from, finish) <= AxisAlignedWall.CROSS_EPSILON) {
                continue;
            }
            return true;
        }
        for (DomainInstance domain : DomainService.active()) {
            if (domain.hostLevel() != level || !domain.active() || !waterDomain(domain)) {
                continue;
            }
            if (!eligible(arrow, domain.ownerId())
                    || !segmentCrosses(domain.geometry().bounds(), from, finish)) {
                continue;
            }
            return true;
        }
        return false;
    }

    private static boolean waterDomain(DomainInstance domain) {
        DomainDefinition definition = domain.definition();
        if (definition == null || definition.balanceId() == null || definition.balanceId().isBlank()) {
            return false;
        }
        if (BarrierDefinition.CURTAIN_ID.equals(definition.balanceId())) {
            return false;
        }
        ReleaseDefinition release = ReleaseRegistry.get(definition.balanceId());
        if (release == null || release.domain() == null) {
            return false;
        }
        Technique technique = TechniqueManager.getById(definition.balanceId());
        return technique != null && technique.getAttribute() == ShuAttribute.WATER;
    }

    /** 施术者自己或友方的水幕、水领域才强化。敌对水域不提供。 */
    private static boolean eligible(TechniqueHitEntity arrow, UUID ownerId) {
        ServerPlayer caster = player(arrow);
        if (ownerId == null || caster == null) {
            return false;
        }
        return Relations.permits(ownerId, caster) || Relations.allied(ownerId, caster);
    }

    private static ServerPlayer player(TechniqueHitEntity arrow) {
        if (!(arrow.level() instanceof ServerLevel level) || arrow.casterUuid() == null) {
            return null;
        }
        if (level.getPlayerByUUID(arrow.casterUuid()) instanceof ServerPlayer caster && caster.isAlive()) {
            return caster;
        }
        return null;
    }

    private static final class ReleaseTrack {
        private int liveArrows;
        private boolean momentumClaimed;
    }

    private static final class PierceReward {
        private final UUID arrowId;
        private final UUID casterId;
        private final UUID releaseId;

        private PierceReward(UUID arrowId, UUID casterId, UUID releaseId) {
            this.arrowId = arrowId;
            this.casterId = casterId;
            this.releaseId = releaseId;
        }
    }

    private static boolean segmentCrosses(AABB bounds, Vec3 from, Vec3 finish) {
        if (bounds == null || from == null || finish == null) {
            return false;
        }
        double[] window = new double[] {0.0D, 1.0D};
        return clipAxis(from.x, finish.x - from.x, bounds.minX, bounds.maxX, window)
                && clipAxis(from.y, finish.y - from.y, bounds.minY, bounds.maxY, window)
                && clipAxis(from.z, finish.z - from.z, bounds.minZ, bounds.maxZ, window);
    }

    private static boolean clipAxis(double origin, double span, double lower, double upper, double[] window) {
        if (Math.abs(span) <= AxisAlignedWall.CROSS_EPSILON) {
            return origin >= lower && origin <= upper;
        }
        double enter = (lower - origin) / span;
        double leave = (upper - origin) / span;
        if (enter > leave) {
            double swap = enter;
            enter = leave;
            leave = swap;
        }
        if (enter > window[0]) {
            window[0] = enter;
        }
        if (leave < window[1]) {
            window[1] = leave;
        }
        return window[1] > window[0];
    }
}
