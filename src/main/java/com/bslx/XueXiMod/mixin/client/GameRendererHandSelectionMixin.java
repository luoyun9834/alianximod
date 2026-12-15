package com.bslx.XueXiMod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.bslx.XueXiMod.client.action.spacecut.SpaceCutItemMount;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;

/** 包住 GameRenderer 对原版双手绘制的唯一调用。内层抛错时也恢复进入前的手选择。 */
@Mixin(GameRenderer.class)
public class GameRendererHandSelectionMixin {
    @Redirect(
            method = "renderItemInHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/Camera;F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V"),
            require = 1)
    private void xuexiDrawHands(
            ItemInHandRenderer renderer,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource.BufferSource bufferSource,
            LocalPlayer player,
            int packedLight) {
        SpaceCutItemMount.runHands(
                player == null ? null : player.getMainArm(),
                SpaceCutItemMount.selectedByVanilla(player, true),
                SpaceCutItemMount.selectedByVanilla(player, false),
                () -> renderer.renderHandsWithItems(partialTick, poseStack, bufferSource, player, packedLight));
    }
}
