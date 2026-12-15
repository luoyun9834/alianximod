package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.status.wood.resource.ResourceOrigin;
import com.bslx.XueXiMod.status.wood.resource.SuihuaSnapshot;
import com.bslx.XueXiMod.status.wood.resource.WoodLimits;
import com.bslx.XueXiMod.status.wood.resource.WoodResourceService;
import com.bslx.XueXiMod.status.wood.vine.VineMarkDamage;
import com.bslx.XueXiMod.training.TrainingDamage;
import com.bslx.XueXiMod.network.PeachFlyingVisualPacket;
import com.bslx.XueXiMod.network.PeachGatheredVisualPacket;
import com.bslx.XueXiMod.shu.balance.BalanceService;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitSpec;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneCastGeometry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 飞花、聚瓣、满庭、散春和岁岁枯荣。
 * 取瓣和岁华都先预检；条件不成立时不扣费。强化落英潜力保持为 0。
 */
@Mod.EventBusSubscriber(modid = com.bslx.XueXiMod.XueXiMod.MOD_ID)
public final class PeachCastRuntime {
    private static final Map<UUID, Gather> GATHERS = new ConcurrentHashMap<>();
    private static final Map<UUID, Waves> WAVES = new ConcurrentHashMap<>();
    private static final Map<UUID, Flight> FLIGHTS = new ConcurrentHashMap<>();

    private PeachCastRuntime() {
    }

    /** 同一次施法、同一目标只加一次接触附魔。并行施法各自保存自己的名单。 */
    private static boolean claimContact(Set<UUID> claimed, UUID targetId) {
        return targetId != null && claimed.add(targetId);
    }

    private static double geometry(double base) {
        return PeachCastContext.current().scale(base);
    }

    private static int duration(int base) {
        return PeachCastContext.current().scale(base);
    }

    public static boolean castFlying(ServerPlayer player) {
        if (!PeachCastSupport.ready(player, PeachCastBalance.FLYING)) {
            return false;
        }
        double pickupRadius = PeachCastBalance.size(PeachCastBalance.FLYING, PeachCastBalance.PICKUP_RADIUS,
                PeachCastBalance.DEFAULT_FLYING_PICKUP);
        pickupRadius = geometry(pickupRadius);
        CloneCastGeometry cloneGeometry = CloneCastGeometry.frozenResponse();
        Vec3 pickup = cloneGeometry == null ? player.position() : cloneGeometry.feetPosition();
        List<PeachPetalTake.TakenFragment> fragments = PeachPetalTake.takeDetailed(player, pickup,
                pickupRadius, 1, 1, true);
        if (fragments.isEmpty()) {
            PeachCastSupport.tell(player, "周围没有可取的桃花落英");
            return false;
        }
        PeachPetalTake.TakenFragment fragment = fragments.get(0);
        ServerLevel level = player.serverLevel();
        double travelRange = PeachCastBalance.size(PeachCastBalance.FLYING, PeachCastBalance.TRAVEL_RANGE,
                PeachCastBalance.DEFAULT_FLYING_RANGE);
        travelRange = geometry(travelRange);
        Vec3 eye = cloneGeometry == null ? player.getEyePosition() : cloneGeometry.eyeOrigin();
        Vec3 look = cloneGeometry == null ? player.getLookAngle() : cloneGeometry.lookUnit();
        Vec3 aimPoint = PeachCastContext.current().initialAim() == null
                ? (cloneGeometry == null ? PeachCastSupport.aim(player, travelRange)
                : aimFrom(player, eye, look, travelRange))
                : PeachCastContext.current().initialAim().getBoundingBox().getCenter();
        Vec3 travel = aimPoint.subtract(eye);
        Vec3 direction = travel.lengthSqr() < 1.0E-6d ? look : travel.normalize();
        int petalPieces = fragment.pieces();
        float damage = petalPieces * (float) BalanceService.globalDamageContribution(PeachCastBalance.amount(
                PeachCastBalance.FLYING, PeachCastBalance.DAMAGE_PER_PETAL, PeachCastBalance.DEFAULT_FLYING_DAMAGE)).amount();
        float contact = PeachCastContext.current().contactDamage();
        Vec3 side = castSide(player, direction);
        double speed = PeachCastBodies.speed();
        Vec3 start = eye.add(direction.scale(0.4d));
        TechniqueHitEntity body = PeachCastBodies.shot(level, player, start, direction,
                speed, travelRange, side, fragment);
        if (body != null) {
            UUID shotId = body.getUUID();
            long started = level.getGameTime();
            FLIGHTS.put(shotId, new Flight(player.getUUID(), level.dimension().location().toString(),
                    shotId, start, direction, speed, travelRange, damage, contact, started));
            PeachFlyingVisualPacket begin = new PeachFlyingVisualPacket(PeachFlyingVisualPacket.BEGIN, shotId,
                    body.getId(), fragment.fragmentId(), fragment.pieces(), fragment.lotIndex(),
                    fragment.intervalLow(), fragment.intervalHigh(), fragment.capacityUnits(), fragment.layoutKnown(),
                    fragment.position(), fragment.normal(), fragment.supportHalfAcross(), fragment.supportHalfAlong(),
                    body.position(), direction, side, speed, body.lifetime(), started, Vec3.ZERO,
                    new Vec3(0.0d, 1.0d, 0.0d), started, fragment.layoutRootId());
            PeachFlyingVisualPacket.send(player, body, begin);
        }
        return true;
    }

