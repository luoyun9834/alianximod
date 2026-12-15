package com.bslx.XueXiMod.training;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 放置测试假人。服务端校验通过并成功生成后才消耗。 */
public class TrainingDummyItem extends Item {
    public TrainingDummyItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        Player player = context.getPlayer();
        BlockPos support = context.getClickedPos();
        if (!level.getBlockState(support).isFaceSturdy(level, support, context.getClickedFace())) {
            return InteractionResult.FAIL;
        }
        BlockPos feet = support.relative(context.getClickedFace());
        Vec3 location = Vec3.atBottomCenterOf(feet);
        AABB body = new AABB(location.x - 0.35D, location.y, location.z - 0.35D,
                location.x + 0.35D, location.y + 1.8D, location.z + 0.35D);
        if (!serverLevel.getWorldBorder().isWithinBounds(feet)
                || !serverLevel.isEmptyBlock(feet)
                || !serverLevel.isEmptyBlock(feet.above())
                || !serverLevel.noCollision(body)) {
            return InteractionResult.FAIL;
        }
        if (!serverLevel.getEntities(null, body).isEmpty()) {
            return InteractionResult.FAIL;
        }
        float bodyYaw = player == null ? 0.0F : player.getYRot() + 180.0F;
        TrainingDummyEntity dummy = TrainingDummyEntity.createAt(serverLevel, location, bodyYaw,
                player == null ? null : player.getUUID());
        if (dummy == null || !serverLevel.addFreshEntity(dummy)) {
            return InteractionResult.FAIL;
        }
        dummy.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(feet), MobSpawnType.SPAWN_EGG,
                null, null);
        if (player == null || !player.getAbilities().instabuild) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }
}
