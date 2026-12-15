package com.bslx.XueXiMod.client;

import net.minecraft.client.renderer.RenderType;

/** 伏棘 v2 的单张硬边材质。空片元丢弃后写入主深度。 */
public final class RoseBriarBloomMaterial {
    public static final RenderType CUTOUT = RoseCaneMaterial.of(RoseBriarBloomMesh.TEXTURE);

    private RoseBriarBloomMaterial() {
    }
}
