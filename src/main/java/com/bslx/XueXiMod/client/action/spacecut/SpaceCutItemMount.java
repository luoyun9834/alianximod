package com.bslx.XueXiMod.client.action.spacecut;

import java.util.ArrayDeque;

import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;

import com.bslx.XueXiMod.client.CondensedEdgeGlintDraw;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;

/**
 * 真实剑只在动作期挂到右手刀骨。主手在左时仍由右手渲染，结束绘制后不改库存和主手设置。
 * 没有剑就不生成示意刀。另一只手的非剑物品留在那只前臂腕部。
 * 一次首人称双手绘制只在开始时决定提交手，后续单手事件不能改这次选择。
 */
public final class SpaceCutItemMount {
    private static final ThreadLocal<ArrayDeque<HandSelection>> HANDS = ThreadLocal.withInitial(ArrayDeque::new);
    /** 居中后的棕色缠把：(3.5, 3.5, 8) / 16 再减 0.5。方块中心不是这个点。 */
    private static final float GRIP_CENTER_X = 3.5F / 16.0F - 0.5F;
    private static final float GRIP_CENTER_Y = 3.5F / 16.0F - 0.5F;
    private static final float GRIP_CENTER_Z = 0.0F;
    /** 生成剑刀身 normalize(1, 1, 0)，扁平面法线 +Z，刃宽是刀身叉法线。 */
    private static final float MESH_BLADE_X = 0.7071067811865476F;
    private static final float MESH_BLADE_Y = 0.7071067811865476F;
    private static final float MESH_BLADE_Z = 0.0F;
    private static final float MESH_FLAT_X = 0.0F;
    private static final float MESH_FLAT_Y = 0.0F;
    private static final float MESH_FLAT_Z = 1.0F;
    private static final float MESH_EDGE_X = 0.7071067811865476F;
    private static final float MESH_EDGE_Y = -0.7071067811865476F;
    private static final float MESH_EDGE_Z = 0.0F;
    /** 右手 handheld 的 rotationXYZ 作用在刃宽和斜向刀身上。法线经同一旋转后是 (-1, 0, 0)。 */
    private static final float[] THIRD_EDGE = {0.0F, 0.1736481777F, 0.9848077530F};
    private static final float[] THIRD_BLADE = {0.0F, 0.9848077530F, -0.1736481777F};
    private static final float[] FIRST_EDGE = {0.0F, -0.3420201433F, 0.9396926208F};
    private static final float[] FIRST_BLADE = {0.0F, 0.9396926208F, 0.3420201433F};
    /** 原版右手 handheld 展示平移，单位是方块。renderItem 先平移再旋转再缩放。 */
    private static final float[] THIRD_GRIP = {0.0F, 4.0F / 16.0F, 0.5F / 16.0F};
    private static final float[] FIRST_GRIP = {1.13F / 16.0F, 3.2F / 16.0F, 1.13F / 16.0F};
    private static final float THIRD_SCALE = 0.85F;
    private static final float FIRST_SCALE = 0.68F;
    private static final float WRIST = 6.0F * SpaceCutSampler.PIXEL;

    private SpaceCutItemMount() {
    }

    public static void drawFirstPerson(
            ItemInHandRenderer renderer,
            AbstractClientPlayer player,
            float partialTick,
            InteractionHand hand,
            ItemStack stack,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight) {
        HandSelection selection = currentSelection();
        boolean submitRightPalm = selection != null && selection.rightPalmHand() == hand;
        drawFirstPerson(renderer, player, partialTick, hand, stack, poseStack, buffers, packedLight, submitRightPalm);
    }

