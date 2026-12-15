package com.bslx.XueXiMod.shu.technique.release.barrier;

import com.bslx.XueXiMod.player.MagicPool;
import com.bslx.XueXiMod.npc.daozhang.DaozhangEntity;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.castpose.DaojueCastPose;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantmentSnapshot;
import com.bslx.XueXiMod.shu.technique.release.ReleaseInput;
import com.bslx.XueXiMod.shu.technique.release.bind.PublicationAttempt;
import com.bslx.XueXiMod.shu.technique.release.contact.ContactPolicy;
import com.bslx.XueXiMod.shu.technique.release.entity.ReleaseEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 同一波次先预检再一起放墙。任何一面放不下，这一波不移动、不扣生成费。 */
public final class BarrierService {
    private static final ArrayList<BarrierBody> ACTIVE = new ArrayList<>();
    private static final java.util.HashSet<String> PLACED_THIS_TICK = new java.util.HashSet<>();
    private static int placedTick = Integer.MIN_VALUE;

    private BarrierService() {
    }

    /** 用基准输入放墙。任一面放不下时不移动、不扣生成费。 */
    public static boolean tryPlace(ServerPlayer player, BarrierDefinition definition, int copies, EnchantmentSnapshot snapshot) {
        return tryPlace(player, definition, copies, snapshot, ReleaseInput.BASE);
    }

    /** 先预检再一起放墙。未预留时扣生成费，实体提交失败再退回。 */
    public static boolean tryPlace(ServerPlayer player, BarrierDefinition definition, int copies, EnchantmentSnapshot snapshot,
                                   ReleaseInput input) {
        return releasePlace(player, definition, copies, snapshot, null, null, false, null, input);
    }

    /** 生成费已由父会话预留。墙放在接触点，朝向用冻结方向。 */
    public static boolean tryPlaceReserved(ServerPlayer player, BarrierDefinition definition, int copies,
                                           EnchantmentSnapshot snapshot, Vec3 feet, Vec3 look, String claimSuffix) {
        return tryPlaceReserved(player, definition, copies, snapshot, feet, look, claimSuffix, ReleaseInput.BASE);
    }

    /** 生成费已由父会话预留。失败不在这里退款，交回父会话处理。 */
    public static boolean tryPlaceReserved(ServerPlayer player, BarrierDefinition definition, int copies,
                                           EnchantmentSnapshot snapshot, Vec3 feet, Vec3 look, String claimSuffix,
                                           ReleaseInput input) {
        return releasePlace(player, definition, copies, snapshot, feet, look, true, claimSuffix, input);
    }

    private static boolean releasePlace(ServerPlayer player, BarrierDefinition definition, int copies,
                                        EnchantmentSnapshot snapshot, Vec3 feet, Vec3 look, boolean reserved,
                                        String claimSuffix, ReleaseInput input) {
        if (player == null || definition == null || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        int count = Math.max(1, copies);
        int nowTick = level.getServer().getTickCount();
        if (placedTick != nowTick) {
            PLACED_THIS_TICK.clear();
            placedTick = nowTick;
        }
        String claim = player.getUUID() + ":" + definition.width() + ":" + definition.forward();
        if (claimSuffix != null) {
            claim = claim + ":" + claimSuffix;
        }
        if (PLACED_THIS_TICK.contains(claim)) {
            return true;
        }
        ReleaseInput frozen = input == null ? ReleaseInput.BASE : input;
        BarrierDefinition derived = definition.withInput(frozen);
        Vec3 feetAt = feet == null ? player.position() : feet;
        Vec3 aim = look == null ? player.getLookAngle() : look;
        double[] facing = horizontalFacing(aim, player.getYRot());
        AxisAlignedWall wall = placeBox(feetAt, aim, player.getYRot(), derived);
        List<Shift> shifts = new ArrayList<>();
        if (!planShifts(level, wall, player, shifts)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§c水墙里没有安全的让出位置，这次没有释放"));
            return false;
        }
        int unitCost = definition.balanceId().isEmpty()
                ? definition.spawnCost()
                : SpecialBalance.mana(definition.balanceId(), BalanceKeys.SPAWN_MANA_COST, definition.spawnCost());
        Integer totalBill = exactBill(unitCost, count);
        if (totalBill == null) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§c这次的份数或费用超出可表示范围，没有释放"));
            return false;
        }
        int bill = totalBill;
        if (!reserved && !MagicPool.trySpend(player, bill)) {
            return false;
        }
        if (!reserved && bill > 0) {
            MagicPool.showBalance(player);
        }
        int now = level.getServer().getTickCount();
        int scaledLife = derived.lifetimeTicks();
        int lifeEnd = scaledLife > 0 ? ReleaseInput.expiryTick(now, scaledLife) : now + scaledLife;
        List<BarrierBody> spawned = new ArrayList<>();
        try {
            for (int copy = 0; copy < count; copy++) {
                BarrierBody body = ReleaseEntities.BARRIER.get().create(level);
                if (body == null) {
                    rollback(spawned);
                    if (!reserved) {
                        MagicPool.restore(player, bill);
                    }
                    return false;
                }
                body.configure(player.getUUID(), wall, lifeEnd,
                        now + definition.upkeepPeriod(), definition.upkeepCost(), snapshot, derived.deflectsProjectiles());
                if (BarrierDefinition.CURTAIN_ID.equals(definition.balanceId())) {
                    body.armAdvance(facing[0], facing[1], now);
                }
                if (!level.addFreshEntity(body)) {
                    rollback(spawned);
                    if (!reserved) {
                        MagicPool.restore(player, bill);
                    }
                    return false;
                }
                DaojueCastPose.published(player);
                spawned.add(body);
                ACTIVE.add(body);
                body.openDeflection();
            }
        } catch (RuntimeException failure) {
            if (reserved) {
                notePlacedCopies(spawned.size());
            }
            throw failure;
        }
        if (reserved) {
            notePlacedCopies(spawned.size());
        }
        for (Shift shift : shifts) {
            Vec3 delta = shift.destination.subtract(shift.root.position());
            shift.root.setPos(shift.destination.x, shift.destination.y, shift.destination.z);
            nudgePassengers(shift.root, delta);
        }
        PLACED_THIS_TICK.add(claim);
        return true;
    }

