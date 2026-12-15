package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainSightStore;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.io.IOException;

/** 在原版水绘制前，把已画好的背景按深水遮罩做一次整数纹素重采样。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DeepPressureV7Capture {
    private static final int FIELD_STRIDE = 12;
    private static final int FIELD_LIMIT = 8;
    private static ShaderInstance shader;
    private static TextureTarget scene;
    private static int whiteTexture;

    private DeepPressureV7Capture() {
    }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation(XueXiMod.MOD_ID, "deep_pressure_v7"), DefaultVertexFormat.POSITION),
                loaded -> shader = loaded);
    }

    /** Fast、Fancy、Fabulous 在这里都还写主目标。没有活跃重压时不分配、不拷贝。 */
    public static void beforeTranslucentWater(LevelRenderer renderer) {
        Minecraft minecraft = Minecraft.getInstance();
        if (renderer != minecraft.levelRenderer || shader == null || !DeepPressureV7Optics.active(minecraft)) {
            return;
        }
        RenderTarget output = minecraft.getMainRenderTarget();
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        scene = sized(scene, output);
        copyScene(output, scene);
        output.bindWrite(false);
        draw(minecraft, output);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        if (renderer.getTranslucentTarget() != null && Minecraft.useShaderTransparency()) {
            output.bindWrite(false);
        }
    }

    private static void draw(Minecraft minecraft, RenderTarget output) {
        float[] fields = new float[FIELD_LIMIT * FIELD_STRIDE];
        DomainSightStore.Sight[] sights = new DomainSightStore.Sight[FIELD_LIMIT];
        int count = 0;
        long now = minecraft.level.getGameTime();
        for (DomainSightStore.Sight sight : DomainSightStore.all()) {
            if (count >= FIELD_LIMIT || !DeepPressureV7MaskTexture.accepts(sight, now)) {
                continue;
            }
            int[] steps = DeepPressureV7Optics.steps(now - sight.visualOrigin());
            if (steps[0] == 0 && steps[3] == 0) {
                continue;
            }
            DeepPressureV7Optics.write(fields, count, sight, now);
            sights[count] = sight;
            count++;
        }
        if (count == 0) {
            return;
        }
        int[] masks = DeepPressureV7MaskTexture.upload(minecraft, sights, count);
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        int sourceRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int destinationRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int sourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        int destinationAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        ShaderInstance previous = RenderSystem.getShader();
        Matrix4f inverseProjection = new Matrix4f(RenderSystem.getProjectionMatrix()).invert();
        Matrix3f inverseRotation = RenderSystem.getInverseViewRotationMatrix();
        Matrix4f viewToWorld = new Matrix4f().set(inverseRotation).invert();
        var camera = minecraft.gameRenderer.getMainCamera().getPosition();
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.setShader(() -> shader);
            shader.setSampler("SceneColor", scene.getColorTextureId());
            shader.setSampler("SceneDepth", output.getDepthTextureId());
            shader.safeGetUniform("InverseProjection").set(inverseProjection);
            shader.safeGetUniform("ViewToWorld").set(viewToWorld);
            shader.safeGetUniform("Camera").set((float) camera.x, (float) camera.y, (float) camera.z);
            shader.safeGetUniform("Screen").set((float) output.width, (float) output.height);
            shader.safeGetUniform("NearFar").set(0.05f, minecraft.gameRenderer.getDepthFar());
            shader.safeGetUniform("FieldCount").set(count);
            Uniform fieldValues = shader.getUniform("Fields");
            if (fieldValues != null) {
                fieldValues.set(fields);
            }
            for (int slot = 0; slot < FIELD_LIMIT; slot++) {
                shader.setSampler("Mask" + slot, masks[slot] == 0 ? white() : masks[slot]);
            }
            BufferBuilder builder = Tesselator.getInstance().getBuilder();
            builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION);
            builder.vertex(-1, -1, 0).endVertex();
            builder.vertex(3, -1, 0).endVertex();
            builder.vertex(-1, 3, 0).endVertex();
            BufferUploader.drawWithShader(builder.end());
        } finally {
            RenderSystem.setShader(() -> previous);
            RenderSystem.depthMask(depthMask);
            if (depthTest) {
                RenderSystem.enableDepthTest();
            } else {
                RenderSystem.disableDepthTest();
            }
            if (cull) {
                RenderSystem.enableCull();
            } else {
                RenderSystem.disableCull();
            }
            RenderSystem.blendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
            if (blend) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
        }
    }

    private static int white() {
        if (whiteTexture != 0) {
            return whiteTexture;
        }
        whiteTexture = TextureUtil.generateTextureId();
        ByteBuffer pixel = ByteBuffer.allocateDirect(4);
        pixel.put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 255).flip();
        GlStateManager._bindTexture(whiteTexture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 1, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixel);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._bindTexture(0);
        return whiteTexture;
    }

    private static TextureTarget sized(TextureTarget target, RenderTarget main) {
        if (target == null) {
            return new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        }
        if (target.width != main.width || target.height != main.height) {
            target.resize(main.width, main.height, Minecraft.ON_OSX);
        }
        return target;
    }

    private static void copyScene(RenderTarget source, RenderTarget destination) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, destination.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, source.width, source.height, 0, 0, destination.width, destination.height,
                GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
    }
}
