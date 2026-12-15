package com.bslx.XueXiMod.npc.daozhang;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.bslx.XueXiMod.shu.technique.release.hitbox.SizedBoxHitbox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** 释放当拍按各招真实体积、目标相交和逐目标遮挡决定能抽哪些招。 */
public final class DaozhangCastSelection {
    private DaozhangCastSelection() {
    }

    public static boolean blocked(ServerLevel level, DaozhangEntity caster, net.minecraft.world.entity.LivingEntity target) {
        if (target == null) {
            return true;
        }
        Vec3 eye = caster.getEyePosition();
        Vec3 point = nearest(eye, target.getBoundingBox());
        if (eye.distanceToSqr(point) <= 1.0E-6D) {
            return false;
        }
        HitResult hit = level.clip(new ClipContext(
                eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.BLOCK;
    }

    public static boolean volumeClear(ServerLevel level, Vec3 center, Vec3 forward,
                                       double along, double across, double vertical) {
        if (!finite(center) || !finite(forward) || along <= 0.0D || across <= 0.0D || vertical <= 0.0D) {
            return false;
        }
        Vec3 flat = flat(forward);
        Vec3 right = new Vec3(flat.z, 0.0D, -flat.x);
        double halfAlong = along * 0.5D;
        double halfAcross = across * 0.5D;
        double halfVertical = vertical * 0.5D;
        for (int alongIndex = -1; alongIndex <= 1; alongIndex++) {
            for (int acrossIndex = -1; acrossIndex <= 1; acrossIndex++) {
                for (int verticalIndex = -1; verticalIndex <= 1; verticalIndex++) {
                    Vec3 sample = center
                            .add(flat.scale(halfAlong * alongIndex))
                            .add(right.scale(halfAcross * acrossIndex))
                            .add(0.0D, halfVertical * verticalIndex, 0.0D);
                    if (!level.getBlockState(net.minecraft.core.BlockPos.containing(sample)).getCollisionShape(level,
                            net.minecraft.core.BlockPos.containing(sample)).isEmpty()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    public static @Nullable DaozhangArts choose(DaozhangEntity caster, ServerPlayer target,
                                                 DaozhangConfig.Snapshot snapshot, @Nullable DaozhangArts previous,
                                                 net.minecraft.util.RandomSource random) {
        if (!(caster.level() instanceof ServerLevel level)) {
            return null;
        }
        List<DaozhangArts> open = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        for (DaozhangArts art : DaozhangArts.values()) {
            if (!reachable(level, caster, target, art, snapshot)) {
                continue;
            }
            int weight = weight(snapshot, art);
            if (art == previous && weight > 0) {
                weight = Math.max(1, weight / 2);
            }
            if (weight > 0) {
                open.add(art);
                weights.add(weight);
            }
        }
        if (open.isEmpty()) {
            return null;
        }
        int total = 0;
        for (int weight : weights) {
            total += weight;
        }
        int roll = random.nextInt(total);
        for (int index = 0; index < open.size(); index++) {
            roll -= weights.get(index);
            if (roll < 0) {
                return open.get(index);
            }
        }
        return open.get(open.size() - 1);
    }

    public static boolean hostileArrow(ServerLevel level, DaozhangEntity caster, double range) {
        if (level == null || caster == null || !(range > 0.0D)) {
            return false;
        }
        AABB search = caster.getBoundingBox().inflate(range);
        for (AbstractArrow arrow : level.getEntitiesOfClass(AbstractArrow.class, search)) {
            if (!DaozhangWaterThreats.accepts(caster, arrow)) {
                continue;
            }
            Vec3 toward = caster.getEyePosition().subtract(arrow.position());
            Vec3 motion = arrow.getDeltaMovement();
            if (toward.lengthSqr() < 1.0E-4D || motion.lengthSqr() < 1.0E-4D) {
                continue;
            }
            if (toward.normalize().dot(motion.normalize()) > 0.35D) {
                return true;
            }
        }
        return false;
    }

    private static boolean reachable(ServerLevel level, DaozhangEntity caster, ServerPlayer target,
                                     DaozhangArts art, DaozhangConfig.Snapshot snapshot) {
        if (art == DaozhangArts.WEEPING) {
            return DaozhangWaterArts.curtainCanCast(caster, target);
        }
        if (art.projectile()) {
            return !blocked(level, caster, target);
        }
        DaozhangVolumeEntity.Geometry geometry = DaozhangVolumeEntity.geometry(caster, target, art, snapshot);
        return SizedBoxHitbox.holdsBody(geometry.center(), geometry.forward(), geometry.length(),
                geometry.width(), geometry.height(), target)
                && !blocked(level, caster, target)
                && volumeClear(level, geometry.center(), geometry.forward(),
                geometry.length(), geometry.width(), geometry.height());
    }

    public static int weight(DaozhangConfig.Snapshot snapshot, DaozhangArts art) {
        return switch (art) {
            case THRUST -> snapshot.thrustWeight();
            case HORIZONTAL -> snapshot.horizontalWeight();
            case VERTICAL -> snapshot.verticalWeight();
            case WAVE -> snapshot.waveWeight();
            case WEEPING -> snapshot.weepingWeight();
            case TALISMAN -> snapshot.talismanWeight();
            case FIRE -> snapshot.fireWeight();
        };
    }

    private static Vec3 nearest(Vec3 origin, AABB box) {
        return new Vec3(
                clamp(origin.x, box.minX, box.maxX),
                clamp(origin.y, box.minY, box.maxY),
                clamp(origin.z, box.minZ, box.maxZ));
    }

    private static double clamp(double sample, double lower, double upper) {
        if (sample < lower) {
            return lower;
        }
        if (sample > upper) {
            return upper;
        }
        return sample;
    }

    private static Vec3 flat(Vec3 direction) {
        double span = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        if (span < 1.0E-4D) {
            return new Vec3(0.0D, 0.0D, 1.0D);
        }
        return new Vec3(direction.x / span, 0.0D, direction.z / span);
    }

    private static boolean finite(Vec3 point) {
        return point != null && Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }
}
