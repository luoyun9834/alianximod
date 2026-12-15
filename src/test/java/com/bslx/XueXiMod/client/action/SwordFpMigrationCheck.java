package com.bslx.XueXiMod.client.action;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.bslx.XueXiMod.client.action.oblique.ObliqueSlashFpTrack;
import com.bslx.XueXiMod.client.action.tidebreak.TidebreakFirstPerson;
import com.bslx.XueXiMod.client.action.tidebreak.TidebreakFpMath;
import com.bslx.XueXiMod.client.action.tidebreak.TidebreakFpTrack;
import com.bslx.XueXiMod.playeranim.SwordCastAnim;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** 离线核对断潮修正层级、斩击原轨读取和主动作入口。不启动游戏。 */
public final class SwordFpMigrationCheck {
    private static int assertions;

    private SwordFpMigrationCheck() {
    }

    public static void main(String[] programArguments) throws Exception {
        tidebreak();
        oblique();
        wiring();
        System.out.println("SwordFpMigrationCheck assertions " + assertions);
        System.out.println("断潮与斩击第一人称通过");
    }

    private static void tidebreak() throws Exception {
        String text = Files.readString(Path.of(
                "src/main/resources/assets/xueximod/actions/water_yielding_ribbon_fp_v13.json"));
        TidebreakFpTrack.Track track = TidebreakFpTrack.parse(text);
        check(track != null && track.bones().size() == 6 && track.parts().size() == 4, "断潮原轨读取 6 骨 4 片");
        check(TidebreakFirstPerson.solve(track, 0.0F) != null, "修正层级后不再因父骨顺序失败");
        Matrix4f root = TidebreakFpMath.compose(track.bones(), 0.0F).get("FP_item_lens_at_eye");
        Vector4f eye = new Vector4f(TidebreakFpTrack.EYE_X, TidebreakFpTrack.EYE_Y, TidebreakFpTrack.EYE_Z, 1.0F);
        root.transform(eye);
        near(eye.x, TidebreakFpTrack.EYE_X, "镜头根保留眼点 X");
        near(eye.y, TidebreakFpTrack.EYE_Y, "镜头根保留眼点 Y");
        near(eye.z, TidebreakFpTrack.EYE_Z, "镜头根保留眼点 Z");

        Matrix4f grip = TidebreakFpMath.compose(track.bones(), 0.0F).get("ITEM_arm_end");
        Vector3f hilt = TidebreakFpMath.point(grip, 0.42426F, 0.42426F, 0.0F);
        Vector3f tip = TidebreakFpMath.point(grip, 8.58426F, 8.58426F, 0.0F);
        Vector3f viewHilt = view(hilt, true);
        Vector3f viewTip = view(tip, true);
        near(viewHilt.x, 0.038145F, "右主手握点 X");
        near(viewHilt.y, -0.332978F, "右主手握点 Y");
        near(viewHilt.z, -0.661328F, "右主手握点 Z");
        near(viewTip.x, -0.329962F, "右主手剑尖 X");
        near(viewTip.y, 0.264286F, "右主手剑尖 Y");
        near(viewTip.z, -0.828577F, "右主手剑尖 Z");
        Vector3f leftHilt = view(hilt, false);
        near(leftHilt.x, -viewHilt.x, "左主手只镜像 X");
        near(leftHilt.y, viewHilt.y, "左主手保留 Y");
        near(leftHilt.z, viewHilt.z, "左主手保留 Z");
    }

    private static Vector3f view(Vector3f point, boolean mainOnRight) {
        Vector4f transformed = new Vector4f(point, 1.0F);
        TidebreakFpMath.camera(mainOnRight).transform(transformed);
        return new Vector3f(transformed.x, transformed.y, transformed.z);
    }

    private static void oblique() throws Exception {
        String text = Files.readString(Path.of(
                "src/main/resources/assets/xueximod/actions/oblique_slash_fp_v5b.json"), StandardCharsets.UTF_8);
        ObliqueSlashFpTrack.Track track = ObliqueSlashFpTrack.parse(text);
        check(track != null, "斩击原轨可读取");
        check(track.bones().size() == 36 && track.parts().size() == 63 && track.hitCards().size() == 4,
                "斩击保留 36 骨、63 片和 4 张命中卡");
        check(text.contains("\"animation\":\"B550_slash_empty\""), "斩击动画名保持原空挥轨");
    }

    private static void wiring() throws Exception {
        String tideCue = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/shu/technique/effects/TidebreakFpCue.java"));
        String slashCue = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/shu/technique/release/cooperative/ObliqueSlashFpCue.java"));
        String rig = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/playeranim/PlayerAnimRig.java"));
        String clock = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/playeranim/SwordFpHandAnimation.java"));
        check(tideCue.contains("SwordCastAnim.playTidebreak(player)"), "断潮发布后启动同一主动作");
        check(slashCue.contains("SwordCastAnim.playOblique(player)"), "斩击发布后启动同一主动作");
        check(rig.contains("SwordCastAnim.timed(baseId)"), "主动作层接管启停和抢占");
        check(clock.contains("FirstPersonMode.VANILLA"), "专用手部使用 VANILLA 通道");
        check(clock.contains("return value0"), "专用手部不加默认前下偏移");
        check(SwordCastAnim.TIDEBREAK_HAND_SECONDS == 1.5F && SwordCastAnim.OBLIQUE_SECONDS == 0.55F,
                "手部窗口保持 1.50 秒和 0.55 秒");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
        assertions++;
    }

    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) <= 0.00002F, message + "：实际 " + actual);
    }
}
