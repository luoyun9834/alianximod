package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.carrier.BatchTriggerVisuals;
import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.player.PlayerBoundSkills;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.EnchantmentResolution;
import com.bslx.XueXiMod.shu.technique.chain.ChainScheduler;
import com.bslx.XueXiMod.shu.technique.chain.ChainSegment;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantBonus;
import com.bslx.XueXiMod.shu.technique.enchant.resource.ResourceEnchantCatalog;
import com.bslx.XueXiMod.shu.technique.release.ReleaseBatch;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.batch.BirthLayout;
import com.bslx.XueXiMod.shu.technique.release.batch.CancelToken;
import com.bslx.XueXiMod.shu.technique.release.batch.CarrierHooks;
import com.bslx.XueXiMod.shu.technique.release.batch.HitClock;
import com.bslx.XueXiMod.shu.technique.release.batch.HitVerdict;
import com.bslx.XueXiMod.shu.technique.release.batch.HostHandoff;
import com.bslx.XueXiMod.shu.technique.release.batch.ImpactPartition;
import com.bslx.XueXiMod.shu.technique.release.batch.OcclusionSnapshot;
import com.bslx.XueXiMod.shu.technique.release.batch.RootCastBindings;
import com.bslx.XueXiMod.shu.technique.release.batch.SurfaceAnchor;
import com.bslx.XueXiMod.shu.technique.release.bind.ReleaseExecutionContext;
import com.bslx.XueXiMod.shu.technique.release.chain.ChainModifierPlan;
import com.bslx.XueXiMod.shu.technique.release.chain.FiveFingerHeartRecognition;
import com.bslx.XueXiMod.shu.technique.release.chain.PiercingQuota;
import com.bslx.XueXiMod.shu.technique.release.chain.SequentialLedger;
import com.bslx.XueXiMod.shu.technique.release.chain.GuidedReleasePlan;
import com.bslx.XueXiMod.shu.technique.release.sword.SwordLightPierce;
import com.bslx.XueXiMod.shu.technique.release.sword.PierceTrajectory;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainSpawnInheritance;
import com.bslx.XueXiMod.shu.technique.release.entity.HostCast;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.training.TrainingDamage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 新链的费用和出生调度。伤害仍走现有宿主提交和命中结算，不另建一套攻击。
 * 松键不取消。死亡、下线、换维、换手或装配变化只停未出生的份和未触发的子段。
 */
public final class BatchCastSession implements SwordLightPierce.QuotaSource {
    private static final ConcurrentHashMap<String, BatchCastSession> OPEN = new ConcurrentHashMap<>();

    private final ServerPlayer owner;
    private final ItemStack carrier;
    private final int slot;
    private final String carrierKey;
    private final String signature;
    private final UUID staffPayId;
    private final ServerLevel castLevel;
    private final List<Technique> techniques;
    private final Skill skill;
    private final BatchReleasePlan plan;
    private final float weaponBonus;
    private final Double attributeBonus;
    private final GroupBudget budget;
    private final HostCast hostCast;
    private final CancelToken cancelToken = new CancelToken();
    private final UUID rootCastId = UUID.randomUUID();
    private final Set<String> continued = ConcurrentHashMap.newKeySet();
    private final Set<Integer> childRetained = ConcurrentHashMap.newKeySet();
    private final Vec3 frozenPoint;
    private final Vec3 frozenDirection;
    private final Vec3 parallelHeading;
    private final Map<String, PiercingQuota> piercingQuotas = new ConcurrentHashMap<>();
    private final Map<Integer, SequentialLedger> sequentialLedgers = new ConcurrentHashMap<>();
    private final Map<String, Object> sequentialAttacks = new ConcurrentHashMap<>();
    private final Set<String> sequentialAdvanced = ConcurrentHashMap.newKeySet();
    private final GuidedReleasePlan guidedPlan;
    private final long guidedPressToken;
    private int guidedCommitted;
    private int guidedAnchorTick = -1;
    private boolean guidedClosed;
    private boolean guidedCloserBound;
    private int pendingParents;
    private int pendingChildren;
    private int openLatches;
    private boolean finished;
    private boolean aborted;

