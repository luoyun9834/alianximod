package com.bslx.XueXiMod.client.action.spacecut;

import java.util.UUID;

import org.joml.Quaternionf;

import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;
import com.bslx.XueXiMod.animation.runtime.ActionSampleContext;
import com.bslx.XueXiMod.animation.runtime.DaojueActionIds;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimClient;

import net.minecraft.world.entity.player.Player;

/**
 * 按当前视觉动作 ID 取同一套九骨绑定。先在 Blockbench 空间用 ZYX 沿父级合成，
 * 再把已经合成的旋转做成 (qx, -qy, qz, qw)，平移写成 (x, 24-y, z)。
 * 不对每一级四元数先翻 Y。
 */
public final class SpaceCutSampler {
    static final float PIXEL = 0.0625F;

    private SpaceCutSampler() {
    }

    public static SpaceCutFrame sample(Player player, float partialTick) {
        return sample(player, partialTick, false);
    }

    public static SpaceCutFrame sample(Player player, float partialTick, boolean mainHandLeft) {
        if (player == null) {
            return null;
        }
        ActionSampleContext context = com.bslx.XueXiMod.client.action.ActionRenderQueries.inspect(player, partialTick);
        if (context == null || !context.active() || context.visualActionId() == null) {
            return null;
        }
        if (PlayerAnimClient.blocksLegacy(player, context.visualActionId())) {
            return null;
        }
        SkeletalPoseBinding binding = SkeletalPoseLibrary.binding(context.visualActionId());
        if (binding == null) {
            return null;
        }
        float elapsed = context.elapsedSeconds();
        if (!Float.isFinite(elapsed) || elapsed < 0.0F) {
            elapsed = 0.0F;
        }
        if (com.bslx.XueXiMod.animation.runtime.DaojueActionIds.HOLD.equals(context.visualActionId())) {
            float duration = binding.durationSeconds();
            if (duration > 0.0F) {
                elapsed = elapsed % duration;
                if (elapsed < 0.0F) {
                    elapsed += duration;
                }
            }
        }
        if (com.bslx.XueXiMod.animation.runtime.GuidedReleaseActionIds.HOLD.equals(context.visualActionId())) {
            float duration = binding.durationSeconds();
            if (duration > 0.0F) {
                elapsed = elapsed % duration;
                if (elapsed < 0.0F) {
                    elapsed += duration;
                }
            }
        }
        SpaceCutFrame frame = SkeletalPoseSolver.compose(player.getUUID(), binding.actionId(), elapsed, binding, player);
        if (frame != null && DaojueActionIds.matches(frame.actionId()) && mainHandLeft) {
            frame = DaojueHandMirror.mirror(frame);
        }
        if (frame != null && com.bslx.XueXiMod.animation.runtime.GuidedReleaseActionIds.matches(frame.actionId())
                && mainHandLeft) {
            frame = DaojueHandMirror.mirror(frame);
        }
        return frame;
    }

    static OpenMatrix4f modelRotation(Quaternionf blockbenchWorld) {
        return SkeletalPoseSolver.modelRotation(blockbenchWorld);
    }
}