    public static void drawFirstPerson(
            ItemInHandRenderer renderer,
            AbstractClientPlayer player,
            float partialTick,
            InteractionHand hand,
            ItemStack stack,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight,
            boolean submitRightPalm) {
        SpaceCutFrame frame = SpaceCutScope.current();
        if (renderer == null || player == null || frame == null || DaojuePose.current(frame)
                || poseStack == null || buffers == null) {
            return;
        }
        HumanoidArm arm = armOf(player, hand);
        boolean rightSide = arm == HumanoidArm.RIGHT;
        poseStack.pushPose();
        try {
            float lookPitch = player.getViewXRot(partialTick);
            float lookYaw = player.getViewYRot(partialTick);
            float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
            float pitchBob = lookPitch;
            float yawBob = lookYaw;
            if (player instanceof LocalPlayer localPlayer) {
                pitchBob = Mth.lerp(partialTick, localPlayer.xBobO, localPlayer.xBob);
                yawBob = Mth.lerp(partialTick, localPlayer.yBobO, localPlayer.yBob);
            }
            float pitchResidual = (lookPitch - pitchBob) * 0.1F;
            float yawResidual = (lookYaw - yawBob) * 0.1F;
            poseStack.mulPose(Axis.YP.rotationDegrees(-yawResidual));
            poseStack.mulPose(Axis.XP.rotationDegrees(-pitchResidual));
            poseStack.mulPose(Axis.XP.rotationDegrees(lookPitch));
            poseStack.mulPose(Axis.YP.rotationDegrees(Mth.wrapDegrees(bodyYaw - lookYaw)));
            if (!player.isInvisible()) {
                ResourceLocation skin = player.getSkinTextureLocation();
                boolean slimArms = "slim".equals(player.getModelName());
                PlayerModelPart sleevePart = rightSide ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE;
                SpaceCutArmDraw.drawFirstPersonLimb(
                        poseStack,
                        buffers.getBuffer(RenderType.entityCutoutNoCull(skin)),
                        frame,
                        rightSide,
                        slimArms,
                        player.isModelPartShown(sleevePart),
                        packedLight,
                        OverlayTexture.NO_OVERLAY);
            }
            InteractionHand sourceHand = swordHand(player);
            if (stack != null && !stack.isEmpty() && sourceHand != hand) {
                drawWrist(renderer, player, frame, rightSide, stack, true, poseStack, buffers, packedLight);
            }
            if (submitRightPalm && sourceHand != null) {
                ItemStack mounted = sourceHand == InteractionHand.MAIN_HAND ? player.getMainHandItem() : player.getOffhandItem();
                drawSword(renderer, player, frame, mounted, true, poseStack, buffers, packedLight);
                com.bslx.XueXiMod.client.action.guided.GuidedReleaseKnuckle.drawFirstPerson(
                        player, partialTick, poseStack, buffers, packedLight);
                com.bslx.XueXiMod.client.action.sequential.SequentialAmplifyGrip.drawFirstPerson(
                        player, partialTick, poseStack, buffers, packedLight, player.getMainArm() == HumanoidArm.LEFT);
                if (buffers instanceof MultiBufferSource.BufferSource bufferSource) {
                    CondensedEdgeGlintDraw.draw(poseStack, bufferSource, true, packedLight);
                }
            }
        } finally {
            poseStack.popPose();
        }
    }

    public static boolean redirectThirdPerson(
            ItemInHandRenderer renderer,
            LivingEntity entity,
            ItemStack stack,
            HumanoidArm arm,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight) {
        SpaceCutFrame frame = SpaceCutScope.current();
        if (renderer == null || frame == null || DaojuePose.current(frame)
                || com.bslx.XueXiMod.client.action.guided.GuidedReleasePose.current(frame)
                || com.bslx.XueXiMod.client.playeranim.TideSeverAnimClient.yields(frame)
                || !(entity instanceof Player player) || arm == null) {
            return false;
        }
        if (com.bslx.XueXiMod.client.playeranim.PlayerAnimClient.consumesForearm(player)) {
            return false;
        }
        if (!player.getUUID().equals(frame.ownerId())) {
            return false;
        }
        boolean rightSide = arm == HumanoidArm.RIGHT;
        InteractionHand sourceHand = swordHand(player);
        HumanoidArm sourceArm = sourceHand == null ? null : armOf(player, sourceHand);
        if (stack != null && !stack.isEmpty() && sourceArm != arm) {
            drawWrist(renderer, player, frame, rightSide, stack, false, poseStack, buffers, packedLight);
        }
        if (rightSide && sourceHand != null) {
            ItemStack mounted = sourceHand == InteractionHand.MAIN_HAND ? player.getMainHandItem() : player.getOffhandItem();
            drawSword(renderer, player, frame, mounted, false, poseStack, buffers, packedLight);
            if (buffers instanceof MultiBufferSource.BufferSource bufferSource) {
                CondensedEdgeGlintDraw.draw(poseStack, bufferSource, false, packedLight);
            }
        }
        if ((player.getMainArm() == HumanoidArm.RIGHT) == rightSide) {
            Float sampled = com.bslx.XueXiMod.client.action.sequential.SequentialAmplifyGrip.bodyPartial();
            com.bslx.XueXiMod.client.action.sequential.SequentialAmplifyGrip.drawFirstPerson(
                    player, sampled == null ? 0.0F : sampled, poseStack, buffers, packedLight,
                    player.getMainArm() == HumanoidArm.LEFT);
        }
        return true;
    }

