package com.bslx.XueXiMod.shu.technique.release.clone.core;

import com.bslx.XueXiMod.shu.technique.release.cooperative.api.AcceptedRemoteRecall;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.AcceptedReposition;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.ActorFrame;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CancelReason;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CloneDeploymentInput;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CloneDeploymentResult;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CloneStandaloneDeployment;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CooperationActors;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CooperationReservation;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CooperationSettings;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CooperativeStructureLimits;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.FamilyKey;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.MemberKey;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.PreparationState;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RecallAttempt;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RecallKind;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RecallRoute;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RejectedRecall;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RejectedReposition;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RemoteCheckPhase;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RemoteRecall;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RemoteRecallMeter;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RemoteSpaceGrant;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RepositionAttempt;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.RepositionMotion;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.ServerSessionLookup;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.ShortReposition;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.StandaloneDeploymentKind;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.UUID;

/**
 * 分身核心交给整合者的端口。
 * 同一个实例实现协同预约、短距移动、远距归位和普通独立部署。
 * 冻结的 moveLimit 可以大于 8 格；实际位移不超过 8 格才走短距，更远只走一次远距归位。
 * {@code ServerSessionLookup#cloneSessionToken} 必须等于该服务器 {@link CloneRuntime#sessionToken()}。
 */
public final class CloneServerPorts implements CooperationActors, ShortReposition, CloneStandaloneDeployment, RemoteRecall {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final double VERTICAL_AIM = 1.0E-4D;
    private static final double SAME_SPOT = 1.0E-8D;

    private final ServerSessionLookup sessions;

    private CloneServerPorts(ServerSessionLookup sessions) {
        this.sessions = sessions;
    }

    public static CloneServerPorts create(ServerSessionLookup sessions) {
        if (sessions == null) {
            throw new IllegalArgumentException("分身端口缺少服务器会话对照");
        }
        return new CloneServerPorts(sessions);
    }

    @Override
    public CooperationReservation tryReserve(ServerPlayer owner, FamilyKey family, ActorFrame ownerFrame,
                                             CooperationSettings settings, long expiryTick, boolean allowStationary) {
        if (family == null) {
            throw new IllegalArgumentException("协同预约缺少攻击族");
        }
        if (owner == null || ownerFrame == null || settings == null || owner.getServer() == null) {
            return absent(family, expiryTick);
        }
        if (!CloneService.sameThread(owner) || !owner.isAlive() || owner.isRemoved() || owner.hasDisconnected()) {
            return absent(family, expiryTick);
        }
        CloneRuntime runtime = CloneRuntime.get(owner.getServer());
        if (runtime == null || !runtime.accepting() || !sameSession(owner.getServer(), family.serverSession())) {
            return absent(family, expiryTick);
        }
        if (!owner.getUUID().equals(family.ownerId()) || !owner.level().dimension().equals(family.dimension())) {
            return absent(family, expiryTick);
        }
        CloneCooperationHold existing = runtime.holdForFamily(family);
        if (existing != null) {
            CloneRuntimeState held = runtime.stateForCooperation(existing.token);
            if (held != null && held.cooperationHold == existing && !existing.closed) {
                return published(runtime, held, existing);
            }
        }
        if (CloneSourceScope.blocksResponse()) {
            return absent(family, expiryTick, CancelReason.ACTOR_UNAVAILABLE);
        }
        if (runtime.workRemaining() <= 0 || runtime.cooperationFull()) {
            return absent(family, expiryTick, CancelReason.BUDGET_EXHAUSTED);
        }
        long now = runtime.tick();
        long expiry = Math.min(expiryTick, now + CooperativeStructureLimits.UNCOMMITTED_RESERVATION_TICKS);
        if (expiry < now) {
            return absent(family, expiryTick, CancelReason.PREPARE_TIMEOUT);
        }
        EndpointLedger ledger = new EndpointLedger();
        BodyChoice choice = chooseBody(runtime, owner, family, ownerFrame, settings, allowStationary, ledger);
        if (choice == null) {
            return absent(family, expiry, ledger.failure);
        }
        CloneRuntimeState state = choice.state;
        CancelReason problem = availabilityProblem(state, owner, family);
        // 远距已在同一调用栈中验证并消耗了通道和搬移预算。原地响应只占预约预算。
        if (problem != null || runtime.cooperationFull() || (!choice.remotePlaced && !runtime.trySpendWork())) {
            if (choice.plan != null) {
                cancel(choice.plan);
            }
            return absent(family, expiry, problem != null ? problem : CancelReason.BUDGET_EXHAUSTED);
        }
        CloneCooperationHold hold = new CloneCooperationHold(UUID.randomUUID(), family, state.actorGeneration, expiry,
                now, settings.prepareTicks(), ownerFrame.aim(), choice.ownerOffset, choice.feet, settings.selectionRadius());
        hold.reposition = choice.plan;
        CloneRepositionPlan stored = choice.plan == null ? null : runtime.repositionPlan(choice.plan.planId());
        hold.arrived = choice.plan == null || (stored != null && stored.arrived());
        runtime.trackCooperation(state, hold);
        if (hold.arrived) {
            faceShared(state.actor, hold.sharedAim);
        }
        return published(runtime, state, hold);
    }

