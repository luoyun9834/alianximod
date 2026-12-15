package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.LandingData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.TrackData;

/** 离萼后的同一实例飞到权威承托点。对照 runtime/motion.py 的 flight。 */
public final class PeachZhuozhuoMath {
    public static final float INSET_BLOCKS = 0.023F;
    /** 飞行结束和晚到地瓣共用的等比尺度。 */
    public static final float GROUND_SCALE = 1.0F;
    /** 样本站姿里 REF_husk 绕右手 Y 轴的角度。实际朝向另用 Minecraft 顺时针身体角。 */
    public static final float CATALOGUE_YAW_DEGREES = -46.0F;

    private PeachZhuozhuoMath() {
    }

    /**
     * 旧签名保持不变：余摆序号和滚转奇偶都用 {@code lot * 6 + shape} 里的 shape。
     * 花内槽位和份内形状不同时，用 {@link #flightPose}。
     */
    public static float[] flight(float progress, float[] start, float[] startQ, float[] end, float[] endQ,
                                 TrackData track, LandingData landing, int lot, int shape, float catalogueYaw) {
        float amount = clamp(progress);
        float curve = amount * amount * (3.0F - 2.0F * amount);
        float wave = (float) Math.sin(Math.PI * amount);
        float phase = (float) (Math.PI * 2.0D * amount);
        float[] position = new float[3];
        position[0] = start[0] * (1.0F - curve) + end[0] * curve;
        position[2] = start[2] * (1.0F - curve) + end[2] * curve;
        position[1] = start[1] + (end[1] - start[1]) * amount * amount * (2.0F - amount) - 0.09F * wave;
        float swayX = (0.052F * (float) Math.sin(phase + track.angle()) + track.radial() * 0.06F) * wave;
        float swayZ = (0.05F + 0.048F * (float) Math.sin(phase + lot * 6 + shape)) * wave;
        float yaw = catalogueYaw;
        position[0] += (float) (Math.cos(yaw) * swayX + Math.sin(yaw) * swayZ);
        position[2] += (float) (-Math.sin(yaw) * swayX + Math.cos(yaw) * swayZ);
        float[] rotation = slerp(startQ, endQ, curve);
        float spin = (float) Math.sin(phase) * (shape % 2 == 1 ? 0.84F : -0.74F);
        return new float[] {position[0], position[1], position[2], rotation[0], rotation[1], rotation[2], rotation[3], spin};
    }

    /**
     * 对照 motion.py flight。{@code landingIndex} 是 {@code lot * 6 + shape}，滚转奇偶用花内槽位。
     * 返回世界位置和已经乘上滚转的四元数，顺序 XYZW。
     */
    public static float[] flightPose(float progress, float[] start, float[] startQ, float[] end, float[] endQ,
                                     float angle, float radial, int landingIndex, int flowerSlot, float catalogueYaw) {
        float amount = clamp(progress);
        float curve = amount * amount * (3.0F - 2.0F * amount);
        float wave = (float) Math.sin(Math.PI * amount);
        float phase = (float) (Math.PI * 2.0D * amount);
        float[] position = new float[3];
        position[0] = start[0] * (1.0F - curve) + end[0] * curve;
        position[2] = start[2] * (1.0F - curve) + end[2] * curve;
        position[1] = start[1] + (end[1] - start[1]) * amount * amount * (2.0F - amount) - 0.09F * wave;
        float swayX = (0.052F * (float) Math.sin(phase + angle) + radial * 0.06F) * wave;
        float swayZ = (0.05F + 0.048F * (float) Math.sin(phase + landingIndex)) * wave;
        position[0] += (float) (Math.cos(catalogueYaw) * swayX + Math.sin(catalogueYaw) * swayZ);
        position[2] += (float) (-Math.sin(catalogueYaw) * swayX + Math.cos(catalogueYaw) * swayZ);
        float[] rotation = slerp(startQ, endQ, curve);
        float spin = (float) Math.sin(phase) * (flowerSlot % 2 == 1 ? 0.84F : -0.74F);
        float[] turned = multiplyQuat(rotation, axisAngle(0.7F, 0.1F, 0.4F, spin));
        return new float[] {position[0], position[1], position[2], turned[0], turned[1], turned[2], turned[3]};
    }

