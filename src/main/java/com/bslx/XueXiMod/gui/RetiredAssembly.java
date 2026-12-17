package com.bslx.XueXiMod.gui;

import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueAccess;
import com.bslx.XueXiMod.shu.TechniqueManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** 旧装配里的退役主动只允许按原槽逐颗取回。取回前冻结相关链的其他写入。 */
public final class RetiredAssembly {
    public static final String RETRIEVE_FIRST = "gui.xueximod.assembly.retrieve_first";
    public static final String NO_ROOM = "gui.xueximod.assembly.no_room";

    public record Stone(String id, ShuAttribute embryo) {
        public Stone {
            embryo = embryo == null ? ShuAttribute.NONE : embryo;
        }
    }

    public record Retrieval(ListTag stored, Map<Integer, Integer> sources) {
        public Retrieval {
            stored = stored == null ? new ListTag() : stored;
            sources = Map.copyOf(sources == null ? Map.of() : sources);
        }

        public int source(int slot) {
            return sources.getOrDefault(slot, -1);
        }
    }

    private RetiredAssembly() {
    }

    public static boolean retired(String techniqueId) {
        Technique technique = TechniqueManager.getById(techniqueId);
        return technique != null && !TechniqueAccess.allowsPlayerUse(technique);
    }

    public static boolean retired(Technique technique) {
        return technique != null && !TechniqueAccess.allowsPlayerUse(technique);
    }

    /** 同一槽重复或槽位非法时整份不可安全对应，不改原列表。 */
    public static Retrieval unique(ListTag stored, int slotCount) {
        return unique(stored, slotCount, "Slot");
    }

    /** 按指定整数键核对槽。缺键、重复、越界或非整数槽都不能安全对应。 */
    public static Retrieval unique(ListTag stored, int slotCount, String slotKey) {
        if (stored == null || slotCount <= 0) {
            return null;
        }
        Map<Integer, Integer> sources = new HashMap<>();
        for (int index = 0; index < stored.size(); index++) {
            Tag raw = stored.get(index);
            if (!(raw instanceof CompoundTag entry) || !entry.contains("Id", Tag.TAG_STRING)) {
                return null;
            }
            if (slotKey == null || !entry.contains(slotKey, Tag.TAG_INT)) {
                return null;
            }
            int slot = entry.getInt(slotKey);
            if (slot < 0 || slot >= slotCount || sources.put(slot, index) != null) {
                return null;
            }
        }
        return new Retrieval(stored, sources);
    }

    /** 全份使用同一种整数槽。类型不一致、混用两种槽或缺槽都拒绝。 */
    public static Retrieval matching(ListTag stored, int slotCount, String... slotKeys) {
        if (stored == null || slotKeys == null || slotKeys.length == 0) {
            return null;
        }
        String selected = null;
        for (int index = 0; index < stored.size(); index++) {
            Tag raw = stored.get(index);
            if (!(raw instanceof CompoundTag entry)) {
                return null;
            }
            String found = null;
            for (String slotKey : slotKeys) {
                if (slotKey != null && entry.contains(slotKey)) {
                    if (found != null || !entry.contains(slotKey, Tag.TAG_INT)) {
                        return null;
                    }
                    found = slotKey;
                }
            }
            if (found == null) {
                if (selected != null) {
                    return null;
                }
                continue;
            }
            if (selected != null && !selected.equals(found)) {
                return null;
            }
            selected = found;
        }
        if (selected != null) {
            for (int index = 0; index < stored.size(); index++) {
                CompoundTag entry = stored.getCompound(index);
                if (!entry.contains(selected, Tag.TAG_INT)) {
                    return null;
                }
            }
        }
        return selected == null ? packed(stored, slotCount) : unique(stored, slotCount, selected);
    }

    /**
     * 准备删除后的列表，不改原列表。无格号时先固化当前界面对应的槽，已有显式槽保持原值。
     * 重复、越界、类型非法或界面和存档对不上时返回 null。
     */
    public static ListTag prepareRemoval(ListTag stored, int slotCount, int gearSlot, Stone shown,
                                         List<Stone> visible, String stampKey, String... slotKeys) {
        if (stored == null || shown == null || visible == null || gearSlot < 0 || gearSlot >= visible.size()) {
            return null;
        }
        Stone displayed = visible.get(gearSlot);
        if (displayed == null || !shown.id().equals(displayed.id()) || shown.embryo() != displayed.embryo()) {
            return null;
        }
        Retrieval retrieval = matching(stored, slotCount, slotKeys);
        int source = removableIndex(retrieval, gearSlot, shown);
        if (retrieval == null || source < 0) {
            return null;
        }
        List<Stone> remaining = new ArrayList<>(visible);
        remaining.set(gearSlot, null);
        if (!onlyRemoves(retrieval, remaining, gearSlot)) {
            return null;
        }
        boolean explicit = false;
        for (int index = 0; index < stored.size(); index++) {
            CompoundTag entry = stored.getCompound(index);
            for (String slotKey : slotKeys) {
                if (slotKey != null && entry.contains(slotKey)) {
                    explicit = true;
                    break;
                }
            }
        }
        ListTag normalized = new ListTag();
        for (int index = 0; index < stored.size(); index++) {
            CompoundTag entry = stored.getCompound(index).copy();
            if (!explicit) {
                int slot = slotOf(retrieval, index);
                if (stampKey == null || slot < 0) {
                    return null;
                }
                entry.putInt(stampKey, slot);
            }
            normalized.add(entry);
        }
        return withoutIndex(normalized, source);
    }

