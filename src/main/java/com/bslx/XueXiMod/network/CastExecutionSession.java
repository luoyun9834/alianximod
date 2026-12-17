package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.debug.DebugLog;
import com.bslx.XueXiMod.player.ManaPaymentReceipt;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.bind.BoundReleasePlan;
import com.bslx.XueXiMod.shu.technique.release.bind.PublicationAttempt;
import com.bslx.XueXiMod.shu.technique.ActionWindow;
import com.bslx.XueXiMod.shu.technique.EnchantmentResolution;
import com.bslx.XueXiMod.shu.technique.chain.ChainScheduler;
import com.bslx.XueXiMod.shu.technique.chain.ChainSegment;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantBonus;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantmentSnapshot;
import com.bslx.XueXiMod.shu.technique.release.ReleaseBatch;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseInput;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastExpansion;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalIntent;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalEffects;
import com.bslx.XueXiMod.shu.technique.release.chain.ChainModifierPlan;
import com.bslx.XueXiMod.shu.technique.release.chain.FiveFingerHeartRecognition;
import com.bslx.XueXiMod.shu.technique.release.chain.GuidedReleasePlan;
import com.bslx.XueXiMod.shu.technique.release.chain.PiercingQuota;
import com.bslx.XueXiMod.shu.technique.release.chain.SequentialLedger;
import com.bslx.XueXiMod.shu.technique.release.sword.SwordLightPierce;
import com.bslx.XueXiMod.shu.technique.release.sword.PierceTrajectory;
import com.bslx.XueXiMod.shu.technique.release.entity.HostCast;
import com.bslx.XueXiMod.shu.technique.release.water.CastSource;
import com.bslx.XueXiMod.shu.technique.release.entity.HostGroupIds;
import com.bslx.XueXiMod.shu.technique.release.barrier.BarrierService;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainService;
import com.bslx.XueXiMod.shu.technique.release.field.FieldZones;
import com.bslx.XueXiMod.shu.technique.release.guard.GuardStates;
import com.bslx.XueXiMod.shu.technique.release.momentum.ChargeGate;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.training.TrainingDamage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 多重释放的父会话。成员按展开的间隔排队，同一成员的复制同一刻提交。
 * 执行锁和正式冷却分开。游标和冷却只在全部分组终结时各做一次。
 */
public final class CastExecutionSession implements ActionWindow.Sink, SwordLightPierce.QuotaSource {
    static final int STEP_GAP = MulticastExpansion.MEMBER_GAP_TICKS;

    private static final ConcurrentHashMap<String, CastExecutionSession> OPEN = new ConcurrentHashMap<>();

    /** 这位玩家是否还有未终结的批量施法会话。只读。 */
    public static CastExecutionSession current(ServerPlayer player) {
        if (player == null) {
            return null;
        }
        UUID ownerId = player.getUUID();
        for (CastExecutionSession session : OPEN.values()) {
            if (!session.closed && session.owner != null && ownerId.equals(session.owner.getUUID())) {
                return session;
            }
        }
        return null;
    }

    private final ServerPlayer owner;
    private final ItemStack carrier;
    private final int slot;
    private final CastSource castSource;
    private final String carrierKey;
    private final Skill skill;
    private final List<Technique> techniques;
    private final List<ChainSegment> segments;
    private final CompiledReleaseStep plan;
    private final float weaponBonus;
    private final String signature;
    private final int stepCount;
    private final CastPlanContext planContext;
    private final DomainOpening domainOpening;
    private final ServerLevel castLevel;
    private final int castEpoch;
    private final Set<UUID> processedTargets = new HashSet<>();
    private final List<Group> groups = new ArrayList<>();

    private ManaPaymentReceipt actionReceipt;
    private boolean accepted;
    private boolean actionEnded;
    private boolean legalCollision;
    private boolean terminalAlready;
    private boolean closed;
    private boolean reserveFailed;
    private int pending;
    private HostCast hostCast;
    private final Set<String> conditionalUsage = new HashSet<>();
    private final UUID trainingCastId = UUID.randomUUID();
    private final GuidedReleasePlan guidedPlan;
    private final SequentialLedger sequentialLedger;
    private final Map<String, PiercingQuota> piercingQuotas = new ConcurrentHashMap<>();
    private final Map<String, Object> sequentialAttacks = new ConcurrentHashMap<>();
    private final Set<String> sequentialAdvanced = ConcurrentHashMap.newKeySet();
    private boolean guidedOpened;
    private int guidedCommitted;
    private int guidedAnchorTick = -1;
    private int guidedNextIndex;
    private long guidedPressToken;
    private boolean guidedCloserBound;
    private boolean cursorReady;
    private boolean explicitCancel;
    private boolean progressClosed;
    private boolean executionUnlocked;
    private final CastStepCommit progressCommit;

    private CastExecutionSession(ServerPlayer owner, ItemStack carrier, int slot, CastSource castSource, String carrierKey, Skill skill,
                                 List<Technique> techniques, List<ChainSegment> segments, CompiledReleaseStep plan,
                                 float weaponBonus, String signature, int stepCount, CastPlanContext planContext,
                                 DomainOpening domainOpening, CastStepCommit progressCommit) {
        this.owner = owner;
        this.carrier = carrier;
        this.slot = slot;
        this.castSource = castSource;
        this.carrierKey = carrierKey;
        this.skill = skill;
        this.techniques = techniques;
        this.segments = segments;
        this.plan = plan;
        this.weaponBonus = weaponBonus;
        this.signature = signature;
        this.stepCount = stepCount;
        this.planContext = planContext;
        this.domainOpening = domainOpening;
        this.progressCommit = progressCommit;
        this.castLevel = owner.serverLevel();
        this.castEpoch = ChargeGate.epoch(owner.getUUID());
        TrainingDamage.beginCast(this.trainingCastId);
        TrainingDamage.rememberOrigin(this.trainingCastId, carrier,
                skill == null || skill.getName() == null ? "" : skill.getName(), slot);
        ChainModifierPlan.GroupBinding guidedBinding = guidedBinding(plan);
        this.guidedPlan = guidedBinding == null
                ? null
                : new GuidedReleasePlan(trainingCastId, guidedBinding.rootSlot(), guidedBinding.memberSlots(),
                        ChainModifierPlan.guidedOpeningTicks(), ChainModifierPlan.guidedIntervalTicks(),
                        fistHeartStyle(techniques, plan));
        ChainModifierPlan.GroupBinding sequentialBinding = sequentialBinding(plan);
        this.sequentialLedger = sequentialBinding == null
                ? null
                : new SequentialLedger(trainingCastId, sequentialBinding.rootSlot());
    }

