package com.bslx.XueXiMod.client.action.spacecut;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.joml.Quaternionf;

import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * 先在 Blockbench 空间沿父级做 ZYX 线性欧拉合成，
 * 再把合成旋转写成 (qx, -qy, qz, qw)，平移写成 (x, 24-y, z)。
 */
public final class SkeletalPoseSolver {
    private SkeletalPoseSolver() {
    }

    public static SpaceCutFrame compose(UUID ownerId, float elapsedSeconds, SkeletalPoseBinding binding) {
        if (ownerId == null || binding == null) {
            return null;
        }
        return compose(ownerId, binding.actionId(), elapsedSeconds, binding);
    }

    public static SpaceCutFrame compose(
            UUID ownerId,
            ResourceLocation actionId,
            float elapsedSeconds,
            SkeletalPoseBinding binding) {
        return compose(ownerId, actionId, elapsedSeconds, binding, null);
    }

    public static SpaceCutFrame compose(
            UUID ownerId,
            ResourceLocation actionId,
            float elapsedSeconds,
            SkeletalPoseBinding binding,
            Player player) {
        if (ownerId == null || binding == null) {
            return null;
        }
        float elapsed = Float.isFinite(elapsedSeconds) && elapsedSeconds >= 0.0F ? elapsedSeconds : 0.0F;
        Map<String, SolvedBone> solved = new HashMap<>();
        SpaceCutFrame.SpaceCutBone body = bake(binding, "Body", elapsed, solved, player);
        SpaceCutFrame.SpaceCutBone head = bake(binding, "Head", elapsed, solved, player);
        SpaceCutFrame.SpaceCutBone armRight = bake(binding, "ArmRight", elapsed, solved, player);
        SpaceCutFrame.SpaceCutBone forearmRight = bake(binding, "ForearmRight", elapsed, solved, player);
        SpaceCutFrame.SpaceCutBone swordHand = bake(binding, "SwordHand", elapsed, solved, player);
        SpaceCutFrame.SpaceCutBone armLeft = bake(binding, "ArmLeft", elapsed, solved, player);
        SpaceCutFrame.SpaceCutBone forearmLeft = bake(binding, "ForearmLeft", elapsed, solved, player);
        SpaceCutFrame.SpaceCutBone legRight = bake(binding, "LegRight", elapsed, solved, player);
        SpaceCutFrame.SpaceCutBone legLeft = bake(binding, "LegLeft", elapsed, solved, player);
        OpenMatrix4f swordRotation = swordHand.rotation();
        return new SpaceCutFrame(
                ownerId,
                actionId == null ? binding.actionId() : actionId,
                elapsed,
                body,
                head,
                armRight,
                forearmRight,
                swordHand,
                armLeft,
                forearmLeft,
                legRight,
                legLeft,
                -swordRotation.m10,
                -swordRotation.m11,
                -swordRotation.m12);
    }

    public static SolvedBone solve(SkeletalPoseBinding binding, String boneName, float elapsedSeconds) {
        return solve(binding, boneName, elapsedSeconds, new HashMap<>());
    }

    /** 把 right-palm 下的局部点送到当前 SwordHand 世界。掌点和剑骨原点重合。 */
    public static float[] palmPoint(SolvedBone swordHand, float localX, float localY, float localZ) {
        if (swordHand == null || swordHand.rotation == null) {
            return new float[] {0.0F, 0.0F, 0.0F};
        }
        float[] turned = rotate(swordHand.rotation, localX, localY, localZ);
        return new float[] {
                swordHand.worldX + turned[0],
                swordHand.worldY + turned[1],
                swordHand.worldZ + turned[2]
        };
    }

    private static SpaceCutFrame.SpaceCutBone bake(
            SkeletalPoseBinding binding,
            String boneName,
            float elapsedSeconds,
            Map<String, SolvedBone> solved,
            Player player) {
        SolvedBone solvedBone = solve(binding, boneName, elapsedSeconds, solved, player);
        return new SpaceCutFrame.SpaceCutBone(
                solvedBone.worldX,
                24.0F - solvedBone.worldY,
                solvedBone.worldZ,
                modelRotation(solvedBone.rotation));
    }

    private static SolvedBone solve(
            SkeletalPoseBinding binding,
            String boneName,
            float elapsedSeconds,
            Map<String, SolvedBone> solved) {
        return solve(binding, boneName, elapsedSeconds, solved, null);
    }

