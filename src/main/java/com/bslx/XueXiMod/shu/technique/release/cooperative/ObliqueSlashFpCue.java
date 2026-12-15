package com.bslx.XueXiMod.shu.technique.release.cooperative;

import java.util.UUID;

import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.network.ObliqueSlashFpS2CPacket;
import com.bslx.XueXiMod.playeranim.SwordCastAnim;
import com.bslx.XueXiMod.shu.technique.release.ReleaseBatch;
import com.bslx.XueXiMod.shu.technique.release.batch.HitVerdict;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.AttackMemberPlan;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CooperativeTechniqueIds;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.FamilyKey;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.ReleaseGateKind;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.bslx.XueXiMod.client.action.oblique.ObliqueSlashFpMath;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;

/**
 * 普通玩家单独释放斩击时的第一人称事实。成功发布后起播一次，正伤结算后每个目标发一次。
 */
public final class ObliqueSlashFpCue {
    private ObliqueSlashFpCue() {
    }

    public static boolean soloOblique(ExecutionFamilyPlan plan, CooperativeCastRecipe recipe) {
        if (plan == null || recipe == null || plan.gate().kind() != ReleaseGateKind.IMMEDIATE
                || recipe.cooperationRequested() || !recipe.leapChainIndexes().isEmpty()
                || recipe.spaceLock() || recipe.scatter() || recipe.dropPath()
                || plan.attacks().size() != 1) {
            return false;
        }
        AttackMemberPlan member = plan.attacks().get(0);
        return member.continueLink() == null
                && CooperativeTechniqueIds.OBLIQUE_SLASH.equals(member.techniqueId());
    }

    public static void start(ServerPlayer player, FamilyKey family, long sequence, int lifetimeTicks) {
        if (player == null || family == null || sequence < 1L) {
            return;
        }
        SwordCastAnim.playOblique(player);
        ModNetwork.sendToPlayer(player, ObliqueSlashFpS2CPacket.start(
                family.dimension(), family.ownerId(), family.castId(), sequence,
                player.getId(), player.serverLevel().getGameTime(),
                ObliqueSlashFpMath.retainTicks(lifetimeTicks)));
    }

    public static void watch(ServerPlayer player, FamilyKey family, long sequence, ReleaseBatch.Tally tally) {
        if (player == null || family == null || sequence < 1L || tally == null) {
            return;
        }
        ReleaseBatch.Tally.Completion previous = tally.completion();
        java.util.Set<UUID> reportedTargets = new java.util.HashSet<>();
        tally.whenComplete((targetId, target, verdict, copyIndex) -> {
            if (previous != null) {
                previous.onSettled(targetId, target, verdict, copyIndex);
            }
            if (verdict != HitVerdict.DAMAGE_ACCEPTED || target == null || targetId == null
                    || !reportedTargets.add(targetId)) {
                return;
            }
            ReleaseBatch.Tally.ContactMark mark = tally.contactMark(targetId);
            if (mark == null || mark.point() == null || mark.offset() == null) {
                return;
            }
            Vec3 point = mark.point();
            Vec3 offset = mark.offset();
            ModNetwork.sendToPlayer(player, ObliqueSlashFpS2CPacket.hit(
                    family.dimension(), family.ownerId(), family.castId(), sequence,
                    targetId, target.getId(), point.x, point.y, point.z,
                    offset.x, offset.y, offset.z));
        });
    }

    /**
     * 斜斩体积和目标在入账当拍的接触点。其他术式不捕获。
     * 只记录，不改变原来的命中判定。
     */
    public static Vec3 contact(TechniqueHitEntity hit, LivingEntity target) {
        if (hit == null || target == null
                || !CooperativeTechniqueIds.OBLIQUE_SLASH.equals(hit.getTechniqueId())) {
            return null;
        }
        AABB box = target.getBoundingBox();
        Vec3 center = hit.position();
        Vec3 forward = hit.forward();
        double[] point = ObliqueSlashFpMath.contactPoint(
                center.x, center.y, center.z,
                forward.x, forward.y, forward.z, hit.roll(),
                hit.length(), hit.width(), hit.height(),
                box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
        return new Vec3(point[0], point[1], point[2]);
    }
}
