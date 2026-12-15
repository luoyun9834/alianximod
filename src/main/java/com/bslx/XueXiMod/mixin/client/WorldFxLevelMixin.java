package com.bslx.XueXiMod.mixin.client;

import com.bslx.XueXiMod.client.WorldFxPass;
import com.bslx.XueXiMod.client.DeepPressureV7Capture;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class WorldFxLevelMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void xuexiOpenFx(CallbackInfo ci) { WorldFxPass.open((LevelRenderer)(Object)this); }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void xuexiCloseFx(CallbackInfo ci) { WorldFxPass.close(); }

    @Inject(method = "close", at = @At("HEAD"))
    private void xuexiReleaseTargets(CallbackInfo ci) { WorldFxPass.clearTargets(); }

    @Inject(method = "renderChunkLayer", at = @At("HEAD"))
    private void xuexiTerrainStart(RenderType type, PoseStack pose, double cameraX, double cameraY, double cameraZ,
                                   Matrix4f projection, CallbackInfo callback) {
        if (type == RenderType.translucent()) {
            DeepPressureV7Capture.beforeTranslucentWater((LevelRenderer)(Object)this);
            WorldFxPass.beforeWater((LevelRenderer)(Object)this);
        }
        if (type == RenderType.tripwire()) WorldFxPass.beginLayer(WorldFxPass.Layer.PARTICLES);
    }

    @Inject(method = "renderChunkLayer", at = @At("RETURN"))
    private void xuexiTerrainEnd(RenderType type, PoseStack pose, double cameraX, double cameraY, double cameraZ,
                                 Matrix4f projection, CallbackInfo callback) {
        if (type == RenderType.translucent()) WorldFxPass.endLayer(WorldFxPass.Layer.WATER);
    }

    @Inject(method = "renderClouds", at = @At("HEAD"))
    private void xuexiCloudStart(CallbackInfo ci) { WorldFxPass.beginLayer(WorldFxPass.Layer.CLOUDS); }

    @Inject(method = "renderClouds", at = @At("RETURN"))
    private void xuexiCloudEnd(CallbackInfo ci) { WorldFxPass.endLayer(WorldFxPass.Layer.CLOUDS); }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSnowAndRain(Lnet/minecraft/client/renderer/LightTexture;FDDD)V"))
    private void xuexiBeforeRain(CallbackInfo ci) { WorldFxPass.submit((LevelRenderer)(Object)this, false); }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderDebug(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/Camera;)V"))
    private void xuexiAfterComposite(CallbackInfo ci) { WorldFxPass.submit((LevelRenderer)(Object)this, true); }
}