    private static SolvedBone solve(
            SkeletalPoseBinding binding,
            String boneName,
            float elapsedSeconds,
            Map<String, SolvedBone> solved,
            Player player) {
        SolvedBone cached = solved.get(boneName);
        if (cached != null) {
            return cached;
        }
        SkeletalPoseBinding.BoneTrack track = binding.boneTrack(boneName);
        float[] rotationDegrees = track.sampleRotation(elapsedSeconds);
        float[] shift = track.samplePosition(elapsedSeconds);
        float[] blended = DaojueReleaseBlend.blend(binding, boneName, elapsedSeconds, rotationDegrees, shift, player);
        if (blended != null) {
            rotationDegrees = new float[] {blended[0], blended[1], blended[2]};
            shift = new float[] {blended[3], blended[4], blended[5]};
        }
        float[] pivot = SkeletalPoseBinding.pivot(boneName);
        Quaternionf localRotation = blockbenchZyx(rotationDegrees[0], rotationDegrees[1], rotationDegrees[2]);
        float localX = pivot[0] + shift[0];
        float localY = pivot[1] + shift[1];
        float localZ = pivot[2] + shift[2];
        String parentName = SkeletalPoseBinding.parentName(boneName);
        SolvedBone solvedBone;
        if (parentName == null) {
            solvedBone = new SolvedBone(localX, localY, localZ, localRotation);
        } else {
            SolvedBone parent = solve(binding, parentName, elapsedSeconds, solved, player);
            float[] turned = rotate(parent.rotation, localX, localY, localZ);
            solvedBone = new SolvedBone(
                    parent.worldX + turned[0],
                    parent.worldY + turned[1],
                    parent.worldZ + turned[2],
                    product(parent.rotation, localRotation));
        }
        solved.put(boneName, solvedBone);
        return solvedBone;
    }

    static OpenMatrix4f modelRotation(Quaternionf blockbenchWorld) {
        Quaternionf flipped = new Quaternionf(
                blockbenchWorld.x(),
                -blockbenchWorld.y(),
                blockbenchWorld.z(),
                blockbenchWorld.w());
        float square = flipped.x() * flipped.x() + flipped.y() * flipped.y()
                + flipped.z() * flipped.z() + flipped.w() * flipped.w();
        if (!(square > 1.0E-8F)) {
            return new OpenMatrix4f();
        }
        float inverse = 1.0F / (float) Math.sqrt(square);
        flipped.set(flipped.x() * inverse, flipped.y() * inverse, flipped.z() * inverse, flipped.w() * inverse);
        return OpenMatrix4f.fromQuaternion(flipped);
    }

    private static Quaternionf blockbenchZyx(float pitchDegrees, float yawDegrees, float rollDegrees) {
        double halfPitch = Math.toRadians(pitchDegrees) * 0.5;
        double halfYaw = Math.toRadians(yawDegrees) * 0.5;
        double halfRoll = Math.toRadians(rollDegrees) * 0.5;
        double cosPitch = Math.cos(halfPitch);
        double sinPitch = Math.sin(halfPitch);
        double cosYaw = Math.cos(halfYaw);
        double sinYaw = Math.sin(halfYaw);
        double cosRoll = Math.cos(halfRoll);
        double sinRoll = Math.sin(halfRoll);
        return new Quaternionf(
                (float) (sinPitch * cosYaw * cosRoll - cosPitch * sinYaw * sinRoll),
                (float) (cosPitch * sinYaw * cosRoll + sinPitch * cosYaw * sinRoll),
                (float) (cosPitch * cosYaw * sinRoll - sinPitch * sinYaw * cosRoll),
                (float) (cosPitch * cosYaw * cosRoll + sinPitch * sinYaw * sinRoll));
    }

    private static Quaternionf product(Quaternionf left, Quaternionf right) {
        float leftX = left.x();
        float leftY = left.y();
        float leftZ = left.z();
        float leftW = left.w();
        float rightX = right.x();
        float rightY = right.y();
        float rightZ = right.z();
        float rightW = right.w();
        return new Quaternionf(
                leftW * rightX + leftX * rightW + leftY * rightZ - leftZ * rightY,
                leftW * rightY - leftX * rightZ + leftY * rightW + leftZ * rightX,
                leftW * rightZ + leftX * rightY - leftY * rightX + leftZ * rightW,
                leftW * rightW - leftX * rightX - leftY * rightY - leftZ * rightZ);
    }

    private static float[] rotate(Quaternionf quaternion, float coordinateX, float coordinateY, float coordinateZ) {
        float quatX = quaternion.x();
        float quatY = quaternion.y();
        float quatZ = quaternion.z();
        float quatW = quaternion.w();
        float tempX = 2.0F * (quatY * coordinateZ - quatZ * coordinateY);
        float tempY = 2.0F * (quatZ * coordinateX - quatX * coordinateZ);
        float tempZ = 2.0F * (quatX * coordinateY - quatY * coordinateX);
        return new float[] {
                coordinateX + quatW * tempX + (quatY * tempZ - quatZ * tempY),
                coordinateY + quatW * tempY + (quatZ * tempX - quatX * tempZ),
                coordinateZ + quatW * tempZ + (quatX * tempY - quatY * tempX)
        };
    }

    public static final class SolvedBone {
        private final float worldX;
        private final float worldY;
        private final float worldZ;
        private final Quaternionf rotation;

        private SolvedBone(float worldX, float worldY, float worldZ, Quaternionf rotation) {
            this.worldX = worldX;
            this.worldY = worldY;
            this.worldZ = worldZ;
            this.rotation = rotation;
        }

        public float worldX() {
            return this.worldX;
        }

        public float worldY() {
            return this.worldY;
        }

        public float worldZ() {
            return this.worldZ;
        }

        public Quaternionf rotation() {
            return new Quaternionf(this.rotation);
        }
    }
}
