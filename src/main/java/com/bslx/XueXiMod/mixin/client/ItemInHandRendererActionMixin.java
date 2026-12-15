package com.bslx.XueXiMod.mixin.client;

import java.util.UUID;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.bslx.XueXiMod.client.action.ActionClientPlayback;
import com.bslx.XueXiMod.client.action.ActionRenderQueries;
import com.bslx.XueXiMod.client.action.ModelPartSnapshot;
import com.bslx.XueXiMod.client.action.PoseStackGuard;
import com.bslx.XueXiMod.client.action.RenderPoseScope;
import com.bslx.XueXiMod.client.action.skinned.FirstPersonSkinDraw;
import com.bslx.XueXiMod.client.action.skinned.SkinSession;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutItemMount;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutScope;
import com.bslx.XueXiMod.client.action.cooperative.CooperativeActionViews;
import com.bslx.XueXiMod.client.action.cooperative.CooperativeFirstPerson;
import com.bslx.XueXiMod.client.action.cooperative.CooperativeGrip;
import com.bslx.XueXiMod.client.action.oblique.ObliqueSlashFirstPerson;
import com.bslx.XueXiMod.client.action.oblique.ObliqueSlashFpViews;
import com.bslx.XueXiMod.client.action.tidebreak.TidebreakFirstPerson;
import com.bslx.XueXiMod.client.action.tidebreak.TidebreakFpViews;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoStroke;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;

import org.joml.Quaternionf;

import com.mojang.blaze3d.vertex.PoseStack;

