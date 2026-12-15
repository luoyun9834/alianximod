package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 灼地确认版硬边贴图。空片元丢弃，实体部分写入主深度，不发光。 */
final class ScorchFieldV1Material extends RenderStateShard {
    static final ResourceLocation FIELD = sheet("field_v1.png");
    static final ResourceLocation FIELD_SOUL = sheet("field_soul_v1.png");
    static final ResourceLocation VENTS = sheet("vents_v1.png");
    static final ResourceLocation VENTS_SOUL = sheet("vents_soul_v1.png");
    static final ResourceLocation CINDERS = sheet("cinders_v1.png");
    static final ResourceLocation CINDERS_SOUL = sheet("cinders_soul_v1.png");

    private ScorchFieldV1Material() {
        super("xueximod_scorch_field_v1", () -> {
        }, () -> {
        });
    }

    static RenderType of(ResourceLocation texture) {
        String meshName = "xueximod_scorch_field_v1_" + texture.getNamespace() + "_"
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
        return new ResourceLocation(XueXiMod.MOD_ID, "textures/effect/scorch_field_v1/" + fileName);
    }
}
