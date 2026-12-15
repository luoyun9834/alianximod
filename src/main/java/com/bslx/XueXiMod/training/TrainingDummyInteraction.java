package com.bslx.XueXiMod.training;

import com.bslx.XueXiMod.item.SkillCarrier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** 试炼傀儡右键与空手施法的共享判断。不依赖实体实例，避免离线校验初始化注册表。 */
public final class TrainingDummyInteraction {
    private TrainingDummyInteraction() {
    }

    public static boolean readsReport(Player player, InteractionHand hand) {
        return readsReport(hand == InteractionHand.MAIN_HAND, SkillCarrier.canRelease(player.getMainHandItem()));
    }

    /** 主手且物品本身不能施法时才读记录。副手一律不接管。 */
    public static boolean readsReport(boolean mainHand, boolean mainHandCanRelease) {
        return mainHand && !mainHandCanRelease;
    }

    public static boolean recoversDummy(Player player) {
        return recoversDummy(player.isShiftKeyDown(), player.getMainHandItem().isEmpty());
    }

    /** 只有空主手潜行才回收，持物潜行仍只查看。 */
    public static boolean recoversDummy(boolean sneaking, boolean mainHandEmpty) {
        return sneaking && mainHandEmpty;
    }

    /** 准星已经由原版选中可交互距离内的傀儡时，空手右键不再同时操纵剑。 */
    public static boolean blocksEmptyCast(@Nullable ItemStack mainHand, @Nullable HitResult hit) {
        boolean aimed = hit instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof TrainingDummyEntity;
        return blocksEmptyCast(mainHand != null && mainHand.isEmpty(), aimed);
    }

    public static boolean blocksEmptyCast(boolean mainHandEmpty, boolean aimedAtTrainingDummy) {
        return mainHandEmpty && aimedAtTrainingDummy;
    }

    /** 服务端空手特例：只有主手为空且准星实际打到可交互距离内的傀儡时拦截。 */
    public static boolean aimedAtDummy(ServerPlayer player) {
        if (player == null || player.serverLevel() == null) {
            return false;
        }
        double reach = 5.0D;
        Vec3 eye = player.getEyePosition();
        Vec3 limit = eye.add(player.getLookAngle().scale(reach));
        AABB sweep = new AABB(eye, limit).inflate(1.0D);
        for (TrainingDummyEntity dummy : player.serverLevel().getEntitiesOfClass(TrainingDummyEntity.class, sweep,
                candidate -> candidate.isAlive() && !candidate.isRemoved())) {
            AABB bounds = dummy.getBoundingBox().inflate(0.25D);
            if (bounds.contains(eye)) {
                return true;
            }
            var hit = bounds.clip(eye, limit);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) <= reach * reach) {
                return true;
            }
        }
        return false;
    }
}
