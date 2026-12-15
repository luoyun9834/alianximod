package com.bslx.XueXiMod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.bslx.XueXiMod.client.SlashDepthSubmission;
import com.bslx.XueXiMod.client.StillSheetPlayback;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;

import org.joml.Matrix4f;

/** 每次 renderLevel 一个范围；循环内每次 renderEntity 再单独登记。 */
@Mixin(LevelRenderer.class)
public class LevelRendererSlashPassMixin {
    private static final String RENDER_LEVEL =
            "renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;)V";

    @Inject(method = RENDER_LEVEL, at = @At("HEAD"))
    private void xuexiOpenSlashLevel(
            PoseStack poseStack,
            float partialTick,
            long finishNanoTime,
            boolean renderBlockOutline,
            Camera camera,
            GameRenderer gameRenderer,
            LightTexture lightTexture,
            Matrix4f projectionMatrix,
            CallbackInfo callback) {
        SlashDepthSubmission.openLevel((LevelRenderer) (Object) this);
        StillSheetPlayback.openLevel((LevelRenderer) (Object) this);
    }

    @Inject(method = RENDER_LEVEL, at = @At("RETURN"))
    private void xuexiCloseSlashLevel(
            PoseStack poseStack,
            float partialTick,
            long finishNanoTime,
            boolean renderBlockOutline,
            Camera camera,
            GameRenderer gameRenderer,
            LightTexture lightTexture,
            Matrix4f projectionMatrix,
            CallbackInfo callback) {
        SlashDepthSubmission.closeLevel((LevelRenderer) (Object) this);
        StillSheetPlayback.closeLevel((LevelRenderer) (Object) this);
    }

    @Redirect(method = RENDER_LEVEL,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;renderEntity(Lnet/minecraft/world/entity/Entity;DDDFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V"),
            require = 1)
    private void xuexiRenderSlashEntity(
            LevelRenderer renderer,
            Entity entity,
            double cameraX,
            double cameraY,
            double cameraZ,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer) {
        LevelRenderer owner = (LevelRenderer) (Object) this;
        SlashDepthSubmission.enterEntity(owner, entity, poseStack, buffer);
        try {
            ((LevelRendererEntityAccess) (Object) this).xuexiRenderEntity(
                    entity, cameraX, cameraY, cameraZ, partialTick, poseStack, buffer);
        } finally {
            SlashDepthSubmission.leaveEntity(owner);
        }
    }

    @Inject(method = RENDER_LEVEL,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endLastBatch()V",
                    ordinal = 0),
            require = 1)
    private void xuexiSealSlashPass(
            PoseStack poseStack,
            float partialTick,
            long finishNanoTime,
            boolean renderBlockOutline,
            Camera camera,
            GameRenderer gameRenderer,
            LightTexture lightTexture,
            Matrix4f projectionMatrix,
            CallbackInfo callback) {
        SlashDepthSubmission.seal((LevelRenderer) (Object) this);
    }
}
