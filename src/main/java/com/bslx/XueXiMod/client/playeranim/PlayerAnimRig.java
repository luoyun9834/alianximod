package com.bslx.XueXiMod.client.playeranim;

import com.bslx.XueXiMod.client.action.cooperative.CooperativeActionViews;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoRenderer;
import com.bslx.XueXiMod.client.peach.PeachSnapBlossomVisual;
import com.bslx.XueXiMod.network.PlayerAnimSyncS2CPacket;
import com.bslx.XueXiMod.playeranim.PlayerAnimFirstPerson;
import com.bslx.XueXiMod.playeranim.PlayerAnimLayer;
import com.bslx.XueXiMod.playeranim.PeachZhuozhuoPlayerAnim;
import com.bslx.XueXiMod.playeranim.PeachSnapPlayerAnim;
import com.bslx.XueXiMod.playeranim.SwordCastAnim;
import com.bslx.XueXiMod.playeranim.TideSeverPlayerAnim;
import com.bslx.XueXiMod.playeranim.PlayerAnimPacketSchema;
import com.bslx.XueXiMod.playeranim.PlayerAnimTempo;
import com.bslx.XueXiMod.playeranim.PlayerAnimVisualRate;

import com.mojang.logging.LogUtils;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.AnimationStack;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;

/**
 * 一名玩家身上的三层。主动作到达就交叉淡化替换，不等收势。
 * 第一人称有同名 _fp 轨道就用它，否则只显示双手和手持物并加前下偏移。
 * 两条轨道共用一个播放时钟，渲染时才按当前镜头选轨。
 */
final class PlayerAnimRig implements IAnimation {
    private static final Logger MISSING = LogUtils.getLogger();

    private final AnimationStack stack = new AnimationStack();
    private final ModifierLayer<IAnimation> stance = new ModifierLayer<>();
    private final ModifierLayer<IAnimation> action = new ModifierLayer<>();
    private final ModifierLayer<IAnimation> impulse = new ModifierLayer<>();
    private final AbstractClientPlayer owner;
    private SwordFpHandAnimation swordClock;
    private SwordCurvePose curve;
    private ResourceLocation claimed;
    private PlayerAnimPerspective tideTrack;
    private PlayerAnimPerspective actionTrack;
    private PlayerAnimSpeed activeAttackSpeed;
    private ResourceLocation activeAttackId;
    private float tideRate;
    private float lastPartial;

    PlayerAnimRig(AbstractClientPlayer owner) {
        this.owner = owner;
        this.stack.addAnimLayer(100, this.stance);
        this.stack.addAnimLayer(200, this.action);
        this.stack.addAnimLayer(300, this.impulse);
    }

