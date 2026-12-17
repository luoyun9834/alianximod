package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 一次手动开域的预留。同一波复制只提交一次，取消或未发布会放开预留。 */
final class DomainCooldownClaim {
    private final ReservationPort reservation;
    private final List<ReservedHost> reservedHosts;
    private final double reduction;
    private final boolean denied;
    private boolean committed;
    private boolean released;

    private DomainCooldownClaim(ReservationPort reservation, List<ReservedHost> reservedHosts, double reduction, boolean denied) {
        this.reservation = reservation;
        this.reservedHosts = reservedHosts;
        this.reduction = reduction;
        this.denied = denied;
    }

    static DomainCooldownClaim reserve(ServerPlayer player, List<IndependentCooldownRules.HostRef> hosts, double reduction) {
        if (player == null) {
            return reserve(hosts, reduction, (ReservationPort) null);
        }
        return reserve(hosts, reduction, new ReservationPort() {
            @Override
            public boolean tryReserve(String techniqueId, UUID castId) {
                return CastCooldown.tryReserve(player, techniqueId, castId);
            }

            @Override
            public void release(UUID castId) {
                CastCooldown.releaseReservation(player, castId);
            }

            @Override
            public void commit(String techniqueId, UUID castId, int actualLife, double reduction) {
                CastCooldown.commitOpening(player, techniqueId, castId, actualLife, reduction);
            }
        });
    }

    /** 同一次开域按术式编号只占一个施法标识。拒绝时只放开这一次已经占上的标识。 */
    static DomainCooldownClaim reserve(List<IndependentCooldownRules.HostRef> hosts, double reduction,
                                       ReservationPort port) {
        if (port == null || hosts == null || hosts.isEmpty()) {
            return new DomainCooldownClaim(port, List.of(), reduction, false);
        }
        List<ReservedHost> reserved = new ArrayList<>();
        Set<String> reservedTechniques = new HashSet<>();
        for (IndependentCooldownRules.HostRef host : hosts) {
            if (host == null || host.techniqueId() == null) {
                continue;
            }
            ReleaseDefinition definition = ReleaseRegistry.get(host.techniqueId());
            if (definition == null || definition.independentCooldown() == null) {
                continue;
            }
            if (!reservedTechniques.add(host.techniqueId())) {
                continue;
            }
            UUID castId = UUID.randomUUID();
            if (!port.tryReserve(host.techniqueId(), castId)) {
                releaseAll(port, reserved);
                return new DomainCooldownClaim(port, List.of(), reduction, true);
            }
            reserved.add(new ReservedHost(host.techniqueId(), castId));
        }
        return new DomainCooldownClaim(port, List.copyOf(reserved), reduction, false);
    }

    boolean denied() {
        return denied;
    }

    void placed(int actualLife) {
        if (reservation == null || denied || committed || released || reservedHosts.isEmpty() || actualLife < 0) {
            return;
        }
        committed = true;
        for (ReservedHost reservedHost : reservedHosts) {
            reservation.commit(reservedHost.techniqueId(), reservedHost.castId(), actualLife, reduction);
        }
    }

    void release() {
        if (denied || committed || released) {
            return;
        }
        released = true;
        if (reservation != null) {
            releaseAll(reservation, reservedHosts);
        }
    }

    private static void releaseAll(ReservationPort port, List<ReservedHost> reservedHosts) {
        if (port == null || reservedHosts == null) {
            return;
        }
        for (ReservedHost reservedHost : reservedHosts) {
            port.release(reservedHost.castId());
        }
    }

    private record ReservedHost(String techniqueId, UUID castId) {
    }

    interface ReservationPort {
        boolean tryReserve(String techniqueId, UUID castId);

        void release(UUID castId);

        void commit(String techniqueId, UUID castId, int actualLife, double reduction);
    }
}