    /** 未膨胀盒的表面像素减去法线方向 0.023 格，再换成部位局部格。 */
    public static float[] rootBlocks(float minX, float minY, float minZ, float maxX, float maxY, float maxZ,
                                     float across, float upward, float ahead, float normalX, float normalY, float normalZ) {
        float inset = INSET_BLOCKS * 16.0F;
        return new float[] {
                (lerp(minX, maxX, across) - normalX * inset) / 16.0F,
                (lerp(minY, maxY, upward) - normalY * inset) / 16.0F,
                (lerp(minZ, maxZ, ahead) - normalZ * inset) / 16.0F
        };
    }

    /** Minecraft 身体角顺时针；样本 −46° 是右手旋转。返回 motion.py 的 world_from_catalogue_yaw。 */
    public static float catalogueYaw(float minecraftBodyYawDegrees) {
        return (float) Math.toRadians(-minecraftBodyYawDegrees - CATALOGUE_YAW_DEGREES);
    }

    public static float[] quaternion(float[] rowMajor) {
        if (rowMajor == null || rowMajor.length < 9) {
            return new float[] {0.0F, 0.0F, 0.0F, 1.0F};
        }
        float trace = rowMajor[0] + rowMajor[4] + rowMajor[8];
        float axisX;
        float axisY;
        float axisZ;
        float axisW;
        if (trace > 0.0F) {
            float scale = (float) Math.sqrt(trace + 1.0F) * 2.0F;
            axisW = 0.25F * scale;
            axisX = (rowMajor[7] - rowMajor[5]) / scale;
            axisY = (rowMajor[2] - rowMajor[6]) / scale;
            axisZ = (rowMajor[3] - rowMajor[1]) / scale;
        } else if (rowMajor[0] > rowMajor[4] && rowMajor[0] > rowMajor[8]) {
            float scale = (float) Math.sqrt(1.0F + rowMajor[0] - rowMajor[4] - rowMajor[8]) * 2.0F;
            axisW = (rowMajor[7] - rowMajor[5]) / scale;
            axisX = 0.25F * scale;
            axisY = (rowMajor[1] + rowMajor[3]) / scale;
            axisZ = (rowMajor[2] + rowMajor[6]) / scale;
        } else if (rowMajor[4] > rowMajor[8]) {
            float scale = (float) Math.sqrt(1.0F + rowMajor[4] - rowMajor[0] - rowMajor[8]) * 2.0F;
            axisW = (rowMajor[2] - rowMajor[6]) / scale;
            axisX = (rowMajor[1] + rowMajor[3]) / scale;
            axisY = 0.25F * scale;
            axisZ = (rowMajor[5] + rowMajor[7]) / scale;
        } else {
            float scale = (float) Math.sqrt(1.0F + rowMajor[8] - rowMajor[0] - rowMajor[4]) * 2.0F;
            axisW = (rowMajor[3] - rowMajor[1]) / scale;
            axisX = (rowMajor[2] + rowMajor[6]) / scale;
            axisY = (rowMajor[5] + rowMajor[7]) / scale;
            axisZ = 0.25F * scale;
        }
        return normalize(axisX, axisY, axisZ, axisW);
    }

    public static float[] multiplyQuat(float[] left, float[] right) {
        return normalize(
                left[3] * right[0] + left[0] * right[3] + left[1] * right[2] - left[2] * right[1],
                left[3] * right[1] - left[0] * right[2] + left[1] * right[3] + left[2] * right[0],
                left[3] * right[2] + left[0] * right[1] - left[1] * right[0] + left[2] * right[3],
                left[3] * right[3] - left[0] * right[0] - left[1] * right[1] - left[2] * right[2]);
    }

    /** 把旋转里的模型上方向转到承托法线。法线不可用时保持原旋转。 */
    public static float[] alignUp(float[] rotation, float[] normal) {
        if (rotation == null || rotation.length < 4) {
            return new float[] {0.0F, 0.0F, 0.0F, 1.0F};
        }
        if (normal == null || normal.length < 3) {
            return new float[] {rotation[0], rotation[1], rotation[2], rotation[3]};
        }
        float[] up = rotateVector(rotation, 0.0F, 1.0F, 0.0F);
        float[] target = normalizeVector(normal[0], normal[1], normal[2]);
        return multiplyQuat(rotationBetween(up, target), rotation);
    }

