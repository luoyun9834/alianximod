package com.bslx.XueXiMod.client.action.spacecut;

import com.bslx.XueXiMod.animation.runtime.DaojueActionIds;
import com.bslx.XueXiMod.client.action.ActionRenderQueries;

import net.minecraft.world.entity.player.Player;

/** 当前九骨帧是不是道诀。道诀使用原版整臂和原持物，不走剑刃挂点。 */
public final class DaojuePose {
    private DaojuePose() {
    }

    public static boolean current(SpaceCutFrame frame) {
        return frame != null && DaojueActionIds.matches(frame.actionId());
    }

    public static boolean activeFor(Player player) {
        SpaceCutFrame frame = SpaceCutScope.current();
        return current(frame) && player != null && player.getUUID().equals(frame.ownerId());
    }

    public static boolean playing(Player player, float partialTick) {
        if (player == null) {
            return false;
        }
        var context = ActionRenderQueries.inspect(player, partialTick);
        return context != null && context.active() && DaojueActionIds.matches(context.visualActionId());
    }
}
