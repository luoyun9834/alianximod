package com.bslx.XueXiMod.client.action.spacecut;

import com.bslx.XueXiMod.animation.runtime.DaojueActionIds;
import com.bslx.XueXiMod.client.action.ActionClientPlayback;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/** 敕出在本客户端第一次取样后的前 0.08 秒，从最后显示的护诀过渡到权威轨道。 */
final class DaojueReleaseBlend {
    private static final float BLEND_END = 0.08F;

    private DaojueReleaseBlend() {
    }

    static float[] blend(
            SkeletalPoseBinding binding,
            String boneName,
            float elapsedSeconds,
            float[] rotation,
            float[] position) {
        return blend(binding, boneName, elapsedSeconds, rotation, position, null);
    }

    static float[] blend(
            SkeletalPoseBinding binding,
            String boneName,
            float elapsedSeconds,
            float[] rotation,
            float[] position,
            Player player) {
        if (binding == null || !DaojueActionIds.RELEASE.equals(binding.actionId())) {
            return null;
        }
        if (player == null || player.getUUID() == null) {
            return null;
        }
        float partialTick = player.level() != null && player.level().isClientSide()
                ? net.minecraft.client.Minecraft.getInstance().getFrameTime()
                : 0.0F;
        long sampleTick = currentGameTick(player);
        ActionClientPlayback.noteReleaseSample(player.getUUID(), sampleTick, partialTick);
        float shown = ActionClientPlayback.localShownSeconds(player.getUUID(), sampleTick, partialTick);
        if (shown < 0.0F || shown >= BLEND_END) {
            return null;
        }
        ResourceLocation previousId = ActionClientPlayback.previousVisualAction(player.getUUID());
        if (!DaojueActionIds.HOLD.equals(previousId)) {
            return null;
        }
        SkeletalPoseBinding hold = SkeletalPoseLibrary.binding(previousId);
        if (hold == null) {
            return null;
        }
        float holdTime = ActionClientPlayback.previousElapsedSeconds(player.getUUID());
        float duration = hold.durationSeconds();
        if (duration > 0.0F) {
            holdTime %= duration;
            if (holdTime < 0.0F) {
                holdTime += duration;
            }
        }
        SkeletalPoseBinding.BoneTrack from = hold.boneTrack(boneName);
        float[] fromRotation = from.sampleRotation(holdTime);
        float[] fromPosition = from.samplePosition(holdTime);
        float weight = BLEND_END <= 0.0F ? 1.0F : Math.min(1.0F, Math.max(0.0F, shown / BLEND_END));
        return new float[] {
                mix(fromRotation[0], rotation[0], weight),
                mix(fromRotation[1], rotation[1], weight),
                mix(fromRotation[2], rotation[2], weight),
                mix(fromPosition[0], position[0], weight),
                mix(fromPosition[1], position[1], weight),
                mix(fromPosition[2], position[2], weight)
        };
    }

    private static float mix(float from, float toward, float weight) {
        return from + (toward - from) * weight;
    }

    private static long currentGameTick(Player player) {
        if (player == null || player.level() == null) {
            return 0L;
        }
        return player.level().getGameTime();
    }
}
