package com.bslx.XueXiMod.playeranim;

/**
 * 攻速裁切和淡化时长。接触帧晚于可用窗口时只加快，使它落在窗口尽头；
 * 窗口更长时保持原速，不把出手拉成慢动作。视觉乘子不参与这里。
 */
public final class PlayerAnimTempo {
    public static final float SECONDS_PER_TICK = 0.05F;
    public static final float LOWEST_CROSSFADE_SECONDS = 0.04F;
    public static final float HIGHEST_CROSSFADE_SECONDS = 0.10F;
    public static final float DEFAULT_CROSSFADE_SECONDS = 0.08F;
    public static final float STANCE_FADE_SECONDS = 0.20F;
    public static final float IMPULSE_FADE_SECONDS = 0.03F;

    private PlayerAnimTempo() {
    }

    public static float playbackRate(int contactKeyframeTick, int availableTicks) {
        if (contactKeyframeTick <= 0 || availableTicks <= 0 || contactKeyframeTick <= availableTicks) {
            return 1.0F;
        }
        return (float) contactKeyframeTick / (float) availableTicks;
    }

    public static float sanitizePlayback(float playbackRate) {
        if (!Float.isFinite(playbackRate) || playbackRate < 1.0F) {
            return 1.0F;
        }
        return playbackRate;
    }

    /**
     * 接触前的蓄力倍率。高攻速把目标接触时间按基础播放率缩短，但不会比基础播放率更慢。
     */
    public static float windupRate(int contactTick, float targetContactTicks, float basePlaybackRate) {
        if (contactTick <= 0 || !Float.isFinite(targetContactTicks) || targetContactTicks <= 0.0F) {
            return sanitizePlayback(basePlaybackRate);
        }
        float base = sanitizePlayback(basePlaybackRate);
        float effectiveTarget = Math.max(1.0F, targetContactTicks / base);
        return Math.max(base, contactTick / effectiveTarget);
    }

    /** 原速下的接触帧经过播放速率后，还要多少游戏 tick 才到达。 */
    public static float contactDelayTicks(int contactKeyframeTick, float playbackRate) {
        if (contactKeyframeTick <= 0) {
            return 0.0F;
        }
        return contactKeyframeTick / sanitizePlayback(playbackRate);
    }

    public static float crossfadeSeconds(int requestedFadeTicks) {
        if (requestedFadeTicks <= 0) {
            return DEFAULT_CROSSFADE_SECONDS;
        }
        float requestedSeconds = requestedFadeTicks * SECONDS_PER_TICK;
        if (requestedSeconds < LOWEST_CROSSFADE_SECONDS) {
            return LOWEST_CROSSFADE_SECONDS;
        }
        if (requestedSeconds > HIGHEST_CROSSFADE_SECONDS) {
            return HIGHEST_CROSSFADE_SECONDS;
        }
        return requestedSeconds;
    }

    public static float layerFadeSeconds(PlayerAnimLayer layer, int requestedFadeTicks) {
        if (layer == PlayerAnimLayer.ACTION) {
            if (requestedFadeTicks <= 0) {
                return 0.0F;
            }
            return crossfadeSeconds(requestedFadeTicks);
        }
        if (requestedFadeTicks > 0) {
            return requestedFadeTicks * SECONDS_PER_TICK;
        }
        if (layer == PlayerAnimLayer.STANCE) {
            return STANCE_FADE_SECONDS;
        }
        return IMPULSE_FADE_SECONDS;
    }
}
