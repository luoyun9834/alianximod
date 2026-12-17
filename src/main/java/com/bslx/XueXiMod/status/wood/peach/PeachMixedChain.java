package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.network.ChainAdmission;
import com.bslx.XueXiMod.gui.RetiredAssembly;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueAccess;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 玩家持久保存的 16 槽混合链。只在灼灼桃花生效时由右键读取。 */
public final class PeachMixedChain {
    public static final int SLOTS = 16;
    private static final String ROOT = "xueximod_peach_mixed_chain";

    private PeachMixedChain() {
    }

    public static Skill read(ServerPlayer player) {
        if (player == null) {
            return null;
        }
        return executable(player.getPersistentData().getCompound(ROOT));
    }

    /** 界面回填用的完整原槽。退役石可见，但不会进入施法。 */
    public static Skill visible(CompoundTag root) {
        if (!uniqueSlots(root)) {
            return null;
        }
        return readEntries(root, false);
    }

    /** 从已保存的混合链取出可执行术式。退役主动不进入施法，原存档不动。 */
    public static Skill executable(CompoundTag root) {
        return readEntries(root, true);
    }

    public static boolean hasRetired(CompoundTag root) {
        Skill visible = visible(root);
        if (visible == null) {
            return false;
        }
        for (Technique technique : visible.getTechniques()) {
            if (RetiredAssembly.retired(technique)) {
                return true;
            }
        }
        return false;
    }

    /** 看原始条目，不要求槽位唯一。重复或非法槽也算还留着退役石。 */
    public static boolean storedRetired(CompoundTag root) {
        if (root == null) {
            return false;
        }
        ListTag list = root.getList("Entries", Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            if (RetiredAssembly.retired(list.getCompound(index).getString("Id"))) {
                return true;
            }
        }
        return false;
    }

    /** 存档槽位能唯一对应时，才允许界面安全取回。 */
    public static RetiredAssembly.Retrieval retrieval(CompoundTag root) {
        if (root == null) {
            return null;
        }
        return RetiredAssembly.unique(root.getList("Entries", Tag.TAG_COMPOUND), SLOTS);
    }

    /** 已确认放进背包或收纳后，只删这一颗，其余 NBT 原样保留。 */
    public static boolean removeStored(ServerPlayer player, int source) {
        if (player == null) {
            return false;
        }
        CompoundTag root = player.getPersistentData().getCompound(ROOT);
        ListTag stored = root.getList("Entries", Tag.TAG_COMPOUND);
        ListTag next = RetiredAssembly.withoutIndex(stored, source);
        if (next == null) {
            return false;
        }
        CompoundTag replacement = root.copy();
        replacement.put("Entries", next);
        player.getPersistentData().put(ROOT, replacement);
        return true;
    }

    private static Skill readEntries(CompoundTag root, boolean executableOnly) {
        if (root == null) {
            return null;
        }
        ListTag list = root.getList("Entries", Tag.TAG_COMPOUND);
        List<Technique> techniques = new ArrayList<>();
        List<ShuAttribute> embryos = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        for (int index = 0; index < list.size() && techniques.size() < SLOTS; index++) {
            CompoundTag entry = list.getCompound(index);
            Technique technique = TechniqueManager.getById(entry.getString("Id"));
            int slot = entry.getInt("Slot");
            if (!admits(technique) || slot < 0 || slot >= SLOTS) {
                if (executableOnly || technique == null || admits(technique) || slot < 0 || slot >= SLOTS) {
                    continue;
                }
            }
            techniques.add(technique);
            embryos.add(ShuAttribute.fromId(entry.getString("Embryo")));
            slots.add(slot);
        }
        if (techniques.isEmpty()) {
            return null;
        }
        Skill skill = new Skill("灼灼混合", SkillType.SWORD, techniques, embryos, slots);
        skill.routeBySegment();
        return skill;
    }

