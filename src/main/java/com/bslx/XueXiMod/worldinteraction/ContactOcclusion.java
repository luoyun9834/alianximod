package com.bslx.XueXiMod.worldinteraction;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.bslx.XueXiMod.worldinteraction.WorldContacts.Surface;

import java.util.List;
import java.util.ArrayList;
import java.util.Optional;
import java.util.function.Predicate;

/** 触地遮挡只认本拍几何。伤害节拍、一次性账本和待结算都不能单独挡住。 */
public final class ContactOcclusion {
    /** 与 1.20.1 traverseBlocks 两端外扩一致。 */
    private static final double CLIP_NUDGE = -1.0E-7D;
    /**
     * 附加裁剪允许的最大格距。超过先拒绝，避免无限步进或顺着射线强载区块。
     * 水面 16 格和普通光束都落在里面。
     */
    public static final int CLIP_SPAN_LIMIT = 96;
    /** 静止体积按碰撞游标展开后的格子上限。角点不读，超限整段不做。 */
    public static final long VOLUME_CELL_LIMIT = 4096L;

    private ContactOcclusion() {
    }

    /**
     * 派发使用的距离。第二个参数是伤害时间留下的旧信号，故意不参与结果。
     * 没有几何时，即使本拍刚扣过血也算没有遮挡。
     */
    public static double occlusionSqr(double geometricSqr, double damageStampSqr) {
        if (Double.isNaN(damageStampSqr) || !Double.isFinite(geometricSqr) || geometricSqr < 0.0D) {
            return Double.POSITIVE_INFINITY;
        }
        return geometricSqr;
    }

    /**
     * 所有已声明触地都先比本拍实体和实心面。水面只留给火。
     * 未声明、资格已关，或实体不比墙远时，都不派实心。
     */
    public static Surface choose(boolean declared, boolean contactOpen, boolean heat, double entitySqr,
                                 double solidSqr, double waterSqr, boolean waterFluid) {
        if (!declared || !contactOpen) {
            return Surface.NONE;
        }
        return WorldContacts.firstSurface(entitySqr, solidSqr, waterSqr, heat && waterFluid);
    }

    /** 零间隔、非光束、非贯穿、不保持飞行的一次性弹丸。持续体不关死。 */
    public static boolean sealsBehindEntity(boolean beam, boolean centered, boolean persistentFlow, int hitInterval,
                                            boolean piercing, boolean retainsFlight) {
        return !beam && !centered && !persistentFlow && hitInterval <= 0 && !piercing && !retainsFlight;
    }

    /** 实体胜出时才关死后面的墙和水。墙更近时仍派发墙。 */
    public static boolean sealOnEntity(Surface choice, boolean sealsBehind) {
        return choice == Surface.ENTITY && sealsBehind;
    }

    /** 一次性弹丸用掉后不再打开。光束过了自己的间隔才恢复。 */
    public static boolean contactOpen(boolean spent, boolean beam, int hitInterval, boolean levelKnown, long elapsed) {
        if (!spent) {
            return true;
        }
        if (!beam || hitInterval <= 0 || !levelKnown || elapsed < 0L) {
            return false;
        }
        return elapsed >= hitInterval;
    }

    /** 线段先碰到膨胀后的盒。没交会时不拿盒心冒充。 */
    public static double segmentHitSqr(Vec3 from, Vec3 to, AABB box, double inflateAcross, double inflateUp) {
        if (from == null || to == null || box == null || from.distanceToSqr(to) < 1.0E-8D) {
            return Double.POSITIVE_INFINITY;
        }
        double across = Double.isFinite(inflateAcross) && inflateAcross > 0.0D ? inflateAcross : 0.0D;
        double up = Double.isFinite(inflateUp) && inflateUp > 0.0D ? inflateUp : 0.0D;
        AABB grown = box.inflate(across, up, across);
        if (grown.contains(from.x, from.y, from.z)) {
            return 0.0D;
        }
        Optional<Vec3> hit = grown.clip(from, to);
        if (hit.isEmpty()) {
            return grown.contains(to.x, to.y, to.z) ? from.distanceToSqr(to) : Double.POSITIVE_INFINITY;
        }
        return from.distanceToSqr(hit.get());
    }

