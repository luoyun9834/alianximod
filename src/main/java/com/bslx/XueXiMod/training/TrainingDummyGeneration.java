package com.bslx.XueXiMod.training;

import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 主世界一份的试炼代次。旧实体带着出生代次，清场只推进存档代次。
 */
public final class TrainingDummyGeneration extends SavedData {
    public static final String STORAGE_ID = "xueximod_training_dummy_generation";
    static final String ENTITY_TAG = "XueXiTrainingGeneration";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String TAG_GENERATION = "generation";

    private int generation;
    private final List<WeakReference<TrainingDummyEntity>> admitted = new ArrayList<>();

    private TrainingDummyGeneration(int generation) {
        this.generation = generation;
    }

    public static TrainingDummyGeneration get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(
                TrainingDummyGeneration::load, TrainingDummyGeneration::fresh, STORAGE_ID);
    }

    public static TrainingDummyGeneration fresh() {
        return new TrainingDummyGeneration(0);
    }

    public static TrainingDummyGeneration load(CompoundTag tag) {
        int stored = 0;
        if (tag != null && tag.contains(TAG_GENERATION, Tag.TAG_INT)) {
            stored = tag.getInt(TAG_GENERATION);
        } else if (tag != null && !tag.getAllKeys().isEmpty()) {
            LOGGER.warn("试炼代次存档没有可读代次，按 0 代继续");
        }
        if (stored < 0) {
            LOGGER.warn("试炼代次 {} 无效，已按 0 代继续", stored);
            stored = 0;
        }
        return new TrainingDummyGeneration(stored);
    }

    public int current() {
        return this.generation;
    }

    public int advance() {
        if (this.generation == Integer.MAX_VALUE) {
            throw new IllegalStateException("试炼代次已到上限");
        }
        this.generation++;
        this.setDirty();
        return this.generation;
    }

    /** 无标签按第 0 代；已写下的代次必须与当前代次相同。 */
    public boolean accepts(@Nullable CompoundTag entityTag) {
        int born = entityTag != null && entityTag.contains(ENTITY_TAG, Tag.TAG_INT)
                ? entityTag.getInt(ENTITY_TAG) : 0;
        return born == this.generation;
    }

    static boolean hasExplicitGeneration(@Nullable CompoundTag entityTag) {
        return entityTag != null && entityTag.contains(ENTITY_TAG, Tag.TAG_INT);
    }

    void remember(TrainingDummyEntity target) {
        if (target == null || this.find(target) != null) {
            return;
        }
        this.admitted.add(new WeakReference<>(target));
    }

    void forget(TrainingDummyEntity target) {
        Iterator<WeakReference<TrainingDummyEntity>> iterator = this.admitted.iterator();
        while (iterator.hasNext()) {
            TrainingDummyEntity current = iterator.next().get();
            if (current == null || current == target) {
                iterator.remove();
            }
        }
    }

    /** 只返回仍在本服管理器里的实例。隐藏区块不再追踪时也保留。 */
    List<TrainingDummyEntity> snapshot(MinecraftServer server) {
        List<TrainingDummyEntity> found = new ArrayList<>();
        Iterator<WeakReference<TrainingDummyEntity>> iterator = this.admitted.iterator();
        while (iterator.hasNext()) {
            TrainingDummyEntity target = iterator.next().get();
            if (target == null || target.getRemovalReason() != null || !sameServer(target, server)) {
                iterator.remove();
                continue;
            }
            found.add(target);
        }
        return found;
    }

    private TrainingDummyEntity find(TrainingDummyEntity target) {
        Iterator<WeakReference<TrainingDummyEntity>> iterator = this.admitted.iterator();
        while (iterator.hasNext()) {
            TrainingDummyEntity current = iterator.next().get();
            if (current == null) {
                iterator.remove();
                continue;
            }
            if (current == target) {
                return current;
            }
        }
        return null;
    }

    private static boolean sameServer(TrainingDummyEntity target, MinecraftServer server) {
        return target.level() instanceof ServerLevel level && level.getServer() == server;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt(TAG_GENERATION, this.generation);
        return tag;
    }
}
