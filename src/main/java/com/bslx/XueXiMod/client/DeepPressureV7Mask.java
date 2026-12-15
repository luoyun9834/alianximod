package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.block.StillDomainFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
/** 深水遮罩：真实流体、领域盒和水墙外四分之一格。 */
public final class DeepPressureV7Mask {
    public static final double OUTSIDE_MARGIN = 0.25D;
    public static final int MASK_SCALE = 16;

    private DeepPressureV7Mask() {
    }

    public static boolean inside(AABB box, double worldX, double worldY, double worldZ) {
        return worldX >= box.minX && worldX <= box.maxX
                && worldY >= box.minY && worldY <= box.maxY
                && worldZ >= box.minZ && worldZ <= box.maxZ;
    }

    public static boolean insideMargin(AABB box, double worldX, double worldY, double worldZ) {
        return worldX >= box.minX - OUTSIDE_MARGIN && worldX <= box.maxX + OUTSIDE_MARGIN
                && worldY >= box.minY && worldY <= box.maxY
                && worldZ >= box.minZ - OUTSIDE_MARGIN && worldZ <= box.maxZ + OUTSIDE_MARGIN;
    }

    public static boolean waterColumn(BlockGetter level, AABB box, double worldX, double worldY, double worldZ) {
        if (level == null || !insideMargin(box, worldX, worldY, worldZ)) {
            return false;
        }
        int cellX = (int) Math.floor(worldX);
        int cellZ = (int) Math.floor(worldZ);
        int top = (int) Math.floor(box.maxY);
        int bottom = (int) Math.floor(box.minY);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        boolean found = false;
        double surface = box.minY;
        for (int cellY = top; cellY >= bottom; cellY--) {
            FluidState fluid = level.getFluidState(cursor.set(cellX, cellY, cellZ));
            if (!accepted(fluid)) {
                continue;
            }
            found = true;
            surface = cellY + fluid.getHeight(level, cursor);
            break;
        }
        return found && worldY <= surface + 0.02D;
    }

    public static boolean accepted(FluidState fluid) {
        return fluid != null && !fluid.isEmpty()
                && (fluid.is(FluidTags.WATER) || fluid.getType() == StillDomainFluids.SOURCE.get()
                || fluid.getType() == StillDomainFluids.FLOWING.get());
    }

    public static int band(AABB box, double worldY) {
        double span = Math.max(0.001D, box.maxY - box.minY);
        double depth = (box.maxY - worldY) / span;
        if (depth < 0.22D) return 0;
        if (depth < 0.45D) return 1;
        if (depth < 0.72D) return 2;
        return 3;
    }

}
