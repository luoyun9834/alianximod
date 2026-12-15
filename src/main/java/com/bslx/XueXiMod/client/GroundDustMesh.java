package com.bslx.XueXiMod.client;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 崩地尘流和粗粒保留世界光照，透明度参与世界分层。 */
final class GroundDustMesh {
    private GroundDustMesh() {}

    static RenderType of(ResourceLocation texture) {
        return WorldFxMaterial.lit(texture);
    }
}
