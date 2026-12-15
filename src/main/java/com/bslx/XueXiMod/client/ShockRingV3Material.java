package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 热波 v3 硬边波锋。空片元丢弃，实体像素写入主颜色和深度。 */
final class ShockRingV3Material extends RenderStateShard {
    static final ResourceLocation FRONT = sheet("shock_front_v3.png");
    static final ResourceLocation FRONT_SOUL = sheet("shock_front_soul_v3.png");
    static final ResourceLocation CREST = sheet("shock_crest_v3.png");
    static final ResourceLocation CREST_SOUL = sheet("shock_crest_soul_v3.png");

    private ShockRingV3Material() {
        super("xueximod_shock_ring_v3", () -> {
        }, () -> {
        });
    }

    static RenderType of(ResourceLocation texture) {
        String meshName = "xueximod_shock_ring_v3_" + texture.getNamespace() + "_"
                + texture.getPath().replace('/', '_').replace('.', '_');
        return RenderType.create(
                meshName,
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                2097152,
                true,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                        .setTextureState(new TextureStateShard(texture, false, false))
                        .setLightmapState(LIGHTMAP)
                        .setCullState(NO_CULL)
                        .setOverlayState(OVERLAY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .createCompositeState(true));
    }

    private static ResourceLocation sheet(String fileName) {
        return new ResourceLocation(XueXiMod.MOD_ID, "textures/effect/shock_ring_v3/" + fileName);
    }
}
