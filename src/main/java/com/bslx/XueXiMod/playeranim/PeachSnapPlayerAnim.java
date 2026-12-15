package com.bslx.XueXiMod.playeranim;

import com.bslx.XueXiMod.XueXiMod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** 折芳踏斩的两条独立轨。不读灼灼持剑，也不加淡入淡出。 */
public final class PeachSnapPlayerAnim {
    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "peach/snap_blossom");
    public static final int LENGTH_TICKS = 14;

    private PeachSnapPlayerAnim() {
    }

    public static boolean owns(ResourceLocation animationId) {
        if (animationId == null || !XueXiMod.MOD_ID.equals(animationId.getNamespace())) {
            return false;
        }
        String path = animationId.getPath();
        return "peach/snap_blossom".equals(path) || "peach/snap_blossom_fp".equals(path);
    }

    /** 主轨给第三人称，同名近景轨由现有加载器按镜头直接切换。 */
    public static void play(ServerPlayer player) {
        PlayerAnimServer.play(player, ID, PlayerAnimLayer.ACTION, 0, 0, LENGTH_TICKS, 0, true);
    }
}
