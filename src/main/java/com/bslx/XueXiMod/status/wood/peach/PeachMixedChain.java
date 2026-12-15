package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.network.ChainAdmission;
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
        CompoundTag root = player.getPersistentData().getCompound(ROOT);
        ListTag list = root.getList("Entries", Tag.TAG_COMPOUND);
        List<Technique> techniques = new ArrayList<>();
        List<ShuAttribute> embryos = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        for (int index = 0; index < list.size() && techniques.size() < SLOTS; index++) {
            CompoundTag entry = list.getCompound(index);
            Technique technique = TechniqueManager.getById(entry.getString("Id"));
            int slot = entry.getInt("Slot");
            if (technique == null || slot < 0 || slot >= SLOTS) {
                continue;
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

    public static boolean write(ServerPlayer player, List<Technique> techniques, List<ShuAttribute> embryos,
                                List<Integer> slots) {
        if (player == null || techniques == null || slots == null || techniques.size() > SLOTS
                || slots.size() != techniques.size()) {
            return false;
        }
        Set<Integer> seen = new HashSet<>();
        for (int index = 0; index < techniques.size(); index++) {
            Integer slot = slots.get(index);
            if (techniques.get(index) == null || slot == null || slot < 0 || slot >= SLOTS || !seen.add(slot)) {
                return false;
            }
        }
        if (ChainAdmission.refusal(techniques) != null) {
            return false;
        }
        PlayerShuData learned = PlayerShuData.get(player);
        int cost = 0;
        for (Technique technique : techniques) {
            if (technique == null || !TechniqueAccess.allowsPlayerUse(technique)
                    || !learned.hasLearned(technique.getId()) || !learned.isUnlocked(technique)) {
                return false;
            }
            cost += technique.assemblyCost();
        }
        int capacity = 10 + (Math.max(learned.getSwordLevel(), 1) - 1) * 5;
        if (cost > capacity) {
            return false;
        }
        ListTag list = new ListTag();
        for (int index = 0; index < techniques.size(); index++) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Id", techniques.get(index).getId());
            entry.putInt("Slot", slots.get(index));
            ShuAttribute embryo = index < embryos.size() ? embryos.get(index) : ShuAttribute.NONE;
            if (embryo != null && embryo != ShuAttribute.NONE) {
                entry.putString("Embryo", embryo.getId());
            }
            list.add(entry);
        }
        CompoundTag root = new CompoundTag();
        root.put("Entries", list);
        player.getPersistentData().put(ROOT, root);
        return true;
    }
}
