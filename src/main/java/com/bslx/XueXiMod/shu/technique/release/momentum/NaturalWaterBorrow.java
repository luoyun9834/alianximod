package com.bslx.XueXiMod.shu.technique.release.momentum;

import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.technique.release.CastFrame;
import com.bslx.XueXiMod.shu.technique.release.aim.LaunchAim;
import com.bslx.XueXiMod.shu.technique.release.bind.PublicationAttempt;
import com.bslx.XueXiMod.shu.technique.release.bind.ReleaseExecutionContext;
import com.bslx.XueXiMod.shu.technique.release.bind.ReleaseInputMode;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneSourceScope;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.bslx.XueXiMod.worldinteraction.WaterBorrowRules;
import com.bslx.XueXiMod.worldinteraction.WaterAccumulation;
import com.bslx.XueXiMod.worldinteraction.WorldInsights;
import com.bslx.XueXiMod.worldinteraction.WorldSources;
import com.bslx.XueXiMod.worldinteraction.WorldWater;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 临水托底免费补到下限。已领悟借势时，顺河或对瀑的一次手动出手额外回一笔水势。
 * 主动借势还要排除分身响应、自动轮、掉线或已拒绝的发布。免费托底不看这些。
 * 不改潮湿药水、伤害和防守。术式自产水与浅洼不参与。
 */
public final class NaturalWaterBorrow {
    private static final Map<UUID, Long> LAST_SPEND = new HashMap<>();
    private static final Map<UUID, Long> LAST_CAST = new HashMap<>();
    private static final Map<UUID, Long> LAST_ATTEMPT = new HashMap<>();
    private static final Map<UUID, Long> LAST_CAST_ID = new HashMap<>();
    private static final Map<UUID, Long> LAST_ANCHOR_AT = new HashMap<>();
    private static final Map<UUID, Long> LAST_ANCHOR = new HashMap<>();

    private NaturalWaterBorrow() {
    }

