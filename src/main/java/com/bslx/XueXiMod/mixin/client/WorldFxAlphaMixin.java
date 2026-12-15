package com.bslx.XueXiMod.mixin.client;

import com.bslx.XueXiMod.client.WorldFxPass;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderInstance.class)
public class WorldFxAlphaMixin {
    @Inject(method = "apply", at = @At("RETURN"))
    private void xuexiCaptureOpacity(CallbackInfo ci) { WorldFxPass.captureAlpha(); }
}
