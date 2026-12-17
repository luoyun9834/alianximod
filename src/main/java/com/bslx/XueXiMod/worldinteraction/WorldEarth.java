package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.terrain.EarthRidgeHost;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 土系临时土垄、夯土，以及崩地护脉的安全减法。
 * 临时碰撞与永久方块分开；护脉无法确认时只减少或停止破坏。
 */
public final class WorldEarth {
    public static final String RIDGE = "earth_ridge";
    public static final String COMPACT = "earth_compact";
    public static final String PRESERVE = "metal_preserve";
    public static final String BREAK_GROUND = "earth_break_ground";
    public static final String HAMMER = "stone_hammer";

    public enum Material {
        WALL,
        ORE,
        CONTAINER,
        MACHINE,
        UNKNOWN,
        FLUID,
        ENTITY,
        CONFLICT
    }

    public record GuardDecision(boolean preserveEnabled, boolean listsUsable, List<Boolean> allowed) {
        public int admitted() {
            int count = 0;
            for (boolean value : allowed) {
                if (value) {
                    count++;
                }
            }
            return count;
        }
    }

    public record EarthPlan(
            boolean creates,
            boolean compacts,
            boolean permanent,
            int lifeTicks,
            List<BlockPos> cells) {
    }

    private WorldEarth() {
    }

    public static void hit(WorldImpact impact) {
        if (impact == null || !MetalEarthRules.topFace(faceToken(impact.face()))) {
            return;
        }
        if (!impact.manual() || !HAMMER.equals(impact.technique())) {
            return;
        }
        ServerLevel level = impact.level();
        ServerPlayer owner = impact.owner();
        if (level == null || owner == null || impact.pos() == null || impact.forward() == null) {
            return;
        }
        if (!EarthRidgeHost.canShape(level, owner)) {
            return;
        }
        boolean temporary = WorldRules.allows(level, WorldRules.Flag.TEMP_TERRAIN);
        boolean ridge = WorldInsights.active(owner, RIDGE);
        boolean compact = WorldInsights.active(owner, COMPACT);
        if (!temporary || (!ridge && !compact)) {
            return;
        }
        Direction facing = horizontal(impact.forward());
        List<BlockPos> cells = ridgeCells(impact.pos(), facing);
        ArrayList<BlockPos> prior = new ArrayList<>();
        for (BlockPos cell : cells) {
            if (EarthRidgeHost.owns(level, owner, cell)) {
                prior.add(cell);
            }
        }
        if (ridge) {
            int life = WorldRules.value("ridgeTicks", MetalEarthRules.spawnTicks(compact));
            EarthRidgeHost.raise(level, owner, impact.member(), cells, life);
        }
        if (MetalEarthRules.compactExisting(compact, temporary, !prior.isEmpty())) {
            int life = WorldRules.value("compactTicks", MetalEarthRules.COMPACT_TICKS);
            EarthRidgeHost.compact(level, owner, impact.member(), prior, life);
        }
    }

    public static EarthPlan plan(boolean directEntityHit, boolean ridgeSelected, boolean compactSelected,
                                 List<BlockPos> cells, List<Boolean> occupied) {
        if (directEntityHit || cells == null || cells.isEmpty()) {
            return new EarthPlan(false, false, false, 0, List.of());
        }
        List<BlockPos> safe = List.copyOf(cells);
        boolean blocked = occupied != null && occupied.stream().anyMatch(Boolean::booleanValue);
        if (ridgeSelected && !blocked) {
            return new EarthPlan(true, false, false, 120, safe);
        }
        if (compactSelected) {
            return new EarthPlan(false, true, false, 240, safe);
        }
        return new EarthPlan(false, false, false, 0, List.of());
    }

    public static GuardDecision guard(boolean preserveEnabled, boolean listsUsable, List<Material> materials) {
        List<Material> source = materials == null ? List.of() : materials;
        if (!preserveEnabled) {
            return new GuardDecision(false, listsUsable, source.stream().map(ignored -> true).toList());
        }
        if (!listsUsable) {
            return new GuardDecision(true, false, source.stream().map(ignored -> false).toList());
        }
        ArrayList<Boolean> allowed = new ArrayList<>();
        for (Material material : source) {
            allowed.add(material == Material.WALL);
        }
        return new GuardDecision(true, true, List.copyOf(allowed));
    }

    public static boolean admitsBreak(boolean preserveEnabled, Material material, boolean listsUsable) {
        GuardDecision decision = guard(preserveEnabled, listsUsable, List.of(material));
        return decision.allowed().get(0);
    }

    public static List<BlockPos> ridgeCells(BlockPos impact, Direction facing) {
        Direction forward = horizontal(new Vec3(facing.getStepX(), 0.0D, facing.getStepZ()));
        Direction side = forward.getClockWise();
        BlockPos center = impact.relative(forward);
        return List.of(center.relative(side.getOpposite()), center, center.relative(side));
    }

    public static Direction horizontal(Vec3 forward) {
        if (forward == null) {
            return Direction.NORTH;
        }
        double x = forward.x;
        double z = forward.z;
        if (x * x + z * z < 1.0E-6D) {
            return Direction.NORTH;
        }
        return Direction.getNearest(x, 0.0D, z);
    }

    public static boolean sameSoftEarth(BlockState left, BlockState right) {
        return left != null && right != null && left.getBlock() == right.getBlock();
    }

    public static Block ridgeBlock() {
        return EarthRidgeHost.ridgeBlock();
    }

    private static String faceToken(Direction face) {
        if (face == null) {
            return "";
        }
        return switch (face) {
            case UP -> "up";
            case DOWN -> "down";
            case NORTH -> "north";
            case SOUTH -> "south";
            case EAST -> "east";
            case WEST -> "west";
        };
    }


}