    private BatchCastSession(ServerPlayer owner, ItemStack carrier, int slot, String carrierKey, String signature,
                             UUID staffPayId, List<Technique> techniques, Skill skill,
                             BatchReleasePlan plan, float weaponBonus, Double attributeBonus, GroupBudget budget,
                             HostCast hostCast, Vec3 frozenPoint, Vec3 frozenDirection, Vec3 parallelHeading) {
        this.owner = owner;
        this.carrier = carrier;
        this.slot = slot;
        this.carrierKey = carrierKey;
        this.signature = signature;
        this.staffPayId = staffPayId;
        this.castLevel = owner.serverLevel();
        this.techniques = techniques;
        this.skill = skill;
        this.plan = plan;
        this.weaponBonus = weaponBonus;
        this.attributeBonus = attributeBonus;
        this.budget = budget;
        this.hostCast = hostCast;
        this.frozenPoint = frozenPoint;
        this.frozenDirection = frozenDirection;
        this.parallelHeading = parallelHeading;
        TrainingDamage.beginCast(this.rootCastId);
        ChainModifierPlan.GroupBinding guidedBinding = guidedBinding(plan);
        this.guidedPlan = guidedBinding == null
                ? null
                : new GuidedReleasePlan(rootCastId, guidedBinding.rootSlot(), guidedBinding.memberSlots(),
                        ChainModifierPlan.guidedOpeningTicks(), ChainModifierPlan.guidedIntervalTicks(),
                        fistHeartStyle(techniques, plan));
        this.guidedPressToken = guidedPlan == null ? 0L : HoldRepeat.pressToken(owner.getUUID(), slot);
    }

    private static ChainModifierPlan.GroupBinding guidedBinding(BatchReleasePlan plan) {
        if (plan == null || plan.modifierPlan() == null) {
            return null;
        }
        for (ChainModifierPlan.GroupBinding binding : plan.modifierPlan().groupBindings()) {
            if (binding.guided()) {
                return binding;
            }
        }
        return null;
    }

    static CastTiming open(ServerPlayer owner, ItemStack carrier, int slot, com.bslx.XueXiMod.skill.Skill skill,
                           BatchReleasePlan plan, float weaponBonus, Double attributeBonus) {
        Vec3 castLook = owner.getLookAngle();
        Vec3 parallelHeading = horizontalCastHeading(castLook, owner.getYRot());
        Vec3 frozenPoint = null;
        Vec3 frozenDirection = castLook;
        if (plan.needsSurface) {
            SurfaceAnchor.Sample sample = SurfaceAnchor.resolve(owner, plan.clearanceHorizontal, plan.clearanceVertical);
            if (sample == null) {
                owner.displayClientMessage(Component.translatable("gui.xueximod.batch.surface_rejected"), true);
                return CastTiming.rejected();
            }
            frozenPoint = sample.point();
            frozenDirection = sample.direction();
            BatchTriggerVisuals.surface(owner.serverLevel(), sample.point());
        }
        GroupBudget budget = GroupBudget.reserve(owner, plan.reservedTotal, true);
        if (budget == null) {
            return CastTiming.insufficient();
        }
        String carrierKey = CastCooldown.carrierKey(owner, carrier, slot);
        if (!CastCooldown.acquire(carrierKey)) {
            budget.settle(owner);
            return CastTiming.rejected();
        }
        HostCast hostCast = HostCast.open(owner.getUUID());
        hostCast.hold();
        UUID staffPayId = StaffItem.holds(carrier) ? StaffItem.payIdentity(carrier) : null;
        String signature = StaffItem.holds(carrier)
                ? StaffSkills.signature(carrier)
                : (skill == null ? "" : ChainSteps.signature(skill));
        BatchCastSession session = new BatchCastSession(owner, carrier, slot, carrierKey, signature, staffPayId,
                skill.getTechniques(), skill, plan, weaponBonus, attributeBonus, budget, hostCast, frozenPoint, frozenDirection,
                parallelHeading);
        RootCastBindings.open(session.rootCastId, owner.getUUID());
        OPEN.put(carrierKey, session);
        session.pendingParents = plan.parents.size();
        int nowTick = owner.getServer().getTickCount();
        if (session.guidedPlan != null) {
            if (!HoldRepeat.consumeFreshPress(owner.getUUID(), slot)) {
                session.aborted = true;
                session.finish();
                return CastTiming.rejected();
            }
            session.guidedPlan.open(nowTick);
            HoldRepeat.bindGuided(owner.getUUID(), slot, session.guidedPressToken, session::closeFromInput);
            session.guidedCloserBound = true;
            HoldRepeat.spendGuided(owner.getUUID(), slot);
            GuidedReleaseVisuals.begin(owner, session.guidedPressToken, session.guidedPlan.memberSlots().size(),
                    session.guidedPlan.style());
        }
        if (plan.parents.isEmpty()) {
            session.aborted = true;
            session.finish();
            return CastTiming.rejected();
        }
        for (BatchReleasePlan.ParentBirth birth : plan.parents) {
            BatchReleasePlan.ParentBirth captured = birth;
            if (session.guidedPlan == null) {
                ChainScheduler.schedule(owner.getServer(), nowTick + captured.birthDelay,
                        () -> session.spawnParent(captured));
                continue;
            }
            if (captured.memberOrdinal == 0 && captured.copyOrdinal == 0) {
                ChainScheduler.schedule(owner.getServer(), session.guidedDue(captured, nowTick),
                        () -> session.spawnParent(captured));
            }
        }
        return CastTiming.deferred(nowTick, plan.fired);
    }

