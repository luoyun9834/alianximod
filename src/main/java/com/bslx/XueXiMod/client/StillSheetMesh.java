package com.bslx.XueXiMod.client;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 空间切割 v8 是镂空实面。水牢与其他含渐变的斩面走世界透明队列。 */
final class StillSheetMesh {
    private static final ResourceLocation SPACE_CUT =
            new ResourceLocation("xueximod", "textures/entity/xueximod/dimension_willow_v8.png");

    private StillSheetMesh() {}

    static RenderType of(ResourceLocation texture) {
        return SPACE_CUT.equals(texture) ? RenderType.entityCutoutNoCull(texture) : WorldFxMaterial.lit(texture);
    }
}
