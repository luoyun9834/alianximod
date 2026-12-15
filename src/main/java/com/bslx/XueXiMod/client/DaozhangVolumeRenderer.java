package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.npc.daozhang.DaozhangArts;
import com.bslx.XueXiMod.npc.daozhang.DaozhangVolumeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** 三剑沿用现有斩击贴图。浪只留实体上的水花粒子，不再画一层剑光。 */
public class DaozhangVolumeRenderer extends EntityRenderer<DaozhangVolumeEntity> {
    private static final ResourceLocation SLASH =
            new ResourceLocation("xueximod:textures/entity/xueximod/horizontal_slash.png");

    public DaozhangVolumeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(DaozhangVolumeEntity entity, float entityYaw, float partialTicks, PoseStack pose,
                       MultiBufferSource buffer, int packedLight) {
        if (entity.art() == DaozhangArts.WAVE) {
            return;
        }
        float across = entity.breadth() * 0.5F;
        float ahead = entity.span() * 0.5F;
        boolean vertical = entity.art() == DaozhangArts.VERTICAL;
        float rise = vertical ? entity.rise() * 0.5F : Math.min(entity.rise(), 0.5F) * 0.5F;
        float rear = vertical ? 0.0F : -ahead;
        float front = vertical ? 0.0F : ahead;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-entity.facing()));
        VertexConsumer consumer = buffer.getBuffer(WorldFxMaterial.lit(SLASH));
        var matrix = pose.last().pose();
        var normal = pose.last().normal();
        int light = LightTexture.FULL_BRIGHT;
        consumer.vertex(matrix, -across, -rise, rear).color(255, 255, 255, 210).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
        consumer.vertex(matrix, across, -rise, rear).color(255, 255, 255, 210).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
        consumer.vertex(matrix, across, rise, front).color(255, 255, 255, 210).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
        consumer.vertex(matrix, -across, rise, front).color(255, 255, 255, 210).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(DaozhangVolumeEntity entity) {
        return SLASH;
    }
}
