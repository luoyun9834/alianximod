package com.bslx.XueXiMod.shu.technique.release.water.stillness;

import com.bslx.XueXiMod.shu.technique.release.domain.DomainDefinition;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainInstance;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainService;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** 同一施术者只留一个止水域。重施先扣开场水势，再替换旧域。 */
public final class WaterStillnessDomains {
    private WaterStillnessDomains() {
    }

    public static boolean matches(DomainDefinition definition) {
        return definition != null && DomainDefinition.STILLNESS_ID.equals(definition.balanceId());
    }

    public static boolean matches(DomainInstance domain) {
        return domain != null && domain.active() && matches(domain.definition());
    }

    public static boolean canOpen(ServerPlayer player) {
        float openingCost = WaterStillnessBalance.openingMomentum();
        if (!Float.isFinite(openingCost) || openingCost <= 0.0F) {
            return true;
        }
        return WaterMomentum.available(player) >= openingCost;
    }

    /** 在放入世界前扣开场水势。失败时不关旧域。 */
    public static boolean spendOpening(ServerPlayer player) {
        float openingCost = WaterStillnessBalance.openingMomentum();
        if (player == null) {
            return false;
        }
        if (!Float.isFinite(openingCost) || openingCost <= 0.0F) {
            return true;
        }
        return WaterMomentum.settle(player, openingCost, 0.0F).paid();
    }

    /** 新域已经落下后，关掉同一位玩家的旧止水域，并重新累计静守。 */
    public static void replaceOlder(ServerPlayer player, DomainInstance fresh) {
        if (player == null || fresh == null) {
            return;
        }
        List<DomainInstance> older = new ArrayList<>();
        for (DomainInstance domain : DomainService.active()) {
            if (domain != fresh && matches(domain) && player.getUUID().equals(domain.ownerId())) {
                older.add(domain);
            }
        }
        for (DomainInstance domain : older) {
            DomainService.closeInstance(domain);
        }
        WaterStillnessRuntime.reset(player);
    }

    public static DomainInstance ownedBy(ServerPlayer player) {
        if (player == null) {
            return null;
        }
        DomainInstance found = null;
        for (DomainInstance domain : DomainService.active()) {
            if (!matches(domain) || !player.getUUID().equals(domain.ownerId())) {
                continue;
            }
            if (player.level() != domain.hostLevel()) {
                continue;
            }
            found = domain;
        }
        return found;
    }

    /** 水平距离用落地盒的半宽，高度用盒子本身。 */
    public static boolean covers(DomainInstance domain, ServerPlayer player) {
        if (!matches(domain) || player == null || !player.isAlive() || player.level() != domain.hostLevel()) {
            return false;
        }
        AABB bounds = domain.geometry() == null ? null : domain.geometry().bounds();
        if (bounds == null) {
            return false;
        }
        double centerX = (bounds.minX + bounds.maxX) * 0.5D;
        double centerZ = (bounds.minZ + bounds.maxZ) * 0.5D;
        double radius = (bounds.maxX - bounds.minX) * 0.5D;
        double offsetX = player.getX() - centerX;
        double offsetZ = player.getZ() - centerZ;
        if (offsetX * offsetX + offsetZ * offsetZ > radius * radius) {
            return false;
        }
        double verticalSlack = WaterStillnessBalance.positionSlack();
        return player.getY() >= bounds.minY - verticalSlack && player.getY() <= bounds.maxY + verticalSlack;
    }
}
