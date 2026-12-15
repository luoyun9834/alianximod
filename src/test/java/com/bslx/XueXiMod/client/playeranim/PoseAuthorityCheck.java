package com.bslx.XueXiMod.client.playeranim;

import java.nio.file.Files;
import java.nio.file.Path;

import com.bslx.XueXiMod.client.action.PoseWriteRoute;
import com.bslx.XueXiMod.client.action.cooperative.CooperativePose;
import com.bslx.XueXiMod.client.action.cooperative.CooperativePoseMap;

/** 核对主骨只走一路、身体通道不重复，以及同一帧不重复求解。不启动游戏。 */
public final class PoseAuthorityCheck {
    private static int assertions;

    private PoseAuthorityCheck() {
    }

    public static void main(String[] programArguments) throws Exception {
        routes();
        oneSamplePerFrame();
        sharedMap();
        sources();
        System.out.println("PoseAuthorityCheck assertions " + assertions);
    }

    private static void routes() {
        check(PoseWriteRoute.mainBones(true, true, false) == PoseWriteRoute.Writer.PLAYER_ANIMATOR,
                "第三人称自己的动作只由新层写主骨");
        check(!PoseWriteRoute.placesLegacyMainBones(PoseWriteRoute.Writer.PLAYER_ANIMATOR),
                "新层写入时旧主骨让位");
        check(PoseWriteRoute.mainBones(true, false, true) == PoseWriteRoute.Writer.VANILLA_VIEW,
                "原版视图没有模型写入时保留原采样");
        check(PoseWriteRoute.placesLegacyMainBones(PoseWriteRoute.Writer.VANILLA_VIEW),
                "第一人称仍摆放手部");
        check(PoseWriteRoute.mainBones(false, true, false) == PoseWriteRoute.Writer.LEGACY,
                "抢占或结束后不再占用旧动作");
        check(PoseWriteRoute.mainBones(false, false, true) == PoseWriteRoute.Writer.LEGACY,
                "未迁动作仍走原路径");
        check(PoseWriteRoute.placesLegacyMainBones(PoseWriteRoute.Writer.LEGACY),
                "旧路径仍写主骨");
    }

    private static void oneSamplePerFrame() {
        RenderSampleCache<String> cache = new RenderSampleCache<>();
        int[] solves = {0};
        for (int query = 0; query < 18; query++) {
            String value = cache.get(0.3F, () -> {
                solves[0]++;
                return "frame";
            });
            check("frame".equals(value), "同一帧返回同一份采样");
        }
        check(solves[0] == 1 && cache.solves() == 1, "六个部件的位置、旋转和弯曲只求解一次");
        cache.get(0.8F, () -> {
            solves[0]++;
            return "next";
        });
        check(solves[0] == 2, "换了渲染时刻才重新采样");
        cache.clear();
        cache.get(0.8F, () -> {
            solves[0]++;
            return "again";
        });
        check(solves[0] == 3, "停播后不沿用上一帧");
    }

    private static void sharedMap() {
        CooperativePose slash = pose(65.0F, 0.0F, -75.0F, 0.0F);
        CooperativePoseMap.Placement arm = CooperativePoseMap.placement(CooperativePoseMap.Part.RIGHT_ARM, slash);
        near(arm.x(), -5.0F, "右臂外移");
        near(arm.y(), 2.0F, "右臂下落");
        near(arm.pitch(), (float) Math.toRadians(-65.0F), "俯仰取反");
        near(arm.roll(), (float) Math.toRadians(75.0F), "滚转取反");
        CooperativePose mirrored = pose(65.0F, 0.0F, 75.0F, 0.0F);
        CooperativePoseMap.Placement mirrorArm = CooperativePoseMap.placement(
                CooperativePoseMap.Part.RIGHT_ARM, mirrored);
        near(mirrorArm.roll(), (float) Math.toRadians(-75.0F), "镜像只反转滚转");
        CooperativePose spin = pose(0.0F, 0.0F, 0.0F, 360.0F);
        near(CooperativePoseMap.rootSpinRadians(spin), (float) Math.toRadians(-360.0F), "回旋根偏航保留整圈");
        CooperativePoseMap.Placement torso = CooperativePoseMap.placement(CooperativePoseMap.Part.TORSO, spin);
        near(torso.pitch(), 0.0F, "根偏航不写进胸腔俯仰");
        near(torso.yaw(), 0.0F, "根偏航不写进胸腔偏航");
        near(torso.roll(), 0.0F, "根偏航不写进胸腔滚转");
    }

    private static void sources() throws Exception {
        String body = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/action/spacecut/SpaceCutBodyPose.java"));
        int yielded = body.indexOf("TideSeverAnimClient.yields(frame)");
        int placed = body.indexOf("place(model.body", yielded);
        int hidden = body.indexOf("hide(model.rightArm)", yielded);
        check(yielded >= 0 && placed > yielded, "薄水切让位发生在写主骨之前");
        check(hidden > yielded, "薄水切接管后仍不藏原版手臂");
        String curve = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/playeranim/SwordCurvePose.java"));
        check(!curve.contains("\"torso\", \"body\""), "胸腔局部旋转不再同时交给全局 body");
        check(curve.contains("if (\"body\".equals(modelName))"), "全局通道保持原值");
        String hands = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/action/cooperative/CooperativeFirstPerson.java"));
        check(hands.contains("applyVanillaHands"), "第一人称手部保留原版摆放");
        String applier = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/action/cooperative/CooperativePoseApplier.java"));
        check(applier.contains("!(living instanceof Player player)"), "非玩家分身仍用同一映射摆放");
        check(applier.contains("CooperativePoseMap.placement"), "分身和手部不再各写一套欧拉角");
        String tide = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/playeranim/TideSeverAnimClient.java"));
        check(tide.contains("ownsLegacy"), "薄水切只在自己的动作播放时让位");
        check(!tide.contains("PlayerAnimClient.driving"), "薄水切不因别的动作层让位");
    }

    private static CooperativePose pose(float armPitch, float armYaw, float armRoll, float rootYaw) {
        return new CooperativePose(
                0.0F, 0.0F, 0.0F,
                0.0F, 0.0F, 0.0F,
                armPitch, armYaw, armRoll,
                armPitch, armYaw, -armRoll,
                0.0F, 0.0F, 0.0F,
                0.0F, 0.0F, 0.0F,
                rootYaw, 0.0F);
    }

    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) <= 0.0001F, message + "：实际 " + actual);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
        assertions++;
    }
}
