package com.bslx.XueXiMod.training;

import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

/**
 * 已入管理器的试炼傀儡登记在当前存档的代次数据里，隐藏区块也保留弱引用。
 */
public final class TrainingDummyRegistry {
    private static final Logger LOGGER = LogUtils.getLogger();

    private TrainingDummyRegistry() {
    }

    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof TrainingDummyEntity target) || event.getLevel().isClientSide()) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level) || level.getServer() == null) {
            return;
        }
        TrainingDummyGeneration generation = TrainingDummyGeneration.get(level.getServer());
        if (TrainingDummyGeneration.hasExplicitGeneration(target.getPersistentData())) {
            if (!generation.accepts(target.getPersistentData())) {
                rejectJoin(event, target);
            }
            return;
        }
        if (event.loadedFromDisk() && generation.current() != 0) {
            rejectJoin(event, target);
            return;
        }
        target.assignTrainingGeneration(generation.current());
    }

    /** 加入成功后才登记。隐藏后不再追踪，实体仍在 section 管理器中。 */
    public static void admit(TrainingDummyEntity target) {
        if (target == null || target.level().isClientSide() || !(target.level() instanceof ServerLevel level)
                || level.getServer() == null || !target.isAddedToWorld()) {
            return;
        }
        TrainingDummyGeneration generation = TrainingDummyGeneration.get(level.getServer());
        if (!generation.accepts(target.getPersistentData())) {
            discard(target);
            return;
        }
        generation.remember(target);
    }

    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof TrainingDummyEntity target) || event.getLevel().isClientSide()) {
            return;
        }
        if (event.getLevel() instanceof ServerLevel level && level.getServer() != null) {
            TrainingDummyGeneration.get(level.getServer()).forget(target);
        }
    }

    public static void onEnterSection(EntityEvent.EnteringSection event) {
        if (!(event.getEntity() instanceof TrainingDummyEntity target) || target.level().isClientSide()
                || !(target.level() instanceof ServerLevel level) || level.getServer() == null) {
            return;
        }
        if (!TrainingDummyGeneration.get(level.getServer()).accepts(target.getPersistentData())) {
            discard(target);
            return;
        }
        admit(target);
    }

    /** 返回实际移除数；仍有未能移除的靶时返回 -1，不把部分清理报成成功。 */
    public static int purge(MinecraftServer server) {
        if (server == null || !server.isSameThread()) {
            throw new IllegalStateException("试炼清场只能在服务端主线程执行");
        }
        IdentityHashMap<TrainingDummyEntity, Boolean> selected = new IdentityHashMap<>();
        for (TrainingDummyEntity target : TrainingDummyGeneration.get(server).snapshot(server)) {
            selected.put(target, Boolean.TRUE);
        }
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : collect(level)) {
                if (entity instanceof TrainingDummyEntity target) {
                    selected.put(target, Boolean.TRUE);
                }
            }
        }
        int removed = 0;
        boolean stuck = false;
        for (TrainingDummyEntity target : new ArrayList<>(selected.keySet())) {
            if (discard(target)) {
                removed++;
            }
            if (stillPresent(target, server)) {
                stuck = true;
            }
        }
        return stuck ? -1 : removed;
    }

    public static void clearOnlineLocks(MinecraftServer server) {
        if (server == null || server.getPlayerList() == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (TrainingAimLock.stored(player) != null) {
                TrainingAimLock.clear(player);
            }
        }
    }

    private static boolean discard(TrainingDummyEntity target) {
        if (target == null || target.level().isClientSide()) {
            return false;
        }
        if (target.getRemovalReason() == Entity.RemovalReason.DISCARDED) {
            return false;
        }
        try {
            target.discard();
            return target.getRemovalReason() == Entity.RemovalReason.DISCARDED;
        } catch (RuntimeException failure) {
            LOGGER.warn("试炼傀儡 {} 未能即时移除", target.getUUID(), failure);
            return false;
        }
    }

    private static boolean stillPresent(TrainingDummyEntity target, MinecraftServer server) {
        if (target == null || target.level().isClientSide()
                || !(target.level() instanceof ServerLevel level) || level.getServer() != server) {
            return false;
        }
        return target.getRemovalReason() != Entity.RemovalReason.DISCARDED;
    }

    private static Iterable<Entity> collect(ServerLevel level) {
        List<Entity> snapshot = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            snapshot.add(entity);
        }
        return snapshot;
    }

    private static void releaseUnjoined(TrainingDummyEntity target) {
        if (target.getRemovalReason() == null) {
            target.setRemoved(Entity.RemovalReason.DISCARDED);
        }
    }

    private static void rejectJoin(EntityJoinLevelEvent event, TrainingDummyEntity target) {
        event.setCanceled(true);
        releaseUnjoined(target);
    }
}
