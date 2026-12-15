package com.bslx.XueXiMod.client.action.oblique;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.WorldFxMaterial;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 命中卡片走世界阶段。姿态和投影都是这一帧游戏相机自己的，只在施法者第一人称出现。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class ObliqueSlashFpHitRenderer {
    private static final ResourceLocation EDGE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/entity/xueximod/oblique_slash_fp_v5b_edge.png");

    private ObliqueSlashFpHitRenderer() {
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.options == null
                || !minecraft.options.getCameraType().isFirstPerson()
                || event.getCamera().getEntity() != minecraft.player) {
            return;
        }
        var placed = ObliqueSlashFpViews.placedSparks(minecraft.player, event.getPartialTick());
        ObliqueSlashFpTrack.Track track = ObliqueSlashFpTrack.track();
        if (placed.isEmpty() || track == null) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        Quaternionf facing = event.getCamera().rotation();
        float[] quaternion = new float[] {facing.x(), facing.y(), facing.z(), facing.w()};
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(WorldFxMaterial.emissive(EDGE));
        boolean drew = false;
        for (ObliqueSlashFpViews.PlacedSpark spark : placed) {
            ObliqueSlashFpTrack.HitCard card = cardAt(track, spark.ageSeconds());
            if (card == null) {
                continue;
            }
            pose.pushPose();
            try {
                pose.translate(spark.worldX() - camera.x, spark.worldY() - camera.y, spark.worldZ() - camera.z);
                Matrix4f matrix = pose.last().pose();
                Matrix3f normalMatrix = pose.last().normal();
                float[][] corners = ObliqueSlashFpMath.facingCorners(
                        0.0F, 0.0F, 0.0F, quaternion, card.width() * 0.5F, card.height() * 0.5F);
                float[] normal = normalOf(corners);
                float leftU = ObliqueSlashFpMath.facingCardU(card.textureLeft(), card.textureRight(), true);
                float rightU = ObliqueSlashFpMath.facingCardU(card.textureLeft(), card.textureRight(), false);
                vertex(consumer, matrix, normalMatrix, corners[0], leftU, card.textureTop(), normal);
                vertex(consumer, matrix, normalMatrix, corners[1], rightU, card.textureTop(), normal);
                vertex(consumer, matrix, normalMatrix, corners[2], rightU, card.textureBottom(), normal);
                vertex(consumer, matrix, normalMatrix, corners[3], leftU, card.textureBottom(), normal);
                drew = true;
            } finally {
                pose.popPose();
            }
        }
        if (drew) {
            buffers.endBatch(WorldFxMaterial.emissive(EDGE));
        }
    }

    private static ObliqueSlashFpTrack.HitCard cardAt(ObliqueSlashFpTrack.Track track, float ageSeconds) {
        for (ObliqueSlashFpTrack.HitCard card : track.hitCards()) {
            if (ageSeconds >= card.startSeconds() && ageSeconds < card.endSeconds()) {
                return card;
            }
        }
        return null;
    }

    private static float[] normalOf(float[][] corners) {
        float edgeX = corners[1][0] - corners[0][0];
        float edgeY = corners[1][1] - corners[0][1];
        float edgeZ = corners[1][2] - corners[0][2];
        float riseX = corners[3][0] - corners[0][0];
        float riseY = corners[3][1] - corners[0][1];
        float riseZ = corners[3][2] - corners[0][2];
        float normalX = edgeY * riseZ - edgeZ * riseY;
        float normalY = edgeZ * riseX - edgeX * riseZ;
        float normalZ = edgeX * riseY - edgeY * riseX;
        float length = (float) Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (length <= 1.0E-6F) {
            return new float[] {0.0F, 0.0F, 1.0F};
        }
        return new float[] {normalX / length, normalY / length, normalZ / length};
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix, float[] point,
                               float textureU, float textureV, float[] normal) {
        consumer.vertex(matrix, point[0], point[1], point[2]).color(255, 255, 255, 255).uv(textureU, textureV)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(normalMatrix, normal[0], normal[1], normal[2]).endVertex();
    }
}