    @Override
    public PreparationState advance(ServerLevel level, CooperationReservation reservation, ActorFrame currentOwnerFrame,
                                    long tick) {
        Resolved resolved = resolve(level, reservation);
        if (resolved == null) {
            return new PreparationState(false, CancelReason.ACTOR_UNAVAILABLE);
        }
        CloneCooperationHold hold = resolved.hold;
        if (!bodyReady(resolved, currentOwnerFrame)) {
            return failed(resolved, CancelReason.ACTOR_UNAVAILABLE);
        }
        if (hold.arrived) {
            return PreparationState.READY;
        }
        if (hold.advanceCount >= hold.prepareTicks || resolved.runtime.tick() > hold.expiryTick
                || resolved.runtime.tick() > hold.openedTick + hold.prepareTicks) {
            return failed(resolved, CancelReason.PREPARE_TIMEOUT);
        }
        CloneRepositionPlan stored = hold.reposition == null
                ? null : resolved.runtime.repositionPlan(hold.reposition.planId());
        if (stored == null) {
            return failed(resolved, CancelReason.ACTOR_UNAVAILABLE);
        }
        if (stored.lastAdvancedTick == tick) {
            return PreparationState.PREPARING;
        }
        if (!resolved.runtime.trySpendWork()) {
            return failed(resolved, CancelReason.BUDGET_EXHAUSTED);
        }
        hold.advanceCount++;
        RepositionMotion motion = advance(level, hold.reposition, tick);
        if (motion == RepositionMotion.FAILED) {
            return failed(resolved, stored.failure == null ? CancelReason.ACTOR_UNAVAILABLE : stored.failure);
        }
        if (motion == RepositionMotion.ARRIVED) {
            hold.arrived = true;
            faceShared(resolved.state.actor, hold.sharedAim);
            return PreparationState.READY;
        }
        return hold.advanceCount >= hold.prepareTicks
                ? failed(resolved, CancelReason.PREPARE_TIMEOUT) : PreparationState.PREPARING;
    }

    private static PreparationState failed(Resolved resolved, CancelReason failure) {
        resolved.runtime.releaseCooperation(resolved.state, resolved.hold.committed);
        return new PreparationState(false, failure);
    }

    @Override
    public Optional<ActorFrame> readyFrame(CooperationReservation reservation) {
        if (reservation == null || !reservation.actorPresent() || reservation.body() == null) {
            return Optional.empty();
        }
        CloneRuntime runtime = CloneRuntime.runtimeForSession(reservation.body().sessionToken());
        if (runtime == null) {
            return Optional.empty();
        }
        CloneRuntimeState state = runtime.stateForCooperation(reservation.token());
        CloneCooperationHold hold = state == null ? null : state.cooperationHold;
        if (hold == null || hold.closed || !hold.arrived || !hold.token.equals(reservation.token())) {
            return Optional.empty();
        }
        CloneEntity actor = state.actor;
        if (actor == null || !actor.isAlive() || actor.isRemoved()) {
            return Optional.empty();
        }
        return Optional.of(cloneFrame(actor, hold.sharedAim));
    }

