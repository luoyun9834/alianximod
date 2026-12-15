package com.bslx.XueXiMod.animation.runtime;

import net.minecraft.resources.ResourceLocation;

/** 道诀四段的稳定动作号。只有护诀按索引循环，其余三段都播放一次。 */
public final class DaojueActionIds {
    public static final ResourceLocation TAP = ResourceLocation.fromNamespaceAndPath("xueximod", "daojue_dianjue");
    public static final ResourceLocation RISE = ResourceLocation.fromNamespaceAndPath("xueximod", "daojue_xujue");
    public static final ResourceLocation HOLD = ResourceLocation.fromNamespaceAndPath("xueximod", "daojue_hujue");
    public static final ResourceLocation RELEASE = ResourceLocation.fromNamespaceAndPath("xueximod", "daojue_chijue");

    private DaojueActionIds() {
    }

    public static boolean matches(ResourceLocation actionId) {
        return TAP.equals(actionId) || RISE.equals(actionId) || HOLD.equals(actionId) || RELEASE.equals(actionId);
    }

    public static boolean loops(ResourceLocation actionId) {
        return HOLD.equals(actionId);
    }
}
