package com.bslx.XueXiMod.client.action.guided;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.WorldFxMaterial;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutScope;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/** 六层拳面外壳。层数和瞬光由真实出手事件决定，不生成攻击。 */
public final class GuidedReleaseKnuckle {
    private static final ResourceLocation[] TEXTURES = {
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/effect/guided_release_v1/01_tang.png"),
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/effect/guided_release_v1/02_bevel.png"),
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/effect/guided_release_v1/03_return.png"),
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/effect/guided_release_v1/04_gold_wire.png"),
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/effect/guided_release_v1/05_ivory_spine.png"),
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/effect/guided_release_v1/06_strike_glint.png")
    };
    private static final float[] PADS = {0.055F, 0.079F, 0.103F, 0.127F, 0.151F, 0.175F};
    private static final float BLOCK = 0.0625F;

    private GuidedReleaseKnuckle() {
    }

    public static void drawFirstPerson(Player player, float partialTick, PoseStack poseStack,
                                       MultiBufferSource buffer, int packedLight) {
        var frame = SpaceCutScope.current();
        if (!canDraw(player, frame, poseStack, buffer)) {
            return;
        }
        drawAtWrist(player, frame, partialTick, poseStack, buffer, packedLight, true);
    }

    public static void drawThirdPerson(Player player, float partialTick, PoseStack poseStack,
                                       MultiBufferSource buffer, int packedLight) {
        var frame = SpaceCutScope.current();
        if (!canDraw(player, frame, poseStack, buffer)) {
            return;
        }
        drawAtWrist(player, frame, partialTick, poseStack, buffer, packedLight, false);
    }

    private static boolean canDraw(Player player, com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame frame,
                                   PoseStack poseStack, MultiBufferSource buffer) {
        return player != null && frame != null && poseStack != null && buffer != null
                && player.getUUID().equals(frame.ownerId()) && GuidedReleasePose.current(frame);
    }

    private static void drawAtWrist(Player player, com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame frame,
                                    float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                                    int packedLight, boolean cameraSpace) {
        int layers = GuidedReleasePose.steadyLayers(player.getUUID());
        boolean glint = GuidedReleasePose.glintVisible(player.getUUID(), partialTick);
        if (layers <= 0 && !glint) {
            return;
        }
        boolean rightRaised = player.getMainArm() != net.minecraft.world.entity.HumanoidArm.LEFT;
        var wrist = rightRaised ? frame.swordHand() : frame.forearmLeft();
        if (wrist == null) {
            return;
        }
        poseStack.pushPose();
        try {
            com.bslx.XueXiMod.animation.core.math.OpenMatrix4f placed = cameraSpace
                    ? com.bslx.XueXiMod.client.action.spacecut.SpaceCutMatrices.placeCamera(wrist)
                    : com.bslx.XueXiMod.client.action.spacecut.SpaceCutMatrices.placeModel(wrist);
            com.bslx.XueXiMod.client.action.spacecut.SpaceCutMatrices.apply(poseStack, placed);
            float opening = GuidedReleasePose.palmOpening(frame.actionId(), frame.elapsedSeconds());
            poseStack.scale(1.0F - 0.46F * opening, 1.0F + 0.32F * opening, 1.0F - 0.10F * opening);
            drawShells(poseStack, buffer, packedLight, layers, glint, rightRaised);
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawShells(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                   int layers, boolean glint, boolean rightRaised) {
        int shown = Math.max(0, Math.min(5, layers));
        for (int layer = 0; layer < shown; layer++) {
            drawShell(poseStack, buffer.getBuffer(WorldFxMaterial.emissive(TEXTURES[layer])), packedLight, PADS[layer], rightRaised);
        }
        if (glint) {
            drawShell(poseStack, buffer.getBuffer(WorldFxMaterial.emissive(TEXTURES[5])), packedLight, PADS[5], rightRaised);
        }
    }

    private static void drawShell(PoseStack poseStack, VertexConsumer consumer, int packedLight, float pad, boolean rightRaised) {
        float side = rightRaised ? 1.0F : -1.0F;
        float minX = (4.20F - pad - 6.0F) * side;
        float maxX = (7.80F + pad - 6.0F) * side;
        if (maxX < minX) {
            float swap = minX;
            minX = maxX;
            maxX = swap;
        }
        float minY = (11.42F - pad - 14.55F) * BLOCK;
        float maxY = (14.82F + pad - 14.55F) * BLOCK;
        float minZ = (-1.80F - pad) * BLOCK;
        float maxZ = (1.80F + pad) * BLOCK;
        minX *= BLOCK;
        maxX *= BLOCK;
        face(poseStack, consumer, packedLight, maxX, minY, minZ, maxX, maxY, maxZ, 0.0F, 0.0F, 1.0F, 0.0F);
        face(poseStack, consumer, packedLight, minX, minY, maxZ, maxX, maxY, maxZ, 0.125F, 0.0F, 0.0F, 1.0F);
        face(poseStack, consumer, packedLight, minX, minY, minZ, minX, maxY, maxZ, 0.25F, 0.0F, -1.0F, 0.0F);
        face(poseStack, consumer, packedLight, minX, minY, minZ, maxX, maxY, minZ, 0.375F, 0.0F, 0.0F, -1.0F);
        face(poseStack, consumer, packedLight, minX, minY, minZ, maxX, minY, maxZ, 0.50F, 0.0F, 0.0F, 0.0F);
    }

    private static void face(PoseStack poseStack, VertexConsumer consumer, int packedLight,
                             float minX, float minY, float minZ, float maxX, float maxY, float maxZ,
                             float u0, float v0, float normalX, float normalZ) {
        float u1 = u0 + 0.20F;
        float v1 = 1.0F;
        var pose = poseStack.last().pose();
        var normal = poseStack.last().normal();
        float normalY = normalX == 0.0F && normalZ == 0.0F ? -1.0F : 0.0F;
        consumer.vertex(pose, minX, minY, minZ).color(255, 255, 255, 255).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight).normal(normal, normalX, normalY, normalZ).endVertex();
        consumer.vertex(pose, minX, maxY, normalY == 0.0F ? minZ : maxZ).color(255, 255, 255, 255).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, normalX, normalY, normalZ).endVertex();
        consumer.vertex(pose, maxX, maxY, maxZ).color(255, 255, 255, 255).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight).normal(normal, normalX, normalY, normalZ).endVertex();
        consumer.vertex(pose, maxX, minY, normalY == 0.0F ? maxZ : minZ).color(255, 255, 255, 255).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, normalX, normalY, normalZ).endVertex();
    }

}