    /** 当前引导拍的首份成功后，才排下一拍。复制份沿用这一拍的准星和原有错时。 */
    private void scheduleNextGuided(int memberOrdinal) {
        if (guidedPlan == null || guidedPlan.closed() || !guidedPressLive()) {
            return;
        }
        int nextOrdinal = memberOrdinal + 1;
        int nowTick = owner.getServer() == null ? guidedAnchorTick : owner.getServer().getTickCount();
        for (BatchReleasePlan.ParentBirth birth : plan.parents) {
            if (birth.memberOrdinal != nextOrdinal || birth.copyOrdinal != 0) {
                continue;
            }
            BatchReleasePlan.ParentBirth captured = birth;
            ChainScheduler.schedule(owner.getServer(), guidedDue(captured, nowTick), () -> spawnParent(captured));
        }
    }

    /** 同一拍的复制份只在首份已经提交后跟随。错时保留原间隔。 */
    private void scheduleGuidedCopies(BatchReleasePlan.ParentBirth committed) {
        if (guidedPlan == null || committed == null || committed.copyOrdinal != 0) {
            return;
        }
        int nowTick = owner.getServer() == null ? guidedAnchorTick : owner.getServer().getTickCount();
        for (BatchReleasePlan.ParentBirth birth : plan.parents) {
            if (birth.memberOrdinal != committed.memberOrdinal || birth.copyOrdinal == 0) {
                continue;
            }
            int stagger = Math.max(0, birth.birthDelay - committed.birthDelay);
            BatchReleasePlan.ParentBirth captured = birth;
            ChainScheduler.schedule(owner.getServer(), nowTick + stagger, () -> spawnParent(captured));
        }
    }

    /** 合格引导按开组后的节拍；错时和原成员延迟继续叠加。 */
    private int guidedDue(BatchReleasePlan.ParentBirth birth, int nowTick) {
        if (guidedPlan == null || birth == null) {
            return nowTick + birth.birthDelay;
        }
        ChainModifierPlan.GroupBinding binding = guidedBinding(plan);
        if (binding == null || birth.segment == null || !binding.containsMember(birth.segment.actionIndex())) {
            return nowTick + birth.birthDelay;
        }
        int beatDelay = ChainModifierPlan.guidedOpeningTicks()
                + Math.max(0, birth.memberOrdinal) * ChainModifierPlan.guidedIntervalTicks();
        int staggerDelay = birth.birthDelay - bindingDelay(birth);
        return nowTick + beatDelay + Math.max(0, staggerDelay);
    }

    private int bindingDelay(BatchReleasePlan.ParentBirth birth) {
        int ordinalDelay = Math.max(0, birth.memberOrdinal) * com.bslx.XueXiMod.shu.technique.release.multicast.MulticastExpansion.MEMBER_GAP_TICKS;
        return Math.min(birth.birthDelay, ordinalDelay);
    }

    /** 这名玩家当前唯一未结束的批量释放根。没有，或同时有多本，就返回 null。 */
    public static UUID currentRootId(ServerPlayer owner) {
        if (owner == null) {
            return null;
        }
        UUID found = null;
        for (BatchCastSession session : OPEN.values()) {
            if (session.finished || session.owner == null || !owner.getUUID().equals(session.owner.getUUID())) {
                continue;
            }
            if (found != null && !found.equals(session.rootCastId)) {
                return null;
            }
            found = session.rootCastId;
        }
        return found;
    }

    /** 这位玩家当前未结束的批量会话。同时有多本时不猜，返回空。 */
    public static BatchCastSession current(ServerPlayer owner) {
        if (owner == null) {
            return null;
        }
        BatchCastSession found = null;
        for (BatchCastSession session : OPEN.values()) {
            if (session.finished || session.owner == null || !owner.getUUID().equals(session.owner.getUUID())) {
                continue;
            }
            if (found != null) {
                return null;
            }
            found = session;
        }
        return found;
    }