    /** 相邻世界帧。数组是位置、四元数和统一尺度。 */
    public static float[] blendPose(float[] start, float[] end, float amount) {
        if (start == null || start.length < 8) {
            return end == null ? new float[8] : end.clone();
        }
        if (end == null || end.length < 8) {
            return start.clone();
        }
        float clamped = Math.max(0.0F, Math.min(1.0F, amount));
        float[] result = new float[8];
        for (int axis = 0; axis < 3; axis++) {
            result[axis] = start[axis] + (end[axis] - start[axis]) * clamped;
        }
        float[] rotation = slerp(new float[] {start[3], start[4], start[5], start[6]},
                new float[] {end[3], end[4], end[5], end[6]}, clamped);
        System.arraycopy(rotation, 0, result, 3, 4);
        result[7] = start[7] + (end[7] - start[7]) * clamped;
        return result;
    }

    /** 行主序 3×4。前三列含尺度，第四列是世界位置。 */
    public static float[] affine(float x, float y, float z, float[] rotation, float scale) {
        float[] matrix = new float[12];
        float[] basis = rotation == null || rotation.length < 4
                ? new float[] {0.0F, 0.0F, 0.0F, 1.0F} : rotation;
        float size = Math.abs(scale) < 1.0E-4F ? 1.0F : scale;
        float axisX = basis[0];
        float axisY = basis[1];
        float axisZ = basis[2];
        float axisW = basis[3];
        matrix[0] = size * (1.0F - 2.0F * (axisY * axisY + axisZ * axisZ));
        matrix[1] = size * (2.0F * (axisX * axisY - axisW * axisZ));
        matrix[2] = size * (2.0F * (axisX * axisZ + axisW * axisY));
        matrix[3] = x;
        matrix[4] = size * (2.0F * (axisX * axisY + axisW * axisZ));
        matrix[5] = size * (1.0F - 2.0F * (axisX * axisX + axisZ * axisZ));
        matrix[6] = size * (2.0F * (axisY * axisZ - axisW * axisX));
        matrix[7] = y;
        matrix[8] = size * (2.0F * (axisX * axisZ - axisW * axisY));
        matrix[9] = size * (2.0F * (axisY * axisZ + axisW * axisX));
        matrix[10] = size * (1.0F - 2.0F * (axisX * axisX + axisY * axisY));
        matrix[11] = z;
        return matrix;
    }

