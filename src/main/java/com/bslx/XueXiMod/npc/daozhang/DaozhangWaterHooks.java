package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.shu.technique.release.deflection.AttackKey;
import com.bslx.XueXiMod.shu.technique.release.barrier.BarrierBody;
import com.bslx.XueXiMod.shu.technique.release.deflection.DeflectionEconomy;
import com.bslx.XueXiMod.shu.technique.release.deflection.DeflectionHost;
import com.bslx.XueXiMod.shu.technique.release.deflection.DeflectionHosts;
import com.bslx.XueXiMod.shu.technique.release.deflection.HostContact;
import com.bslx.XueXiMod.shu.technique.release.deflection.MomentumPurse;
import com.bslx.XueXiMod.shu.technique.release.deflection.projectile.ArrowBook;
import com.bslx.XueXiMod.shu.technique.release.deflection.projectile.ArrowCaptureBook;
import com.bslx.XueXiMod.shu.technique.release.relations.CombatOwnership;
import com.bslx.XueXiMod.status.WetnessTiers;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;

import java.util.UUID;

/**
 * 供现有偏转入口调用的最小接缝。
 * 玩家主人保持原账户；道长主人改用独立账户，并在接管前后重查敌对。
 */
public final class DaozhangWaterHooks {
    public static final String CASTER_KEY = "xueximod:daozhang_capture_caster";
    public static final String SHOOTER_KEY = "xueximod:daozhang_capture_shooter";

    private DaozhangWaterHooks() {
    }

    public static boolean ownedByDaozhang(ServerLevel level, UUID ownerId) {
        return level != null && ownerId != null && level.getEntity(ownerId) instanceof DaozhangEntity;
    }

    public static boolean canAfford(ServerLevel level, DeflectionHost host, WetnessTiers.Profile profile) {
        if (level == null || host == null || profile == null || !ownedByDaozhang(level, host.ownerId())) {
            return false;
        }
        float required = profile.qualifyingFunds();
        return DaozhangWaterAccount.canAfford(level, host.ownerId(), required);
    }

    public static Booking tryAcquire(DeflectionHost host, HostContact contact, AttackKey attackKey,
                                     float direct, int fullCount, boolean melee, WetnessTiers.Profile profile) {
        ServerLevel level = host == null ? null : host.level();
        MomentumPurse purse = level == null ? null : DaozhangWaterAccount.purseFor(level, host.ownerId());
        if (purse == null || level == null || !ownedByDaozhang(level, host.ownerId())
                || contact == null || attackKey == null || contact.host() != host) {
            return Booking.rejected();
        }
        if (!host.active() || DeflectionHosts.findRegistered(host.key()) != host) {
            return Booking.rejected();
        }
        DeflectionEconomy.Quote priced = DeflectionEconomy.quote(purse.available(), direct, fullCount, melee, profile);
        if (!priced.engages()) {
            return Booking.rejected();
        }
        Object reservation = purse.reserve(priced.cost());
        if (reservation == null || !host.active() || DeflectionHosts.findRegistered(host.key()) != host) {
            purse.release(reservation);
            return Booking.rejected();
        }
        return new Booking(purse, reservation, priced);
    }

    public static final class Booking implements AutoCloseable {
        private final MomentumPurse purse;
        private final Object reservation;
        private final DeflectionEconomy.Quote quote;
        private boolean committed;
        private boolean closed;

        private Booking(MomentumPurse purse, Object reservation, DeflectionEconomy.Quote quote) {
            this.purse = purse;
            this.reservation = reservation;
            this.quote = quote;
        }

        private static Booking rejected() {
            return new Booking(null, null, DeflectionEconomy.quote(0.0F, 0.0F, 0, false));
        }

        public boolean acquired() {
            return this.purse != null && this.reservation != null && this.quote != null && this.quote.engages();
        }

        public DeflectionEconomy.Quote quote() {
            return this.quote;
        }

        public boolean commit() {
            if (!this.acquired() || this.closed || this.committed) {
                return this.committed;
            }
            this.committed = this.purse.commit(this.reservation);
            return this.committed;
        }

        @Override
        public void close() {
            if (this.closed) {
                return;
            }
            this.closed = true;
            if (!this.committed && this.purse != null) {
                this.purse.release(this.reservation);
            }
        }
    }

