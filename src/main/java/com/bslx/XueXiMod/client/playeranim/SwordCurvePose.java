package com.bslx.XueXiMod.client.playeranim;

import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;
import com.bslx.XueXiMod.animation.runtime.ActionSampleContext;
import com.bslx.XueXiMod.client.action.ActionClientPlayback;
import com.bslx.XueXiMod.client.action.ActionRenderClock;
import com.bslx.XueXiMod.client.action.VanillaEuler;
import com.bslx.XueXiMod.client.action.cooperative.CooperativePoseMap;
import com.bslx.XueXiMod.client.action.cooperative.CooperativeActionTracks;
import com.bslx.XueXiMod.client.action.cooperative.CooperativeActionViews;
import com.bslx.XueXiMod.client.action.cooperative.CooperativePose;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutSampler;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseBinding;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary;
import com.bslx.XueXiMod.playeranim.SwordCastAnim;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

/**
 * 按原施放时钟采样确认曲线，并把身体、头、腿和上臂交给 Player Animator。
 * 胸腔局部旋转只写入 torso。body 是整个上身的全局弯曲，不再放同一份局部旋转。
 * 前臂弯曲只有绕立方体横向轴的一个角度，多轴前臂和剑骨不写入 bend 或手持物，避免握点偏离。
 * 同一渲染 partial 只求解一次。
 */
final class SwordCurvePose implements IAnimation {
    static final int BODY = 1;
    static final int COOPERATIVE = 2;
    /** 与骨骼采样相同：小于这个角度的轴视为没有转动。 */
    static final float AXIS_EPSILON_DEGREES = 0.05F;

    private static final FirstPersonConfiguration HANDS = new FirstPersonConfiguration(true, true, true, true);

    private final AbstractClientPlayer owner;
    private final ResourceLocation claimId;
    private final int kind;
    private final RenderSampleCache<SpaceCutFrame> skeletal = new RenderSampleCache<>();
    private long sampledGameTick = Long.MIN_VALUE;
    private boolean stopped;

    SwordCurvePose(AbstractClientPlayer owner, ResourceLocation claimId, int kind) {
        this.owner = owner;
        this.claimId = claimId;
        this.kind = kind;
    }

    boolean cooperative() {
        return this.kind == COOPERATIVE;
    }

    boolean occupies() {
        if (this.stopped || this.owner == null || this.owner.level() == null) {
            return false;
        }
        ResourceLocation legacy = SwordCastAnim.legacyOf(this.claimId);
        if (legacy == null) {
            return false;
        }
        if (this.kind == COOPERATIVE) {
            return CooperativeActionViews.playing(this.owner, legacy)
                    && CooperativeActionTracks.loaded(legacy);
        }
        ActionSampleContext sample = ActionClientPlayback.inspect(
                this.owner.getUUID(), this.owner.level().getGameTime(), 0.0F);
        return sample.active() && this.claimId.equals(SwordCastAnim.claimFor(sample.visualActionId()));
    }

    /** 当前帧前臂能用一条弯曲表示时，原分段手臂和旧挂剑让位。多轴帧保持原绘制。 */
    boolean consumesForearm() {
        if (this.kind != BODY || !occupies()) {
            return false;
        }
        float tickDelta = ActionRenderClock.partialOr(0.0F);
        SpaceCutFrame frame = bodyFrame(tickDelta);
        return frame != null && bendable(frame, "ForearmRight") && bendable(frame, "ForearmLeft");
    }

    SpaceCutFrame bodyFrame(float tickDelta) {
        long gameTick = this.owner.level().getGameTime();
        if (this.sampledGameTick != gameTick) {
            this.skeletal.clear();
            this.sampledGameTick = gameTick;
        }
        SpaceCutFrame frame = this.skeletal.get(tickDelta, () -> SpaceCutSampler.sample(this.owner, tickDelta));
        return frame != null && this.claimId.equals(SwordCastAnim.claimFor(frame.actionId())) ? frame : null;
    }

    void stop() {
        this.stopped = true;
        this.skeletal.clear();
    }

    @Override
    public void setupAnim(float tickDelta) {
        if (!occupies()) {
            this.skeletal.clear();
            return;
        }
        if (this.kind == BODY) {
            bodyFrame(tickDelta);
        }
    }

    static boolean singleBend(float pitchDegrees, float yawDegrees, float rollDegrees) {
        return Math.abs(yawDegrees) <= AXIS_EPSILON_DEGREES && Math.abs(rollDegrees) <= AXIS_EPSILON_DEGREES;
    }

    @Override
    public boolean isActive() {
        return occupies();
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        if (!occupies() || modelName == null || type == null) {
            return value0;
        }
        if (this.kind == COOPERATIVE) {
            return cooperativeTransform(modelName, type, tickDelta, value0);
        }
        return skeletalTransform(bodyFrame(tickDelta), modelName, type, value0);
    }

    static Vec3f skeletalTransform(SpaceCutFrame frame, String modelName, TransformType type, Vec3f value0) {
        if ("body".equals(modelName)) {
            return value0;
        }
        if (frame == null) {
            return value0;
        }
        SpaceCutFrame.SpaceCutBone bone = skeletalBone(frame, modelName);
        if (type == TransformType.BEND) {
            return forearmBend(frame, modelName);
        }
        if (bone == null || "rightItem".equals(modelName) || "leftItem".equals(modelName)) {
            if (type == TransformType.ROTATION && "rightItem".equals(modelName) && bendable(frame, "ForearmRight")) {
                return itemRotation(frame);
            }
            return value0;
        }
        if (type == TransformType.POSITION) {
            if ("torso".equals(modelName)) {
                return neck(bone);
            }
            return new Vec3f(bone.pivotX(), bone.pivotY(), bone.pivotZ());
        }
        if (type == TransformType.ROTATION) {
            return euler(bone.rotation(), value0);
        }
        return value0;
    }

