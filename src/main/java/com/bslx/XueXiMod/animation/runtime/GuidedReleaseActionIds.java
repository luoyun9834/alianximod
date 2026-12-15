package com.bslx.XueXiMod.animation.runtime;

import net.minecraft.resources.ResourceLocation;

/** 引导五段的稳定动作号。只有持势循环，其余四段播放一次。 */
public final class GuidedReleaseActionIds {
    public static final ResourceLocation JOIN = ResourceLocation.fromNamespaceAndPath("xueximod", "guided_release_join_raise");
    public static final ResourceLocation HOLD = ResourceLocation.fromNamespaceAndPath("xueximod", "guided_release_hold_breath");
    public static final ResourceLocation ATTACK = ResourceLocation.fromNamespaceAndPath("xueximod", "guided_release_real_attack");
    public static final ResourceLocation COMPLETE = ResourceLocation.fromNamespaceAndPath("xueximod", "guided_release_complete_settle");
    public static final ResourceLocation CANCEL = ResourceLocation.fromNamespaceAndPath("xueximod", "guided_release_cancel_settle");

    private GuidedReleaseActionIds() {
    }

    public static boolean matches(ResourceLocation actionId) {
        return JOIN.equals(actionId) || HOLD.equals(actionId) || ATTACK.equals(actionId)
                || COMPLETE.equals(actionId) || CANCEL.equals(actionId);
    }

    public static boolean loops(ResourceLocation actionId) {
        return HOLD.equals(actionId);
    }
}
