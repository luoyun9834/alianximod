package com.bslx.XueXiMod.gui;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Draws the 32x32 technique sheet into the caller's existing footprint.
 *
 * A screen pixel that covers at most one source pixel uses the ordinary nearest blit.
 * A smaller footprint keeps the same quad, but samples every source pixel covered by
 * each screen pixel. Transparent texels contribute no colour, so the clear margin
 * cannot turn into a black edge. Locked-node colour stays in the current shader colour.
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
final class TechniqueIconDraw {
    private static final int SOURCE_SIZE = 32;
    private static ShaderInstance coverage;

    private TechniqueIconDraw() {
    }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(
                event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "technique_icon_coverage"),
                DefaultVertexFormat.POSITION_TEX), shader -> coverage = shader);
    }

    static void draw(GuiGraphics graphics, ResourceLocation icon, int x, int y, int footprint) {
        if (icon == null || footprint <= 0) {
            return;
        }
        float placedScale = graphics.pose().last().pose().m00();
        if (!Float.isFinite(placedScale) || placedScale <= 0.0F) {
            placedScale = 1.0F;
        }
        int screenPixels = Math.max(1, (int) Math.floor(
                footprint * Minecraft.getInstance().getWindow().getGuiScale() * placedScale + 1.0E-4));
        boolean crisp = coverage == null || screenPixels >= SOURCE_SIZE;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(footprint / (float) SOURCE_SIZE, footprint / (float) SOURCE_SIZE, 1.0F);
        if (crisp) {
            graphics.blit(icon, 0, 0, SOURCE_SIZE, SOURCE_SIZE,
                    0.0F, 0.0F, SOURCE_SIZE, SOURCE_SIZE, SOURCE_SIZE, SOURCE_SIZE);
        } else {
            drawCoverage(graphics, icon);
        }
        graphics.pose().popPose();
    }

    private static void drawCoverage(GuiGraphics graphics, ResourceLocation icon) {
        RenderSystem.setShaderTexture(0, icon);
        RenderSystem.setShader(() -> coverage);
        var pose = graphics.pose().last().pose();
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.vertex(pose, 0.0F, 0.0F, 0.0F).uv(0.0F, 0.0F).endVertex();
        buffer.vertex(pose, 0.0F, SOURCE_SIZE, 0.0F).uv(0.0F, 1.0F).endVertex();
        buffer.vertex(pose, SOURCE_SIZE, SOURCE_SIZE, 0.0F).uv(1.0F, 1.0F).endVertex();
        buffer.vertex(pose, SOURCE_SIZE, 0.0F, 0.0F).uv(1.0F, 0.0F).endVertex();
        BufferUploader.drawWithShader(buffer.end());
    }
}