    @Override
    @Nullable
    public CancelReason validationProblem(CooperationReservation reservation, ActorFrame ownerFrame) {
        CloneRuntimeState state = holdState(reservation);
        if (state == null || state.cooperationHold == null || !CloneBodySweep.movableOrdinary(state)
                || state.response != CloneResponseState.RESERVED || CloneSourceScope.blocksResponse()) {
            return CancelReason.ACTOR_UNAVAILABLE;
        }
        CloneRuntime runtime = CloneRuntime.runtimeForSession(reservation.body().sessionToken());
        CloneCooperationHold hold = state.cooperationHold;
        if (runtime == null || !runtime.accepting() || !sameSession(runtime.server(), hold.family.serverSession())
                || !state.ownerId.equals(ownerFrame.actorId()) || !state.dimension.equals(hold.family.dimension())) {
            return CancelReason.ACTOR_UNAVAILABLE;
        }
        if (!hold.arrived || (!hold.committed && runtime.tick() > hold.expiryTick)) {
            return CancelReason.PREPARE_TIMEOUT;
        }
        ServerPlayer owner = runtime.server().getPlayerList().getPlayer(state.ownerId);
        CloneEntity actor = state.actor;
        if (owner == null || !owner.isAlive() || owner.isRemoved() || owner.hasDisconnected()
                || !(actor.level() instanceof ServerLevel level) || level != owner.level()) {
            return CancelReason.ACTOR_UNAVAILABLE;
        }
        Vec3 expected = hold.assignedFeet;
        if (hold.ownerOffset == null) {
            if (outsideRadius(actor.position(), ownerFrame.feet(), hold.selectionRadius)) {
                return CancelReason.ACTOR_TOO_FAR;
            }
        } else {
            expected = ownerFrame.feet().add(hold.ownerOffset);
        }
        if (actor.position().distanceToSqr(expected)
                > CooperativeStructureLimits.STANCE_DEVIATION_BLOCKS * CooperativeStructureLimits.STANCE_DEVIATION_BLOCKS) {
            return CancelReason.STANCE_DRIFT;
        }
        if (!hold.committed && runtime.workRemaining() <= 0) {
            return CancelReason.BUDGET_EXHAUSTED;
        }
        CancelReason unsafe = CloneBodySweep.endpointProblem(level, actor, actor.position());
        if (unsafe == null) {
            faceShared(actor, hold.sharedAim);
        }
        return unsafe;
    }

    @Override
    public void markCommitted(CooperationReservation reservation, MemberKey member) {
        CloneRuntimeState state = holdState(reservation);
        if (state == null || member == null || state.cooperationHold == null) {
            return;
        }
        CloneCooperationHold hold = state.cooperationHold;
        if (hold.closed || !hold.token.equals(reservation.token()) || !hold.family.equals(member.family())) {
            return;
        }
        if (!hold.committedMembers.add(member.memberOrdinal())) {
            return;
        }
        hold.committed = true;
        CloneRuntime runtime = CloneRuntime.runtimeForSession(reservation.body().sessionToken());
        if (runtime != null) {
            runtime.trySpendWork();
        }
    }

    @Override
    public void finish(CooperationReservation reservation, boolean anyCommitted) {
        closeReservation(reservation);
    }

    @Override
    public void cancel(CooperationReservation reservation, CancelReason reason) {
        closeReservation(reservation);
    }

    @Override
    public RecallAttempt recall(ServerLevel level, CloneHandle handle, Vec3 destination, double frozenMoveLimit) {
        return CloneRemoteRecall.move(level, handle, destination, frozenMoveLimit);
    }

