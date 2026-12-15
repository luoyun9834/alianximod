package com.bslx.XueXiMod.client.playeranim;

import com.bslx.XueXiMod.playeranim.PlayerAnimTempo;
import com.bslx.XueXiMod.playeranim.PlayerAnimVisualRate;

import dev.kosmx.playerAnim.api.layered.modifier.SpeedModifier;

/** 播放速率乘上独立的视觉乘子。接触前可以加快，跨过接触帧后回到基础播放率。 */
public final class PlayerAnimSpeed extends SpeedModifier {
    @FunctionalInterface
    public interface ExactTick {
        float current();
    }

    private final float playbackRate;
    private final int contactTick;
    private final float targetContactTicks;
    private final ExactTick currentExactTick;

    public PlayerAnimSpeed(float playbackRate) {
        super(PlayerAnimVisualRate.combine(playbackRate));
        this.playbackRate = playbackRate;
        this.contactTick = 0;
        this.targetContactTicks = 0.0F;
        this.currentExactTick = null;
    }

    public PlayerAnimSpeed(float playbackRate, int contactTick, float targetContactTicks,
                           ExactTick currentExactTick) {
        super(paced(playbackRate));
        this.playbackRate = playbackRate;
        this.contactTick = contactTick;
        this.targetContactTicks = targetContactTicks;
        this.currentExactTick = currentExactTick;
    }

    /** 与修饰器每次收到的帧间隔相同，供不同帧长的积分对照。 */
    public void advance(float frameDelta) {
        if (!Float.isFinite(frameDelta)) {
            return;
        }
        step(frameDelta);
    }

    public float remainingTicksToContact() {
        if (!this.segmented()) {
            return 0.0F;
        }
        float exact = this.exactTick();
        if (exact >= this.contactTick) {
            return 0.0F;
        }
        float divisor = paced(PlayerAnimTempo.windupRate(
                this.contactTick, this.targetContactTicks, this.playbackRate));
        if (divisor <= 0.0F) {
            return 0.0F;
        }
        float remaining = (this.contactTick - exact) / divisor;
        return remaining > 0.0F && Float.isFinite(remaining) ? remaining : 0.0F;
    }

    @Override
    protected void step(float frameDelta) {
        if (!Float.isFinite(frameDelta)) {
            return;
        }
        if (!this.segmented() || frameDelta <= 0.0F) {
            this.apply(frameDelta, this.playbackRate);
            return;
        }
        float exact = this.exactTick();
        if (exact >= this.contactTick) {
            this.apply(frameDelta, this.playbackRate);
            return;
        }
        float windup = PlayerAnimTempo.windupRate(this.contactTick, this.targetContactTicks, this.playbackRate);
        float combined = paced(windup);
        float realToContact = (this.contactTick - exact) / combined;
        if (!(realToContact < frameDelta)) {
            this.apply(frameDelta, windup);
            return;
        }
        this.apply(realToContact, windup);
        float rest = frameDelta - realToContact;
        float after = this.exactTick();
        if (after < this.contactTick) {
            float more = (this.contactTick - after) / paced(windup);
            if (!(more < rest)) {
                this.apply(rest, windup);
                return;
            }
            this.apply(more, windup);
            rest -= more;
        }
        if (rest > 0.0F) {
            this.apply(rest, this.playbackRate);
        }
    }

    private boolean segmented() {
        return this.currentExactTick != null
                && this.contactTick > 0
                && Float.isFinite(this.targetContactTicks)
                && this.targetContactTicks > 0.0F;
    }

    private float exactTick() {
        float exact = this.currentExactTick.current();
        return Float.isFinite(exact) ? exact : 0.0F;
    }

    private void apply(float frameDelta, float rate) {
        this.speed = paced(rate);
        super.step(frameDelta);
    }

    private static float paced(float rate) {
        float combined = PlayerAnimVisualRate.combine(rate);
        if (!Float.isFinite(combined) || combined < PlayerAnimVisualRate.LOWEST) {
            return PlayerAnimVisualRate.LOWEST;
        }
        return combined;
    }
}