    public static void tick(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerLevel level = player.serverLevel();
            if (level == null || !player.isAlive() || player.isSpectator()) {
                continue;
            }
            if (player instanceof FakePlayer) {
                continue;
            }
            long now = level.getGameTime();
            if (Math.floorMod(now + player.getId(), WaterBorrowRules.FLOOR_INTERVAL) != 0) {
                continue;
            }
            maintain(player, level, now);
        }
    }

    /** 领域没有命中体时走同等发布资格。同一次施法只尝试一笔，不能拿来支付这次自己的费用。 */
    public static void afterManualCast(ServerPlayer player, String techniqueId, Vec3 look) {
        afterManualCast(player, null, techniqueId, look);
    }

    /** 水形和垂丝把实际发布的命中体交给 {@link WorldSources#manual}。 */
    public static void afterManualCast(ServerPlayer player, TechniqueHitEntity source, String techniqueId, Vec3 look) {
        if (!qualified(player, source, techniqueId)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime();
        UUID playerId = player.getUUID();
        long castId = castIdentity(now);
        Long attempt = LAST_CAST_ID.get(playerId);
        if (attempt != null && attempt.longValue() == castId) {
            return;
        }
        LAST_CAST_ID.put(playerId, castId);
        LAST_ATTEMPT.put(playerId, now);
        if (!WorldInsights.active(player, "water_borrow")) {
            return;
        }
        Long lastCast = LAST_CAST.get(playerId);
        if (!WaterBorrowRules.castReady(now, lastCast == null ? -1L : lastCast)) {
            return;
        }
        long anchor = WaterBorrowRules.anchor(player.blockPosition().getX(), player.blockPosition().getY(),
                player.blockPosition().getZ());
        Long lastAnchor = LAST_ANCHOR.get(playerId);
        Long lastAnchorAt = LAST_ANCHOR_AT.get(playerId);
        boolean sameAnchor = lastAnchor != null && lastAnchor == anchor;
        if (sameAnchor && !WaterBorrowRules.anchorReady(now, lastAnchorAt == null ? -1L : lastAnchorAt)) {
            return;
        }
        Survey survey = survey(level, player, look == null ? player.getLookAngle() : look);
        float gain = WaterBorrowRules.activeGain(true, true, false, survey.producedAnchor(), survey.shallowOnly(),
                survey.aligned(), survey.flowingCells(), survey.fallHeight(), true, true);
        if (gain <= 0f) {
            return;
        }
        WaterMomentum.credit(player, gain);
        LAST_CAST.put(playerId, now);
        LAST_ANCHOR.put(playerId, anchor);
        LAST_ANCHOR_AT.put(playerId, now);
    }

    private static boolean waterTechnique(String techniqueId) {
        Technique technique = TechniqueManager.getById(techniqueId);
        return technique != null && technique.getAttribute() == ShuAttribute.WATER;
    }

    private static boolean qualified(ServerPlayer player, TechniqueHitEntity source, String techniqueId) {
        boolean automatic = LaunchAim.automatic(CastFrame.current());
        ReleaseExecutionContext context = ReleaseExecutionContext.current();
        if (context != null && context.mode() == ReleaseInputMode.DOMAIN_AUTOMATIC) {
            automatic = true;
        }
        if (source != null && (source.automaticLifetime() || !source.worldManual())) {
            automatic = true;
        }
        PublicationAttempt attempt = PublicationAttempt.current();
        boolean publicationAccepted = attempt == null || attempt.allowsPublication();
        if (source != null && !WorldSources.manual(source)) {
            publicationAccepted = false;
        }
        return WaterBorrowRules.manualBorrow(waterTechnique(techniqueId), automatic,
                CloneSourceScope.blocksResponse(), publicationAccepted, actorReady(player));
    }

    private static boolean actorReady(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        MinecraftServer server = player.getServer();
        boolean connected = player.connection != null && !player.hasDisconnected();
        boolean sameDimension = level != null && player.level() == level;
        boolean sameServer = level != null && server != null && level.getServer() == server;
        return WaterAccumulation.editorReady(player.isAlive(), connected, sameDimension, sameServer,
                player.isRemoved(), player instanceof FakePlayer, player.isSpectator());
    }

    public static void forget(UUID playerId) {
        if (playerId == null) {
            return;
        }
        LAST_SPEND.remove(playerId);
        LAST_CAST.remove(playerId);
        LAST_ATTEMPT.remove(playerId);
        LAST_CAST_ID.remove(playerId);
        LAST_ANCHOR.remove(playerId);
        LAST_ANCHOR_AT.remove(playerId);
    }

    public static void onServerStopping() {
        LAST_SPEND.clear();
        LAST_CAST.clear();
        LAST_ATTEMPT.clear();
        LAST_CAST_ID.clear();
        LAST_ANCHOR.clear();
        LAST_ANCHOR_AT.clear();
    }

    private static void maintain(ServerPlayer player, ServerLevel level, long now) {
        UUID playerId = player.getUUID();
        float current = PlayerShuData.get(player).getWaterMomentum();
        Long spent = LAST_SPEND.get(playerId);
        boolean resting = WaterBorrowRules.floorResting(now, spent == null ? -1L : spent);
        if (WaterBorrowRules.skipFloorSurvey(current, resting)) {
            return;
        }
        Survey survey = survey(level, player, player.getLookAngle());
        float step = WaterBorrowRules.floorStep(current, survey.raining(), survey.wading(), survey.shore(), false);
        if (step > 0f) {
            WaterMomentum.credit(player, step);
        }
    }

    /** 只在正消费真正提交时记下这一拍。返还、预留、失败和零费用不进这里。 */
    public static void noteSpend(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (level == null) {
            return;
        }
        LAST_SPEND.put(player.getUUID(), level.getGameTime());
    }

    private static long castIdentity(long now) {
        com.bslx.XueXiMod.shu.technique.release.CastFrame frame =
                com.bslx.XueXiMod.shu.technique.release.CastFrame.current();
        if (frame != null && frame.releaseGroup != null) {
            return frame.releaseGroup.getMostSignificantBits() ^ frame.releaseGroup.getLeastSignificantBits();
        }
        return now;
    }

    private static Survey survey(ServerLevel level, ServerPlayer player, Vec3 look) {
        BlockPos origin = player.blockPosition();
        boolean raining = level.isRainingAt(origin.above());
        boolean ownShallow = WorldWater.shallow(level, player.getUUID(), origin.below());
        Vec3 facing = look == null ? player.getLookAngle() : look;
        WaterBorrowRules.Trace trace = WaterBorrowRules.trace(origin.getX(), origin.getY(), origin.getZ(),
                facing.x, facing.z, (x, y, z) -> sample(level, x, y, z));
        boolean wading = trace.stillFloor() && player.isInWater();
        boolean shore = trace.stillFloor() && !player.isInWater();
        boolean shallowOnly = ownShallow && trace.naturalStill() == 0 && trace.flowingCells() == 0;
        boolean rejected = !WaterBorrowRules.activeAccepted(trace.producedContact(), trace.unresolved(),
                trace.naturalSource());
        return new Survey(raining, wading, shore, rejected, shallowOnly, trace.aligned(), trace.flowingCells(),
                trace.fallHeight());
    }

    /** 未加载的格子只记为未加载，不读流体，避免把区块拉起来。自产水和临时静水都算自产。水源只认 isSource。 */
    private static WaterBorrowRules.Probe sample(ServerLevel level, int x, int y, int z) {
        BlockPos cell = new BlockPos(x, y, z);
        if (!flowReady(level, cell)) {
            return WaterBorrowRules.Probe.unloaded();
        }
        boolean produced = WorldWater.produced(level, cell);
        FluidState fluid = level.getFluidState(cell);
        if (!fluid.is(FluidTags.WATER)) {
            return produced
                    ? WaterBorrowRules.Probe.produced(0.0D, 0.0D, 0.0D)
                    : WaterBorrowRules.Probe.air();
        }
        Vec3 flow = fluid.getFlow(level, cell);
        return WaterBorrowRules.Probe.sampled(produced, fluid.isSource(), flow.x, flow.y, flow.z);
    }

    /** 流向会读本格、四邻和上下。任何一格没加载就整组不读。 */
    private static boolean flowReady(ServerLevel level, BlockPos cell) {
        return WaterBorrowRules.flowReady(
                WorldWater.loaded(level, cell),
                WorldWater.loaded(level, cell.north()),
                WorldWater.loaded(level, cell.east()),
                WorldWater.loaded(level, cell.south()),
                WorldWater.loaded(level, cell.west()),
                WorldWater.loaded(level, cell.above()),
                WorldWater.loaded(level, cell.below()));
    }

    private record Survey(boolean raining, boolean wading, boolean shore, boolean producedAnchor, boolean shallowOnly,
                          boolean aligned, int flowingCells, int fallHeight) {
    }
}
