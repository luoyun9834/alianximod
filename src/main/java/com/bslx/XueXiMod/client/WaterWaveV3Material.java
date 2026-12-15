package com.bslx.XueXiMod.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 浪 v3 的双面方块壳。纹理仅含 0/255，cutout 丢弃孔隙，实体部分写入世界深度。 */
final class WaterWaveV3Material extends RenderStateShard {
    static final RenderType SHELL = of(WaterWaveV3Mesh.TEXTURE);
    private WaterWaveV3Material() {
        super("xueximod_water_wave_v3", () -> {
        }, () -> {
        });
    }

    static RenderType of(ResourceLocation texture) {
        String meshName = "xueximod_water_wave_v3_" + texture.getNamespace() + "_"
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
}
