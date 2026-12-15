package com.bslx.XueXiMod.client.playeranim;

import com.bslx.XueXiMod.playeranim.PlayerAnimFirstPerson;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;

/** 没有专属第一人称轨道时，把双手和跟着走的手持物向前下方轻推。 */
public final class PlayerAnimArmOffset extends AbstractModifier {
    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        Vec3f transformed = super.get3DTransform(modelName, type, tickDelta, value0);
        if (type != TransformType.POSITION || !PlayerAnimFirstPerson.offsetsArm(modelName)) {
            return transformed;
        }
        return transformed.add(new Vec3f(
                0.0F,
                PlayerAnimFirstPerson.downPixels(),
                PlayerAnimFirstPerson.forwardPixels()));
    }
}
