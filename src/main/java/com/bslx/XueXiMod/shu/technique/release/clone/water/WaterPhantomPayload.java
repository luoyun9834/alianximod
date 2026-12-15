package com.bslx.XueXiMod.shu.technique.release.clone.water;

import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;

import java.util.ArrayList;
import java.util.List;

/**
 * 部署时冻结的后续载荷。触发时只恢复这一段，不回读主人后来改过的装配。
 */
public record WaterPhantomPayload(Skill skill, int actionIndex, int mana, int cooldownTicks) {
    public WaterPhantomPayload {
        if (skill == null || skill.getTechniques() == null || skill.getTechniques().isEmpty()
                || actionIndex < 0 || actionIndex >= skill.getTechniques().size()
                || mana < 0 || cooldownTicks < 0) {
            throw new IllegalArgumentException("水幻形载荷不完整");
        }
        Technique action = skill.getTechniques().get(actionIndex);
        if (!WaterPhantomPayloadPolicy.accepts(action)) {
            throw new IllegalArgumentException("水幻形载荷不可释放");
        }
    }

    public static WaterPhantomPayload freeze(Skill source, List<Integer> indexes, int actionIndex,
                                            int mana, int cooldownTicks) {
        List<Technique> techniques = new ArrayList<>();
        List<ShuAttribute> embryos = new ArrayList<>();
        int localAction = -1;
        List<Integer> assemblySlots = new ArrayList<>();
        for (int index : indexes) {
            if (index == actionIndex) {
                localAction = techniques.size();
            }
            techniques.add(source.getTechniques().get(index));
            embryos.add(source.getEmbryo(index));
            assemblySlots.add(source.assemblySlot(index));
        }
        Technique action = source.getTechniques().get(actionIndex);
        SkillType type = action.getType() == com.bslx.XueXiMod.shu.TechniqueType.SWORD
                ? SkillType.SWORD : SkillType.MAGIC;
        Skill frozen = new Skill(source.getName(), type, techniques, embryos, assemblySlots, true);
        Technique registered = TechniqueManager.getById(action.getId());
        if (registered != null) {
            frozen.getTechniques().set(localAction, registered);
        }
        return new WaterPhantomPayload(frozen, localAction, mana, cooldownTicks);
    }
}