    void play(PlayerAnimSyncS2CPacket packet, AbstractClientPlayer player) {
        if (packet.stop()) {
            stop(packet.stopMask());
            return;
        }
        ResourceLocation baseId = packet.animationId();
        PlayerAnimLayer layer = packet.layer();
        if (baseId == null || layer == null) {
            return;
        }
        if (SwordCastAnim.timed(baseId)) {
            playSwordClock(packet, layer, baseId);
            return;
        }
        if (SwordCastAnim.isBodyClaim(baseId)) {
            playBodyClaim(packet, layer, baseId);
            return;
        }
        ResourceLocation fpId = ResourceLocation.fromNamespaceAndPath(
                baseId.getNamespace(), baseId.getPath() + PlayerAnimFirstPerson.TRACK_SUFFIX);
        KeyframeAnimation baseAnimation = PlayerAnimationRegistry.getAnimation(baseId);
        KeyframeAnimation fpAnimation = PlayerAnimationRegistry.getAnimation(fpId);
        if (TideSeverPlayerAnim.ID.equals(baseId)) {
            TideSeverPlayerAnim.markFirstPerson(fpAnimation != null);
        }
        if (baseAnimation == null) {
            MISSING.warn("找不到玩家动作 {}，这次不播放", baseId);
            return;
        }
        if (layer == PlayerAnimLayer.ACTION) {
            interruptAction();
            clearAttackClock();
            if (SwordCastAnim.swordClaim(baseId)) {
                this.claimed = baseId;
            }
        }

        FirstPersonMode mode = layer == PlayerAnimLayer.IMPULSE
                ? FirstPersonMode.NONE
                : FirstPersonMode.THIRD_PERSON_MODEL;
        PlayerAnimPerspective animated = new PlayerAnimPerspective(
                this.owner == null ? player : this.owner,
                baseId,
                baseAnimation,
                fpAnimation,
                mode,
                new FirstPersonConfiguration(true, true, true, true),
                TideSeverPlayerAnim.ID.equals(baseId));
        if (layer == PlayerAnimLayer.ACTION && TideSeverPlayerAnim.ID.equals(baseId)) {
            this.tideTrack = animated;
            this.tideRate = packet.playbackRate();
            this.lastPartial = 0.0F;
        }
        if (layer == PlayerAnimLayer.ACTION) {
            this.actionTrack = animated;
        }
        if (layer == PlayerAnimLayer.ACTION && PeachSnapPlayerAnim.owns(baseId) && this.owner != null) {
            PeachSnapBlossomVisual.slash(this.owner);
        }

        int contactTick = layer == PlayerAnimLayer.ACTION ? PeachZhuozhuoPlayerAnim.contactTickFor(baseId) : 0;
        float targetContactTicks = PeachZhuozhuoPlayerAnim.targetContactTicksFor(baseId);
        PlayerAnimSpeed speed = contactTick > 0
                ? new PlayerAnimSpeed(packet.playbackRate(), contactTick, targetContactTicks,
                        animated::sampledExactTick)
                : new PlayerAnimSpeed(packet.playbackRate());
        ModifierLayer<IAnimation> playback = new ModifierLayer<>();
        playback.addModifierLast(speed);
        if (packet.upperBodyOnly()) {
            playback.addModifierLast(new PlayerAnimUpperBodyMask());
        }
        playback.setAnimation(animated);

        float fadeLengthTicks = PlayerAnimTempo.layerFadeSeconds(layer, packet.fadeTicks())
                / PlayerAnimTempo.SECONDS_PER_TICK;
        PlayerAnimCrossfade fade = contactTick > 0
                ? new PlayerAnimCrossfade(fadeLengthTicks, Ease.OUTQUAD)
                : new PlayerAnimCrossfade(fadeLengthTicks);
        holder(layer).replaceAnimationWithFade(fade, playback);
        if (contactTick > 0) {
            this.activeAttackSpeed = speed;
            this.activeAttackId = baseId;
            Player owner = this.owner == null ? player : this.owner;
            if (owner != null) {
                PeachZhuozhuoRenderer.alignRecentCasterVisuals(
                        owner.getUUID(), baseId, speed.remainingTicksToContact());
            }
        }
    }

    private void stop(int stopMask) {
        if (stopMask == PlayerAnimPacketSchema.BOTH_BODY
                || PlayerAnimLayer.fromWire(stopMask) == PlayerAnimLayer.ACTION) {
            interruptAction();
            clearAttackClock();
        }
        if (stopMask == PlayerAnimPacketSchema.BOTH_BODY) {
            clear(this.stance);
            clear(this.action);
            return;
        }
        PlayerAnimLayer layer = PlayerAnimLayer.fromWire(stopMask);
        if (layer != null) {
            clear(holder(layer));
        }
    }

    private static void clear(ModifierLayer<IAnimation> holder) {
        IAnimation current = holder.getAnimation();
        if (current instanceof PlayerAnimPerspective animated) {
            animated.stop();
        }
        holder.setAnimation(null);
    }

