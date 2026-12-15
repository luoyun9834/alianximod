package com.bslx.XueXiMod.client.action;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.action.cooperative.CooperativeActionTracks;
import com.bslx.XueXiMod.client.action.oblique.ObliqueSlashFpTrack;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary;
import com.bslx.XueXiMod.client.action.tidebreak.TidebreakFpTrack;
import com.bslx.XueXiMod.client.action.cooperative.CooperativeActionTracks;

import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Unit;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 资源重载时重新读取断潮和斩击的原第一人称轨。不另写近似轨道。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SwordFpReload {
    private static boolean registered;

    private SwordFpReload() {
    }

    @SubscribeEvent
    public static void onReloadListeners(RegisterClientReloadListenersEvent event) {
        if (registered) {
            return;
        }
        registered = true;
        event.registerReloadListener(new Listener());
    }

    private static final class Listener implements PreparableReloadListener {
        @Override
        public CompletableFuture<Void> reload(
                PreparationBarrier barrier,
                ResourceManager resourceManager,
                ProfilerFiller preparations,
                ProfilerFiller reloadProfiler,
                Executor backgroundExecutor,
                Executor gameExecutor) {
            return barrier.wait(Unit.INSTANCE).thenRunAsync(() -> {
                TidebreakFpTrack.reload(resourceManager);
                ObliqueSlashFpTrack.reload(resourceManager);
                CooperativeActionTracks.invalidate();
                SkeletalPoseLibrary.publish(resourceManager);
            }, gameExecutor);
        }
    }
}
