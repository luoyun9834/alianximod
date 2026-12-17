package com.bslx.XueXiMod.worldinteraction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.UUID;

/**
 * 附生开启时，在伏棘生成前选一整组三处偏移。
 * 落点仍交给原来的下落碰撞，这里不记录落地，也不移动已经布下的陷阱。
 */
public final class WorldWood {
    public static final String ATTACH_ID = "wood_attach";

    private static final Direction[] FACINGS = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };

    private WorldWood() {
    }

    /**
     * 返回相对布设中心的三处水平偏移。空表示沿用原来的等角散布。
     * 未开启、没有可靠中心承托，或整组候选有一处不合法，都返回空。
     */
    public static Vec3[] attachOffsets(ServerLevel level, ServerPlayer player, Vec3 origin, double spread,
                                       UUID member, boolean shoreAllowed) {
        if (level == null || player == null || origin == null
                || !originIsFinite(origin) || !Double.isFinite(spread) || spread < 0.0d) {
            return null;
        }
        if (!WorldInsights.active(player, ATTACH_ID)) {
            return null;
        }
        if (spread < 1.0d) {
            return null;
        }
        BlockPos center = supportBelow(level, player, origin.x, origin.y, origin.z);
        if (center == null || !sameColumn(center, origin.x, origin.z) || !dryGap(level, center, origin.y)) {
            return null;
        }
        if (shoreAllowed && member != null) {
            Vec3[] shore = WorldReactions.chooseBank(level, player, center, member,
                    direction -> shoreGroup(level, player, origin, spread, center, direction));
            if (shore != null) {
                return shore;
            }
        }
        boolean[] walls = wallsBeside(level, center);
        if (walls == null) {
            return null;
        }
        int[] cells = WoodAttachLayout.cells(spread, -1, walls,
                (dx, dz) -> columnLegal(level, player, origin, spread, center, dx, dz));
        if (cells == null) {
            return null;
        }
        Vec3[] offsets = new Vec3[3];
        for (int index = 0; index < 3; index++) {
            BlockPos support = center.offset(cells[index * 2], 0, cells[index * 2 + 1]);
            offsets[index] = new Vec3(support.getX() + 0.5d - origin.x, 0.0d, support.getZ() + 0.5d - origin.z);
            if (!WoodAttachLayout.within(spread, offsets[index].x, offsets[index].z)) {
                return null;
            }
        }
        return offsets;
    }

    /** 回调只读三处岸线。观察档即使算出数组，入口也不会把它交回来。 */
    private static Vec3[] shoreGroup(ServerLevel level, ServerPlayer player, Vec3 origin, double spread,
                                    BlockPos center, Direction direction) {
        double[] raw = WoodAttachLayout.shoreOffsets(origin.x, origin.z, spread, center.getX(), center.getZ(),
                facingIndex(direction), (dx, dz) -> shoreColumn(level, player, origin, spread, center, dx, dz));
        if (raw == null || raw.length != 6) {
            return null;
        }
        return new Vec3[] {
                new Vec3(raw[0], 0.0d, raw[1]),
                new Vec3(raw[2], 0.0d, raw[3]),
                new Vec3(raw[4], 0.0d, raw[5])
        };
    }

    /** 同层、完整干燥顶面、半径内且不穿墙。有一处读不到就整组作废。 */
    private static boolean shoreColumn(ServerLevel level, ServerPlayer player, Vec3 origin, double spread,
                                      BlockPos center, int dx, int dz) {
        BlockPos support = center.offset(dx, 0, dz);
        if (support.getY() != center.getY() || !loaded(level, support) || !loaded(level, support.above())) {
            return false;
        }
        if (!fullDryTop(level, support) || !dryGap(level, support, origin.y)) {
            return false;
        }
        double sampleX = support.getX() + 0.5d;
        double sampleZ = support.getZ() + 0.5d;
        if (!WoodAttachLayout.within(spread, sampleX - origin.x, sampleZ - origin.z)) {
            return false;
        }
        BlockPos landed = supportBelow(level, player, sampleX, origin.y, sampleZ);
        if (landed == null || !landed.equals(support)) {
            return false;
        }
        return (dx == 0 && dz == 0) || sideClear(level, player, center.above(), support.above());
    }

    private static boolean fullDryTop(ServerLevel level, BlockPos support) {
        BlockState state = level.getBlockState(support);
        if (!state.getFluidState().isEmpty() || !state.isCollisionShapeFullBlock(level, support)) {
            return false;
        }
        BlockPos above = support.above();
        BlockState upper = level.getBlockState(above);
        return upper.getFluidState().isEmpty()
                && upper.getCollisionShape(level, above, CollisionContext.empty()).isEmpty();
    }

    /**
     * 真实落点上的一次依附表现。未开启、热地和材质都只看这一格及固定邻格。
     * 不改落点、不移动陷阱，也不读热地索引。
     */
    public static void showLanding(ServerLevel level, ServerPlayer player, Vec3 landing) {
        if (level == null || player == null || landing == null
                || !Double.isFinite(landing.x) || !Double.isFinite(landing.y) || !Double.isFinite(landing.z)) {
            return;
        }
        if (!WorldInsights.active(player, ATTACH_ID)) {
            return;
        }
        BlockPos support = BlockPos.containing(landing.x, landing.y - 1.0E-4D, landing.z);
        if (!loaded(level, support)) {
            return;
        }
        BlockState state = level.getBlockState(support);
        int kind = WoodAttachLayout.feedback(true, hot(level, support), climbable(level, support),
                grass(state), dryRock(state));
        burst(level, landing, kind);
    }

    private static boolean columnLegal(ServerLevel level, ServerPlayer player, Vec3 origin, double spread,
                                       BlockPos center, int dx, int dz) {
        BlockPos support = center.offset(dx, 0, dz);
        if (!loaded(level, support) || !loaded(level, support.above())) {
            return false;
        }
        double sampleX = support.getX() + 0.5d;
        double sampleZ = support.getZ() + 0.5d;
        if (!WoodAttachLayout.within(spread, sampleX - origin.x, sampleZ - origin.z)) {
            return false;
        }
        BlockPos landed = supportBelow(level, player, sampleX, origin.y, sampleZ);
        if (landed == null || !landed.equals(support) || !dryGap(level, support, origin.y)) {
            return false;
        }
        if (dx == 0 && dz == 0) {
            return true;
        }
        return sideClear(level, player, center.above(), support.above());
    }

    /** 从布设高度垂直看到的第一块承托。上方有水、流体或另一块碰撞都算没有可靠高度。 */
    private static BlockPos supportBelow(ServerLevel level, ServerPlayer player, double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return null;
        }
        BlockPos eye = BlockPos.containing(x, y, z);
        if (!loaded(level, eye) || y <= level.getMinBuildHeight() + 1.0d) {
            return null;
        }
        BlockState eyeState = level.getBlockState(eye);
        if (!eyeState.getFluidState().isEmpty() || shapeContains(eyeState.getCollisionShape(level, eye, CollisionContext.empty()), eye, x, y, z)) {
            return null;
        }
        BlockHitResult hit = level.clip(new ClipContext(
                new Vec3(x, y, z), new Vec3(x, level.getMinBuildHeight(), z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos support = hit.getBlockPos();
        if (!sameColumn(support, x, z) || !loaded(level, support) || !level.getFluidState(support).isEmpty()) {
            return null;
        }
        VoxelShape shape = level.getBlockState(support).getCollisionShape(level, support, CollisionContext.empty());
        return shape.isEmpty() ? null : support;
    }

    private static boolean dryGap(ServerLevel level, BlockPos support, double topY) {
        if (!level.getFluidState(support).isEmpty()) {
            return false;
        }
        int top = BlockPos.containing(support.getX(), topY, support.getZ()).getY();
        for (int y = support.getY() + 1; y <= top; y++) {
            BlockPos place = new BlockPos(support.getX(), y, support.getZ());
            if (!loaded(level, place) || !level.getFluidState(place).isEmpty()) {
                return false;
            }
        }
        BlockPos feet = support.above();
        return loaded(level, feet)
                && level.getBlockState(feet).getCollisionShape(level, feet, CollisionContext.empty()).isEmpty();
    }

    private static boolean sideClear(ServerLevel level, ServerPlayer player, BlockPos from, BlockPos to) {
        if (!loaded(level, from) || !loaded(level, to)) {
            return false;
        }
        BlockHitResult hit = level.clip(new ClipContext(
                Vec3.atCenterOf(from), Vec3.atCenterOf(to),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS;
    }

    /** 四邻有一处没加载就不猜墙。水不是墙。 */
    private static boolean[] wallsBeside(ServerLevel level, BlockPos center) {
        boolean[] adjacent = sideSolids(level, center, 1);
        if (adjacent == null) {
            return null;
        }
        if (hasSolid(adjacent)) {
            return WoodAttachLayout.supportWalls(adjacent, null);
        }
        boolean[] twoAway = sideSolids(level, center, 2);
        if (twoAway == null) {
            return null;
        }
        return WoodAttachLayout.supportWalls(adjacent, twoAway);
    }

    private static boolean[] sideSolids(ServerLevel level, BlockPos center, int distance) {
        boolean[] solids = new boolean[FACINGS.length];
        for (int index = 0; index < FACINGS.length; index++) {
            BlockPos side = center.above().relative(FACINGS[index], distance);
            if (!loaded(level, side)) {
                return null;
            }
            BlockState state = level.getBlockState(side);
            solids[index] = state.getFluidState().isEmpty()
                    && !state.getCollisionShape(level, side, CollisionContext.empty()).isEmpty();
        }
        return solids;
    }

    private static boolean hasSolid(boolean[] walls) {
        for (boolean wall : walls) {
            if (wall) {
                return true;
            }
        }
        return false;
    }

    private static boolean hot(ServerLevel level, BlockPos support) {
        return hotBlock(level, support) || hotBlock(level, support.above());
    }

    private static boolean hotBlock(ServerLevel level, BlockPos pos) {
        if (!loaded(level, pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.getFluidState().is(FluidTags.LAVA)) {
            return true;
        }
        if (state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)) {
            return true;
        }
        return (state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE))
                && state.hasProperty(CampfireBlock.LIT) && Boolean.TRUE.equals(state.getValue(CampfireBlock.LIT));
    }

    private static boolean climbable(ServerLevel level, BlockPos support) {
        BlockState ground = level.getBlockState(support);
        if (ground.is(BlockTags.LOGS)) {
            return true;
        }
        for (Direction facing : FACINGS) {
            BlockPos foot = support.above().relative(facing);
            if (!loaded(level, foot)) {
                continue;
            }
            BlockState side = level.getBlockState(foot);
            if (!side.getFluidState().isEmpty()) {
                continue;
            }
            if (side.is(BlockTags.LOGS) || side.is(BlockTags.WALLS)) {
                return true;
            }
            if (!stoneFace(side)) {
                continue;
            }
            BlockPos above = foot.above();
            if (!loaded(level, above)) {
                continue;
            }
            BlockState upper = level.getBlockState(above);
            if (upper.getFluidState().isEmpty()
                    && !upper.getCollisionShape(level, above, CollisionContext.empty()).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static boolean grass(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MOSS_BLOCK) || state.is(Blocks.MOSS_CARPET);
    }

    private static boolean dryRock(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.BASE_STONE_NETHER)
                || state.is(BlockTags.STONE_BRICKS)
                || state.is(Blocks.DRIPSTONE_BLOCK)
                || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.RED_SANDSTONE);
    }

    private static boolean stoneFace(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.BASE_STONE_NETHER)
                || state.is(BlockTags.STONE_BRICKS)
                || state.is(BlockTags.WALLS);
    }

    private static void burst(ServerLevel level, Vec3 at, int kind) {
        switch (kind) {
            case WoodAttachLayout.FEEDBACK_SPREAD -> level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR,
                    at.x, at.y + 0.15d, at.z, 8, 0.45d, 0.05d, 0.45d, 0.01d);
            case WoodAttachLayout.FEEDBACK_CONCENTRATE -> level.sendParticles(ParticleTypes.ASH,
                    at.x, at.y + 0.08d, at.z, 2, 0.05d, 0.02d, 0.05d, 0.0d);
            case WoodAttachLayout.FEEDBACK_CLIMB -> level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR,
                    at.x, at.y + 0.55d, at.z, 5, 0.04d, 0.45d, 0.04d, 0.01d);
            case WoodAttachLayout.FEEDBACK_WITHER -> level.sendParticles(ParticleTypes.SMOKE,
                    at.x, at.y + 0.12d, at.z, 3, 0.08d, 0.02d, 0.08d, 0.0d);
            default -> {
            }
        }
    }

    private static int facingIndex(Direction direction) {
        if (direction == null) {
            return -1;
        }
        for (int index = 0; index < FACINGS.length; index++) {
            if (FACINGS[index] == direction) {
                return index;
            }
        }
        return -1;
    }

    private static boolean sameColumn(BlockPos support, double x, double z) {
        return support.getX() == BlockPos.containing(x, support.getY(), z).getX()
                && support.getZ() == BlockPos.containing(x, support.getY(), z).getZ();
    }

    private static boolean shapeContains(VoxelShape shape, BlockPos block, double x, double y, double z) {
        if (shape == null || shape.isEmpty()) {
            return false;
        }
        double localX = x - block.getX();
        double localY = y - block.getY();
        double localZ = z - block.getZ();
        for (net.minecraft.world.phys.AABB box : shape.toAabbs()) {
            if (localX >= box.minX && localX <= box.maxX
                    && localY >= box.minY && localY <= box.maxY
                    && localZ >= box.minZ && localZ <= box.maxZ) {
                return true;
            }
        }
        return false;
    }

    private static boolean loaded(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos);
    }

    private static boolean originIsFinite(Vec3 origin) {
        return Double.isFinite(origin.x) && Double.isFinite(origin.y) && Double.isFinite(origin.z);
    }
}
