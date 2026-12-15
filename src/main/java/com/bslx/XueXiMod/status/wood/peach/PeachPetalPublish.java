package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.status.wood.resource.CreateResult;
import com.bslx.XueXiMod.status.wood.resource.FlowerKind;
import com.bslx.XueXiMod.status.wood.resource.FragmentHandle;
import com.bslx.XueXiMod.status.wood.resource.GroundLotSpec;
import com.bslx.XueXiMod.status.wood.resource.ProductionTicket;
import com.bslx.XueXiMod.status.wood.resource.RemovalReason;
import com.bslx.XueXiMod.status.wood.resource.ResourceOrigin;
import com.bslx.XueXiMod.status.wood.resource.WoodLimits;
import com.bslx.XueXiMod.status.wood.resource.WoodResourceService;
import com.bslx.XueXiMod.network.PeachSnapVisualPacket;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 桃花落英只从已确认的地面坐标入账。强化来源的潜力固定为 0。 */
public final class PeachPetalPublish {
    private static final Logger LOGGER = LogUtils.getLogger();

    private PeachPetalPublish() {
    }

    public static boolean publish(ServerPlayer caster, ServerLevel level, List<Vec3> spots,
                                  int pieces, int lifeTicks, ResourceOrigin origin, int potentialEach) {
        return publish(caster, level, spots, identicalPieces(spots, pieces), lifeTicks, origin, potentialEach);
    }

    /** 同一批的各份可以有不同片数。整批共用一次发布，容量不足时不留下半批。 */
    public static boolean publish(ServerPlayer caster, ServerLevel level, List<Vec3> spots,
                                  List<Integer> pieces, int lifeTicks, ResourceOrigin origin, int potentialEach) {
        CreateResult result = publishLots(caster, level, spots, pieces, lifeTicks, origin, potentialEach);
        if (result == null || !result.accepted()) {
            return false;
        }
        PeachBranchRuntime.syncPublished(caster, result.fragments());
        return true;
    }

    /** Sends the snap visual only after the fallen lots are accepted. */
    public static boolean publishSnap(ServerPlayer caster, ServerLevel level, LivingEntity target, Vec3 spot,
                                      int lots, int pieces) {
        if (spot == null || lots <= 0) {
            return false;
        }
        CreateResult result = publishLots(caster, level, Collections.nCopies(lots, spot), pieces,
                PeachCastBalance.DEFAULT_FALLEN_LIFE, ResourceOrigin.NORMAL_BLOOM, WoodLimits.UNITS_PER_DEGREE / 4);
        if (result == null || !result.accepted()) {
            return false;
        }
        PeachBranchRuntime.syncPublished(caster, result.fragments());
        PeachSnapVisualPacket.send(caster, target, spot, result.fragments());
        return true;
    }

    /** 只入账，不登记枝芽。调用方在岁华也提交成功后再同步。 */
    static CreateResult publishLots(ServerPlayer caster, ServerLevel level, List<Vec3> spots,
                                    int pieces, int lifeTicks, ResourceOrigin origin, int potentialEach) {
        return publishLots(caster, level, spots, identicalPieces(spots, pieces), lifeTicks, origin, potentialEach);
    }

    private static List<Integer> identicalPieces(List<Vec3> spots, int pieces) {
        return Collections.nCopies(spots == null ? 0 : spots.size(), pieces);
    }

    private static CreateResult publishLots(ServerPlayer caster, ServerLevel level, List<Vec3> spots,
                                            List<Integer> pieces, int lifeTicks, ResourceOrigin origin, int potentialEach) {
        if (caster == null || level == null || spots == null || spots.isEmpty() || lifeTicks <= 0
                || pieces == null || pieces.size() != spots.size()
                || pieces.stream().anyMatch(count -> count == null || count <= 0)) {
            return CreateResult.rejected(com.bslx.XueXiMod.status.wood.resource.WoodReject.VALIDATION);
        }
        ProductionTicket ticket = WoodResourceService.beginProduction(caster, origin);
        if (ticket == null) {
            return CreateResult.rejected(com.bslx.XueXiMod.status.wood.resource.WoodReject.TICKET);
        }
        int eachPotential = origin == ResourceOrigin.NORMAL_BLOOM ? Math.max(0, potentialEach) : 0;
        if (origin == ResourceOrigin.NORMAL_BLOOM) {
            long total = (long) eachPotential * spots.size();
            if (total > WoodLimits.BATCH_POTENTIAL) {
                eachPotential = spots.isEmpty() ? 0 : WoodLimits.BATCH_POTENTIAL / spots.size();
            }
        }
        List<GroundLotSpec> specs = new ArrayList<>();
        for (int index = 0; index < spots.size(); index++) {
            specs.add(new GroundLotSpec(FlowerKind.PEACH, 1, eachPotential, lifeTicks,
                    level.dimension(), spots.get(index), pieces.get(index)));
        }
        CreateResult result = WoodResourceService.publish(ticket, specs);
        if (!result.accepted()) {
            LOGGER.warn("桃花落英未入账：{}", result.reject());
        }
        return result;
    }

    static void rollback(ServerPlayer caster, CreateResult result) {
        if (caster == null || result == null || result.fragments() == null) {
            return;
        }
        for (FragmentHandle handle : result.fragments()) {
            if (handle != null) {
                WoodResourceService.discard(caster, handle, RemovalReason.EXTERNAL);
            }
        }
    }

    /**
     * 只核对原落点自身的碰撞顶面，不向下另找新地面。
     * 点落在方块上沿时只回看正下方那一格。
     */
    public static Vec3 landing(ServerLevel level, Vec3 wanted, Vec3 fallback) {
        Vec3 supported = supportedSurface(level, wanted);
        if (supported != null) {
            return supported;
        }
        if (fallback == null || wanted == null
                || fallback.distanceToSqr(wanted) <= 1.0E-8d) {
            return null;
        }
        return landing(level, fallback, null);
    }

    private static Vec3 supportedSurface(ServerLevel level, Vec3 spot) {
        if (level == null || spot == null || !Double.isFinite(spot.x) || !Double.isFinite(spot.y)
                || !Double.isFinite(spot.z)) {
            return null;
        }
        BlockPos position = BlockPos.containing(spot);
        if (!level.hasChunkAt(position)) {
            return null;
        }
        Vec3 here = PeachBranchRuntime.surfaceAt(level, position, spot.x, spot.z);
        if (restsOn(here, spot)) {
            return new Vec3(spot.x, here.y, spot.z);
        }
        BlockPos below = position.below();
        if (!level.hasChunkAt(below)) {
            return null;
        }
        Vec3 under = PeachBranchRuntime.surfaceAt(level, below, spot.x, spot.z);
        if (!restsOn(under, spot)) {
            return null;
        }
        return new Vec3(spot.x, under.y, spot.z);
    }

    private static boolean restsOn(Vec3 surface, Vec3 spot) {
        return surface != null && Math.abs(surface.y - spot.y) <= 0.25d;
    }

    public static boolean supported(ServerLevel level, List<Vec3> spots) {
        if (level == null || spots == null || spots.isEmpty()) {
            return false;
        }
        for (Vec3 spot : spots) {
            if (spot == null || landing(level, spot, null) == null) {
                return false;
            }
        }
        return true;
    }
}
