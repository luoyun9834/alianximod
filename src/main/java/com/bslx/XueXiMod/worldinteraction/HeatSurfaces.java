package com.bslx.XueXiMod.worldinteraction;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** 把一格方块收成热地材质。上方只用来判断热面是否露着，不改方块。 */
public final class HeatSurfaces {
    private HeatSurfaces() {
    }

    public static HeatPlans.Material material(BlockState state) {
        if (state == null || state.isAir()) {
            return null;
        }
        boolean vanillaWater = state.is(Blocks.WATER) || state.is(Blocks.BUBBLE_COLUMN);
        FluidState fluid = state.getFluidState();
        boolean occupied = fluid != null && !fluid.isEmpty();
        if (HeatPlans.rejectsSurface(vanillaWater, occupied, false)) {
            return null;
        }
        if (vanillaWater) {
            return HeatPlans.Material.WATER;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        boolean deepslate = id != null && id.getPath().contains("deepslate");
        boolean grass = state.is(Blocks.GRASS_BLOCK) || state.is(BlockTags.LEAVES);
        boolean soil = state.is(Blocks.DIRT)
                || state.is(Blocks.COARSE_DIRT)
                || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.PODZOL)
                || state.is(Blocks.MYCELIUM)
                || state.is(Blocks.DIRT_PATH)
                || state.is(Blocks.GRAVEL)
                || state.is(BlockTags.SAND);
        boolean rock = state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.STONE_BRICKS)
                || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.MOSSY_COBBLESTONE)
                || state.is(Blocks.CALCITE)
                || state.is(Blocks.DRIPSTONE_BLOCK)
                || state.is(Blocks.SMOOTH_STONE)
                || state.is(Blocks.POLISHED_ANDESITE)
                || state.is(Blocks.POLISHED_DIORITE)
                || state.is(Blocks.POLISHED_GRANITE)
                || state.is(Blocks.COAL_ORE)
                || state.is(Blocks.IRON_ORE)
                || state.is(Blocks.COPPER_ORE)
                || state.is(Blocks.GOLD_ORE)
                || state.is(Blocks.REDSTONE_ORE)
                || state.is(Blocks.EMERALD_ORE)
                || state.is(Blocks.LAPIS_ORE)
                || state.is(Blocks.DIAMOND_ORE);
        return HeatPlans.fromTokens(false, deepslate, grass, soil, rock);
    }

    /** 原版火焰不挡热面。液体和会挡住通行的方块才算盖住。 */
    public static boolean covers(BlockState state) {
        if (state == null) {
            return true;
        }
        if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)) {
            return false;
        }
        FluidState fluid = state.getFluidState();
        if (fluid != null && !fluid.isEmpty()) {
            return true;
        }
        return state.blocksMotion();
    }

    public static boolean holds(BlockState state) {
        return state != null && state.blocksMotion();
    }

    /** 未加载或越界时不读方块。水面只看上方，固体热地还要支撑仍然承托。 */
    public static boolean exposed(ServerLevel level, BlockPos ground, boolean needsSupport) {
        if (level == null || ground == null || !level.isLoaded(ground) || !level.isInWorldBounds(ground)) {
            return false;
        }
        BlockState support = level.getBlockState(ground);
        boolean supportHolds = !needsSupport || holds(support);
        BlockPos above = ground.above();
        if (!level.isInWorldBounds(above) || !level.isLoaded(above)) {
            return HeatPlans.faceOpen(true, supportHolds, false, false);
        }
        BlockState cover = level.getBlockState(above);
        boolean blocked = covers(cover) || !cover.getCollisionShape(level, above).isEmpty();
        return HeatPlans.faceOpen(true, supportHolds, true, blocked);
    }
}
