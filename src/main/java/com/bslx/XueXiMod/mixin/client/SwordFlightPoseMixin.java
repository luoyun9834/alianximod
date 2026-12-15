package com.bslx.XueXiMod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoStroke;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimClient;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimFpPose;
import com.bslx.XueXiMod.shu.technique.sword.SwordEntity;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

/** 只取消御剑乘客这一帧的坐姿和鞘翅俯冲。其他载具与其他术式保持原版。 */
@Mixin(PlayerRenderer.class)
public abstract class SwordFlightPoseMixin {
    @Redirect(
            method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;isFallFlying()Z"),
            require = 1)
    private boolean xuexiSwordFlightStands(AbstractClientPlayer rider) {
        return rider.isFallFlying() && !ridesSwordFlight(rider);
    }

    @Inject(
            method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),
            require = 1)
    private void xuexiSwordFlightStands(
            AbstractClientPlayer rider,
            float yaw,
            float partialTick,
            com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffer,
            int packedLight,
            CallbackInfo callback) {
        if (!ridesSwordFlight(rider)) {
            return;
        }
        PlayerModel<?> model = ((PlayerRenderer) (Object) this).getModel();
        if (model != null) {
            model.riding = false;
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),
            require = 1)
    private void xuexiPeachProjectionOpen(
            AbstractClientPlayer player,
            float yaw,
            float partialTick,
            com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffer,
            int packedLight,
            CallbackInfo callback) {
        if (peachFirstPerson(player, partialTick)) {
            PeachZhuozhuoStroke.openFirstPersonProjection(buffer);
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
                    shift = At.Shift.AFTER),
            require = 1)
    private void xuexiPeachProjectionClose(
            AbstractClientPlayer player,
            float yaw,
            float partialTick,
            com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffer,
            int packedLight,
            CallbackInfo callback) {
        PeachZhuozhuoStroke.closeFirstPersonProjection(buffer);
    }

    @Inject(
            method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V",
            at = @At("HEAD"),
            require = 1)
    private void xuexiPeachFirstPersonAnchor(
            AbstractClientPlayer player,
            com.mojang.blaze3d.vertex.PoseStack pose,
            float ageInTicks,
            float bodyYaw,
            float partialTick,
            CallbackInfo callback) {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft == null ? null : minecraft.gameRenderer.getMainCamera();
        Entity cameraEntity = camera == null ? null : camera.getEntity();
        if (!FirstPersonMode.isFirstPersonPass()
                || minecraft == null
                || player != minecraft.player
                || player != minecraft.getCameraEntity()
                || cameraEntity != player
                || !minecraft.options.getCameraType().isFirstPerson()
                || !PlayerAnimClient.fpAnchorFor(player)
                || !standsUpright(player, partialTick)) {
            return;
        }
        org.joml.Matrix4f anchor = PlayerAnimFpPose.anchor(
                camera.getYRot(), bodyYaw, camera.getXRot(), player.getEyeHeight());
        pose.mulPoseMatrix(anchor);
    }

    private static boolean peachFirstPerson(AbstractClientPlayer player, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft == null ? null : minecraft.gameRenderer.getMainCamera();
        Entity cameraEntity = camera == null ? null : camera.getEntity();
        return FirstPersonMode.isFirstPersonPass()
                && minecraft != null
                && player == minecraft.player
                && player == minecraft.getCameraEntity()
                && cameraEntity == player
                && minecraft.options.getCameraType().isFirstPerson()
                && PlayerAnimClient.fpAnchorFor(player)
                && standsUpright(player, partialTick);
    }

    private static boolean standsUpright(AbstractClientPlayer player, float partialTick) {
        return player.getSwimAmount(partialTick) <= 0.0F
                && !player.isFallFlying()
                && !player.isAutoSpinAttack()
                && player.getPose() == Pose.STANDING
                && !player.isPassenger()
                && !player.isSleeping()
                && !player.isDeadOrDying()
                && !PlayerRenderer.isEntityUpsideDown(player)
                && !player.isFullyFrozen();
    }

    private static boolean ridesSwordFlight(LivingEntity rider) {
        return rider != null && rider.getVehicle() instanceof SwordEntity sword && sword.flightPresentation();
    }
}
