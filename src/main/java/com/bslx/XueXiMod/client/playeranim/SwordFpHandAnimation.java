package com.bslx.XueXiMod.client.playeranim;

import com.bslx.XueXiMod.playeranim.SwordCastAnim;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * 不写身体曲线的主动作时钟。专用手部绘制另读原轨，两条视角共用这次开始时间。
 * 播放期间保持 VANILLA，避免第三人称手部模式取消整批手渲染，也不加默认前下偏移。
 */
final class SwordFpHandAnimation implements IAnimation {
    private static final FirstPersonConfiguration HANDS = new FirstPersonConfiguration(true, true, true, true);
    private static double heldSeconds = System.nanoTime() / 1_000_000_000.0D;

    private final ResourceLocation actionId;
    private final float lengthSeconds;
    private final float playbackRate;
    private final double startedSeconds;
    private boolean stopped;

    SwordFpHandAnimation(ResourceLocation actionId, float playbackRate) {
        this.actionId = actionId;
        this.lengthSeconds = SwordCastAnim.seconds(actionId);
        this.playbackRate = Float.isFinite(playbackRate) && playbackRate > 0.0F ? playbackRate : 1.0F;
        this.startedSeconds = nowSeconds();
    }

    boolean matches(ResourceLocation actionId) {
        return this.actionId.equals(actionId);
    }

    boolean running() {
        return !this.stopped && elapsedSeconds() <= this.lengthSeconds;
    }

    float elapsedSeconds() {
        double elapsed = (nowSeconds() - this.startedSeconds) * this.playbackRate;
        if (!Double.isFinite(elapsed) || elapsed <= 0.0D) {
            return 0.0F;
        }
        return elapsed > Integer.MAX_VALUE ? Integer.MAX_VALUE : (float) elapsed;
    }

    void stop() {
        this.stopped = true;
    }

    private static double nowSeconds() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.isPaused()) {
            return heldSeconds;
        }
        heldSeconds = System.nanoTime() / 1_000_000_000.0D;
        return heldSeconds;
    }

    @Override
    public boolean isActive() {
        return running();
    }

    @Override
    public void setupAnim(float tickDelta) {
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        return value0;
    }

    @Override
    public FirstPersonMode getFirstPersonMode(float tickDelta) {
        return FirstPersonMode.VANILLA;
    }

    @Override
    public FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
        return HANDS;
    }
}