    public static boolean castGathered(ServerPlayer player) {
        if (!PeachCastSupport.ready(player, PeachCastBalance.GATHERED)) {
            return false;
        }
        Contact contact = blastContact(player);
        if (contact == null || contact.position() == null) {
            PeachCastSupport.tell(player, "没有可定的爆心");
            return false;
        }
        int minimumLots = PeachCastBalance.count(PeachCastBalance.GATHERED, PeachCastBalance.LOWER_LOTS,
                PeachCastBalance.DEFAULT_LOWER_LOTS);
        int maximumLots = Math.max(minimumLots, PeachCastBalance.count(PeachCastBalance.GATHERED,
                PeachCastBalance.UPPER_LOTS, PeachCastBalance.DEFAULT_UPPER_LOTS));
        double pickupRadius = PeachCastBalance.size(PeachCastBalance.GATHERED, PeachCastBalance.PICKUP_RADIUS,
                PeachCastBalance.DEFAULT_GATHERED_PICKUP);
        pickupRadius = geometry(pickupRadius);
        List<PeachPetalTake.TakenFragment> lots = PeachPetalTake.takeDetailed(player, contact.position(), pickupRadius,
                minimumLots, maximumLots, true);
        if (lots.size() < minimumLots) {
            PeachCastSupport.tell(player, "爆心周围的桃花落英不足");
            return false;
        }
                        int delayTicks = PeachCastBalance.count(PeachCastBalance.GATHERED, PeachCastBalance.GATHER_DELAY,
                PeachCastBalance.DEFAULT_GATHER_DELAY);
        delayTicks = duration(delayTicks);
        double blastRadius = geometry(PeachCastBalance.size(PeachCastBalance.GATHERED, PeachCastBalance.BLAST_RADIUS,
                PeachCastBalance.DEFAULT_BLAST_RADIUS));
        float unit = (float) BalanceService.globalDamageContribution(PeachCastBalance.amount(PeachCastBalance.GATHERED,
                PeachCastBalance.DAMAGE_PER_PETAL, PeachCastBalance.DEFAULT_GATHERED_DAMAGE)).amount();
        UUID gatherId = UUID.randomUUID();
        Gather gather = new Gather(gatherId, player.getUUID(),
                player.serverLevel().dimension().location().toString(), contact.position(), contact.normal(),
                lots,
                player.getServer().getTickCount(), player.serverLevel().getGameTime(), delayTicks, blastRadius, unit,
                PeachCastContext.current().contactDamage());
        GATHERS.put(gatherId, gather);
        PeachGatheredVisualPacket.sendNear(player.serverLevel(), contact.position(), player,
                gatherPacket(PeachGatheredVisualPacket.BEGIN, gather));
        return true;
    }

    public static boolean castCrimson(ServerPlayer player) {
        return castSword(player, PeachCastBalance.CRIMSON, true);
    }

    public static boolean castReturning(ServerPlayer player) {
        return castSword(player, PeachCastBalance.RETURNING, false);
    }

