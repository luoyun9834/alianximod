package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.npc.daozhang.DaozhangRelation;
import com.bslx.XueXiMod.shu.technique.release.deflection.DeflectionAttack;
import com.bslx.XueXiMod.shu.technique.release.relations.CombatOwnership;
import com.bslx.XueXiMod.shu.technique.release.relations.Relations;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;

import java.util.UUID;

/** 只接受当前仍敌对、且由有效玩家亲自射出的箭。 */
public final class DaozhangWaterThreats {
    private DaozhangWaterThreats() {
    }

    public static boolean accepts(DaozhangEntity caster, DeflectionAttack attack) {
        if (caster == null || attack == null || attack.kind() != DeflectionAttack.Kind.PROJECTILE) {
            return false;
        }
        if (!(attack.direct() instanceof AbstractArrow arrow) || !arrow.isAlive() || arrow.isRemoved()) {
            return false;
        }
        if (!hostilePlayer(caster, attack.actor()) || !shotByThatPlayer(arrow, attack.actor())) {
            return false;
        }
        return true;
    }

    public static boolean accepts(DaozhangEntity caster, AbstractArrow arrow) {
        if (caster == null || arrow == null || !arrow.isAlive() || arrow.isRemoved()) {
            return false;
        }
        LivingEntity shooter = arrow.getOwner() instanceof LivingEntity living ? living : null;
        return hostilePlayer(caster, shooter) && shotByThatPlayer(arrow, shooter);
    }

    public static boolean hostilePlayer(DaozhangEntity caster, Entity shooter) {
        if (caster == null || !(shooter instanceof ServerPlayer player) || !player.isAlive() || player.isRemoved()) {
            return false;
        }
        if (player.level() != caster.level()) {
            return false;
        }
        UUID playerId = player.getUUID();
        if (caster.relation(playerId) != DaozhangRelation.HOSTILE) {
            return false;
        }
        if (Relations.ally(caster.getUUID(), player) || Relations.allied(caster.getUUID(), player)) {
            return false;
        }
        return caster.canHarmWithSpell(player);
    }

    private static boolean shotByThatPlayer(AbstractArrow arrow, Entity shooter) {
        UUID shooterId = shooter == null ? null : shooter.getUUID();
        UUID recorded = CombatOwnership.playerOwner(arrow);
        return shooterId != null && (shooterId.equals(recorded) || shooterId.equals(arrow.getOwner() == null ? null : arrow.getOwner().getUUID()));
    }
}
