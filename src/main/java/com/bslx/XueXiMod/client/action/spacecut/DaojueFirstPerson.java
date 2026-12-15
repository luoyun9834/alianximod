package com.bslx.XueXiMod.client.action.spacecut;

import com.mojang.blaze3d.vertex.PoseStack;

import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;
import com.bslx.XueXiMod.mixin.client.ModelPartCubesAccessor;

import java.util.List;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** 用当前道诀双臂姿态画第一人称双手，并把原持物锚在同一掌心。缺轨时回到原版。 */
public final class DaojueFirstPerson {
    private static final float BLOCK = SpaceCutSampler.PIXEL;
    private static final float ARM_LENGTH = 12.0F;
    /** handheld 第一人称变换。平移单位是 1/16 格，跟原版 ItemTransform 一样。 */
    private static final float[] HANDHELD_ROTATION = {0.0F, -90.0F, 25.0F};
    private static final float[] HANDHELD_TRANSLATION = {1.13F * BLOCK, 3.2F * BLOCK, 1.13F * BLOCK};
    private static final float HANDHELD_SCALE = 0.68F;

    private DaojueFirstPerson() {
    }

    public static void draw(
            ItemInHandRenderer renderer,
            AbstractClientPlayer player,
            float partialTick,
            InteractionHand hand,
            ItemStack stack,
            float equipProgress,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        SpaceCutFrame frame = SpaceCutScope.current();
        PlayerModel<?> model = model(player);
        if (renderer == null || player == null || frame == null || model == null || !DaojuePose.current(frame)) {
            return;
        }
        if (!Float.isFinite(partialTick)) {
            return;
        }
        ItemStack mainStack = hand == InteractionHand.MAIN_HAND ? stack : player.getMainHandItem();
        ItemStack offStack = hand == InteractionHand.OFF_HAND ? stack : player.getOffhandItem();
        ItemStack rightStack = player.getMainArm() == HumanoidArm.RIGHT ? mainStack : offStack;
        ItemStack leftStack = player.getMainArm() == HumanoidArm.LEFT ? mainStack : offStack;
        poseStack.pushPose();
        try {
            drawSide(renderer, player, model, true, frame, rightStack,
                    equipProgress, partialTick, poseStack, buffer, packedLight);
            drawSide(renderer, player, model, false, frame, leftStack,
                    equipProgress, partialTick, poseStack, buffer, packedLight);
            boolean mainHandLeft = player.getMainArm() == HumanoidArm.LEFT;
            com.bslx.XueXiMod.client.action.sequential.SequentialAmplifyGrip.drawFirstPerson(
                    player, partialTick, poseStack, buffer, packedLight, mainHandLeft);
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawSide(
            ItemInHandRenderer renderer,
            AbstractClientPlayer player,
            PlayerModel<?> model,
            boolean rightSide,
            SpaceCutFrame frame,
            ItemStack stack,
            float equipProgress,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        SpaceCutFrame.SpaceCutBone armBone = rightSide ? frame.armRight() : frame.armLeft();
        if (armBone == null) {
            return;
        }
        ModelPart arm = rightSide ? model.rightArm : model.leftArm;
        ModelPart sleeve = rightSide ? model.rightSleeve : model.leftSleeve;
        if (arm == null) {
            return;
        }
        float[] palm = palmLocal(arm, rightSide);
        OpenMatrix4f placed = shoulderMatrix(armBone);
        poseStack.pushPose();
        try {
            SpaceCutMatrices.apply(poseStack, placed);
            if (!player.isInvisible()) {
                renderPart(player, arm, sleeve, rightSide, poseStack, buffer, packedLight);
            }
            if (stack != null && !stack.isEmpty()) {
                poseStack.pushPose();
                try {
                    poseStack.translate(palm[0] * BLOCK, palm[1] * BLOCK, palm[2] * BLOCK);
                    poseStack.translate(-handheldPalmShift(rightSide, 0), -handheldPalmShift(rightSide, 1), -handheldPalmShift(rightSide, 2));
                    renderer.renderItem(
                            player,
                            stack,
                            rightSide ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                            !rightSide,
                            poseStack,
                            buffer,
                            packedLight);
                } finally {
                    poseStack.popPose();
                }
            }
        } finally {
            poseStack.popPose();
        }
    }

    /** 肩矩阵只把模型像素转成格一次。臂网格自带的 1/16 不再乘。 */
    static OpenMatrix4f shoulderMatrix(SpaceCutFrame.SpaceCutBone arm) {
        return SpaceCutMatrices.placeCamera(arm);
    }

    static float[] wristBlock(SpaceCutFrame.SpaceCutBone arm, float palmX, float palmY, float palmZ) {
        OpenMatrix4f placed = shoulderMatrix(arm);
        return new float[] {
                placed.m30 + (placed.m00 * palmX + placed.m10 * palmY + placed.m20 * palmZ) * BLOCK,
                placed.m31 + (placed.m01 * palmX + placed.m11 * palmY + placed.m21 * palmZ) * BLOCK,
                placed.m32 + (placed.m02 * palmX + placed.m12 * palmY + placed.m22 * palmZ) * BLOCK
        };
    }

    /** 宽臂掌心是原版箱体中心；细臂按盒子偏移保持实际握点。 */
    static float[] palmLocal(ModelPart arm, boolean rightSide) {
        if (arm == null) {
            return fallbackPalm(rightSide, false);
        }
        List<ModelPart.Cube> cubes = ((ModelPartCubesAccessor) (Object) arm).xuexiCubes();
        if (cubes == null || cubes.isEmpty() || cubes.get(0) == null) {
            return fallbackPalm(rightSide, false);
        }
        ModelPart.Cube cube = cubes.get(0);
        float width = cube.maxX - cube.minX;
        boolean slim = Math.abs(width - 3.0F) < 0.01F;
        return new float[] {
                (cube.minX + cube.maxX) * 0.5F,
                (cube.minY + cube.maxY) * 0.5F,
                (cube.minZ + cube.maxZ) * 0.5F,
                slim ? 1.0F : 0.0F
        };
    }

    static float[] fallbackPalm(boolean rightSide, boolean slim) {
        float lowerAcross = rightSide ? (slim ? -2.0F : -3.0F) : -1.0F;
        float width = slim ? 3.0F : 4.0F;
        return new float[] {lowerAcross + width * 0.5F, 4.0F, 0.0F, slim ? 1.0F : 0.0F};
    }

    /** 测试杖走 handheld 第一人称变换后，相对掌心的握点偏移。 */
    static float handheldPalmShift(boolean rightSide, int axis) {
        float side = rightSide ? 1.0F : -1.0F;
        float across = side * HANDHELD_TRANSLATION[0];
        float upward = HANDHELD_TRANSLATION[1];
        float forward = HANDHELD_TRANSLATION[2];
        float yaw = (float) Math.toRadians(side * HANDHELD_ROTATION[1]);
        float roll = (float) Math.toRadians(side * HANDHELD_ROTATION[2]);
        float yawedAcross = (float) (Math.cos(yaw) * across + Math.sin(yaw) * forward);
        float yawedForward = (float) (-Math.sin(yaw) * across + Math.cos(yaw) * forward);
        float rolledUpward = (float) (Math.cos(roll) * upward - Math.sin(roll) * yawedAcross);
        float rolledAcross = (float) (Math.sin(roll) * upward + Math.cos(roll) * yawedAcross);
        float[] shifted = {rolledAcross * HANDHELD_SCALE, rolledUpward * HANDHELD_SCALE, yawedForward * HANDHELD_SCALE};
        return shifted[axis];
    }

    private static void renderPart(
            AbstractClientPlayer player,
            ModelPart arm,
            ModelPart sleeve,
            boolean rightSide,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        float savedArmX = arm.x;
        float savedArmY = arm.y;
        float savedArmZ = arm.z;
        float savedArmPitch = arm.xRot;
        float savedArmYaw = arm.yRot;
        float savedArmRoll = arm.zRot;
        float savedSleeveX = sleeve == null ? 0.0F : sleeve.x;
        float savedSleeveY = sleeve == null ? 0.0F : sleeve.y;
        float savedSleeveZ = sleeve == null ? 0.0F : sleeve.z;
        float savedSleevePitch = sleeve == null ? 0.0F : sleeve.xRot;
        float savedSleeveYaw = sleeve == null ? 0.0F : sleeve.yRot;
        float savedSleeveRoll = sleeve == null ? 0.0F : sleeve.zRot;
        try {
            neutral(arm);
            arm.render(poseStack, buffer.getBuffer(RenderType.entitySolid(player.getSkinTextureLocation())), packedLight, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            if (sleeve != null && player.isModelPartShown(rightSide ? net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE : net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE)) {
                neutral(sleeve);
                sleeve.render(poseStack, buffer.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation())), packedLight, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            }
        } finally {
            arm.x = savedArmX;
            arm.y = savedArmY;
            arm.z = savedArmZ;
            arm.xRot = savedArmPitch;
            arm.yRot = savedArmYaw;
            arm.zRot = savedArmRoll;
            if (sleeve != null) {
                sleeve.x = savedSleeveX;
                sleeve.y = savedSleeveY;
                sleeve.z = savedSleeveZ;
                sleeve.xRot = savedSleevePitch;
                sleeve.yRot = savedSleeveYaw;
                sleeve.zRot = savedSleeveRoll;
            }
        }
    }

    private static void neutral(ModelPart part) {
        part.x = 0.0F;
        part.y = 0.0F;
        part.z = 0.0F;
        part.xRot = 0.0F;
        part.yRot = 0.0F;
        part.zRot = 0.0F;
    }

    private static PlayerModel<?> model(AbstractClientPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (player == null || minecraft == null || minecraft.getEntityRenderDispatcher() == null) {
            return null;
        }
        EntityRenderer<?> renderer = minecraft.getEntityRenderDispatcher().getRenderer(player);
        if (renderer instanceof PlayerRenderer playerRenderer) {
            return playerRenderer.getModel();
        }
        return null;
    }
}
