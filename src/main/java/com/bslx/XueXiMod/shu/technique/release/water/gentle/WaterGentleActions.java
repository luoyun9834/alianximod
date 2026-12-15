package com.bslx.XueXiMod.shu.technique.release.water.gentle;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.playeranim.PlayerAnimLayer;
import com.bslx.XueXiMod.playeranim.PlayerAnimServer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 若水的三个临时动作触发点。正式动画未制作，文件只提供可区分的占位姿态。
 * 开窗可与引水守势共用；弹反成功和到期散水互斥，动画不延长窗口。
 */
public final class WaterGentleActions {
    /** 待替换：正式引水守势。当前是抬臂开窗占位。 */
    public static final ResourceLocation OPEN =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "water/gentle_open_placeholder");
    /** 待替换：迎击水弧。当前是前挥占位，可打断开窗。 */
    public static final ResourceLocation PARRY =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "water/gentle_parry_placeholder");
    /** 待替换：放松散水。当前是垂臂占位，与迎击互斥。 */
    public static final ResourceLocation DISPERSE =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "water/gentle_disperse_placeholder");

    private WaterGentleActions() {
    }

    public static void playOpen(ServerPlayer player) {
        play(player, OPEN, 12);
    }

    public static void playParry(ServerPlayer player) {
        play(player, PARRY, 10);
    }

    public static void playDisperse(ServerPlayer player) {
        play(player, DISPERSE, 16);
    }

    private static void play(ServerPlayer player, ResourceLocation animation, int lengthTicks) {
        if (player == null || animation == null) {
            return;
        }
        PlayerAnimServer.play(player, animation, PlayerAnimLayer.ACTION, 0, 0, lengthTicks, 1, true);
    }
}
