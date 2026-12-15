package com.bslx.XueXiMod.playeranim;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import java.util.UUID;

import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.network.PlayerAnimSyncS2CPacket;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

/**
 * 后续术式的服务端触发入口。
 * 只按接触帧和可用 tick 计算播放速率，然后立刻把轻量指令发给客户端。
 * 不引用客户端动画类，也不等待旧动作收势。
 */
public final class PlayerAnimServer {
    private static final Map<ServerPlayer, PlayerAnimCutover> CUTOVERS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private PlayerAnimServer() {
    }

    public static void play(
            ServerPlayer player,
            ResourceLocation animationId,
            PlayerAnimLayer layer,
            int contactKeyframeTick,
            int availableTicks,
            int animationLengthTicks,
            int requestedFadeTicks,
            boolean upperBodyOnly) {
        play(player, animationId, layer, contactKeyframeTick, availableTicks,
                animationLengthTicks, requestedFadeTicks, upperBodyOnly, null);
    }

    public static void play(
            ServerPlayer player,
            ResourceLocation animationId,
            PlayerAnimLayer layer,
            int contactKeyframeTick,
            int availableTicks,
            int animationLengthTicks,
            int requestedFadeTicks,
            boolean upperBodyOnly,
            UUID actionId) {
        if (player == null || player.connection == null || animationId == null || layer == null) {
            return;
        }
        PlayerAnimCutover cutover;
        synchronized (CUTOVERS) {
            cutover = CUTOVERS.get(player);
            if (cutover == null) {
                cutover = new PlayerAnimCutover();
                CUTOVERS.put(player, cutover);
            }
        }
        PlayerAnimCutover.Play playback = cutover.play(
                layer,
                player.tickCount,
                animationId.toString(),
                contactKeyframeTick,
                animationLengthTicks,
                availableTicks,
                requestedFadeTicks,
                upperBodyOnly,
                actionId);
        if (playback == null) {
            return;
        }
        PlayerAnimSyncS2CPacket packet = PlayerAnimSyncS2CPacket.play(
                player.getId(),
                animationId,
                layer,
                playback.playbackRate(),
                requestedFadeTicks,
                upperBodyOnly);
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
    }

    /**
     * 只发给指定观察者。服务端替换账仍按施术者更新，不广播给其他跟踪者，也不停止其他层。
     */
    public static void playTo(
            ServerPlayer source,
            ServerPlayer watcher,
            ResourceLocation animationId,
            PlayerAnimLayer layer,
            int contactKeyframeTick,
            int availableTicks,
            int animationLengthTicks,
            int requestedFadeTicks,
            boolean upperBodyOnly) {
        if (source == null || watcher == null || watcher.connection == null
                || animationId == null || layer == null) {
            return;
        }
        PlayerAnimCutover cutover;
        synchronized (CUTOVERS) {
            cutover = CUTOVERS.get(source);
            if (cutover == null) {
                cutover = new PlayerAnimCutover();
                CUTOVERS.put(source, cutover);
            }
        }
        PlayerAnimCutover.Play playback = cutover.play(
                layer,
                source.tickCount,
                animationId.toString(),
                contactKeyframeTick,
                animationLengthTicks,
                availableTicks,
                requestedFadeTicks,
                upperBodyOnly,
                null);
        if (playback == null) {
            return;
        }
        PlayerAnimSyncS2CPacket packet = PlayerAnimSyncS2CPacket.play(
                source.getId(),
                animationId,
                layer,
                playback.playbackRate(),
                requestedFadeTicks,
                upperBodyOnly);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> watcher), packet);
    }

    /** 清掉指定层。BOTH_BODY 同时清架势和主动作，不留下最后一帧。 */
    public static void stop(ServerPlayer player, int stopMask) {
        if (player == null || player.connection == null || stopMask < 0) {
            return;
        }
        PlayerAnimCutover cutover;
        synchronized (CUTOVERS) {
            cutover = CUTOVERS.get(player);
            if (cutover == null) {
                cutover = new PlayerAnimCutover();
                CUTOVERS.put(player, cutover);
            }
        }
        if (stopMask == PlayerAnimPacketSchema.BOTH_BODY) {
            cutover.stop(PlayerAnimLayer.STANCE);
            cutover.stop(PlayerAnimLayer.ACTION);
        } else {
            PlayerAnimLayer layer = PlayerAnimLayer.fromWire(stopMask);
            if (layer == null) {
                return;
            }
            cutover.stop(layer);
        }
        PlayerAnimSyncS2CPacket packet = PlayerAnimSyncS2CPacket.stop(player.getId(), stopMask);
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
    }
}