    private static ChainModifierPlan.GroupBinding guidedBinding(CompiledReleaseStep plan) {
        if (plan == null || plan.modifierPlan() == null || plan.expansion() == null) {
            return null;
        }
        return plan.modifierPlan().guidedForRoot(plan.expansion().startIndex());
    }

    private static ChainModifierPlan.GroupBinding sequentialBinding(CompiledReleaseStep plan) {
        if (plan == null || plan.modifierPlan() == null || plan.expansion() == null) {
            return null;
        }
        return plan.modifierPlan().sequentialForRoot(plan.expansion().startIndex());
    }

    /**
     * 一条复制轨迹的贯穿额度。
     * 宿主没有贯穿绑定时返回空。命中侧按这个额度去重和停墙，不在这里结算伤害。
     */
    @Override
    public PiercingQuota piercingQuota(PierceTrajectory trajectory) {
        if (trajectory == null || plan == null || plan.modifierPlan() == null) {
            return null;
        }
        int hostSlot = trajectory.hostSlot();
        if (plan.modifierPlan().piercingForHost(hostSlot) == null) {
            return null;
        }
        String quotaKey = trajectory.quotaKey();
        return piercingQuotas.computeIfAbsent(quotaKey, ignored -> new PiercingQuota(hostSlot));
    }

    /** 本组递势账。没有递势绑定时返回空，调用方只在实际发布时冻结贡献。 */
    public SequentialLedger sequentialLedger() {
        return sequentialLedger;
    }

    /** 本组引导计划。没有引导绑定时返回空。 */
    public GuidedReleasePlan guidedPlan() {
        return guidedPlan;
    }

    static CastTiming open(ServerPlayer owner, ItemStack carrier, int slot, CastSource castSource, Skill skill, List<Technique> techniques,
                           List<ChainSegment> segments, CompiledReleaseStep plan, float weaponBonus,
                           String signature, int stepCount) {
        return open(owner, carrier, slot, castSource, skill, techniques, segments, plan, weaponBonus, signature, stepCount, null);
    }

    static CastTiming open(ServerPlayer owner, ItemStack carrier, int slot, CastSource castSource, Skill skill, List<Technique> techniques,
                           List<ChainSegment> segments, CompiledReleaseStep plan, float weaponBonus,
                           String signature, int stepCount, CastPlanContext planContext) {
        return open(owner, carrier, slot, castSource, skill, techniques, segments, plan, weaponBonus, signature, stepCount,
                planContext, null, null);
    }

    static CastTiming open(ServerPlayer owner, ItemStack carrier, int slot, CastSource castSource, Skill skill, List<Technique> techniques,
                           List<ChainSegment> segments, CompiledReleaseStep plan, float weaponBonus,
                           String signature, int stepCount, CastPlanContext planContext, DomainOpening domainOpening) {
        return open(owner, carrier, slot, castSource, skill, techniques, segments, plan, weaponBonus, signature, stepCount,
                planContext, domainOpening, null);
    }

    static CastTiming open(ServerPlayer owner, ItemStack carrier, int slot, CastSource castSource, Skill skill, List<Technique> techniques,
                           List<ChainSegment> segments, CompiledReleaseStep plan, float weaponBonus,
                           String signature, int stepCount, CastPlanContext planContext, DomainOpening domainOpening,
                           CastStepCommit progressCommit) {
        if (plan.members.isEmpty()) {
            owner.sendSystemMessage(Component.literal("§c双重释放后面没有可放的术式，这次没有释放"));
            return CastTiming.rejected();
        }
        String carrierKey = CastCooldown.carrierKey(owner, carrier, slot);
        if (!CastCooldown.acquire(carrierKey)) {
            return CastTiming.rejected();
        }
        CastExecutionSession session = new CastExecutionSession(owner, carrier, slot, castSource, carrierKey, skill, techniques,
                segments, plan, weaponBonus, signature, stepCount, planContext, domainOpening, progressCommit);
        if (domainOpening != null) {
            domainOpening.expectDelayedPlacement();
        }
        OPEN.put(carrierKey, session);
        if (plan.actionLed) {
            return session.startAction();
        }
        return session.startOrdinary();
    }

    public static void cancelOwned(ServerPlayer owner) {
        BatchCastSession.cancelOwned(owner);
        if (owner == null) {
            return;
        }
        List<CastExecutionSession> living = new ArrayList<>(OPEN.values());
        for (CastExecutionSession session : living) {
            if (owner.getUUID().equals(session.owner.getUUID())) {
                session.cancel();
            }
        }
    }

    public static void cancelAll() {
        BatchCastSession.cancelAll();
        List<CastExecutionSession> living = new ArrayList<>(OPEN.values());
        for (CastExecutionSession session : living) {
            session.cancel();
        }
    }

    private CastTiming startAction() {
        actionReceipt = ManaPaymentReceipt.charge(owner, plan.actionShare, true);
        if (actionReceipt == null) {
            dropUnaccepted();
            return CastTiming.insufficient();
        }
        ChainSegment action = segments.get(plan.actionSegment);
        Technique technique = techniques.get(action.actionIndex());
        if (!SkillSegmentRunner.playAction(owner, technique, techniques, action.actionIndex(), carrier, this, plan.actionInput, planContext)) {
            dropUnaccepted();
            owner.sendSystemMessage(Component.literal("§c动作没有开始，这次没有释放"));
            return CastTiming.rejected();
        }
        accepted = true;
        return deferredTiming(owner.getServer().getTickCount());
    }

    private CastTiming startOrdinary() {
        int nowTick = owner.getServer().getTickCount();
        if (guidedPlan != null) {
            if (!HoldRepeat.consumeFreshPress(owner.getUUID(), slot)) {
                dropUnaccepted();
                return CastTiming.rejected();
            }
            guidedPlan.open(nowTick);
            guidedOpened = true;
            guidedPressToken = HoldRepeat.pressToken(owner.getUUID(), slot);
            HoldRepeat.bindGuided(owner.getUUID(), slot, guidedPressToken, this::closeFromInput);
            guidedCloserBound = true;
            HoldRepeat.spendGuided(owner.getUUID(), slot);
            GuidedReleaseVisuals.begin(owner, guidedPressToken, guidedPlan.memberSlots().size(), guidedPlan.style());
        }
        UUID groupId = UUID.randomUUID();
        ActionContact contact = new ActionContact(owner.getUUID(), nowTick, owner.position(), owner.getLookAngle(), groupId);
        beginGroup(contact);
        if (!accepted) {
            boolean unpaid = reserveFailed;
            dropUnaccepted();
            return unpaid ? CastTiming.insufficient() : CastTiming.rejected();
        }
        return deferredTiming(nowTick);
    }

