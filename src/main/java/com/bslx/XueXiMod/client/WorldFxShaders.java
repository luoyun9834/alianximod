package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.io.IOException;
import java.util.EnumMap;

@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WorldFxShaders {
    private static final EnumMap<WorldFxMaterial.Kind, ShaderInstance> MATERIALS = new EnumMap<>(WorldFxMaterial.Kind.class);
    static ShaderInstance blit;
    static ShaderInstance pack;

    private WorldFxShaders() {}

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        for (WorldFxMaterial.Kind kind : WorldFxMaterial.Kind.values()) {
            event.registerShader(load(event, kind.source, kind.format), shader -> MATERIALS.put(kind, shader));
        }
        event.registerShader(load(event, "blit", DefaultVertexFormat.POSITION), shader -> blit = shader);
        event.registerShader(load(event, "depths", DefaultVertexFormat.POSITION), shader -> pack = shader);
    }

    private static ShaderInstance load(RegisterShadersEvent event, String suffix, VertexFormat format) throws IOException {
        return new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation(XueXiMod.MOD_ID, "world_fx_" + suffix), format);
    }

    static ShaderInstance material(WorldFxMaterial.Kind kind) {
        return MATERIALS.get(kind);
    }

    static void fullScreen(ShaderInstance shader, boolean over) {
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean mask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcA = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstA = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        ShaderInstance previous = RenderSystem.getShader();
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            if (over) {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            } else {
                RenderSystem.disableBlend();
            }
            RenderSystem.setShader(() -> shader);
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION);
            b.vertex(-1, -1, 0).endVertex();
            b.vertex(3, -1, 0).endVertex();
            b.vertex(-1, 3, 0).endVertex();
            BufferUploader.drawWithShader(b.end());
        } finally {
            RenderSystem.setShader(() -> previous);
            RenderSystem.depthMask(mask);
            if (depth) RenderSystem.enableDepthTest();
            else RenderSystem.disableDepthTest();
            RenderSystem.blendFuncSeparate(src, dst, srcA, dstA);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }
}
