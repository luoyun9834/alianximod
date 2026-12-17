package com.bslx.XueXiMod.terrain;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 用原版土块显示临时土垄，不新增贴图。
 */
@OnlyIn(Dist.CLIENT)
public final class EarthRidgeRenderer extends EntityRenderer<EarthRidgeHost> {
    private static final ResourceLocation DIRT =
            new ResourceLocation("minecraft", "textures/block/dirt.png");

    public EarthRidgeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EarthRidgeHost entity, float yaw, float partial, PoseStack pose,
                       MultiBufferSource buffer, int light) {
        BlockState shown = entity.compacted()
                ? Blocks.COARSE_DIRT.defaultBlockState()
                : Blocks.DIRT.defaultBlockState();
        pose.pushPose();
        pose.translate(-0.5D, 0.0D, -0.5D);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                shown, pose, buffer, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(entity, yaw, partial, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(EarthRidgeHost entity) {
        return DIRT;
    }
}