    public static CompoundTag withTechniques(CompoundTag original, ListTag techniques) {
        if (original == null || techniques == null) {
            return null;
        }
        CompoundTag saved = original.copy();
        saved.put("Techniques", techniques.copy());
        return saved;
    }

    /** 与装配菜单相同的空位判断。满格或不能合并时不写入、不发放。 */
    public static boolean canReceive(List<ItemStack> slots, ItemStack moving) {
        if (slots == null || moving == null || moving.isEmpty()) {
            return false;
        }
        int needed = moving.getCount();
        for (ItemStack existing : slots) {
            if (existing == null || existing.isEmpty()) {
                needed -= moving.getMaxStackSize();
            } else if (ItemStack.isSameItemSameTags(existing, moving)) {
                needed -= existing.getMaxStackSize() - existing.getCount();
            }
            if (needed <= 0) {
                return true;
            }
        }
        return false;
    }

    /** 先写存档，再发放。任一步失败都回滚，不会只发出物品。 */
    public static boolean commit(ListTag prepared, boolean room, BooleanSupplier write, BooleanSupplier deliver,
                                 Runnable rollback) {
        if (prepared == null || !room || write == null || deliver == null || rollback == null) {
            return false;
        }
        if (!write.getAsBoolean() || !deliver.getAsBoolean()) {
            rollback.run();
            return false;
        }
        return true;
    }

    private static int slotOf(Retrieval retrieval, int source) {
        for (Map.Entry<Integer, Integer> entry : retrieval.sources().entrySet()) {
            if (entry.getValue() == source) {
                return entry.getKey();
            }
        }
        return -1;
    }

    /** 旧列表没有格号时，按当前下标临时对应。缺一条或出现显式格号都不能混用。 */
    public static Retrieval packed(ListTag stored, int slotCount) {
        if (stored == null || slotCount <= 0 || stored.size() > slotCount) {
            return null;
        }
        Map<Integer, Integer> sources = new HashMap<>();
        for (int index = 0; index < stored.size(); index++) {
            Tag raw = stored.get(index);
            if (!(raw instanceof CompoundTag entry) || !entry.contains("Id", Tag.TAG_STRING)
                    || entry.contains("Slot") || entry.contains("AssemblySlot")) {
                return null;
            }
            sources.put(index, index);
        }
        return new Retrieval(stored, sources);
    }

    /** 只有这一格是唯一对应的退役主动时才返回源下标。 */
    public static int removableIndex(Retrieval retrieval, int slot, Stone shown) {
        if (retrieval == null || shown == null || !retired(shown.id())) {
            return -1;
        }
        int source = retrieval.source(slot);
        if (source < 0 || source >= retrieval.stored().size()) {
            return -1;
        }
        CompoundTag entry = retrieval.stored().getCompound(source);
        ShuAttribute embryo = ShuAttribute.fromId(entry.getString("Embryo"));
        if (!shown.id().equals(entry.getString("Id")) || shown.embryo() != embryo) {
            return -1;
        }
        return source;
    }

    public static boolean containsRetired(List<Stone> visible) {
        if (visible == null) {
            return false;
        }
        for (Stone stone : visible) {
            if (stone != null && retired(stone.id())) {
                return true;
            }
        }
        return false;
    }

    /** 只删除已核验的那一颗。重复、非法槽和其余条目全部原样保留。 */
    public static ListTag withoutIndex(ListTag stored, int source) {
        if (stored == null || source < 0 || source >= stored.size()) {
            return null;
        }
        ListTag result = new ListTag();
        for (int index = 0; index < stored.size(); index++) {
            if (index != source) {
                result.add(stored.get(index).copy());
            }
        }
        return result;
    }

    /** 可见格与存档一一对应，且只少了指定退役石，才算安全取回。 */
    public static boolean onlyRemoves(Retrieval retrieval, List<Stone> visible, int removedSlot) {
        if (retrieval == null || visible == null || retrieval.source(removedSlot) < 0) {
            return false;
        }
        Set<Integer> seen = new HashSet<>();
        for (int index = 0; index < visible.size(); index++) {
            Stone stone = visible.get(index);
            if (stone == null) {
                continue;
            }
            int source = retrieval.source(index);
            if (source < 0 || !seen.add(source)) {
                return false;
            }
            CompoundTag entry = retrieval.stored().getCompound(source);
            if (!stone.id().equals(entry.getString("Id"))
                    || stone.embryo() != ShuAttribute.fromId(entry.getString("Embryo"))) {
                return false;
            }
        }
        for (int slot : retrieval.sources().keySet()) {
            if (slot != removedSlot && !seen.contains(retrieval.source(slot))) {
                return false;
            }
        }
        return true;
    }

    public static List<Stone> stones(List<String> ids, List<ShuAttribute> embryos) {
        List<Stone> stones = new ArrayList<>();
        if (ids == null) {
            return stones;
        }
        for (int index = 0; index < ids.size(); index++) {
            ShuAttribute embryo = embryos != null && index < embryos.size() ? embryos.get(index) : ShuAttribute.NONE;
            stones.add(new Stone(ids.get(index), embryo));
        }
        return stones;
    }
}
