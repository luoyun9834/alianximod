package com.bslx.XueXiMod.client.playeranim;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.util.Ease;

/** 按游戏 tick 推进的交叉淡化。长度可以是小数 tick，不暂停客户端 tick。 */
public final class PlayerAnimCrossfade extends AbstractFadeModifier {
    private final float lengthTicks;
    private final Ease ease;

    public PlayerAnimCrossfade(float lengthTicks) {
        this(lengthTicks, Ease.LINEAR);
    }

    public PlayerAnimCrossfade(float lengthTicks, Ease ease) {
        super(Math.max(1, (int) Math.ceil(lengthTicks)));
        this.lengthTicks = Math.max(lengthTicks, 0.05F);
        this.ease = ease == null ? Ease.LINEAR : ease;
    }

    @Override
    protected float calculateProgress(float partialTick) {
        float elapsedTicks = this.time + partialTick;
        return elapsedTicks / this.lengthTicks;
    }

    @Override
    protected float getAlpha(String modelName, TransformType type, float progress) {
        float clamped = progress < 0.0F ? 0.0F : Math.min(progress, 1.0F);
        return this.ease.invoke(clamped);
    }

    /** 与父类进度同一公式，供只读查询使用，不改变淡变状态。 */
    float progress(int elapsedTicks, float partialTick) {
        return (elapsedTicks + partialTick) / this.lengthTicks;
    }

    public float incomingAlpha(int elapsedTicks, float partialTick) {
        return getAlpha("rightArm", TransformType.ROTATION, progress(elapsedTicks, partialTick));
    }
}
