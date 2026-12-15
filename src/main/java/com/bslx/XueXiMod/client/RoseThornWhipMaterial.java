package com.bslx.XueXiMod.client;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 棘鞭 v1r1 的三张硬边材质。槽号与确认包保持一致。 */
public final class RoseThornWhipMaterial {
    public static final RenderType MAIN = RoseCaneMaterial.of(RoseThornWhipMesh.MAIN_TEXTURE);
    public static final RenderType SHARED = RoseCaneMaterial.of(RoseThornWhipMesh.SHARED_TEXTURE);
    public static final RenderType DISTAL = RoseCaneMaterial.of(RoseThornWhipMesh.DISTAL_TEXTURE);

    private RoseThornWhipMaterial() {
    }

    public static RenderType of(int material) {
        if (material == RoseThornWhipMesh.SHARED) {
            return SHARED;
        }
        if (material == RoseThornWhipMesh.DISTAL) {
            return DISTAL;
        }
        return MAIN;
    }

    public static ResourceLocation texture(int material) {
        if (material == RoseThornWhipMesh.SHARED) {
            return RoseThornWhipMesh.SHARED_TEXTURE;
        }
        if (material == RoseThornWhipMesh.DISTAL) {
            return RoseThornWhipMesh.DISTAL_TEXTURE;
        }
        return RoseThornWhipMesh.MAIN_TEXTURE;
    }
}