    public static void cancelOwned(ServerPlayer owner) {
        if (owner == null) {
            return;
        }
        for (BatchCastSession session : List.copyOf(OPEN.values())) {
            if (owner.getUUID().equals(session.owner.getUUID())) {
                session.cancel();
            }
        }
    }

    public static void cancelAll() {
        for (BatchCastSession session : List.copyOf(OPEN.values())) {
            session.cancel();
        }
    }

    private void spawnParent(BatchReleasePlan.ParentBirth birth) {
        boolean armedLatch = false;
        boolean retainLatch = false;
        String latchKey = birth.branchOrdinal + ":" + birth.copyOrdinal;
        try {
            if (!stillValid()) {
                if (guidedPlan != null) {
                    closeGuidedNow();
                }
                return;
            }
            if (!guidedAllows(birth)) {
                if (guidedPlan != null) {
                    closeGuidedNow();
                }
                return;
            }
            Vec3 guidedAim = commitGuidedAim(birth);
            if (guidedPlan != null && guidedAim == null && bindingMember(birth)) {
                closeGuidedNow();
                return;
            }
            HitClock hitClock = new HitClock();
            BirthLayout.Slot slot = layout(birth.copyOrdinal, birth.spreadCount, birth.branchOrdinal, hitClock,
                    birth.earliestSweep, birth.child == null ? 0.0D : birth.child.radius, false, null, null);
            slot.parentCopyOrdinal = birth.copyOrdinal;
            slot.follow = (verdict, point, direction, target) ->
                    onParentVerdict(birth, hitClock, verdict, point, direction, target);
            slot.upwellThisCast = birth.upwellPath;
            slot.parallelThisCast = birth.parallelPath;
            if (birth.parallelPath) {
                slot.parallelHeading = parallelHeading;
            }
            if (frozenPoint != null) {
                slot.forcedOrigin = frozenPoint;
                slot.forcedDirection = frozenDirection;
            } else if (guidedAim != null) {
                slot.forcedDirection = guidedAim;
            }
            if (birth.child != null) {
                openLatches += 1;
                armedLatch = true;
                int timeoutTick = owner.getServer().getTickCount() + birth.lifetimeTicks;
                ChainScheduler.schedule(owner.getServer(), timeoutTick, () -> expireLatch(birth));
            }
            BirthLayout.install(slot);
            ReleaseOutcome outcome = spawn(birth.segment, birth.entityLock, birth.dropPath, frozenPoint, frozenDirection);
            if (outcome != null && outcome.committed()) {
                budget.commit(birth.hostPrice);
                if (birth.retainedPrice > 0) {
                    budget.commit(birth.retainedPrice);
                }
                noteSequential(birth.segment, false);
                CarrierHooks.notifyBorn(handoff(birth.branchOrdinal, birth.copyOrdinal, hitClock, frozenPoint, frozenDirection, false));
                if (guidedPlan != null && bindingMember(birth) && birth.copyOrdinal == 0) {
                    GuidedReleaseVisuals.attack(owner, guidedPressToken, guidedCommitted,
                            guidedPlan.memberSlots().size(), guidedPlan.style());
                    scheduleGuidedCopies(birth);
                    scheduleNextGuided(birth.memberOrdinal);
                    if (guidedPlan.closed()) {
                        GuidedReleaseVisuals.complete(owner, guidedPressToken, guidedCommitted,
                                guidedPlan.memberSlots().size(), guidedPlan.style());
                    }
                }
                retainLatch = birth.child != null;
            } else if (guidedPlan != null && bindingMember(birth)) {
                closeGuidedNow();
                if (armedLatch) {
                    releaseUncontinued(birth);
                    armedLatch = false;
                }
            } else if (armedLatch) {
                releaseUncontinued(birth);
                armedLatch = false;
            }
        } finally {
            if (armedLatch && !retainLatch && !continued.contains(latchKey)) {
                releaseUncontinued(birth);
            }
            BirthLayout.clear();
            noteParentFinished();
        }
    }

    private void releaseUncontinued(BatchReleasePlan.ParentBirth birth) {
        String latchKey = birth.branchOrdinal + ":" + birth.copyOrdinal;
        if (!continued.add(latchKey)) {
            return;
        }
        openLatches = Math.max(0, openLatches - 1);
    }

