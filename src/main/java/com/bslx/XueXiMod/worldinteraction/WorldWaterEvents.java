package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.WeepingCurtain;
import com.bslx.XueXiMod.shu.technique.release.momentum.NaturalWaterBorrow;
import com.bslx.XueXiMod.shu.technique.release.domain.motion.VortexWaterRuntime;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 只回收水面积水和借势的内存状态，不改别的世界试验。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class WorldWaterEvents {
    private WorldWaterEvents() {
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        WorldWater.tick(event.getServer());
        NaturalWaterBorrow.tick(event.getServer());
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            WorldWater.onChunkUnload(level, event.getChunk().getPos());
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            WorldWater.onLevelUnload(level);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            NaturalWaterBorrow.forget(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        WorldWater.onServerStopping(event.getServer());
        WeepingCurtain.clearTransient();
        VortexWaterRuntime.clearTransient();
        NaturalWaterBorrow.onServerStopping();
    }
}
