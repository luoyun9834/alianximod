package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.network.PeachZhuozhuoVisualPacket;
import com.bslx.XueXiMod.status.wood.resource.FragmentHandle;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** 把已经成立的开启、插枝和绽放事实发给正在跟踪的客户端。 */
public final class PeachZhuozhuoVisuals {
    private PeachZhuozhuoVisuals() {
    }

    public static void activate(ServerPlayer player) {
        if (player == null) {
            return;
        }
        PeachZhuozhuoVisualPacket.send(player, enchant(player, true, true));
    }

    public static void relay(LivingEntity target, ServerPlayer caster, PeachZhuozhuoVisualPacket packet) {
        PeachZhuozhuoVisualPacket.sendSeen(target, caster, packet);
    }

    public static void plant(LivingEntity target, String pointId, int stage) {
        if (!(target != null && target.level() instanceof ServerLevel level) || pointId == null) {
            return;
        }
        PeachZhuozhuoVisualPacket.send(level, new PeachZhuozhuoVisualPacket(
                PeachZhuozhuoVisualPacket.PLANT, UUID.randomUUID(), null, target.getId(), pointId, stage,
                new int[0], new UUID[0]));
    }

    public static void bloom(ServerPlayer caster, LivingEntity target, String pointId,
                             List<FragmentHandle> fragments, int[] pieceCounts, List<Vec3> spots) {
        if (!(target != null && target.level() instanceof ServerLevel level)) {
            return;
        }
        int places = spots == null ? 0 : spots.size();
        double[] landingX = new double[places];
        double[] landingY = new double[places];
        double[] landingZ = new double[places];
        for (int index = 0; index < places; index++) {
            Vec3 spot = spots.get(index);
            landingX[index] = spot == null ? target.getX() : spot.x;
            landingY[index] = spot == null ? target.getY() : spot.y;
            landingZ[index] = spot == null ? target.getZ() : spot.z;
        }
        PeachZhuozhuoVisualPacket.send(level, new PeachZhuozhuoVisualPacket(
                PeachZhuozhuoVisualPacket.BLOOM, UUID.randomUUID(), caster == null ? null : caster.getUUID(),
                target.getId(), pointId == null ? "" : pointId, 4, pieceCounts,
                PeachZhuozhuoVisualPacket.ids(fragments), landingX, landingY, landingZ));
    }

    public static void clear(ServerPlayer player) {
        if (player == null) {
            return;
        }
        PeachZhuozhuoVisualPacket.send(player, enchant(player, false, false));
    }

    /**
     * 初开与关闭各取一个新的施术者版本。重跟踪不要调用这里，应复用
     * {@link PeachZhuozhuoVisualPacket#casterVersion(UUID)}，避免把旧关闭包排到新快照之后。
     */
    private static PeachZhuozhuoVisualPacket enchant(ServerPlayer player, boolean open, boolean replay) {
        String dimension = player.serverLevel().dimension().location().toString();
        long version = PeachZhuozhuoVisualPacket.nextCasterVersion(player.getUUID());
        long started = open ? player.serverLevel().getGameTime() : 0L;
        return PeachZhuozhuoVisualPacket.enchant(open, player.getUUID(), player.getId(), dimension, version,
                started, replay);
    }
}
