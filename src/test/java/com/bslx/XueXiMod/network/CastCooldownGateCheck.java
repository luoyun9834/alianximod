package com.bslx.XueXiMod.network;

import java.nio.file.Files;
import java.nio.file.Path;

/** 冷却同步门禁。不构造玩家，也不读取快照。 */
public final class CastCooldownGateCheck {
    private static final int FALLBACK_INTERVAL = 20;
    private static int failures;

    private CastCooldownGateCheck() {
    }

    public static void main(String[] arguments) {
        CastCooldownGate.Probe baseline = probe(4L, 2, "staff:one", "aa:bb:cc", false, "ready");
        check(!CastCooldownGate.due(baseline, baseline, 30, 20, FALLBACK_INTERVAL), "未变化的短间隔内不应快照");
        check(CastCooldownGate.due(baseline, probe(5L, 2, "staff:one", "aa:bb:cc", false, "ready"),
                21, 20, FALLBACK_INTERVAL), "revision 变化应立即快照");
        check(CastCooldownGate.due(baseline, probe(4L, 3, "staff:one", "aa:bb:cc", false, "ready"),
                21, 20, FALLBACK_INTERVAL), "选中槽变化应立即快照");
        check(CastCooldownGate.due(baseline, probe(4L, 2, "sword:none", "aa:bb:cc", false, "ready"),
                21, 20, FALLBACK_INTERVAL), "主手身份变化应立即快照");
        check(CastCooldownGate.due(baseline, probe(4L, 2, "staff:one", "dd:bb:cc", false, "ready"),
                21, 20, FALLBACK_INTERVAL), "装配标记变化应立即快照");
        check(CastCooldownGate.due(baseline, probe(4L, 2, "staff:one", "aa:bb:cc", true, "ready"),
                21, 20, FALLBACK_INTERVAL), "混合链开关应立即快照");
        check(CastCooldownGate.due(baseline, probe(4L, 2, "staff:one", "aa:bb:cc", false, "ready-2"),
                21, 20, FALLBACK_INTERVAL), "短间隔或非主手伞变化应立即快照");
        check(CastCooldownGate.due(baseline, baseline, 40, 20, FALLBACK_INTERVAL), "满 20 tick 应走完整兜底");
        check(CastCooldownGate.due(null, baseline, 1, 0, FALLBACK_INTERVAL), "没有上次状态应快照");
        wiring();
        if (failures != 0) {
            throw new IllegalStateException("cooldown gate checks failed: " + failures);
        }
        System.out.println("PASS cast cooldown gate");
    }

    private static void wiring() {
        try {
            String sync = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/network/CastCooldownSync.java"));
            check(sync.contains("WATCH_INTERVAL = 20"), "低频兜底不再是 20 tick");
            check(sync.contains("CastCooldown.revision(player)"), "每 tick 没有读取 revision");
            check(sync.contains("StaffItem.peekPayIdentity(mainHand)"), "主手身份没有走只读标识");
            check(sync.contains("CastCooldownGate.due("), "变化门禁没有接入 watch");
            check(sync.contains("PeachZhuozhuoState.readsMixedChain(player)"), "混合链开关没有接入门禁");
            check(sync.contains("carrierPulse(player)"), "短间隔脉冲没有接入门禁");
            check(sync.contains("CastCooldown.readyTick(player, swordProbe, logicalSlot)"), "剑技短间隔没有读取现成截止点");
            check(sync.contains("CastCooldown.readyTick(player, stack, 0)"), "非主手伞短间隔没有读取现成截止点");
            check(!sync.contains("ChainSteps") && !sync.contains("visibleCarriers"), "每 tick 门禁扫了施法链");
            int watch = sync.indexOf("void watch");
            int probe = sync.indexOf("static CastCooldownGate.Probe probe");
            check(watch >= 0 && probe > watch, "watch 应先取门禁再快照");
            String watchBody = sync.substring(watch, probe);
            int due = watchBody.indexOf("CastCooldownGate.due");
            int snapshot = watchBody.indexOf("CastCooldown.snapshot");
            check(due >= 0 && snapshot > due, "未变化时不应先做完整快照");
        } catch (java.io.IOException failure) {
            check(false, "无法读取同步触发实现");
        }
    }

    private static CastCooldownGate.Probe probe(long revision, int selectedSlot, String handIdentity,
                                                String assemblyMark, boolean mixedActive, String carrierPulse) {
        return new CastCooldownGate.Probe(revision, selectedSlot, handIdentity, assemblyMark, mixedActive, carrierPulse);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            failures++;
            System.out.println("FAIL " + message);
        }
    }
}