    @Override
    public RepositionAttempt prepare(ServerLevel level, CloneHandle handle, Vec3 destination, double distanceLimit,
                                     int durationTicks) {
        if (level == null || handle == null || !level.getServer().isSameThread()) {
            return new RejectedReposition(CancelReason.VALIDATION_FAILED);
        }
        if (destination == null || !Double.isFinite(destination.x) || !Double.isFinite(destination.y)
                || !Double.isFinite(destination.z)) {
            return new RejectedReposition(CancelReason.UNSAFE_STANCE);
        }
        if (!Double.isFinite(distanceLimit) || distanceLimit < 0.0D
                || distanceLimit > CooperativeStructureLimits.REPOSITION_DISTANCE_CAP
                || durationTicks < 1 || durationTicks > CooperativeStructureLimits.REPOSITION_TICK_CAP) {
            return new RejectedReposition(CancelReason.VALIDATION_FAILED);
        }
        CloneRuntime runtime = CloneRuntime.get(level.getServer());
        if (runtime == null || !runtime.accepting() || runtime.sessionToken() != handle.sessionToken()
                || !level.dimension().equals(handle.dimension())) {
            return new RejectedReposition(CancelReason.VALIDATION_FAILED);
        }
        CloneRuntimeState state = runtime.find(handle.actorId());
        if (state == null || state.actorGeneration != handle.actorGeneration() || !CloneBodySweep.movableOrdinary(state)) {
            return new RejectedReposition(CancelReason.VALIDATION_FAILED);
        }
        CloneEntity actor = state.actor;
        if (actor.level() != level) {
            return new RejectedReposition(CancelReason.REGION_UNLOADED);
        }
        if (state.activePlanId != null) {
            CloneRepositionPlan active = runtime.repositionPlan(state.activePlanId);
            if (active != null && !active.closed && !active.arrived()) {
                return new RejectedReposition(CancelReason.ACTOR_BLOCKED);
            }
            runtime.forgetReposition(state.activePlanId);
        }
        CancelReason path = CloneBodySweep.pathProblem(level, actor, destination, distanceLimit);
        if (path != null) {
            return new RejectedReposition(path);
        }
        Vec3 originFeet = actor.position();
        CloneRepositionPlan plan = new CloneRepositionPlan(UUID.randomUUID(), state.handle(runtime.sessionToken()),
                originFeet, destination, durationTicks);
        if (originFeet.distanceToSqr(destination) <= SAME_SPOT) {
            plan.completedTicks = durationTicks;
        }
        runtime.rememberReposition(state, plan);
        return new AcceptedReposition(plan.planId, plan.handle, destination, distanceLimit, durationTicks);
    }

    @Override
    public RepositionMotion advance(ServerLevel level, AcceptedReposition plan, long tick) {
        if (level == null || plan == null || !level.getServer().isSameThread()) {
            return RepositionMotion.FAILED;
        }
        CloneRuntime runtime = CloneRuntime.get(level.getServer());
        if (runtime == null || !runtime.accepting()) {
            return RepositionMotion.FAILED;
        }
        CloneRepositionPlan stored = runtime.repositionPlan(plan.planId());
        if (stored == null || stored.closed || !stored.handle.actorId().equals(plan.handle().actorId())) {
            return RepositionMotion.FAILED;
        }
        if (stored.arrived()) {
            return RepositionMotion.ARRIVED;
        }
        if (stored.lastAdvancedTick == tick) {
            return RepositionMotion.RUNNING;
        }
        CloneRuntimeState state = runtime.find(stored.handle.actorId());
        if (state == null || state.actorGeneration != stored.handle.actorGeneration()
                || !CloneBodySweep.movableOrdinary(state) || !(state.actor.level() instanceof ServerLevel bodyLevel)
                || bodyLevel != level) {
            stored.failure = CancelReason.ACTOR_DEATH;
            runtime.forgetReposition(stored.planId);
            return RepositionMotion.FAILED;
        }
        CloneEntity actor = state.actor;
        double fraction = (stored.completedTicks + 1.0D) / stored.durationTicks;
        Vec3 nextFeet = stored.originFeet.lerp(stored.targetFeet, fraction);
        CancelReason step = CloneBodySweep.stepProblem(level, actor, actor.position(), nextFeet);
        if (step != null) {
            stored.failure = step;
            runtime.forgetReposition(stored.planId);
            return RepositionMotion.FAILED;
        }
        actor.moveTo(nextFeet.x, nextFeet.y, nextFeet.z, actor.getYRot(), actor.getXRot());
        actor.setDeltaMovement(Vec3.ZERO);
        actor.fallDistance = 0.0F;
        actor.setNoGravity(true);
        stored.completedTicks++;
        stored.lastAdvancedTick = tick;
        if (stored.arrived()) {
            actor.setNoGravity(false);
            return RepositionMotion.ARRIVED;
        }
        return RepositionMotion.RUNNING;
    }

