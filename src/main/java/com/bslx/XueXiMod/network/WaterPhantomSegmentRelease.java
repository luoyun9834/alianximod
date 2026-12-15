package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.EnchantmentResolution;
import com.bslx.XueXiMod.shu.technique.chain.ChainSegment;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantBonus;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseBatch;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseInput;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.chain.ChainModifierPlan;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneCastGeometry;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneSourceScope;
import com.bslx.XueXiMod.shu.technique.release.clone.water.WaterPhantomPayload;
import com.bslx.XueXiMod.shu.technique.release.clone.water.WaterPhantomPayloadPolicy;
import com.bslx.XueXiMod.skill.Skill;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 同包调用通用链段，让水幻形在冻结的分身位置重放载荷。 */
public final class WaterPhantomSegmentRelease {
    private WaterPhantomSegmentRelease() {
    }

    public static boolean release(ServerPlayer owner, WaterPhantomPayload payload, Vec3 feet, Vec3 eye, Vec3 look,
                                  UUID rootEventId) {
        if (owner == null || owner.getServer() == null || payload == null || rootEventId == null
                || !owner.getServer().isSameThread() || !finite(feet) || !finite(eye) || !unit(look)) {
            return false;
        }
        Technique action = payload.skill().getTechniques().get(payload.actionIndex());
        if (!WaterPhantomPayloadPolicy.accepts(action)) {
            return false;
        }
        try (CloneSourceScope ignored = CloneSourceScope.open(
                owner.getServer(), CloneSourceScope.Origin.CLONE_RESPONSE, rootEventId, 1)) {
            CloneCastGeometry.open(feet, eye, look);
            try {
                SkillSegmentRunner.consumeConditionalOutcome();
                replay(owner, payload, feet, look);
                ReleaseOutcome outcome = SkillSegmentRunner.consumeConditionalOutcome();
                return outcome == null || outcome.committed();
            } finally {
                CloneCastGeometry.close();
            }
        }
    }

    private static void replay(ServerPlayer owner, WaterPhantomPayload payload, Vec3 feet, Vec3 look) {
        Skill skill = payload.skill();
        List<Technique> techniques = skill.getTechniques();
        int actionIndex = payload.actionIndex();
        Technique action = techniques.get(actionIndex);
        List<Integer> enchants = new ArrayList<>();
        for (int techniqueIndex = 0; techniqueIndex < techniques.size(); techniqueIndex++) {
            Technique technique = techniques.get(techniqueIndex);
            if (techniqueIndex != actionIndex && technique != null && technique.isEnchantment()) {
                enchants.add(techniqueIndex);
            }
        }
        ChainSegment segment = new ChainSegment(actionIndex, enchants);
        EnchantmentResolution resolution = SkillSegmentMath.resolveSegmentEnchantments(skill, segment);
        EnchantBonus bonus = EnchantBonus.resolve(skill, enchants, action.getBaseDamage(), 1);
        int magicDamage = SkillSegmentMath.segmentMagicDamage(skill, segment);
        float damage = SkillSegmentMath.configuredSegmentDamage(action, segment, 0.0F, magicDamage, null, bonus);
        boolean carries = action.getBaseDamage() > 0.0F && (!enchants.isEmpty() || !bonus.resourceLoad.empty());
        int copies = replayCopies(techniques, actionIndex);
        ReleaseBatch previous = ReleaseBatch.current();
        ReleaseBatch batch = ReleaseBatch.open(owner, skill);
        try {
            batch.installPiercing(ChainModifierPlan.compile(techniques, skill.assemblySlots(),
                    ChainModifierPlan.layoutColumns(skill)));
            ReleaseBatch.Tally tally = copies > 1 ? batch.openGroupTally() : null;
            ReleaseInput chainInput = SkillChainPlan.frozenChainInput(skill, techniques, actionIndex);
            for (int copyIndex = 0; copyIndex < copies; copyIndex++) {
                SkillSegmentRunner.runSegment(owner, action, techniques, actionIndex, ItemStack.EMPTY, damage, carries,
                        resolution, null, false, false, tally, copyIndex, copies, batch, look, feet, bonus, 0,
                        null, null, null, chainInput);
            }
        } finally {
            ReleaseBatch.bind(previous);
        }
    }

    private static int replayCopies(List<Technique> techniques, int actionIndex) {
        int copies = 1;
        for (int earlierIndex = actionIndex - 1; earlierIndex >= 0; earlierIndex--) {
            Technique earlier = techniques.get(earlierIndex);
            if (earlier == null || SkillSegmentMath.isOperationHost(earlier)
                    || SkillChainPlan.planAttackBoundary(earlier)) {
                break;
            }
            ReleaseDefinition definition = ReleaseRegistry.get(earlier.getId());
            if (definition != null && definition.role() == ChainRole.RULE_TRIPLE && definition.replication() != null) {
                copies *= definition.replication().factor();
            }
        }
        return Math.max(1, copies);
    }

    private static boolean finite(Vec3 point) {
        return point != null && Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }

    private static boolean unit(Vec3 vector) {
        if (vector == null) {
            return false;
        }
        double length = vector.length();
        return Double.isFinite(length) && Math.abs(length - 1.0D) <= 1.0E-4D;
    }
}
