package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.status.wood.resource.ResourceOrigin;
import com.bslx.XueXiMod.status.wood.resource.WoodLimits;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 武陵春的树、碰撞和 12 份落英。正式树模不在这次功能里。 */
@Mod.EventBusSubscriber(modid = com.bslx.XueXiMod.XueXiMod.MOD_ID)
public final class PeachTreeRuntime {
    private static final Map<UUID, Tree> TREES = new ConcurrentHashMap<>();

    private PeachTreeRuntime() {
    }

    public static boolean open(ServerPlayer player) {
        if (!PeachCastSupport.ready(player, PeachCastBalance.WULING)) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        double range = PeachCastBalance.size(PeachCastBalance.WULING, PeachCastBalance.CAST_RANGE,
                PeachCastBalance.DEFAULT_CAST_RANGE);
        PeachCastContext context = PeachCastContext.current();
        Vec3 facing = PeachCastSupport.horizontal(player.getLookAngle());
        Vec3 frozen = context.anchor() != null ? context.anchor() : PeachCastContext.frozenLanding();
        double seekRange = context.scale(range);
        Vec3 spot = PeachCastSupport.frozenOrGround(level, player, frozen, seekRange);
        if (spot == null) {
            PeachCastSupport.tell(player, "没有可定的地面");
            return false;
        }
        double scale = context.multiplier();
        if (!fits(level, spot, facing, scale)) {
            PeachCastSupport.tell(player, "这里容不下桃树");
            return false;
        }
        int life = context.scale(PeachCastBalance.count(PeachCastBalance.WULING,
                com.bslx.XueXiMod.shu.balance.BalanceKeys.LIFETIME_TICKS, PeachCastBalance.DEFAULT_TREE_LIFE));
        TREES.put(UUID.randomUUID(), new Tree(player.getUUID(), level.dimension().location().toString(),
                spot, facing, level.getGameTime(), life, scale));
        PeachCastBodies.petals(level, spot.add(0.0d, 4.0d, 0.0d), 36, 1.3d);
        return true;
    }

    static void tick(ServerLevel level) {
        long now = level.getGameTime();
        Iterator<Tree> iterator = TREES.values().iterator();
        while (iterator.hasNext()) {
            Tree tree = iterator.next();
            if (!level.dimension().location().toString().equals(tree.dimensionId)) {
                continue;
            }
            long age = now - tree.born;
            if (age >= tree.life) {
                iterator.remove();
                continue;
            }
            push(level, tree);
            int bloom = PeachCastBalance.count(PeachCastBalance.WULING, PeachCastBalance.BLOOM_LIFE,
                    PeachCastBalance.DEFAULT_BLOOM_LIFE);
            int interval = PeachCastBalance.count(PeachCastBalance.WULING, PeachCastBalance.FALLEN_INTERVAL,
                    PeachCastBalance.DEFAULT_FALLEN_INTERVAL);
            int total = PeachCastBalance.count(PeachCastBalance.WULING, PeachCastBalance.FALLEN_LOTS,
                    PeachCastBalance.DEFAULT_FALLEN_LOTS);
            if (age >= interval && age <= bloom && age % interval == 0L && tree.dropped < total) {
                drop(level, tree);
            }
            if (age % 10L == 0L) {
                PeachCastBodies.petals(level, tree.origin.add(0.0d, 5.0d, 0.0d), age < bloom ? 8 : 3, 1.1d);
            }
        }
    }

