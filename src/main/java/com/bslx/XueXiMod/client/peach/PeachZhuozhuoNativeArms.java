package com.bslx.XueXiMod.client.peach;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.PoseFrame;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.PlayerModelPart;

/**
 * 普通客户端没有启用分段皮肤网格时，用玩家皮肤画首人称表的上臂和前臂。
 * 骨矩阵与真剑使用同一张首人称帧，不开全局资产开关。
 */
final class PeachZhuozhuoNativeArms {
    private static final float UPPER = 5.0F;
    private static final float FOREARM = 6.0F;
    private static final float PIXEL = 0.0625F;

    private PeachZhuozhuoNativeArms() {
    }

    static boolean draw(AbstractClientPlayer player, boolean leftHand, PoseFrame frame, PoseStack pose,
                        MultiBufferSource buffers, int packedLight) {
        if (player == null || frame == null || pose == null || buffers == null || player.isInvisible()) {
            return false;
        }
        float width = "slim".equals(player.getModelName()) ? 3.0F : 4.0F;
        VertexConsumer skin = buffers.getBuffer(RenderType.entityCutoutNoCull(player.getSkinTextureLocation()));
        VertexConsumer sleeveLayer = buffers.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
        boolean carryRight = !leftHand;
        boolean offRight = leftHand;
        boolean drawn = drawLimb(pose, skin, frame.arm(), frame.forearm(), carryRight, width, 0.0F, false,
                packedLight);
        drawn |= drawLimb(pose, skin, frame.offArm(), frame.offForearm(), offRight, width, 0.0F, false,
                packedLight);
        if (player.isModelPartShown(carryRight ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
            drawn |= drawLimb(pose, sleeveLayer, frame.arm(), frame.forearm(), carryRight, width, 0.25F, false,
                    packedLight);
        }
        if (player.isModelPartShown(offRight ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
            drawn |= drawLimb(pose, sleeveLayer, frame.offArm(), frame.offForearm(), offRight, width, 0.25F, false,
                    packedLight);
        }
        return drawn;
    }

    private static boolean drawLimb(PoseStack pose, VertexConsumer consumer, float[] upper, float[] forearm,
                                    boolean rightSide, float width, float inflate, boolean mirror, int packedLight) {
        if (upper == null || upper.length < 12 || forearm == null || forearm.length < 12) {
            return false;
        }
        emit(pose, consumer, upper, rightSide, 0.0F, UPPER, width, inflate, mirror, packedLight);
        emit(pose, consumer, forearm, rightSide, 0.0F, FOREARM, width, inflate, mirror, packedLight);
        return true;
    }

    private static void emit(PoseStack pose, VertexConsumer consumer, float[] goal, boolean rightSide,
                             float sideBias, float length, float width, float inflate, boolean mirror,
                             int packedLight) {
        pose.pushPose();
        try {
            apply(pose, goal);
            box(pose.last(), consumer, rightSide, sideBias, length, width, inflate, mirror, packedLight);
        } finally {
            pose.popPose();
        }
    }

    /** 确认表的行主序直接放进相机空间。平移已经除以 16，不再走三人称翻转。 */
    private static void apply(PoseStack pose, float[] goal) {
        Matrix4f placed = new Matrix4f(
                goal[0], goal[4], goal[8], 0.0F,
                goal[1], goal[5], goal[9], 0.0F,
                goal[2], goal[6], goal[10], 0.0F,
                goal[3], goal[7], goal[11], 1.0F);
        Matrix3f normal = new Matrix3f();
        placed.normal(normal);
        pose.last().pose().mul(placed);
        pose.last().normal().mul(normal);
    }

    private static void box(PoseStack.Pose pose, VertexConsumer consumer, boolean rightSide, float sideBias,
                            float length, float width, float inflate, boolean mirror, int packedLight) {
        float texU = rightSide ? 40.0F : (inflate > 0.0F ? 48.0F : 32.0F);
        float texV = rightSide ? (inflate > 0.0F ? 32.0F : 16.0F) : 48.0F;
        float depth = 4.0F;
        float lowX = -width * 0.5F - inflate;
        float highX = width * 0.5F + inflate;
        float lowY = -inflate;
        float highY = length + inflate;
        float lowZ = -depth * 0.5F - inflate;
        float highZ = depth * 0.5F + inflate;
        if (mirror) {
            float swap = lowX;
            lowX = highX;
            highX = swap;
        }
        float west = texU;
        float north = texU + depth;
        float east = texU + depth + width;
        float up = texU + depth + width + width;
        float south = texU + depth + width + depth;
        float end = texU + depth + width + depth + width;
        float capTop = texV;
        float capBottom = texV + depth;
        float sideTop = texV + depth + sideBias;
        float sideBottom = texV + depth + length + sideBias;
        face(pose, consumer, highX, lowY, highZ, lowX, lowY, highZ, lowX, lowY, lowZ, highX, lowY, lowZ,
                north, capTop, east, capBottom, 0.0F, -1.0F, 0.0F, mirror, packedLight);
        face(pose, consumer, highX, highY, lowZ, lowX, highY, lowZ, lowX, highY, highZ, highX, highY, highZ,
                east, capBottom, up, capTop, 0.0F, 1.0F, 0.0F, mirror, packedLight);
        face(pose, consumer, lowX, lowY, lowZ, lowX, lowY, highZ, lowX, highY, highZ, lowX, highY, lowZ,
                west, sideTop, north, sideBottom, -1.0F, 0.0F, 0.0F, mirror, packedLight);
        face(pose, consumer, highX, lowY, lowZ, lowX, lowY, lowZ, lowX, highY, lowZ, highX, highY, lowZ,
                north, sideTop, east, sideBottom, 0.0F, 0.0F, -1.0F, mirror, packedLight);
        face(pose, consumer, highX, lowY, highZ, highX, lowY, lowZ, highX, highY, lowZ, highX, highY, highZ,
                east, sideTop, south, sideBottom, 1.0F, 0.0F, 0.0F, mirror, packedLight);
        face(pose, consumer, lowX, lowY, highZ, highX, lowY, highZ, highX, highY, highZ, lowX, highY, highZ,
                south, sideTop, end, sideBottom, 0.0F, 0.0F, 1.0F, mirror, packedLight);
    }

    private static void face(PoseStack.Pose pose, VertexConsumer consumer,
                             float firstX, float firstY, float firstZ,
                             float secondX, float secondY, float secondZ,
                             float thirdX, float thirdY, float thirdZ,
                             float fourthX, float fourthY, float fourthZ,
                             float uLeft, float vTop, float uRight, float vBottom,
                             float normalX, float normalY, float normalZ,
                             boolean mirror, int packedLight) {
        float left = uLeft / 64.0F;
        float right = uRight / 64.0F;
        float top = vTop / 64.0F;
        float bottom = vBottom / 64.0F;
        if (mirror) {
            corner(pose, consumer, fourthX, fourthY, fourthZ, right, bottom, -normalX, normalY, normalZ, packedLight);
            corner(pose, consumer, thirdX, thirdY, thirdZ, left, bottom, -normalX, normalY, normalZ, packedLight);
            corner(pose, consumer, secondX, secondY, secondZ, left, top, -normalX, normalY, normalZ, packedLight);
            corner(pose, consumer, firstX, firstY, firstZ, right, top, -normalX, normalY, normalZ, packedLight);
            return;
        }
        corner(pose, consumer, firstX, firstY, firstZ, right, top, normalX, normalY, normalZ, packedLight);
        corner(pose, consumer, secondX, secondY, secondZ, left, top, normalX, normalY, normalZ, packedLight);
        corner(pose, consumer, thirdX, thirdY, thirdZ, left, bottom, normalX, normalY, normalZ, packedLight);
        corner(pose, consumer, fourthX, fourthY, fourthZ, right, bottom, normalX, normalY, normalZ, packedLight);
    }

    private static void corner(PoseStack.Pose pose, VertexConsumer consumer, float pixelX, float pixelY, float pixelZ,
                               float textureU, float textureV, float normalX, float normalY, float normalZ,
                               int packedLight) {
        consumer.vertex(pose.pose(), pixelX * PIXEL, pixelY * PIXEL, pixelZ * PIXEL)
                .color(255, 255, 255, 255)
                .uv(textureU, textureV)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(pose.normal(), normalX, normalY, normalZ)
                .endVertex();
    }
}
