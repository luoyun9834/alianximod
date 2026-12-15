package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.player.MagicPool;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.balance.BalanceDisplay;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.technique.release.firecast.DamagePermission;
import com.bslx.XueXiMod.shu.technique.release.relations.HarmPolicy;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;

import java.util.ArrayList;
import java.util.List;

/** 六式共用的施法资格、瞄准和法力。失败提示不扣费。 */
final class PeachCastSupport {
    private PeachCastSupport() {
    }

    static boolean ready(ServerPlayer player, String techniqueId) {
        Technique technique = TechniqueManager.getById(techniqueId);
        return player != null && player.isAlive() && technique != null
                && PlayerShuData.get(player).isUnlocked(technique);
    }

    static boolean charge(ServerPlayer player, String techniqueId, int fallback) {
        int cost = mana(techniqueId, fallback);
        if (!MagicPool.trySpend(player, cost, true)) {
            return false;
        }
        if (cost > 0) {
            MagicPool.showBalance(player);
        }
        return true;
    }

    static boolean affordable(ServerPlayer player, String techniqueId, int fallback) {
        return MagicPool.canAfford(player, mana(techniqueId, fallback));
    }

    static int mana(String techniqueId, int fallback) {
        return Math.max(0, BalanceDisplay.mana(techniqueId, BalanceKeys.MANA_COST, fallback));
    }

    static boolean legal(ServerPlayer player, LivingEntity target) {
        return DamagePermission.allows(player, target) && !HarmPolicy.denies(player, target);
    }

    static boolean controlImmune(LivingEntity target) {
        return target instanceof EnderDragon || target instanceof WitherBoss || target.getType() == EntityType.WARDEN;
    }

    static Vec3 horizontal(Vec3 look) {
        Vec3 flat = new Vec3(look.x, 0.0d, look.z);
        if (flat.lengthSqr() < 1.0E-6d) {
            return new Vec3(0.0d, 0.0d, 1.0d);
        }
        return flat.normalize();
    }

    static Vec3 sideways(Vec3 facing) {
        return new Vec3(-facing.z, 0.0d, facing.x);
    }

    static BlockHitResult ground(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        return player.serverLevel().clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
    }

    /** 只接受朝上的命中面，中心取该格碰撞顶面，不把方块上方的空气当落点。 */
    static Vec3 upwardCenter(ServerLevel level, BlockHitResult hit) {
        if (level == null || hit == null || hit.getType() != HitResult.Type.BLOCK
                || hit.getDirection() != Direction.UP) {
            return null;
        }
        net.minecraft.core.BlockPos pos = hit.getBlockPos();
        Vec3 surface = PeachBranchRuntime.surfaceAt(level, pos, pos.getX() + 0.5d, pos.getZ() + 0.5d);
        if (surface == null) {
            return null;
        }
        return new Vec3(pos.getX() + 0.5d, surface.y, pos.getZ() + 0.5d);
    }

    /** 有冻结点时先用它的承托，没有才按当前准星选朝上的地面。 */
    static Vec3 frozenOrGround(ServerLevel level, ServerPlayer player, Vec3 frozen, double range) {
        if (frozen != null) {
            Vec3 landed = PeachPetalPublish.landing(level, frozen, null);
            if (landed != null) {
                return landed;
            }
            double drop = Math.max(4.0d, range);
            BlockHitResult below = level.clip(new ClipContext(frozen, frozen.subtract(0.0d, drop, 0.0d),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            return upwardCenter(level, below);
        }
        return upwardCenter(level, ground(player, range));
    }

    static Vec3 aim(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        EntityHitResult entity = entity(player, end);
        if (entity != null) {
            return entity.getEntity().getBoundingBox().getCenter();
        }
        BlockHitResult block = player.serverLevel().clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return block.getType() == HitResult.Type.BLOCK ? block.getLocation() : end;
    }

    static EntityHitResult entity(ServerPlayer player, Vec3 end) {
        return entityBefore(player, end, Double.MAX_VALUE);
    }

    static EntityHitResult entityBefore(ServerPlayer player, Vec3 end, double blockDistanceSquared) {
        return entityBefore(player, player.getEyePosition(), end, blockDistanceSquared);
    }

    private static EntityHitResult entityBefore(ServerPlayer player, Vec3 eye, Vec3 end, double blockDistanceSquared) {
        AABB bounds = new AABB(eye, end).inflate(1.0d);
        EntityHitResult closest = null;
        double best = Math.min(eye.distanceToSqr(end), blockDistanceSquared);
        for (LivingEntity candidate : player.serverLevel().getEntitiesOfClass(LivingEntity.class, bounds,
                target -> legal(player, target))) {
            AABB expanded = candidate.getBoundingBox().inflate(0.3d);
            if (!PeachAimClip.reachable(expanded, eye, end)) {
                continue;
            }
            Vec3 hitPoint = expanded.contains(eye) ? eye : expanded.clip(eye, end).orElse(eye);
            double distance = eye.distanceToSqr(hitPoint);
            if (distance < best) {
                best = distance;
                closest = new EntityHitResult(candidate, hitPoint);
            }
        }
        return closest;
    }

    static void tell(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal("\u00a7c" + message), true);
    }

    static List<LivingEntity> around(ServerLevel level, ServerPlayer player, Vec3 center, double radius) {
        double squared = radius * radius;
        List<LivingEntity> found = new ArrayList<>();
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(center, center).inflate(radius), target -> legal(player, target))) {
            if (candidate.getBoundingBox().getCenter().distanceToSqr(center) <= squared) {
                found.add(candidate);
            }
        }
        return found;
    }

    static LivingEntity firstAlong(ServerPlayer player, Vec3 from, Vec3 to, double blockDistance) {
        EntityHitResult hit = entityBefore(player, from, to, blockDistance * blockDistance);
        if (hit == null || !(hit.getEntity() instanceof LivingEntity living)) {
            return null;
        }
        return living;
    }
}
