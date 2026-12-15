package com.bslx.XueXiMod.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

/** 断潮确认版水体的普通透明批次。保留图集原色，不发光，也不剔除背面。 */
public final class WaterYieldingRibbonMaterial extends RenderStateShard {
    private static final RenderType MESH = WorldFxMaterial.wrap(RenderType.create(
            "xueximod_water_yielding_ribbon_a02",
            DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS,
            1048576,
            true,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new TextureStateShard(WaterYieldingRibbonMesh.TEXTURE, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true)), WorldFxMaterial.Kind.LIT);

    private WaterYieldingRibbonMaterial() {
        super("xueximod_water_yielding_ribbon_a02_state", () -> {
        }, () -> {
        });
    }

    static RenderType mesh() {
        return MESH;
    }
}
