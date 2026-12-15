package com.bslx.XueXiMod.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 缠枝 v1 的双面硬边网格。透明片元丢弃后写入主深度。 */
public final class RoseCaneMaterial extends RenderStateShard {
    public static final RenderType CUTOUT = of(RoseCaneMesh.TEXTURE);

    private RoseCaneMaterial() {
        super("xueximod_rose_cane_v1", () -> {
        }, () -> {
        });
    }

    public static RenderType of(ResourceLocation texture) {
        return RenderType.create(
                "xueximod_rose_cane_v1",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.TRIANGLES,
                2097152,
                true,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                        .setTextureState(new TextureStateShard(texture, false, false))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setLightmapState(LIGHTMAP)
                        .setCullState(NO_CULL)
                        .setOverlayState(OVERLAY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .createCompositeState(true));
    }
}