    /** 已配置单价乘份数。溢出或负数账单返回空，调用方在扣款和实体提交前拒绝。0 仍是 0。 */
    private static Integer exactBill(int unitCost, int copyCount) {
        if (unitCost < 0 || copyCount < 0) {
            return null;
        }
        try {
            return Math.multiplyExact(unitCost, copyCount);
        } catch (ArithmeticException overflow) {
            return null;
        }
    }

    private static void notePlacedCopies(int placedCount) {
        for (int placedOrdinal = 0; placedOrdinal < placedCount; placedOrdinal++) {
            PublicationAttempt.reportPlacedCopy(placedOrdinal);
        }
    }

    /** 主人离线或失效时丢掉他仍在活动的墙。 */
    public static void closeOwned(ServerPlayer player) {
        if (player == null) {
            return;
        }
        for (int index = ACTIVE.size() - 1; index >= 0; index--) {
            BarrierBody body = ACTIVE.get(index);
            if (player.getUUID().equals(body.ownerId())) {
                body.discard();
            }
        }
    }

    /** 墙移除后退出活动表。 */
    public static void forget(BarrierBody body) {
        ACTIVE.remove(body);
    }

    /** 当前活动墙。调用方只读，不借这张表提交费用。 */
    public static List<BarrierBody> active() {
        return ACTIVE;
    }

    /** 道长水墙使用与玩家墙相同的安全让出预检。敌对者无法让出则返回假。 */
    public static boolean planForNpc(ServerLevel level, AxisAlignedWall wall, DaozhangEntity caster) {
        if (level == null || wall == null || caster == null) {
            return false;
        }
        return planShifts(level, wall, caster.getUUID(), new ArrayList<>());
    }

    /** 水墙进世界后加入现有活动表。 */
    public static void track(BarrierBody body) {
        if (body != null && !ACTIVE.contains(body)) {
            ACTIVE.add(body);
        }
    }

    /** 按玩家当前位置和视线算出基准墙盒。只计算，不放实体、不收费。 */
    public static AxisAlignedWall place(ServerPlayer player, BarrierDefinition definition) {
        return place(player, definition, ReleaseInput.BASE);
    }

    /** 按玩家当前位置和链输入算出墙盒。 */
    public static AxisAlignedWall place(ServerPlayer player, BarrierDefinition definition, ReleaseInput input) {
        return placeAt(player.position(), player.getLookAngle(), player.getYRot(), definition, input);
    }

    /** 按给定落点和朝向算出基准墙盒。 */
    public static AxisAlignedWall placeAt(Vec3 feet, Vec3 look, float bodyYaw, BarrierDefinition definition) {
        return placeAt(feet, look, bodyYaw, definition, ReleaseInput.BASE);
    }

    /** 按给定落点、朝向和链输入算出墙盒。 */
    public static AxisAlignedWall placeAt(Vec3 feet, Vec3 look, float bodyYaw, BarrierDefinition definition, ReleaseInput input) {
        return placeBox(feet, look, bodyYaw, definition.withInput(input));
    }

    private static AxisAlignedWall placeBox(Vec3 feet, Vec3 look, float bodyYaw, BarrierDefinition definition) {
        double[] facing = horizontalFacing(look, bodyYaw);
        double faceX = facing[0];
        double faceZ = facing[1];
        boolean thinX = faceX != 0.0D;
        double centerX = feet.x + faceX * definition.forward();
        double centerZ = feet.z + faceZ * definition.forward();
        double bottom = feet.y;
        double halfWidth = definition.width() * 0.5;
        double halfThick = definition.thickness() * 0.5;
        AABB box = thinX
                ? new AABB(centerX - halfThick, bottom, centerZ - halfWidth,
                centerX + halfThick, bottom + definition.height(), centerZ + halfWidth)
                : new AABB(centerX - halfWidth, bottom, centerZ - halfThick,
                centerX + halfWidth, bottom + definition.height(), centerZ + halfThick);
        return new AxisAlignedWall(box);
    }

