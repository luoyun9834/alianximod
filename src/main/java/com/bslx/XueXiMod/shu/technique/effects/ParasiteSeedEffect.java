package com.bslx.XueXiMod.shu.technique.effects;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.TechniqueCastContext;
import com.bslx.XueXiMod.shu.technique.TechniqueEffect;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.CastFrame;
import com.bslx.XueXiMod.shu.technique.release.ReleaseBatch;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneCastGeometry;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneSourceScope;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.batch.BirthLayout;
import com.bslx.XueXiMod.shu.technique.release.bind.PublicationAttempt;
import com.bslx.XueXiMod.shu.technique.release.bind.ReleaseExecutionContext;
import com.bslx.XueXiMod.shu.technique.release.bind.ReleaseInputMode;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitSpec;
import com.bslx.XueXiMod.shu.technique.release.event.ResponseWindowService;
import com.bslx.XueXiMod.shu.technique.release.firecast.DamagePermission;
import com.bslx.XueXiMod.network.RoseBriarBloomVisualPacket;
import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.training.TrainingDamage;
import com.bslx.XueXiMod.status.wood.vine.VineMarkDamage;
import com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime;
import com.bslx.XueXiMod.worldinteraction.WorldWood;
import com.bslx.XueXiMod.worldinteraction.WoodAttachLayout;
import com.bslx.XueXiMod.worldinteraction.WorldSources;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ParasiteSeedEffect implements TechniqueEffect {
    public static final String TECHNIQUE_ID = "parasite_seed";
    static final int SEED_COPIES = RoseSeedBalance.SEED_COPIES;
    static final int WINDOW_TICKS = RoseSeedBalance.DEFAULT_WINDOW_TICKS;
    static final float TRIGGER_DAMAGE = RoseSeedBalance.DEFAULT_TRIGGER_DAMAGE;
    private static final ConcurrentHashMap<UUID, Vec3[]> LANDINGS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Set<UUID>> TRIGGERED_TARGETS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, ResourceKey<Level>> WINDOW_DIMENSIONS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Long> WINDOW_ENDS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<BloomKey, BloomView> BLOOMS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, boolean[]> LANDING_FEEDBACK = new ConcurrentHashMap<>();

    public static void declareBalance() {
        SpecialBalance.publish(SpecialBalance.begin(TECHNIQUE_ID)
                .integerParameter(BalanceKeys.DURATION_TICKS, RawDefault.literal(WINDOW_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "蔷薇伏棘共用窗口刻数")
                .numberParameter(BalanceKeys.SPREAD_RANGE, RawDefault.literal(RoseSeedBalance.DEFAULT_SPREAD),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "蔷薇伏棘散布半径")
                .numberParameter(BalanceKeys.TRIGGER_DAMAGE, RawDefault.literal(TRIGGER_DAMAGE),
                        BalanceBound.flatDamage(), BalanceUnit.DAMAGE, "蔷薇伏棘每次触发的原始伤害")
                .integerParameter(RoseSeedBalance.FALLEN_LIFETIME_TICKS,
                        RawDefault.literal(RoseSeedBalance.DEFAULT_FALLEN_LIFETIME_TICKS),
                        BalanceBound.positiveTicks(), BalanceUnit.TICKS, "伏棘自然结束后每处落英的寿命。")
                .integerParameter(RoseSeedBalance.FALLEN_UNITS,
                        RawDefault.literal(RoseSeedBalance.DEFAULT_FALLEN_UNITS),
                        BalanceBound.count(1.0d, 256.0d), BalanceUnit.COUNT, "每个真实落点留下的落英单位。")
                .integerParameter(RoseSeedBalance.FIRST_POTENTIAL,
                        RawDefault.literal(RoseSeedBalance.DEFAULT_FIRST_POTENTIAL),
                        BalanceBound.count(0.0d, 60000.0d), BalanceUnit.COUNT, "第一处落点的岁华潜力。")
                .integerParameter(RoseSeedBalance.SECOND_POTENTIAL,
                        RawDefault.literal(RoseSeedBalance.DEFAULT_SECOND_POTENTIAL),
                        BalanceBound.count(0.0d, 60000.0d), BalanceUnit.COUNT, "第二处落点的岁华潜力。")
                .integerParameter(RoseSeedBalance.THIRD_POTENTIAL,
                        RawDefault.literal(RoseSeedBalance.DEFAULT_THIRD_POTENTIAL),
                        BalanceBound.count(0.0d, 60000.0d), BalanceUnit.COUNT, "第三处落点的岁华潜力。")
                .integerParameter(RoseSeedBalance.BLEED_JUMP_COUNT,
                        RawDefault.literal(RoseSeedBalance.DEFAULT_BLEED_JUMP_COUNT),
                        BalanceBound.count(1.0d, 256.0d), BalanceUnit.COUNT, "伏棘开启的一轮流血跳数。"));
    }

    public static int windowTicks() {
        return RoseSeedBalance.windowTicks();
    }

    public static float triggerDamage() {
        return RoseSeedBalance.triggerDamage();
    }

    @Override
    public void execute(ServerPlayer player, Technique technique, ItemStack weapon, TechniqueCastContext cast) {
        PublicationAttempt attempt = PublicationAttempt.current();
        if (attempt != null && !attempt.allowsPublication()) {
            return;
        }
        if (player == null || technique == null || !TECHNIQUE_ID.equals(technique.getId())
                || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        double spread = Math.max(0.0d, RoseSeedBalance.spreadRange());
        float seedEdge = definition != null ? definition.thickness() : 0.5F;
        UUID windowOwner = UUID.randomUUID();
        List<TechniqueHitEntity> accepted = new ArrayList<>();
        Vec3[] fixedLandings = new Vec3[SEED_COPIES];
        ResourceKey<Level> castDimension = serverLevel.dimension();
        LANDINGS.put(windowOwner, fixedLandings);
        TRIGGERED_TARGETS.put(windowOwner, ConcurrentHashMap.newKeySet());
        WINDOW_DIMENSIONS.put(windowOwner, castDimension);
        LANDING_FEEDBACK.put(windowOwner, new boolean[SEED_COPIES]);
        long startTick = serverLevel.getServer().overworld() == null
                ? serverLevel.getGameTime()
                : serverLevel.getServer().overworld().getGameTime();
        WINDOW_ENDS.put(windowOwner, startTick + windowTicks());
        Vec3 spreadOrigin = player.getEyePosition();
        CloneCastGeometry geometry = CloneCastGeometry.frozenResponse();
        if (geometry != null) {
            spreadOrigin = geometry.eyeOrigin();
        } else {
            CastFrame frame = CastFrame.current();
            if (frame != null && frame.origin != null) {
                spreadOrigin = frame.origin;
            }
        }
        Vec3[] attachedOffsets = WorldWood.attachOffsets(
                serverLevel, player, spreadOrigin, spread, castMember(), shoreTrialAllowed());
        if (attachedOffsets != null && attachedOffsets.length != SEED_COPIES) {
            attachedOffsets = null;
        }
        for (int seedIndex = 0; seedIndex < SEED_COPIES; seedIndex++) {
            double angle = seedIndex * Math.PI * 2.0 / SEED_COPIES;
            int fixedIndex = seedIndex;
            TechniqueHitSpec spec = new TechniqueHitSpec();
            spec.techniqueId = technique.getId();
            spec.path = TechniqueHitSpec.Path.DROP;
            spec.trap = true;
            spec.sharedResponseWindow = true;
            spec.responseWindowId = windowOwner;
            spec.fixedLifetime = true;
            spec.speed = 0.0;
            spec.length = seedEdge;
            spec.width = seedEdge;
            spec.height = seedEdge;
            spec.lifetime = 1;
            spec.visual = 3;
            spec.localOffset = attachedOffsets == null
                    ? new Vec3(Math.cos(angle) * spread, 0.0, Math.sin(angle) * spread)
                    : attachedOffsets[seedIndex];
            spec.start = spreadOrigin;
            spec.publishedHook = entity -> bindSeed(entity, windowOwner, fixedIndex, accepted);
            TechniqueHitSpec.spawnPlanned(serverLevel, player, spec);
        }
        if (accepted.size() != SEED_COPIES) {
            LANDINGS.remove(windowOwner);
            TRIGGERED_TARGETS.remove(windowOwner);
            WINDOW_DIMENSIONS.remove(windowOwner);
            WINDOW_ENDS.remove(windowOwner);
            LANDING_FEEDBACK.remove(windowOwner);
            removeBlooms(windowOwner);
            discardAll(accepted);
            return;
        }
        for (TechniqueHitEntity entity : accepted) {
            entity.bindSharedWindow(windowOwner);
        }
        ResponseWindowService.open(windowOwner, TECHNIQUE_ID, player.getUUID(), startTick, windowTicks(),
                () -> casterReady(player, castDimension),
                elapsed -> finishWindow(windowOwner, accepted, player, elapsed),
                null);
        if (attempt != null) {
            attempt.reportAccepted();
        }
    }

    private static void bindSeed(TechniqueHitEntity entity, UUID windowId, int seedIndex,
                                 List<TechniqueHitEntity> accepted) {
        accepted.add(entity);
        entity.roseSeedIndex(seedIndex);
        entity.roseClaimedTargets(TRIGGERED_TARGETS.get(windowId));
        entity.bindGroundLanding(landing -> {
            if (rememberLanding(windowId, seedIndex, landing)) {
                showAttach(entity, windowId, seedIndex, landing);
            }
        });
        entity.bindGroundStep(target -> triggerSeed(windowId, entity, target));
    }

    /** 与接触来源相同：训练根优先，其次当前释放根，再按出生槽或帧上的独立序号。 */
    private static UUID castMember() {
        BirthLayout.Slot birth = BirthLayout.current();
        UUID currentCast = TrainingDamage.currentCastId();
        if (currentCast == null && birth != null) {
            currentCast = birth.trainingCastId != null ? birth.trainingCastId : birth.rootCastId;
        }
        if (currentCast == null) {
            ReleaseBatch batch = ReleaseBatch.current();
            if (batch != null) {
                currentCast = batch.castId();
            }
        }
        CastFrame frame = CastFrame.current();
        int ordinal = WorldSources.publishedOrdinal(
                frame == null ? -1 : frame.worldMemberOrdinal,
                birth == null ? -1 : birth.memberOrdinal,
                birth != null);
        return WorldSources.memberKey(currentCast, ordinal);
    }

    /** 只在这一次施放时读取来源。自动、分身回放和被拒绝的发布都不进入选岸。 */
    private static boolean shoreTrialAllowed() {
        CastFrame frame = CastFrame.current();
        ReleaseExecutionContext context = ReleaseExecutionContext.current();
        boolean automatic = (frame != null && frame.automaticSource())
                || (context != null && context.mode() == ReleaseInputMode.DOMAIN_AUTOMATIC);
        PublicationAttempt attempt = PublicationAttempt.current();
        return WoodAttachLayout.shoreTrial(automatic, CloneSourceScope.blocksResponse(),
                attempt != null && !attempt.allowsPublication(), castMember() != null);
    }

    private static boolean rememberLanding(UUID windowId, int seedIndex, Vec3 landing) {
        Vec3[] landings = LANDINGS.get(windowId);
        if (landings == null || seedIndex < 0 || seedIndex >= landings.length || landings[seedIndex] != null) {
            return false;
        }
        if (landing == null) {
            return false;
        }
        landings[seedIndex] = landing;
        return true;
    }

    /** 只在这次真实落地后补一次表现。窗口已清、人已不在原维度，都不再补。 */
    private static void showAttach(TechniqueHitEntity branch, UUID windowId, int seedIndex, Vec3 landing) {
        if (!(branch.level() instanceof ServerLevel level) || landing == null) {
            return;
        }
        ResourceKey<Level> dimension = WINDOW_DIMENSIONS.get(windowId);
        if (dimension == null || WINDOW_ENDS.get(windowId) == null || !dimension.equals(level.dimension())) {
            return;
        }
        ServerPlayer caster = branch.getCaster();
        if (!casterReady(caster, dimension)) {
            return;
        }
        if (!WoodAttachLayout.claimOnce(LANDING_FEEDBACK.get(windowId), seedIndex)) {
            return;
        }
        WorldWood.showLanding(level, caster, landing);
    }

    private static void triggerSeed(UUID windowId, TechniqueHitEntity branch, LivingEntity target) {
        Set<UUID> claimed = TRIGGERED_TARGETS.get(windowId);
        Vec3 landing = branch.confirmedGroundLanding();
        if (claimed == null || target == null || landing == null) {
            return;
        }
        ServerPlayer caster = branch.getCaster();
        float amount = triggerDamage();
        if (caster == null || !DamagePermission.allows(caster, target)) {
            return;
        }
        if (!claimed.add(target.getUUID())) {
            return;
        }
        rememberLanding(windowId, branch.roseSeedIndexValue(), landing);
        boolean hurt = amount > 0.0F && VineMarkDamage.pierce(target, caster.getUUID(), amount);
        if (hurt && target.isAlive()) {
            long now = branch.level().getServer() != null && branch.level().getServer().overworld() != null
                    ? branch.level().getServer().overworld().getGameTime()
                    : branch.level().getGameTime();
            VineMarkRuntime.refreshExistingBleed(target, caster.getUUID(), now);
        }
        if (hurt) {
            branch.spendGroundStep();
            publishStrike(windowId, branch);
        }
    }

    private static void publishStrike(UUID windowId, TechniqueHitEntity branch) {
        Vec3 landing = branch.confirmedGroundLanding();
        Long endTick = WINDOW_ENDS.get(windowId);
        if (!(branch.level() instanceof ServerLevel level) || landing == null || endTick == null) {
            return;
        }
        long now = level.getServer() != null && level.getServer().overworld() != null
                ? level.getServer().overworld().getGameTime() : level.getGameTime();
        rememberStrike(windowId, branch.roseSeedIndexValue(), now);
        RoseBriarBloomVisualPacket.send(level, RoseBriarBloomVisualPacket.STRIKE, windowId,
                branch.roseSeedIndexValue(), landing.x, landing.y, landing.z, now, endTick);
    }

    private static boolean casterReady(ServerPlayer player, ResourceKey<Level> castDimension) {
        return player != null && player.isAlive() && !player.isRemoved() && !player.hasDisconnected()
                && player.level() != null && player.level().dimension().equals(castDimension);
    }

    private static void finishWindow(UUID windowId, List<TechniqueHitEntity> branches, ServerPlayer caster,
                                     boolean elapsed) {
        Vec3[] fixedLandings = LANDINGS.remove(windowId);
        TRIGGERED_TARGETS.remove(windowId);
        ResourceKey<Level> savedDimension = WINDOW_DIMENSIONS.remove(windowId);
        Long endTick = WINDOW_ENDS.remove(windowId);
        LANDING_FEEDBACK.remove(windowId);
        if (!elapsed) {
            removeBlooms(caster, windowId);
        }
        for (TechniqueHitEntity branch : branches) {
            int seedIndex = branch == null ? -1 : branch.roseSeedIndexValue();
            if (elapsed && fixedLandings != null && savedDimension != null && caster != null
                    && seedIndex >= 0 && seedIndex < fixedLandings.length && fixedLandings[seedIndex] != null) {
                publishNaturalEnd(caster, windowId, savedDimension, fixedLandings[seedIndex], seedIndex, endTick);
                VineMarkRuntime.publishSeedFallen(caster, savedDimension, fixedLandings[seedIndex], seedIndex);
            }
            if (branch != null && !branch.isRemoved()) {
                branch.discard();
            }
        }
    }

    private static void publishNaturalEnd(ServerPlayer caster, UUID windowId, ResourceKey<Level> dimension,
                                          Vec3 landing, int seedIndex, Long endTick) {
        if (caster.getServer() == null || landing == null || endTick == null) {
            return;
        }
        ServerLevel level = caster.getServer().getLevel(dimension);
        if (level == null) {
            return;
        }
        RoseBriarBloomVisualPacket.send(level, RoseBriarBloomVisualPacket.NATURAL_END, windowId, seedIndex,
                landing.x, landing.y, landing.z, endTick, endTick);
        BLOOMS.remove(new BloomKey(windowId, seedIndex));
    }

    /** 真实落地后的权威外观。晚加入和换维的客户端按当前时钟定位，不从头重播。 */
    public static void publishBloom(ServerLevel level, UUID windowId, int seedIndex, Vec3 landing) {
        Long endTick = WINDOW_ENDS.get(windowId);
        if (level == null || windowId == null || landing == null || endTick == null || seedIndex < 0 || seedIndex > 2) {
            return;
        }
        long now = authorityTick(level);
        BloomView bloom = new BloomView(level.dimension(), windowId, seedIndex, landing, now,
                Long.MIN_VALUE, endTick);
        if (BLOOMS.putIfAbsent(new BloomKey(windowId, seedIndex), bloom) != null) {
            return;
        }
        RoseBriarBloomVisualPacket.send(level, RoseBriarBloomVisualPacket.PRESENT, windowId, seedIndex,
                landing.x, landing.y, landing.z, now, endTick);
    }

    public static void offerVisibleBlooms(ServerPlayer player) {
        if (player == null || player.level() == null) {
            return;
        }
        ResourceKey<Level> dimension = player.level().dimension();
        for (BloomView bloom : BLOOMS.values()) {
            if (dimension.equals(bloom.dimension)) {
                ModNetwork.sendToPlayer(player, bloom.packet());
                if (bloom.strikeTick != Long.MIN_VALUE) {
                    ModNetwork.sendToPlayer(player, bloom.strikePacket());
                }
            }
        }
    }

    private static void rememberStrike(UUID windowId, int seedIndex, long strikeTick) {
        BloomKey key = new BloomKey(windowId, seedIndex);
        BloomView bloom = BLOOMS.get(key);
        if (bloom == null || bloom.strikeTick != Long.MIN_VALUE) {
            return;
        }
        BLOOMS.replace(key, bloom, new BloomView(bloom.dimension, bloom.windowId, bloom.seedIndex, bloom.landing,
                bloom.plantedTick, strikeTick, bloom.naturalEndTick));
    }

    private static void removeBlooms(UUID windowId) {
        removeBlooms(null, windowId);
    }

    private static void removeBlooms(ServerPlayer caster, UUID windowId) {
        for (BloomKey key : List.copyOf(BLOOMS.keySet())) {
            if (!windowId.equals(key.windowId)) {
                continue;
            }
            BloomView bloom = BLOOMS.remove(key);
            if (caster == null || caster.getServer() == null || bloom == null) {
                continue;
            }
            ServerLevel level = caster.getServer().getLevel(bloom.dimension);
            if (level != null) {
                RoseBriarBloomVisualPacket.send(level, RoseBriarBloomVisualPacket.REMOVE, bloom.windowId,
                        bloom.seedIndex, bloom.landing.x, bloom.landing.y, bloom.landing.z,
                        bloom.plantedTick, bloom.naturalEndTick);
            }
        }
    }

    private static long authorityTick(ServerLevel level) {
        return level.getServer() != null && level.getServer().overworld() != null
                ? level.getServer().overworld().getGameTime() : level.getGameTime();
    }

    private static void discardAll(List<TechniqueHitEntity> branches) {
        for (TechniqueHitEntity branch : branches) {
            if (branch != null && !branch.isRemoved()) {
                branch.discard();
            }
        }
    }

    private record BloomKey(UUID windowId, int seedIndex) {
    }

    private record BloomView(ResourceKey<Level> dimension, UUID windowId, int seedIndex, Vec3 landing,
                             long plantedTick, long strikeTick, long naturalEndTick) {
        private RoseBriarBloomVisualPacket packet() {
            return new RoseBriarBloomVisualPacket(RoseBriarBloomVisualPacket.PRESENT, this.windowId, this.seedIndex,
                    this.dimension.location().toString(), this.landing.x, this.landing.y, this.landing.z,
                    this.plantedTick, this.naturalEndTick);
        }

        private RoseBriarBloomVisualPacket strikePacket() {
            return new RoseBriarBloomVisualPacket(RoseBriarBloomVisualPacket.STRIKE, this.windowId, this.seedIndex,
                    this.dimension.location().toString(), this.landing.x, this.landing.y, this.landing.z,
                    this.strikeTick, this.naturalEndTick);
        }
    }
}
