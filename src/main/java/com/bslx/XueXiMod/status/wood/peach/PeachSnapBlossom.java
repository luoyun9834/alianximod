package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitSpec;
import com.bslx.XueXiMod.status.wood.resource.ResourceOrigin;
import com.bslx.XueXiMod.status.wood.resource.WoodLimits;
import com.bslx.XueXiMod.status.wood.spectrum.FlowerSpectrumHits;
import com.bslx.XueXiMod.status.wood.vine.VineMarkDamage;
import com.bslx.XueXiMod.training.TrainingDamage;
import com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime;
import com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.bslx.XueXiMod.status.wood.peach.PeachCastBalance.*;

/** 同一挥剑的所有命中盒共用命中去重和折枝份数。死亡观察独立于命中盒寿命。 */
final class PeachSnapBlossom implements TechniqueHitSpec.HitListener {
    private static final Map<UUID, List<DeathWatch>> WATCHES = new HashMap<>();
    private final Set<UUID> targets = new HashSet<>();
    private final ServerPlayer caster;
    private final ServerLevel level;
    private final UUID actionId;
    private final boolean roseEligible;
    private final float damage;
    private final float directDamage;
    private final UUID trainingCastId;
    private final int window = count(SNAP, DEATH_WINDOW, DEFAULT_DEATH_WINDOW);
    private final int pieces = count(SNAP, PETALS_PER_LOT, DEFAULT_PETALS_PER_LOT);
    private int remaining = count(SNAP, UPPER_LOTS, DEFAULT_SNAP_LOTS);

    PeachSnapBlossom(ServerPlayer caster, UUID actionId, float damage, float directDamage, UUID trainingCastId) {
        this.caster = caster;
        this.level = caster.serverLevel();
        this.actionId = actionId;
        this.roseEligible = VineMarkSpectrum.active(caster);
        this.damage = damage;
        this.directDamage = Math.max(0.0F, directDamage);
        this.trainingCastId = trainingCastId;
    }

    @Override
    public void onHit(LivingEntity target) {
        if (damage <= 0.0f || !caster.isAlive() || caster.isRemoved() || caster.level() != level
                || !PeachCastSupport.legal(caster, target) || !targets.add(target.getUUID())) {
            return;
        }
        PeachBranchRuntime.arm(caster, target);
        DeathWatch watch = null;
        try {
            // 直杀会在 hurt 返回前同步触发死亡。已含苞的命中只走既有绽放交接。
            if (remaining > 0 && !PeachBranchRuntime.armedRelease()) {
                watch = new DeathWatch(this, target, level.getGameTime() + window);
                WATCHES.computeIfAbsent(target.getUUID(), ignored -> new ArrayList<>()).add(watch);
            }
            if (!PeachCastRuntime.hurtAttributed(SNAP, target, caster.getUUID(), damage, this.directDamage,
                    this.trainingCastId)) {
                return;
            }
            if (watch != null) {
                watch.accepted = true;
                watch.publishSnapshot();
            }
            VineMarkRuntime.offerQualifiedHit(caster, target, actionId, false, true, roseEligible);
            FlowerSpectrumHits.offer(caster, target, actionId, false, true, roseEligible);
        } finally {
            PeachBranchRuntime.disarm();
            if (watch != null && !watch.accepted) {
                List<DeathWatch> pending = WATCHES.get(target.getUUID());
                if (pending != null && pending.remove(watch) && pending.isEmpty()) {
                    WATCHES.remove(target.getUUID());
                }
            }
        }
    }

    @Override
    public void onExpire(Vec3 position) {
        // 命中后仍在观察期的目标，由死亡事件或到期清理。
    }

    /** 仅从枝印的 LOWEST 死亡处理入口调用，必须早于 clear。 */
    static void beforeDeathClear(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        List<DeathWatch> watches = WATCHES.remove(target.getUUID());
        if (watches == null) {
            return;
        }
        Vec3 landing = null;
        for (DeathWatch watch : watches) {
            PeachSnapBlossom swing = watch.swing;
            if (swing.level != level || watch.expired()) {
                continue;
            }
            int branches = PeachBranchRuntime.unbuddedPeachCountAtDeath(swing.caster, target);
            if (branches == 0) {
                continue;
            }
            if (landing == null) {
                landing = PeachStepRuntime.groundBelow(target, target.getY() - level.getMinBuildHeight());
                if (landing == null) {
                    return;
                }
            }
            watch.branches = branches;
            watch.landing = landing;
            watch.publishSnapshot();
        }
    }

    static void prune() {
        WATCHES.values().removeIf(watches -> {
            watches.removeIf(DeathWatch::expired);
            return watches.isEmpty();
        });
    }

    static void forget(UUID entityId) {
        WATCHES.remove(entityId);
        WATCHES.values().removeIf(watches -> {
            watches.removeIf(watch -> watch.swing.caster.getUUID().equals(entityId));
            return watches.isEmpty();
        });
    }

    static void reset() {
        WATCHES.clear();
    }

    private static final class DeathWatch {
        private final PeachSnapBlossom swing;
        private final LivingEntity target;
        private final long through;
        private boolean accepted;
        private int branches;
        private Vec3 landing;

        private DeathWatch(PeachSnapBlossom swing, LivingEntity target, long through) {
            this.swing = swing;
            this.target = target;
            this.through = through;
        }

        private boolean expired() {
            return swing.remaining == 0 || swing.level.getGameTime() > through
                    || !swing.caster.isAlive() || swing.caster.isRemoved() || swing.caster.level() != swing.level;
        }

        /** 直杀等伤害被接受后再发布，延迟死亡已有正伤回执，拍完快照即可发布。 */
        private void publishSnapshot() {
            if (!accepted || landing == null) {
                return;
            }
            int lots = Math.min(branches, swing.remaining);
            if (lots > 0 && PeachPetalPublish.publishSnap(swing.caster, swing.level, target, landing,
                    lots, swing.pieces)) {
                swing.remaining -= lots;
            }
        }
    }
}