    private void playSwordClock(PlayerAnimSyncS2CPacket packet, PlayerAnimLayer layer, ResourceLocation actionId) {
        SwordFpHandAnimation clock = new SwordFpHandAnimation(actionId, packet.playbackRate());
        if (SwordCastAnim.OBLIQUE.equals(actionId) && SwordCastAnim.COOPERATIVE_SLASH.equals(this.claimed)
                && this.curve != null && this.curve.occupies()) {
            retireSwordClock();
            this.swordClock = clock;
            return;
        }
        interruptAction();
        this.claimed = actionId;
        this.swordClock = clock;
        ModifierLayer<IAnimation> playback = new ModifierLayer<>();
        playback.setAnimation(clock);
        float fadeLengthTicks = PlayerAnimTempo.layerFadeSeconds(layer, packet.fadeTicks())
                / PlayerAnimTempo.SECONDS_PER_TICK;
        holder(layer).replaceAnimationWithFade(new PlayerAnimCrossfade(fadeLengthTicks), playback);
    }

    private void playBodyClaim(PlayerAnimSyncS2CPacket packet, PlayerAnimLayer layer, ResourceLocation claimId) {
        interruptAction();
        this.claimed = claimId;
        SwordCurvePose bodyCurve = new SwordCurvePose(this.owner, claimId, SwordCurvePose.BODY);
        this.curve = bodyCurve;
        ModifierLayer<IAnimation> playback = new ModifierLayer<>();
        playback.setAnimation(bodyCurve);
        float fadeLengthTicks = PlayerAnimTempo.layerFadeSeconds(layer, packet.fadeTicks())
                / PlayerAnimTempo.SECONDS_PER_TICK;
        holder(layer).replaceAnimationWithFade(new PlayerAnimCrossfade(fadeLengthTicks), playback);
    }

    void claimCooperative(ResourceLocation legacyAction) {
        ResourceLocation claim = SwordCastAnim.claimFor(legacyAction);
        if (!SwordCastAnim.COOPERATIVE_SLASH.equals(claim) && !SwordCastAnim.COOPERATIVE_SPIN.equals(claim)) {
            return;
        }
        retireSwordClock();
        stopLease();
        this.claimed = claim;
        SwordCurvePose cooperativeCurve = new SwordCurvePose(this.owner, claim, SwordCurvePose.COOPERATIVE);
        this.curve = cooperativeCurve;
        ModifierLayer<IAnimation> playback = new ModifierLayer<>();
        playback.setAnimation(cooperativeCurve);
        this.action.replaceAnimationWithFade(new PlayerAnimCrossfade(0.0F), playback);
    }

    void releaseCooperative(ResourceLocation legacyAction) {
        ResourceLocation claim = SwordCastAnim.claimFor(legacyAction);
        if (claim == null || !claim.equals(this.claimed) || this.curve == null || !this.curve.cooperative()) {
            return;
        }
        stopLease();
        if (this.swordClock != null && this.swordClock.running()) {
            this.claimed = SwordCastAnim.OBLIQUE;
            this.action.setAnimation(this.swordClock);
        } else {
            this.claimed = null;
            clear(this.action);
        }
    }

    SpaceCutFrame cloneBody(float partialTick) {
        return this.curve != null && SwordCastAnim.isBodyClaim(this.claimed) && this.curve.occupies()
                ? this.curve.bodyFrame(partialTick) : null;
    }

    AnimationApplier cloneTide(float partialTick) {
        if (this.tideTrack == null || !owns(SwordCastAnim.legacyOf(TideSeverPlayerAnim.ID))) {
            return null;
        }
        float remaining = (partialTick - this.lastPartial) * PlayerAnimVisualRate.combine(this.tideRate);
        return this.tideTrack.thirdPersonSample(remaining);
    }

    boolean blocks(ResourceLocation legacyAction) {
        if (!occupies() || !SwordCastAnim.swordClaim(this.claimed)) {
            return false;
        }
        ResourceLocation expected = SwordCastAnim.claimFor(legacyAction);
        return expected != null && !expected.equals(this.claimed);
    }

