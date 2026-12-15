package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.ElementReaction;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.balance.BalanceDisplay;
import com.bslx.XueXiMod.shu.technique.chain.ChainSegment;
import com.bslx.XueXiMod.shu.technique.release.capture.CaptureReactions;
import com.bslx.XueXiMod.skill.Skill;

/** 水幻形部署时读取载荷和附魔的一次标准报价。 */
public final class WaterPhantomPayloadQuote {
    private WaterPhantomPayloadQuote() {
    }

    public static Integer mana(Skill skill, ChainSegment segment) {
        return SkillSegmentMath.segmentManaCost(skill.getTechniques(), segment);
    }

    public static int cooldown(Skill skill, ChainSegment segment, CaptureReactions reactions) {
        Technique action = skill.getTechniques().get(segment.actionIndex());
        Integer total = add(
                reactions.payloadCooldown(SkillSegmentMath.configuredBaseCooldown(action)), 0);
        if (total == null) {
            return -1;
        }
        for (int enchantIndex : segment.enchantIndexes()) {
            Technique enchant = skill.getTechniques().get(enchantIndex);
            int configured = BalanceDisplay.cooldown(enchant.getId(), enchant.getBaseCooldown());
            ElementReaction reaction = ElementReaction.of(skill.getEmbryo(enchantIndex), enchant.getAttribute());
            total = add(total, CaptureReactions.scaleCooldown(configured, reaction));
            if (total == null) {
                return -1;
            }
        }
        return total;
    }

    private static Integer add(int leftAmount, int rightAmount) {
        long combined = (long) leftAmount + (long) rightAmount;
        if (leftAmount < 0 || rightAmount < 0 || combined < 0L || combined > Integer.MAX_VALUE) {
            return null;
        }
        return (int) combined;
    }
}
