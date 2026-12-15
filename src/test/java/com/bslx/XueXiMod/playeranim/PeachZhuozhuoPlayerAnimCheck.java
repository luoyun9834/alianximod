package com.bslx.XueXiMod.playeranim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import com.bslx.XueXiMod.network.PeachFirstPersonSwingPacket;

/** 核对灼灼桃花六段、选段、攻速和去重。不启动游戏。 */
public final class PeachZhuozhuoPlayerAnimCheck {
    private static int assertions;

    private PeachZhuozhuoPlayerAnimCheck() {
    }

    public static void main(String[] programArguments) throws Exception {
        clips();
        selection();
        woodenSwordRate();
        slowAttack();
        sameAction();
        unenchantedDoesNotPlay();
        System.out.println("PeachZhuozhuoPlayerAnimCheck assertions " + assertions);
        System.out.println("灼灼桃花玩家动作通过");
    }

    private static void clips() throws Exception {
        expect("present", 0, 69, false);
        expect("idle", 0, 28, true);
        expect("rise", 8, 16, false);
        expect("cross", 5, 11, false);
        expect("point", 5, 11, false);
        expect("bloom", 8, 19, false);
    }

    private static void selection() {
        check(PeachZhuozhuoPlayerAnim.attack(0, false).name().equals("rise"), "0 枝是上挑");
        check(PeachZhuozhuoPlayerAnim.attack(1, false).name().equals("cross"), "1 枝是横斩");
        check(PeachZhuozhuoPlayerAnim.attack(2, false).name().equals("point"), "2 枝是点刺");
        check(PeachZhuozhuoPlayerAnim.attack(0, true).name().equals("bloom"), "催花压过枝数");
        check(PeachZhuozhuoPlayerAnim.attack(PeachFirstPersonSwingPacket.MISS, 0) == null, "空挥不播四式");
        check(PeachZhuozhuoPlayerAnim.attack(3, false) == null, "没有实证不猜催花");
    }

    private static void woodenSwordRate() {
        int available = PeachZhuozhuoPlayerAnim.availableTicks(20.0F / 1.6F);
        check(available == 12, "木剑约 12.5 tick 取整为 12");
        near(PlayerAnimTempo.playbackRate(8, available), 1.0F, "接触不晚于窗口时保持原速");
        PlayerAnimCutover cutover = new PlayerAnimCutover();
        PlayerAnimCutover.Play rise = cutover.play(PlayerAnimLayer.ACTION, 0,
                "xueximod:peach/zhuozhuo_rise", 8, 16, available, 0, true, UUID.randomUUID());
        near(rise.playbackRate(), 1.0F, "木剑窗口不加快上挑");
        near(rise.fadeSeconds(), 0.0F, "攻击淡化 tick 为 0 时不另加淡化");
    }

    private static void slowAttack() {
        near(PlayerAnimTempo.playbackRate(8, 40), 1.0F, "慢攻速保持 1.0");
        near(PlayerAnimTempo.playbackRate(0, 12), 1.0F, "亮相没有接触帧也保持 1.0");
    }

    private static void sameAction() {
        UUID action = UUID.randomUUID();
        PlayerAnimCutover cutover = new PlayerAnimCutover();
        PlayerAnimCutover.Play first = cutover.play(PlayerAnimLayer.ACTION, 4,
                "xueximod:peach/zhuozhuo_rise", 8, 16, 12, 0, true, action);
        PlayerAnimCutover.Play repeat = cutover.play(PlayerAnimLayer.ACTION, 5,
                "xueximod:peach/zhuozhuo_rise", 8, 16, 12, 0, true, action);
        check(repeat == null, "同一 actionId 不重播");
        check(cutover.current(PlayerAnimLayer.ACTION) == first, "重复提交仍留第一次");
        UUID next = UUID.randomUUID();
        PlayerAnimCutover.Play replacement = cutover.play(PlayerAnimLayer.ACTION, 6,
                "xueximod:peach/zhuozhuo_cross", 5, 11, 12, 0, true, next);
        check(replacement != null && replacement.replacedUnfinished(), "新一击立刻替换未播完的主动作");
    }

    private static void unenchantedDoesNotPlay() throws Exception {
        String state = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/status/wood/peach/PeachZhuozhuoState.java"));
        String guard = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/status/wood/peach/PeachAttackGuard.java"));
        String selector = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/playeranim/PeachZhuozhuoPlayerAnim.java"));
        int opened = state.indexOf("return ToggleResult.OPENED;");
        int play = state.lastIndexOf("playPresent", opened);
        int close = state.indexOf("public static void close");
        int stop = state.indexOf("PeachZhuozhuoPlayerAnim.stop", close);
        check(play > state.indexOf("PeachZhuozhuoVisuals.activate") && play < opened, "成功开启才播亮相");
        check(stop > close && stop < state.indexOf("public static void tick"), "关闭时停掉两层");
        int presentMethod = selector.indexOf("void playPresent");
        int presentBody = selector.indexOf("play(player, present()", presentMethod);
        int idleBody = selector.indexOf("play(player, idle()", presentMethod);
        int attackMethod = selector.indexOf("void playAttack", presentMethod);
        check(presentBody > presentMethod && idleBody > presentBody && idleBody < attackMethod,
                "开启时亮相和持势都挂上，持势留在亮相之后");
        check(selector.contains(
                "clip.name.equals(PRESENT) || clip.attack ? PlayerAnimLayer.ACTION : PlayerAnimLayer.STANCE"),
                "亮相和四式走主动作层，持势留在架势层");
        int released = state.indexOf("public static void tick");
        int releasedStop = state.indexOf("PeachZhuozhuoPlayerAnim.stop(player)", released);
        int releasedClose = state.indexOf("close(player)", released);
        check(releasedStop >= 0 && releasedStop < releasedClose, "不持绑定木剑时先停");
        check(guard.contains("form != com.bslx.XueXiMod.network.PeachFirstPersonSwingPacket.MISS")
                && guard.contains("playAttack"), "空挥不进入四式播放");
        int playAttack = guard.indexOf("playAttack");
        int swingSignal = guard.indexOf("PeachFirstPersonSwingPacket.send", playAttack);
        check(playAttack >= 0 && guard.lastIndexOf("return;", swingSignal) > playAttack,
                "命中四式不再同时发旧第一人称事件");
        check(!guard.contains("PeachBranchRuntime.releasePrepared") || guard.contains("commitHits(hits);"),
                "播放选择留在原提交点");
    }

    private static void expect(String name, int contact, int length, boolean loop) throws Exception {
        Path base = Path.of("src/main/resources/assets/xueximod/player_animation/peach/zhuozhuo_" + name + ".json");
        Path first = Path.of("src/main/resources/assets/xueximod/player_animation/peach/zhuozhuo_" + name + "_fp.json");
        String baseText = Files.readString(base);
        String firstText = Files.readString(first);
        check(baseText.contains("\"name\": \"peach/zhuozhuo_" + name + "\""), name + " 第三人称注册名");
        check(firstText.contains("\"name\": \"peach/zhuozhuo_" + name + "_fp\""), name + " 第一人称注册名");
        check(baseText.contains("\"stopTick\": " + length), name + " 长度");
        check(baseText.contains("\"isLoop\": " + loop), name + " 循环");
        if (contact > 0) {
            check(baseText.contains("\"tick\": " + contact), name + " 接触帧还在");
        }
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < 0.0001F, message + " actual=" + actual);
    }
}