    private static void drop(ServerLevel level, Tree tree) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(tree.ownerId);
        if (owner == null || !owner.isAlive()) {
            return;
        }
        int minimum = PeachCastBalance.count(PeachCastBalance.WULING, PeachCastBalance.LOWER_PETALS,
                PeachCastBalance.DEFAULT_LOWER_PETALS);
        int maximum = Math.max(minimum, PeachCastBalance.count(PeachCastBalance.WULING, PeachCastBalance.UPPER_PETALS,
                PeachCastBalance.DEFAULT_UPPER_PETALS));
        int pieces = minimum + level.random.nextInt(maximum - minimum + 1);
        double radius = PeachCastBalance.size(PeachCastBalance.WULING, PeachCastBalance.CROWN_RADIUS,
                PeachCastBalance.DEFAULT_CROWN_RADIUS);
        Vec3 lateral = PeachCastSupport.sideways(tree.facing);
        double ahead;
        double side;
        if (tree.dropped < 6) {
            int column = tree.dropped % 3;
            int row = tree.dropped / 3;
            ahead = (1.15d + row * 0.85d) * tree.multiplier;
            side = (column - 1) * 0.8d * tree.multiplier;
        } else {
            int back = tree.dropped - 6;
            int slot = Math.floorMod(back, 6);
            double[] aheadFactor = {0.2d, 0.2d, -0.45d, -0.8d, -0.45d, 0.0d};
            double[] sideFactor = {-0.7d, 0.7d, -0.6d, 0.0d, 0.6d, 0.85d};
            ahead = radius * aheadFactor[slot] * tree.multiplier;
            side = radius * sideFactor[slot] * tree.multiplier;
        }
        Vec3 wanted = tree.origin.add(tree.facing.scale(ahead)).add(lateral.scale(side));
        Vec3 spot = PeachPetalPublish.landing(level, wanted, tree.origin);
        if (spot == null) {
            return;
        }
        int life = PeachCastBalance.count(PeachCastBalance.WULING, PeachCastBalance.FALLEN_LIFE,
                PeachCastBalance.DEFAULT_FALLEN_LIFE);
        if (PeachPetalPublish.publish(owner, level, List.of(spot), pieces, life,
                ResourceOrigin.NORMAL_BLOOM, WoodLimits.UNITS_PER_DEGREE / 4)) {
            tree.dropped++;
            PeachCastBodies.petals(level, spot, 6, 0.2d);
        }
    }

    public static Vec3 clipMove(Entity mover, Vec3 movement) {
        if (!(mover instanceof LivingEntity living) || movement == null || living.level().isClientSide()
                || !(living.level() instanceof ServerLevel level) || !living.isAlive() || living.noPhysics
                || living.isPassenger() || living.isSpectator() || movement.lengthSqr() <= 1.0E-8d) {
            return movement;
        }
        String dimensionId = level.dimension().location().toString();
        Vec3 resolved = movement;
        for (Tree tree : TREES.values()) {
            if (!dimensionId.equals(tree.dimensionId)) {
                continue;
            }
            resolved = clipTree(level, tree, living, resolved);
            if (resolved.lengthSqr() <= 1.0E-8d) {
                return Vec3.ZERO;
            }
        }
        return resolved;
    }

    private static Vec3 clipTree(ServerLevel level, Tree tree, LivingEntity living, Vec3 movement) {
        AABB body = living.getBoundingBox();
        AABB moved = body.move(movement);
        if (!hits(tree, body) && !hits(tree, moved)) {
            return movement;
        }
        Vec3 accepted = Vec3.ZERO;
        accepted = accepted.add(slide(level, tree, living, accepted, movement.x, 0.0d, 0.0d));
        accepted = accepted.add(slide(level, tree, living, accepted, 0.0d, movement.y, 0.0d));
        accepted = accepted.add(slide(level, tree, living, accepted, 0.0d, 0.0d, movement.z));
        if (clearOfTree(level, tree, living, living.position().add(accepted))) {
            return accepted;
        }
        return Vec3.ZERO;
    }

    private static Vec3 slide(ServerLevel level, Tree tree, LivingEntity living, Vec3 accepted,
                              double x, double y, double z) {
        double amount = x != 0.0d ? x : y != 0.0d ? y : z;
        if (Math.abs(amount) <= 1.0E-8d) {
            return Vec3.ZERO;
        }
        Vec3 step = new Vec3(x, y, z);
        if (clearOfTree(level, tree, living, living.position().add(accepted).add(step))) {
            return step;
        }
        double sign = Math.signum(amount);
        double kept = 0.0d;
        for (double distance = 0.05d; distance < Math.abs(amount); distance += 0.05d) {
            double candidate = sign * distance;
            Vec3 partial = step.scale(candidate / amount);
            if (!clearOfTree(level, tree, living, living.position().add(accepted).add(partial))) {
                break;
            }
            kept = candidate;
        }
        return Math.abs(kept) <= 1.0E-8d ? Vec3.ZERO : step.scale(kept / amount);
    }

    private static boolean hits(Tree tree, AABB body) {
        for (AABB box : boxes(tree)) {
            if (body.intersects(box)) {
                return true;
            }
        }
        return false;
    }

    private static void push(ServerLevel level, Tree tree) {
        for (AABB box : boxes(tree)) {
            for (Entity entity : level.getEntities(null, box.inflate(0.05d))) {
                if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
                    continue;
                }
                if (!box.intersects(living.getBoundingBox())) {
                    continue;
                }
                Vec3 away = living.position().subtract(box.getCenter());
                away = new Vec3(away.x, 0.0d, away.z);
                if (away.lengthSqr() < 1.0E-4d) {
                    away = new Vec3(1.0d, 0.0d, 0.0d);
                }
                away = away.normalize();
                Vec3 resolved = resolvePush(level, tree, living, away.scale(0.28d));
                if (resolved.distanceToSqr(living.position()) > 1.0E-8d) {
                    living.setPos(resolved.x, resolved.y, resolved.z);
                    living.setDeltaMovement(away.x * 0.28d, living.getDeltaMovement().y, away.z * 0.28d);
                    living.hurtMarked = true;
                }
            }
        }
    }

    private static Vec3 resolvePush(ServerLevel level, Tree tree, LivingEntity living, Vec3 away) {
        Vec3 current = living.position();
        Vec3 flat = new Vec3(away.x, 0.0d, away.z);
        if (flat.lengthSqr() < 1.0E-8d) {
            return current;
        }
        Vec3 direction = flat.normalize();
        double[] lifts = {0.0d, 0.25d, 0.5d, 1.0d};
        for (double distance = 0.1d; distance <= 1.6d + 1.0E-6d; distance += 0.1d) {
            Vec3 step = direction.scale(distance);
            for (double lift : lifts) {
                Vec3 candidate = current.add(step.x, lift, step.z);
                if (clearOfTree(level, tree, living, candidate)) {
                    return candidate;
                }
            }
        }
        return current;
    }

    private static boolean clearOfTree(ServerLevel level, Tree tree, LivingEntity living, Vec3 position) {
        AABB moved = living.getBoundingBox().move(position.subtract(living.position()));
        for (AABB box : boxes(tree)) {
            if (moved.intersects(box)) {
                return false;
            }
        }
        if (!level.noCollision(living, moved)) {
            return false;
        }
        BlockPos min = BlockPos.containing(moved.minX + 0.001d, moved.minY + 0.001d, moved.minZ + 0.001d);
        BlockPos max = BlockPos.containing(moved.maxX - 0.001d, moved.maxY - 0.001d, moved.maxZ - 0.001d);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!level.hasChunkAt(pos)) {
                return false;
            }
        }
        return true;
    }

    private static List<AABB> boxes(Tree tree) {
        double scale = tree.multiplier > 0.0d ? tree.multiplier : 1.0d;
        Vec3 side = PeachCastSupport.sideways(tree.facing);
        List<AABB> boxes = new ArrayList<>();
        boxes.add(column(tree.origin, 1.05d * scale, 5.4d * scale));
        boxes.add(column(tree.origin.add(tree.facing.scale(0.8d * scale)).add(0.0d, 2.1d * scale, 0.0d),
                0.65d * scale, 2.2d * scale));
        boxes.add(beam(tree.origin.add(tree.facing.scale(2.1d * scale)).add(0.0d, 3.15d * scale, 0.0d),
                tree.facing, 2.2d * scale, 0.55d * scale, 0.65d * scale));
        boxes.add(beam(tree.origin.add(side.scale(1.5d * scale)).add(0.0d, 3.5d * scale, 0.0d),
                side, 1.6d * scale, 0.45d * scale, 0.55d * scale));
        boxes.add(beam(tree.origin.subtract(side.scale(1.5d * scale)).add(0.0d, 3.7d * scale, 0.0d),
                side, 1.6d * scale, 0.45d * scale, 0.55d * scale));
        return boxes;
    }

    private static boolean fits(ServerLevel level, Vec3 spot, Vec3 facing, double scale) {
        if (!footSupported(level, spot, 0.7d * Math.max(0.2d, scale))) {
            return false;
        }
        Tree probe = new Tree(null, level.dimension().location().toString(), spot, facing, 0L, 1, scale);
        for (AABB box : boxes(probe)) {
            BlockPos min = BlockPos.containing(box.minX + 0.02d, box.minY + 0.02d, box.minZ + 0.02d);
            BlockPos max = BlockPos.containing(box.maxX - 0.02d, box.maxY - 0.02d, box.maxZ - 0.02d);
            for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                if (!level.hasChunkAt(pos)) {
                    return false;
                }
                VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
                if (!shape.isEmpty() && shape.bounds().move(pos).intersects(box)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean footSupported(ServerLevel level, Vec3 spot, double radius) {
        double[][] samples = {{0.0d, 0.0d}, {radius, 0.0d}, {-radius, 0.0d}, {0.0d, radius}, {0.0d, -radius}};
        for (double[] sample : samples) {
            Vec3 at = spot.add(sample[0], 0.0d, sample[1]);
            BlockPos pos = BlockPos.containing(at.x, at.y - 0.02d, at.z);
            if (!level.hasChunkAt(pos) || !level.hasChunkAt(pos.below())) {
                return false;
            }
            Vec3 surface = PeachBranchRuntime.surfaceAt(level, pos, at.x, at.z);
            if (surface == null) {
                surface = PeachBranchRuntime.surfaceAt(level, pos.below(), at.x, at.z);
            }
            if (surface == null || Math.abs(surface.y - spot.y) > 1.0d) {
                return false;
            }
        }
        return true;
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            String dimensionId = level.dimension().location().toString();
            TREES.values().removeIf(tree -> dimensionId.equals(tree.dimensionId));
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        forgetAll();
    }

    public static void forgetDimension(String dimensionId) {
        if (dimensionId == null) {
            return;
        }
        TREES.values().removeIf(tree -> dimensionId.equals(tree.dimensionId));
    }

    public static void forgetAll() {
        TREES.clear();
    }

    public static void forgetChunk(String dimensionId, int chunkX, int chunkZ) {
        TREES.values().removeIf(tree -> dimensionId.equals(tree.dimensionId)
                && overlapsChunk(tree, chunkX, chunkZ));
    }

    private static boolean overlapsChunk(Tree tree, int chunkX, int chunkZ) {
        for (AABB box : boxes(tree)) {
            int minX = net.minecraft.core.SectionPos.blockToSectionCoord((int) Math.floor(box.minX));
            int maxX = net.minecraft.core.SectionPos.blockToSectionCoord((int) Math.floor(box.maxX));
            int minZ = net.minecraft.core.SectionPos.blockToSectionCoord((int) Math.floor(box.minZ));
            int maxZ = net.minecraft.core.SectionPos.blockToSectionCoord((int) Math.floor(box.maxZ));
            if (chunkX >= minX && chunkX <= maxX && chunkZ >= minZ && chunkZ <= maxZ) {
                return true;
            }
        }
        return false;
    }

    private static AABB column(Vec3 center, double radius, double height) {
        return new AABB(center.x - radius, center.y, center.z - radius,
                center.x + radius, center.y + height, center.z + radius);
    }

    private static AABB beam(Vec3 center, Vec3 axis, double length, double width, double height) {
        Vec3 along = axis.normalize().scale(length * 0.5d);
        Vec3 side = PeachCastSupport.sideways(axis).scale(width * 0.5d);
        Vec3[] corners = {
                center.subtract(along).subtract(side),
                center.subtract(along).add(side),
                center.add(along).subtract(side),
                center.add(along).add(side)
        };
        double minX = corners[0].x;
        double maxX = corners[0].x;
        double minZ = corners[0].z;
        double maxZ = corners[0].z;
        for (int index = 1; index < corners.length; index++) {
            minX = Math.min(minX, corners[index].x);
            maxX = Math.max(maxX, corners[index].x);
            minZ = Math.min(minZ, corners[index].z);
            maxZ = Math.max(maxZ, corners[index].z);
        }
        return new AABB(minX, center.y, minZ, maxX, center.y + height, maxZ);
    }

    private static final class Tree {
        private final UUID ownerId;
        private final String dimensionId;
        private final Vec3 origin;
        private final Vec3 facing;
        private final double multiplier;
        private final float contactDamage;
        private final long born;
        private final int life;
        private int dropped;

        private Tree(UUID ownerId, String dimensionId, Vec3 origin, Vec3 facing, long born, int life,
                     double multiplier) {
            this.ownerId = ownerId;
            this.dimensionId = dimensionId;
            this.origin = origin;
            this.facing = facing;
            this.multiplier = multiplier;
            this.contactDamage = 0f;
            this.born = born;
            this.life = life;
        }
    }
}