    private static boolean uniqueSlots(CompoundTag root) {
        if (root == null) {
            return false;
        }
        ListTag list = root.getList("Entries", Tag.TAG_COMPOUND);
        Set<Integer> seen = new HashSet<>();
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            if (!entry.contains("Slot", Tag.TAG_INT) || !seen.add(entry.getInt("Slot"))) {
                return false;
            }
        }
        return true;
    }

    public static boolean admits(Technique technique) {
        return technique != null && TechniqueAccess.allowsPlayerUse(technique);
    }

    /** 新链仍拒绝退役主动；通过后把没被占用的旧退役条目原样留在存档里。 */
    public static ListTag entriesKeepingRetired(ListTag stored, List<Technique> techniques, List<ShuAttribute> embryos,
                                                List<Integer> slots) {
        if (!chainShape(techniques, slots)) {
            return null;
        }
        ListTag list = entries(techniques, embryos, slots);
        retainRetired(list, stored, slots);
        return list;
    }

    public static boolean write(ServerPlayer player, List<Technique> techniques, List<ShuAttribute> embryos,
                                List<Integer> slots) {
        if (player == null || !chainShape(techniques, slots)) {
            return false;
        }
        if (ChainAdmission.refusal(techniques) != null) {
            return false;
        }
        PlayerShuData learned = PlayerShuData.get(player);
        int cost = 0;
        for (Technique technique : techniques) {
            if (!learned.hasLearned(technique.getId()) || !learned.isUnlocked(technique)) {
                return false;
            }
            cost += technique.assemblyCost();
        }
        int capacity = 10 + (Math.max(learned.getSwordLevel(), 1) - 1) * 5;
        if (cost > capacity) {
            return false;
        }
        ListTag stored = player.getPersistentData().getCompound(ROOT).getList("Entries", Tag.TAG_COMPOUND).copy();
        ListTag list = entriesKeepingRetired(stored, techniques, embryos, slots);
        if (list == null) {
            return false;
        }
        CompoundTag root = new CompoundTag();
        root.put("Entries", list);
        player.getPersistentData().put(ROOT, root);
        return true;
    }

    private static boolean chainShape(List<Technique> techniques, List<Integer> slots) {
        if (techniques == null || slots == null || techniques.size() > SLOTS || slots.size() != techniques.size()) {
            return false;
        }
        Set<Integer> seen = new HashSet<>();
        for (int index = 0; index < techniques.size(); index++) {
            Integer slot = slots.get(index);
            if (!admits(techniques.get(index)) || slot == null || slot < 0 || slot >= SLOTS || !seen.add(slot)) {
                return false;
            }
        }
        return true;
    }

    private static ListTag entries(List<Technique> techniques, List<ShuAttribute> embryos, List<Integer> slots) {
        ListTag list = new ListTag();
        for (int index = 0; index < techniques.size(); index++) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Id", techniques.get(index).getId());
            entry.putInt("Slot", slots.get(index));
            ShuAttribute embryo = embryos != null && index < embryos.size() ? embryos.get(index) : ShuAttribute.NONE;
            if (embryo != null && embryo != ShuAttribute.NONE) {
                entry.putString("Embryo", embryo.getId());
            }
            list.add(entry);
        }
        return list;
    }

    private static void retainRetired(ListTag destination, ListTag stored, List<Integer> occupied) {
        if (stored == null) {
            return;
        }
        Set<Integer> taken = new HashSet<>();
        if (occupied != null) {
            taken.addAll(occupied);
        }
        for (int index = 0; index < stored.size(); index++) {
            CompoundTag entry = stored.getCompound(index);
            Technique technique = TechniqueManager.getById(entry.getString("Id"));
            if (technique == null || admits(technique)) {
                continue;
            }
            int slot = entry.getInt("Slot");
            if (slot >= 0 && slot < SLOTS && taken.contains(slot)) {
                continue;
            }
            destination.add(entry.copy());
        }
    }
}
