package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.status.wood.vine.VineMarkDamage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 散春的单次花流。每片花瓣独立回卷，离开后再接触才重计。 */
final class PeachReturnStreams {
    private static final Map<UUID, Stream> STREAMS = new HashMap<>();

    private PeachReturnStreams() {
    }

    static void open(ServerPlayer player, Vec3 origin, Vec3 facing, double reach, double halfWidth,
                     int lifeTicks, int passLimit, int petalPieces, Set<UUID> sharedContact,
                     float contactDamage, float unitDamage, UUID trainingCastId) {
        if (!(player.level() instanceof ServerLevel level) || petalPieces <= 0 || passLimit <= 0) {
            return;
        }
        long now = level.getGameTime();
        int cycle = Math.max(1, lifeTicks);
        int tail = Math.max(0, petalPieces - 1);
        STREAMS.put(UUID.randomUUID(), new Stream(player.getUUID(), level.dimension().location().toString(),
                origin, facing, reach, halfWidth, now, now + cycle + tail, cycle, passLimit, petalPieces,
                sharedContact, contactDamage, unitDamage, trainingCastId));
        PeachCastBodies.returning(level, player, origin, facing, reach, halfWidth * 2.0d, cycle + tail);
    }

    static void tick(ServerLevel level) {
        long now = level.getGameTime();
        Iterator<Stream> iterator = STREAMS.values().iterator();
        while (iterator.hasNext()) {
            Stream stream = iterator.next();
            if (!level.dimension().location().toString().equals(stream.dimensionId)) {
                continue;
            }
            if (now >= stream.expireGameTime) {
                iterator.remove();
                continue;
            }
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(stream.ownerId);
            if (player == null || !player.isAlive()) {
                iterator.remove();
                continue;
            }
            sweep(level, player, stream);
        }
    }

    private static void sweep(ServerLevel level, ServerPlayer player, Stream stream) {
        Vec3 side = PeachCastSupport.sideways(stream.facing);
        long age = level.getGameTime() - stream.born;
        AABB bounds = new AABB(stream.origin, stream.origin.add(stream.facing.scale(stream.reach)))
                .inflate(stream.halfWidth + 0.8d, 1.4d, stream.halfWidth + 0.8d);
        Set<UUID> seen = new java.util.HashSet<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, bounds,
                candidate -> PeachCastSupport.legal(player, candidate))) {
            seen.add(target.getUUID());
            Vec3 relative = target.position().subtract(stream.origin);
            double ahead = relative.dot(stream.facing);
            double across = relative.dot(side);
            if (ahead < -0.4d || ahead > stream.reach + 0.4d
                    || Math.abs(across) > stream.halfWidth + target.getBbWidth() * 0.5d) {
                release(stream.contacts.get(target.getUUID()));
                continue;
            }
            Map<Integer, Contact> petals = stream.contacts.computeIfAbsent(target.getUUID(), ignored -> new HashMap<>());
            for (int petal = 0; petal < stream.petalPieces; petal++) {
                int delay = petal;
                double localAge = age - delay;
                Contact contact = petals.computeIfAbsent(petal, ignored -> new Contact());
                if (localAge < 0.0d) {
                    contact.touching = false;
                    continue;
                }
                double phase = Math.min(1.0d, localAge / (double) stream.cycleTicks);
                double forward = 0.5d - 0.5d * Math.cos(phase * Math.PI * 2.0d);
                double curl = Math.sin(phase * Math.PI * 2.0d);
                double lane = ((petal % 5) - 2) * stream.halfWidth * 0.28d;
                double lanePhase = (petal % 7) * 0.15d;
                double petalAcross = lane + curl * stream.halfWidth * 0.35d * Math.sin(lanePhase + phase * Math.PI);
                double petalAhead = stream.reach * forward;
                boolean touching = Math.abs(across - petalAcross) <= 0.55d + target.getBbWidth() * 0.25d
                        && Math.abs(ahead - petalAhead) <= 0.8d;
                if (!touching) {
                    contact.touching = false;
                    continue;
                }
                if (contact.touching || contact.passes >= stream.passLimit) {
                    contact.touching = true;
                    continue;
                }
                contact.touching = true;
                contact.passes++;
                float struck = stream.unitDamage;
                if (stream.contacted.add(target.getUUID())) {
                    struck += stream.contactDamage;
                }
                PeachCastRuntime.hurtAttributed(PeachCastBalance.RETURNING, target, player.getUUID(),
                        struck, stream.unitDamage, stream.trainingCastId);
            }
        }
        for (Map.Entry<UUID, Map<Integer, Contact>> entry : stream.contacts.entrySet()) {
            if (!seen.contains(entry.getKey())) {
                release(entry.getValue());
            }
        }
    }

    private static void release(Map<Integer, Contact> petals) {
        if (petals == null) {
            return;
        }
        for (Contact contact : petals.values()) {
            contact.touching = false;
        }
    }

    private static final class Stream {
        private final UUID ownerId;
        private final String dimensionId;
        private final Vec3 origin;
        private final Vec3 facing;
        private final double reach;
        private final double halfWidth;
        private final long born;
        private final long expireGameTime;
        private final int cycleTicks;
        private final int passLimit;
        private final int petalPieces;
        private final float contactDamage;
        private final float unitDamage;
        private final UUID trainingCastId;
        private final Set<UUID> contacted;
        private final Map<UUID, Map<Integer, Contact>> contacts = new HashMap<>();

        private Stream(UUID ownerId, String dimensionId, Vec3 origin, Vec3 facing, double reach, double halfWidth,
                       long born, long expireGameTime, int cycleTicks, int passLimit, int petalPieces,
                       Set<UUID> contacted, float contactDamage, float unitDamage, UUID trainingCastId) {
            this.ownerId = ownerId;
            this.dimensionId = dimensionId;
            this.origin = origin;
            this.facing = facing;
            this.reach = reach;
            this.halfWidth = halfWidth;
            this.born = born;
            this.expireGameTime = expireGameTime;
            this.cycleTicks = Math.max(1, cycleTicks);
            this.passLimit = passLimit;
            this.petalPieces = petalPieces;
            this.contacted = contacted == null ? ConcurrentHashMap.newKeySet() : contacted;
            this.contactDamage = Math.max(0f, contactDamage);
            this.unitDamage = unitDamage > 0f ? unitDamage : 1f;
            this.trainingCastId = trainingCastId;
        }
    }

    private static final class Contact {
        private int passes;
        private boolean touching;
    }
}
