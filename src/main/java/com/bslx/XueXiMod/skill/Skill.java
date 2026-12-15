package com.bslx.XueXiMod.skill;

import com.bslx.XueXiMod.shu.ElementReaction;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.balance.BalanceDisplay;
import com.bslx.XueXiMod.shu.TechniqueManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * 技 - 术的组合体
 * 由玩家在技法撰写台自行组合命名
 */
public class Skill {
    public static final int CHAIN_LIMIT = 12;
    private String name;                   // 自定义名称
    private final SkillType type;          // 技类型
    private final List<Technique> techniques; // 组成的术列表
    private final List<ShuAttribute> embryos; // 每个术刻印时的原胚属性
    private final List<Integer> assemblySlots; // 保存时的原始格，空表示按压缩顺序
    private boolean segmentRouting;

    public Skill(String name, SkillType type, List<Technique> techniques) {
        this(name, type, techniques, new ArrayList<>());
    }

    public Skill(String name, SkillType type, List<Technique> techniques, List<ShuAttribute> embryos) {
        this(name, type, techniques, embryos, List.of());
    }

    public Skill(String name, SkillType type, List<Technique> techniques, List<ShuAttribute> embryos,
                 List<Integer> assemblySlots) {
        this(name, type, techniques, embryos, assemblySlots, false);
    }

    public Skill(String name, SkillType type, List<Technique> techniques, List<ShuAttribute> embryos,
                 List<Integer> assemblySlots, boolean segmentRouting) {
        this.name = name;
        this.type = type;
        this.segmentRouting = segmentRouting;
        this.techniques = new ArrayList<>(techniques);
        this.embryos = new ArrayList<>();
        for (int slotIndex = 0; slotIndex < this.techniques.size(); slotIndex++) {
            ShuAttribute embryo = (embryos != null && slotIndex < embryos.size()) ? embryos.get(slotIndex) : null;
            this.embryos.add(embryo != null ? embryo : ShuAttribute.NONE);
        }
        this.assemblySlots = new ArrayList<>();
        if (assemblySlots != null && assemblySlots.size() == this.techniques.size()) {
            for (int slotIndex = 0; slotIndex < assemblySlots.size(); slotIndex++) {
                Integer sourceSlot = assemblySlots.get(slotIndex);
                this.assemblySlots.add(sourceSlot == null || sourceSlot < 0 ? slotIndex : sourceSlot);
            }
        }
    }

