package com.bslx.XueXiMod.shu.technique.release.barrier;

import com.bslx.XueXiMod.shu.technique.release.contact.ContactPolicy;
import com.bslx.XueXiMod.status.WetnessState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** 玩家水幕的推进、遮挡停驻、幕速推挤和浸没。不改道长水幕，也不破坏方块。 */
public final class CurtainMotion {
    public static final int IMMERSION_INTERVAL_TICKS = 10;
    private static final double SLICE_BLOCKS = 0.05D;
    private static final double AHEAD_PROBE_BLOCKS = 1.0E-3D;

    private CurtainMotion() {
    }

    /** 推进一拍。已经停驻时只维持浸没。 */
    public static void tick(BarrierBody body) {
        if (body == null || !body.advances() || body.level().isClientSide()) {
            return;
        }
        if (!(body.level() instanceof ServerLevel level) || body.wall() == null) {
            return;
        }
        if (body.advanceParked()) {
            soak(level, body);
            return;
        }
        double speed = BarrierDefinition.advanceSpeed();
        double limit = BarrierDefinition.advanceDistance();
        double stopRatio = BarrierDefinition.occlusionStopRatio();
        double remaining = limit - body.traveledBlocks();
        AABB current = body.wall().box();
        if (remaining <= 1.0E-4D || occlusionRatio(level, body, current) > stopRatio) {
            body.parkAdvance();
            soak(level, body);
            return;
        }
        double budget = Math.min(speed, remaining);
        double consumed = 0.0D;
        while (consumed + 1.0E-6D < budget) {
            double portion = Math.min(SLICE_BLOCKS, budget - consumed);
            AABB candidate = current.move(body.forwardX() * (consumed + portion), 0.0D, body.forwardZ() * (consumed + portion));
            if (!insideWorld(level, candidate) || occlusionRatio(level, body, candidate) > stopRatio) {
                break;
            }
            consumed += portion;
        }
        if (consumed <= 1.0E-6D) {
            body.parkAdvance();
            soak(level, body);
            return;
        }
        body.moveCurtain(current.move(body.forwardX() * consumed, 0.0D, body.forwardZ() * consumed));
        body.addTraveled(consumed);
        if (body.traveledBlocks() >= limit - 1.0E-4D || consumed + 1.0E-4D < budget) {
            body.parkAdvance();
        }
        push(level, body, consumed);
        soak(level, body);
    }

    /** 目标是否正被某面玩家水幕夹住浸没。施术者和可通行的同伴不算。 */
    public static boolean immerses(LivingEntity target) {
        if (target == null || !target.isAlive() || target.level().isClientSide()) {
            return false;
        }
        for (BarrierBody body : BarrierService.active()) {
            if (!body.advances() || body.level() != target.level() || !body.active()) {
                continue;
            }
            if (heldAgainstBlock(body, target)) {
                return true;
            }
        }
        return false;
    }

    /** 已经连续浸没到结算前一刻时停止回气，避免这一笔扣氧被原版补回。短于该时间的擦过不拦截。 */
    public static boolean suppressesRefill(LivingEntity target) {
        if (target == null || !target.isAlive() || target.level().isClientSide()) {
            return false;
        }
        int started = IMMERSION_INTERVAL_TICKS - 1;
        if (started < 1) {
            started = 1;
        }
        for (BarrierBody body : BarrierService.active()) {
            if (!body.advances() || body.level() != target.level() || !body.active() || body.wall() == null) {
                continue;
            }
            if (!heldAgainstBlock(body, target)) {
                continue;
            }
            if (body.immersionTicks(target.getUUID()) >= started) {
                return true;
            }
        }
        return false;
    }

