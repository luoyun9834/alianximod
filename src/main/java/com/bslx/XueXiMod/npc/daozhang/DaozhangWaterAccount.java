package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.shu.technique.release.deflection.MomentumPurse;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Iterator;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 道长自己的有限水势，以及玩家主人的现有水势。
 * 旧档没有这个键时回到初始值；玩家仍走原水势账。
 */
public final class DaozhangWaterAccount {
    public static final String STORED_KEY = "WaterMomentum";

    private static final ConcurrentHashMap<UUID, Float> STORED = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Reservation> RESERVED = new ConcurrentHashMap<>();

    private DaozhangWaterAccount() {
    }

    public static void remember(DaozhangEntity caster) {
        if (caster == null || caster.level().isClientSide()) {
            return;
        }
        STORED.putIfAbsent(caster.getUUID(), DaozhangWaterConfig.momentumInitial());
    }

    public static void load(DaozhangEntity caster, CompoundTag tag) {
        if (caster == null || caster.level().isClientSide()) {
            return;
        }
        float stored = tag != null && tag.contains(STORED_KEY)
                ? tag.getFloat(STORED_KEY)
                : DaozhangWaterConfig.momentumInitial();
        STORED.put(caster.getUUID(), clamp(stored));
        releaseReserved(caster.getUUID());
    }

    public static void save(DaozhangEntity caster, CompoundTag tag) {
        if (caster == null || tag == null || caster.level().isClientSide()) {
            return;
        }
        tag.putFloat(STORED_KEY, stored(caster.getUUID()));
    }

    public static void discard(DaozhangEntity caster) {
        if (caster == null) {
            return;
        }
        UUID casterId = caster.getUUID();
        STORED.remove(casterId);
        releaseReserved(casterId);
    }

    public static void grant(DaozhangEntity caster, double amount) {
        if (caster == null || caster.level().isClientSide() || !Double.isFinite(amount) || amount <= 0.0D) {
            return;
        }
        UUID casterId = caster.getUUID();
        STORED.compute(casterId, (ignored, current) -> clamp((current == null ? DaozhangWaterConfig.momentumInitial() : current) + (float) amount));
    }

    public static float available(DaozhangEntity caster) {
        return caster == null ? 0.0F : available(caster.getUUID());
    }

    public static MomentumPurse purse(DaozhangEntity caster) {
        return new DaozhangPurse(caster == null ? null : caster.getUUID());
    }

    /** 道长本人用水势；玩家主人仍用原水势账。其他来源没有账户。 */
    public static MomentumPurse purseFor(ServerLevel level, UUID ownerId) {
        if (level == null || ownerId == null || level.getServer() == null) {
            return null;
        }
        if (level.getEntity(ownerId) instanceof DaozhangEntity caster && caster.isAlive() && !caster.isRemoved()) {
            return purse(caster);
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(ownerId);
        if (player != null && player.isAlive() && player.level() == level) {
            return new PlayerPurse(player);
        }
        return null;
    }

    public static boolean canAfford(ServerLevel level, UUID ownerId, float required) {
        if (!Float.isFinite(required) || required < 0.0F) {
            return false;
        }
        MomentumPurse purse = purseFor(level, ownerId);
        return purse != null && purse.available() + 0.001F >= required;
    }

    public static boolean ownerUsable(ServerLevel level, UUID ownerId) {
        return purseFor(level, ownerId) != null;
    }

    private static float available(UUID casterId) {
        if (casterId == null) {
            return 0.0F;
        }
        float remaining = stored(casterId) - reserved(casterId);
        if (!Float.isFinite(remaining) || remaining <= 0.0F) {
            return 0.0F;
        }
        return remaining;
    }

    private static float stored(UUID casterId) {
        Float stored = STORED.get(casterId);
        return stored == null ? DaozhangWaterConfig.momentumInitial() : clamp(stored);
    }

    private static float reserved(UUID casterId) {
        float total = 0.0F;
        for (Reservation reservation : RESERVED.values()) {
            if (reservation.state == Reservation.State.RESERVED && casterId.equals(reservation.casterId)) {
                total += reservation.amount;
            }
        }
        return total;
    }

    private static void releaseReserved(UUID casterId) {
        Iterator<Reservation> reservations = RESERVED.values().iterator();
        while (reservations.hasNext()) {
            Reservation reservation = reservations.next();
            if (casterId.equals(reservation.casterId) && reservation.state == Reservation.State.RESERVED) {
                reservation.state = Reservation.State.RELEASED;
                reservations.remove();
            }
        }
    }

    private static float clamp(float amount) {
        if (!Float.isFinite(amount) || amount <= 0.0F) {
            return 0.0F;
        }
        float maximum = DaozhangWaterConfig.momentumMaximum();
        return amount > maximum ? maximum : amount;
    }

    private static final class DaozhangPurse implements MomentumPurse {
        private final UUID casterId;

        private DaozhangPurse(UUID casterId) {
            this.casterId = casterId;
        }

        @Override
        public float available() {
            return DaozhangWaterAccount.available(this.casterId);
        }

        @Override
        public Object reserve(float amount) {
            if (this.casterId == null || !Float.isFinite(amount) || amount <= 0.0F) {
                return null;
            }
            if (amount > available() + 0.001F) {
                return null;
            }
            Reservation reservation = new Reservation(this.casterId, amount);
            RESERVED.put(reservation.reservationId, reservation);
            return reservation;
        }

        @Override
        public boolean commit(Object reservation) {
            if (!(reservation instanceof Reservation held) || held.state != Reservation.State.RESERVED) {
                return false;
            }
            if (!held.casterId.equals(this.casterId) || RESERVED.remove(held.reservationId) != held) {
                return false;
            }
            held.state = Reservation.State.COMMITTED;
            STORED.compute(this.casterId, (ignored, current) -> clamp((current == null ? DaozhangWaterConfig.momentumInitial() : current) - held.amount));
            return true;
        }

        @Override
        public void release(Object reservation) {
            if (!(reservation instanceof Reservation held) || held.state != Reservation.State.RESERVED) {
                return;
            }
            if (RESERVED.remove(held.reservationId, held)) {
                held.state = Reservation.State.RELEASED;
            }
        }
    }

    private static final class PlayerPurse implements MomentumPurse {
        private final ServerPlayer player;

        private PlayerPurse(ServerPlayer player) {
            this.player = player;
        }

        @Override
        public float available() {
            return WaterMomentum.available(this.player);
        }

        @Override
        public Object reserve(float amount) {
            WaterMomentum.Hold hold = WaterMomentum.reserve(this.player, amount);
            if (hold == null || !(amount > 0.0F) || !hold.accepted()) {
                WaterMomentum.release(hold);
                return null;
            }
            return hold;
        }

        @Override
        public boolean commit(Object reservation) {
            if (!(reservation instanceof WaterMomentum.Hold hold)) {
                return false;
            }
            return WaterMomentum.commitReserved(this.player, hold);
        }

        @Override
        public void release(Object reservation) {
            if (reservation instanceof WaterMomentum.Hold hold) {
                WaterMomentum.release(hold);
            }
        }
    }

    private static final class Reservation {
        private enum State {
            RESERVED,
            COMMITTED,
            RELEASED
        }

        private final UUID reservationId = UUID.randomUUID();
        private final UUID casterId;
        private final float amount;
        private State state = State.RESERVED;

        private Reservation(UUID casterId, float amount) {
            this.casterId = casterId;
            this.amount = amount;
        }
    }
}