    public static boolean castKurong(ServerPlayer player) {
        if (!PeachCastSupport.ready(player, PeachCastBalance.KURONG)) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        SuihuaSnapshot current = WoodResourceService.readSuihua(level.getServer(), player.getUUID());
        if (current.total() < WoodLimits.FULL_UNITS) {
            PeachCastSupport.tell(player, "岁华未满三度");
            return false;
        }
        PeachCastContext context = PeachCastContext.current();
        Vec3 frozen = context.anchor() != null ? context.anchor() : PeachCastContext.frozenLanding();
        Vec3 center = PeachCastSupport.frozenOrGround(level, player, frozen,
                geometry(PeachCastBalance.size(PeachCastBalance.KURONG, PeachCastBalance.CAST_RANGE,
                        PeachCastBalance.DEFAULT_KURONG_RANGE)));
        if (center == null) {
            PeachCastSupport.tell(player, "没有可定的地面");
            return false;
        }
        Vec3 facing = PeachCastSupport.horizontal(player.getLookAngle());
        int lotsPerDegree = PeachCastBalance.nonNegative(PeachCastBalance.KURONG,
                PeachCastBalance.LOTS_PER_DEGREE, PeachCastBalance.DEFAULT_LOTS_PER_DEGREE);
        int promisedLots = promisedLots(current, lotsPerDegree);
        List<Vec3> spots = promisedLots <= 0 ? List.of() : enhancedSpots(level, center, facing, promisedLots);
        if (promisedLots > 0 && !PeachPetalPublish.supported(level, spots)) {
            PeachCastSupport.tell(player, "落英没有可承托的地面");
            return false;
        }
        com.bslx.XueXiMod.status.wood.resource.CreateResult published = promisedLots <= 0
                ? null : publishEnhanced(player, level, spots);
        if (promisedLots > 0 && (published == null || !published.accepted())) {
            PeachCastSupport.tell(player, "强化落英未能落下");
            return false;
        }
        Optional<SuihuaSnapshot> spent = WoodResourceService.consumeFullPrepared(player,
                snapshot -> snapshot.total() >= WoodLimits.FULL_UNITS);
        if (spent.isEmpty()) {
            PeachPetalPublish.rollback(player, published);
            PeachCastSupport.tell(player, "岁华未满三度");
            return false;
        }
        if (published != null) {
            PeachBranchRuntime.syncPublished(player, published.fragments());
        }
        SuihuaSnapshot source = spent.get();
        double peachShare = source.total() <= 0 ? 0.0d : source.peach() / (double) source.total();
        double bloomRadius = geometry(PeachCastBalance.size(PeachCastBalance.KURONG, PeachCastBalance.BLOOM_RADIUS,
                PeachCastBalance.DEFAULT_BLOOM_RADIUS));
        if (peachShare > 0.0d) {
            float plainDamage = (float) (PeachCastBalance.amount(PeachCastBalance.KURONG,
                    PeachCastBalance.PURE_DAMAGE, PeachCastBalance.DEFAULT_PURE_DAMAGE) * peachShare);
            float markedDamage = (float) (PeachCastBalance.amount(PeachCastBalance.KURONG,
                    PeachCastBalance.MARKED_DAMAGE, PeachCastBalance.DEFAULT_MARKED_DAMAGE) * peachShare);
            for (LivingEntity target : PeachCastSupport.around(level, player, center, bloomRadius)) {
                boolean marked = PeachBranchRuntime.marked(player, target);
                hurt(PeachCastBalance.KURONG, target, player.getUUID(), marked ? markedDamage : plainDamage);
                if (marked) {
                    PeachBranchRuntime.settleWithKurong(player, target);
                }
            }
        }
        PeachCastBodies.petals(level, center.add(0.0d, 1.0d, 0.0d), 48, 1.4d);
        return true;
    }

