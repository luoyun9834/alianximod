package com.bslx.XueXiMod.training;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/** 确认版素木练习人偶。16 模型单位为 1 格，脚底根点为 (8,0,8)，正面朝 −Z。 */
public class TrainingDummyRenderer extends EntityRenderer<TrainingDummyEntity> {
    static final ResourceLocation BODY_MODEL =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "item/training_dummy_body");
    private static final ResourceLocation BODY_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/block/training_dummy_body.png");
    private static final int MAXIMUM_ROWS = 8;
    private static final double REPORT_CLEARANCE = 0.25D;

    public TrainingDummyRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.35F;
    }

    @Override
    public void render(TrainingDummyEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        this.renderBody(entity, entityYaw, poseStack, buffer, packedLight);
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        this.renderReport(entity, partialTick, poseStack, buffer, packedLight, false);
    }

    /** 原版火焰在实体渲染之后绘制。着火时再画一次不受深度遮挡的报告。 */
    public void renderReportOverFlame(TrainingDummyEntity entity, float partialTick, PoseStack poseStack,
                                      MultiBufferSource buffer, int packedLight) {
        this.renderReport(entity, partialTick, poseStack, buffer, packedLight, true);
    }

    private void renderBody(TrainingDummyEntity entity, float entityYaw, PoseStack poseStack,
                            MultiBufferSource buffer, int packedLight) {
        BakedModel baked = Minecraft.getInstance().getModelManager().getModel(BODY_MODEL);
        if (baked == null || baked == Minecraft.getInstance().getModelManager().getMissingModel()) {
            return;
        }
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        poseStack.translate(-0.5D, 0.0D, -0.5D);
        ItemStack shown = ItemStack.EMPTY;
        for (BakedModel pass : baked.getRenderPasses(shown, true)) {
            for (var renderType : pass.getRenderTypes(shown, true)) {
                var consumer = buffer.getBuffer(renderType);
                Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(
                        poseStack.last(), consumer, null, pass, 1.0F, 1.0F, 1.0F, packedLight,
                        OverlayTexture.NO_OVERLAY);
            }
        }
        poseStack.popPose();
    }

    private void renderReport(TrainingDummyEntity entity, float partialTick, PoseStack poseStack,
                              MultiBufferSource buffer, int packedLight, boolean overFlame) {
        List<Component> lines = TrainingDummyReportClient.linesFor(entity, partialTick);
        if (lines.isEmpty() || !net.minecraftforge.client.ForgeHooksClient.isNameplateInRenderDistance(
                entity, this.entityRenderDispatcher.distanceToSqr(entity))) {
            return;
        }
        Font font = this.getFont();
        int count = Math.min(lines.size(), MAXIMUM_ROWS);
        double nameClearance = this.showsEntityName(entity) ? (font.lineHeight + 1) / 40.0D : 0.0D;
        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getNameTagOffsetY() + nameClearance + REPORT_CLEARANCE, 0.0D);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.scale(-0.025F, -0.025F, 0.025F);
        float background = Minecraft.getInstance().options.getBackgroundOpacity(0.25F);
        int backgroundColor = (int) (background * 255.0F) << 24;
        boolean hidden = entity.isDiscrete();
        for (int index = 0; index < count; index++) {
            FormattedCharSequence line = lines.get(index).getVisualOrderText();
            float textX = -font.width(line) / 2.0F;
            float textY = (index - count) * (font.lineHeight + 1);
            Font.DisplayMode mode = overFlame || hidden ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
            font.drawInBatch(line, textX, textY, 0x20FFFFFF, false, poseStack.last().pose(), buffer,
                    mode, backgroundColor, packedLight);
            if (!hidden && !overFlame) {
                font.drawInBatch(line, textX, textY, 0xFFFFFFFF, false, poseStack.last().pose(), buffer,
                        Font.DisplayMode.NORMAL, 0, packedLight);
            } else if (overFlame) {
                font.drawInBatch(line, textX, textY, 0xFFFFFFFF, false, poseStack.last().pose(), buffer,
                        Font.DisplayMode.SEE_THROUGH, 0, packedLight);
            }
        }
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(TrainingDummyEntity entity) {
        return BODY_TEXTURE;
    }

    private boolean showsEntityName(TrainingDummyEntity entity) {
        return this.shouldShowName(entity)
                && net.minecraftforge.client.ForgeHooksClient.isNameplateInRenderDistance(
                entity, this.entityRenderDispatcher.distanceToSqr(entity));
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class BodyModelRegistration {
        private BodyModelRegistration() {
        }

        @SubscribeEvent
        public static void registerAdditional(ModelEvent.RegisterAdditional event) {
            event.register(BODY_MODEL);
        }
    }
}
