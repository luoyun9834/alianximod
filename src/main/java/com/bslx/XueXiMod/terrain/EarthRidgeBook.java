package com.bslx.XueXiMod.terrain;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.worldinteraction.MetalEarthRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 只记当前已加载的临时土垄。不写逐格存档，世界卸载后不再访问。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class EarthRidgeBook {
    private static final Set<EarthRidgeHost> LIVE = ConcurrentHashMap.newKeySet();

    private EarthRidgeBook() {
    }

    public static void track(EarthRidgeHost host) {
        if (host != null) {
            LIVE.add(host);
        }
    }

    public static void forget(EarthRidgeHost host) {
        LIVE.remove(host);
    }

    public static void discardAll() {
        for (EarthRidgeHost host : List.copyOf(LIVE)) {
            release(host);
        }
        LIVE.clear();
    }

    public static void discardOwner(UUID owner) {
        if (owner == null) {
            return;
        }
        for (EarthRidgeHost host : List.copyOf(LIVE)) {
            if (owner.equals(host.owner())) {
                release(host);
            }
        }
    }

    public static void discardLevel(LevelAccessor level) {
        if (level == null) {
            return;
        }
        for (EarthRidgeHost host : List.copyOf(LIVE)) {
            if (host.level() == level) {
                release(host);
            }
        }
    }

    private static void release(EarthRidgeHost host) {
        if (host == null) {
            return;
        }
        LIVE.remove(host);
        if (!MetalEarthRules.acceptRidgeHost(host.level().isClientSide())) {
            return;
        }
        boolean levelAlive = host.level() instanceof ServerLevel;
        if (MetalEarthRules.shouldDiscard(true, host.isRemoved(), levelAlive)) {
            host.discard();
        }
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        discardAll();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() == null || !MetalEarthRules.serverOnly(event.getEntity().level().isClientSide())) {
            return;
        }
        discardOwner(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() == null || !MetalEarthRules.serverOnly(event.getEntity().level().isClientSide())) {
            return;
        }
        discardOwner(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() == null || !MetalEarthRules.serverOnly(event.getLevel().isClientSide())) {
            return;
        }
        discardLevel(event.getLevel());
    }

    @SubscribeEvent
    public static void onChunk(ChunkEvent.Unload event) {
        if (event.getLevel() == null || !MetalEarthRules.serverOnly(event.getLevel().isClientSide())) {
            return;
        }
        ChunkPos pos = event.getChunk().getPos();
        for (EarthRidgeHost host : List.copyOf(LIVE)) {
            if (host.level() == event.getLevel() && new ChunkPos(host.blockPosition()).equals(pos)) {
                release(host);
            }
        }
    }

    @SubscribeEvent
    public static void onTags(TagsUpdatedEvent event) {
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
            discardAll();
        }
    }
}
