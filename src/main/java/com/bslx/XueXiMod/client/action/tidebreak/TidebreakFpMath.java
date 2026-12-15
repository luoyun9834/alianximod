package com.bslx.XueXiMod.client.action.tidebreak;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.bslx.XueXiMod.client.action.oblique.ObliqueSlashFpMath;

/** 断潮 v13 的加载适配。原运行文件的父序和绝对枢轴不能直接交给旧解算。 */
public final class TidebreakFpMath {
    public static final float ITEM_CENTER = 0.42426F;
    public static final float ITEM_SCALE = ObliqueSlashFpMath.MODEL_UNITS_PER_BLOCK * ObliqueSlashFpMath.TEXEL_MODEL_UNITS;
    public static final float ITEM_SHIFT = 0.28125F;
    private static final String ROOT = "FP_item_lens_at_eye";
    private static final String[] BONES = {
            ROOT,
            "FP_lens_inverse",
            "STEVE_forward_lean",
            "right_arm",
            "left_arm",
            "ITEM_arm_end"
    };
    private static final String[] PARENTS = {
            null,
            ROOT,
            "FP_lens_inverse",
            "STEVE_forward_lean",
            "STEVE_forward_lean",
            "right_arm"
    };

    private TidebreakFpMath() {
    }

    public static Map<String, Matrix4f> compose(List<TidebreakFpTrack.Bone> bones, float seconds) {
        if (bones == null || bones.isEmpty() || !Float.isFinite(seconds)) {
            return null;
        }
        Map<String, TidebreakFpTrack.Bone> byName = new LinkedHashMap<>();
        for (TidebreakFpTrack.Bone bone : bones) {
            byName.put(bone.name(), bone);
        }
        Map<String, Matrix4f> world = new LinkedHashMap<>();
        for (int index = 0; index < BONES.length; index++) {
            TidebreakFpTrack.Bone bone = byName.get(BONES[index]);
            String parentName = PARENTS[index];
            Matrix4f parent = parentName == null ? null : world.get(parentName);
            TidebreakFpTrack.Bone parentBone = parentName == null ? null : byName.get(parentName);
            if (bone == null || bone.pivot() == null || (parentName != null && (parent == null || parentBone == null))) {
                return null;
            }
            world.put(bone.name(), worldOf(parent, parentBone, bone, seconds));
        }
        return world;
    }

    public static Matrix4f camera(boolean mainOnRight) {
        float pitch = (float) Math.toRadians(TidebreakFpTrack.PITCH_DEGREES);
        float cosine = (float) Math.cos(pitch);
        float sine = (float) Math.sin(pitch);
        float unit = 1.0F / ObliqueSlashFpMath.MODEL_UNITS_PER_BLOCK;
        float xSign = mainOnRight ? -unit : unit;
        float eyeX = TidebreakFpTrack.EYE_X;
        float eyeY = TidebreakFpTrack.EYE_Y;
        float eyeZ = TidebreakFpTrack.EYE_Z;
        return new Matrix4f().set(
                xSign, 0.0F, 0.0F, 0.0F,
                0.0F, cosine * unit, sine * unit, 0.0F,
                0.0F, sine * unit, -cosine * unit, 0.0F,
                -(xSign * eyeX), -(cosine * eyeY + sine * eyeZ) * unit, -(sine * eyeY - cosine * eyeZ) * unit, 1.0F);
    }

    public static Matrix3f cameraNormal(boolean mainOnRight) {
        float pitch = (float) Math.toRadians(TidebreakFpTrack.PITCH_DEGREES);
        float cosine = (float) Math.cos(pitch);
        float sine = (float) Math.sin(pitch);
        float xSign = mainOnRight ? -1.0F : 1.0F;
        return new Matrix3f().set(
                xSign, 0.0F, 0.0F,
                0.0F, cosine, sine,
                0.0F, sine, -cosine);
    }

    public static Matrix4f item(Matrix4f bone) {
        if (bone == null) {
            return new Matrix4f();
        }
        return new Matrix4f(bone)
                .translate(ITEM_CENTER, ITEM_CENTER, 0.0F)
                .scale(ITEM_SCALE)
                .translate(ITEM_SHIFT, ITEM_SHIFT, 0.0F);
    }

    public static Vector3f point(Matrix4f bone, float localX, float localY, float localZ) {
        Vector4f transformed = new Vector4f(localX, localY, localZ, 1.0F);
        bone.transform(transformed);
        return new Vector3f(transformed.x, transformed.y, transformed.z);
    }

    public static Vector3f normal(Matrix4f bone, float x, float y, float z) {
        Matrix3f linear = new Matrix3f(bone);
        Vector3f transformed = new Vector3f(x, y, z);
        if (Math.abs(linear.determinant()) > 1.0E-8F) {
            linear.invert();
            linear.transpose();
            linear.transform(transformed);
        }
        float length = transformed.length();
        if (length > 1.0E-6F) {
            transformed.mul(1.0F / length);
        }
        return transformed;
    }

    private static Matrix4f worldOf(
            Matrix4f parent,
            TidebreakFpTrack.Bone parentBone,
            TidebreakFpTrack.Bone bone,
            float seconds) {
        float[] rotation = ObliqueSlashFpMath.sample(bone.rotation(), seconds);
        float[] position = ObliqueSlashFpMath.sample(bone.position(), seconds);
        float[] scale = scale(bone, seconds);
        float[] pivot = bone.pivot();
        float[] parentPivot = parentBone == null ? new float[] {0.0F, 0.0F, 0.0F} : parentBone.pivot();
        float[] quaternion = ObliqueSlashFpMath.blockbenchZyx(rotation[0], rotation[1], rotation[2]);
        Matrix4f local = new Matrix4f()
                .translate(
                        pivot[0] - parentPivot[0] + position[0],
                        pivot[1] - parentPivot[1] + position[1],
                        pivot[2] - parentPivot[2] + position[2])
                .rotate(new Quaternionf(quaternion[0], quaternion[1], quaternion[2], quaternion[3]))
                .scale(scale[0], scale[1], scale[2]);
        if (parent == null) {
            return local;
        }
        return new Matrix4f(parent).mul(local);
    }

    private static float[] scale(TidebreakFpTrack.Bone bone, float seconds) {
        if (bone.scale() == null || bone.scale().length == 0) {
            return new float[] {1.0F, 1.0F, 1.0F};
        }
        return ObliqueSlashFpMath.sample(bone.scale(), seconds);
    }
}