    boolean owns(ResourceLocation legacyAction) {
        ResourceLocation expected = SwordCastAnim.claimFor(legacyAction);
        return expected != null && expected.equals(this.claimed) && occupies();
    }

    private boolean occupies() {
        if (this.swordClock != null && this.swordClock.running()) {
            return true;
        }
        if (this.curve != null && this.curve.occupies()) {
            return true;
        }
        if (this.swordClock != null || this.curve != null || !SwordCastAnim.swordClaim(this.claimed)) {
            return false;
        }
        IAnimation current = this.action.getAnimation();
        return current != null && current.isActive();
    }

    private void retireSwordClock() {
        if (this.swordClock != null) {
            this.swordClock.stop();
            this.swordClock = null;
        }
    }

    private void interruptAction() {
        CooperativeActionViews.interrupt(this.owner);
        retireSwordClock();
        stopLease();
        this.claimed = null;
    }

    private void clearAttackClock() {
        this.actionTrack = null;
        this.activeAttackSpeed = null;
        this.activeAttackId = null;
    }

    float peachContactRemaining(boolean bloomOnly) {
        if (!peachAttackActive(bloomOnly) || this.activeAttackSpeed == null) {
            return 0.0F;
        }
        return PeachZhuozhuoPlayerAnim.boundedContactDelay(this.activeAttackSpeed.remainingTicksToContact());
    }

    boolean peachSwingSnap() {
        if (!peachAttackActive(false) && !peachAttackActive(true)) {
            return false;
        }
        int contactTick = PeachZhuozhuoPlayerAnim.contactTickFor(this.activeAttackId);
        float exact = this.actionTrack.sampledExactTick();
        return exact >= contactTick - 2.0F && exact <= contactTick + 2.0F;
    }

    private boolean peachAttackActive(boolean bloomOnly) {
        boolean matches = bloomOnly
                ? PeachZhuozhuoPlayerAnim.bloomAttack(this.activeAttackId)
                : PeachZhuozhuoPlayerAnim.branchAttack(this.activeAttackId);
        return matches
                && this.activeAttackSpeed != null
                && this.actionTrack != null
                && this.actionTrack.active()
                && this.actionTrack.baseId().equals(this.activeAttackId);
    }

    private void stopLease() {
        this.tideTrack = null;
        if (this.curve != null) {
            this.curve.stop();
            this.curve = null;
        }
    }

    boolean consumesForearm() {
        return this.curve != null && this.curve.consumesForearm();
    }

    /**
     * 当前有效手臂采样是否全部来自桃花六式专属第一人称轨。
     * 只看已有权重，不 tick、不 setupAnim，也不取骨骼变换。
     */
    boolean peachFpAnchored() {
        return PlayerAnimFpAnchor.exclusive(this.stack, this.owner);
    }

    float swordElapsed(ResourceLocation actionId) {
        if (this.swordClock == null || !this.swordClock.matches(actionId) || !this.swordClock.running()) {
            return -1.0F;
        }
        return this.swordClock.elapsedSeconds();
    }

    private ModifierLayer<IAnimation> holder(PlayerAnimLayer layer) {
        if (layer == PlayerAnimLayer.STANCE) {
            return this.stance;
        }
        if (layer == PlayerAnimLayer.ACTION) {
            return this.action;
        }
        return this.impulse;
    }

    @Override
    public boolean isActive() {
        return this.stack.isActive();
    }

    @Override
    public void tick() {
        this.lastPartial = 0.0F;
        this.stack.tick();
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        return this.stack.get3DTransform(modelName, type, tickDelta, value0);
    }

    @Override
    public void setupAnim(float tickDelta) {
        this.lastPartial = tickDelta;
        this.stack.setupAnim(tickDelta);
    }

    @Override
    public FirstPersonMode getFirstPersonMode(float tickDelta) {
        return this.stack.getFirstPersonMode(tickDelta);
    }

    @Override
    public FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
        return this.stack.getFirstPersonConfiguration(tickDelta);
    }
}
