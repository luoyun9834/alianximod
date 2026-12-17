package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/** 把已确认的命中面收成接触记录。缺少真实面或承托块时不派发。 */
public final class WorldContacts {
    /** 水面只沿当前路径向前看这么远，不扫后面的世界。 */
    public static final double WATER_REACH = 16.0D;

    /** 同一路径上谁先成为有效接触。实体和实心墙都先于它们后面的水。 */
    public enum Surface {
        NONE,
        ENTITY,
        SOLID,
        WATER
    }

    private WorldContacts() {
    }

    public static void dispatch(TechniqueHitEntity entity, ServerLevel level, BlockHitResult hit) {
        if (!WorldSources.contacts(entity, actualFace(hit))) {
            return;
        }
        ServerPlayer owner = entity.getCaster();
        Vec3 point = hit.getLocation();
        Direction face = hit.getDirection();
        if (level == null || owner == null || point == null || face == null || !level.isLoaded(hit.getBlockPos())) {
            return;
        }
        BlockPos struck = hit.getBlockPos();
        BlockPos support = support(level, hit);
        if (struck == null || support == null) {
            return;
        }
        entity.spendWorldContact();
        ReleaseDefinition definition = ReleaseRegistry.get(entity.getTechniqueId());
        Vec3 forward = entity.forward() == null ? new Vec3(0.0D, 0.0D, 1.0D) : entity.forward();
        BlockPos reported = definition.worldMineralContact() ? struck : support;
        WorldImpact impact = new WorldImpact(level, owner, reported, face, point, forward,
                WorldSources.manual(entity), WorldSources.member(entity), entity.getTechniqueId(),
                WorldSources.stage(entity.getTechniqueId()), seeded(entity));
        if (definition.worldHeatContact()) {
            WorldHeat.hit(impact);
        }
        if (definition.worldMineralContact()) {
            WorldMinerals.hit(impact);
        }
        if (definition.worldEarthContact()) {
            WorldEarth.hit(impact);
        }
    }

    /** 裁剪命中才算真实面。尺寸扫掠估出的面保持为假。 */
    public static boolean actualFace(BlockHitResult hit) {
        return hit != null && hit.getBlockPos() != null && hit.getDirection() != null && hit.getLocation() != null
                && !hit.isInside();
    }

    /** 碰撞结果里的承托块。这块没有碰撞时不改猜邻格。 */
    public static BlockPos support(ServerLevel level, BlockHitResult hit) {
        if (level == null || !actualFace(hit)) {
            return null;
        }
        BlockPos supporting = hit.getBlockPos();
        if (!level.isLoaded(supporting)) {
            return null;
        }
        return collides(level, supporting) ? supporting : null;
    }