    /** 墙面朝向。水平分量先归一，再吸到 X 或 Z 轴，保证薄墙仍然轴对齐。 */
    private static double[] horizontalFacing(Vec3 look, float bodyYaw) {
        Vec3 aim = look == null ? Vec3.ZERO : look;
        double flatReach = Math.sqrt(aim.x * aim.x + aim.z * aim.z);
        double faceX;
        double faceZ;
        if (flatReach < 0.2D) {
            double radians = Math.toRadians(bodyYaw);
            faceX = -Math.sin(radians);
            faceZ = Math.cos(radians);
        } else {
            faceX = aim.x / flatReach;
            faceZ = aim.z / flatReach;
        }
        if (Math.abs(faceX) >= Math.abs(faceZ)) {
            faceX = Math.signum(faceX == 0.0D ? 1.0D : faceX);
            faceZ = 0.0D;
        } else {
            faceZ = Math.signum(faceZ == 0.0D ? 1.0D : faceZ);
            faceX = 0.0D;
        }
        return new double[] {faceX, faceZ};
    }

    private static boolean planShifts(ServerLevel level, AxisAlignedWall wall, ServerPlayer caster, List<Shift> shifts) {
        return caster != null && planShifts(level, wall, caster.getUUID(), shifts);
    }

    private static boolean planShifts(ServerLevel level, AxisAlignedWall wall, UUID ownerId, List<Shift> shifts) {
        AABB area = wall.box().inflate(1.0);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, area, Entity::isAlive)) {
            Entity root = living.getRootVehicle();
            if (!root.getBoundingBox().intersects(wall.box())) {
                continue;
            }
            if (ContactPolicy.mayBodyPass(ownerId, root)) {
                continue;
            }
            if (alreadyShifted(shifts, root)) {
                continue;
            }
            Vec3 destination = escape(level, wall.box(), root);
            if (destination == null) {
                return false;
            }
            shifts.add(new Shift(root, destination));
        }
        return true;
    }

    private static boolean alreadyShifted(List<Shift> shifts, Entity root) {
        for (Shift shift : shifts) {
            if (shift.root == root) {
                return true;
            }
        }
        return false;
    }

    private static Vec3 escape(ServerLevel level, AABB wall, Entity root) {
        AABB body = root.getBoundingBox();
        double[] offsets = new double[] {
                wall.maxX - body.minX + 0.05, -(body.maxX - wall.minX + 0.05),
                wall.maxZ - body.minZ + 0.05, -(body.maxZ - wall.minZ + 0.05),
                wall.maxY - body.minY + 0.05, -(body.maxY - wall.minY + 0.05)
        };
        int[] axis = new int[] {0, 0, 2, 2, 1, 1};
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        for (int index = 0; index < offsets.length; index++) {
            double distance = Math.abs(offsets[index]);
            if (distance >= bestDistance) {
                continue;
            }
            Vec3 moved = move(root.position(), axis[index], offsets[index]);
            AABB destination = body.move(moved.x - root.getX(), moved.y - root.getY(), moved.z - root.getZ());
            if (destination.minY < level.getMinBuildHeight()) {
                continue;
            }
            if (!level.noCollision(root, destination) || destination.intersects(wall) || hitsActiveWall(destination)) {
                continue;
            }
            best = index;
            bestDistance = distance;
        }
        if (best < 0) {
            return null;
        }
        return move(root.position(), axis[best], offsets[best]);
    }

    private static boolean hitsActiveWall(AABB destination) {
        for (BarrierBody body : ACTIVE) {
            if (body.active() && destination.intersects(body.wall().box())) {
                return true;
            }
        }
        return false;
    }

    private static Vec3 move(Vec3 origin, int axis, double offset) {
        if (axis == 0) {
            return origin.add(offset, 0.0, 0.0);
        }
        if (axis == 1) {
            return origin.add(0.0, offset, 0.0);
        }
        return origin.add(0.0, 0.0, offset);
    }

    private static void nudgePassengers(Entity root, Vec3 delta) {
        for (Entity passenger : root.getPassengers()) {
            passenger.setPos(passenger.getX() + delta.x, passenger.getY() + delta.y, passenger.getZ() + delta.z);
            nudgePassengers(passenger, delta);
        }
    }

    private static void rollback(List<BarrierBody> spawned) {
        for (BarrierBody body : spawned) {
            body.discard();
        }
    }

    private static final class Shift {
        final Entity root;
        final Vec3 destination;

        Shift(Entity root, Vec3 destination) {
            this.root = root;
            this.destination = destination;
        }
    }
}