    @Override
    public void cancel(AcceptedReposition plan) {
        if (plan == null) {
            return;
        }
        CloneRuntime runtime = CloneRuntime.runtimeForSession(plan.handle().sessionToken());
        if (runtime == null) {
            return;
        }
        runtime.forgetReposition(plan.planId());
    }

    @Override
    public CloneDeploymentResult deployStandalone(ServerPlayer owner, CloneDeploymentInput input) {
        return CloneService.deployStandaloneBody(owner, input);
    }

    @Override
    public int dismissStandalone(ServerPlayer owner, StandaloneDeploymentKind kind) {
        if (kind != StandaloneDeploymentKind.NORMAL) {
            return 0;
        }
        return CloneService.dismissStandaloneBodies(owner);
    }

    private void closeReservation(CooperationReservation reservation) {
        CloneRuntimeState state = holdState(reservation);
        if (state == null || state.cooperationHold == null) {
            return;
        }
        CloneRuntime runtime = CloneRuntime.runtimeForSession(reservation.body().sessionToken());
        if (runtime == null) {
            return;
        }
        runtime.releaseCooperation(state, state.cooperationHold.committed);
    }

    @Nullable
    private CloneRuntimeState holdState(CooperationReservation reservation) {
        if (reservation == null || !reservation.actorPresent() || reservation.body() == null) {
            return null;
        }
        CloneRuntime runtime = CloneRuntime.runtimeForSession(reservation.body().sessionToken());
        if (runtime == null) {
            return null;
        }
        CloneRuntimeState state = runtime.stateForCooperation(reservation.token());
        if (!matchingHold(state, state == null ? null : state.cooperationHold, reservation)) {
            return null;
        }
        return state;
    }

    private static boolean matchingHold(@Nullable CloneRuntimeState state, @Nullable CloneCooperationHold hold,
                                        CooperationReservation reservation) {
        return state != null && hold != null && !hold.closed && hold.token.equals(reservation.token())
                && state.actorGeneration == reservation.bodyGeneration()
                && state.actorGeneration == hold.bodyGeneration
                && hold.family.equals(reservation.family());
    }

    private boolean bodyReady(Resolved resolved, @Nullable ActorFrame ownerFrame) {
        if (ownerFrame == null || CloneSourceScope.blocksResponse()) {
            return false;
        }
        CloneRuntimeState state = resolved.state;
        CloneEntity actor = state.actor;
        if (!CloneBodySweep.movableOrdinary(state) || state.cooperationHold != resolved.hold) {
            return false;
        }
        if (state.response != CloneResponseState.RESERVED || actor.level() != resolved.level) {
            return false;
        }
        MinecraftServer server = resolved.runtime.server();
        if (!sameSession(server, resolved.hold.family.serverSession())) {
            return false;
        }
        ServerPlayer owner = server.getPlayerList().getPlayer(state.ownerId);
        return owner != null && owner.isAlive() && !owner.isRemoved() && !owner.hasDisconnected()
                && owner.level() == resolved.level;
    }

    @Nullable
    private Resolved resolve(@Nullable ServerLevel level, @Nullable CooperationReservation reservation) {
        if (level == null || reservation == null || !reservation.actorPresent() || reservation.body() == null
                || !level.getServer().isSameThread()) {
            return null;
        }
        CloneRuntime runtime = CloneRuntime.get(level.getServer());
        if (runtime == null || runtime.sessionToken() != reservation.body().sessionToken()) {
            return null;
        }
        CloneRuntimeState state = runtime.stateForCooperation(reservation.token());
        if (!matchingHold(state, state == null ? null : state.cooperationHold, reservation)) {
            return null;
        }
        if (!level.dimension().equals(state.dimension)) {
            return null;
        }
        return new Resolved(runtime, state, state.cooperationHold, level);
    }