    private static int promisedLots(SuihuaSnapshot source, int lotsPerDegree) {
        if (source == null || source.peach() <= 0 || lotsPerDegree <= 0) {
            return 0;
        }
        long units = (long) source.peach() * lotsPerDegree;
        long rounded = (units + WoodLimits.UNITS_PER_DEGREE / 2L) / WoodLimits.UNITS_PER_DEGREE;
        return (int) Math.min(Integer.MAX_VALUE, rounded);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer watcher) || !(event.getTarget() instanceof ServerPlayer caster)
                || !(caster.level() instanceof ServerLevel level)) {
            return;
        }
        for (Gather gather : GATHERS.values()) {
            if (!gather.ownerId.equals(caster.getUUID())
                    || !level.dimension().location().toString().equals(gather.dimensionId)) {
                continue;
            }
            PeachGatheredVisualPacket.sendTo(watcher, gatherPacket(PeachGatheredVisualPacket.BEGIN, gather));
        }
    }

    static void resendGathered(ServerPlayer watcher) {
        if (watcher == null || watcher.serverLevel() == null) {
            return;
        }
        String dimensionId = watcher.serverLevel().dimension().location().toString();
        for (Gather gather : GATHERS.values()) {
            if (dimensionId.equals(gather.dimensionId)) {
                PeachGatheredVisualPacket.sendTo(watcher, gatherPacket(PeachGatheredVisualPacket.BEGIN, gather));
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer() == null) {
            return;
        }
        int serverTick = event.getServer().getTickCount();
        tickFlights(event.getServer());
        tickGathers(event.getServer(), serverTick);
        tickWaves(event.getServer(), serverTick);
        for (ServerLevel level : event.getServer().getAllLevels()) {
            PeachTreeRuntime.tick(level);
            PeachReturnStreams.tick(level);
        }
    }

    private static void tickGathers(net.minecraft.server.MinecraftServer server, int serverTick) {
        Iterator<Gather> gathers = GATHERS.values().iterator();
        while (gathers.hasNext()) {
            Gather gather = gathers.next();
            int age = serverTick - gather.startedServerTick;
            if (age < 0) {
                continue;
            }
            if (!gather.settled && age >= gather.delayTicks) {
                gather.settled = true;
                settleGather(server, gather);
            }
            if (age < gather.visualTicks()) {
                continue;
            }
            gathers.remove();
            ServerLevel gatherLevel = findLevel(server, gather.dimensionId);
            ServerPlayer player = server.getPlayerList().getPlayer(gather.ownerId);
            if (gatherLevel != null) {
                PeachGatheredVisualPacket.sendNear(gatherLevel, gather.center, player,
                        gatherPacket(PeachGatheredVisualPacket.CLEAR, gather));
            }
        }
    }

    private static void settleGather(net.minecraft.server.MinecraftServer server, Gather gather) {
        ServerPlayer player = server.getPlayerList().getPlayer(gather.ownerId);
        if (player == null || !player.isAlive() || !(player.level() instanceof ServerLevel level)
                || !level.dimension().location().toString().equals(gather.dimensionId)) {
            return;
        }
        float damage = gather.pieces() * gather.unitDamage;
        for (LivingEntity target : PeachCastSupport.around(level, player, gather.center, gather.blastRadius)) {
            float struck = damage;
            if (claimContact(gather.contacted, target.getUUID())) {
                struck += gather.contactDamage;
            }
            hurtAttributed(PeachCastBalance.GATHERED, target, player.getUUID(), struck, damage, gather.trainingCastId);
        }
        PeachCastBodies.petals(level, gather.center, 24, 0.7d);
    }

    private static void tickWaves(net.minecraft.server.MinecraftServer server, int serverTick) {
        Iterator<Waves> waves = WAVES.values().iterator();
        while (waves.hasNext()) {
            Waves pending = waves.next();
            ServerPlayer player = server.getPlayerList().getPlayer(pending.ownerId);
            if (player == null || !player.isAlive() || !(player.level() instanceof ServerLevel level)
                    || !level.dimension().location().toString().equals(pending.dimensionId)) {
                waves.remove();
                continue;
            }
            if (serverTick < pending.nextTick) {
                continue;
            }
            if (pending.index >= pending.petalGroups.size()) {
                if (!pending.crimson || pending.retainUntil <= 0 || serverTick >= pending.retainUntil) {
                    waves.remove();
                }
                continue;
            }
            releaseWave(player, pending, pending.petalGroups.get(pending.index));
            pending.index++;
            pending.nextTick = serverTick + pending.gapTicks;
            if (pending.index >= pending.petalGroups.size()) {
                if (pending.crimson) {
                    pending.retainUntil = serverTick + pending.travelTicks();
                } else {
                    waves.remove();
                }
            }
        }
    }

    private static boolean castSword(ServerPlayer player, String techniqueId, boolean crimson) {
        if (!PeachCastSupport.ready(player, techniqueId)) {
            return false;
        }
        int minimumLots = PeachCastBalance.count(techniqueId, PeachCastBalance.LOWER_WAVE_LOTS,
                PeachCastBalance.DEFAULT_LOWER_WAVE_LOTS);
        int maximumLots = Math.max(minimumLots, PeachCastBalance.count(techniqueId,
                PeachCastBalance.UPPER_WAVE_LOTS, PeachCastBalance.DEFAULT_UPPER_WAVE_LOTS));
        double reach = PeachCastBalance.size(techniqueId, PeachCastBalance.WAVE_REACH,
                PeachCastBalance.DEFAULT_WAVE_REACH);
        reach = geometry(reach);
        double lane = crimson
                ? geometry(PeachCastBalance.size(techniqueId, PeachCastBalance.WAVE_WIDTH, PeachCastBalance.DEFAULT_WAVE_WIDTH)) * 0.5d
                : geometry(PeachCastBalance.size(techniqueId, PeachCastBalance.RETURN_HALF_WIDTH, PeachCastBalance.DEFAULT_RETURN_HALF_WIDTH));
        Vec3 facing = PeachCastSupport.horizontal(player.getLookAngle());
        Vec3 origin = player.position();
        List<PeachPetalTake.TakenLot> lots = PeachPetalTake.takeLane(player, origin, facing, reach, lane,
                minimumLots, maximumLots, false);
        if (lots.size() < minimumLots) {
            PeachCastSupport.tell(player, "剑路上的桃花落英不足");
            return false;
        }
        List<Integer> groups = new ArrayList<>();
        if (crimson) {
            int groupSize = PeachCastBalance.count(techniqueId, PeachCastBalance.WAVE_GROUP,
                    PeachCastBalance.DEFAULT_WAVE_GROUP);
            int cursor = 0;
            while (cursor < lots.size()) {
                int count = Math.min(groupSize, lots.size() - cursor);
                int pieces = 0;
                for (int index = 0; index < count; index++) {
                    pieces += lots.get(cursor + index).pieces();
                }
                groups.add(pieces);
                cursor += count;
            }
        } else {
            int pieces = 0;
            for (PeachPetalTake.TakenLot lot : lots) {
                pieces += lot.pieces();
            }
            groups.add(pieces);
        }
        UUID waveId = UUID.randomUUID();
        WAVES.put(waveId, new Waves(waveId, player.getUUID(), techniqueId, crimson, facing,
                origin, groups, player.getServer().getTickCount(),
                player.serverLevel().dimension().location().toString()));
        return true;
    }

    private static void releaseWave(ServerPlayer player, Waves pending, int petalPieces) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 start = pending.origin.add(pending.facing.scale(pending.lead));
        if (pending.crimson) {
            PeachCastBodies.wave(level, player, pending.waveId, start, pending.facing, pending.speed, pending.reach,
                    pending.width, petalPieces, pending.index);
            return;
        }
        PeachReturnStreams.open(player, start, pending.facing, pending.reach, pending.width, pending.lifeTicks,
                pending.passLimit, petalPieces, pending.contacted, pending.contactDamage, pending.unitDamage,
                pending.trainingCastId);
    }

    private static void tickFlights(net.minecraft.server.MinecraftServer server) {
        Iterator<Flight> flights = FLIGHTS.values().iterator();
        while (flights.hasNext()) {
            Flight flight = flights.next();
            ServerLevel level = null;
            for (ServerLevel candidate : server.getAllLevels()) {
                if (candidate.dimension().location().toString().equals(flight.dimensionId)) {
                    level = candidate;
                    break;
                }
            }
            ServerPlayer player = server.getPlayerList().getPlayer(flight.ownerId);
            if (level == null || player == null || !player.isAlive()) {
                flights.remove();
                continue;
            }
            if (player.serverLevel() != level) {
                flights.remove();
                continue;
            }
            long age = level.getGameTime() - flight.started;
            if (age < 0L) {
                continue;
            }
            double traveled = Math.min(flight.range, age * flight.speed);
            double previous = Math.min(flight.range, Math.max(0L, age - 1L) * flight.speed);
            Vec3 from = flight.start.add(flight.direction.scale(previous));
            Vec3 flightEnd = flight.start.add(flight.direction.scale(traveled));
            var block = level.clip(new ClipContext(from, flightEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            double blockDistance = block.getType() == HitResult.Type.BLOCK ? from.distanceTo(block.getLocation()) : Double.MAX_VALUE;
            LivingEntity target = PeachCastSupport.firstAlong(player, from, flightEnd, blockDistance);
            if (target != null) {
                hurtAttributed(PeachCastBalance.FLYING, target, player.getUUID(),
                        flight.damage + flight.contactDamage, flight.damage, flight.trainingCastId);
                flights.remove();
                continue;
            }
            if (block.getType() == HitResult.Type.BLOCK || traveled >= flight.range - 1.0E-4d) {
                flights.remove();
            }
        }
    }

    static void noteWaveHit(ServerPlayer player, UUID waveId, LivingEntity target, int waveIndex, int petalPieces) {
        Waves pending = waveId == null ? null : WAVES.get(waveId);
        if (pending == null || player == null || target == null || !pending.ownerId.equals(player.getUUID())
                || !(target.level() instanceof ServerLevel level)
                || !level.dimension().location().toString().equals(pending.dimensionId)
                || !PeachCastSupport.legal(player, target)) {
            return;
        }
        UUID targetId = target.getUUID();
        WaveHit hit = pending.hits.computeIfAbsent(targetId, ignored -> new WaveHit());
        if (hit.lastWave == waveIndex) {
            return;
        }
        boolean firstWave = claimContact(pending.contacted, targetId);
        hit.streak = hit.lastWave == waveIndex - 1 ? Math.min(3, hit.streak + 1) : 1;
        hit.lastWave = waveIndex;
        float struck = pending.unitDamage * petalPieces * hit.streak;
        if (firstWave) {
            struck += pending.contactDamage;
        }
        float directDamage = pending.unitDamage * petalPieces * hit.streak;
        hurtAttributed(pending.techniqueId, target, player.getUUID(), struck, directDamage, pending.trainingCastId);
    }

    static boolean hurtAttributed(String techniqueId, LivingEntity target, UUID casterId,
                               float amount, float directAmount, UUID trainingCastId) {
        float sent = Math.max(0.0F, amount);
        float direct = Math.min(Math.max(0.0F, directAmount), sent);
        if (trainingCastId != null && casterId != null && direct > 0.0F
                && techniqueId != null && !techniqueId.isBlank()) {
            return VineMarkDamage.peach(target, casterId, sent,
                    new TrainingDamage.Part(casterId, trainingCastId, techniqueId, "wood", direct));
        }
        return VineMarkDamage.peach(target, casterId, sent);
    }

    static float hurt(String techniqueId, LivingEntity target, UUID casterId, float raw) {
        float amount = (float) BalanceService.globalDamageContribution(raw).amount();
        PeachCastContext context = PeachCastContext.current();
        float contact = Math.max(0.0F, context.contactDamage());
        float sent = amount + contact;
        hurtAttributed(techniqueId, target, casterId, sent, amount, TrainingDamage.currentCastId());
        return sent;
    }

    private static Vec3 aimFrom(ServerPlayer player, Vec3 eye, Vec3 look, double range) {
        Vec3 end = eye.add(look.scale(range));
        LivingEntity body = aimedBody(player, eye, end, Double.MAX_VALUE);
        if (body != null) {
            return body.getBoundingBox().getCenter();
        }
        BlockHitResult block = player.serverLevel().clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return block.getType() == HitResult.Type.BLOCK ? block.getLocation() : end;
    }

    private static LivingEntity aimedBody(ServerPlayer player, Vec3 eye, Vec3 end, double blockDistanceSquared) {
        AABB bounds = new AABB(eye, end).inflate(1.0D);
        LivingEntity closest = null;
        double best = Math.min(eye.distanceToSqr(end), blockDistanceSquared);
        for (LivingEntity candidate : player.serverLevel().getEntitiesOfClass(LivingEntity.class, bounds,
                target -> PeachCastSupport.legal(player, target))) {
            double distance = eye.distanceToSqr(candidate.getBoundingBox().getCenter());
            if (distance < best) {
                best = distance;
                closest = candidate;
            }
        }
        return closest;
    }

    private static Vec3 castSide(ServerPlayer player, Vec3 direction) {
        Vec3 hinted = direction.cross(new Vec3(0.0d, 1.0d, 0.0d));
        if (hinted.lengthSqr() < 1.0E-6d) {
            hinted = player.getLookAngle().cross(new Vec3(0.0d, 1.0d, 0.0d));
        }
        if (hinted.lengthSqr() < 1.0E-6d) {
            return new Vec3(1.0d, 0.0d, 0.0d);
        }
        return hinted.normalize();
    }

    private static Contact blastContact(ServerPlayer player) {
        Vec3 frozen = PeachCastContext.current().anchor();
        if (frozen == null) {
            frozen = PeachCastContext.frozenLanding();
        }
        if (frozen != null) {
            return contactAt(player.serverLevel(), player, frozen);
        }
        CloneCastGeometry cloneGeometry = CloneCastGeometry.frozenResponse();
        Vec3 eye = cloneGeometry == null ? player.getEyePosition() : cloneGeometry.eyeOrigin();
        Vec3 look = cloneGeometry == null ? player.getLookAngle() : cloneGeometry.lookUnit();
        double centerRange = PeachCastBalance.size(PeachCastBalance.GATHERED, PeachCastBalance.CENTER_RANGE,
                PeachCastBalance.DEFAULT_CENTER_RANGE);
        centerRange = geometry(centerRange);
        Vec3 end = eye.add(look.scale(centerRange));
        BlockHitResult blockHit = player.serverLevel().clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double blockDistance = blockHit.getType() == HitResult.Type.BLOCK
                ? eye.distanceToSqr(blockHit.getLocation()) : Double.MAX_VALUE;
        net.minecraft.world.entity.Entity struck = null;
        if (cloneGeometry == null) {
            var entityHit = PeachCastSupport.entityBefore(player, end, blockDistance);
            struck = entityHit == null ? null : entityHit.getEntity();
        } else {
            struck = aimedBody(player, eye, end, blockDistance);
        }
        if (struck != null) {
            Vec3 landing = PeachPetalPublish.landing(player.serverLevel(), struck.position(), null);
            return landing == null ? null : contactAt(player.serverLevel(), player, landing);
        }
        if (blockHit.getType() == HitResult.Type.BLOCK) {
            Vec3 normal = Vec3.atLowerCornerOf(blockHit.getDirection().getNormal());
            return new Contact(blockHit.getLocation(), normal.lengthSqr() < 1.0E-8d
                    ? new Vec3(0.0d, 1.0d, 0.0d) : normal.normalize());
        }
        double groundSearch = PeachCastBalance.size(PeachCastBalance.GATHERED, PeachCastBalance.GROUND_SEARCH,
                PeachCastBalance.DEFAULT_GROUND_SEARCH);
        groundSearch = geometry(groundSearch);
        BlockHitResult belowHit = player.serverLevel().clip(new ClipContext(end,
                end.subtract(0.0d, groundSearch, 0.0d), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        if (belowHit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        Vec3 normal = Vec3.atLowerCornerOf(belowHit.getDirection().getNormal());
        return new Contact(belowHit.getLocation(), normal.lengthSqr() < 1.0E-8d
                ? new Vec3(0.0d, 1.0d, 0.0d) : normal.normalize());
    }

    private static Contact contactAt(ServerLevel level, ServerPlayer player, Vec3 position) {
        if (level == null || player == null || position == null) {
            return null;
        }
        BlockHitResult hit = level.clip(new ClipContext(position.add(0.0d, 0.2d, 0.0d),
                position.subtract(0.0d, 0.8d, 0.0d), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return new Contact(position, new Vec3(0.0d, 1.0d, 0.0d));
        }
        Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        return new Contact(position, normal.lengthSqr() < 1.0E-8d ? new Vec3(0.0d, 1.0d, 0.0d) : normal.normalize());
    }

    private static ServerLevel findLevel(net.minecraft.server.MinecraftServer server, String dimensionId) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().location().toString().equals(dimensionId)) {
                return level;
            }
        }
        return null;
    }

    private static PeachGatheredVisualPacket gatherPacket(int kind, Gather gather) {
        List<PeachGatheredVisualPacket.LotFact> facts = new ArrayList<>();
        for (PeachPetalTake.TakenFragment fragment : gather.fragments) {
            facts.add(new PeachGatheredVisualPacket.LotFact(fragment.fragmentId(), fragment.pieces(),
                    fragment.lotIndex(), fragment.intervalLow(), fragment.intervalHigh(), fragment.capacityUnits(),
                    fragment.layoutKnown(), fragment.position(), fragment.normal(), fragment.supportHalfAcross(),
                    fragment.supportHalfAlong(), fragment.layoutRootId()));
        }
        return new PeachGatheredVisualPacket(kind, gather.gatherId, gather.dimensionId, gather.center, gather.centerNormal,
                gather.startGameTime, gather.delayTicks, facts);
    }

    private static List<Vec3> enhancedSpots(ServerLevel level, Vec3 center, Vec3 facing, int lotCount) {
        List<Vec3> spots = new ArrayList<>();
        int perBand = Math.max(1, (lotCount + 2) / 3);
        for (int index = 0; index < lotCount; index++) {
            int band = index / perBand;
            int column = index % perBand;
            int columns = Math.min(perBand, lotCount - band * perBand);
            double ahead = (band - 1) * geometry(2.4d);
            double side = (column - (columns - 1) * 0.5d) * geometry(1.3d);
            Vec3 wanted = center.add(facing.scale(ahead)).add(PeachCastSupport.sideways(facing).scale(side));
            Vec3 landed = PeachPetalPublish.landing(level, wanted, null);
            if (landed == null) {
                return List.of();
            }
            spots.add(landed);
        }
        return spots;
    }

    private static com.bslx.XueXiMod.status.wood.resource.CreateResult publishEnhanced(ServerPlayer player,
                                                                                      ServerLevel level, List<Vec3> spots) {
        int petalPieces = PeachCastBalance.count(PeachCastBalance.KURONG, PeachCastBalance.ENHANCED_PETALS,
                PeachCastBalance.DEFAULT_ENHANCED_PETALS);
        int lifeTicks = PeachCastBalance.count(PeachCastBalance.KURONG, PeachCastBalance.FALLEN_LIFE,
                PeachCastBalance.DEFAULT_FALLEN_LIFE);
        return PeachPetalPublish.publishLots(player, level, spots, petalPieces, duration(lifeTicks),
                ResourceOrigin.ENHANCED, 0);
    }

    private static final class Gather {
        private final UUID gatherId;
        private final UUID ownerId;
        private final String dimensionId;
        private final Vec3 center;
        private final Vec3 centerNormal;
        private final List<PeachPetalTake.TakenFragment> fragments;
        private final int startedServerTick;
        private final long startGameTime;
        private final int delayTicks;
        private final double blastRadius;
        private final float unitDamage;
        private final float contactDamage;
        private final UUID trainingCastId;
        private final Set<UUID> contacted = ConcurrentHashMap.newKeySet();
        private boolean settled;

        private Gather(UUID gatherId, UUID ownerId, String dimensionId, Vec3 center, Vec3 centerNormal,
                       List<PeachPetalTake.TakenFragment> fragments, int startedServerTick, long startGameTime,
                       int delayTicks, double blastRadius, float unitDamage, float contactDamage) {
            this.gatherId = gatherId;
            this.ownerId = ownerId;
            this.dimensionId = dimensionId;
            this.center = center;
            this.centerNormal = centerNormal;
            this.fragments = List.copyOf(fragments);
            this.startedServerTick = startedServerTick;
            this.startGameTime = startGameTime;
            this.delayTicks = Math.max(0, delayTicks);
            this.blastRadius = blastRadius;
            this.unitDamage = unitDamage;
            this.contactDamage = Math.max(0f, contactDamage);
            this.trainingCastId = TrainingDamage.currentCastId();
        }

        private int visualTicks() {
            int longest = this.delayTicks + 8;
            for (int index = 0; index < this.fragments.size(); index++) {
                PeachPetalTake.TakenFragment fragment = this.fragments.get(index);
                int pieces = Math.max(0, Math.min(6, fragment.pieces()));
                for (int piece = 0; piece < pieces; piece++) {
                    int visualBand = Math.floorMod(new int[] {2, 4, 0, 5, 3, 1}[piece] + 2 * index, 3);
                    int end = 16 + (visualBand == 1 ? 2 : 0) + Math.floorMod(piece * 3 + index * 2, 5);
                    longest = Math.max(longest, end + 1);
                }
            }
            return longest;
        }

        private int pieces() {
            int total = 0;
            for (PeachPetalTake.TakenFragment fragment : this.fragments) {
                total += Math.max(0, fragment.pieces());
            }
            return total;
        }
    }

    private record Contact(Vec3 position, Vec3 normal) {
    }

    private static final class Waves {
        private final UUID waveId;
        private final UUID ownerId;
        private final String dimensionId;
        private final String techniqueId;
        private final boolean crimson;
        private final Vec3 facing;
        private final Vec3 origin;
        private final List<Integer> petalGroups;
        private final double reach;
        private final double width;
        private final double speed;
        private final double lead;
        private final int lifeTicks;
        private final int passLimit;
        private final int gapTicks;
        private final float unitDamage;
        private final Map<UUID, WaveHit> hits = new HashMap<>();
        private int nextTick;
        private int index;
        private final float contactDamage;
        private final UUID trainingCastId;
        private final Set<UUID> contacted = ConcurrentHashMap.newKeySet();
        private int retainUntil;

        private Waves(UUID waveId, UUID ownerId, String techniqueId, boolean crimson, Vec3 facing, Vec3 origin,
                      List<Integer> petalGroups, int nextTick, String dimensionId) {
            PeachCastContext context = PeachCastContext.current();
            this.waveId = waveId;
            this.ownerId = ownerId;
            this.dimensionId = dimensionId;
            this.techniqueId = techniqueId;
            this.crimson = crimson;
            this.facing = facing;
            this.origin = origin;
            this.petalGroups = petalGroups;
            this.nextTick = nextTick;
            this.reach = context.scale(PeachCastBalance.size(techniqueId,
                    crimson ? PeachCastBalance.WAVE_REACH : PeachCastBalance.RETURN_REACH,
                    crimson ? PeachCastBalance.DEFAULT_WAVE_REACH : PeachCastBalance.DEFAULT_RETURN_REACH));
            this.width = context.scale(PeachCastBalance.size(techniqueId,
                    crimson ? PeachCastBalance.WAVE_WIDTH : PeachCastBalance.RETURN_HALF_WIDTH,
                    crimson ? PeachCastBalance.DEFAULT_WAVE_WIDTH : PeachCastBalance.DEFAULT_RETURN_HALF_WIDTH));
            this.speed = PeachCastBalance.size(techniqueId, PeachCastBalance.WAVE_SPEED, PeachCastBalance.DEFAULT_WAVE_SPEED);
            this.lead = Math.max(0.05d, context.multiplier());
            this.lifeTicks = context.scale(PeachCastBalance.count(techniqueId, PeachCastBalance.RETURN_LIFE,
                    PeachCastBalance.DEFAULT_RETURN_LIFE));
            this.passLimit = PeachCastBalance.count(techniqueId, PeachCastBalance.RETURN_PASSES,
                    PeachCastBalance.DEFAULT_RETURN_PASSES);
            this.gapTicks = crimson ? Math.max(0, context.scale(PeachCastBalance.count(techniqueId,
                    PeachCastBalance.WAVE_GAP, PeachCastBalance.DEFAULT_WAVE_GAP))) : 0;
            this.unitDamage = (float) BalanceService.globalDamageContribution(1.0d).amount();
            this.contactDamage = Math.max(0f, context.contactDamage());
            this.trainingCastId = TrainingDamage.currentCastId();
        }

        private int travelTicks() {
            return Math.max(1, (int) Math.ceil(reach / Math.max(0.05d, speed)));
        }
    }

    private static final class WaveHit {
        private int lastWave = Integer.MIN_VALUE;
        private int streak;
    }

    private static final class Flight {
        private final UUID ownerId;
        private final String dimensionId;
        private final UUID shotId;
        private final Vec3 start;
        private final Vec3 direction;
        private final double speed;
        private final double range;
        private final float damage;
        private final float contactDamage;
        private final long started;
        private final UUID trainingCastId;

        private Flight(UUID ownerId, String dimensionId, UUID shotId, Vec3 start, Vec3 direction,
                       double speed, double range, float damage, float contactDamage, long started) {
            this.ownerId = ownerId;
            this.dimensionId = dimensionId;
            this.shotId = shotId;
            this.start = start;
            this.direction = direction;
            this.speed = speed;
            this.range = range;
            this.damage = damage;
            this.contactDamage = Math.max(0f, contactDamage);
            this.started = started;
            this.trainingCastId = TrainingDamage.currentCastId();
        }
    }
}
