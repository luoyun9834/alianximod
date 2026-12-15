package com.bslx.XueXiMod.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

/** 薄水切确认版原贴图的普通透明批次。保留原色，不发光，也不剔除背面。 */
public final class TideSeverCurtainMaterial extends RenderStateShard {
    private static final RenderType MESH = WorldFxMaterial.wrap(RenderType.create(
            "xueximod_tide_sever_reverse_upcut_v1r6",
            DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS,
            1048576,
            true,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new TextureStateShard(TideSeverCurtainMesh.TEXTURE, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true)), WorldFxMaterial.Kind.LIT);

    private TideSeverCurtainMaterial() {
        super("xueximod_tide_sever_reverse_upcut_v1r6_state", () -> {
        }, () -> {
        });
    }

    static RenderType mesh() {
        return MESH;
    }
}
