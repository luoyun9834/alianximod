package com.bslx.XueXiMod.shu.technique.release.water.gentle;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.deflection.IncomingStrikeOffer;
import com.bslx.XueXiMod.shu.technique.release.deflection.PriorityStrikeClaims;
import com.bslx.XueXiMod.shu.technique.release.deflection.GuardSkipMark;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 在近战偏转和水环卸伤之前询问优先承接。
 * 不合格伤害直接放过，不占窗口。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class WaterGentleEvents {
    private WaterGentleEvents() {
    }

    /** 比水环卸伤更早。这里的金额已经包含近战和箭矢在 hurt 前的修正。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(LivingHurtEvent event) {
        if (event == null || event.isCanceled() || event.getAmount() <= 0.0F) {
            return;
        }
        LivingEntity defender = event.getEntity();
        if (defender == null || defender.level().isClientSide()) {
            return;
        }
        float alreadyKept = GuardSkipMark.keptDamage(defender, event.getSource());
        if (alreadyKept > 0.0F) {
            event.setAmount(alreadyKept);
            GuardSkipMark.bind(event);
            return;
        }
        if (alreadyKept == 0.0F) {
            event.setCanceled(true);
            GuardSkipMark.bind(event);
            return;
        }
        IncomingStrikeOffer offer = new IncomingStrikeOffer(defender,
                livingAttacker(event.getSource().getEntity()),
                event.getSource(), event.getAmount(), kind(event.getSource().getDirectEntity()), false);
        if (!WaterGentleAdmission.admits(offer)) {
            return;
        }
        if (!PriorityStrikeClaims.claim(offer)) {
            return;
        }
        float kept = GuardSkipMark.keptDamage(defender, event.getSource());
        if (kept <= 0.0F) {
            event.setCanceled(true);
        }
        if (kept > 0.0F) {
            event.setAmount(kept);
        }
        if (kept >= 0.0F) {
            GuardSkipMark.bind(event);
        }
    }

    /** 这一次事件不再使用承接资格。真实调用帧留到 hurt 返回时回收。 */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void releaseClaimMark(LivingHurtEvent event) {
        if (event == null) {
            return;
        }
        GuardSkipMark.retire(event);
    }

    private static IncomingStrikeOffer.Kind kind(net.minecraft.world.entity.Entity direct) {
        return direct instanceof Projectile
                ? IncomingStrikeOffer.Kind.PROJECTILE
                : IncomingStrikeOffer.Kind.MELEE;
    }

    private static LivingEntity livingAttacker(net.minecraft.world.entity.Entity attacker) {
        return attacker instanceof LivingEntity living ? living : null;
    }
}
