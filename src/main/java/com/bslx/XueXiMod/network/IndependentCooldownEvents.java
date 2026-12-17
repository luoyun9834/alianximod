package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.XueXiMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 独立冷却的服务器时钟和离线清理。长冷却本体仍随玩家数据复制。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class IndependentCooldownEvents {
    private IndependentCooldownEvents() {
    }

    @SubscribeEvent
    public static void serverStarted(ServerStartedEvent event) {
        if (event.getServer().overworld() != null) {
            CastCooldown.rememberSessionClock(event.getServer().overworld().getGameTime());
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            IndependentCooldownStore.clearPlayer(player);
            CastCooldown.forgetRuntime(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        if (event.getServer() != null) {
            IndependentCooldownStore.clearServer(event.getServer());
        }
    }
}