    /** 延迟会话的熟练度只在会话结束提交，外部同步看到空名单。 */
    private CastTiming deferredTiming(int startedTick) {
        return CastTiming.deferred(startedTick, List.of());
    }

    @Override
    public void onContact(UUID targetId, Vec3 point, Vec3 direction) {
        if (closed || terminalAlready || !plan.actionLed || actionEnded) {
            return;
        }
        Entity found = castLevel.getEntity(targetId);
        if (!(found instanceof LivingEntity living) || !ActionWindow.hostileTo(owner, living)) {
            return;
        }
        if (!processedTargets.add(targetId)) {
            return;
        }
        legalCollision = true;
        Vec3 aimed = direction == null || direction.lengthSqr() < 1.0E-8 ? owner.getLookAngle() : direction.normalize();
        Vec3 anchor = point == null ? living.position() : point;
        beginGroup(new ActionContact(targetId, owner.getServer().getTickCount(), anchor, aimed, UUID.randomUUID()));
    }

    @Override
    public void onEnded() {
        if (actionEnded || terminalAlready) {
            return;
        }
        actionEnded = true;
        tryFinish();
    }

    @Override
    public boolean closed() {
        return closed || terminalAlready;
    }

    private void cancel() {
        if (terminalAlready) {
            return;
        }
        explicitCancel = true;
        closed = true;
        if (!accepted) {
            settleCursor();
            dropUnaccepted();
            return;
        }
        actionEnded = true;
        List<Group> pendingGroups = new ArrayList<>(groups);
        for (Group group : pendingGroups) {
            finishGroup(group);
        }
        tryFinish();
        closeHostLedger();
    }