    @Nullable
    private BodyChoice chooseBody(CloneRuntime runtime, ServerPlayer owner, FamilyKey family, ActorFrame ownerFrame,
                                  CooperationSettings settings, boolean allowStationary, EndpointLedger ledger) {
        ArrayList<RankedBody> ranked = new ArrayList<>();
        Vec3 ownerFeet = ownerFrame.feet();
        for (CloneRuntimeState state : runtime.ownedActors(owner.getUUID())) {
            if (!CloneBodySweep.movableOrdinary(state) || state.spec.budget() != CloneSpec.ResponseBudget.REPEAT) {
                continue;
            }
            CancelReason problem = availabilityProblem(state, owner, family);
            Vec3 feet = state.actor.position();
            if (problem == null && outsideRadius(feet, ownerFeet, settings.selectionRadius())) {
                problem = CancelReason.ACTOR_TOO_FAR;
            }
            if (state.synchronizeInPlace) {
                // 指定的身体只从自己的脚点响应。失效时不能挪走它，也不另选其他身体。
                if (!allowStationary) {
                    problem = CancelReason.SYNC_UNSUPPORTED;
                } else if (problem == null) {
                    problem = CloneBodySweep.endpointProblem(owner.serverLevel(), state.actor, feet);
                }
                if (problem != null) {
                    ledger.failure = problem;
                    return null;
                }
                return new BodyChoice(state, null, null, feet, false);
            }
            if (problem != null) {
                if (ledger.failure == CancelReason.NO_ACTOR || ledger.failure == CancelReason.ACTOR_TOO_FAR) {
                    ledger.failure = problem;
                }
                continue;
            }
            ranked.add(new RankedBody(state, feet.distanceToSqr(ownerFeet)));
        }
        ranked.sort((leftBody, rightBody) -> {
            int byDistance = Double.compare(leftBody.distanceSquared, rightBody.distanceSquared);
            return byDistance != 0 ? byDistance : leftBody.state.actorId.compareTo(rightBody.state.actorId);
        });
        Vec3 forward = horizontalForward(ownerFrame);
        Vec3 side = horizontalRight(forward).scale(settings.sideOffset());
        // 每具保留一对前侧站位。把剩余检查次数给最近的分身尝试侧后方，总计最多 4 × 2 次。
        int extraPairs = CooperativeStructureLimits.OWNER_BODY_LOOKUP_CAP - ranked.size();
        for (RankedBody candidate : ranked) {
            CloneRuntimeState state = candidate.state;
            ledger.beginBody();
            int rows = extraPairs > 0 ? 2 : 1;
            extraPairs -= rows - 1;
            for (int row = 0; row < rows; row++) {
                Vec3 longitudinal = forward.scale(row == 0 ? CooperativeStructureLimits.STANCE_FORWARD_BLOCKS
                        : -CooperativeStructureLimits.STANCE_FORWARD_BLOCKS);
                Vec3 right = ownerFeet.add(longitudinal).add(side);
                Vec3 left = ownerFeet.add(longitudinal).subtract(side);
                boolean rightFirst = state.actor.distanceToSqr(right) <= state.actor.distanceToSqr(left);
                for (int rank = 0; rank < CooperativeStructureLimits.STANCE_PAIR_CAP; rank++) {
                    Vec3 feet = (rank == 0) == rightFirst ? right : left;
                    try {
                        BodyChoice choice = tryStance(runtime, owner.serverLevel(), state, settings, ownerFeet, feet, ledger);
                        if (choice != null || ledger.stop) {
                            return choice;
                        }
                    } catch (RuntimeException exception) {
                        LOGGER.error("协同选位失败 actor={}", state.actorId, exception);
                        ledger.failure = CancelReason.VALIDATION_FAILED;
                        return null;
                    }
                }
            }
        }
        return null;
    }

