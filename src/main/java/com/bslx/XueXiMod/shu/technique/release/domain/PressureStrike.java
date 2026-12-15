package com.bslx.XueXiMod.shu.technique.release.domain;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.TechniqueHits;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.fire.ElementDamageScope;
import com.bslx.XueXiMod.shu.technique.release.momentum.MomentumCreditGate;
import com.bslx.XueXiMod.shu.technique.release.prison.PrisonService;
import com.bslx.XueXiMod.status.WetnessDamageTypes;
import com.bslx.XueXiMod.status.WetnessL4Runtime;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingDrownEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 深压挤压和窒息。挤压每 20 刻一次，可走护甲。
 * 原版在氧气到 -20 时才扣溺水伤害；这里换成不可防御的 2 点，不把裸重压提前写成 8 点。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class PressureStrike {
    private static final Map<UUID, Integer> PRESENCE = new HashMap<>();

    private PressureStrike() {
    }

    /** 服务端启停时丢掉停留计时。不退回已经发出的伤害。 */
    public static void clear() {
        PRESENCE.clear();
    }

    /** 停留满一个原版窒息扣血间隔就挤压一次。离开领域后重新计时。 */
    public static void tick(MinecraftServer server, List<DomainInstance> domains, int now) {
        if (server == null || domains == null) {
            return;
        }
        Map<UUID, HeldTarget> inside = new HashMap<>();
        for (DomainInstance domain : domains) {
            if (!pressure(domain)) {
                continue;
            }
            ServerPlayer owner = server.getPlayerList().getPlayer(domain.ownerId());
            if (owner == null || domain.hostLevel() == null || domain.geometry() == null) {
                continue;
            }
            AABB area = domain.geometry().bounds();
            for (LivingEntity living : domain.hostLevel().getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
                if (!DomainNative.hostileInside(domain, living)) {
                    continue;
                }
                inside.putIfAbsent(living.getUUID(), new HeldTarget(living, owner));
            }
        }
        Iterator<Map.Entry<UUID, Integer>> presence = PRESENCE.entrySet().iterator();
        while (presence.hasNext()) {
            if (!inside.containsKey(presence.next().getKey())) {
                presence.remove();
            }
        }
        for (HeldTarget held : inside.values()) {
            int stayed = PRESENCE.merge(held.living.getUUID(), 1, Integer::sum);
            PressureGrounding.press(held.living);
            if (stayed % DomainDefinition.DROWN_HURT_INTERVAL != 0) {
                continue;
            }
            crush(held.living, held.owner);
            if (WetnessL4Runtime.levelFour(held.living) && held.living.getAirSupply() <= 0) {
                suffocate(held.living, held.owner);
            }
        }
    }

    /**
     * 非四级走 Forge 的主动溺水拍。取消原版 2 点溺水，改结算深压自己的窒息伤害。
     * 四级潮湿把氧气停在 0，不会进入这拍，所以改由停留节拍另算。
     */
    @SubscribeEvent
    public static void onDrown(LivingDrownEvent event) {
        if (event == null || event.isCanceled() || !event.isDrowning()) {
            return;
        }
        LivingEntity living = event.getEntity();
        if (living == null || living.level().isClientSide() || PressureBreath.resists(living)) {
            return;
        }
        if (WetnessL4Runtime.levelFour(living) || PrisonService.suppressesEnhancedSuffocation(living)) {
            return;
        }
        ServerPlayer owner = ownerOf(living);
        if (owner == null) {
            return;
        }
        event.setDamageAmount(0.0F);
        suffocate(living, owner);
    }

    private static void crush(LivingEntity target, ServerPlayer owner) {
        float amount = (float) SpecialBalance.number(DomainDefinition.PRESSURE_ID,
                DomainDefinition.CRUSH_DAMAGE, DomainDefinition.CRUSH_DAMAGE_RAW);
        if (!Float.isFinite(amount) || amount <= 0.0F) {
            return;
        }
        ElementDamageScope.ElementArm water = ElementDamageScope.armWater();
        ElementDamageScope.Boundary boundary = ElementDamageScope.mark();
        MomentumCreditGate.Token gate = MomentumCreditGate.suppress(target);
        try {
            TechniqueHits.hurt(target, owner, amount);
        } finally {
            gate.close();
            ElementDamageScope.restore(boundary);
            ElementDamageScope.disarm(water);
        }
    }

    private static void suffocate(LivingEntity target, ServerPlayer owner) {
        if (PressureBreath.resists(target) || PrisonService.suppressesEnhancedSuffocation(target)) {
            return;
        }
        float amount = (float) SpecialBalance.number(DomainDefinition.PRESSURE_ID,
                DomainDefinition.SUFFOCATION_DAMAGE, DomainDefinition.SUFFOCATION_DAMAGE_RAW);
        if (!Float.isFinite(amount) || amount <= 0.0F) {
            return;
        }
        ElementDamageScope.ElementArm neutral = ElementDamageScope.armNeutral();
        ElementDamageScope.Boundary boundary = ElementDamageScope.mark();
        try {
            WetnessDamageTypes.strike(target, owner, WetnessDamageTypes.SUFFOCATION, amount);
        } finally {
            ElementDamageScope.restore(boundary);
            ElementDamageScope.disarm(neutral);
        }
    }

    private static ServerPlayer ownerOf(LivingEntity living) {
        if (living.getServer() == null) {
            return null;
        }
        for (DomainInstance domain : DomainService.active()) {
            if (!pressure(domain) || !DomainNative.hostileInside(domain, living)) {
                continue;
            }
            return living.getServer().getPlayerList().getPlayer(domain.ownerId());
        }
        return null;
    }

    private static boolean pressure(DomainInstance domain) {
        return domain != null && domain.active() && domain.definition() != null
                && DomainDefinition.PRESSURE_ID.equals(domain.definition().balanceId());
    }

    private static final class HeldTarget {
        private final LivingEntity living;
        private final ServerPlayer owner;

        private HeldTarget(LivingEntity living, ServerPlayer owner) {
            this.living = living;
            this.owner = owner;
        }
    }
}
