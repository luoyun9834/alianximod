package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/** 环扫只使用已发布成员的身份。各扇区轮流取列，额满不驱逐已有热面。 */
public final class HeatRing {
    private HeatRing() {}

    static final class Budget {
        private int lasting;
        private int brief;

        boolean take(boolean persistent) {
            if (persistent) {
                if (lasting >= 64) return false;
                lasting++;
            } else {
                if (brief >= 16) return false;
                brief++;
            }
            return true;
        }
    }

    static List<BlockPos> columns(Vec3 center, double inner, double outer) {
        if (center == null || !Double.isFinite(center.lengthSqr()) || !Double.isFinite(inner)
                || !Double.isFinite(outer) || inner < 0 || inner >= Math.min(outer, 8)) return List.of();
        double radius = Math.min(outer, 8);
        List<List<BlockPos>> sectors = new ArrayList<>();
        for (int index = 0; index < 16; index++) sectors.add(new ArrayList<>());
        BlockPos base = BlockPos.containing(center);
        for (int east = -8; east <= 8; east++) {
            for (int south = -8; south <= 8; south++) {
                BlockPos column = base.offset(east, 0, south);
                double across = column.getX() + 0.5 - center.x;
                double along = column.getZ() + 0.5 - center.z;
                double square = across * across + along * along;
                if (square < inner * inner || square > radius * radius || column.equals(base)) continue;
                int sector = (int) Math.floor(Math.atan2(along, across) * 8 / Math.PI);
                sectors.get(Math.floorMod(sector, 16)).add(column);
            }
        }
        int depth = 0;
        for (List<BlockPos> sector : sectors) {
            sector.sort(Comparator.comparingDouble(column -> Vec3.atCenterOf(column).distanceToSqr(center)));
            depth = Math.max(depth, sector.size());
        }
        List<BlockPos> ordered = new ArrayList<>();
        for (int index = 0; index < depth; index++) {
            for (int turn = 0; turn < 16; turn++) {
                List<BlockPos> sector = sectors.get(turn * 7 % 16);
                if (index < sector.size()) ordered.add(sector.get(index));
            }
        }
        return ordered;
    }

    static boolean clear(Vec3 start, Vec3 end, Predicate<BlockPos> loaded, Predicate<BlockPos> dry,
                         Predicate<BlockPos> passable) {
        if (!ContactOcclusion.loadedBetween(start, end, loaded)) return false;
        // 斜射线可能越过同高的沟水。另沿目标地表上下两格检查全段。
        Vec3 foot = new Vec3(start.x, end.y, start.z);
        return ContactOcclusion.loadedBetween(foot, end, block -> loaded.test(block) && dry.test(block)
                && passable.test(block)
                && loaded.test(block.below()) && dry.test(block.below()));
    }

    private static boolean readable(ServerLevel level, BlockPos block) {
        return level.isInWorldBounds(block) && level.getWorldBorder().isWithinBounds(block) && level.isLoaded(block);
    }

    static double reach(double height) {
        return Double.isFinite(height) && height > 0 ? Math.min(3, height * 0.5 + 0.25) : 0;
    }

    private static BlockPos nearest(ServerLevel level, BlockPos column, double altitude, double reach) {
        BlockPos best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (int offset = -4; offset <= 1; offset++) {
            BlockPos ground = column.above(offset);
            double delta = ground.getY() + 1.0 - altitude;
            if (delta > Math.min(reach, 0.25) || Math.abs(delta) > reach || Math.abs(delta) >= distance
                    || !readable(level, ground)) continue;
            HeatPlans.Material material = HeatSurfaces.material(level.getBlockState(ground));
            if (material == null || material == HeatPlans.Material.OTHER || material == HeatPlans.Material.WATER
                    || !HeatSurfaces.exposed(level, ground, true)) continue;
            distance = Math.abs(delta);
            best = ground;
        }
        return best;
    }

    public static void sweep(TechniqueHitEntity body, ServerLevel level, Vec3 center,
                             double inner, double outer, double height) {
        ReleaseDefinition definition = ReleaseRegistry.get(body.getTechniqueId());
        double reach = reach(height);
        if (definition == null || !definition.heatRing() || reach <= 0 || !WorldSources.manual(body)
                || center == null || !Double.isFinite(center.lengthSqr())
                || !readable(level, BlockPos.containing(center))) return;
        ServerPlayer owner = body.getCaster();
        UUID member = WorldSources.member(body);
        if (!HeatRuntime.claimRing(level, owner, member)) return;
        Budget budget = new Budget();
        Vec3 start = center.add(0, 0.26, 0);
        boolean seeded = body.inheritedSeedSow();
        for (BlockPos column : columns(center, inner, outer)) {
            if (budget.lasting >= 64 && budget.brief >= 16) break;
            BlockPos ground = nearest(level, column, center.y, reach);
            if (ground == null) continue;
            Vec3 point = Vec3.atBottomCenterOf(ground.above());
            Vec3 end = point.add(0, 0.01, 0);
            if (!clear(start, end, block -> readable(level, block), block -> level.getFluidState(block).isEmpty(),
                    block -> level.getBlockState(block).getCollisionShape(level, block).isEmpty())
                    || level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.ANY, body)).getType() != HitResult.Type.MISS) continue;
            WorldHeat.hit(new WorldImpact(level, owner, ground, Direction.UP, point, end.subtract(start).normalize(),
                    true, member, body.getTechniqueId(), definition.worldContactTier(), seeded), budget);
        }
    }
}