    public Skill withSegmentRouting(boolean segmentRouting) {
        return new Skill(name, type, techniques, embryos, assemblySlots, segmentRouting);
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public SkillType getType() { return type; }
    public List<Technique> getTechniques() { return techniques; }

    /** 16 槽混合链按每一段自己的剑术或法术处理，不把整链收成一种。 */
    public void routeBySegment() {
        this.segmentRouting = true;
    }

    public boolean routesBySegment() {
        return segmentRouting;
    }

    public boolean insertsSwordBranch(Technique technique) {
        if (segmentRouting) {
            return technique != null && technique.getType() == com.bslx.XueXiMod.shu.TechniqueType.SWORD;
        }
        return type == SkillType.SWORD;
    }

    public boolean gathersMagic(Technique technique) {
        if (segmentRouting) {
            return technique != null && technique.getType() == com.bslx.XueXiMod.shu.TechniqueType.MAGIC;
        }
        return type == SkillType.MAGIC;
    }

    public ShuAttribute getEmbryo(int index) {
        if (index < 0 || index >= embryos.size()) return ShuAttribute.NONE;
        return embryos.get(index);
    }

    public List<ShuAttribute> getEmbryos() { return embryos; }

    /** 保存时的原始装配格。旧存档没有这一列时按压缩后的顺序。 */
    public int assemblySlot(int index) {
        if (index < 0 || index >= techniques.size()) {
            return -1;
        }
        if (index >= assemblySlots.size()) {
            return index;
        }
        return assemblySlots.get(index);
    }

    public List<Integer> assemblySlots() {
        if (assemblySlots.size() == techniques.size()) {
            return List.copyOf(assemblySlots);
        }
        List<Integer> packedSlots = new ArrayList<>();
        for (int slotIndex = 0; slotIndex < techniques.size(); slotIndex++) {
            packedSlots.add(slotIndex);
        }
        return packedSlots;
    }

    /**
     * 计算技的总基础伤害（所有术的伤害之和）
     */
    public float getTotalBaseDamage() {
        float total = 0;
        for (Technique technique : techniques) {
            total += technique.getBaseDamage();
        }
        return total;
    }

    /**
     * 计算技的总基础冷却（取最长冷却）
     */
    public int getTotalBaseCooldown() {
        int upperBound = 0;
        for (int slotIndex = 0; slotIndex < techniques.size(); slotIndex++) {
            Technique technique = techniques.get(slotIndex);
            double multiplier = ElementReaction.of(getEmbryo(slotIndex), technique.getAttribute()).cooldownMultiplier();
            int cooldown = (int) Math.round(technique.getBaseCooldown() * multiplier);
            upperBound = Math.max(upperBound, cooldown);
        }
        return upperBound;
    }

    /** 说明用的当前伤害合计。结构合计仍是 {@link #getTotalBaseDamage()}。 */
    public float displayedTotalDamage() {
        float total = 0f;
        for (Technique technique : techniques) {
            total += BalanceDisplay.shownStructuralDamage(technique.getId(), technique.getBaseDamage());
        }
        return total;
    }

    /** 说明用的当前冷却。先取已生效基础冷却，再乘原来的反应倍率。 */
    public int displayedTotalCooldown() {
        int upperBound = 0;
        for (int slotIndex = 0; slotIndex < techniques.size(); slotIndex++) {
            Technique technique = techniques.get(slotIndex);
            double reactionScale = ElementReaction.of(getEmbryo(slotIndex), technique.getAttribute()).cooldownMultiplier();
            int configured = BalanceDisplay.cooldown(technique.getId(), technique.getBaseCooldown());
            int cooled = (int) Math.round(configured * reactionScale);
            upperBound = Math.max(upperBound, cooled);
        }
        return upperBound;
    }

    /**
     * 将技序列化为NBT
     */
    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", name);
        tag.putString("Type", type.name());

        ListTag techList = new ListTag();
        for (int slotIndex = 0; slotIndex < techniques.size(); slotIndex++) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Id", techniques.get(slotIndex).getId());
            ShuAttribute embryo = embryos.get(slotIndex);
            if (embryo != ShuAttribute.NONE) {
                entry.putString("Embryo", embryo.getId());
            }
            if (assemblySlots.size() == techniques.size()) {
                entry.putInt("AssemblySlot", assemblySlots.get(slotIndex));
            }
            techList.add(entry);
        }
        tag.put("Techniques", techList);
        return tag;
    }

    /**
     * 从NBT反序列化技
     */
    public static Skill fromNbt(CompoundTag tag) {
        if (tag == null) return null;

        String typeName = tag.getString("Type");
        if (typeName.isEmpty()) return null;
        SkillType type;
        if ("SWORD".equals(typeName)) {
            type = SkillType.SWORD;
        } else if ("MAGIC".equals(typeName)) {
            type = SkillType.MAGIC;
        } else {
            return null;
        }

        String name = tag.getString("Name");

        List<Technique> techs = new ArrayList<>();
        List<ShuAttribute> embryos = new ArrayList<>();
        List<Integer> assemblySlots = new ArrayList<>();
        boolean slotsComplete = true;
        Tag raw = tag.get("Techniques");
        if (raw instanceof ListTag techList) {
            for (int slotIndex = 0; slotIndex < techList.size(); slotIndex++) {
                Tag element = techList.get(slotIndex);
                if (element instanceof StringTag text) {
                    Technique technique = TechniqueManager.getById(text.getAsString());
                    if (technique != null) {
                        techs.add(technique);
                        embryos.add(ShuAttribute.NONE);
                        slotsComplete = false;
                    }
                } else if (element instanceof CompoundTag entry) {
                    Technique technique = TechniqueManager.getById(entry.getString("Id"));
                    if (technique != null) {
                        techs.add(technique);
                        ShuAttribute embryo = entry.contains("Embryo")
                                ? ShuAttribute.fromId(entry.getString("Embryo"))
                                : ShuAttribute.NONE;
                        embryos.add(embryo);
                        if (entry.contains("AssemblySlot")) {
                            assemblySlots.add(entry.getInt("AssemblySlot"));
                        } else {
                            slotsComplete = false;
                        }
                    }
                }
            }
        }

        return new Skill(name, type, techs, embryos, slotsComplete ? assemblySlots : List.of());
    }
}
