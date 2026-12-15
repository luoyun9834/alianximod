package com.bslx.XueXiMod.shu.technique.release.fire;

import net.minecraft.world.entity.player.Player;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 主动冷却在安装前保存的根释放。蒸汽真正打出时取走一次。 */
public final class SteamCast {
    private static final ConcurrentHashMap<UUID, UUID> PENDING = new ConcurrentHashMap<>();

    private SteamCast() {
    }

    public static void remember(Player player, UUID rootCastId) {
        if (player == null || rootCastId == null) {
            return;
        }
        PENDING.put(player.getUUID(), rootCastId);
    }

    public static UUID take(Player player) {
        if (player == null) {
            return null;
        }
        return PENDING.remove(player.getUUID());
    }
}
