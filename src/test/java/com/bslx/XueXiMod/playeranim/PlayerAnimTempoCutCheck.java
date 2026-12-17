package com.bslx.XueXiMod.playeranim;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 长动画被更快攻速裁切时接触帧提前，慢攻速不拉长，旧收势不阻塞。
 * 不启动游戏。
 */
public final class PlayerAnimTempoCutCheck {
    private static int assertions;

    private PlayerAnimTempoCutCheck() {
    }

    public static void main(String[] programArguments) throws Exception {
        fastLongAnimation();
        slowAttackKeepsAuthoredTiming();
        recoveryDoesNotBlock();
        visualMultiplierStaysSeparate();
        crossfadeBand();
        firstPersonFiles();
        perspectiveChoice();
        serverEntryStaysOffOldPackets();
        System.out.println("PlayerAnimTempoCutCheck assertions " + assertions);
        System.out.println("攻速裁切与收势交接通过");
    }

    private static void fastLongAnimation() {
        PlayerAnimCutover cutover = new PlayerAnimCutover();
        PlayerAnimCutover.Play longSlash = cutover.play(
                PlayerAnimLayer.ACTION, 0, "long_int_slash", 24, 48, 6, 1, false);
        near(longSlash.playbackRate(), 4.0F, "长整数动画被更快攻速加快");
        near(longSlash.contactTick(), 6.0F, "接触帧提前到可用窗口尽头");
        check(longSlash.contactTick() < 24.0F, "接触帧早于原动画时刻");
        check(longSlash.contactTick() <= 6.0F, "接触帧仍在可用 tick 内");
        near(longSlash.endTick(), 12.0F, "整段长动画按同一倍率缩短");
        near(longSlash.fadeSeconds(), 0.05F, "1 tick 的请求保持 0.05 秒");
    }

    private static void slowAttackKeepsAuthoredTiming() {
        PlayerAnimCutover cutover = new PlayerAnimCutover();
        PlayerAnimCutover.Play slowSlash = cutover.play(
                PlayerAnimLayer.ACTION, 100, "slow_slash", 12, 36, 40, 2, false);
        near(slowSlash.playbackRate(), 1.0F, "慢攻速保持原速");
        near(slowSlash.contactTick() - slowSlash.startedTick(), 12.0F, "慢攻速不把接触帧拖到窗口尽头");
        near(slowSlash.endTick() - slowSlash.startedTick(), 36.0F, "慢攻速不把收势拉长");
        check(slowSlash.playbackRate() >= 1.0F, "播放速率不会低于原速");
    }

    private static void recoveryDoesNotBlock() {
        PlayerAnimCutover cutover = new PlayerAnimCutover();
        PlayerAnimCutover.Play firstSlash = cutover.play(
                PlayerAnimLayer.ACTION, 0, "long_int_slash", 16, 48, 48, 2, false);
        check(firstSlash.contactTick() < 30.0F && 30.0F < firstSlash.endTick(), "30 tick 仍在旧动作收势");
        PlayerAnimCutover.Play followSlash = cutover.play(
                PlayerAnimLayer.ACTION, 30, "follow_slash", 10, 30, 8, 1, true);
        check(followSlash.replacedUnfinished(), "收势没播完也被替换");
        check(followSlash.startedTick() == 30, "新的主动作立刻开始");
        check(followSlash.startedTick() < firstSlash.endTick(), "不等旧收势结束");
        near(followSlash.playbackRate(), 1.25F, "更短窗口只加快新动作");
        near(followSlash.contactTick(), 38.0F, "新接触帧从当前 tick 起算");
        check(cutover.current(PlayerAnimLayer.ACTION).startedTick() == 30, "当前主动作已经是新的");
        cutover.play(PlayerAnimLayer.IMPULSE, 31, "flinch", 2, 6, 6, 0, false);
        check(cutover.current(PlayerAnimLayer.ACTION).startedTick() == 30, "瞬时层不打断主动作");
        check(cutover.current(PlayerAnimLayer.IMPULSE).startedTick() == 31, "瞬时层自己播放");
    }

    private static void visualMultiplierStaysSeparate() {
        PlayerAnimVisualRate.reset();
        try {
            near(PlayerAnimVisualRate.combine(4.0F), 4.0F, "默认视觉乘子是 1");
            PlayerAnimVisualRate.setMultiplier(0.0F);
            near(PlayerAnimVisualRate.multiplier(), 1.0F, "拒绝把视觉速率降到 0");
            PlayerAnimVisualRate.setMultiplier(0.5F);
            near(PlayerAnimTempo.playbackRate(12, 40), 1.0F, "视觉乘子不参与攻速公式");
            near(PlayerAnimVisualRate.combine(4.0F), 2.0F, "视觉乘子单独相乘");
        } finally {
            PlayerAnimVisualRate.reset();
        }
    }

