package com.bslx.XueXiMod.worldinteraction;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * 按维度保存本模组真实造出的水源坐标。只持久化水源，不保存湿痕和浅洼。
 */
public final class ProducedWaterLedger {
    public static final String STORAGE = "xueximod_produced_water";
    private static final Map<ResourceKey<Level>, Integer> CURSORS = new HashMap<>();

    private ProducedWaterLedger() {
    }

    public static boolean contains(ServerLevel level, BlockPos waterCell) {
        return level != null && waterCell != null && data(level).contains(waterCell.asLong());
    }

    public static boolean canReserve(ServerLevel level) {
        if (level == null) {
            return false;
        }
        Ledger ledger = data(level);
        if (WaterAccumulation.producedNeedsReclaim(ledger.size())) {
            ledger.reclaim(level, WaterAccumulation.REAP_LIMIT);
        }
        return WaterAccumulation.admitProduced(ledger.size());
    }

    public static boolean mark(ServerLevel level, BlockPos waterCell) {
        if (level == null || waterCell == null) {
            return false;
        }
        Ledger ledger = data(level);
        if (WaterAccumulation.producedNeedsReclaim(ledger.size())) {
            ledger.reclaim(level, WaterAccumulation.REAP_LIMIT);
        }
        long key = waterCell.asLong();
        if (ledger.contains(key)) {
            return true;
        }
        if (!WaterAccumulation.admitProduced(ledger.size())) {
            return false;
        }
        ledger.add(key);
        return true;
    }

    public static void unmark(ServerLevel level, BlockPos waterCell) {
        if (level == null || waterCell == null) {
            return;
        }
        data(level).remove(waterCell.asLong());
    }

    public static int size(ServerLevel level) {
        return level == null ? 0 : data(level).size();
    }

    /** 只在接近上限时由写入方调用。返回这一轮确认失效并释放的已加载坐标。 */
    public static long[] reclaimLoaded(ServerLevel level, int limit) {
        if (level == null) {
            return new long[0];
        }
        Ledger ledger = data(level);
        if (!WaterAccumulation.producedNeedsReclaim(ledger.size())) {
            return new long[0];
        }
        return ledger.reclaim(level, limit);
    }

    public static void forgetRotation(ResourceKey<Level> dimension) {
        if (dimension != null) {
            CURSORS.remove(dimension);
        }
    }

    public static void clearRotation() {
        CURSORS.clear();
    }

    private static Ledger data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Ledger::load, Ledger::fresh, STORAGE);
    }

    static final class Ledger extends SavedData {
        private final LinkedHashSet<Long> cells = new LinkedHashSet<>();

        static Ledger fresh() {
            return new Ledger();
        }

        static Ledger load(CompoundTag tag) {
            Ledger ledger = new Ledger();
            ListTag list = tag.getList("cells", Tag.TAG_COMPOUND);
            for (int index = 0; index < list.size() && ledger.cells.size() < WaterAccumulation.PRODUCED_CAP; index++) {
                CompoundTag cell = list.getCompound(index);
                ledger.cells.add(BlockPos.asLong(cell.getInt("x"), cell.getInt("y"), cell.getInt("z")));
            }
            return ledger;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (Long packed : cells) {
                BlockPos cell = BlockPos.of(packed);
                CompoundTag saved = new CompoundTag();
                saved.putInt("x", cell.getX());
                saved.putInt("y", cell.getY());
                saved.putInt("z", cell.getZ());
                list.add(saved);
            }
            tag.put("cells", list);
            return tag;
        }

        boolean contains(long key) {
            return cells.contains(key);
        }

        int size() {
            return cells.size();
        }

        void add(long key) {
            if (cells.add(key)) {
                setDirty();
            }
        }

        void remove(long key) {
            if (cells.remove(key)) {
                setDirty();
            }
        }

        long[] reclaim(ServerLevel level, int limit) {
            int cap = limit > 0 ? limit : WaterAccumulation.REAP_LIMIT;
            if (cells.isEmpty() || cap <= 0) {
                return new long[0];
            }
            Long[] packed = cells.toArray(Long[]::new);
            int start = Math.floorMod(CURSORS.getOrDefault(level.dimension(), 0), packed.length);
            long[] removed = new long[Math.min(cap, packed.length)];
            int count = 0;
            int seen = 0;
            while (seen < cap && seen < packed.length) {
                long key = packed[(start + seen) % packed.length];
                seen++;
                BlockPos cell = BlockPos.of(key);
                boolean loaded = WorldWater.loaded(level, cell);
                boolean source = loaded
                        && level.getFluidState(cell).isSource()
                        && level.getFluidState(cell).is(FluidTags.WATER);
                if (!WaterAccumulation.retainProduced(loaded, source)) {
                    cells.remove(key);
                    removed[count++] = key;
                }
            }
            if (count > 0) {
                setDirty();
            }
            if (!cells.isEmpty()) {
                CURSORS.put(level.dimension(), Math.floorMod(start + seen, cells.size()));
            } else {
                CURSORS.remove(level.dimension());
            }
            if (count == removed.length) {
                return removed;
            }
            long[] trimmed = new long[count];
            System.arraycopy(removed, 0, trimmed, 0, count);
            return trimmed;
        }
    }
}