    public static boolean claimOwner(AbstractArrow arrow, DeflectionHost host, ServerLevel level) {
        if (arrow == null || host == null || level == null || !ownedByDaozhang(level, host.ownerId())) {
            return false;
        }
        Entity owner = level.getEntity(host.ownerId());
        if (!(owner instanceof DaozhangEntity caster) || !(arrow.getOwner() instanceof ServerPlayer shooter)
                || !DaozhangWaterThreats.hostilePlayer(caster, shooter)) {
            return false;
        }
        CompoundTag tag = arrow.getPersistentData();
        tag.putUUID(CASTER_KEY, caster.getUUID());
        tag.putUUID(SHOOTER_KEY, shooter.getUUID());
        arrow.setOwner(caster);
        CombatOwnership.transfer(arrow, caster);
        ArrowBook.appendExcluded(tag, caster.getUUID());
        return caster.isAlive();
    }

    public static boolean acceptsArrow(DeflectionHost host, AbstractArrow arrow) {
        ServerLevel level = host == null ? null : host.level();
        if (level == null || !(level.getEntity(host.ownerId()) instanceof DaozhangEntity caster)) {
            return false;
        }
        return DaozhangWaterThreats.accepts(caster, arrow);
    }

    public static boolean affectsBarrier(BarrierBody wall, AbstractArrow arrow) {
        if (wall == null || arrow == null || !(wall.level() instanceof ServerLevel level)) {
            return true;
        }
        if (!(level.getEntity(wall.ownerId()) instanceof DaozhangEntity caster)) {
            return true;
        }
        return DaozhangWaterThreats.accepts(caster, arrow);
    }

    public static boolean stillUsable(ServerLevel level, UUID ownerId) {
        if (!ownedByDaozhang(level, ownerId)) {
            return false;
        }
        Entity owner = level.getEntity(ownerId);
        return owner instanceof DaozhangEntity caster && caster.isAlive() && !caster.isRemoved()
                && DaozhangWaterAccount.ownerUsable(level, ownerId);
    }

    public static boolean recheckCaptured(AbstractArrow arrow, UUID ownerId) {
        if (arrow == null || arrow.level().isClientSide() || !(arrow.level() instanceof ServerLevel level)) {
            return true;
        }
        if (!ownedByDaozhang(level, ownerId)) {
            return true;
        }
        CompoundTag tag = arrow.getPersistentData();
        Entity owner = arrow.getOwner();
        UUID shooterId = tag.hasUUID(SHOOTER_KEY) ? tag.getUUID(SHOOTER_KEY) : null;
        if (owner instanceof ServerPlayer player && shooterId != null && !shooterId.equals(player.getUUID())) {
            ArrowCaptureBook.releaseOne(arrow);
            return false;
        }
        if (!allowsArrowDamage(arrow)) {
            ArrowCaptureBook.releaseOne(arrow);
            return false;
        }
        return true;
    }

    public static boolean allowsArrowDamage(AbstractArrow arrow) {
        return allowsArrowDamage(arrow, null);
    }

    public static boolean allowsArrowDamage(AbstractArrow arrow, Entity struck) {
        if (arrow == null) {
            return true;
        }
        CompoundTag tag = arrow.getPersistentData();
        if (!tag.hasUUID(CASTER_KEY) || !tag.hasUUID(SHOOTER_KEY)) {
            return true;
        }
        UUID casterId = tag.getUUID(CASTER_KEY);
        UUID shooterId = tag.getUUID(SHOOTER_KEY);
        Entity owner = arrow.getOwner();
        if (owner instanceof ServerPlayer player && !shooterId.equals(player.getUUID()) && !casterId.equals(player.getUUID())) {
            return true;
        }
        if (!(arrow.level() instanceof ServerLevel level)) {
            return false;
        }
        if (!(level.getEntity(casterId) instanceof DaozhangEntity caster) || !caster.isAlive() || caster.isRemoved()) {
            return false;
        }
        if (!DaozhangWaterThreats.hostilePlayer(caster, level.getEntity(shooterId))) {
            return false;
        }
        if (struck instanceof LivingEntity living && !caster.canHarmWithSpell(living)) {
            return false;
        }
        if (owner instanceof DaozhangEntity daozhang) {
            return caster.getUUID().equals(daozhang.getUUID());
        }
        if (owner instanceof ServerPlayer player) {
            return shooterId.equals(player.getUUID());
        }
        return false;
    }
}
