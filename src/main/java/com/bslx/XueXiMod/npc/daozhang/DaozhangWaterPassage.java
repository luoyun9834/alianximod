package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.shu.technique.release.barrier.BarrierBody;
import com.bslx.XueXiMod.shu.technique.release.contact.ContactPolicy;
import com.bslx.XueXiMod.shu.technique.release.relations.Relations;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** 道长水墙的通行补充。非敌对和主人放行，敌对玩家仍被挡住。 */
public final class DaozhangWaterPassage {
    private DaozhangWaterPassage() {
    }

    public static boolean mayPass(Entity mover, BarrierBody wall) {
        if (wall == null || !(wall.level() instanceof ServerLevel level)
                || !(level.getEntity(wall.ownerId()) instanceof DaozhangEntity caster)) {
            return ContactPolicy.mayBodyPass(mover, wall);
        }
        return mayPass(caster, mover) || ContactPolicy.mayBodyPass(caster.getUUID(), mover);
    }

    public static boolean mayPass(DaozhangEntity caster, Entity mover) {
        if (caster == null || mover == null) {
            return false;
        }
        Entity root = mover.getRootVehicle();
        if (root == caster || root.getUUID().equals(caster.getUUID())) {
            return true;
        }
        if (Relations.ally(caster.getUUID(), root) || Relations.allied(caster.getUUID(), root)) {
            return true;
        }
        UUID playerId = root instanceof Player player ? player.getUUID() : null;
        if (playerId == null) {
            return !(root instanceof LivingEntity);
        }
        return caster.relation(playerId) != DaozhangRelation.HOSTILE;
    }
}
