package com.bslx.XueXiMod.client.playeranim;

import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;
import com.bslx.XueXiMod.client.action.cooperative.CooperativeActionViews;
import com.bslx.XueXiMod.client.action.cooperative.CooperativePoseApplier;
import com.bslx.XueXiMod.client.action.cooperative.CooperativeWeaponCopy;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutArmDraw;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutItemMount;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutMatrices;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneEntity;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneKind;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneLifeState;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneResponseState;
import com.bslx.XueXiMod.shu.technique.release.clone.core.PresentationKey;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.Helper;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import dev.kosmx.playerAnim.impl.animation.IBendHelper;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/** 普通分身只借用本次绘制的第三人称姿态。协同由该演员自己的播放快照驱动。 */
public final class CloneSwordModel extends HumanoidModel<CloneEntity> {
    private SpaceCutFrame bodyFrame;
    private AnimationApplier tide;
    private ItemStack sword = ItemStack.EMPTY;
    private boolean leftHand;
    private float ownerYaw;
    private float cooperativePartial = Float.NaN;

    public CloneSwordModel(ModelPart root) {
        super(root);
    }

    public void capture(CloneEntity actor, float partialTick) {
        if (CooperativeActionViews.holds(actor)) {
            this.cooperativePartial = partialTick;
            return;
        }
        if (actor.kind() != CloneKind.NORMAL || actor.presentationKey() != PresentationKey.LEGACY_HUMANOID
                || actor.lifeState() != CloneLifeState.ACTIVE || !actor.isAlive() || actor.generation() <= 0L
                || actor.syncedSessionToken() == 0L || actor.ownerId() == null || actor.swinging
                || (actor.responseState() != CloneResponseState.READY && actor.responseState() != CloneResponseState.COOLDOWN)
                || actor.level().getEntity(actor.getId()) != actor) {
            return;
        }
        if (!(actor.level().getPlayerByUUID(actor.ownerId()) instanceof AbstractClientPlayer owner)
                || owner.level() != actor.level() || !owner.isAlive() || owner.isSpectator()
                || !(PlayerAnimationAccess.getPlayerAssociatedData(owner).get(PlayerAnimClient.RIG_ID)
                instanceof PlayerAnimRig rig)) {
            return;
        }
        this.bodyFrame = rig.cloneBody(partialTick);
        this.tide = rig.cloneTide(partialTick);
        if (this.bodyFrame == null && this.tide == null) {
            return;
        }
        this.ownerYaw = Mth.rotLerp(partialTick, owner.yBodyRotO, owner.yBodyRot);
        InteractionHand hand = SpaceCutItemMount.mountedHand(owner);
        if (hand != null) {
            this.sword = owner.getItemInHand(hand).copy();
            this.leftHand = this.tide != null && (owner.getMainArm() == HumanoidArm.LEFT) == (hand == InteractionHand.MAIN_HAND);
        }
    }

    public float visualYaw(float actorYaw) {
        return this.bodyFrame != null || this.tide != null ? this.ownerYaw : actorYaw;
    }

    @Override
    public void setupAnim(CloneEntity actor, float limbSwing, float limbAmount, float age, float headYaw, float headPitch) {
        if (Float.isFinite(this.cooperativePartial)) {
            CooperativePoseApplier.apply(this, actor, this.cooperativePartial);
            return;
        }
        if (this.bodyFrame == null && this.tide == null) {
            super.setupAnim(actor, limbSwing, limbAmount, age, headYaw, headPitch);
            return;
        }
        place("torso", this.body);
        place("head", this.head);
        this.hat.copyFrom(this.head);
        place("rightArm", this.rightArm);
        place("leftArm", this.leftArm);
        place("rightLeg", this.rightLeg);
        place("leftLeg", this.leftLeg);
        if (this.bodyFrame != null) {
            this.rightArm.visible = false;
            this.leftArm.visible = false;
        }
    }

    private void place(String name, ModelPart part) {
        if (this.tide != null) {
            this.tide.updatePart(name, part);
            return;
        }
        Vec3f pivot = SwordCurvePose.skeletalTransform(this.bodyFrame, name, TransformType.POSITION, Vec3f.ZERO);
        Vec3f rotation = SwordCurvePose.skeletalTransform(this.bodyFrame, name, TransformType.ROTATION, Vec3f.ZERO);
        part.setPos(pivot.getX(), pivot.getY(), pivot.getZ());
        part.setRotation(rotation.getX(), rotation.getY(), rotation.getZ());
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        super.renderToBuffer(poseStack, consumer, packedLight, packedOverlay, red, green, blue, alpha);
        if (this.bodyFrame != null) {
            SpaceCutArmDraw.drawCloneArms(poseStack, consumer, this.bodyFrame, packedLight, packedOverlay,
                    red, green, blue, alpha);
        }
    }

    public void drawWeapon(CloneEntity actor, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        if (Float.isFinite(this.cooperativePartial)) {
            CooperativeWeaponCopy.draw(this, actor, poseStack, buffers, packedLight);
            return;
        }
        if (this.sword.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        try {
            if (this.bodyFrame != null) {
                OpenMatrix4f grip = SpaceCutItemMount.gripMatrix(this.bodyFrame, false);
                if (grip == null) {
                    return;
                }
                SpaceCutMatrices.apply(poseStack, grip);
            } else {
                mountTide(poseStack);
            }
            ItemDisplayContext display = this.leftHand ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                    : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                    .renderItem(actor, this.sword, display, this.leftHand, poseStack, buffers, packedLight);
        } finally {
            poseStack.popPose();
        }
    }

    private void mountTide(PoseStack poseStack) {
        translateToHand(this.leftHand ? HumanoidArm.LEFT : HumanoidArm.RIGHT, poseStack);
        if (Helper.isBendEnabled()) {
            Vec3f bend = this.tide.get3DTransform(this.leftHand ? "leftArm" : "rightArm", TransformType.BEND, Vec3f.ZERO);
            float axis = -bend.getX();
            poseStack.translate(0.0F, 0.25F, 0.0F);
            poseStack.mulPose(new Quaternionf().rotateAxis(bend.getY(), (float) Math.cos(axis), 0.0F, (float) Math.sin(axis)));
            poseStack.translate(0.0F, -0.25F, 0.0F);
        }
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.translate(this.leftHand ? -0.0625F : 0.0625F, 0.125F, -0.625F);
        String item = this.leftHand ? "leftItem" : "rightItem";
        Vec3f offset = this.tide.get3DTransform(item, TransformType.POSITION, Vec3f.ZERO);
        Vec3f rotation = this.tide.get3DTransform(item, TransformType.ROTATION, Vec3f.ZERO);
        poseStack.translate(offset.getX() / 16.0F, offset.getY() / 16.0F, offset.getZ() / 16.0F);
        poseStack.mulPose(new Quaternionf().rotationZYX(rotation.getZ(), rotation.getY(), rotation.getX()));
    }

    public void release() {
        if (this.tide != null) {
            IBendHelper.INSTANCE.bend(this.body, null);
            IBendHelper.INSTANCE.bend(this.rightArm, null);
            IBendHelper.INSTANCE.bend(this.leftArm, null);
            IBendHelper.INSTANCE.bend(this.rightLeg, null);
            IBendHelper.INSTANCE.bend(this.leftLeg, null);
        }
        this.tide = null;
        this.bodyFrame = null;
        this.cooperativePartial = Float.NaN;
        this.sword = ItemStack.EMPTY;
        this.leftHand = false;
    }
}
