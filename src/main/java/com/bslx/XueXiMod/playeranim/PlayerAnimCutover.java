package com.bslx.XueXiMod.playeranim;

import java.util.UUID;

/**
 * 三层各自替换。新的主动作立刻开始，不等旧动作的收势播完。
 * 瞬时层不清掉主动作。
 */
public final class PlayerAnimCutover {
    private Play stance;
    private Play action;
    private Play impulse;

    public Play play(
            PlayerAnimLayer layer,
            int nowTick,
            String animationId,
            int contactKeyframeTick,
            int animationLengthTicks,
            int availableTicks,
            int requestedFadeTicks,
            boolean upperBodyOnly) {
        return play(layer, nowTick, animationId, contactKeyframeTick, animationLengthTicks,
                availableTicks, requestedFadeTicks, upperBodyOnly, null);
    }

    public Play play(
            PlayerAnimLayer layer,
            int nowTick,
            String animationId,
            int contactKeyframeTick,
            int animationLengthTicks,
            int availableTicks,
            int requestedFadeTicks,
            boolean upperBodyOnly,
            UUID actionId) {
        float playbackRate = PlayerAnimTempo.playbackRate(contactKeyframeTick, availableTicks);
        float fadeSeconds = PlayerAnimTempo.layerFadeSeconds(layer, requestedFadeTicks);
        int safeLengthTicks = Math.max(animationLengthTicks, Math.max(contactKeyframeTick, 0));
        Play previous = current(layer);
        if (actionId != null && previous != null && actionId.equals(previous.actionId())) {
            return null;
        }
        boolean replacedUnfinished = layer == PlayerAnimLayer.ACTION
                && previous != null
                && nowTick < previous.endTick();
        float contactDelay = PlayerAnimTempo.contactDelayTicks(contactKeyframeTick, playbackRate);
        float lengthDelay = PlayerAnimTempo.contactDelayTicks(safeLengthTicks, playbackRate);
        Play next = new Play(
                layer,
                animationId == null ? "" : animationId,
                nowTick,
                nowTick + contactDelay,
                nowTick + lengthDelay,
                playbackRate,
                fadeSeconds,
                upperBodyOnly,
                replacedUnfinished,
                actionId);
        store(layer, next);
        return next;
    }

    public void stop(PlayerAnimLayer layer) {
        store(layer, null);
    }

    public Play current(PlayerAnimLayer layer) {
        if (layer == PlayerAnimLayer.STANCE) {
            return this.stance;
        }
        if (layer == PlayerAnimLayer.ACTION) {
            return this.action;
        }
        return this.impulse;
    }

    private void store(PlayerAnimLayer layer, Play next) {
        if (layer == PlayerAnimLayer.STANCE) {
            this.stance = next;
        } else if (layer == PlayerAnimLayer.ACTION) {
            this.action = next;
        } else {
            this.impulse = next;
        }
    }

    public record Play(
            PlayerAnimLayer layer,
            String animationId,
            int startedTick,
            float contactTick,
            float endTick,
            float playbackRate,
            float fadeSeconds,
            boolean upperBodyOnly,
            boolean replacedUnfinished,
            UUID actionId) {
    }
}