    private static void crossfadeBand() {
        near(PlayerAnimTempo.crossfadeSeconds(0), 0.08F, "缺省交叉淡化是 0.08 秒");
        near(PlayerAnimTempo.crossfadeSeconds(2), 0.10F, "2 tick 是 0.10 秒上限");
        near(PlayerAnimTempo.crossfadeSeconds(8), 0.10F, "更长的请求也被压到 0.10 秒");
        near(PlayerAnimTempo.layerFadeSeconds(PlayerAnimLayer.ACTION, 0), 0.0F, "主动作请求 0 tick 时不淡化");
        near(PlayerAnimTempo.layerFadeSeconds(PlayerAnimLayer.STANCE, 0), 0.20F, "架势层默认 0.20 秒");
        near(PlayerAnimTempo.layerFadeSeconds(PlayerAnimLayer.IMPULSE, 0), 0.03F, "瞬时层默认 0.03 秒");
    }

    private static void firstPersonFiles() throws Exception {
        Path baseFile = Path.of("src/main/resources/assets/xueximod/player_animation/probe/foundation_probe.json");
        Path fpFile = Path.of("src/main/resources/assets/xueximod/player_animation/probe/foundation_probe_fp.json");
        String baseText = Files.readString(baseFile);
        String fpText = Files.readString(fpFile);
        check(PlayerAnimFirstPerson.isFpFileName(fpFile.getFileName().toString()), "专属轨道使用 _fp.json");
        check(!PlayerAnimFirstPerson.isFpFileName(baseFile.getFileName().toString()), "第三人称文件不是第一人称覆盖");
        check(baseText.contains("\"name\": \"foundation_probe\"") && baseText.contains("\"bend\""), "基础轨道带折弯");
        check(fpText.contains("\"name\": \"foundation_probe_fp\""), "第一人称轨道名字带 _fp");
        check("foundation_probe_fp".equals(PlayerAnimFirstPerson.trackPath("foundation_probe", true, true)),
                "有专属轨道时优先它");
        check("foundation_probe".equals(PlayerAnimFirstPerson.trackPath("foundation_probe", true, false)),
                "没有专属轨道时回退第三人称");
        check(PlayerAnimFirstPerson.useFallbackOffset(true, false), "回退路径使用统一偏移");
        check(!PlayerAnimFirstPerson.useFallbackOffset(true, true), "专属轨道不再叠默认偏移");
        float offsetBlocks = PlayerAnimFirstPerson.offsetBlocks();
        check(offsetBlocks >= 0.10F && offsetBlocks <= 0.18F, "前下偏移落在 0.10 到 0.18 格");
    }

    private static void perspectiveChoice() throws Exception {
        check(PlayerAnimFirstPerson.sampleDedicatedTrack(true, true, true), "镜头实体的第一人称通道采专属轨");
        check(!PlayerAnimFirstPerson.sampleDedicatedTrack(false, true, true), "第三人称和自由镜头不采专属轨");
        check(!PlayerAnimFirstPerson.sampleDedicatedTrack(true, false, true), "其他玩家不采专属轨");
        check(PlayerAnimFirstPerson.sampleFallbackOffset(true, true, false), "没有专属轨时只给镜头实体偏移");
        check(!PlayerAnimFirstPerson.sampleFallbackOffset(false, true, false), "第三人称不加第一人称偏移");
        String rig = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/client/playeranim/PlayerAnimRig.java"));
        String perspective = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/client/playeranim/PlayerAnimPerspective.java"));
        check(!rig.contains("getCameraType"), "收包时不再按镜头写死轨道");
        check(rig.contains("找不到玩家动作"), "缺动画至少记录一次");
        check(perspective.contains("this.third.tick()") && perspective.contains("this.first.tick()"),
                "两条轨道共用同一次推进");
        check(perspective.contains("FirstPersonMode.isFirstPersonPass()")
                        && perspective.contains("getCameraEntity()"),
                "采样时才按渲染通道和镜头实体选轨");
    }

    private static void serverEntryStaysOffOldPackets() throws Exception {
        String network = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/network/ModNetwork.java"));
        String skillUse = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/network/SkillUsePacket.java"));
        check(network.contains("PROTOCOL_VERSION = \"25\""), "协议版本已递增");
        check(network.contains("PlayerAnimSyncS2CPacket.register(CHANNEL, 43)"), "新指令走现有通道");
        check(!skillUse.contains("PlayerAnimServer") && !skillUse.contains("PlayerAnimSyncS2CPacket"),
                "旧释放包没有双播新动作");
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