    private static void drawSword(
            ItemInHandRenderer renderer,
            Player player,
            SpaceCutFrame frame,
            ItemStack mounted,
            boolean cameraSpace,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight) {
        if (mounted == null || mounted.isEmpty() || frame.swordHand() == null) {
            return;
        }
        OpenMatrix4f mount = mountMatrix(frame, cameraSpace, cameraSpace);
        if (mount == null) {
            return;
        }
        poseStack.pushPose();
        try {
            SpaceCutMatrices.apply(poseStack, mount);
            renderer.renderItem(
                    player,
                    mounted,
                    cameraSpace ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    false,
                    poseStack,
                    buffers,
                    packedLight);
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawWrist(
            ItemInHandRenderer renderer,
            Player player,
            SpaceCutFrame frame,
            boolean rightSide,
            ItemStack stack,
            boolean cameraSpace,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight) {
        SpaceCutFrame.SpaceCutBone forearm = rightSide ? frame.forearmRight() : frame.forearmLeft();
        if (forearm == null) {
            return;
        }
        OpenMatrix4f placed = cameraSpace ? SpaceCutMatrices.placeCamera(forearm) : SpaceCutMatrices.placeModel(forearm);
        ItemDisplayContext display = wristContext(cameraSpace, rightSide);
        poseStack.pushPose();
        try {
            SpaceCutMatrices.apply(poseStack, placed);
            poseStack.translate(0.0F, WRIST, 0.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.translate(rightSide ? 0.0625F : -0.0625F, 0.125F, -0.625F);
            renderer.renderItem(player, stack, display, !rightSide, poseStack, buffers, packedLight);
        } finally {
            poseStack.popPose();
        }
    }

    private static ItemDisplayContext wristContext(boolean cameraSpace, boolean rightSide) {
        if (cameraSpace) {
            return rightSide ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        }
        return rightSide ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
    }

    private static OpenMatrix4f mountMatrix(SpaceCutFrame frame, boolean cameraSpace, boolean firstPersonDisplay) {
        float bladeX = frame.bladeX();
        float bladeY = frame.bladeY();
        float bladeZ = frame.bladeZ();
        OpenMatrix4f sword = frame.swordHand().rotation();
        float sideX = sword.m00;
        float sideY = sword.m01;
        float sideZ = sword.m02;
        if (cameraSpace) {
            float[] blade = new float[3];
            float[] side = new float[3];
            SpaceCutMatrices.flipCamera(bladeX, bladeY, bladeZ, blade);
            SpaceCutMatrices.flipCamera(sideX, sideY, sideZ, side);
            bladeX = blade[0];
            bladeY = blade[1];
            bladeZ = blade[2];
            sideX = side[0];
            sideY = side[1];
            sideZ = side[2];
        }
        float bladeLength = length(bladeX, bladeY, bladeZ);
        if (!(bladeLength > 1.0E-4F)) {
            return null;
        }
        bladeX /= bladeLength;
        bladeY /= bladeLength;
        bladeZ /= bladeLength;
        float along = sideX * bladeX + sideY * bladeY + sideZ * bladeZ;
        sideX -= along * bladeX;
        sideY -= along * bladeY;
        sideZ -= along * bladeZ;
        float sideLength = length(sideX, sideY, sideZ);
        if (!(sideLength > 1.0E-4F)) {
            return null;
        }
        sideX /= sideLength;
        sideY /= sideLength;
        sideZ /= sideLength;
        float thirdX = sideY * bladeZ - sideZ * bladeY;
        float thirdY = sideZ * bladeX - sideX * bladeZ;
        float thirdZ = sideX * bladeY - sideY * bladeX;
        float[] sourceSide = firstPersonDisplay ? FIRST_EDGE : THIRD_EDGE;
        float[] sourceBlade = firstPersonDisplay ? FIRST_BLADE : THIRD_BLADE;
        float sourceThirdX = sourceSide[1] * sourceBlade[2] - sourceSide[2] * sourceBlade[1];
        float sourceThirdY = sourceSide[2] * sourceBlade[0] - sourceSide[0] * sourceBlade[2];
        float sourceThirdZ = sourceSide[0] * sourceBlade[1] - sourceSide[1] * sourceBlade[0];
        float[] targetSide = {sideX, sideY, sideZ};
        float[] targetBlade = {bladeX, bladeY, bladeZ};
        float[] targetThird = {thirdX, thirdY, thirdZ};
        float[] sourceThird = {sourceThirdX, sourceThirdY, sourceThirdZ};
        OpenMatrix4f mount = new OpenMatrix4f();
        writeMapped(mount, 0, targetSide, targetBlade, targetThird, sourceSide, sourceBlade, sourceThird);
        writeMapped(mount, 1, targetSide, targetBlade, targetThird, sourceSide, sourceBlade, sourceThird);
        writeMapped(mount, 2, targetSide, targetBlade, targetThird, sourceSide, sourceBlade, sourceThird);
        float[] displayShift = firstPersonDisplay ? FIRST_GRIP : THIRD_GRIP;
        float displayScale = firstPersonDisplay ? FIRST_SCALE : THIRD_SCALE;
        float gripOnEdge = GRIP_CENTER_X * MESH_EDGE_X + GRIP_CENTER_Y * MESH_EDGE_Y + GRIP_CENTER_Z * MESH_EDGE_Z;
        float gripOnBlade = GRIP_CENTER_X * MESH_BLADE_X + GRIP_CENTER_Y * MESH_BLADE_Y + GRIP_CENTER_Z * MESH_BLADE_Z;
        float gripOnFlat = GRIP_CENTER_X * MESH_FLAT_X + GRIP_CENTER_Y * MESH_FLAT_Y + GRIP_CENTER_Z * MESH_FLAT_Z;
        float carriedX = mount.m00 * displayShift[0] + mount.m10 * displayShift[1] + mount.m20 * displayShift[2];
        float carriedY = mount.m01 * displayShift[0] + mount.m11 * displayShift[1] + mount.m21 * displayShift[2];
        float carriedZ = mount.m02 * displayShift[0] + mount.m12 * displayShift[1] + mount.m22 * displayShift[2];
        carriedX += displayScale * (gripOnEdge * targetSide[0] + gripOnBlade * targetBlade[0] + gripOnFlat * targetThird[0]);
        carriedY += displayScale * (gripOnEdge * targetSide[1] + gripOnBlade * targetBlade[1] + gripOnFlat * targetThird[1]);
        carriedZ += displayScale * (gripOnEdge * targetSide[2] + gripOnBlade * targetBlade[2] + gripOnFlat * targetThird[2]);
        SpaceCutFrame.SpaceCutBone hand = frame.swordHand();
        if (cameraSpace) {
            float[] camera = SpaceCutMatrices.cameraPoint(hand.pivotX(), hand.pivotY(), hand.pivotZ());
            mount.m30 = camera[0] - carriedX;
            mount.m31 = camera[1] - carriedY;
            mount.m32 = camera[2] - carriedZ;
        } else {
            mount.m30 = hand.pivotX() * SpaceCutSampler.PIXEL - carriedX;
            mount.m31 = hand.pivotY() * SpaceCutSampler.PIXEL - carriedY;
            mount.m32 = hand.pivotZ() * SpaceCutSampler.PIXEL - carriedZ;
        }
        return mount;
    }

    private static void writeMapped(
            OpenMatrix4f mount,
            int row,
            float[] targetSide,
            float[] targetBlade,
            float[] targetThird,
            float[] sourceSide,
            float[] sourceBlade,
            float[] sourceThird) {
        // 这一行把展示空间里的刃宽、斜向刀身和 +Z 法线送上 SwordHand。renderItem 再乘一次展示旋转后，刀轴只剩一次。
        float columnX = targetSide[row] * sourceSide[0] + targetBlade[row] * sourceBlade[0] + targetThird[row] * sourceThird[0];
        float columnY = targetSide[row] * sourceSide[1] + targetBlade[row] * sourceBlade[1] + targetThird[row] * sourceThird[1];
        float columnZ = targetSide[row] * sourceSide[2] + targetBlade[row] * sourceBlade[2] + targetThird[row] * sourceThird[2];
        if (row == 0) {
            mount.m00 = columnX;
            mount.m10 = columnY;
            mount.m20 = columnZ;
        } else if (row == 1) {
            mount.m01 = columnX;
            mount.m11 = columnY;
            mount.m21 = columnZ;
        } else {
            mount.m02 = columnX;
            mount.m12 = columnY;
            mount.m22 = columnZ;
        }
    }

    private static InteractionHand swordHand(Player player) {
        return mountedHand(player);
    }

    /** 在原版双手绘制之前固定选择。调用方必须用 {@link #runHands} 包住原调用。 */
    private static void beginHands(
            HumanoidArm mainArm,
            boolean mainHandSelected,
            boolean offHandSelected) {
        HANDS.get().push(new HandSelection(mainArm, mainHandSelected, offHandSelected));
    }

    /**
     * 保存进入前的深度，绘制结束后恢复到这一层。
     * 内层失败只弹出自己，外层选择仍留在栈顶。
     */
    public static void runHands(
            HumanoidArm mainArm,
            boolean mainHandSelected,
            boolean offHandSelected,
            Runnable drawCall) {
        if (drawCall == null) {
            throw new IllegalArgumentException("hand draw is missing");
        }
        int savedDepth = handDepth();
        beginHands(mainArm, mainHandSelected, offHandSelected);
        try {
            drawCall.run();
        } finally {
            restoreHands(savedDepth);
        }
    }

    public static void restoreHands(int savedDepth) {
        ArrayDeque<HandSelection> hands = HANDS.get();
        while (hands.size() > savedDepth) {
            hands.pop();
        }
        if (hands.isEmpty()) {
            HANDS.remove();
        }
    }

    public static int handDepth() {
        return HANDS.get().size();
    }

    public static HandSelection capturedSelection() {
        return currentSelection();
    }

    /**
     * 与 ItemInHandRenderer.evaluateWhichHandsToRender 同一判断。
     * 该方法是包内私有，Mixin 只能复制这份判断，不能直接调用。
     */
    public static boolean selectedByVanilla(LocalPlayer player, boolean mainHand) {
        if (player == null) {
            return false;
        }
        ItemStack mainStack = player.getMainHandItem();
        ItemStack offStack = player.getOffhandItem();
        HandSelection selection = evaluateVanillaHands(
                player.getMainArm(),
                bow(mainStack) || bow(offStack),
                crossbow(mainStack) || crossbow(offStack),
                player.isUsingItem(),
                player.getUsedItemHand(),
                bowLike(player.getUseItem()),
                chargedCrossbow(mainStack),
                chargedCrossbow(offStack));
        return mainHand ? selection.mainHandSelected() : selection.offHandSelected();
    }

    /** 与 ItemInHandRenderer.evaluateWhichHandsToRender 同一选择，供无玩家的证明复用。 */
    public static HandSelection evaluateVanillaHands(
            HumanoidArm mainArm,
            boolean holdingBow,
            boolean holdingCrossbow,
            boolean usingItem,
            InteractionHand usedHand,
            boolean usedItemBowLike,
            boolean mainCharged,
            boolean offHandCharged) {
        boolean mainHandSelected = true;
        boolean offHandSelected = true;
        if (holdingBow || holdingCrossbow) {
            if (usingItem) {
                if (usedItemBowLike) {
                    mainHandSelected = usedHand == InteractionHand.MAIN_HAND;
                    offHandSelected = usedHand == InteractionHand.OFF_HAND;
                } else if (usedHand == InteractionHand.MAIN_HAND && offHandCharged) {
                    offHandSelected = false;
                }
            } else if (mainCharged) {
                offHandSelected = false;
            }
        }
        return new HandSelection(mainArm, mainHandSelected, offHandSelected);
    }

    private static HandSelection currentSelection() {
        ArrayDeque<HandSelection> hands = HANDS.get();
        return hands.isEmpty() ? null : hands.peek();
    }

    public static InteractionHand mountedHand(Player player) {
        if (player == null) {
            return null;
        }
        return mountedHand(player.getMainHandItem(), player.getOffhandItem());
    }

    public static InteractionHand mountedHand(ItemStack mainHand, ItemStack offHand) {
        return mountedHand(isSword(mainHand), isSword(offHand));
    }

    public static InteractionHand mountedHand(boolean mainHandSword, boolean offHandSword) {
        if (mainHandSword) {
            return InteractionHand.MAIN_HAND;
        }
        if (offHandSword) {
            return InteractionHand.OFF_HAND;
        }
        return null;
    }

    public static boolean rightPalmCall(Player player, InteractionHand hand) {
        if (player == null) {
            return false;
        }
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offHand = player.getOffhandItem();
        ItemStack usedItem = player.getUseItem();
        boolean usedBowLike = usedItem != null && !usedItem.isEmpty() && (usedItem.is(Items.BOW) || usedItem.is(Items.CROSSBOW));
        HandSelection selection = evaluateVanillaHands(
                player.getMainArm(),
                bow(mainHand) || bow(offHand),
                crossbow(mainHand) || crossbow(offHand),
                player.isUsingItem(),
                player.getUsedItemHand(),
                usedBowLike,
                chargedCrossbow(mainHand),
                chargedCrossbow(offHand));
        return selection.rightPalmHand() == hand;
    }

    /** 原版上弦弩可能只调用一只手。右掌剑只挂在这次实际绘制的稳定调用上。 */
    public static boolean rightPalmCall(
            HumanoidArm mainArm,
            boolean mainHandDrawn,
            boolean offHandDrawn,
            InteractionHand hand) {
        return new HandSelection(mainArm, mainHandDrawn, offHandDrawn).rightPalmHand() == hand;
    }

    public static boolean chargedCrossbow(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(Items.CROSSBOW) && CrossbowItem.isCharged(stack);
    }

    private static boolean bow(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(Items.BOW);
    }

    private static boolean crossbow(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(Items.CROSSBOW);
    }

    private static boolean bowLike(ItemStack stack) {
        return bow(stack) || crossbow(stack);
    }

    public static OpenMatrix4f gripMatrix(SpaceCutFrame frame, boolean cameraSpace) {
        return mountMatrix(frame, cameraSpace, cameraSpace);
    }

    public static void rememberedGrip(SpaceCutFrame frame, boolean cameraSpace, float[] destination) {
        OpenMatrix4f grip = gripMatrix(frame, cameraSpace);
        if (grip == null || destination == null || destination.length < 3) {
            return;
        }
        destination[0] = grip.m30;
        destination[1] = grip.m31;
        destination[2] = grip.m32;
    }

    private static boolean isSword(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof SwordItem;
    }

    private static HumanoidArm armOf(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND) {
            return player.getMainArm();
        }
        return player.getMainArm().getOpposite();
    }

    private static float length(float coordinateX, float coordinateY, float coordinateZ) {
        return (float) Math.sqrt(coordinateX * coordinateX + coordinateY * coordinateY + coordinateZ * coordinateZ);
    }

    public static final class HandSelection {
        private final HumanoidArm mainArm;
        private final boolean mainHandSelected;
        private final boolean offHandSelected;

        private HandSelection(HumanoidArm mainArm, boolean mainHandSelected, boolean offHandSelected) {
            this.mainArm = mainArm;
            this.mainHandSelected = mainHandSelected;
            this.offHandSelected = offHandSelected;
        }

        public boolean mainHandSelected() {
            return this.mainHandSelected;
        }

        public boolean offHandSelected() {
            return this.offHandSelected;
        }

        public HumanoidArm mainArm() {
            return this.mainArm;
        }

        public InteractionHand rightPalmHand() {
            if (this.mainArm == null) {
                return null;
            }
            InteractionHand physicalRight = this.mainArm == HumanoidArm.RIGHT
                    ? InteractionHand.MAIN_HAND
                    : InteractionHand.OFF_HAND;
            boolean physicalRightSelected = physicalRight == InteractionHand.MAIN_HAND
                    ? this.mainHandSelected
                    : this.offHandSelected;
            if (physicalRightSelected) {
                return physicalRight;
            }
            if (this.mainHandSelected) {
                return InteractionHand.MAIN_HAND;
            }
            if (this.offHandSelected) {
                return InteractionHand.OFF_HAND;
            }
            return null;
        }
    }
}
