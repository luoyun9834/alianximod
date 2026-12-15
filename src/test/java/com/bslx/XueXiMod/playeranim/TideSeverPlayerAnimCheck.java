package com.bslx.XueXiMod.playeranim;

import java.nio.file.Files;
import java.nio.file.Path;

import com.bslx.XueXiMod.shu.technique.effects.TideSeverEffect;

import net.minecraft.resources.ResourceLocation;

/** 核对薄水切已迁动作的资源、事件帧、播放入口和旧路径让位。不启动游戏。 */
public final class TideSeverPlayerAnimCheck {
    private static int assertions;

    private TideSeverPlayerAnimCheck() {
    }

    public static void main(String[] programArguments) throws Exception {
        resource();
        playback();
        releaseAndYield();
        System.out.println("TideSeverPlayerAnimCheck assertions " + assertions);
        System.out.println("薄水切玩家动作通过");
    }

    private static void resource() throws Exception {
        String text = Files.readString(Path.of(
                "src/main/resources/assets/xueximod/player_animation/sword/tide_sever.json"));
        check(text.contains("\"name\":\"sword/tide_sever\""), "运行资源使用薄水切动作 ID");
        check(text.contains("\"endTick\":23") && text.contains("\"stopTick\":24"), "1.12 秒覆盖到第 23 帧");
        int moves = text.indexOf("\"moves\":[");
        int tickFive = text.indexOf("\"tick\":5", moves);
        int tickSix = text.indexOf("\"tick\":6", tickFive);
        String sample = text.substring(tickFive, tickSix);
        check(sample.contains("\"pitch\":-2.15454"), "第 5 帧保留上臂原角度");
        check(sample.contains("\"bend\":-126.75183"), "第 5 帧保留前臂弯曲");
        check(sample.contains("\"rightItem\":{\"pitch\":71.73572"), "第 5 帧保留剑挂点");
        check(sample.contains("\"torso\":{\"pitch\":0.0,\"yaw\":-0.0,\"roll\":0.0,\"x\":0.0,\"y\":2.21086,\"z\":-1.42563"),
                "第 5 帧保留身体位移");
    }

    private static void playback() {
        check(TideSeverPlayerAnim.owns(TideSeverEffect.REVERSE_UPCUT_ID), "只认薄水切原动作");
        check(!TideSeverPlayerAnim.owns(ResourceLocation.fromNamespaceAndPath("xueximod", "space_cut")),
                "其他动作不进入薄水切播放");
        PlayerAnimCutover cutover = new PlayerAnimCutover();
        PlayerAnimCutover.Play played = cutover.play(PlayerAnimLayer.ACTION, 0,
                TideSeverPlayerAnim.ID.toString(),
                TideSeverPlayerAnim.CONTACT_TICK,
                TideSeverPlayerAnim.LENGTH_TICKS,
                0,
                0,
                false,
                null);
        near(played.playbackRate(), 1.0F, "可用窗口为 0 时保持原速");
        near(played.contactTick(), 5.0F, "原事件仍在第 5 帧");
        near(played.endTick(), 24.0F, "完整动作播到第 24 tick");
        check(!played.upperBodyOnly(), "薄水切保留腿部曲线");
    }

    private static void releaseAndYield() throws Exception {
        String commit = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/shu/technique/release/entity/HostGroupCommit.java"));
        int owned = commit.indexOf("TideSeverPlayerAnim.owns(candidate)");
        int played = commit.indexOf("TideSeverPlayerAnim.play(player)", owned);
        int visual = commit.indexOf("ActionRuntime.notifyAttackGroup", played);
        check(owned >= 0 && played > owned && visual > played, "宿主提交同时播放人体并保留原视觉");

        String body = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/action/spacecut/SpaceCutBodyPose.java"));
        int yielded = body.indexOf("TideSeverAnimClient.yields(frame)");
        int hidden = body.indexOf("hide(model.rightArm)", yielded);
        check(yielded >= 0 && hidden > yielded, "新轨道接管后不再藏原版手臂");
        String arms = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/action/spacecut/SpaceCutArmDraw.java"));
        String mount = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/action/spacecut/SpaceCutItemMount.java"));
        String hands = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/mixin/client/ItemInHandRendererActionMixin.java"));
        check(arms.contains("TideSeverAnimClient.yields(frame)"), "旧分段手臂让位");
        check(mount.contains("TideSeverAnimClient.yields(frame)"), "第三人称旧挂剑让位");
        check(hands.contains("TideSeverAnimClient.yields(player)"), "第一人称有专用轨时才让位");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
        assertions++;
    }

    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) <= 0.001F, message + "：实际 " + actual);
    }
}
