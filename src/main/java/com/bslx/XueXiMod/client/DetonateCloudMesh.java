package com.bslx.XueXiMod.client;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 引爆云团保留自发光贴图，透明度参与世界分层。 */
final class DetonateCloudMesh {
    private DetonateCloudMesh() {}

    static RenderType of(ResourceLocation texture) {
        return WorldFxMaterial.emissive(texture);
    }
}