    private void onParentVerdict(BatchReleasePlan.ParentBirth birth, HitClock hitClock, HitVerdict verdict,
                                 Vec3 point, Vec3 direction, LivingEntity target) {
        if (birth.child == null || verdict == null || !verdict.continues()
                || verdict == HitVerdict.PENDING) {
            return;
        }
        noteSequentialContinuation(birth.segment);
        String latchKey = birth.branchOrdinal + ":" + birth.copyOrdinal;
        if (!continued.add(latchKey)) {
            return;
        }
        openLatches = Math.max(0, openLatches - 1);
        ImpactPartition partition = ImpactPartition.excluding(target == null ? null : target.getUUID());
        OcclusionSnapshot snapshot = OcclusionSnapshot.capture(castLevel, point, direction, birth.child.radius, partition);
        int nowTick = owner.getServer().getTickCount();
        for (int childOrdinal = 0; childOrdinal < birth.child.ownCopies; childOrdinal++) {
            pendingChildren += 1;
            int delay = birth.child.stagger ? BatchReleasePlan.STAGGER_GAP * childOrdinal : 0;
            int capturedOrdinal = childOrdinal;
            if (delay <= 0) {
                spawnChild(birth, snapshot, partition, point, direction, capturedOrdinal);
                continue;
            }
            RootCastBindings.retain(rootCastId);
            ChainScheduler.schedule(owner.getServer(), nowTick + delay, () -> {
                try {
                    spawnChild(birth, snapshot, partition, point, direction, capturedOrdinal);
                } finally {
                    RootCastBindings.release(rootCastId);
                }
            });
        }
        maybeFinish();
    }

    private void expireLatch(BatchReleasePlan.ParentBirth birth) {
        if (finished || birth.child == null) {
            return;
        }
        String latchKey = birth.branchOrdinal + ":" + birth.copyOrdinal;
        if (!continued.add(latchKey)) {
            return;
        }
        openLatches = Math.max(0, openLatches - 1);
        maybeFinish();
    }

    private void spawnChild(BatchReleasePlan.ParentBirth birth, OcclusionSnapshot snapshot, ImpactPartition partition,
                            Vec3 point, Vec3 direction, int childOrdinal) {
        try {
            if (!stillValid() || birth.child == null) {
                return;
            }
            HitClock hitClock = new HitClock();
            BirthLayout.Slot slot = layout(childOrdinal, birth.child.ownCopies, birth.branchOrdinal, hitClock,
                    birth.child.earliestSweep, 0.0D, true, snapshot, partition);
            slot.parentCopyOrdinal = birth.copyOrdinal;
            slot.upwellThisCast = birth.child.upwellPath;
            slot.parallelThisCast = birth.child.parallelPath;
            slot.forcedOrigin = point;
            slot.forcedDirection = direction;
            if (birth.child.parallelPath) {
                slot.parallelHeading = parallelHeading;
            }
            BirthLayout.install(slot);
            ReleaseOutcome outcome = spawn(birth.child.segment, birth.child.entityLock, birth.child.dropPath, point, direction);
            if (outcome != null && outcome.committed()) {
                budget.commit(birth.child.hostPrice);
                if (childRetained.add(birth.branchOrdinal) && birth.child.retainedPrice > 0) {
                    budget.commit(birth.child.retainedPrice);
                }
                noteSequential(birth.child.segment, true);
                CarrierHooks.notifyBorn(handoff(birth.branchOrdinal, childOrdinal, hitClock, point, direction, true));
            }
        } finally {
            BirthLayout.clear();
            noteChildFinished();
        }
    }

    private BirthLayout.Slot layout(int copyOrdinal, int spreadCount, int branchOrdinal, HitClock hitClock,
                                    boolean earliestSweep, double childRadius, boolean childInstance,
                                    OcclusionSnapshot snapshot, ImpactPartition partition) {
        BirthLayout.Slot slot = new BirthLayout.Slot();
        slot.copyOrdinal = copyOrdinal;
        slot.spreadCount = spreadCount;
        slot.respectLanding = true;
        slot.earliestSweep = earliestSweep;
        slot.hitClock = hitClock;
        slot.rootCastId = rootCastId;
        slot.trainingCastId = rootCastId;
        slot.branchOrdinal = branchOrdinal;
        slot.childRadius = childRadius;
        slot.childInstance = childInstance;
        slot.occlusion = snapshot;
        slot.partition = partition == null ? ImpactPartition.none() : partition;
        return slot;
    }

    private static Vec3 horizontalCastHeading(Vec3 look, float yawDegrees) {
        if (look != null) {
            double horizontalLength = Math.sqrt(look.x * look.x + look.z * look.z);
            if (horizontalLength >= 1.0E-4) {
                return new Vec3(look.x / horizontalLength, 0.0, look.z / horizontalLength);
            }
        }
        double yawRadians = Math.toRadians(yawDegrees);
        return new Vec3(-Math.sin(yawRadians), 0.0, Math.cos(yawRadians));
    }