    private Vec3f cooperativeTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        ResourceLocation legacy = SwordCastAnim.legacyOf(this.claimId);
        if ("body".equals(modelName)) {
            return value0;
        }
        CooperativePose pose = CooperativeActionViews.pose(this.owner, tickDelta);
        if (pose == null || legacy == null || !CooperativeActionViews.playing(this.owner, legacy)) {
            return value0;
        }
        if (type == TransformType.POSITION) {
            return cooperativePosition(modelName, value0);
        }
        if (type == TransformType.ROTATION) {
            return cooperativeRotation(pose, modelName, value0);
        }
        return value0;
    }

    private static SpaceCutFrame.SpaceCutBone skeletalBone(SpaceCutFrame frame, String modelName) {
        return switch (modelName) {
            case "torso" -> frame.body();
            case "head" -> frame.head();
            case "rightArm" -> frame.armRight();
            case "leftArm" -> frame.armLeft();
            case "rightLeg" -> frame.legRight();
            case "leftLeg" -> frame.legLeft();
            default -> null;
        };
    }

    private static Vec3f forearmBend(SpaceCutFrame frame, String modelName) {
        String boneName = "rightArm".equals(modelName)
                ? "ForearmRight"
                : "leftArm".equals(modelName) ? "ForearmLeft" : null;
        float[] local = localRotation(frame, boneName);
        if (local == null || !singleBend(local[0], local[1], local[2])) {
            return Vec3f.ZERO;
        }
        return new Vec3f(0.0F, (float) Math.toRadians(local[0]), 0.0F);
    }

    private static Vec3f itemRotation(SpaceCutFrame frame) {
        float[] local = localRotation(frame, "SwordHand");
        if (local == null) {
            return Vec3f.ZERO;
        }
        return new Vec3f(
                (float) Math.toRadians(local[0]),
                (float) Math.toRadians(local[1]),
                (float) Math.toRadians(local[2]));
    }

    private static boolean bendable(SpaceCutFrame frame, String boneName) {
        float[] local = localRotation(frame, boneName);
        return local != null && singleBend(local[0], local[1], local[2]);
    }

    private static float[] localRotation(SpaceCutFrame frame, String boneName) {
        if (frame == null || boneName == null) {
            return null;
        }
        SkeletalPoseBinding binding = SkeletalPoseLibrary.binding(frame.actionId());
        if (binding == null || !binding.hasBone(boneName)) {
            return null;
        }
        float[] rotation = binding.boneTrack(boneName).sampleRotation(frame.elapsedSeconds());
        if (rotation == null || rotation.length < 3) {
            return null;
        }
        return rotation;
    }

    private static Vec3f neck(SpaceCutFrame.SpaceCutBone body) {
        OpenMatrix4f rotation = body.rotation();
        return new Vec3f(
                body.pivotX() - 12.0F * rotation.m10,
                body.pivotY() - 12.0F * rotation.m11,
                body.pivotZ() - 12.0F * rotation.m12);
    }

    private static Vec3f euler(OpenMatrix4f rotation, Vec3f fallback) {
        VanillaEuler euler = eulerOrNull(rotation);
        if (euler == null) {
            return fallback;
        }
        return new Vec3f(euler.pitchRadians(), euler.yawRadians(), euler.rollRadians());
    }

    private static VanillaEuler eulerOrNull(OpenMatrix4f rotation) {
        try {
            return VanillaEuler.from(rotation);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static Vec3f cooperativePosition(String modelName, Vec3f fallback) {
        CooperativePoseMap.Part part = cooperativePart(modelName);
        if (part == null) {
            return fallback;
        }
        CooperativePoseMap.Placement placed = CooperativePoseMap.placement(part, null);
        return new Vec3f(placed.x(), placed.y(), placed.z());
    }

    private static Vec3f cooperativeRotation(CooperativePose pose, String modelName, Vec3f fallback) {
        CooperativePoseMap.Part part = cooperativePart(modelName);
        if (part == null) {
            return fallback;
        }
        CooperativePoseMap.Placement placed = CooperativePoseMap.placement(part, pose);
        return new Vec3f(placed.pitch(), placed.yaw(), placed.roll());
    }

    private static CooperativePoseMap.Part cooperativePart(String modelName) {
        return switch (modelName) {
            case "torso" -> CooperativePoseMap.Part.TORSO;
            case "head" -> CooperativePoseMap.Part.HEAD;
            case "rightArm" -> CooperativePoseMap.Part.RIGHT_ARM;
            case "leftArm" -> CooperativePoseMap.Part.LEFT_ARM;
            case "rightLeg" -> CooperativePoseMap.Part.RIGHT_LEG;
            case "leftLeg" -> CooperativePoseMap.Part.LEFT_LEG;
            default -> null;
        };
    }

    @Override
    public FirstPersonMode getFirstPersonMode(float tickDelta) {
        return FirstPersonMode.VANILLA;
    }

    @Override
    public FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
        return HANDS;
    }
}
