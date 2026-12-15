package com.bslx.XueXiMod.animation.runtime;

import java.util.ArrayList;
import java.util.UUID;

import com.bslx.XueXiMod.animation.core.AnimationClip;
import com.bslx.XueXiMod.animation.core.Pose;
import com.bslx.XueXiMod.network.ActionSyncS2CPacket;

import net.minecraft.resources.ResourceLocation;

/**
 * 无世界时复用 {@code /xuexi action play} 最终调用的注册、播放器启动和同步包。
 * 不检查权限，也不向网络发送。
 */
public final class ActionPlaybackStarter {
    private ActionPlaybackStarter() {
    }

    public static Result play(ResourceLocation actionId, long startGameTick, float speed, boolean looping, Float frozenYaw) {
        if (actionId == null) {
            return Result.reject(null, "没有这个动作");
        }
        ActionStatus status = ActionRegistry.status(actionId);
        ActionDefinition definition = ActionRegistry.definition(actionId);
        AnimationClip clip = ActionRegistry.clip(actionId);
        if (status == null || definition == null || clip == null || !status.posePlayable()) {
            return Result.reject(actionId, status == null ? "没有这个动作" : status.reasonText());
        }
        if (!Float.isFinite(speed) || speed <= 0.0F) {
            return Result.reject(actionId, "速度必须是 0 到 20 之间的有限正数");
        }
        if (looping && SkeletalActionCatalog.registered(actionId)
                && !DaojueActionIds.loops(actionId) && !GuidedReleaseActionIds.loops(actionId)) {
            return Result.reject(actionId, "骨骼动作只播放一次");
        }
        ActionPlayer player = new ActionPlayer();
        ActionPlayer.Decision decision = player.play(definition, clip, startGameTick, speed, looping, definition.blendSeconds());
        if (!decision.accepted()) {
            return Result.reject(actionId, decision.reasonText());
        }
        ResourceLocation fallbackId = ActionVisualFallback.fallbackFor(actionId);
        Started started = new Started(
                UUID.randomUUID(),
                1,
                "minecraft:overworld",
                1L,
                1L,
                startGameTick,
                actionId,
                fallbackId,
                definition.durationSeconds(),
                speed,
                looping,
                definition.blendSeconds(),
                frozenYaw != null && Float.isFinite(frozenYaw),
                frozenYaw != null && Float.isFinite(frozenYaw) ? frozenYaw : 0.0F,
                player);
        return Result.accepted(started, packet(started, player.terminal() ? ActionSyncS2CPacket.FINISH : ActionSyncS2CPacket.START));
    }

    public static ActionSyncS2CPacket packet(Started started, int kind) {
        if (started == null) {
            throw new IllegalArgumentException("started action is missing");
        }
        int stateCode = switch (started.player.phase()) {
            case PAUSED -> ActionSyncS2CPacket.STATE_PAUSED;
            case FINISHED -> ActionSyncS2CPacket.STATE_FINISHED;
            case CANCELLED -> ActionSyncS2CPacket.STATE_CANCELLED;
            default -> ActionSyncS2CPacket.STATE_PLAYING;
        };
        return new ActionSyncS2CPacket(
                kind,
                stateCode,
                started.ownerId,
                started.entityNetworkId,
                started.dimensionId,
                started.sessionEpoch,
                started.sequence,
                started.startGameTick,
                started.actionId.toString(),
                started.speed,
                started.looping,
                started.blendSeconds,
                0.0F,
                started.hasFrozenYaw,
                started.frozenYaw,
                false,
                null,
                1,
                started.player.clockOffsetTicks(),
                started.authoritativeDurationSeconds,
                started.player.pausedElapsedSeconds(),
                started.player.pausedBlendElapsedSeconds(),
                started.player.pauseBeganTick(),
                started.fallbackActionId == null ? "" : started.fallbackActionId.toString(),
                -1,
                false,
                0.0F,
                0.0F,
                0.0F,
                0.0F,
                0.0F,
                0.0F);
    }

