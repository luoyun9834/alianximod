package com.bslx.XueXiMod.client.playeranim;

import com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutScope;
import com.bslx.XueXiMod.playeranim.TideSeverPlayerAnim;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 只有薄水切自己的轨道正在播放时，旧分段手臂和挂剑才让位。
 * 没有专用第一人称文件时，第一人称使用同一条轨道的第三人称模型，不再另画旧手。
 */
public final class TideSeverAnimClient {
    private TideSeverAnimClient() {
    }

    public static boolean yields(Player player) {
        SpaceCutFrame frame = SpaceCutScope.current();
        if (player == null || frame == null || !player.getUUID().equals(frame.ownerId())) {
            return false;
        }
        return yields(frame);
    }

    public static boolean yields(SpaceCutFrame frame) {
        if (frame == null || !TideSeverPlayerAnim.owns(frame.actionId())) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return false;
        }
        Player owner = minecraft.level.getPlayerByUUID(frame.ownerId());
        if (!(owner instanceof AbstractClientPlayer animated)
                || !PlayerAnimClient.ownsLegacy(animated, frame.actionId())) {
            return false;
        }
        return true;
    }
}