    private static void push(ServerLevel level, BarrierBody body, double step) {
        if (step <= 1.0E-6D) {
            return;
        }
        UUID ownerId = body.ownerId();
        AABB curtain = body.wall().box();
        Vec3 motion = new Vec3(body.forwardX() * step, 0.0D, body.forwardZ() * step);
        HashSet<Integer> pushed = new HashSet<>();
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, curtain.inflate(0.25D), Entity::isAlive)) {
            Entity root = living.getRootVehicle();
            if (!(root instanceof LivingEntity creature) || !pushed.add(creature.getId())) {
                continue;
            }
            if (ownerId != null && ownerId.equals(creature.getUUID())) {
                continue;
            }
            if (ContactPolicy.mayBodyPass(ownerId, creature) || !creature.getBoundingBox().intersects(curtain)) {
                continue;
            }
            creature.move(MoverType.PISTON, motion);
        }
    }

    private static void soak(ServerLevel level, BarrierBody body) {
        AABB curtain = body.wall().box();
        HashSet<UUID> present = new HashSet<>();
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, curtain, Entity::isAlive)) {
            if (!heldAgainstBlock(body, living)) {
                continue;
            }
            UUID targetId = living.getUUID();
            present.add(targetId);
            int exposed = body.immersionTicks(targetId) + 1;
            body.setImmersionTicks(targetId, exposed);
            if (exposed % IMMERSION_INTERVAL_TICKS == 0) {
                applyImmersion(living);
            }
        }
        body.retainImmersion(present);
    }

    /** 推挤后仍与幕体相交，并且沿前进方向的下一步被方块挡住。施术者不算。 */
    private static boolean heldAgainstBlock(BarrierBody body, LivingEntity living) {
        if (body == null || living == null || !living.isAlive() || body.wall() == null) {
            return false;
        }
        if (!living.getBoundingBox().intersects(body.wall().box())) {
            return false;
        }
        if (!ContactPolicy.mayContactAffect(body.ownerId(), living)) {
            return false;
        }
        return forwardBlocked(living, body.forwardX(), body.forwardZ());
    }

    /**
     * 前方无路：把碰撞盒沿水幕前进方向探出一小步，方块碰撞让这一步变短。
     * 不移动、不瞬移目标，也不把幕体自身当成墙。能上台阶跨过的算有路。
     */
    private static boolean forwardBlocked(LivingEntity living, double forwardX, double forwardZ) {
        Vec3 wanted = new Vec3(forwardX * AHEAD_PROBE_BLOCKS, 0.0D, forwardZ * AHEAD_PROBE_BLOCKS);
        if (wanted.lengthSqr() <= 1.0E-12D) {
            return false;
        }
        AABB bodyBox = living.getBoundingBox();
        Vec3 direct = limitByBlocks(living, wanted, bodyBox);
        if (direct.horizontalDistanceSqr() + 1.0E-12D >= wanted.horizontalDistanceSqr()) {
            return false;
        }
        float stepHeight = living.getStepHeight();
        if (stepHeight <= 0.0F || !living.onGround()) {
            return true;
        }
        Vec3 raisedForward = limitByBlocks(living, new Vec3(wanted.x, stepHeight, wanted.z), bodyBox);
        Vec3 raisedOnly = limitByBlocks(
                living,
                new Vec3(0.0D, stepHeight, 0.0D),
                bodyBox.expandTowards(wanted.x, 0.0D, wanted.z));
        if (raisedOnly.y < stepHeight) {
            Vec3 forwardAfterRaise = limitByBlocks(
                    living,
                    new Vec3(wanted.x, 0.0D, wanted.z),
                    bodyBox.move(raisedOnly)).add(raisedOnly);
            if (forwardAfterRaise.horizontalDistanceSqr() > raisedForward.horizontalDistanceSqr()) {
                raisedForward = forwardAfterRaise;
            }
        }
        double bestDistance = direct.horizontalDistanceSqr();
        if (raisedForward.horizontalDistanceSqr() > bestDistance) {
            bestDistance = raisedForward.horizontalDistanceSqr();
        }
        return bestDistance + 1.0E-12D < wanted.horizontalDistanceSqr();
    }

    /** 只用方块碰撞缩短位移。不计入生物、幕体和世界边界。 */
    private static Vec3 limitByBlocks(LivingEntity living, Vec3 travel, AABB bodyBox) {
        if (travel.lengthSqr() <= 1.0E-12D) {
            return travel;
        }
        AABB sweptBox = bodyBox.expandTowards(travel);
        ArrayList<VoxelShape> blockShapes = new ArrayList<>();
        for (VoxelShape blockShape : living.level().getBlockCollisions(living, sweptBox)) {
            if (blockShape != null && !blockShape.isEmpty()) {
                blockShapes.add(blockShape);
            }
        }
        if (blockShapes.isEmpty()) {
            return travel;
        }
        double motionX = travel.x;
        double motionY = travel.y;
        double motionZ = travel.z;
        if (motionY != 0.0D) {
            motionY = Shapes.collide(Direction.Axis.Y, bodyBox, blockShapes, motionY);
            if (motionY != 0.0D) {
                bodyBox = bodyBox.move(0.0D, motionY, 0.0D);
            }
        }
        boolean alongZFirst = Math.abs(motionX) < Math.abs(motionZ);
        if (alongZFirst && motionZ != 0.0D) {
            motionZ = Shapes.collide(Direction.Axis.Z, bodyBox, blockShapes, motionZ);
            if (motionZ != 0.0D) {
                bodyBox = bodyBox.move(0.0D, 0.0D, motionZ);
            }
        }
        if (motionX != 0.0D) {
            motionX = Shapes.collide(Direction.Axis.X, bodyBox, blockShapes, motionX);
            if (!alongZFirst && motionX != 0.0D) {
                bodyBox = bodyBox.move(motionX, 0.0D, 0.0D);
            }
        }
        if (!alongZFirst && motionZ != 0.0D) {
            motionZ = Shapes.collide(Direction.Axis.Z, bodyBox, blockShapes, motionZ);
        }
        return new Vec3(motionX, motionY, motionZ);
    }

    private static void applyImmersion(LivingEntity target) {
        int wetness = BarrierDefinition.immersionWetness();
        if (wetness > 0) {
            WetnessState.grant(target, wetness);
        }
        if (WetnessState.tierOf(WetnessState.read(target)) >= 4) {
            return;
        }
        int loss = BarrierDefinition.immersionAirLoss();
        int air = target.getAirSupply();
        if (loss <= 0 || air <= 1) {
            return;
        }
        int nextAir = air - loss;
        if (nextAir < 1) {
            nextAir = 1;
        }
        target.setAirSupply(nextAir);
    }

    private static boolean insideWorld(ServerLevel level, AABB curtain) {
        double centerX = (curtain.minX + curtain.maxX) * 0.5D;
        double centerY = (curtain.minY + curtain.maxY) * 0.5D;
        double centerZ = (curtain.minZ + curtain.maxZ) * 0.5D;
        if (centerY < level.getMinBuildHeight() || centerY >= level.getMaxBuildHeight()) {
            return false;
        }
        BlockPos column = BlockPos.containing(centerX, centerY, centerZ);
        return level.isLoaded(column) && level.getWorldBorder().isWithinBounds(column);
    }

    /** 碰撞形状投影到幕面后的并集面积，除以幕面面积。脚下地板不计入。 */
    private static double occlusionRatio(ServerLevel level, BarrierBody body, AABB curtain) {
        boolean thinAlongX = Math.abs(body.forwardX()) >= Math.abs(body.forwardZ());
        double faceAcross = thinAlongX ? curtain.maxZ - curtain.minZ : curtain.maxX - curtain.minX;
        double faceHeight = curtain.maxY - curtain.minY;
        double faceArea = faceAcross * faceHeight;
        if (faceArea <= 1.0E-6D) {
            return 0.0D;
        }
        double faceStart = thinAlongX ? curtain.minZ : curtain.minX;
        double faceEnd = thinAlongX ? curtain.maxZ : curtain.maxX;
        double floorTop = curtain.minY + 1.0E-4D;
        ArrayList<FaceSpan> faces = new ArrayList<>();
        for (VoxelShape shape : level.getBlockCollisions(null, curtain)) {
            if (shape == null || shape.isEmpty()) {
                continue;
            }
            for (AABB blockBox : shape.toAabbs()) {
                if (blockBox == null || blockBox.maxY <= floorTop) {
                    continue;
                }
                double acrossStart = thinAlongX ? blockBox.minZ : blockBox.minX;
                double acrossEnd = thinAlongX ? blockBox.maxZ : blockBox.maxX;
                double clippedAcrossStart = Math.max(acrossStart, faceStart);
                double clippedAcrossEnd = Math.min(acrossEnd, faceEnd);
                double clippedVerticalStart = Math.max(blockBox.minY, curtain.minY);
                double clippedVerticalEnd = Math.min(blockBox.maxY, curtain.maxY);
                if (clippedAcrossEnd - clippedAcrossStart <= 1.0E-6D
                        || clippedVerticalEnd - clippedVerticalStart <= 1.0E-6D) {
                    continue;
                }
                faces.add(new FaceSpan(clippedAcrossStart, clippedAcrossEnd, clippedVerticalStart, clippedVerticalEnd));
            }
        }
        return unionArea(faces) / faceArea;
    }

    private static double unionArea(List<FaceSpan> faces) {
        if (faces.isEmpty()) {
            return 0.0D;
        }
        ArrayList<Double> edges = new ArrayList<>();
        for (FaceSpan face : faces) {
            edges.add(face.acrossStart());
            edges.add(face.acrossEnd());
        }
        edges.sort(Comparator.naturalOrder());
        double area = 0.0D;
        for (int index = 1; index < edges.size(); index++) {
            double left = edges.get(index - 1);
            double right = edges.get(index);
            double width = right - left;
            if (width <= 1.0E-8D) {
                continue;
            }
            double sampleAcross = (left + right) * 0.5D;
            ArrayList<VerticalSpan> vertical = new ArrayList<>();
            for (FaceSpan face : faces) {
                if (face.acrossStart() <= sampleAcross && sampleAcross < face.acrossEnd()) {
                    vertical.add(new VerticalSpan(face.verticalStart(), face.verticalEnd()));
                }
            }
            area += width * mergedHeight(vertical);
        }
        return area;
    }

    private static double mergedHeight(List<VerticalSpan> spans) {
        if (spans.isEmpty()) {
            return 0.0D;
        }
        spans.sort(Comparator.comparingDouble(VerticalSpan::lower));
        double covered = 0.0D;
        double open = spans.get(0).lower();
        double close = spans.get(0).upper();
        for (int index = 1; index < spans.size(); index++) {
            VerticalSpan span = spans.get(index);
            if (span.lower() > close) {
                covered += close - open;
                open = span.lower();
                close = span.upper();
            } else if (span.upper() > close) {
                close = span.upper();
            }
        }
        return covered + (close - open);
    }

    private record FaceSpan(double acrossStart, double acrossEnd, double verticalStart, double verticalEnd) {
    }

    private record VerticalSpan(double lower, double upper) {
    }
}