    public static ActionSampleContext inspect(Started started, long gameTime, float partialTick) {
        if (started == null || started.player.phase() == ActionPlayer.Phase.CANCELLED) {
            return ActionSampleContext.inactive(started == null ? null : started.ownerId);
        }
        ActionPlayer.Phase phase = started.player.phase();
        boolean active = phase == ActionPlayer.Phase.PLAYING || phase == ActionPlayer.Phase.PAUSED;
        Pose pose = started.player.sample(gameTime, partialTick);
        float elapsed = started.player.unwrappedElapsed(gameTime, partialTick);
        return ActionSampleContext.capture(
                active,
                started.ownerId,
                started.entityNetworkId,
                started.sessionEpoch,
                started.sequence,
                null,
                started.actionId,
                started.actionId,
                started.player.definition() == null ? "" : started.player.definition().armatureName(),
                false,
                0.0F,
                0.0F,
                0.0F,
                0.0F,
                0.0F,
                0.0F,
                ActionSampleContext.normalized(started.looping, elapsed, started.authoritativeDurationSeconds),
                pose,
                started.startGameTick,
                started.authoritativeDurationSeconds,
                elapsed,
                -1,
                1,
                started.hasFrozenYaw,
                started.frozenYaw);
    }

    public static final class Started {
        private final UUID ownerId;
        private final int entityNetworkId;
        private final String dimensionId;
        private final long sessionEpoch;
        private final long sequence;
        private final long startGameTick;
        private final ResourceLocation actionId;
        private final ResourceLocation fallbackActionId;
        private final float authoritativeDurationSeconds;
        private final float speed;
        private final boolean looping;
        private final float blendSeconds;
        private final boolean hasFrozenYaw;
        private final float frozenYaw;
        private final ActionPlayer player;

        private Started(
                UUID ownerId,
                int entityNetworkId,
                String dimensionId,
                long sessionEpoch,
                long sequence,
                long startGameTick,
                ResourceLocation actionId,
                ResourceLocation fallbackActionId,
                float authoritativeDurationSeconds,
                float speed,
                boolean looping,
                float blendSeconds,
                boolean hasFrozenYaw,
                float frozenYaw,
                ActionPlayer player) {
            this.ownerId = ownerId;
            this.entityNetworkId = entityNetworkId;
            this.dimensionId = dimensionId;
            this.sessionEpoch = sessionEpoch;
            this.sequence = sequence;
            this.startGameTick = startGameTick;
            this.actionId = actionId;
            this.fallbackActionId = fallbackActionId;
            this.authoritativeDurationSeconds = authoritativeDurationSeconds;
            this.speed = speed;
            this.looping = looping;
            this.blendSeconds = blendSeconds;
            this.hasFrozenYaw = hasFrozenYaw;
            this.frozenYaw = frozenYaw;
            this.player = player;
        }

        public UUID ownerId() {
            return this.ownerId;
        }

        public ActionPlayer player() {
            return this.player;
        }

        public ResourceLocation actionId() {
            return this.actionId;
        }

        public float authoritativeDurationSeconds() {
            return this.authoritativeDurationSeconds;
        }
    }

    public static final class Result {
        private final boolean accepted;
        private final String reasonText;
        private final Started started;
        private final ActionSyncS2CPacket packet;

        private Result(boolean accepted, String reasonText, Started started, ActionSyncS2CPacket packet) {
            this.accepted = accepted;
            this.reasonText = reasonText == null ? "" : reasonText;
            this.started = started;
            this.packet = packet;
        }

        private static Result reject(ResourceLocation actionId, String reasonText) {
            return new Result(false, reasonText, null, null);
        }

        private static Result accepted(Started started, ActionSyncS2CPacket packet) {
            return new Result(true, "", started, packet);
        }

        public boolean accepted() {
            return this.accepted;
        }

        public String reasonText() {
            return this.reasonText;
        }

        public Started started() {
            return this.started;
        }

        public ActionSyncS2CPacket packet() {
            return this.packet;
        }

        public java.util.List<String> notices() {
            if (this.started == null) {
                return java.util.List.of();
            }
            return new ArrayList<>(this.started.player.drainNotices());
        }
    }
}