    /** 已经确认体积相交、但中心线没切到盒时，用离起点最近的盒点。 */
    public static double closestSqr(Vec3 from, AABB box) {
        if (from == null || box == null) {
            return Double.POSITIVE_INFINITY;
        }
        double x = clamp(from.x, box.minX, box.maxX);
        double y = clamp(from.y, box.minY, box.maxY);
        double z = clamp(from.z, box.minZ, box.maxZ);
        return from.distanceToSqr(new Vec3(x, y, z));
    }

    /** 水面从体积中心往下看，不从外接盒顶上穿天花板。 */
    public static Vec3 waterProbeStart(Vec3 center) {
        return center;
    }

    public static Vec3 waterProbeEnd(Vec3 center, AABB bounds) {
        if (center == null || bounds == null) {
            return null;
        }
        return new Vec3(center.x, bounds.minY, center.z);
    }

    /** 中心到实际水面点之间有实心，或这段没加载完，就看不见水。 */
    public static boolean reachesWater(Vec3 center, Vec3 water, List<AABB> solids, boolean loaded) {
        if (!loaded || center == null || water == null) {
            return false;
        }
        if (solids == null) {
            return true;
        }
        for (AABB solid : solids) {
            if (solid == null) {
                continue;
            }
            if (solid.contains(center.x, center.y, center.z)) {
                return false;
            }
            Optional<Vec3> hit = solid.clip(center, water);
            if (hit.isPresent() && center.distanceToSqr(hit.get()) + 1.0E-6D < center.distanceToSqr(water)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 附加裁剪前的加载预检。格子顺序与 1.20.1 {@code BlockGetter.traverseBlocks} 相同，
     * 因此斜线穿过角点时会经过插值漏掉的第三格。任一格未加载、坐标非法或跨度超限都为假，
     * 并且到此为止，不再往后采样。零长度与原版一样不读方块。
     */
    public static boolean loadedBetween(Vec3 from, Vec3 to, Predicate<BlockPos> loaded) {
        return walkClip(from, to, loaded, null);
    }

    /** 预检会经过的格子。不能安全走完时为空，不返回半截。 */
    public static List<BlockPos> clipCells(Vec3 from, Vec3 to) {
        List<BlockPos> cells = new ArrayList<>();
        if (!walkClip(from, to, pos -> true, cells)) {
            return List.of();
        }
        return List.copyOf(cells);
    }

    /**
     * 静止体积在 {@code getBlockCollisions} 之前要覆盖的格子。
     * 游标外框的角点原版不读取，未加载的角点不因此否决；其余任一格未加载就整段拒绝。
     */
    public static boolean loadedVolume(AABB box, Predicate<BlockPos> loaded) {
        if (box == null || loaded == null || !finite(box.minX) || !finite(box.minY) || !finite(box.minZ)
                || !finite(box.maxX) || !finite(box.maxY) || !finite(box.maxZ)) {
            return false;
        }
        int minX = Mth.floor(box.minX - 1.0E-7D) - 1;
        int maxX = Mth.floor(box.maxX + 1.0E-7D) + 1;
        int minY = Mth.floor(box.minY - 1.0E-7D) - 1;
        int maxY = Mth.floor(box.maxY + 1.0E-7D) + 1;
        int minZ = Mth.floor(box.minZ - 1.0E-7D) - 1;
        int maxZ = Mth.floor(box.maxZ + 1.0E-7D) + 1;
        long count = (long) (maxX - minX + 1) * (long) (maxY - minY + 1) * (long) (maxZ - minZ + 1);
        if (count <= 0L || count > VOLUME_CELL_LIMIT) {
            return false;
        }
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (volumeCorner(x, minX, maxX, y, minY, maxY, z, minZ, maxZ)) {
                        continue;
                    }
                    if (!loaded.test(new BlockPos(x, y, z))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean walkClip(Vec3 from, Vec3 to, Predicate<BlockPos> loaded, List<BlockPos> sink) {
        if (from == null || to == null || loaded == null || !finite(from.x) || !finite(from.y) || !finite(from.z)
                || !finite(to.x) || !finite(to.y) || !finite(to.z)) {
            return false;
        }
        if (from.equals(to)) {
            return true;
        }
        double endX = Mth.lerp(CLIP_NUDGE, to.x, from.x);
        double endY = Mth.lerp(CLIP_NUDGE, to.y, from.y);
        double endZ = Mth.lerp(CLIP_NUDGE, to.z, from.z);
        double startX = Mth.lerp(CLIP_NUDGE, from.x, to.x);
        double startY = Mth.lerp(CLIP_NUDGE, from.y, to.y);
        double startZ = Mth.lerp(CLIP_NUDGE, from.z, to.z);
        if (!finite(startX) || !finite(startY) || !finite(startZ) || !finite(endX) || !finite(endY) || !finite(endZ)) {
            return false;
        }
        int blockX = Mth.floor(startX);
        int blockY = Mth.floor(startY);
        int blockZ = Mth.floor(startZ);
        int span = Math.max(Math.abs(Mth.floor(endX) - blockX),
                Math.max(Math.abs(Mth.floor(endY) - blockY), Math.abs(Mth.floor(endZ) - blockZ)));
        if (span > CLIP_SPAN_LIMIT) {
            return false;
        }
        if (!acceptCell(blockX, blockY, blockZ, loaded, sink)) {
            return false;
        }
        double deltaX = endX - startX;
        double deltaY = endY - startY;
        double deltaZ = endZ - startZ;
        int stepX = Mth.sign(deltaX);
        int stepY = Mth.sign(deltaY);
        int stepZ = Mth.sign(deltaZ);
        double scaleX = stepX == 0 ? Double.MAX_VALUE : (double) stepX / deltaX;
        double scaleY = stepY == 0 ? Double.MAX_VALUE : (double) stepY / deltaY;
        double scaleZ = stepZ == 0 ? Double.MAX_VALUE : (double) stepZ / deltaZ;
        double crossX = scaleX * (stepX > 0 ? 1.0D - Mth.frac(startX) : Mth.frac(startX));
        double crossY = scaleY * (stepY > 0 ? 1.0D - Mth.frac(startY) : Mth.frac(startY));
        double crossZ = scaleZ * (stepZ > 0 ? 1.0D - Mth.frac(startZ) : Mth.frac(startZ));
        int steps = 0;
        int stepLimit = span * 3 + 3;
        while (crossX <= 1.0D || crossY <= 1.0D || crossZ <= 1.0D) {
            if (++steps > stepLimit) {
                return false;
            }
            if (crossX < crossY) {
                if (crossX < crossZ) {
                    blockX += stepX;
                    crossX += scaleX;
                } else {
                    blockZ += stepZ;
                    crossZ += scaleZ;
                }
            } else if (crossY < crossZ) {
                blockY += stepY;
                crossY += scaleY;
            } else {
                blockZ += stepZ;
                crossZ += scaleZ;
            }
            if (!acceptCell(blockX, blockY, blockZ, loaded, sink)) {
                return false;
            }
        }
        return true;
    }

    private static boolean acceptCell(int x, int y, int z, Predicate<BlockPos> loaded, List<BlockPos> sink) {
        BlockPos pos = new BlockPos(x, y, z);
        if (sink != null) {
            sink.add(pos);
        }
        return loaded.test(pos);
    }

    private static boolean volumeCorner(int x, int minX, int maxX, int y, int minY, int maxY, int z, int minZ, int maxZ) {
        int edges = 0;
        if (x == minX || x == maxX) {
            edges++;
        }
        if (y == minY || y == maxY) {
            edges++;
        }
        if (z == minZ || z == maxZ) {
            edges++;
        }
        return edges == 3;
    }

    private static boolean finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
