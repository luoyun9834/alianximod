package com.bslx.XueXiMod.client.playeranim;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

import net.minecraft.resources.ResourceLocation;

/** 灼灼桃花第一人称相机锚定的纯矩阵。不读实体，也不改相机。 */
public final class PlayerAnimFpPose {
    private PlayerAnimFpPose() {
    }

    public static boolean peach(ResourceLocation animationId) {
        if (animationId == null || !"xueximod".equals(animationId.getNamespace())) {
            return false;
        }
        return switch (animationId.getPath()) {
            case "peach/zhuozhuo_present", "peach/zhuozhuo_idle", "peach/zhuozhuo_rise",
                    "peach/zhuozhuo_cross", "peach/zhuozhuo_point", "peach/zhuozhuo_bloom" -> true;
            default -> false;
        };
    }

    public static Matrix4f anchor(float cameraYawDegrees, float bodyYawDegrees, float pitchDegrees, float eyeHeight) {
        Matrix4f pose = new Matrix4f();
        pose.rotate(rotationY(180.0F - cameraYawDegrees));
        pose.translate(0.0F, eyeHeight, 0.0F);
        pose.rotate(rotationX(-pitchDegrees));
        pose.translate(0.0F, -eyeHeight, 0.0F);
        pose.rotate(rotationY(bodyYawDegrees - 180.0F));
        return pose;
    }

    private static Quaternionf rotationX(float degrees) {
        return new Quaternionf().rotationX(degrees * ((float) Math.PI / 180.0F));
    }

    private static Quaternionf rotationY(float degrees) {
        return new Quaternionf().rotationY(degrees * ((float) Math.PI / 180.0F));
    }
}
