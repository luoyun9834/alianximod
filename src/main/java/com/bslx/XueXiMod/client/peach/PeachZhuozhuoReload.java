package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.logging.LogUtils;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.util.Unit;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** 资源重载时丢掉已展开的灼灼桃花运行包和失败记录，下次绘制重新读取确认版 zip。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PeachZhuozhuoReload {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean registered;

    private PeachZhuozhuoReload() {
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
            CompletableFuture<String> prepared = CompletableFuture.supplyAsync(() -> {
                preparations.push("xueximod_peach_zhuozhuo_v3r2");
                try {
                    return resourceManager.getResource(PeachZhuozhuoPackage.LOCATION).isPresent()
                            ? PeachZhuozhuoPackage.LOCATION.toString() : "";
                } finally {
                    preparations.pop();
                }
            }, backgroundExecutor);
            return prepared.thenCompose(path -> barrier.wait(path).thenRunAsync(() -> {
                reloadProfiler.push("xueximod_peach_zhuozhuo_v3r2");
                try {
                    PeachZhuozhuoPackage.invalidate();
                    PeachZhuozhuoBloomDelta.invalidate();
                    PeachZhuozhuoFpTrack.invalidate();
                    if (path.isEmpty()) {
                        LOGGER.warn("Peach v3r2 reload missing {}", PeachZhuozhuoPackage.LOCATION);
                    }
                    if (!resourceManager.getResource(PeachZhuozhuoBloomDelta.LOCATION).isPresent()) {
                        LOGGER.warn("Peach v4r1 reload missing {}", PeachZhuozhuoBloomDelta.LOCATION);
                    }
                    if (!resourceManager.getResource(PeachZhuozhuoFpTrack.LOCATION).isPresent()) {
                        LOGGER.warn("Peach fp track reload missing {}", PeachZhuozhuoFpTrack.LOCATION);
                    }
                } finally {
                    reloadProfiler.pop();
                }
            }, gameExecutor));
        }
    }
}