    private ReleaseOutcome spawn(ChainSegment segment, boolean entityLock, boolean dropPath, Vec3 point, Vec3 direction) {
        Technique action = techniques.get(segment.actionIndex());
        BirthLayout.Slot laid = BirthLayout.current();
        if (laid != null) {
            laid.resourceCommit = true;
            laid.resourceLoad = ResourceEnchantCatalog.collect(skill, segment.enchantIndexes());
            ReleaseDefinition definition = ReleaseRegistry.get(action.getId());
            laid.bodyScaledBase = definition == null ? 0 : definition.bodyScaledSeedBase();
            DomainSpawnInheritance.install(laid, ReleaseExecutionContext.current(), action);
        }
        EnchantmentResolution enchantments = SkillSegmentMath.resolveSegmentEnchantments(skill, segment);
        EnchantBonus bonus = EnchantBonus.resolve(skill, segment.enchantIndexes(), action.getBaseDamage(), 1);
        bonus = DomainSpawnInheritance.finish(owner, action, skill, segment.enchantIndexes(), bonus);
        float damage = SkillSegmentMath.configuredSegmentDamage(action, segment, weaponBonus,
                SkillSegmentMath.segmentMagicDamage(skill, segment), attributeBonus, bonus,
                sequentialContribution(segment, action));
        boolean carries = !segment.enchantIndexes().isEmpty()
                || (bonus.resourceLoad != null && !bonus.resourceLoad.empty());
        Vec3 look = direction == null ? owner.getLookAngle() : direction;
        Vec3 place = point == null ? owner.position() : point;
        ReleaseBatch previousBatch = ReleaseBatch.current();
        ReleaseBatch geometryBatch = null;
        TrainingDamage.Scope trainingCast = TrainingDamage.cast(rootCastId);
        if (point == null) {
            geometryBatch = ReleaseBatch.open(owner, skill);
            ReleaseBatch.bind(previousBatch);
        }
        try {
            return SkillSegmentRunner.commitHostGroup(owner, action, techniques, segment.actionIndex(), carrier,
                    damage, carries, enchantments, entityLock, dropPath, null, 1, geometryBatch, bonus, segment.actionIndex(),
                    look, place, point, look, hostCast, UUID.randomUUID(), null,
                    SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex()));
        } finally {
            trainingCast.close();
            if (geometryBatch != null) {
                ReleaseBatch.bind(previousBatch);
            }
        }
    }

    /** 批量父份或子份读取编译时已经绑定的贯穿额度。没有绑定时返回空。 */
    @Override
    public PiercingQuota piercingQuota(PierceTrajectory trajectory) {
        if (trajectory == null || plan == null || plan.modifierPlan() == null) {
            return null;
        }
        ChainModifierPlan modifierPlan = plan.modifierPlan();
        int hostSlot = trajectory.hostSlot();
        if (modifierPlan.piercingForHost(hostSlot) == null) {
            return null;
        }
        String quotaKey = trajectory.quotaKey();
        return piercingQuotas.computeIfAbsent(quotaKey, ignored -> new PiercingQuota(hostSlot));
    }

    /** 批量路线消费同一递势绑定。首份发布冻结贡献，复制份不再另取序号。 */
    private float sequentialContribution(ChainSegment segment, Technique action) {
        if (segment == null || action == null || action.getBaseDamage() <= 0f) {
            return 0f;
        }
        ChainModifierPlan.GroupBinding binding = null;
        for (ChainModifierPlan.GroupBinding candidate : plan.modifierPlan().groupBindings()) {
            if (candidate.sequential() && candidate.containsMember(segment.actionIndex())) {
                binding = candidate;
                break;
            }
        }
        if (binding == null) {
            return 0f;
        }
        SequentialLedger ledger = sequentialLedgers.computeIfAbsent(binding.rootSlot(),
                rootSlot -> new SequentialLedger(rootCastId, rootSlot));
        BirthLayout.Slot laid = BirthLayout.current();
        boolean childAttack = laid != null && laid.childInstance;
        float frozenBase = ledger.freezeContribution(segment.actionIndex(), action.getBaseDamage(),
                sequentialAttack(segment, childAttack));
        return Math.max(0f, frozenBase);
    }

    /** 父段和接续子段各有一个攻击对象。所有复制和错时后发份都复用它。 */
    private Object sequentialAttack(ChainSegment segment, boolean childAttack) {
        String attackKey = (childAttack ? "child:" : "parent:") + segment.actionIndex();
        return sequentialAttacks.computeIfAbsent(attackKey, ignored -> new Object());
    }

    /** 这一逻辑攻击的首份已经发布。身份保留到全部复制结清。 */
    private void noteSequential(ChainSegment segment, boolean childAttack) {
        SequentialLedger ledger = sequentialLedger(segment);
        if (ledger == null || segment == null) {
            return;
        }
        String attackKey = (childAttack ? "child:" : "parent:") + segment.actionIndex();
        if (sequentialAdvanced.add(attackKey)) {
            if (childAttack) {
                ledger.armContinuation();
            }
            ledger.notePublication(segment.actionIndex(), sequentialAttack(segment, childAttack));
            SequentialAmplifyVisuals.publish(owner, ledger.publishedSequence());
        }
    }

    private void noteSequentialContinuation(ChainSegment segment) {
        SequentialLedger ledger = sequentialLedger(segment);
        if (ledger != null) {
            ledger.armContinuation();
        }
    }

    private SequentialLedger sequentialLedger(ChainSegment segment) {
        if (segment == null) {
            return null;
        }
        ChainModifierPlan.GroupBinding binding = null;
        for (ChainModifierPlan.GroupBinding candidate : plan.modifierPlan().groupBindings()) {
            if (candidate.sequential() && candidate.containsMember(segment.actionIndex())) {
                binding = candidate;
                break;
            }
        }
        if (binding == null) {
            return null;
        }
        return sequentialLedgers.get(binding.rootSlot());
    }

    private HostHandoff handoff(int branchOrdinal, int copyOrdinal, HitClock hitClock, Vec3 point, Vec3 direction,
                                boolean childInstance) {
        return new HostHandoff(rootCastId, owner, branchOrdinal, copyOrdinal, hitClock, point, direction, childInstance);
    }

    private boolean stillValid() {
        if (finished || cancelToken.cancelled() || owner == null || !owner.isAlive() || owner.isRemoved()) {
            return false;
        }
        if (guidedPlan != null && !guidedPressLive()) {
            guidedPlan.close();
            guidedClosed = true;
            return false;
        }
        if (owner.serverLevel() != castLevel) {
            return false;
        }
        ItemStack hand = owner.getMainHandItem();
        if (hand.getItem() != carrier.getItem()) {
            return false;
        }
        if (StaffItem.holds(carrier)) {
            if (staffPayId != null && !staffPayId.equals(StaffItem.payIdentity(hand))) {
                return false;
            }
            return signature.equals(StaffSkills.signature(hand));
        }
        if (slot == 0 && com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.readsMixedChain(owner)) {
            Skill mixed = com.bslx.XueXiMod.status.wood.peach.PeachMixedChain.read(owner);
            return signature.equals(mixed == null ? "" : ChainSteps.signature(mixed));
        }
        Skill boundSkill = PlayerBoundSkills.get(owner, slot);
        String liveSignature = boundSkill == null ? "" : ChainSteps.signature(boundSkill);
        return signature.equals(liveSignature);
    }

    private boolean guidedAllows(BatchReleasePlan.ParentBirth birth) {
        if (guidedPlan == null || birth == null || birth.segment == null) {
            return true;
        }
        ChainModifierPlan.GroupBinding binding = guidedBinding(plan);
        if (binding == null || !binding.containsMember(birth.segment.actionIndex())) {
            return true;
        }
        return guidedPressLive() && !guidedPlan.closed() && birth.memberOrdinal == guidedCommitted;
    }

    private boolean bindingMember(BatchReleasePlan.ParentBirth birth) {
        if (guidedPlan == null || birth == null || birth.segment == null) {
            return false;
        }
        ChainModifierPlan.GroupBinding binding = guidedBinding(plan);
        return binding != null && binding.containsMember(birth.segment.actionIndex());
    }

    private boolean guidedPressLive() {
        return guidedPressToken != 0L
                && HoldRepeat.pressToken(owner.getUUID(), slot) == guidedPressToken
                && HoldRepeat.physicallyHeld(owner.getUUID(), slot)
                && !HoldRepeat.pressCancelled(owner.getUUID(), slot, guidedPressToken);
    }

    /** 同一引导拍只提交一次准星。复制份和错时后发份继续读这次冻结。 */
    private Vec3 commitGuidedAim(BatchReleasePlan.ParentBirth birth) {
        if (guidedPlan == null || guidedPlan.closed() || birth.memberOrdinal != guidedCommitted) {
            return null;
        }
        int nowTick = owner.getServer() == null ? guidedPlan.openedTick() : owner.getServer().getTickCount();
        GuidedReleasePlan.Beat beat = guidedPlan.commit(nowTick, owner.getLookAngle());
        if (beat == null) {
            guidedClosed = true;
            return null;
        }
        guidedCommitted++;
        guidedAnchorTick = nowTick;
        return beat.aim();
    }

    private void noteParentFinished() {
        if (finished) {
            return;
        }
        pendingParents = Math.max(0, pendingParents - 1);
        if (pendingParents == 0) {
            finishSequentialCopies(false);
        }
        maybeFinish();
    }

    private void noteChildFinished() {
        if (finished) {
            return;
        }
        pendingChildren = Math.max(0, pendingChildren - 1);
        if (pendingChildren == 0 && pendingParents == 0) {
            finishSequentialCopies(true);
        }
        maybeFinish();
    }

    /** 同一逻辑攻击的复制都结束后才推进一次。 */
    private void finishSequentialCopies(boolean childAttack) {
        String prefix = childAttack ? "child:" : "parent:";
        for (String attackKey : List.copyOf(sequentialAdvanced)) {
            if (!attackKey.startsWith(prefix)) {
                continue;
            }
            int actionIndex;
            try {
                actionIndex = Integer.parseInt(attackKey.substring(prefix.length()));
            } catch (NumberFormatException ignored) {
                continue;
            }
            ChainSegment segment = new com.bslx.XueXiMod.shu.technique.chain.ChainSegment(actionIndex, List.of());
            SequentialLedger ledger = sequentialLedger(segment);
            if (ledger != null) {
                ledger.finishPublication(actionIndex, sequentialAttacks.get(attackKey));
            }
        }
    }

    private void maybeFinish() {
        if (!finished && pendingParents == 0 && pendingChildren == 0 && openLatches == 0) {
            finish();
        }
    }

    private void cancel() {
        cancelToken.cancel();
        closeGuidedNow(true);
        if (finished) {
            return;
        }
        aborted = true;
        pendingParents = 0;
        pendingChildren = 0;
        openLatches = 0;
        finish();
    }

    private void finish() {
        if (finished) {
            return;
        }
        finished = true;
        if (guidedCloserBound) {
            guidedCloserBound = false;
            HoldRepeat.closeGuided(owner.getUUID(), slot, guidedPressToken);
        }
        budget.settle(owner);
        if (!aborted) {
            int nowTick = owner.getServer() == null ? 0 : owner.getServer().getTickCount();
            CastCooldown.mark(owner, carrier, slot, nowTick + Math.max(plan.scaledCooldown, 1));
        }
        CastCooldown.release(carrierKey);
        hostCast.release();
        RootCastBindings.release(rootCastId);
        OPEN.remove(carrierKey);
    }

    /** 取消、松手或提交失败时停掉还没发出的引导份额，并放开这一次执行锁。 */
    private void closeGuidedNow() {
        closeGuidedNow(false);
    }

    private void closeGuidedNow(boolean finishNow) {
        boolean wasOpen = guidedPlan != null && !guidedPlan.closed();
        if (guidedPlan != null) {
            guidedPlan.close();
        }
        guidedClosed = true;
        if (wasOpen) {
            int shownCount = guidedPlan == null ? 0 : guidedPlan.memberSlots().size();
            int shownStyle = guidedPlan == null ? 0 : guidedPlan.style();
            GuidedReleaseVisuals.cancel(owner, guidedPressToken, guidedCommitted, shownCount, shownStyle);
        }
        if (guidedCloserBound) {
            guidedCloserBound = false;
            HoldRepeat.closeGuided(owner.getUUID(), slot, guidedPressToken);
        }
        CastCooldown.release(carrierKey);
        if (finishNow && !finished) {
            aborted = pendingParents > 0 || pendingChildren > 0 || openLatches > 0 || guidedCommitted == 0;
            pendingParents = 0;
            pendingChildren = 0;
            openLatches = 0;
            finish();
        }
    }

    /** 输入关闭只匹配登记时的令牌。已发出的宿主攻击不回收。 */
    private void closeFromInput() {
        guidedCloserBound = false;
        closeGuidedNow(false);
    }

    private static int fistHeartStyle(List<Technique> techniques, BatchReleasePlan plan) {
        if (plan == null || plan.modifierPlan() == null) {
            return 0;
        }
        FiveFingerHeartRecognition.Match match = FiveFingerHeartRecognition.match(techniques, plan.modifierPlan());
        return match == null ? 0 : GuidedReleasePlan.FIST_HEART_STYLE;
    }
}
