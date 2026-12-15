package com.bslx.XueXiMod.shu.technique.release.capture;

import com.bslx.XueXiMod.shu.ElementReaction;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.skill.Skill;

/** 捕获时各槽先独立反应，再把宿主没有的参数加到载荷。 */
public record CaptureReactions(ElementReaction host, ElementReaction payload) {
    public static CaptureReactions resolve(Skill skill, CapturedStructurePlan plan) {
        int hostIndex = plan.captureOriginalIndex();
        int payloadIndex = plan.payloadOriginalIndexes().get(0);
        return new CaptureReactions(
                ElementReaction.of(skill.getEmbryo(hostIndex), skill.getTechniques().get(hostIndex).getAttribute()),
                ElementReaction.of(skill.getEmbryo(payloadIndex), skill.getTechniques().get(payloadIndex).getAttribute()));
    }

    public int hostCooldown(int configuredTicks) {
        return scaleCooldown(configuredTicks, host);
    }

    public int payloadCooldown(int configuredTicks) {
        return scaleCooldown(configuredTicks, payload);
    }

    public float payloadDamageMultiplier(Technique hostTechnique) {
        return hostTechnique.getBaseDamage() > 0.0F
                ? payload.damageMultiplier()
                : payload.damageMultiplier() + (host.damageMultiplier() - 1.0F);
    }

    double payloadFlightSpeed(ReleaseDefinition hostDefinition, ReleaseDefinition payloadDefinition) {
        if (!payloadDefinition.moving()) {
            return 0.0D;
        }
        double speed = payloadDefinition.speed();
        double multiplier = payload.speedMultiplier();
        if (!hostDefinition.moving() || hostDefinition.speed() <= 0.0F) {
            multiplier += host.speedMultiplier() - 1.0F;
        }
        return speed * multiplier;
    }

    public static int scaleCooldown(int configuredTicks, ElementReaction reaction) {
        float multiplier = reaction.cooldownMultiplier();
        return multiplier == 1.0F ? configuredTicks : Math.round(configuredTicks * multiplier);
    }
}
