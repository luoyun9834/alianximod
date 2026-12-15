package com.bslx.XueXiMod.client.playeranim;

import com.bslx.XueXiMod.playeranim.PlayerAnimFirstPerson;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;

/**
 * 同一段动作的两条轨道。tick、倍速和淡化都走外层，这里每次把两条一起推进。
 * 采样时才决定用主轨还是 _fp，切 F5 或自由镜头不换时钟。
 */
final class PlayerAnimPerspective implements IAnimation {
    private final AbstractClientPlayer owner;
    private final ResourceLocation baseId;
    private final KeyframeAnimationPlayer third;
    private final KeyframeAnimationPlayer first;
    private final boolean preserveConfirmedPose;
    private float sampledPartial;
    private int mirrorTick = -1;
    private AnimationApplier mirror;

    PlayerAnimPerspective(AbstractClientPlayer owner, ResourceLocation baseId,
                          KeyframeAnimation third, KeyframeAnimation first,
                          FirstPersonMode mode, FirstPersonConfiguration configuration) {
        this(owner, baseId, third, first, mode, configuration, false);
    }

    PlayerAnimPerspective(AbstractClientPlayer owner, ResourceLocation baseId,
                          KeyframeAnimation third, KeyframeAnimation first,
                          FirstPersonMode mode, FirstPersonConfiguration configuration,
                          boolean preserveConfirmedPose) {
        this.owner = owner;
        this.baseId = baseId;
        this.third = arm(third, mode, configuration);
        this.first = first == null ? null : arm(first, mode, configuration);
        this.preserveConfirmedPose = preserveConfirmedPose;
    }

    private static KeyframeAnimationPlayer arm(KeyframeAnimation animation, FirstPersonMode mode,
                                               FirstPersonConfiguration configuration) {
        KeyframeAnimationPlayer player = new KeyframeAnimationPlayer(animation);
        player.setFirstPersonMode(mode);
        player.setFirstPersonConfiguration(configuration);
        return player;
    }

    void stop() {
        this.third.stop();
        if (this.first != null) {
            this.first.stop();
        }
    }

    ResourceLocation baseId() {
        return this.baseId;
    }

    /** 有第一人称轨时读它的 tick；没有才回退第三人称。只读，不推进。 */
    int sampledTick() {
        return (this.first == null ? this.third : this.first).getCurrentTick();
    }

    /** 当前采样的精确动画 tick，含本次已经交给轨道的小数。 */
    float sampledExactTick() {
        float partial = Float.isFinite(this.sampledPartial) && this.sampledPartial > 0.0F ? this.sampledPartial : 0.0F;
        return this.sampledTick() + partial;
    }

    boolean active() {
        return this.isActive();
    }

    boolean dedicatedFp() {
        return this.first != null;
    }

    @Override
    public void tick() {
        this.third.tick();
        if (this.first != null) {
            this.first.tick();
        }
    }

    @Override
    public void setupAnim(float tickDelta) {
        this.sampledPartial = tickDelta;
        this.third.setupAnim(tickDelta);
        if (this.first != null) {
            this.first.setupAnim(tickDelta);
        }
    }

    /** 只读主轨的已推进刻与小数。分身先绘制时也不推进本体的 SpeedModifier。 */
    AnimationApplier thirdPersonSample(float remainingDelta) {
        float fraction = this.sampledPartial + remainingDelta;
        if (!this.third.isActive() || !Float.isFinite(fraction)) {
            return null;
        }
        int advance = Math.max(0, (int) Math.ceil(fraction) - 1);
        int tick = this.third.getCurrentTick() + advance;
        if (tick < 0 || tick >= this.third.getStopTick()) {
            return null;
        }
        if (this.mirrorTick != tick) {
            this.mirror = new AnimationApplier(new KeyframeAnimationPlayer(this.third.getData(), tick));
            this.mirrorTick = tick;
        }
        this.mirror.setTickDelta(fraction - advance);
        return this.mirror;
    }

    @Override
    public boolean isActive() {
        return this.third.isActive() || (this.first != null && this.first.isActive());
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        boolean firstPersonPass = FirstPersonMode.isFirstPersonPass();
        boolean cameraEntity = cameraEntity();
        boolean fpPresent = this.first != null;
        if (PlayerAnimFirstPerson.sampleDedicatedTrack(firstPersonPass, cameraEntity, fpPresent)) {
            return this.first.get3DTransform(modelName, type, tickDelta, value0);
        }
        Vec3f transformed = this.third.get3DTransform(modelName, type, tickDelta, value0);
        if (this.preserveConfirmedPose
                || type != TransformType.POSITION
                || !PlayerAnimFirstPerson.sampleFallbackOffset(firstPersonPass, cameraEntity, fpPresent)
                || !PlayerAnimFirstPerson.offsetsArm(modelName)) {
            return transformed;
        }
        return transformed.add(new Vec3f(
                0.0F,
                PlayerAnimFirstPerson.downPixels(),
                PlayerAnimFirstPerson.forwardPixels()));
    }

    @Override
    public FirstPersonMode getFirstPersonMode(float tickDelta) {
        return this.third.getFirstPersonMode(tickDelta);
    }

    @Override
    public FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
        KeyframeAnimationPlayer source = this.first == null ? this.third : this.first;
        HumanoidArm mainArm = this.owner == null ? HumanoidArm.RIGHT : this.owner.getMainArm();
        return PlayerAnimFirstPerson.configuration(this.baseId, mainArm, source.getCurrentTick());
    }

    private boolean cameraEntity() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.getCameraEntity() == this.owner;
    }
}
