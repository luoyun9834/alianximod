package com.bslx.XueXiMod.npc.daozhang;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** 看得到敌对玩家就持有移动和朝向。冷却仍追击，只拦下一次起手。 */
public class DaozhangCastGoal extends Goal {
    private final DaozhangEntity daozhang;
    private ServerPlayer target;
    private int windupTicks;
    private int recoveryTicks;
    private boolean released;
    private boolean cancelRecovery;
    private DaozhangConfig.Snapshot snapshot;
    private DaozhangArts previous;

    public DaozhangCastGoal(DaozhangEntity daozhang) {
        this.daozhang = daozhang;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return acquire();
    }

    @Override
    public boolean canContinueToUse() {
        if (this.cancelRecovery || this.target == null) {
            return false;
        }
        if (this.released) {
            return this.recoveryTicks > 0 && this.stillHostile();
        }
        return this.stillHostile();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.windupTicks = 0;
        this.recoveryTicks = 0;
        this.released = false;
        this.cancelRecovery = false;
        this.snapshot = null;
    }

    @Override
    public void stop() {
        this.target = null;
        this.windupTicks = 0;
        this.recoveryTicks = 0;
        this.released = false;
        this.cancelRecovery = false;
        this.snapshot = null;
        this.daozhang.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (!this.stillHostile()) {
            this.cancelRecovery = true;
            return;
        }
        this.daozhang.getLookControl().setLookAt(this.target, 30.0F, 30.0F);
        double stop = this.activeStopDistance();
        if (this.daozhang.distanceTo(this.target) > stop) {
            this.daozhang.getNavigation().moveTo(this.target, 0.75D);
        } else {
            this.daozhang.getNavigation().stop();
        }
        if (this.released) {
            if (this.recoveryTicks > 0) {
                this.recoveryTicks--;
            }
            return;
        }
        if (!this.daozhang.castReady()) {
            this.windupTicks = 0;
            this.snapshot = null;
            return;
        }
        if (this.snapshot == null) {
            this.snapshot = DaozhangConfig.capture();
            this.daozhang.rememberCast(this.snapshot);
        }
        this.windupTicks++;
        if (this.windupTicks >= this.snapshot.windupTicks()) {
            this.released = true;
            if (this.release()) {
                this.recoveryTicks = this.snapshot.recoverTicks();
                this.daozhang.beginCast();
            } else {
                this.cancelRecovery = true;
            }
        }
    }

    private boolean release() {
        if (!(this.daozhang.level() instanceof ServerLevel level) || this.target == null || this.snapshot == null) {
            return false;
        }
        DaozhangConfig.Snapshot captured = this.snapshot;
        if (this.daozhang.getRandom().nextDouble() < captured.supportChance()) {
            boolean hostileArrow = DaozhangCastSelection.hostileArrow(level, this.daozhang, captured.castRange());
            boolean waterBarrier = hostileArrow || this.daozhang.getRandom().nextBoolean();
            if (waterBarrier) {
                if (DaozhangWaterArts.barrierCanPlace(this.daozhang, this.target)) {
                    DaozhangWaterArts.barrierPlace(this.daozhang, this.target);
                }
            } else {
                this.daozhang.armTideMark();
            }
        }
        DaozhangArts art = DaozhangCastSelection.choose(
                this.daozhang, this.target, captured, this.previous, this.daozhang.getRandom());
        if (art == null) {
            return false;
        }
        boolean spawned = switch (art) {
            case TALISMAN -> DaozhangSpellProjectile.shoot(this.daozhang, this.target, DaozhangSpellProjectile.Kind.TALISMAN);
            case FIRE -> DaozhangSpellProjectile.shoot(this.daozhang, this.target, DaozhangSpellProjectile.Kind.FIRE);
            case WEEPING -> DaozhangWaterArts.curtainCast(this.daozhang, this.target);
            default -> DaozhangVolumeEntity.spawn(this.daozhang, this.target, art, captured);
        };
        if (spawned) {
            this.previous = art;
        }
        return spawned;
    }

    private boolean acquire() {
        ServerPlayer hostile = this.daozhang.hostileTarget();
        if (!usable(hostile)) {
            return false;
        }
        this.target = hostile;
        return true;
    }

    private boolean stillHostile() {
        if (!usable(this.target)) {
            return false;
        }
        return this.daozhang.distanceTo(this.target) <= this.activeCastRange();
    }

    private boolean usable(ServerPlayer player) {
        return player != null
                && player.isAlive()
                && !player.isSpectator()
                && !player.isCreative()
                && this.daozhang.relation(player.getUUID()) == DaozhangRelation.HOSTILE
                && this.daozhang.canHarmWithSpell(player)
                && this.daozhang.hasLineOfSight(player);
    }

    private double activeStopDistance() {
        return this.snapshot == null ? DaozhangConfig.stopDistance() : this.snapshot.stopDistance();
    }

    private double activeCastRange() {
        return this.snapshot == null ? DaozhangConfig.castRange() : this.snapshot.castRange();
    }
}
