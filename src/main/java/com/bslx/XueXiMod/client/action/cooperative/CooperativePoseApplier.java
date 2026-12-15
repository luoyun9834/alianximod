package com.bslx.XueXiMod.client.action.cooperative;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import com.bslx.XueXiMod.client.action.PoseWriteRoute;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimClient;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 把确认曲线写进共享人体模型。根偏航只转模型，不移动实体脚点，也不改相机。
 * Blockbench 的 Y 朝上、面向 -Z；模型部件在 Y 朝下的空间里使用相反的三个欧拉角。
 * 根偏航不经过矩阵反解，完整 360 度曲线按原角度交给渲染栈。
 */
public final class CooperativePoseApplier {
    private static HumanoidModel<?> pendingModel;
    private static float pendingSpinRadians;

    private CooperativePoseApplier() {
    }

    public static float rootSpinRadians(CooperativePose pose) {
        return CooperativePoseMap.rootSpinRadians(pose);
    }

    public static void apply(HumanoidModel<?> model, LivingEntity living, float partialTick) {
        write(model, living, partialTick, false);
    }

    /** 原版第一人称没有 Player Animator 的模型写入，手部仍用同一映射摆放。 */
    public static void applyVanillaHands(HumanoidModel<?> model, LivingEntity living, float partialTick) {
        write(model, living, partialTick, true);
    }

    private static void write(HumanoidModel<?> model, LivingEntity living, float partialTick, boolean vanillaHands) {
        if (model == null) {
            return;
        }
        CooperativePose pose = CooperativeActionViews.pose(living, partialTick);
        if (pose == null) {
            discardPending(model);
            return;
        }
        pendingModel = model;
        pendingSpinRadians = rootSpinRadians(pose);
        if (!placesMainBones(living, vanillaHands)) {
            return;
        }
        place(model.body, CooperativePoseMap.Part.TORSO, pose);
        place(model.head, CooperativePoseMap.Part.HEAD, pose);
        place(model.hat, CooperativePoseMap.Part.HEAD, pose);
        place(model.rightArm, CooperativePoseMap.Part.RIGHT_ARM, pose);
        place(model.leftArm, CooperativePoseMap.Part.LEFT_ARM, pose);
        place(model.rightLeg, CooperativePoseMap.Part.RIGHT_LEG, pose);
        place(model.leftLeg, CooperativePoseMap.Part.LEFT_LEG, pose);
        if (model instanceof PlayerModel<?> playerModel) {
            copyPart(playerModel.body, playerModel.jacket);
            copyPart(playerModel.rightArm, playerModel.rightSleeve);
            copyPart(playerModel.leftArm, playerModel.leftSleeve);
            copyPart(playerModel.rightLeg, playerModel.rightPants);
            copyPart(playerModel.leftLeg, playerModel.leftPants);
        }
    }

    private static boolean placesMainBones(LivingEntity living, boolean vanillaHands) {
        if (!(living instanceof Player player)) {
            return true;
        }
        ResourceLocation action = CooperativeActionViews.actionOf(player);
        boolean owns = PlayerAnimClient.ownsLegacy(player, action);
        return PoseWriteRoute.placesLegacyMainBones(
                PoseWriteRoute.mainBones(owns, owns && !vanillaHands, vanillaHands));
    }

    public static void spinSubmittedModel(Object rendered, PoseStack poseStack) {
        if (pendingModel == null || rendered != pendingModel || poseStack == null) {
            return;
        }
        pendingModel = null;
        poseStack.mulPose(Axis.YP.rotation(pendingSpinRadians));
    }

    public static void discardPending(Object rendered) {
        if (pendingModel == rendered) {
            pendingModel = null;
        }
    }

    private static void place(ModelPart part, CooperativePoseMap.Part bone, CooperativePose pose) {
        if (part == null) {
            return;
        }
        CooperativePoseMap.Placement placed = CooperativePoseMap.placement(bone, pose);
        part.x = placed.x();
        part.y = placed.y();
        part.z = placed.z();
        part.xRot = placed.pitch();
        part.yRot = placed.yaw();
        part.zRot = placed.roll();
    }

    private static void copyPart(ModelPart source, ModelPart destination) {
        if (source == null || destination == null) {
            return;
        }
        destination.x = source.x;
        destination.y = source.y;
        destination.z = source.z;
        destination.xRot = source.xRot;
        destination.yRot = source.yRot;
        destination.zRot = source.zRot;
    }
}