    @Nullable
    private BodyChoice tryStance(CloneRuntime runtime, ServerLevel level, CloneRuntimeState state,
                                 CooperationSettings settings, Vec3 ownerFeet, Vec3 feet, EndpointLedger ledger) {
        CloneEntity actor = state.actor;
        double travel = actor.position().distanceTo(feet);
        RecallKind kind = RecallRoute.kindFor(travel, settings.moveLimit());
        if (kind == RecallKind.OUT_OF_RANGE) {
            if (!ledger.pathChecked) {
                ledger.failure = CancelReason.ACTOR_TOO_FAR;
            }
            return null;
        }
        ledger.pathChecked = true;
        Vec3 offset = feet.subtract(ownerFeet);
        CloneHandle handle = state.handle(runtime.sessionToken());
        if (kind == RecallKind.SHORT) {
            // prepare 自身会完整扫掠，不能为了预选再做一次同样的扫掠。
            double sweepLimit = RecallRoute.shortSweepLimit(travel, settings.moveLimit());
            RepositionAttempt attempt = prepare(level, handle, feet, sweepLimit, settings.prepareTicks());
            if (attempt instanceof AcceptedReposition accepted) {
                return new BodyChoice(state, accepted, offset, feet, false);
            }
            ledger.failure = ((RejectedReposition) attempt).reason();
            return null;
        }
        CancelReason problem = ledger.endpointProblem(level, runtime, actor, feet);
        if (problem != null) {
            ledger.failure = problem;
            ledger.stop = problem == CancelReason.BUDGET_EXHAUSTED;
            return null;
        }
        // 只允许检查一条长通道，即使通道受阻亦不重试。
        ledger.stop = true;
        if (runtime.workRemaining() < 2 || runtime.cooperationFull()) {
            ledger.failure = CancelReason.BUDGET_EXHAUSTED;
            return null;
        }
        RecallAttempt attempt = recall(level, handle, feet, settings.moveLimit());
        if (attempt instanceof AcceptedRemoteRecall) {
            return new BodyChoice(state, null, offset, feet, true);
        }
        ledger.failure = ((RejectedRecall) attempt).reason();
        return null;
    }

    private static boolean outsideRadius(Vec3 feet, Vec3 ownerFeet, double radius) {
        return feet.distanceToSqr(ownerFeet) > (radius == 0.0D ? SAME_SPOT : radius * radius);
    }

    @Nullable
    private static CancelReason availabilityProblem(CloneRuntimeState state, ServerPlayer owner, FamilyKey family) {
        if (!CloneBodySweep.movableOrdinary(state) || state.spec.budget() != CloneSpec.ResponseBudget.REPEAT
                || !state.ownerId.equals(owner.getUUID()) || !state.dimension.equals(family.dimension())
                || state.actor.level() != owner.level()) {
            return CancelReason.ACTOR_UNAVAILABLE;
        }
        if (state.response == CloneResponseState.COOLDOWN) {
            return CancelReason.ACTOR_COOLING_DOWN;
        }
        if (state.response != CloneResponseState.READY || state.pending != null || state.cooperationHold != null
                || state.budgetSpent || state.executing || state.commitLine) {
            return CancelReason.ACTOR_BUSY;
        }
        CloneEntity actor = state.actor;
        BlockPos crown = BlockPos.containing(actor.getX(), actor.getEyeY(), actor.getZ());
        if (!owner.serverLevel().hasChunkAt(actor.blockPosition()) || !owner.serverLevel().hasChunkAt(crown)) {
            return CancelReason.REGION_UNLOADED;
        }
        return null;
    }

    private boolean sameSession(@Nullable MinecraftServer server, @Nullable UUID serverSession) {
        if (server == null || serverSession == null || !server.isSameThread()) {
            return false;
        }
        UUID current = this.sessions.sessionOf(server);
        if (current == null || !current.equals(serverSession)) {
            return false;
        }
        CloneRuntime runtime = CloneRuntime.get(server);
        return runtime != null && this.sessions.cloneSessionToken(current) == runtime.sessionToken();
    }

