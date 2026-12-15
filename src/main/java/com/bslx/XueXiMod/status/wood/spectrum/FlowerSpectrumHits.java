package com.bslx.XueXiMod.status.wood.spectrum;

import com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime;
import com.bslx.XueXiMod.status.wood.peach.PeachAttackGuard;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

/** 通用攻击的花谱选择。显式插枝术式不经过这里。 */
public final class FlowerSpectrumHits {
    private FlowerSpectrumHits() {
    }

    public static void offer(ServerPlayer caster, LivingEntity target, UUID actionId,
                             boolean canceled, boolean positive, boolean frozenRose) {
        PeachBranchRuntime.ReleaseToken armed = PeachBranchRuntime.takeArmed();
        if (caster == null || target == null || actionId == null || canceled || !positive) {
            return;
        }
        if (armed != null) {
            PeachBranchRuntime.releasePrepared(caster, target, actionId, armed);
            return;
        }
        if (PeachBranchRuntime.canRelease(caster, target)) {
            PeachBranchRuntime.release(caster, target, actionId);
            return;
        }
        FlowerSpectrumKind kind = FlowerSpectrumStore.generalKind(caster,
                PeachZhuozhuoState.itemKey(caster.getItemInHand(InteractionHand.MAIN_HAND)));
        if (kind == null && frozenRose) {
            kind = FlowerSpectrumKind.ROSE;
        }
        if (kind == FlowerSpectrumKind.ROSE) {
            if (PeachBranchRuntime.openForJoin(caster, target)
                    && !com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.residualProtected(target)
                    && !com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.controlImmune(target)) {
                PeachBranchRuntime.offer(caster, target, actionId, kind, false);
            }
            return;
        }
        if (kind == null) {
            return;
        }
        PeachBranchRuntime.offer(caster, target, actionId, kind, false);
    }

    /** 普攻只有代耐久成立才插新枝；已含苞在解除或切离木剑后仍要进入引动。 */
    public static boolean acceptsMelee(ServerPlayer caster, LivingEntity target) {
        if (!PeachAttackGuard.allowsStoredRelease()) {
            return false;
        }
        return PeachAttackGuard.admitsBranches() || PeachBranchRuntime.claimsGeneralHit(caster, target);
    }
}
