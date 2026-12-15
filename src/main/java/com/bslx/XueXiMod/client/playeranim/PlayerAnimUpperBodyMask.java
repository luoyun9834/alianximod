package com.bslx.XueXiMod.client.playeranim;

import java.util.Locale;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;

/** 上半身动作把腿交还原版走路。只丢掉腿部变换，不改其他部位。 */
public final class PlayerAnimUpperBodyMask extends AbstractModifier {
    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        if (isLeg(modelName)) {
            return value0;
        }
        return super.get3DTransform(modelName, type, tickDelta, value0);
    }

    private static boolean isLeg(String partName) {
        if (partName == null) {
            return false;
        }
        String compact = partName.replace("_", "").toLowerCase(Locale.ROOT);
        return compact.contains("leg");
    }
}
