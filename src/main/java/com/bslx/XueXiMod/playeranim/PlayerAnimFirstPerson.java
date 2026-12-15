package com.bslx.XueXiMod.playeranim;

import java.util.Locale;

/**
 * 第一人称轨道选择和默认前下偏移。
 * 有同名 _fp 轨道就用它；否则复用第三人称，只推双手。合计约 0.14 格。
 * 模型部件坐标：正 Y 向下，正 Z 朝身体前方。
 */
public final class PlayerAnimFirstPerson {
    public static final float FORWARD_BLOCKS = 0.12F;
    public static final float DOWN_BLOCKS = 0.08F;
    public static final float PIXELS_PER_BLOCK = 16.0F;
    public static final String FILE_SUFFIX = "_fp.json";
    public static final String TRACK_SUFFIX = "_fp";

    private PlayerAnimFirstPerson() {
    }

    public static String trackPath(String animationPath, boolean firstPerson, boolean fpTrackPresent) {
        if (animationPath == null || animationPath.isEmpty()) {
            return "";
        }
        if (firstPerson && fpTrackPresent) {
            return animationPath + TRACK_SUFFIX;
        }
        return animationPath;
    }

    public static boolean useFallbackOffset(boolean firstPerson, boolean fpTrackPresent) {
        return firstPerson && !fpTrackPresent;
    }

    /** 只有当前镜头实体的第一人称通道才采专属轨。第三人称、其他玩家和自由镜头都不采。 */
    public static boolean sampleDedicatedTrack(boolean firstPersonPass, boolean cameraEntity, boolean fpTrackPresent) {
        return firstPersonPass && cameraEntity && fpTrackPresent;
    }

    /** 缺专属轨时，只给镜头实体的第一人称通道加前下偏移。 */
    public static boolean sampleFallbackOffset(boolean firstPersonPass, boolean cameraEntity, boolean fpTrackPresent) {
        return firstPersonPass && cameraEntity && !fpTrackPresent;
    }

    public static boolean isFpFileName(String fileName) {
        return fileName != null && fileName.endsWith(FILE_SUFFIX);
    }

    public static float offsetBlocks() {
        return (float) Math.sqrt(FORWARD_BLOCKS * FORWARD_BLOCKS + DOWN_BLOCKS * DOWN_BLOCKS);
    }

    public static float forwardPixels() {
        return FORWARD_BLOCKS * PIXELS_PER_BLOCK;
    }

    public static float downPixels() {
        return DOWN_BLOCKS * PIXELS_PER_BLOCK;
    }

    public static boolean offsetsArm(String partName) {
        if (partName == null) {
            return false;
        }
        String compact = partName.replace("_", "").toLowerCase(Locale.ROOT);
        return compact.equals("rightarm") || compact.equals("leftarm");
    }

    /**
     * 灼灼桃花按动作、主手和第一人称轨 tick 显隐。其他动作保持四肢都显示。
     * 参数顺序是右臂、左臂、右手持物、左手持物。
     */
    public static dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration configuration(
            net.minecraft.resources.ResourceLocation animationId,
            net.minecraft.world.entity.HumanoidArm mainArm,
            int tick) {
        boolean rightHanded = mainArm != net.minecraft.world.entity.HumanoidArm.LEFT;
        String path = animationId == null ? "" : animationId.getPath();
        if ("peach/zhuozhuo_present".equals(path)) {
            if (tick < 57) {
                return rightHanded
                        ? new dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration(true, true, true, false)
                        : new dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration(true, true, false, true);
            }
            return mainHandOnly(rightHanded);
        }
        if ("peach/zhuozhuo_idle".equals(path)
                || "peach/zhuozhuo_rise".equals(path)
                || "peach/zhuozhuo_cross".equals(path)
                || "peach/zhuozhuo_point".equals(path)
                || "peach/zhuozhuo_bloom".equals(path)) {
            return mainHandOnly(rightHanded);
        }
        if ("peach/snap_blossom".equals(path) || "peach/snap_blossom_fp".equals(path)) {
            return rightHanded
                    ? new dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration(true, true, true, false)
                    : new dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration(true, true, false, true);
        }
        return new dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration(true, true, true, true);
    }

    private static dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration mainHandOnly(boolean rightHanded) {
        return rightHanded
                ? new dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration(true, false, true, false)
                : new dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration(false, true, false, true);
    }
}
