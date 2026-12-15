package com.bslx.XueXiMod.shu.technique.release.water.consume;

import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayDeque;

/**
 * 把同一刀里激流附加的那一份从通用掉血回势里拆出来。
 * 宿主原伤仍按原比例回势，附加伤不产势，也不另开一刀。
 */
public final class ConsumableMomentum {
    private static final ThreadLocal<ArrayDeque<Arm>> ARMS = new ThreadLocal<>();

    private ConsumableMomentum() {
    }

    public static void arm(LivingEntity target, float hostDamage, float bonusDamage) {
        if (target == null || !(bonusDamage > 0.0F) || !Float.isFinite(bonusDamage)) {
            return;
        }
        if (!com.bslx.XueXiMod.shu.technique.release.water.rapids.RapidsRuntime.delivering()) {
            return;
        }
        float hostShare = Float.isFinite(hostDamage) && hostDamage > 0.0F ? hostDamage : 0.0F;
        arms().push(new Arm(target, hostShare, bonusDamage));
    }

    public static void clear(LivingEntity target) {
        ArrayDeque<Arm> arms = ARMS.get();
        if (arms == null || arms.isEmpty()) {
            return;
        }
        if (target == null) {
            arms.pop();
        } else if (arms.peek().target == target || arms.peek().target == null) {
            arms.pop();
        } else {
            arms.removeIf(arm -> arm.target == target);
        }
        if (arms.isEmpty()) {
            ARMS.remove();
        }
    }

    public static void clearAll() {
        ARMS.remove();
    }

    /** 当前受害者不是这一刀的目标时，原数不变。 */
    public static float hostShare(LivingEntity victim, float dealt) {
        if (victim == null || !(dealt > 0.0F) || !Float.isFinite(dealt)) {
            return dealt;
        }
        ArrayDeque<Arm> arms = ARMS.get();
        if (arms == null) {
            return dealt;
        }
        for (Arm arm : arms) {
            if (arm.target != victim || !(arm.bonusDamage > 0.0F)) {
                continue;
            }
            float totalDamage = arm.hostDamage + arm.bonusDamage;
            if (!(totalDamage > 0.0F)) {
                return dealt;
            }
            return dealt * (arm.hostDamage / totalDamage);
        }
        return dealt;
    }

    private static ArrayDeque<Arm> arms() {
        ArrayDeque<Arm> arms = ARMS.get();
        if (arms == null) {
            arms = new ArrayDeque<>();
            ARMS.set(arms);
        }
        return arms;
    }

    private static final class Arm {
        private LivingEntity target;
        private final float hostDamage;
        private final float bonusDamage;

        private Arm(LivingEntity target, float hostDamage, float bonusDamage) {
            this.target = target;
            this.hostDamage = hostDamage;
            this.bonusDamage = bonusDamage;
        }
    }
}
