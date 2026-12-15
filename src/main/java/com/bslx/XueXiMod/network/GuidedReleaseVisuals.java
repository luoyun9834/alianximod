package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.animation.runtime.ActionRuntime;
import com.bslx.XueXiMod.animation.runtime.GuidedReleaseActionIds;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionCatalog;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary;
import com.bslx.XueXiMod.shu.technique.release.chain.ChainModifierPlan;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** 引导外观只跟随真实引导组。动作失败不改变已经提交的攻击。 */
public final class GuidedReleaseVisuals {
    private GuidedReleaseVisuals() {
    }

    public static void begin(ServerPlayer player, long token, int memberCount) {
        begin(player, token, memberCount, 0);
    }

    public static void begin(ServerPlayer player, long token, int memberCount, int style) {
        if (player == null) {
            return;
        }
        int openingTicks = ChainModifierPlan.guidedOpeningTicks();
        if (style != 1) {
            ResourceLocation action = openingTicks <= 0 ? GuidedReleaseActionIds.HOLD : GuidedReleaseActionIds.JOIN;
            float speed = openingTicks <= 0 ? 1.0F : joinSpeed(openingTicks);
            play(player, action, speed);
        }
        GuidedReleaseVisualPacket.send(player, GuidedReleaseVisualPacket.BEGIN, 0, memberCount, openingTicks, token, style);
    }

    public static void attack(ServerPlayer player, long token, int committedCount, int memberCount) {
        attack(player, token, committedCount, memberCount, 0);
    }

    public static void attack(ServerPlayer player, long token, int committedCount, int memberCount, int style) {
        if (player == null || committedCount <= 0) {
            return;
        }
        if (style != 1) {
            play(player, GuidedReleaseActionIds.ATTACK, 1.0F);
        }
        GuidedReleaseVisualPacket.send(player, GuidedReleaseVisualPacket.ATTACK, committedCount, memberCount,
                ChainModifierPlan.guidedOpeningTicks(), token, style);
    }

    public static void complete(ServerPlayer player, long token, int committedCount, int memberCount) {
        complete(player, token, committedCount, memberCount, 0);
    }

    public static void complete(ServerPlayer player, long token, int committedCount, int memberCount, int style) {
        if (player == null) {
            return;
        }
        if (style != 1) {
            play(player, GuidedReleaseActionIds.COMPLETE, 1.0F);
        }
        GuidedReleaseVisualPacket.send(player, GuidedReleaseVisualPacket.COMPLETE, committedCount, memberCount,
                ChainModifierPlan.guidedOpeningTicks(), token, style);
    }

    public static void cancel(ServerPlayer player, long token) {
        cancel(player, token, 0, 0, 0);
    }

    public static void cancel(ServerPlayer player, long token, int committedCount, int memberCount, int style) {
        if (player == null) {
            return;
        }
        if (style != 1) {
            play(player, GuidedReleaseActionIds.CANCEL, 1.0F);
        }
        GuidedReleaseVisualPacket.send(player, GuidedReleaseVisualPacket.CANCEL, Math.max(0, committedCount),
                Math.max(0, memberCount), 0, token, style);
    }

    private static float joinSpeed(int openingTicks) {
        float ticks = Math.max(1, openingTicks);
        return Math.min(20.0F, 12.0F / ticks);
    }

    private static void play(ServerPlayer player, ResourceLocation actionId, float speed) {
        if (!trackReady(actionId)) {
            return;
        }
        try {
            ActionRuntime.play(player, actionId, speed, GuidedReleaseActionIds.loops(actionId), player.getYRot(), null);
        } catch (RuntimeException ignored) {
            // 视觉失败不改变宿主结算。
        }
    }

    private static boolean trackReady(ResourceLocation actionId) {
        if (!SkeletalActionCatalog.registered(actionId)) {
            return false;
        }
        if (!FMLEnvironment.dist.isClient()) {
            return true;
        }
        return SkeletalPoseLibrary.bound(actionId);
    }
}
