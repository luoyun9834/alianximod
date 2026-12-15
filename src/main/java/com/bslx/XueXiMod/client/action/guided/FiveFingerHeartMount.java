package com.bslx.XueXiMod.client.action.guided;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 五指拳心剑的悬剑。悬停、前送和剑尖共用同一条身体空间轨迹。
 * 模型单位按 16 像素一格。悬停锚点是主手侧 0.75、脚底以上 2.0、身后 0.875。
 */
public final class FiveFingerHeartMount {
    private static final float HOVER_SIDE = 12.0F / 16.0F;
    private static final float HOVER_UP = 32.0F / 16.0F;
    private static final float HOVER_BEHIND = 14.0F / 16.0F;
    private static final float SEND_SIDE = 2.0F / 16.0F;
    private static final float SEND_DOWN = 6.0F / 16.0F;
    /** 五拍沿面朝方向的最远前送，单位是格。第 4、5 拍不再补预览里的后蓄。 */
    private static final float[] BEAT_REACH = {
            0.0F, 17.5F / 16.0F, 19.25F / 16.0F, 21.25F / 16.0F, 25.5F / 16.0F, 32.0F / 16.0F
    };
    private static final float SEND_START = 0.08F;
    private static final float SEND_END = 0.30F;
    private static final float HOLD_END = 0.42F;
    private static final float RETURN_END = 0.92F;
    private static final float FINAL_HEAD_LIFT = 37.0F;
    /** 原版第三人称剑尖在展示变换后大致朝上、略向后。 */
    private static final float THIRD_TIP_PITCH = -80.0F;
    private static final float THIRD_TIP_YAW = 180.0F;
    /** 第一人称先绕 Y 再绕 Z，剑尖大致朝前，并留在准星外侧。 */
    private static final float FIRST_TIP_YAW = -78.0F;
    private static final float FIRST_TIP_ROLL = 18.0F;

    private FiveFingerHeartMount() {
    }

    public static void drawThirdPerson(ItemInHandRenderer renderer, Player player, PoseStack poseStack,
                                       MultiBufferSource buffers, int packedLight, float partialTick) {
        ItemStack sword = FiveFingerHeartPose.sword(player);
        FiveFingerHeartPose.Stance stance = FiveFingerHeartPose.stance(player);
        if (renderer == null || sword.isEmpty() || stance == null || player.level() == null) {
            return;
        }
        long now = player.level().getGameTime();
        boolean mirror = FiveFingerHeartPose.mainHandMirrored(player);
        Sample sample = sample(player, now, partialTick);
        poseStack.pushPose();
        try {
            poseStack.translate(sample.side(), sample.up(), sample.forward());
            poseStack.mulPose(Axis.XP.rotationDegrees(THIRD_TIP_PITCH + 80.0F * sample.level()));
            poseStack.mulPose(Axis.YP.rotationDegrees(THIRD_TIP_YAW));
            poseStack.mulPose(Axis.ZP.rotationDegrees((mirror ? -16.0F : 16.0F) * (1.0F - sample.level())));
            poseStack.translate(0.0F, 0.42F, 0.06F);
            renderer.renderItem(player, sword, mirror
                            ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                            : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    mirror, poseStack, buffers, packedLight);
        } finally {
            poseStack.popPose();
        }
    }

    public static void drawFirstPerson(ItemInHandRenderer renderer, Player player, PoseStack poseStack,
                                       MultiBufferSource buffers, int packedLight, float partialTick) {
        ItemStack sword = FiveFingerHeartPose.sword(player);
        FiveFingerHeartPose.Stance stance = FiveFingerHeartPose.stance(player);
        if (renderer == null || sword.isEmpty() || stance == null || player.level() == null) {
            return;
        }
        long now = player.level().getGameTime();
        boolean mirror = FiveFingerHeartPose.mainHandMirrored(player);
        Sample sample = sample(player, now, partialTick);
        float side = mirror ? -1.0F : 1.0F;
        poseStack.pushPose();
        try {
            poseStack.translate(0.62F * side * sample.side(), sample.up() - 1.62F, sample.forward() - 0.42F);
            poseStack.mulPose(Axis.YP.rotationDegrees(FIRST_TIP_YAW * side));
            poseStack.mulPose(Axis.ZP.rotationDegrees(FIRST_TIP_ROLL * side * (1.0F - sample.level())));
            poseStack.mulPose(Axis.XP.rotationDegrees(-8.0F * (1.0F - sample.level())));
            poseStack.scale(0.62F, 0.62F, 0.62F);
            renderer.renderItem(player, sword, mirror
                            ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                            : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                    mirror, poseStack, buffers, packedLight);
        } finally {
            poseStack.popPose();
        }
    }

