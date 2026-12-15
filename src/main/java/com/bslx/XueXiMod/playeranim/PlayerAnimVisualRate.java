package com.bslx.XueXiMod.playeranim;

/**
 * 视觉速率乘子入口。和攻速播放率分开相乘。
 * 本轮不实现顿帧、镜头或视野变化；拒绝 0，避免冻住动画时钟。
 */
public final class PlayerAnimVisualRate {
    public static final float NEUTRAL = 1.0F;
    public static final float LOWEST = 0.05F;

    private static float multiplier = NEUTRAL;

    private PlayerAnimVisualRate() {
    }

    public static float multiplier() {
        return multiplier;
    }

    public static void setMultiplier(float requested) {
        if (!Float.isFinite(requested) || requested < LOWEST) {
            return;
        }
        multiplier = requested;
    }

    public static void reset() {
        multiplier = NEUTRAL;
    }

    public static float combine(float playbackRate) {
        return PlayerAnimTempo.sanitizePlayback(playbackRate) * multiplier;
    }
}