    private boolean beginGroup(ActionContact contact) {
        if (closed || terminalAlready) {
            return false;
        }
        int memberCount = plan.members.size();
        if (memberCount <= 0) {
            return false;
        }
        Group group = new Group(contact, memberCount);
        groups.add(group);
        pending++;
        Integer quotedBill = plan.groupBill();
        if (quotedBill == null) {
            reserveFailed = true;
            finishGroup(group);
            return false;
        }
        GroupBudget budget = GroupBudget.reserve(owner, quotedBill);
        if (budget == null) {
            reserveFailed = true;
            finishGroup(group);
            return false;
        }
        group.budget = budget;
        if (guidedPlan != null && !guidedOpened) {
            budget.settle(owner);
            finishGroup(group);
            return false;
        }
        try (TrainingDamage.Scope trainingCast = TrainingDamage.cast(this.trainingCastId)) {
            group.batch = ReleaseBatch.open(owner, skill);
        }
        String groupToken = contact.groupId() == null ? "none" : contact.groupId().toString();
        String openingToken = domainOpening == null ? "none" : domainOpening.laneToken();
        ExplicitHostOffers.capture(group.batch, skill, techniques, segments, domainOpening, owner,
                "group:" + openingToken + ":" + groupToken);
        group.landings = new Vec3[memberCount];
        for (int landingIndex = 0; landingIndex < memberCount; landingIndex++) {
            ChainSegment listed = plan.members.get(landingIndex);
            group.landings[landingIndex] = SkillChainPlan.spaceLanding(owner, skill, techniques, listed.actionIndex());
        }
        ReleaseBatch.unbind();
        boolean firstCommitted = false;
        int anchorTick = owner.getServer() == null ? 0 : owner.getServer().getTickCount();
        try {
            ReleaseOutcome first = guidedPlan == null
                    ? deliverMember(group, 0)
                    : ReleaseOutcome.committed(anchorTick);
            anchorTick = guidedPlan == null ? first.tick() : guidedPlan.openedTick();
            firstCommitted = guidedPlan != null || first.committed();
            if (guidedPlan == null && first.committed()) {
                cursorReady = true;
            }
            if (!firstCommitted && !first.reason().isEmpty()) {
                owner.sendSystemMessage(Component.literal("§c" + first.reason()));
            }
            if (guidedPlan == null && first.committed()) {
                finishSequential(0);
            }
        } catch (Throwable thrown) {
            DebugLog.log("多重成员执行异常：" + thrown);
            firstCommitted = false;
        }
        if (firstCommitted) {
            accepted = true;
            if (!plan.actionLed) {
                legalCollision = true;
                actionEnded = true;
            }
        }
        if (guidedPlan == null) {
            group.settleMember(0);
        }
        if (!firstCommitted || (guidedPlan == null && group.openMembers() == 0)) {
            finishGroup(group);
            return firstCommitted || (plan.actionLed && accepted);
        }
        if (owner.getServer() == null) {
            finishGroup(group);
            return true;
        }
        if (guidedPlan != null) {
            guidedAnchorTick = anchorTick;
            scheduleGuided(group, 0);
            return true;
        }
        for (int memberIndex = 1; memberIndex < memberCount; memberIndex++) {
            if (group.closed || terminalAlready) {
                break;
            }
            int scheduledIndex = memberIndex;
            long delayedTick = (long) anchorTick + memberDelay(memberIndex);
            int fireTick = delayedTick > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) delayedTick;
            try {
                ChainScheduler.schedule(owner.getServer(), fireTick, () -> runScheduledMember(group, scheduledIndex));
            } catch (Throwable thrown) {
                DebugLog.log("多重成员排程异常：" + thrown);
                finishGroup(group);
                return true;
            }
        }
        return true;
    }

    /** 引导只排下一发。上一发实际提交后，再按间隔排后面的份额。 */
    private void scheduleGuided(Group group, int memberIndex) {
        if (guidedPlan == null || group == null || group.closed || memberIndex < 0 || memberIndex >= plan.members.size()) {
            return;
        }
        int dueTick = memberIndex == 0
                ? guidedPlan.openedTick() + ChainModifierPlan.guidedOpeningTicks()
                : guidedAnchorTick + ChainModifierPlan.guidedIntervalTicks();
        if (owner.getServer() == null) {
            finishGroup(group);
            return;
        }
        ChainScheduler.schedule(owner.getServer(), Math.max(0, dueTick), () -> runScheduledMember(group, memberIndex));
    }

    private void runScheduledMember(Group group, int memberIndex) {
        if (group.closed || terminalAlready) {
            return;
        }
        try {
            if (closed || !continues()) {
                finishGroup(group);
                return;
            }
            if (guidedPlan != null && !guidedPlan.closed()) {
                GuidedReleasePlan.Beat beat = guidedPlan.commit(owner.getServer().getTickCount(), owner.getLookAngle());
                if (beat == null) {
                    finishGroup(group);
                    return;
                }
                group.guidedAim = beat.aim();
            }
            ReleaseOutcome delivered = deliverMember(group, memberIndex);
            if (delivered != null && delivered.committed()) {
                cursorReady = true;
                guidedCommitted++;
                if (guidedPlan != null) {
                    guidedAnchorTick = owner.getServer() == null ? guidedAnchorTick : owner.getServer().getTickCount();
                    GuidedReleaseVisuals.attack(owner, guidedPressToken, guidedCommitted,
                            guidedPlan.memberSlots().size(), guidedPlan.style());
                }
                finishSequential(memberIndex);
            } else if (guidedPlan != null) {
                closeGuidedNow();
                return;
            } else if (delivered != null && !delivered.committed() && stopsSequence(memberIndex)) {
                stopSequentialAfter(group, memberIndex);
                finishGroup(group);
                return;
            }
            if (guidedPlan != null && delivered != null && delivered.committed()) {
                guidedNextIndex = memberIndex + 1;
                if (guidedNextIndex < plan.members.size()) {
                    scheduleGuided(group, guidedNextIndex);
                } else {
                    GuidedReleaseVisuals.complete(owner, guidedPressToken, guidedCommitted,
                            guidedPlan.memberSlots().size(), guidedPlan.style());
                }
            }
        } catch (Throwable thrown) {
            DebugLog.log("多重成员执行异常：" + thrown);
            if (guidedPlan != null) {
                closeGuidedNow();
            }
        } finally {
            if (group.closed) {
                return;
            }
            if (!group.tracksMember(memberIndex)) {
                finishGroup(group);
                return;
            }
            if (group.settleMember(memberIndex) && group.openMembers() == 0) {
                finishGroup(group);
            }
        }
    }

    private ReleaseOutcome deliverMember(Group group, int memberIndex) {
        int nowTick = owner.getServer() == null ? 0 : owner.getServer().getTickCount();
        if (memberIndex < 0 || memberIndex >= plan.members.size()) {
            return ReleaseOutcome.rejected(nowTick, "");
        }
        return commitMember(group, memberIndex);
    }

    /** 引导按实际提交节拍；没有引导时仍用多重原来的间隔。 */
    private int memberDelay(int memberIndex) {
        if (guidedPlan == null || memberIndex <= 0) {
            return plan.gapTicks(memberIndex);
        }
        return memberIndex * ChainModifierPlan.guidedIntervalTicks();
    }

    private int memberShareAt(int memberIndex) {
        if (memberIndex < 0 || memberIndex >= plan.memberShares.size()) {
            return 0;
        }
        return plan.memberShares.get(memberIndex);
    }

    private void retainPreparedMember(Group group, int memberIndex) {
        int ruleShare = memberIndex == 0 ? Math.max(0, plan.ruleShare) : 0;
        group.retainWholeMember(memberIndex, memberShareAt(memberIndex), ruleShare);
    }

    private static int[] splitMemberShare(int memberShare, int copyCount) {
        int safeCopies = Math.max(1, copyCount);
        int safeShare = Math.max(0, memberShare);
        int baseShare = safeShare / safeCopies;
        int remainder = safeShare % safeCopies;
        int[] copyPrices = new int[safeCopies];
        for (int copyIndex = 0; copyIndex < safeCopies; copyIndex++) {
            copyPrices[copyIndex] = baseShare + (copyIndex < remainder ? 1 : 0);
        }
        return copyPrices;
    }

    private ReleaseOutcome commitMember(Group group, int memberIndex) {
        int nowTick = owner.getServer() == null ? 0 : owner.getServer().getTickCount();
        if (!continues()) {
            return ReleaseOutcome.cancelled(nowTick, "施法已经中断");
        }
        ChainSegment member = plan.members.get(memberIndex);
        Technique technique = techniques.get(member.actionIndex());
        MemberCastView castView = plan.memberView(memberIndex);
        ReleaseInput chainInput = castView != null ? castView.chainInput : plan.memberInput(memberIndex);
        Vec3 point = group.contact.point();
        Vec3 look = group.guidedAim != null ? group.guidedAim : group.contact.direction();
        SkillSegmentRunner.bindMemberView(castView);
        try {
        if (technique.isEnchantment()) {
            SkillChainPlan.imprintSelection(owner, skill, List.of(member.actionIndex()), 1);
            retainPreparedMember(group, memberIndex);
            return ReleaseOutcome.committed(nowTick);
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        int copies = castView != null
                ? Math.max(1, castView.copyCount)
                : Math.max(1, SkillChainPlan.copiesBefore(segments, techniques, segments.indexOf(member), planContext));
        boolean memberLock = castView != null
                ? definition != null && definition.acceptsInitialAim() && castView.entityLock
                : SkillChainPlan.lockThisCast(techniques, member.actionIndex(), planContext);
        boolean memberDrop = castView != null
                ? definition != null && definition.acceptsPathOverride() && castView.drop
                : SkillChainPlan.dropThisCast(techniques, segments, member.actionIndex(), planContext);
        EnchantmentSnapshot snapshot = com.bslx.XueXiMod.shu.technique.release.domain.DomainSpawnInheritance.inheritContact(
                ContactCast.snapshot(skill, member, owner));
        String resolvedClaim = group.contact.groupId().toString();
        BoundReleasePlan boundPlan = domainOpening == null ? null : domainOpening.planFor(member.actionIndex());
        if (boundPlan != null) {
            String boundClaim = domainOpening.claimFor(boundPlan);
            if (boundClaim != null) {
                resolvedClaim = boundClaim;
            }
        }
        final String claimSuffix = resolvedClaim;
        if (definition != null && technique.getBaseDamage() <= 0f && definition.conditionalEffect() != null) {
            UUID operationId = UUID.randomUUID();
            ManaPaymentReceipt parentReceipt = group.budget == null ? null : group.budget.receipt;
            Vec3 frozenLanding = group.landingAt(memberIndex);
            if (memberLock) {
                SkillSegmentRunner.bindEntityLock(true);
            }
            com.bslx.XueXiMod.status.wood.peach.PeachCastContext.freezeLanding(frozenLanding);
            ReleaseOutcome outcome;
            try {
                try (TrainingDamage.Scope trainingCast = TrainingDamage.cast(this.trainingCastId)) {
                    outcome = SkillSegmentRunner.commitConditional(owner, definition, operationId, snapshot, chainInput, parentReceipt);
                }
            } finally {
                com.bslx.XueXiMod.status.wood.peach.PeachCastContext.thawLanding();
            }
            if (outcome.committed()) {
                recordConditionalUse(technique);
                retainPreparedMember(group, memberIndex);
            }
            return outcome;
        }
        if (definition != null && technique.getBaseDamage() <= 0f && definition.domain() != null) {
            DomainWave.Held domainHeld = DomainWave.hold(owner, skill, technique, member.enchantIndexes());
            boolean retained;
            com.bslx.XueXiMod.shu.technique.release.domain.motion.DomainCastContext domainContext =
                    SkillSegmentRunner.domainSpace(owner, techniques, member.actionIndex(), group.contact.groupId(),
                            plan.actionLed, point, castView);
            try {
                retained = publishReservedCopies(group, memberIndex, copies, () -> DomainWave.openReserved(
                        owner, technique, definition.domain(), copies, snapshot, point,
                        claimSuffix, chainInput, boundPlan, domainHeld, domainContext,
                        domainOpening == null ? null : domainOpening::notePlaced));
            } finally {
                DomainWave.release(domainHeld);
            }
            return retained ? ReleaseOutcome.committed(nowTick) : ReleaseOutcome.rejected(nowTick, "");
        }
        if (definition != null && technique.getBaseDamage() <= 0f && definition.barrier() != null) {
            boolean retained = publishReservedCopies(group, memberIndex, copies, () -> BarrierService.tryPlaceReserved(
                    owner, definition.barrier(), copies, snapshot, point, look, claimSuffix, chainInput));
            return retained ? ReleaseOutcome.committed(nowTick) : ReleaseOutcome.rejected(nowTick, "");
        }
        if (definition != null && technique.getBaseDamage() <= 0f && definition.guard() != null) {
            long waveKey = group.contact.groupId().getLeastSignificantBits() ^ member.actionIndex();
            boolean retained = publishReservedCopies(group, memberIndex, 1, () -> {
                boolean placed = GuardStates.activateReserved(owner, definition.guard(), waveKey, chainInput);
                if (placed && snapshot != null) {
                    GuardStates.bindContact(owner, snapshot);
                }
            });
            return retained ? ReleaseOutcome.committed(nowTick) : ReleaseOutcome.rejected(nowTick, "");
        }
        ReleaseBatch previous = ReleaseBatch.current();
        ReleaseBatch.bind(group.batch);
        TrainingDamage.Scope trainingCast = TrainingDamage.cast(this.trainingCastId);
        try {
            if (definition != null && definition.submitsHostGroup()) {
                return publishHostMember(group, memberIndex, nowTick, member, technique, definition, copies,
                        chainInput, look, point, snapshot, memberLock, memberDrop);
            }
            ReleaseBatch.Tally tally = copies > 1 ? group.batch.openGroupTally() : null;
            EnchantmentResolution enchantments = SkillSegmentMath.resolveSegmentEnchantments(skill, member);
            EnchantBonus bonus = com.bslx.XueXiMod.shu.technique.release.domain.DomainSpawnInheritance.finish(
                    owner, technique, skill, member.enchantIndexes(),
                    EnchantBonus.resolve(skill, member.enchantIndexes(), technique.getBaseDamage(), 1));
            float damage = SkillSegmentMath.configuredSegmentDamage(technique, member, weaponBonus,
                    SkillSegmentMath.segmentMagicDamage(skill, member), null, bonus,
                    sequentialContribution(member, technique));
            boolean fieldHost = definition != null && definition.fieldRadius() > 0f;
            boolean carries = !fieldHost && technique.getBaseDamage() > 0f
                    && (!member.enchantIndexes().isEmpty() || (bonus.resourceLoad != null && !bonus.resourceLoad.empty()));
            boolean anyCommitted = false;
            int commitTick = nowTick;
            UUID publicationRound = UUID.randomUUID();
            int ruleShare = memberIndex == 0 ? Math.max(0, plan.ruleShare) : 0;
            group.armLoosePublication(publicationRound, memberIndex, splitMemberShare(memberShareAt(memberIndex), copies), ruleShare);
            PublicationAttempt.bindLedger(publicationRound, group);
            try {
                for (int copyIndex = 0; copyIndex < copies; copyIndex++) {
                    PublicationAttempt attempt = PublicationAttempt.openLoose(publicationRound, memberIndex, copyIndex);
                    if (attempt == null) {
                        continue;
                    }
                    try {
                        ReleaseOutcome outcome = SkillSegmentRunner.commitNow(owner, technique, techniques, member.actionIndex(), carrier,
                                damage, carries, enchantments,
                                memberLock, memberDrop,
                                tally, copyIndex, copies, group.batch, bonus, memberIndex, look, point, chainInput, planContext);
                        if (attempt.accepted()) {
                            anyCommitted = true;
                            commitTick = outcome.tick();
                noteSequentialPublication(memberIndex);
                        }
                    } catch (Throwable thrown) {
                        DebugLog.log("多重复制执行异常：" + thrown);
                        if (attempt.accepted()) {
                            anyCommitted = true;
                        }
                    } finally {
                        attempt.close();
                    }
                }
            } finally {
                group.clearLoosePublication();
                PublicationAttempt.unbindLedger(publicationRound);
            }
            if (!anyCommitted) {
                return ReleaseOutcome.rejected(nowTick, "没有可提交的释放");
            }
            if (fieldHost && snapshot != null) {
                FieldZones.bindBorn(owner.getUUID(), snapshot, commitTick);
            }
            return ReleaseOutcome.committed(commitTick);
        } finally {
            trainingCast.close();
            ReleaseBatch.bind(previous);
        }
        } finally {
            SkillSegmentRunner.clearMemberView();
        }
    }

    private boolean publishReservedCopies(Group group, int memberIndex, int copyCount, ReservedPlacement placement) {
        int safeCopies = Math.max(1, copyCount);
        UUID publicationRound = UUID.randomUUID();
        int ruleShare = memberIndex == 0 ? Math.max(0, plan.ruleShare) : 0;
        group.armLoosePublication(publicationRound, memberIndex,
                splitMemberShare(memberShareAt(memberIndex), safeCopies), ruleShare);
        PublicationAttempt.bindLedger(publicationRound, group);
        PublicationAttempt attempt = PublicationAttempt.openLoose(publicationRound, memberIndex, 0);
        boolean retained = false;
        try {
            if (attempt != null) {
                placement.place();
            }
        } catch (Throwable thrown) {
            DebugLog.log("多重成员发布异常：" + thrown);
        } finally {
            if (attempt != null) {
                attempt.close();
            }
            retained = group.retainedAnyCopy();
            group.clearLoosePublication();
            PublicationAttempt.unbindLedger(publicationRound);
        }
        return retained;
    }

    private ReleaseOutcome publishHostMember(Group group, int memberIndex, int nowTick, ChainSegment member,
                                              Technique technique, ReleaseDefinition definition, int copies,
                                              ReleaseInput chainInput, Vec3 look, Vec3 point, EnchantmentSnapshot snapshot,
                                              boolean memberLock, boolean memberDrop) {
        ReleaseBatch.Tally tally = copies > 1 ? group.batch.openGroupTally() : null;
        HostCast parentCast = hostLedger();
        UUID hostGroup = HostGroupIds.sessionHost(group.contact.groupId(), memberIndex);
        EnchantmentResolution enchantments = SkillSegmentMath.resolveSegmentEnchantments(skill, member);
        EnchantBonus bonus = com.bslx.XueXiMod.shu.technique.release.domain.DomainSpawnInheritance.finish(
                owner, technique, skill, member.enchantIndexes(),
                EnchantBonus.resolve(skill, member.enchantIndexes(), technique.getBaseDamage(), 1));
        float damage = SkillSegmentMath.configuredSegmentDamage(technique, member, weaponBonus,
                SkillSegmentMath.segmentMagicDamage(skill, member), null, bonus,
                sequentialContribution(member, technique));
        boolean fieldHost = definition.fieldRadius() > 0f;
        boolean carries = !fieldHost && technique.getBaseDamage() > 0f
                && (!member.enchantIndexes().isEmpty() || (bonus.resourceLoad != null && !bonus.resourceLoad.empty()));
        UUID publicationRound = UUID.randomUUID();
        int ruleShare = memberIndex == 0 ? Math.max(0, plan.ruleShare) : 0;
        group.armLoosePublication(publicationRound, memberIndex,
                new int[] {Math.max(0, memberShareAt(memberIndex))}, ruleShare);
        PublicationAttempt.bindLedger(publicationRound, group);
        PublicationAttempt attempt = PublicationAttempt.openHostGroup(publicationRound, memberIndex);
        ReleaseOutcome outcome = ReleaseOutcome.rejected(nowTick, "");
        try {
            outcome = SkillSegmentRunner.commitHostGroup(owner, technique, techniques, member.actionIndex(), carrier,
                    damage, carries, enchantments,
                    memberLock, memberDrop,
                    tally, copies, group.batch, bonus, memberIndex, look, point, point, look, parentCast, hostGroup, null,
                    chainInput, planContext);
        } catch (Throwable thrown) {
            DebugLog.log("宿主组发布异常：" + thrown);
        } finally {
            if (attempt != null) {
                if (outcome != null && outcome.committed()) {
                    attempt.noteHostCommitted(true);
                    noteSequentialPublication(memberIndex);
                }
                attempt.close();
            }
            group.clearLoosePublication();
            PublicationAttempt.unbindLedger(publicationRound);
        }
        boolean retained = group.memberWasRetained(memberIndex);
        if (!retained && attempt == null && outcome != null && outcome.committed()) {
            retainPreparedMember(group, memberIndex);
            retained = true;
        }
        if (!retained) {
            return outcome == null ? ReleaseOutcome.rejected(nowTick, "") : outcome;
        }
        int commitTick = outcome == null ? nowTick : outcome.tick();
        if (fieldHost && snapshot != null) {
            FieldZones.bindBorn(owner.getUUID(), snapshot, commitTick);
        }
        if (outcome != null && outcome.committed()) {
            return outcome;
        }
        return ReleaseOutcome.committed(commitTick);
    }

    private void finishGroup(Group group) {
        if (group.closed) {
            return;
        }
        group.closed = true;
        if (guidedPlan != null) {
            guidedPlan.close();
            if (guidedCommitted == 0 && group.budget != null) {
                group.budget.settle(owner);
                group.budget = null;
            }
        }
        if (group.budget != null) {
            group.budget.settle(owner);
        }
        pending = Math.max(0, pending - 1);
        tryFinish();
    }

    private void tryFinish() {
        if (!actionEnded || pending != 0 || terminalAlready || !accepted) {
            return;
        }
        terminalAlready = true;
        closed = true;
        releaseGuidedCloser();
        int nowTick = owner.getServer().getTickCount();
        if (guidedPlan != null) {
            guidedPlan.close();
        }
        if (sequentialLedger != null) {
            sequentialLedger.close();
        }
        int cooldown = legalCollision ? plan.fullCooldown : plan.actionCooldown;
        int readyTick = nowTick + Math.max(cooldown, 1);
        CastCooldown.mark(owner, carrier, slot, readyTick);
        settleCursor();
        settleOpening();
        for (Technique technique : proficiencyTechniques(techniques)) {
            SkillUsePacket.recordTechniqueUse(owner, technique, conditionalUsage);
        }
        OPEN.remove(carrierKey, this);
        unlockExecutionOnce();
        closeHostLedger();
        DebugLog.log("多重释放结算 碰撞=" + legalCollision + " 冷却=" + cooldown + " 重放=" + readyTick);
    }

    private void dropUnaccepted() {
        if (terminalAlready) {
            return;
        }
        terminalAlready = true;
        closed = true;
        releaseGuidedCloser();
        for (Group group : groups) {
            if (!group.closed && group.budget != null) {
                group.budget.settle(owner);
            }
            group.closed = true;
        }
        if (actionReceipt != null) {
            actionReceipt.refund(owner);
        }
        settleCursor();
        settleOpening();
        unlockExecutionOnce();
        OPEN.remove(carrierKey, this);
        closeHostLedger();
    }

    private void settleCursor() {
        if (progressClosed) {
            return;
        }
        progressClosed = true;
        if (progressCommit == null) {
            return;
        }
        boolean actionReady = guidedPlan == null && plan != null && plan.actionLed && accepted;
        if (!explicitCancel && (cursorReady || actionReady)) {
            progressCommit.allowCursor();
            progressCommit.commitSuccess(owner, carrier);
            return;
        }
        progressCommit.cancel();
    }

    private void settleOpening() {
        if (domainOpening != null) {
            domainOpening.abandonDelayed();
        }
    }

    private void unlockExecutionOnce() {
        if (executionUnlocked) {
            return;
        }
        executionUnlocked = true;
        releaseGuidedCloser();
        CastCooldown.release(carrierKey);
    }

    private HostCast hostLedger() {
        if (hostCast == null) {
            hostCast = HostCast.open(owner.getUUID(), castSource);
        }
        return hostCast;
    }

    private void closeHostLedger() {
        HostCast current = hostCast;
        if (current != null) {
            current.close();
        }
        if (sequentialLedger != null) {
            sequentialLedger.close();
        }
        if (guidedPlan != null) {
            guidedPlan.close();
        }
    }

    /**
     * 首份实际发布时占用递势序号，并冻结加到宿主原始基础伤害上的贡献。
     * 同发复制、贯穿目标和后发份读取同一份，宿主原有缩放仍只走一次。
     */
    private float sequentialContribution(ChainSegment member, Technique technique) {
        if (sequentialLedger == null || member == null || technique == null || technique.getBaseDamage() <= 0f) {
            return 0f;
        }
        ChainModifierPlan.GroupBinding binding = sequentialBinding(plan);
        if (binding == null || !binding.containsMember(member.actionIndex())) {
            return 0f;
        }
        float frozenBase = sequentialLedger.freezeContribution(member.actionIndex(), technique.getBaseDamage(),
                sequentialAttack(memberIndexOf(member), member.actionIndex()));
        return Math.max(0f, frozenBase);
    }

    private int memberIndexOf(ChainSegment member) {
        if (member == null || plan == null) {
            return -1;
        }
        for (int memberIndex = 0; memberIndex < plan.members.size(); memberIndex++) {
            if (plan.members.get(memberIndex) == member) {
                return memberIndex;
            }
        }
        return -1;
    }

    /** 这一段的首份实际发布后才推进。同段复制和错时后发份复用同一个攻击对象。 */
    private Object sequentialAttack(int memberIndex, int hostSlot) {
        String attackKey = memberIndex + ":" + hostSlot;
        return sequentialAttacks.computeIfAbsent(attackKey, ignored -> new Object());
    }

    private void finishSequential(int memberIndex) {
        if (sequentialLedger == null || memberIndex < 0 || memberIndex >= plan.members.size()) {
            return;
        }
        ChainSegment member = plan.members.get(memberIndex);
        ChainModifierPlan.GroupBinding binding = sequentialBinding(plan);
        if (binding == null || member == null || !binding.containsMember(member.actionIndex())) {
            return;
        }
        sequentialLedger.finishPublication(member.actionIndex(), sequentialAttack(memberIndex, member.actionIndex()));
    }

    /** 顺序成员被拒绝后，取消同一序列里尚未提交的后续成员。 */
    private void stopSequentialAfter(Group group, int memberIndex) {
        if (group == null) {
            return;
        }
        for (int later = memberIndex + 1; later < plan.members.size(); later++) {
            if (group.tracksMember(later) && !group.memberWasRetained(later)) {
                group.settleMember(later);
            }
        }
    }

    /** 这一逻辑攻击的首份已经进入世界。复制份复用，不再删除身份。 */
    private void noteSequentialPublication(int memberIndex) {
        if (sequentialLedger == null || memberIndex < 0 || memberIndex >= plan.members.size()) {
            return;
        }
        ChainSegment member = plan.members.get(memberIndex);
        ChainModifierPlan.GroupBinding binding = sequentialBinding(plan);
        if (binding == null || member == null || !binding.containsMember(member.actionIndex())) {
            return;
        }
        String attackKey = memberIndex + ":" + member.actionIndex();
        if (!sequentialAdvanced.add(attackKey)) {
            return;
        }
        if (memberIndex > 0 && binding.containsMember(plan.members.get(memberIndex - 1).actionIndex())) {
            sequentialLedger.armContinuation();
        }
        sequentialLedger.notePublication(member.actionIndex(), sequentialAttack(memberIndex, member.actionIndex()));
        SequentialAmplifyVisuals.publish(owner, sequentialLedger.publishedSequence());
    }

    private boolean stopsSequence(int memberIndex) {
        if (memberIndex < 0 || memberIndex >= plan.members.size()) {
            return false;
        }
        Technique technique = techniques.get(plan.members.get(memberIndex).actionIndex());
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        return technique.getBaseDamage() <= 0f && ConditionalEffects.stopsSequence(definition);
    }

    private boolean continues() {
        boolean eligible = owner.isAlive() && owner.level() == castLevel && ChargeGate.same(owner.getUUID(), castEpoch);
        if (guidedPlan == null) {
            return eligible;
        }
        boolean samePress = guidedPressToken != 0L && HoldRepeat.pressToken(owner.getUUID(), slot) == guidedPressToken;
        boolean physicallyHeld = samePress && HoldRepeat.physicallyHeld(owner.getUUID(), slot);
        boolean pressCancelled = HoldRepeat.pressCancelled(owner.getUUID(), slot, guidedPressToken);
        if (!eligible || !physicallyHeld || pressCancelled) {
            guidedPlan.close();
            return false;
        }
        return true;
    }

    /** 提交失败或资格取消时立即停掉未提交份额，已出手的份额保留。 */
    private void closeGuidedNow() {
        boolean wasOpen = guidedPlan != null && !guidedPlan.closed();
        if (guidedPlan != null) {
            guidedPlan.close();
        }
        if (wasOpen) {
            int shownCount = guidedPlan == null ? 0 : guidedPlan.memberSlots().size();
            int shownStyle = guidedPlan == null ? 0 : guidedPlan.style();
            GuidedReleaseVisuals.cancel(owner, guidedPressToken, guidedCommitted, shownCount, shownStyle);
        }
        for (Group group : groups) {
            if (group != null && !group.closed) {
                finishGroup(group);
            }
        }
        if (!terminalAlready) {
            dropUnaccepted();
        }
    }

    /** 输入关闭回调已经把登记摘掉，这里不能再按同一令牌递归关闭。 */
    private void releaseGuidedCloser() {
        if (!guidedCloserBound) {
            return;
        }
        guidedCloserBound = false;
        HoldRepeat.closeGuided(owner.getUUID(), slot, guidedPressToken);
    }

    /** 输入包已经到达。状态由调用方更新，这里只关闭匹配引导组。 */
    private void closeFromInput() {
        guidedCloserBound = false;
        closeGuidedNow();
    }

    private static int fistHeartStyle(List<Technique> techniques, CompiledReleaseStep plan) {
        if (plan == null || plan.modifierPlan() == null) {
            return 0;
        }
        FiveFingerHeartRecognition.Match match = FiveFingerHeartRecognition.match(techniques, plan.modifierPlan());
        return match == null ? 0 : GuidedReleasePlan.FIST_HEART_STYLE;
    }

    private void recordConditionalUse(Technique technique) {
        SkillUsePacket.recordTechniqueUse(owner, technique, conditionalUsage);
    }

    private static boolean isConditionalTechnique(Technique technique) {
        if (technique == null || technique.getBaseDamage() > 0f) {
            return false;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        return definition != null && definition.conditionalEffect() != null;
    }

    /** 没有条件术式时原样交回，延后释放的熟练度名单不变。 */
    private static List<Technique> proficiencyTechniques(List<Technique> techniques) {
        boolean conditionalPresent = false;
        for (Technique technique : techniques) {
            if (isConditionalTechnique(technique)) {
                conditionalPresent = true;
                break;
            }
        }
        if (!conditionalPresent) {
            return techniques;
        }
        List<Technique> visible = new ArrayList<>();
        for (Technique technique : techniques) {
            if (!isConditionalTechnique(technique)) {
                visible.add(technique);
            }
        }
        return visible;
    }

    @FunctionalInterface
    private interface ReservedPlacement {
        void place();
    }

    private static final class Group implements PublicationAttempt.Ledger {
        final ActionContact contact;
        private final boolean[] memberSettled;
        private final boolean[] memberRetained;
        private int openMembers;
        GroupBudget budget;
        ReleaseBatch batch;
        boolean closed;
        Vec3[] landings = new Vec3[0];
        private UUID publicationRound;
        private int publicationMember = -1;
        private int[] copyPrices = new int[0];
        private boolean[] copyRetained = new boolean[0];
        private int armedRuleShare;
        private boolean ruleRetained;

        Group(ActionContact contact, int memberCount) {
            this.contact = contact;
            int safeCount = Math.max(0, memberCount);
            this.memberSettled = new boolean[safeCount];
            this.memberRetained = new boolean[safeCount];
            this.openMembers = safeCount;
        }

        Vec3 guidedAim;

        Vec3 landingAt(int memberIndex) {
            if (memberIndex < 0 || memberIndex >= landings.length) {
                return null;
            }
            return landings[memberIndex];
        }

        boolean tracksMember(int memberIndex) {
            return memberIndex >= 0 && memberIndex < memberSettled.length;
        }

        boolean settleMember(int memberIndex) {
            if (!tracksMember(memberIndex) || memberSettled[memberIndex]) {
                return false;
            }
            memberSettled[memberIndex] = true;
            if (openMembers > 0) {
                openMembers--;
            }
            return true;
        }

        int openMembers() {
            return openMembers;
        }

        boolean retainedAnyCopy() {
            for (boolean retained : copyRetained) {
                if (retained) {
                    return true;
                }
            }
            return false;
        }

        boolean memberWasRetained(int memberIndex) {
            return tracksMember(memberIndex) && memberRetained[memberIndex];
        }

        void armLoosePublication(UUID roundId, int memberIndex, int[] prices, int ruleShare) {
            this.publicationRound = roundId;
            this.publicationMember = memberIndex;
            this.copyPrices = prices == null ? new int[0] : prices;
            this.copyRetained = new boolean[this.copyPrices.length];
            this.armedRuleShare = Math.max(0, ruleShare);
        }

        void clearLoosePublication() {
            this.publicationRound = null;
            this.publicationMember = -1;
            this.copyPrices = new int[0];
            this.copyRetained = new boolean[0];
            this.armedRuleShare = 0;
        }

        void retainWholeMember(int memberIndex, int memberShare, int ruleShare) {
            if (!tracksMember(memberIndex) || memberRetained[memberIndex]) {
                return;
            }
            memberRetained[memberIndex] = true;
            if (budget == null || budget.settled) {
                return;
            }
            budget.commit(Math.max(0, memberShare));
            if (memberIndex == 0) {
                retainRule(ruleShare);
            }
        }

        @Override
        public boolean openingAllowed(UUID roundId) {
            return publicationRound != null && publicationRound.equals(roundId)
                    && !closed && budget != null && !budget.settled;
        }

        @Override
        public void attemptOpened(UUID roundId) {
        }

        @Override
        public void retainLoose(UUID roundId, int memberIndex, int copyIndex) {
            if (publicationRound == null || !publicationRound.equals(roundId) || memberIndex != publicationMember) {
                return;
            }
            if (copyIndex < 0 || copyIndex >= copyPrices.length || copyRetained[copyIndex]) {
                return;
            }
            if (budget == null || budget.settled) {
                return;
            }
            copyRetained[copyIndex] = true;
            budget.commit(Math.max(0, copyPrices[copyIndex]));
            if (memberIndex == 0) {
                retainRule(armedRuleShare);
            }
        }

        @Override
        public void retainHost(UUID roundId, int memberIndex) {
            if (publicationRound == null || !publicationRound.equals(roundId) || memberIndex != publicationMember) {
                return;
            }
            retainWholeMember(memberIndex, memberShareSum(copyPrices), armedRuleShare);
        }

        @Override
        public void attemptFinished(UUID roundId) {
        }

        private void retainRule(int ruleShare) {
            if (ruleRetained || budget == null || budget.settled) {
                return;
            }
            ruleRetained = true;
            budget.commit(Math.max(0, ruleShare));
        }

        private static int memberShareSum(int[] prices) {
            int summed = 0;
            if (prices == null) {
                return 0;
            }
            for (int price : prices) {
                summed += Math.max(0, price);
            }
            return summed;
        }
    }

}
