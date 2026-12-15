package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 折芳刀光的双面 cutout。空片元丢弃后写主深度，不走发光。 */
public final class PeachSnapBlossomMaterial extends RenderStateShard {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/peach_snap_blossom/zhefang.png");
    private static final RenderType CUTOUT = RenderType.create(
            "xueximod_peach_snap_blossom_v3",
            DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS,
            262144,
            true,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                    .setTextureState(new TextureStateShard(TEXTURE, false, false))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setLightmapState(LIGHTMAP)
                    .setCullState(NO_CULL)
                    .setOverlayState(OVERLAY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .setOutputState(MAIN_TARGET)
                    .createCompositeState(true));

    private PeachSnapBlossomMaterial() {
        super("xueximod_peach_snap_blossom_v3", () -> {
        }, () -> {
        });
    }

    public static RenderType cutout() {
        return CUTOUT;
    }
}