    private static boolean collides(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state == null || state.isAir()) {
            return false;
        }
        VoxelShape shape = state.getCollisionShape(level, pos, CollisionContext.empty());
        return shape != null && !shape.isEmpty();
    }

    private static boolean seeded(TechniqueHitEntity entity) {
        return entity.inheritedSeedSow();
    }

    /** 陨岩先改地，普通触地仍在碰到面的当下派发。 */
    public static boolean waitsForTerrain(TechniqueHitEntity entity) {
        if (entity == null) {
            return false;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(entity.getTechniqueId());
        return definition != null && definition.worldContactAfterTerrain();
    }

    /** 裁剪到的向上面才是承托顶面。侧面和体素内部不算。 */
    public static boolean supportingTop(BlockHitResult hit) {
        return actualFace(hit) && hit.getDirection() == Direction.UP;
    }

    /** 同一次接触已经用掉时不再放行。 */
    public static boolean admitDeferredTop(BlockHitResult hit, boolean contactOpen) {
        return contactOpen && supportingTop(hit);
    }

    /** 改地之后只复核原来那一格的顶面。不沿飞行方向去猜下一格。 */
    public static void dispatchAfterTerrain(TechniqueHitEntity entity, ServerLevel level) {
        if (entity == null || !waitsForTerrain(entity) || level == null || !entity.worldContactOpen()) {
            if (entity != null) {
                entity.clearDeferredSupport();
            }
            return;
        }
        BlockHitResult original = entity.deferredSupport();
        entity.clearDeferredSupport();
        if (!supportingTop(original)) {
            return;
        }
        Vec3 start = supportProbeStart(original.getBlockPos(), original.getDirection(), original.getLocation());
        Vec3 end = supportProbeEnd(original.getBlockPos(), original.getDirection(), original.getLocation());
        if (start == null || end == null || start.distanceToSqr(end) < 1.0E-8D) {
            return;
        }
        if (!ContactOcclusion.loadedBetween(start, end, level::isLoaded)) {
            return;
        }
        BlockHitResult again = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, entity));
        if (again.getType() != HitResult.Type.BLOCK || !level.isLoaded(again.getBlockPos())
                || !sameRemainingTop(original.getBlockPos(), original.getDirection(), again.getBlockPos(),
                again.getDirection(), again.getLocation(), true, again.isInside())) {
            return;
        }
        dispatch(entity, level, again);
    }

    /** 零位移、有实体积的静止形状。光束和仍在飞的弹丸不走这里。 */
    public static boolean stationaryShape(boolean beam, double traveledSqr, double along, double across, double vertical) {
        return !beam && traveledSqr <= 1.0E-8D && along > 0.05D && across > 0.05D && vertical > 0.05D;
    }

    /** 寿命结束、已经碰到实体或这一发已用掉时，不再采脚下。 */
    public static boolean admitsStationary(boolean contactOpen, boolean entityHit, boolean lifetimeEnded) {
        return contactOpen && !entityHit && !lifetimeEnded;
    }

    /** 实体距离不大于墙和水时实体先中。非水流体不占水面名额。 */
    public static Surface firstSurface(double entitySqr, double solidSqr, double waterSqr, boolean waterFluid) {
        double entity = finiteDistance(entitySqr);
        double solid = finiteDistance(solidSqr);
        double water = waterFluid ? finiteDistance(waterSqr) : Double.POSITIVE_INFINITY;
        if (entity <= solid && entity <= water && entity < Double.POSITIVE_INFINITY) {
            return Surface.ENTITY;
        }
        if (solid <= water && solid < Double.POSITIVE_INFINITY) {
            return Surface.SOLID;
        }
        if (water < Double.POSITIVE_INFINITY) {
            return Surface.WATER;
        }
        return Surface.NONE;
    }

    /** 水面探测不得超过这一段有界距离。 */
    public static boolean withinWaterReach(double distanceSqr) {
        return Double.isFinite(distanceSqr) && distanceSqr >= 0.0D && distanceSqr <= WATER_REACH * WATER_REACH;
    }

    /** 从原顶面上方一点点开始，水平位置仍留在原格。侧面没有这段。 */
    public static Vec3 supportProbeStart(BlockPos pos, Direction face, Vec3 point) {
        if (!insideCellPlan(pos, point) || face != Direction.UP) {
            return null;
        }
        return new Vec3(clampCell(point.x, pos.getX()), pos.getY() + 1.0D + 0.05D, clampCell(point.z, pos.getZ()));
    }

    /** 探针停在原格底部之上，不进入下一格。 */
    public static Vec3 supportProbeEnd(BlockPos pos, Direction face, Vec3 point) {
        if (!insideCellPlan(pos, point) || face != Direction.UP) {
            return null;
        }
        return new Vec3(clampCell(point.x, pos.getX()), pos.getY() + 1.0E-3D, clampCell(point.z, pos.getZ()));
    }

    /** 改地后仍是原格、向上、并且落在这一格里的顶面。 */
    public static boolean sameRemainingTop(BlockPos originalPos, Direction originalFace, BlockPos afterPos,
                                           Direction afterFace, Vec3 afterPoint, boolean contactOpen, boolean inside) {
        if (!contactOpen || inside || originalFace != Direction.UP || afterFace != Direction.UP
                || originalPos == null || afterPos == null || !originalPos.equals(afterPos) || afterPoint == null) {
            return false;
        }
        return afterPoint.x >= originalPos.getX() && afterPoint.x < originalPos.getX() + 1.0D
                && afterPoint.y >= originalPos.getY() && afterPoint.y <= originalPos.getY() + 1.0D
                && afterPoint.z >= originalPos.getZ() && afterPoint.z < originalPos.getZ() + 1.0D;
    }

    /** 静止体积的外接盒。只覆盖这一份实体积，不按术式号放大。 */
    public static AABB stationaryBounds(Vec3 center, Vec3 forward, double along, double across, double vertical) {
        if (center == null || along <= 0.05D || across <= 0.05D || vertical <= 0.05D) {
            return null;
        }
        Vec3 flat = flatForward(forward);
        Vec3 right = new Vec3(flat.z, 0.0D, -flat.x);
        double halfAlong = along * 0.5D;
        double halfAcross = across * 0.5D;
        double halfUp = vertical * 0.5D;
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        for (int forwardSign = -1; forwardSign <= 1; forwardSign += 2) {
            for (int rightSign = -1; rightSign <= 1; rightSign += 2) {
                for (int upSign = -1; upSign <= 1; upSign += 2) {
                    double x = center.x + flat.x * halfAlong * forwardSign + right.x * halfAcross * rightSign;
                    double y = center.y + halfUp * upSign;
                    double z = center.z + flat.z * halfAlong * forwardSign + right.z * halfAcross * rightSign;
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    minZ = Math.min(minZ, z);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                    maxZ = Math.max(maxZ, z);
                }
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * 体积和一格碰撞盒的真实交叉。中心在格内时保留 inside，不把它伪装成外表面。
     * 未加载或没有正体积交叉时为空。
     */
    public static BlockHitResult volumeContact(Vec3 center, Vec3 forward, double along, double across, double vertical,
                                               AABB block, BlockPos pos, boolean loaded) {
        if (!loaded || center == null || block == null || pos == null) {
            return null;
        }
        Vec3 flat = flatForward(forward);
        Vec3 right = new Vec3(flat.z, 0.0D, -flat.x);
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
        Vec3[] axes = new Vec3[] {new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1), flat, right, up,
                flat.cross(new Vec3(1, 0, 0)), flat.cross(new Vec3(0, 1, 0)), flat.cross(new Vec3(0, 0, 1)),
                right.cross(new Vec3(1, 0, 0)), right.cross(new Vec3(0, 1, 0)), right.cross(new Vec3(0, 0, 1)),
                up.cross(new Vec3(1, 0, 0)), up.cross(new Vec3(0, 0, 1))};
        double best = Double.POSITIVE_INFINITY;
        Vec3 bestAxis = null;
        for (Vec3 axis : axes) {
            if (axis == null || axis.lengthSqr() < 1.0E-8D) {
                continue;
            }
            double overlap = overlapOn(axis, center, flat, right, along * 0.5D, across * 0.5D, vertical * 0.5D, block);
            if (overlap <= 1.0E-4D) {
                return null;
            }
            if (overlap < best) {
                best = overlap;
                bestAxis = axis.normalize();
            }
        }
        if (bestAxis == null) {
            return null;
        }
        boolean inside = block.contains(center.x, center.y, center.z);
        Direction face = exteriorFace(bestAxis, center, block.getCenter());
        return new BlockHitResult(facePoint(block, face, center), face, pos, inside);
    }

    /** 取最近的外表面。中心已经埋进某格，或被更近的实心挡住时，不再取后面的面。 */
    public static BlockHitResult nearestVisible(Vec3 center, List<BlockHitResult> hits, List<AABB> boxes) {
        if (center == null || hits == null || boxes == null || hits.size() != boxes.size()) {
            return null;
        }
        for (BlockHitResult hit : hits) {
            if (hit != null && hit.isInside()) {
                return null;
            }
        }
        int chosen = -1;
        double best = Double.POSITIVE_INFINITY;
        for (int index = 0; index < hits.size(); index++) {
            BlockHitResult hit = hits.get(index);
            if (!actualFace(hit)) {
                continue;
            }
            double distance = center.distanceToSqr(hit.getLocation());
            if (distance >= best || hidden(center, hit.getLocation(), boxes, index)) {
                continue;
            }
            best = distance;
            chosen = index;
        }
        return chosen < 0 ? null : hits.get(chosen);
    }

    /** 静止体积只采实际交叉。火系再在同一体积高度内看一次水面。 */
    public static void sampleStationary(TechniqueHitEntity entity, ServerLevel level, boolean lifetimeEnded) {
        if (entity == null || level == null || entity.position() == null) {
            return;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(entity.getTechniqueId());
        if (definition == null || !definition.volumeContact()) {
            return;
        }
        if (!admitsStationary(entity.worldContactOpen(), entity.struckLiving(), lifetimeEnded)) {
            return;
        }
        Vec3 center = entity.position();
        Vec3 forward = entity.forward();
        double along = entity.length();
        double across = entity.width();
        double vertical = entity.height();
        AABB bounds = stationaryBounds(center, forward, along, across, vertical);
        if (bounds == null) {
            return;
        }
        if (!ContactOcclusion.loadedVolume(bounds, level::isLoaded)) {
            return;
        }
        List<BlockHitResult> hits = new ArrayList<>();
        List<AABB> boxes = new ArrayList<>();
        for (VoxelShape shape : level.getBlockCollisions(entity, bounds)) {
            if (shape == null || shape.isEmpty()) {
                continue;
            }
            for (AABB box : shape.toAabbs()) {
                if (box == null) {
                    continue;
                }
                BlockPos pos = BlockPos.containing(box.getCenter());
                BlockHitResult hit = volumeContact(center, forward, along, across, vertical, box, pos, level.isLoaded(pos));
                if (hit == null) {
                    continue;
                }
                hits.add(hit);
                boxes.add(box);
            }
        }
        BlockHitResult solid = nearestVisible(center, hits, boxes);
        boolean heat = definition.worldHeatContact();
        BlockHitResult water = null;
        if (heat) {
            Vec3 probeStart = ContactOcclusion.waterProbeStart(center);
            Vec3 probeEnd = ContactOcclusion.waterProbeEnd(center, bounds);
            BlockHitResult candidate = clipWater(level, probeStart, probeEnd, entity);
            if (candidate != null && ContactOcclusion.reachesWater(center, candidate.getLocation(), boxes,
                    ContactOcclusion.loadedBetween(center, candidate.getLocation(), level::isLoaded))) {
                water = candidate;
            }
        }
        Surface choice = heat
                ? firstSurface(Double.POSITIVE_INFINITY, surfaceDistance(center, solid), surfaceDistance(center, water), water != null)
                : Surface.SOLID;
        if (choice == Surface.WATER) {
            remember(entity, water);
            dispatchHeat(entity, level, water);
            return;
        }
        if (!actualFace(solid)) {
            return;
        }
        remember(entity, solid);
        if (waitsForTerrain(entity) && supportingTop(solid)) {
            entity.keepDeferredSupport(solid);
            return;
        }
        dispatch(entity, level, solid);
    }

    /** 聚焦期间拍间只核对是否仍瞄准原面，不派发、不加拍。 */
    public static void focusBeam(TechniqueHitEntity entity, ServerLevel level, Vec3 start, Vec3 end,
                                 HeatPlans.Focus focus, int interval) {
        if (!WorldSources.manual(entity) || !ContactOcclusion.loadedBetween(start, end,
                block -> level.isInWorldBounds(block) && level.getWorldBorder().isWithinBounds(block)
                        && level.isLoaded(block))) {
            focus.reset();
            return;
        }
        BlockHitResult hit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, entity));
        if (hit.getType() != HitResult.Type.BLOCK || !actualFace(hit)
                || !level.isLoaded(hit.getBlockPos()) || start.distanceToSqr(hit.getLocation()) > start.distanceToSqr(end)
                || entity.measureOcclusion(level, start, end) <= surfaceDistance(start, hit)) {
            focus.reset();
            return;
        }
        if (!entity.worldContactOpen()) {
            if (!supportingTop(hit) || !HeatRuntime.keepsFocus(level, entity.getCaster(), hit.getBlockPos(),
                    WorldSources.member(entity), focus)) focus.reset();
            return;
        }
        if (!level.getFluidState(hit.getBlockPos()).isEmpty()) {
            focus.reset();
            dispatchHeat(entity, level, hit);
            return;
        }
        if (!supportingTop(hit) || support(level, hit) == null || interval <= 0) {
            focus.reset();
            dispatch(entity, level, hit);
            return;
        }
        entity.spendWorldContact();
        WorldHeat.hit(new WorldImpact(level, entity.getCaster(), hit.getBlockPos(), hit.getDirection(),
                hit.getLocation(), entity.forward(), true, WorldSources.member(entity), entity.getTechniqueId(),
                WorldSources.stage(entity.getTechniqueId()), seeded(entity)), focus, interval);
    }

    /** 移动路径上的世界接触。不改弹道是否停下，只决定派发哪一面。 */
    public static void releaseAlong(TechniqueHitEntity entity, ServerLevel level, Vec3 from, Vec3 to, BlockHitResult solid) {
        if (entity == null || level == null) {
            return;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(entity.getTechniqueId());
        boolean heat = definition != null && definition.worldHeatContact();
        boolean declared = definition != null && definition.volumeContact();
        if (!declared || !entity.worldContactOpen()) {
            return;
        }
        BlockHitResult water = heat ? clipWater(level, from, to, entity) : null;
        Surface choice = ContactOcclusion.choose(true, true, heat, entity.measureOcclusion(level, from, to),
                surfaceDistance(from, solid), surfaceDistance(from, water), water != null);
        if (ContactOcclusion.sealOnEntity(choice, entity.sealsBehindEntity())) {
            entity.spendWorldContact();
            return;
        }
        if (choice == Surface.WATER) {
            remember(entity, water);
            dispatchHeat(entity, level, water);
            return;
        }
        if (choice == Surface.SOLID) {
            releaseSolid(entity, level, solid);
        }
    }

    /** 真实水面只进热地。水没有碰撞体时仍以水格本身为落点。 */
    public static void dispatchHeat(TechniqueHitEntity entity, ServerLevel level, BlockHitResult hit) {
        if (!WorldSources.contacts(entity, actualFace(hit))) {
            return;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(entity.getTechniqueId());
        if (definition == null || !definition.worldHeatContact() || level == null || !level.isLoaded(hit.getBlockPos())) {
            return;
        }
        FluidState fluid = level.getFluidState(hit.getBlockPos());
        if (fluid == null || !fluid.is(FluidTags.WATER)) {
            return;
        }
        ServerPlayer owner = entity.getCaster();
        Vec3 point = hit.getLocation();
        Direction face = hit.getDirection();
        if (owner == null || point == null || face == null) {
            return;
        }
        entity.spendWorldContact();
        Vec3 forward = entity.forward() == null ? new Vec3(0.0D, 0.0D, 1.0D) : entity.forward();
        WorldHeat.hit(new WorldImpact(level, owner, hit.getBlockPos(), face, point, forward,
                WorldSources.manual(entity), WorldSources.member(entity), entity.getTechniqueId(),
                WorldSources.stage(entity.getTechniqueId()), seeded(entity)));
    }

    private static void releaseSolid(TechniqueHitEntity entity, ServerLevel level, BlockHitResult solid) {
        if (!actualFace(solid)) {
            return;
        }
        if (waitsForTerrain(entity) && supportingTop(solid)) {
            entity.keepDeferredSupport(solid);
            return;
        }
        if (!waitsForTerrain(entity)) {
            dispatch(entity, level, solid);
        }
    }

    private static BlockHitResult clipWater(ServerLevel level, Vec3 from, Vec3 to, TechniqueHitEntity entity) {
        if (level == null || from == null || to == null) {
            return null;
        }
        Vec3 travel = to.subtract(from);
        double span = travel.lengthSqr();
        if (span < 1.0E-8D) {
            return null;
        }
        Vec3 limited = span <= WATER_REACH * WATER_REACH ? to : from.add(travel.normalize().scale(WATER_REACH));
        if (from.distanceToSqr(limited) < 1.0E-8D) {
            return null;
        }
        if (!ContactOcclusion.loadedBetween(from, limited, level::isLoaded)) {
            return null;
        }
        BlockHitResult hit = level.clip(new ClipContext(from, limited, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.WATER, entity));
        if (hit.getType() != HitResult.Type.BLOCK || !actualFace(hit) || !level.isLoaded(hit.getBlockPos())
                || !withinWaterReach(from.distanceToSqr(hit.getLocation()))) {
            return null;
        }
        FluidState fluid = level.getFluidState(hit.getBlockPos());
        if (fluid == null || !fluid.is(FluidTags.WATER)) {
            return null;
        }
        return hit;
    }

    private static double surfaceDistance(Vec3 from, BlockHitResult hit) {
        if (from == null || hit == null || hit.getLocation() == null) {
            return Double.POSITIVE_INFINITY;
        }
        if (hit.isInside()) {
            return 0.0D;
        }
        if (!actualFace(hit)) {
            return Double.POSITIVE_INFINITY;
        }
        return from.distanceToSqr(hit.getLocation());
    }

    private static double finiteDistance(double distanceSqr) {
        if (!Double.isFinite(distanceSqr) || distanceSqr < 0.0D) {
            return Double.POSITIVE_INFINITY;
        }
        return distanceSqr;
    }

    private static boolean hidden(Vec3 from, Vec3 to, List<AABB> boxes, int self) {
        for (int index = 0; index < boxes.size(); index++) {
            if (index == self) {
                continue;
            }
            if (blocksBefore(from, to, boxes.get(index))) {
                return true;
            }
        }
        return false;
    }

    private static boolean blocksBefore(Vec3 from, Vec3 to, AABB blocker) {
        if (from == null || to == null || blocker == null) {
            return false;
        }
        if (blocker.contains(from.x, from.y, from.z)) {
            return true;
        }
        java.util.Optional<Vec3> hit = blocker.clip(from, to);
        if (hit.isEmpty()) {
            return false;
        }
        return from.distanceToSqr(hit.get()) + 1.0E-6D < from.distanceToSqr(to);
    }

    private static double overlapOn(Vec3 axis, Vec3 center, Vec3 flat, Vec3 right, double halfAlong, double halfAcross,
                                    double halfUp, AABB block) {
        Vec3 unit = axis.normalize();
        double radius = Math.abs(flat.dot(unit)) * halfAlong + Math.abs(right.dot(unit)) * halfAcross
                + Math.abs(unit.y) * halfUp;
        Vec3 blockCenter = block.getCenter();
        double blockRadius = Math.abs(unit.x) * (block.maxX - block.minX) * 0.5D
                + Math.abs(unit.y) * (block.maxY - block.minY) * 0.5D
                + Math.abs(unit.z) * (block.maxZ - block.minZ) * 0.5D;
        double distance = Math.abs(center.dot(unit) - blockCenter.dot(unit));
        return radius + blockRadius - distance;
    }

    private static Direction exteriorFace(Vec3 axis, Vec3 center, Vec3 blockCenter) {
        Vec3 normal = axis.normalize();
        if (center.subtract(blockCenter).dot(normal) < 0.0D) {
            normal = normal.scale(-1.0D);
        }
        double ax = Math.abs(normal.x);
        double ay = Math.abs(normal.y);
        double az = Math.abs(normal.z);
        if (ay > ax + 1.0E-6D && ay > az + 1.0E-6D) {
            return normal.y >= 0.0D ? Direction.UP : Direction.DOWN;
        }
        if (ax >= az) {
            return normal.x >= 0.0D ? Direction.EAST : Direction.WEST;
        }
        return normal.z >= 0.0D ? Direction.SOUTH : Direction.NORTH;
    }

    private static Vec3 facePoint(AABB block, Direction face, Vec3 center) {
        double x = clamp(center.x, block.minX, block.maxX);
        double y = clamp(center.y, block.minY, block.maxY);
        double z = clamp(center.z, block.minZ, block.maxZ);
        return switch (face) {
            case UP -> new Vec3(x, block.maxY, z);
            case DOWN -> new Vec3(x, block.minY, z);
            case EAST -> new Vec3(block.maxX, y, z);
            case WEST -> new Vec3(block.minX, y, z);
            case SOUTH -> new Vec3(x, y, block.maxZ);
            case NORTH -> new Vec3(x, y, block.minZ);
        };
    }

    private static void remember(TechniqueHitEntity entity, BlockHitResult hit) {
        if (entity == null || hit == null || hit.getLocation() == null || hit.getDirection() == null) {
            return;
        }
        Direction face = hit.getDirection();
        entity.rememberContact(hit.getLocation(), new Vec3(face.getStepX(), face.getStepY(), face.getStepZ()));
    }

    private static boolean insideCellPlan(BlockPos pos, Vec3 point) {
        return pos != null && point != null && Double.isFinite(point.x) && Double.isFinite(point.z);
    }

    private static double clampCell(double value, int cell) {
        return clamp(value, cell + 1.0E-3D, cell + 1.0D - 1.0E-3D);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static Vec3 flatForward(Vec3 forward) {
        Vec3 source = forward == null ? new Vec3(0.0D, 0.0D, 1.0D) : forward;
        double length = Math.sqrt(source.x * source.x + source.z * source.z);
        if (length < 1.0E-4D) {
            return new Vec3(0.0D, 0.0D, 1.0D);
        }
        return new Vec3(source.x / length, 0.0D, source.z / length);
    }
}
