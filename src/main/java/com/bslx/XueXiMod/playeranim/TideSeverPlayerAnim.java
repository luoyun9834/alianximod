package com.bslx.XueXiMod.playeranim;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.effects.TideSeverEffect;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** 薄水切的人体动作。命中仍走原来的宿主组，这里只在同一次提交时播放已有曲线。 */
public final class TideSeverPlayerAnim {
    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "sword/tide_sever");
    public static final ResourceLocation FIRST_PERSON =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "sword/tide_sever_fp");
    /** 0.24 秒的原事件落在第 5 帧。可用窗口传 0，播放速率保持 1。 */
    public static final int CONTACT_TICK = 5;
    public static final int LENGTH_TICKS = 24;
    private static boolean firstPersonPresent;

    private TideSeverPlayerAnim() {
    }

    public static void markFirstPerson(boolean present) {
        firstPersonPresent = present;
    }

    public static boolean firstPersonPresent() {
        return firstPersonPresent;
    }

    public static boolean owns(ResourceLocation actionId) {
        return TideSeverEffect.REVERSE_UPCUT_ID.equals(actionId);
    }

    public static void play(ServerPlayer player) {
        PlayerAnimServer.play(
                player,
                ID,
                PlayerAnimLayer.ACTION,
                CONTACT_TICK,
                0,
                LENGTH_TICKS,
                0,
                false,
                null);
    }
}
