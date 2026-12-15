package com.bslx.XueXiMod.client.peach;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 五张桃花贴图共用的双面 cutout。空片元丢弃后写入世界主深度，背面不镜像。 */
public final class PeachZhuozhuoMaterial extends RenderStateShard {
    private static final Map<ResourceLocation, RenderType> TYPES = new ConcurrentHashMap<>();

    private PeachZhuozhuoMaterial() {
        super("xueximod_peach_zhuozhuo_v3r2", () -> {
        }, () -> {
        });
    }

    public static void clear() {
        TYPES.clear();
    }

    public static RenderType cached(ResourceLocation texture) {
        return TYPES.computeIfAbsent(texture, PeachZhuozhuoMaterial::of);
    }

    public static RenderType of(ResourceLocation texture) {
        return RenderType.create(
                "xueximod_peach_zhuozhuo_v3r2",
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
                        .setOutputState(MAIN_TARGET)
                        .createCompositeState(true));
    }
}
