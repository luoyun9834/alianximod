package com.bslx.XueXiMod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;

/** 读取实际垂直视角。不使用 options 的 0–1 滑条。 */
@Mixin(GameRenderer.class)
public interface GameRendererFovInvoker {
    @Invoker("getFov")
    double xuexi$invokeFov(Camera camera, float partialTick, boolean useFovSetting);
}
