package com.bslx.XueXiMod.client.peach;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoFpMath.Face;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoFpMath.Frame;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoFpMath.Part;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoFpMath.Skin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.PlayerModelPart;

/** 用运行轨里的八块经典方臂提交玩家自己的皮肤。不补手指，也不再画整条原版手臂。 */
final class PeachZhuozhuoFpArms {
    private static final String[] BONES = {"ArmRight", "ForearmRight", "ArmLeft", "ForearmLeft"};

    private PeachZhuozhuoFpArms() {
    }

    static boolean draw(AbstractClientPlayer player, boolean leftHand, Frame frame, PoseStack pose,
                        MultiBufferSource buffers, int packedLight) {
        Skin skin = PeachZhuozhuoFpTrack.skin();
        if (player == null || frame == null || pose == null || buffers == null || skin == null
                || player.isInvisible()) {
            return false;
        }
        VertexConsumer cutout = buffers.getBuffer(RenderType.entityCutoutNoCull(player.getSkinTextureLocation()));
        VertexConsumer sleeve = buffers.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
        boolean drawn = false;
        for (String bone : BONES) {
            if (!frame.showOff && bone.endsWith("Left")) {
                continue;
            }
            float[] placed = matrix(frame, bone);
            Part[] parts = skin.parts.get(bone);
            Part[] uvParts = skin.parts.get(leftHand ? opposite(bone) : bone);
            if (placed == null || parts == null) {
                continue;
            }
            boolean physicalRight = bone.endsWith("Left") == leftHand;
            boolean showSleeve = player.isModelPartShown(physicalRight
                    ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
            for (int layer = 0; layer < parts.length; layer++) {
                Part part = parts[layer];
                if (part.sleeve && !showSleeve) {
                    continue;
                }
                Part uv = uvParts != null && layer < uvParts.length ? uvParts[layer] : part;
                emit(pose, part.sleeve ? sleeve : cutout, placed, part, uv, packedLight);
                drawn = true;
            }
        }
        return drawn;
    }

    private static void emit(PoseStack pose, VertexConsumer consumer, float[] placed, Part part, Part uv,
                             int packedLight) {
        pose.pushPose();
        try {
            apply(pose, placed);
            int faces = Math.min(part.faces.length, uv.faces.length);
            for (int index = 0; index < faces; index++) {
                face(pose.last(), consumer, part.faces[index], uv.faces[index], packedLight);
            }
        } finally {
            pose.popPose();
        }
    }

    private static void face(PoseStack.Pose pose, VertexConsumer consumer, Face geometry, Face texture,
                             int packedLight) {
        float[] xyz = geometry.xyz;
        float[] uv = texture.uv;
        if (xyz.length < 12 || uv.length < 8) {
            return;
        }
        float axisX = xyz[3] - xyz[0];
        float axisY = xyz[4] - xyz[1];
        float axisZ = xyz[5] - xyz[2];
        float otherX = xyz[6] - xyz[0];
        float otherY = xyz[7] - xyz[1];
        float otherZ = xyz[8] - xyz[2];
        float normalX = axisY * otherZ - axisZ * otherY;
        float normalY = axisZ * otherX - axisX * otherZ;
        float normalZ = axisX * otherY - axisY * otherX;
        float length = (float) Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (length > 1.0E-5F) {
            normalX /= length;
            normalY /= length;
            normalZ /= length;
        }
        for (int corner = 0; corner < 4; corner++) {
            consumer.vertex(pose.pose(), xyz[corner * 3] / 16.0F, xyz[corner * 3 + 1] / 16.0F, xyz[corner * 3 + 2] / 16.0F)
                    .color(255, 255, 255, 255)
                    .uv(uv[corner * 2] / 64.0F, uv[corner * 2 + 1] / 64.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(packedLight)
                    .normal(pose.normal(), normalX, normalY, normalZ)
                    .endVertex();
        }
    }

    private static void apply(PoseStack pose, float[] pixels) {
        float block = 1.0F / 16.0F;
        Matrix4f placed = new Matrix4f(
                pixels[0], pixels[4], pixels[8], 0.0F,
                pixels[1], pixels[5], pixels[9], 0.0F,
                pixels[2], pixels[6], pixels[10], 0.0F,
                pixels[3] * block, pixels[7] * block, pixels[11] * block, 1.0F);
        Matrix3f normal = new Matrix3f();
        placed.normal(normal);
        pose.last().pose().set(placed);
        pose.last().normal().set(normal);
    }

    private static float[] matrix(Frame frame, String bone) {
        return switch (bone) {
            case "ArmRight" -> frame.armRight;
            case "ForearmRight" -> frame.forearmRight;
            case "ArmLeft" -> frame.armLeft;
            case "ForearmLeft" -> frame.forearmLeft;
            default -> null;
        };
    }

    private static String opposite(String bone) {
        return switch (bone) {
            case "ArmRight" -> "ArmLeft";
            case "ForearmRight" -> "ForearmLeft";
            case "ArmLeft" -> "ArmRight";
            case "ForearmLeft" -> "ForearmRight";
            default -> bone;
        };
    }
}
