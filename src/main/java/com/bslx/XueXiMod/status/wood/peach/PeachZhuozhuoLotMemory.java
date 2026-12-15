package com.bslx.XueXiMod.status.wood.peach;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 已发布桃花份的视觉元数据。账本仍是份是否存在的权威。 */
public final class PeachZhuozhuoLotMemory extends SavedData {
    public static final String STORAGE_ID = "xueximod_peach_zhuozhuo_lots";
    private static final String LOTS = "lots";

    private final Map<UUID, Mark> marks = new LinkedHashMap<>();

    private PeachZhuozhuoLotMemory() {
    }

    public static PeachZhuozhuoLotMemory get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                PeachZhuozhuoLotMemory::load, PeachZhuozhuoLotMemory::new, STORAGE_ID);
    }

    public static PeachZhuozhuoLotMemory load(CompoundTag tag) {
        PeachZhuozhuoLotMemory memory = new PeachZhuozhuoLotMemory();
        ListTag lots = tag.getList(LOTS, Tag.TAG_COMPOUND);
        for (int index = 0; index < lots.size(); index++) {
            CompoundTag entry = lots.getCompound(index);
            if (!entry.hasUUID("fragment")) {
                continue;
            }
            int lotIndex = entry.getInt("lot");
            double halfX = entry.getDouble("halfX");
            double halfZ = entry.getDouble("halfZ");
            double normalX = entry.getDouble("nx");
            double normalY = entry.contains("ny") ? entry.getDouble("ny") : 1.0d;
            double normalZ = entry.getDouble("nz");
            if (lotIndex < 0 || lotIndex > 7 || !Double.isFinite(halfX) || !Double.isFinite(halfZ)
                    || halfX < 0.0d || halfZ < 0.0d || halfX > 512.0d || halfZ > 512.0d
                    || !Double.isFinite(normalX) || !Double.isFinite(normalY) || !Double.isFinite(normalZ)) {
                continue;
            }
            memory.marks.put(entry.getUUID("fragment"),
                    new Mark(lotIndex, halfX, halfZ, normalX, normalY, normalZ));
        }
        return memory;
    }

    public void remember(UUID fragmentId, int lotIndex, double halfX, double halfZ,
                         double normalX, double normalY, double normalZ) {
        if (fragmentId == null) {
            return;
        }
        Mark mark = new Mark(Math.max(0, Math.min(7, lotIndex)), finiteHalf(halfX), finiteHalf(halfZ),
                normalX, normalY, normalZ);
        Mark previous = this.marks.put(fragmentId, mark);
        if (!mark.equals(previous)) {
            setDirty();
        }
    }

    public void forget(UUID fragmentId) {
        if (fragmentId != null && this.marks.remove(fragmentId) != null) {
            setDirty();
        }
    }

    public Mark mark(UUID fragmentId) {
        return fragmentId == null ? null : this.marks.get(fragmentId);
    }

    /** 丢掉账本里已经不存在的份，避免下次把消费过的视觉补回来。 */
    public void retain(Set<UUID> alive) {
        if (this.marks.keySet().retainAll(alive)) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag lots = new ListTag();
        for (Map.Entry<UUID, Mark> entry : this.marks.entrySet()) {
            Mark mark = entry.getValue();
            CompoundTag saved = new CompoundTag();
            saved.putUUID("fragment", entry.getKey());
            saved.putInt("lot", mark.lotIndex);
            saved.putDouble("halfX", mark.halfX);
            saved.putDouble("halfZ", mark.halfZ);
            saved.putDouble("nx", mark.normalX);
            saved.putDouble("ny", mark.normalY);
            saved.putDouble("nz", mark.normalZ);
            lots.add(saved);
        }
        tag.put(LOTS, lots);
        return tag;
    }

    private static double finiteHalf(double value) {
        if (!Double.isFinite(value) || value <= 0.0d) {
            return 0.0d;
        }
        return Math.min(512.0d, value);
    }

    public record Mark(int lotIndex, double halfX, double halfZ, double normalX, double normalY, double normalZ) {
    }
}