    /** 父级 3×4 乘局部位置、四元数和尺度。父级里的镜像与非统一尺度保留到结果。 */
    public static float[] multiplyAffine(float[] parent, float[] local) {
        if (parent == null || parent.length < 12 || local == null || local.length < 8) {
            return parent == null ? null : parent.clone();
        }
        float localScale = Math.abs(local[7]) < 1.0E-4F ? 1.0F : local[7];
        float[] localMatrix = affine(local[0], local[1], local[2],
                new float[] {local[3], local[4], local[5], local[6]}, localScale);
        float[] combined = new float[12];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                float sum = 0.0F;
                for (int shared = 0; shared < 3; shared++) {
                    sum += parent[row * 4 + shared] * localMatrix[shared * 4 + column];
                }
                combined[row * 4 + column] = sum;
            }
            combined[row * 4 + 3] = parent[row * 4 + 3]
                    + parent[row * 4] * local[0]
                    + parent[row * 4 + 1] * local[1]
                    + parent[row * 4 + 2] * local[2];
        }
        return combined;
    }

    /** 在精确离萼时刻混合相邻世界矩阵，位置、旋转和尺度一起插值。 */
    public static float[] blendAffine(float[] start, float[] end, float amount) {
        float[] blended = blendPose(poseOf(start), poseOf(end), amount);
        return affine(blended[0], blended[1], blended[2],
                new float[] {blended[3], blended[4], blended[5], blended[6]}, blended[7]);
    }

    /** 从 3×4 取出位置、旋转和统一尺度。负行列式保留成负尺度。 */
    public static float[] poseOf(float[] affine) {
        if (affine == null || affine.length < 12) {
            return new float[] {0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F};
        }
        float scaleX = length(affine[0], affine[4], affine[8]);
        float scaleY = length(affine[1], affine[5], affine[9]);
        float scaleZ = length(affine[2], affine[6], affine[10]);
        float scale = (scaleX + scaleY + scaleZ) / 3.0F;
        float determinant = affine[0] * (affine[5] * affine[10] - affine[6] * affine[9])
                - affine[1] * (affine[4] * affine[10] - affine[6] * affine[8])
                + affine[2] * (affine[4] * affine[9] - affine[5] * affine[8]);
        if (determinant < 0.0F) {
            scale = -scale;
        }
        float safe = Math.abs(scale) < 1.0E-4F ? 1.0F : scale;
        float[] rotation = quaternion(new float[] {
                affine[0] / safe, affine[1] / safe, affine[2] / safe,
                affine[4] / safe, affine[5] / safe, affine[6] / safe,
                affine[8] / safe, affine[9] / safe, affine[10] / safe
        });
        return new float[] {affine[3], affine[7], affine[11], rotation[0], rotation[1], rotation[2], rotation[3], scale};
    }

    public static float[] axisAngle(float axisX, float axisY, float axisZ, float radians) {
        float length = (float) Math.sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ);
        if (length < 1.0E-6F || Math.abs(radians) < 1.0E-8F) {
            return new float[] {0.0F, 0.0F, 0.0F, 1.0F};
        }
        float scale = (float) Math.sin(radians * 0.5D) / length;
        return new float[] {axisX * scale, axisY * scale, axisZ * scale, (float) Math.cos(radians * 0.5D)};
    }

    /** 行主序刚体矩阵相乘。第四列平移单位是格。 */
    public static float[] multiplyRigid(float[] left, float[] right) {
        float[] combined = new float[16];
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 4; column++) {
                float sum = 0.0F;
                for (int shared = 0; shared < 4; shared++) {
                    sum += left[row * 4 + shared] * right[shared * 4 + column];
                }
                combined[row * 4 + column] = sum;
            }
        }
        return combined;
    }

    public static float[] invertRigid(float[] rowMajor) {
        float[] inverse = new float[16];
        inverse[0] = rowMajor[0];
        inverse[1] = rowMajor[4];
        inverse[2] = rowMajor[8];
        inverse[4] = rowMajor[1];
        inverse[5] = rowMajor[5];
        inverse[6] = rowMajor[9];
        inverse[8] = rowMajor[2];
        inverse[9] = rowMajor[6];
        inverse[10] = rowMajor[10];
        inverse[15] = 1.0F;
        float shiftX = rowMajor[3];
        float shiftY = rowMajor[7];
        float shiftZ = rowMajor[11];
        inverse[3] = -(inverse[0] * shiftX + inverse[1] * shiftY + inverse[2] * shiftZ);
        inverse[7] = -(inverse[4] * shiftX + inverse[5] * shiftY + inverse[6] * shiftZ);
        inverse[11] = -(inverse[8] * shiftX + inverse[9] * shiftY + inverse[10] * shiftZ);
        return inverse;
    }

    public static float[] sample(TrackData track, float second) {
        float[] samples = track.samples();
        if (samples.length < 18) {
            return new float[] {0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F};
        }
        int last = samples.length / 9 - 1;
        if (second <= samples[0]) {
            return row(samples, 0);
        }
        if (second >= samples[last * 9]) {
            return row(samples, last);
        }
        int index = 0;
        while (index < last && samples[(index + 1) * 9] < second) {
            index++;
        }
        float start = samples[index * 9];
        float end = samples[(index + 1) * 9];
        float blend = end <= start ? 0.0F : (second - start) / (end - start);
        float[] left = row(samples, index);
        float[] right = row(samples, index + 1);
        float[] result = new float[8];
        for (int axis = 0; axis < 3; axis++) {
            result[axis] = left[axis] + (right[axis] - left[axis]) * blend;
        }
        float[] rotation = slerp(new float[] {left[3], left[4], left[5], left[6]},
                new float[] {right[3], right[4], right[5], right[6]}, blend);
        System.arraycopy(rotation, 0, result, 3, 4);
        result[7] = left[7] + (right[7] - left[7]) * blend;
        return result;
    }

    private static float[] row(float[] samples, int index) {
        int offset = index * 9;
        return new float[] {samples[offset + 1], samples[offset + 2], samples[offset + 3], samples[offset + 4],
                samples[offset + 5], samples[offset + 6], samples[offset + 7], samples[offset + 8]};
    }

    private static float[] slerp(float[] start, float[] end, float amount) {
        float dot = start[0] * end[0] + start[1] * end[1] + start[2] * end[2] + start[3] * end[3];
        float axisX = end[0];
        float axisY = end[1];
        float axisZ = end[2];
        float axisW = end[3];
        if (dot < 0.0F) {
            dot = -dot;
            axisX = -axisX;
            axisY = -axisY;
            axisZ = -axisZ;
            axisW = -axisW;
        }
        if (dot > 0.9995F) {
            return normalize(start[0] + (axisX - start[0]) * amount, start[1] + (axisY - start[1]) * amount,
                    start[2] + (axisZ - start[2]) * amount, start[3] + (axisW - start[3]) * amount);
        }
        float theta = (float) Math.acos(clamp(dot));
        float inverse = (float) (1.0D / Math.sin(theta));
        float left = (float) Math.sin((1.0F - amount) * theta) * inverse;
        float right = (float) Math.sin(amount * theta) * inverse;
        return normalize(start[0] * left + axisX * right, start[1] * left + axisY * right,
                start[2] * left + axisZ * right, start[3] * left + axisW * right);
    }

    private static float[] normalize(float axisX, float axisY, float axisZ, float axisW) {
        float length = (float) Math.sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ + axisW * axisW);
        if (length < 1.0E-6F) {
            return new float[] {0.0F, 0.0F, 0.0F, 1.0F};
        }
        return new float[] {axisX / length, axisY / length, axisZ / length, axisW / length};
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static float lerp(float start, float end, float amount) {
        return start + (end - start) * amount;
    }

    private static float[] rotateVector(float[] rotation, float pointX, float pointY, float pointZ) {
        float axisX = rotation[0];
        float axisY = rotation[1];
        float axisZ = rotation[2];
        float axisW = rotation[3];
        float crossX = axisY * pointZ - axisZ * pointY;
        float crossY = axisZ * pointX - axisX * pointZ;
        float crossZ = axisX * pointY - axisY * pointX;
        return new float[] {
                pointX + 2.0F * (axisW * crossX + (axisY * crossZ - axisZ * crossY)),
                pointY + 2.0F * (axisW * crossY + (axisZ * crossX - axisX * crossZ)),
                pointZ + 2.0F * (axisW * crossZ + (axisX * crossY - axisY * crossX))
        };
    }

    private static float[] rotationBetween(float[] from, float[] to) {
        float dot = from[0] * to[0] + from[1] * to[1] + from[2] * to[2];
        if (dot > 0.9999F) {
            return new float[] {0.0F, 0.0F, 0.0F, 1.0F};
        }
        if (dot < -0.9999F) {
            float[] axis = Math.abs(from[1]) < 0.9F ? new float[] {0.0F, 1.0F, 0.0F} : new float[] {1.0F, 0.0F, 0.0F};
            float crossX = axis[1] * from[2] - axis[2] * from[1];
            float crossY = axis[2] * from[0] - axis[0] * from[2];
            float crossZ = axis[0] * from[1] - axis[1] * from[0];
            return axisAngle(crossX, crossY, crossZ, (float) Math.PI);
        }
        return axisAngle(from[1] * to[2] - from[2] * to[1], from[2] * to[0] - from[0] * to[2],
                from[0] * to[1] - from[1] * to[0], (float) Math.acos(clamp(dot)));
    }

    private static float[] normalizeVector(float axisX, float axisY, float axisZ) {
        float length = (float) Math.sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ);
        if (length < 1.0E-6F) {
            return new float[] {0.0F, 1.0F, 0.0F};
        }
        return new float[] {axisX / length, axisY / length, axisZ / length};
    }

    private static float length(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
}
