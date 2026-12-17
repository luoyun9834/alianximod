package com.bslx.XueXiMod.client.peach;

import java.nio.file.Files;
import java.nio.file.Path;

/** 核对炫炫桃花第一人称动作的权威来源和选择边界。不启动游戏。 */
public final class PeachFirstPersonActionCheck {
    private PeachFirstPersonActionCheck() {
    }

    public static void main(String[] args) throws Exception {
        String guard = read("src/main/java/com/bslx/XueXiMod/status/wood/peach/PeachAttackGuard.java");
        String runtime = read("src/main/java/com/bslx/XueXiMod/status/wood/peach/PeachBranchRuntime.java");
        String packet = read("src/main/java/com/bslx/XueXiMod/network/PeachFirstPersonSwingPacket.java");
        String network = read("src/main/java/com/bslx/XueXiMod/network/ModNetwork.java");
        String action = read("src/main/java/com/bslx/XueXiMod/client/peach/PeachFirstPersonAction.java");
        String stroke = read("src/main/java/com/bslx/XueXiMod/client/peach/PeachZhuozhuoStroke.java");
        String renderer = read("src/main/java/com/bslx/XueXiMod/client/peach/PeachZhuozhuoRenderer.java");
        String reload = read("src/main/java/com/bslx/XueXiMod/client/peach/PeachZhuozhuoReload.java");
        String track = read("src/main/java/com/bslx/XueXiMod/client/peach/PeachZhuozhuoFpTrack.java");

        require(guard.contains("livePeachCount") && guard.contains("canRelease"),
                "动作没有按提交前后的真实桃枝选招");
        require(guard.indexOf("commitHits(hits);") < guard.indexOf("PeachFirstPersonSwingPacket.send"),
                "视觉信号先于权威提交");
        require(count(guard, "PeachFirstPersonSwingPacket.send") == 1, "同一挥击发出多个动作信号");
        require(!runtime.contains("PeachFirstPersonSwingPacket"), "枝状态同步另发了动作信号");
        require(packet.contains("sendToPlayer") && packet.contains("branches"),
                "信号没有限定给施术者本人");
        require(network.contains("PeachFirstPersonSwingPacket.register(CHANNEL, 42)"),
                "动作信号没有登记到现有通道");
        require(network.contains("PROTOCOL_VERSION = \"25\""), "新信号没有提升通道版本");
        require(action.contains("currentMainSwing") && action.contains("clipAction")
                        && action.contains("seam(47") && action.contains("seam(45"),
                "客户端没有限制当前挥剑、去重或同姿接段");
        require(action.contains("Form.RISING") && action.contains("Form.SWEEP")
                        && action.contains("Form.POINT") && action.contains("Form.BLOOM"),
                "四式选择不齐");
        require(stroke.contains("PeachZhuozhuoFpTrack.sample") && stroke.contains("trackArt")
                        && stroke.contains("action.form() != PeachFirstPersonAction.Form.STROKE"),
                "第一人称入口没有接上运行轨，或非抚剑误走旧抚剑");
        require(stroke.contains("return modern != null && !PlayerAnimClient.driving(player)"),
                "新轨道活跃时旧副手仍认领");
        int thirdSword = stroke.indexOf("public static boolean drawThirdSword");
        int thirdYield = stroke.indexOf("PlayerAnimClient.driving(player)", thirdSword);
        int thirdReturn = stroke.indexOf("return false;", thirdYield);
        require(thirdSword >= 0 && thirdYield > thirdSword && thirdReturn > thirdYield
                        && thirdReturn < stroke.indexOf("boolean leftHand", thirdSword),
                "新轨道活跃时第三人称仍强制旧抚剑");
        String held = read("src/main/java/com/bslx/XueXiMod/mixin/client/skin/ItemInHandSkinMixin.java");
        int heldCall = held.indexOf("if (PeachZhuozhuoStroke.drawThirdSword(");
        int heldReturn = held.indexOf("return;", heldCall);
        require(heldCall >= 0 && heldReturn > heldCall
                        && heldReturn < held.indexOf("GuidedReleasePose", heldCall),
                "旧抚剑没有真正画出时仍取消原版持剑");
        require(track.contains("actions/peach_zhuozhuo_fp_v1.json"), "运行轨路径不对");
        require(reload.contains("PeachZhuozhuoFpTrack.invalidate()"), "重载没有清运行轨缓存");
        require(renderer.contains("PeachFirstPersonAction.reset()"), "登出没有清动作选择");
        System.out.println("PeachFirstPersonActionCheck passed");
    }

    private static String read(String path) throws Exception {
        return Files.readString(Path.of(path));
    }

    private static int count(String text, String token) {
        int count = 0;
        int from = 0;
        while (from < text.length()) {
            int found = text.indexOf(token, from);
            if (found < 0) {
                return count;
            }
            count++;
            from = found + token.length();
        }
        return count;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