    private static CooperationReservation published(CloneRuntime runtime, CloneRuntimeState state,
                                                    CloneCooperationHold hold) {
        return new CooperationReservation(hold.token, hold.bodyGeneration, hold.family,
                state.handle(runtime.sessionToken()), hold.expiryTick, null);
    }

    private static CooperationReservation absent(FamilyKey family, long expiryTick) {
        return absent(family, expiryTick, CancelReason.ACTOR_UNAVAILABLE);
    }

    private static CooperationReservation absent(FamilyKey family, long expiryTick, CancelReason reason) {
        return new CooperationReservation(UUID.randomUUID(), 0L, family, null, Math.max(0L, expiryTick), reason);
    }

    private static void faceShared(@Nullable CloneEntity actor, Vec3 aim) {
        if (actor == null || actor.isRemoved()) {
            return;
        }
        actor.face(aim);
        actor.setDeltaMovement(Vec3.ZERO);
    }

    private static ActorFrame cloneFrame(CloneEntity actor, Vec3 aim) {
        float visualYaw = (float) (Math.atan2(-aim.x, aim.z) * (180.0D / Math.PI));
        return new ActorFrame(actor.getUUID(), CooperativeStructureLimits.COOPERATING_ACTOR_ORDINAL,
                actor.position(), actor.getEyePosition(), aim, visualYaw, true);
    }

    private static Vec3 horizontalForward(ActorFrame frame) {
        Vec3 aim = frame.aim();
        double horizontal = Math.sqrt(aim.x * aim.x + aim.z * aim.z);
        if (horizontal < VERTICAL_AIM) {
            double radians = Math.toRadians(frame.visualYaw());
            return new Vec3(-Math.sin(radians), 0.0D, Math.cos(radians));
        }
        return new Vec3(aim.x / horizontal, 0.0D, aim.z / horizontal);
    }

    private static Vec3 horizontalRight(Vec3 forward) {
        return new Vec3(-forward.z, 0.0D, forward.x);
    }

    private record BodyChoice(CloneRuntimeState state, @Nullable AcceptedReposition plan, @Nullable Vec3 ownerOffset,
                              Vec3 feet, boolean remotePlaced) {
    }

    private record RankedBody(CloneRuntimeState state, double distanceSquared) {
    }

    private static final class EndpointLedger {
        private final LinkedHashSet<Long> cells = new LinkedHashSet<>();
        private boolean sourceKnown;
        @Nullable private CancelReason sourceProblem;
        private CancelReason failure = CancelReason.NO_ACTOR;
        private boolean pathChecked;
        private boolean stop;

        private void beginBody() {
            sourceKnown = false;
            sourceProblem = null;
        }

        @Nullable
        private CancelReason endpointProblem(ServerLevel level, CloneRuntime runtime, CloneEntity actor, Vec3 feet) {
            if (!sourceKnown) {
                sourceProblem = check(level, runtime, actor, actor.position());
                sourceKnown = true;
            }
            return sourceProblem != null ? sourceProblem : check(level, runtime, actor, feet);
        }

        @Nullable
        private CancelReason check(ServerLevel level, CloneRuntime runtime, CloneEntity actor, Vec3 feet) {
            int added = CloneBodySweep.absorbFootprint(actor, feet, cells, CooperativeStructureLimits.REMOTE_ENDPOINT_CELL_CAP);
            if (added < 0) {
                return CancelReason.BUDGET_EXHAUSTED;
            }
            if (added > 0) {
                Optional<RemoteSpaceGrant> grant = RemoteRecallMeter.take(runtime.tick(), RemoteCheckPhase.ENDPOINT,
                        added, 0, 0, 0);
                if (grant.isEmpty()) {
                    return CancelReason.BUDGET_EXHAUSTED;
                }
            }
            return CloneBodySweep.endpointProblem(level, actor, feet);
        }
    }

    private record Resolved(CloneRuntime runtime, CloneRuntimeState state, CloneCooperationHold hold,
                            ServerLevel level) {
    }
}
