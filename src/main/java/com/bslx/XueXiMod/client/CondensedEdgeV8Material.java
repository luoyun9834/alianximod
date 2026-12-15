package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

/**
 * 凝锋 v8 的硬边与发光权重。硬边色图决定丢弃和深度，
 * 同坐标亮度图按 A8/255 受场景光、(255-A8)/255 自发光。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
final class CondensedEdgeV8Material extends RenderStateShard {
    private static final ResourceLocation SHADER_LOCATION =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "condensed_edge_v8_emissive_cutout");
    private static ShaderInstance shader;
    private static final ShaderStateShard SHADER = new ShaderStateShard(CondensedEdgeV8Material::shader);

    private static ShaderInstance shader() {
        return shader;
    }

    private CondensedEdgeV8Material() {
        super("xueximod_condensed_edge_v8", () -> {
        }, () -> {
        });
    }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(), SHADER_LOCATION, DefaultVertexFormat.NEW_ENTITY),
                loaded -> shader = loaded);
    }

    static RenderType of(ResourceLocation texture) {
        ResourceLocation weight = weightFor(texture);
        String meshName = "xueximod_condensed_edge_v8_" + texture.getNamespace() + "_"
                + texture.getPath().replace('/', '_').replace('.', '_');
        return RenderType.create(
                meshName,
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                2097152,
                true,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(SHADER)
                        .setTextureState(new WeightedTextures(texture, weight))
                        .setLightmapState(LIGHTMAP)
                        .setCullState(NO_CULL)
                        .setOverlayState(OVERLAY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .createCompositeState(true));
    }

    private static ResourceLocation weightFor(ResourceLocation color) {
        String path = color.getPath();
        String name = path.substring(path.lastIndexOf('/') + 1);
        String weightName = "section_palette.png".equals(name) ? "section_light.png" : name.replace(".png", "_light.png");
        return ResourceLocation.fromNamespaceAndPath(color.getNamespace(), path.substring(0, path.length() - name.length()) + weightName);
    }

    /** 硬边色占 Sampler0，同坐标亮度权重占 Sampler3。光照和叠加仍在 2、1。 */
    private static final class WeightedTextures extends EmptyTextureStateShard {
        private WeightedTextures(ResourceLocation color, ResourceLocation weight) {
            super(() -> {
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.getTextureManager().getTexture(color).setFilter(false, false);
                minecraft.getTextureManager().getTexture(weight).setFilter(false, false);
                RenderSystem.setShaderTexture(0, color);
                RenderSystem.setShaderTexture(3, weight);
            }, () -> {
                RenderSystem.setShaderTexture(3, 0);
            });
        }
    }
}