/**
 * 两个调用点都在 Forge 取消判断之后。
 * 接管的剑手把这一次挥砍进度清零，装备进度保持原值。
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererActionMixin {
    @Shadow
    private void renderArmWithItem(
            AbstractClientPlayer player,
            float partialTick,
            float interpolatedPitch,
            InteractionHand hand,
            float swingProgress,
            ItemStack stack,
            float equipProgress,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        throw new AssertionError();
    }

    @Shadow
    private void renderPlayerArm(
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            float equipProgress,
            float swingProgress,
            net.minecraft.world.entity.HumanoidArm arm) {
        throw new AssertionError();
    }

    @Shadow
    private ItemStack mainHandItem;

    @Inject(
            method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V",
            at = @At("HEAD"))
    private void xuexiBeginObliqueHandBatch(
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource.BufferSource buffer,
            LocalPlayer player,
            int packedLight,
            CallbackInfo callback) {
        ObliqueSlashFpViews.beginHandBatch();
        TidebreakFpViews.beginHandBatch();
        PeachZhuozhuoStroke.beginHandBatch();
        PeachZhuozhuoStroke.rememberHeldMain(this.mainHandItem);
        com.bslx.XueXiMod.client.action.sequential.SequentialAmplifyGrip.beginHandPass(partialTick);
    }

    @Inject(
            method = "renderPlayerArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IFFLnet/minecraft/world/entity/HumanoidArm;)V",
            at = @At("TAIL"),
            require = 1)
    private void xuexiSequentialGrip(
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            float equipProgress,
            float swingProgress,
            net.minecraft.world.entity.HumanoidArm arm,
            CallbackInfo callback) {
        LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null || arm == null || arm != player.getMainArm()) {
            return;
        }
        com.bslx.XueXiMod.client.action.sequential.SequentialAmplifyGrip.drawVanillaFirstPerson(
                player, poseStack, buffer, packedLight, -1, arm == net.minecraft.world.entity.HumanoidArm.LEFT);
    }

    @Redirect(
            method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),
            require = 2)
    private void xuexiRenderArm(
            ItemInHandRenderer renderer,
            AbstractClientPlayer player,
            float partialTick,
            float interpolatedPitch,
            InteractionHand hand,
            float swingProgress,
            ItemStack stack,
            float equipProgress,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        if (renderer != (ItemInHandRenderer) (Object) this) {
            throw new IllegalStateException("hand renderer receiver changed");
        }
        if (SpaceCutScope.push(player, partialTick, player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT)) {
            if (com.bslx.XueXiMod.client.playeranim.TideSeverAnimClient.yields(player)) {
                SpaceCutScope.pop();
                this.renderArmWithItem(player, partialTick, interpolatedPitch, hand,
                        swingProgress, stack, equipProgress, poseStack, buffer, packedLight);
                return;
            }
            if (com.bslx.XueXiMod.client.action.spacecut.DaojuePose.activeFor(player)
                    || com.bslx.XueXiMod.client.action.guided.GuidedReleasePose.activeFor(player)) {
                com.bslx.XueXiMod.client.action.spacecut.SpaceCutItemMount.HandSelection selection =
                        com.bslx.XueXiMod.client.action.spacecut.SpaceCutItemMount.capturedSelection();
                boolean mainSelected = selection == null || selection.mainHandSelected();
                boolean offSelected = selection != null && selection.offHandSelected();
                boolean submitHere = hand == InteractionHand.MAIN_HAND
                        ? mainSelected
                        : !mainSelected && offSelected;
                if (!submitHere) {
                    SpaceCutScope.pop();
                    return;
                }
                int daojueDepth = PoseStackGuard.depth(poseStack);
                ModelPartSnapshot daojueSnapshot = ModelPartSnapshot.capturePlayer(player);
                PlayerModel<?> daojueModel = firstPersonModel(player);
                try {
                    com.bslx.XueXiMod.client.action.spacecut.DaojueFirstPerson.draw(
                            (ItemInHandRenderer) (Object) this,
                            player,
                            partialTick,
                            hand,
                            stack,
                            equipProgress,
                            poseStack,
                            buffer,
                            packedLight);
                    if (com.bslx.XueXiMod.client.action.guided.FiveFingerHeartPose.activeFor(player)
                            && hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
                        com.bslx.XueXiMod.client.action.guided.FiveFingerHeartMount.drawFirstPerson(
                                (ItemInHandRenderer) (Object) this, player, poseStack, buffer, packedLight, partialTick);
                    }
                } finally {
                    try {
                        daojueSnapshot.restore();
                    } finally {
                        try {
                            SpaceCutScope.pop();
                        } finally {
                            PoseStackGuard.restore(poseStack, daojueDepth);
                        }
                    }
                }
                return;
            }
            int spaceCutDepth = PoseStackGuard.depth(poseStack);
            try {
                SpaceCutItemMount.drawFirstPerson(
                        renderer,
                        player,
                        partialTick,
                        hand,
                        stack,
                        poseStack,
                        buffer,
                        packedLight);
            } finally {
                try {
                    SpaceCutScope.pop();
                } finally {
                    PoseStackGuard.restore(poseStack, spaceCutDepth);
                }
            }
            return;
        }
        if (ObliqueSlashFpViews.active(player, partialTick)) {
            int obliqueDepth = PoseStackGuard.depth(poseStack);
            try {
                if (ObliqueSlashFpViews.claimDraw(player.getId(), player.level().getGameTime(), partialTick)) {
                    ObliqueSlashFirstPerson.draw(player, partialTick, poseStack, buffer, packedLight);
                }
            } finally {
                PoseStackGuard.restore(poseStack, obliqueDepth);
            }
            return;
        }
        if (TidebreakFpViews.active(player, partialTick)) {
            int tidebreakDepth = PoseStackGuard.depth(poseStack);
            try {
                if (TidebreakFpViews.claimDraw(player.getId(), player.level().getGameTime(), partialTick)) {
                    TidebreakFirstPerson.draw(player, partialTick, poseStack, buffer, packedLight);
                }
            } finally {
                PoseStackGuard.restore(poseStack, tidebreakDepth);
            }
            return;
        }
        if (CooperativeActionViews.holds(player)) {
            int cooperativeDepth = PoseStackGuard.depth(poseStack);
            ModelPartSnapshot cooperativeSnapshot = ModelPartSnapshot.capturePlayer(player);
            try {
                if (hand == InteractionHand.MAIN_HAND) {
                    CooperativeFirstPerson.draw(player, partialTick, poseStack, buffer, packedLight);
                }
            } finally {
                try {
                    cooperativeSnapshot.restore();
                } finally {
                    PoseStackGuard.restore(poseStack, cooperativeDepth);
                }
            }
            return;
        }
        if (xuexiBypassesHandAction(player)) {
            ItemDisplayContext peachContext = hand == InteractionHand.MAIN_HAND
                    ? (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT
                        ? net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                        : net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
                    : (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT
                        ? net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                        : net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND);
            PeachZhuozhuoStroke.beginItem(player, stack, peachContext,
                    player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT, partialTick);
            try {
                if (PeachZhuozhuoStroke.drawFirstPerson(
                    (ItemInHandRenderer) (Object) this, player, partialTick, hand, stack,
                    poseStack, buffer, packedLight)) {
                return;
            }
                this.renderArmWithItem(
                    player,
                    partialTick,
                    interpolatedPitch,
                    hand,
                    swingProgress,
                    stack,
                    equipProgress,
                    poseStack,
                    buffer,
                    packedLight);
            } finally {
                PeachZhuozhuoStroke.endItem();
            }
            return;
        }
        PlayerModel<?> model = firstPersonModel(player);
        int entryDepth = PoseStackGuard.depth(poseStack);
        ModelPartSnapshot snapshot = ModelPartSnapshot.capturePlayer(player);
        RenderPoseScope.runFirstPerson(model, player, () -> {
            try {
                SkinSession.openFirstPerson(model, player, partialTick);
                boolean takeHand = ActionRenderQueries.takeFirstPerson(player, hand, stack, partialTick);
                if (takeHand && FirstPersonSkinDraw.draw(player, hand, stack, equipProgress, poseStack, buffer, packedLight)) {
                    return;
                }
                PeachZhuozhuoStroke.beginItem(player, stack, hand == InteractionHand.MAIN_HAND
                        ? (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                            : net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
                        : (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                            : net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND),
                        player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT, partialTick);
                if (PeachZhuozhuoStroke.drawFirstPerson(
                        (ItemInHandRenderer) (Object) this, player, partialTick, hand, stack,
                        poseStack, buffer, packedLight)) {
                    return;
                }
                float swingUsed = takeHand ? 0.0F : swingProgress;
                this.renderArmWithItem(
                        player,
                        partialTick,
                        interpolatedPitch,
                        hand,
                        swingUsed,
                        stack,
                        equipProgress,
                        poseStack,
                        buffer,
                        packedLight);
            } finally {
                PeachZhuozhuoStroke.endItem();
                try {
                    snapshot.restore();
                } finally {
                    PoseStackGuard.restore(poseStack, entryDepth);
                }
            }
        });
    }

    private static PlayerModel<?> firstPersonModel(AbstractClientPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (player == null || minecraft == null || minecraft.getEntityRenderDispatcher() == null) {
            return null;
        }
        EntityRenderer<?> renderer = minecraft.getEntityRenderDispatcher().getRenderer(player);
        if (renderer instanceof PlayerRenderer playerRenderer) {
            return playerRenderer.getModel();
        }
        return null;
    }

    /** 没有播放记录且不在已有动作栈里时，左右手各走一次原版，挥砍进度保持传入值。 */
    private static boolean xuexiBypassesHandAction(AbstractClientPlayer player) {
        if (player == null || RenderPoseScope.depth() != 0) {
            return false;
        }
        UUID ownerId = player.getUUID();
        if (RenderPoseScope.frozenSample(ownerId) != null) {
            return false;
        }
        return !ActionClientPlayback.hasPlaybackRecord(ownerId);
    }

    /** 当前作用域已经握着这份采样时仍要算手部四元数；完全没有记录时不再创建姿态。 */
    private static boolean xuexiSkipsHeldAim(AbstractClientPlayer player) {
        if (player == null) {
            return false;
        }
        UUID ownerId = player.getUUID();
        if (RenderPoseScope.frozenSample(ownerId) != null) {
            return false;
        }
        return !ActionClientPlayback.hasPlaybackRecord(ownerId);
    }

    @Inject(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;applyItemArmAttackTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V",
                    shift = At.Shift.AFTER),
            require = 1)
    private void xuexiAimHeldItem(
            AbstractClientPlayer player,
            float partialTick,
            float interpolatedPitch,
            InteractionHand hand,
            float swingProgress,
            ItemStack stack,
            float equipProgress,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            CallbackInfo callback) {
        if (SpaceCutScope.activeFor(player) && !com.bslx.XueXiMod.client.action.spacecut.DaojuePose.activeFor(player)) {
            if (!com.bslx.XueXiMod.client.action.guided.GuidedReleasePose.activeFor(player)) {
            return;
            }
        }
        Quaternionf cooperativeTurn = CooperativeGrip.heldTurn(player, hand, partialTick);
        if (cooperativeTurn != null) {
            poseStack.mulPose(cooperativeTurn);
            return;
        }
        if (xuexiSkipsHeldAim(player)) {
            return;
        }
        Quaternionf held = ActionRenderQueries.firstPersonQuaternion(player, hand, stack, partialTick);
        if (held == null) {
            return;
        }
        poseStack.mulPose(held);
    }
}
