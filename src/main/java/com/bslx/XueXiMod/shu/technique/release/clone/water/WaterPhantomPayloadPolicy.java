package com.bslx.XueXiMod.shu.technique.release.clone.water;

import com.bslx.XueXiMod.player.LearningGraph;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.balance.BalanceService;
import com.bslx.XueXiMod.shu.technique.release.ChainCompatibility;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.water.WaterRippleEffect;

/**
 * 水幻形可捕获的伤害载荷。
 * 按实际伤害能力判断，不只看基础伤害。凡胎不限属性，通玄只放行涟漪，未登记阶段仍拒绝。
 */
public final class WaterPhantomPayloadPolicy {
    private WaterPhantomPayloadPolicy() {
    }

    public static boolean accepts(Technique technique) {
        if (technique == null || technique.getId() == null || technique.isEnchantment()) {
            return false;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        if (definition == null || (definition.actorCapture() != null
                && definition.actorCapture().mode()
                != com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureMode.NONE)) {
            return false;
        }
        if (!harms(technique, definition)) {
            return false;
        }
        ChainCompatibility compatibility = definition.chainCompatibility();
        if (compatibility == ChainCompatibility.SELF_STATE
                || compatibility == ChainCompatibility.MANIPULATION
                || (compatibility == ChainCompatibility.SPELL_WINDOW
                && definition.role() != ChainRole.EVENT_RESPONSE)) {
            return false;
        }
        LearningGraph.Stage stage = LearningGraph.stage(technique.getId());
        if (stage == null) {
            return false;
        }
        if (stage == LearningGraph.Stage.MORTAL) {
            return true;
        }
        return stage == LearningGraph.Stage.MYSTIC
                && WaterRippleEffect.TECHNIQUE_ID.equals(technique.getId());
    }

    /** 正基础伤害、声明的捕获伤害，或已登记且大于 0 的触发伤害。 */
    private static boolean harms(Technique technique, ReleaseDefinition definition) {
        if (technique.getBaseDamage() > 0.0F) {
            return true;
        }
        if (definition.declaresCapturedHarm()) {
            return true;
        }
        String techniqueId = technique.getId();
        if (!BalanceService.isDeclared(techniqueId, BalanceKeys.TRIGGER_DAMAGE)) {
            return false;
        }
        float triggerDamage = SpecialBalance.decimal(techniqueId, BalanceKeys.TRIGGER_DAMAGE, 0.0F);
        return Float.isFinite(triggerDamage) && triggerDamage > 0.0F;
    }
}