    /** 悬剑不带动身体左右转。第五拍只让头随前送抬起。 */
    public static float bodyTurn(Player player, float partialTick) {
        return 0.0F;
    }

    public static float headLift(Player player, float partialTick) {
        if (player == null || player.level() == null) {
            return 0.0F;
        }
        Sample sample = sample(player, player.level().getGameTime(), partialTick);
        return sample.beat() >= 5 ? FINAL_HEAD_LIFT * sample.level() : 0.0F;
    }

    public static void poseArms(net.minecraft.client.model.HumanoidModel<?> model, Player player, float partialTick) {
        FiveFingerHeartPose.Stance stance = FiveFingerHeartPose.stance(player);
        if (model == null || stance == null || player.level() == null) {
            return;
        }
        long now = player.level().getGameTime();
        float raise = stance.raise(now, partialTick);
        boolean mirror = FiveFingerHeartPose.mainHandMirrored(player);
        float side = mirror ? -1.0F : 1.0F;
        model.rightArm.xRot = -2.45F * raise;
        model.rightArm.yRot = 0.45F * side * raise;
        model.rightArm.zRot = 0.35F * side * raise;
        model.leftArm.xRot = -0.55F * raise;
        model.leftArm.yRot = 0.85F * side * raise;
        model.leftArm.zRot = -0.55F * side * raise;
        if (model.head != null) {
            model.head.xRot -= headLift(player, partialTick) * ((float) Math.PI / 180.0F);
            if (model.hat != null) {
                model.hat.xRot = model.head.xRot;
                model.hat.yRot = model.head.yRot;
                model.hat.zRot = model.head.zRot;
            }
        }
    }

    public static boolean edgeVisible(Player player, float partialTick) {
        FiveFingerHeartPose.Stance stance = FiveFingerHeartPose.stance(player);
        return stance != null && player.level() != null
                && stance.edgeOpen(player.level().getGameTime(), partialTick);
    }

    /** 当前悬剑剑尖。主手在左时只镜像主手侧，前向仍是面朝。 */
    public static Vec3 worldTip(Player player, float partialTick) {
        if (player == null || player.level() == null) {
            return null;
        }
        Sample sample = sample(player, player.level().getGameTime(), partialTick);
        float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        double yaw = Math.toRadians(bodyYaw);
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double rightX = Math.cos(yaw);
        double rightZ = Math.sin(yaw);
        double along = sample.forward();
        double across = -sample.side();
        return new Vec3(
                player.getX() + forwardX * along + rightX * across,
                player.getY() + sample.up(),
                player.getZ() + forwardZ * along + rightZ * across);
    }

    private static Sample sample(Player player, long now, float partialTick) {
        FiveFingerHeartPose.Stance stance = FiveFingerHeartPose.stance(player);
        boolean mirror = FiveFingerHeartPose.mainHandMirrored(player);
        float raise = stance == null ? 1.0F : stance.raise(now, partialTick);
        float swing = stance == null ? 0.0F : stance.swing(now, partialTick);
        int beat = stance == null ? 0 : stance.beat();
        float reach = beat > 0 && beat < BEAT_REACH.length ? BEAT_REACH[beat] : 0.0F;
        float drive = drive(swing);
        float level = Mth.clamp(drive / 0.82F, 0.0F, 1.0F);
        float hover = Mth.clamp(raise, 0.0F, 1.0F);
        float side = (mirror ? -1.0F : 1.0F) * (HOVER_SIDE + SEND_SIDE * drive) * hover;
        float up = (HOVER_UP - SEND_DOWN * drive) * hover;
        float forward = (-HOVER_BEHIND + reach * drive) * hover;
        return new Sample(side, up, forward, level, beat);
    }

    /** 前段迅速送到最远，出锋后回到身后悬停，中途不向后蓄。 */
    private static float drive(float swing) {
        float progress = Mth.clamp(swing, 0.0F, 1.0F);
        if (progress <= SEND_START || progress >= RETURN_END) {
            return 0.0F;
        }
        if (progress < SEND_END) {
            return smooth((progress - SEND_START) / (SEND_END - SEND_START));
        }
        if (progress <= HOLD_END) {
            return 1.0F;
        }
        return 1.0F - smooth((progress - HOLD_END) / (RETURN_END - HOLD_END));
    }

    private static float smooth(float value) {
        float clamped = Mth.clamp(value, 0.0F, 1.0F);
        return clamped * clamped * (3.0F - 2.0F * clamped);
    }

    private record Sample(float side, float up, float forward, float level, int beat) {
    }

    public static float partialTick() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.getFrameTime();
    }

    public static HumanoidArm unused() {
        return HumanoidArm.RIGHT;
    }
}
