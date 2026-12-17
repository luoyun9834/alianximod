package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.debug.DebugLog;
import com.bslx.XueXiMod.debug.performance.PerfMetric;
import com.bslx.XueXiMod.debug.performance.PerformanceRecorder;
import com.bslx.XueXiMod.item.SkillCarrier;
import com.bslx.XueXiMod.item.StaffData;
import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.player.MagicPool;
import com.bslx.XueXiMod.player.ManaPaymentReceipt;
import com.bslx.XueXiMod.player.PlayerBoundSkills;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.skill.SkillType;
import com.bslx.XueXiMod.status.wood.vine.VineMarkActions;
import com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime;
import com.bslx.XueXiMod.shu.TechniqueAccess;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.technique.EnchantmentResolution;
import com.bslx.XueXiMod.shu.technique.TechniqueCastContext;
import com.bslx.XueXiMod.shu.technique.TechniqueEffect;
import com.bslx.XueXiMod.shu.technique.TechniqueEffectRegistry;
import com.bslx.XueXiMod.shu.technique.chain.ChainScheduler;
import com.bslx.XueXiMod.shu.technique.chain.ChainSegment;
import com.bslx.XueXiMod.shu.technique.chain.TechniqueChain;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantBonus;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantmentSnapshot;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseBatch;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseInput;
import com.bslx.XueXiMod.shu.technique.release.ReleaseKind;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.TrajectoryRulePreview;
import com.bslx.XueXiMod.shu.technique.release.chain.ChainModifierPlan;
import com.bslx.XueXiMod.shu.technique.release.barrier.BarrierService;
import com.bslx.XueXiMod.shu.technique.release.castpose.DaojueCastPose;
import com.bslx.XueXiMod.shu.technique.release.bind.BindingLayout;
import com.bslx.XueXiMod.shu.technique.release.bind.BoundReleasePlan;
import com.bslx.XueXiMod.shu.technique.release.bind.BoundReleases;
import com.bslx.XueXiMod.shu.technique.release.bind.StructureFault;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureCarrierGate;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureCompiler;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureDispatcher;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureInspection;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureStatus;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureTexts;
import com.bslx.XueXiMod.shu.technique.release.capture.CaptureCarrierCheck;
import com.bslx.XueXiMod.shu.technique.release.capture.CaptureCarrierDecision;
import com.bslx.XueXiMod.shu.technique.release.capture.CaptureDispatchResult;
import com.bslx.XueXiMod.shu.technique.release.capture.CapturedInput;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalIntent;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainSpawnInheritance;
import com.bslx.XueXiMod.shu.technique.release.domain.motion.DomainCastContext;
import com.bslx.XueXiMod.shu.technique.release.entity.HostCast;
import com.bslx.XueXiMod.shu.technique.release.entity.HostGroupCommit;
import com.bslx.XueXiMod.shu.technique.release.field.FieldSpawner;
import com.bslx.XueXiMod.shu.technique.release.field.FieldZones;
import com.bslx.XueXiMod.shu.technique.release.guard.GuardStates;
import com.bslx.XueXiMod.shu.technique.release.momentum.ChargeGate;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import com.bslx.XueXiMod.shu.technique.release.selfstatus.SelfStatusCommit;
import com.bslx.XueXiMod.shu.technique.release.water.CastSource;
import com.bslx.XueXiMod.shu.technique.release.water.WaterBeatBridge;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.training.TrainingDamage;
import com.bslx.XueXiMod.training.TrainingDummyInteraction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public class SkillUsePacket {
    public static final int GESTURE_ONCE = 0;
    public static final int GESTURE_HOLD = 1;
    public static final int GESTURE_DROP = 2;
    public static final int GESTURE_CANCEL = 3;

    private static final ThreadLocal<Boolean> ANNOUNCE = ThreadLocal.withInitial(() -> Boolean.TRUE);
    private static final ThreadLocal<Boolean> CHARGE_RELEASE = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> CHARGE_PERMIT = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> HOLD_REPEAT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final int slotIndex;
    private final int holdGesture;

    public SkillUsePacket(int slotIndex, int holdGesture) {
        this.slotIndex = slotIndex;
        this.holdGesture = holdGesture;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(slotIndex);
        buf.writeByte(holdGesture);
    }

    public static SkillUsePacket decode(FriendlyByteBuf buf) {
        return new SkillUsePacket(buf.readInt(), buf.readByte());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> {
            long releaseStart = PerformanceRecorder.begin();
            try {
                ServerPlayer player = context.get().getSender();
                if (player == null) {
                    return;
                }
                if (holdGesture == GESTURE_CANCEL) {
                    DaojueChargeSession.release(player, slotIndex, false);
                    HoldRepeat.suspend(player, slotIndex);
                    HoldRepeat.cancelPress(player.getUUID(), slotIndex);
                    HoldRepeat.closeGuided(player.getUUID(), slotIndex);
                    return;
                }
                if (holdGesture == GESTURE_DROP) {
                    if (slotIndex == 0) {
                        CHARGE_PERMIT.set(Boolean.TRUE);
                        try {
                            DaojueChargeSession.release(player, slotIndex, true);
                        } finally {
                            CHARGE_PERMIT.set(Boolean.FALSE);
                        }
                    }
                    HoldRepeat.dropPhysical(player, slotIndex);
                    HoldRepeat.closeGuided(player.getUUID(), slotIndex);
                    return;
                }
                if (holdGesture == GESTURE_HOLD) {
                    if (slotIndex == 0 && DaojueChargeSession.begin(player, slotIndex)) {
                        HoldRepeat.suspend(player, slotIndex);
                        return;
                    }
                    if (slotIndex == 0 && com.bslx.XueXiMod.item.DaojueChargeStaff.marked(player.getMainHandItem())) {
                        HoldRepeat.suspend(player, slotIndex);
                        return;
                    }
                    HoldRepeat.arm(player, slotIndex);
                }
                boolean keep = offer(player, slotIndex, true);
                if (holdGesture == GESTURE_HOLD && !keep) {
                    HoldRepeat.suspend(player, slotIndex);
                }
            } finally {
                PerformanceRecorder.end(PerfMetric.RELEASE_REQUEST, releaseStart);
            }
        });
        context.get().setPacketHandled(true);
    }

    /** 尝试放当前这一发。冷却中或魔力不够时仍保持按住；装配不合法时松开。 */
    static boolean offer(ServerPlayer player, int slotIndex, boolean announce) {
        return offer(player, slotIndex, announce, false);
    }

    /**
     * 测试命令的单次入口。仍走槽 0 的真实施法，返回现有接受或拒绝结果。
     * 按住会话未松开时不进入施法。
     */
    public static CastTiming offerOnce(ServerPlayer player, int slotIndex) {
        if (player == null || slotIndex != 0 || HoldRepeat.held(player.getUUID(), slotIndex)
                || com.bslx.XueXiMod.network.DaojueChargeSession.holding(player)) {
            return CastTiming.rejected();
        }
        boolean previous = ANNOUNCE.get();
        boolean previousCharge = CHARGE_RELEASE.get();
        ANNOUNCE.set(Boolean.TRUE);
        CHARGE_RELEASE.set(Boolean.FALSE);
        try {
            return new SkillUsePacket(slotIndex, GESTURE_ONCE).offerTimed(player);
        } finally {
            ANNOUNCE.set(previous);
            CHARGE_RELEASE.set(previousCharge);
        }
    }

    /** 蓄满松手的这一次仍走原施法链，但成功视觉改记为敕出。 */
    static boolean offer(ServerPlayer player, int slotIndex, boolean announce, boolean chargeRelease) {
        if (chargeRelease && !Boolean.TRUE.equals(CHARGE_PERMIT.get())) {
            return false;
        }
        boolean previous = ANNOUNCE.get();
        boolean previousCharge = CHARGE_RELEASE.get();
        ANNOUNCE.set(announce);
        CHARGE_RELEASE.set(chargeRelease);
        try {
            return new SkillUsePacket(slotIndex, GESTURE_ONCE).offerNow(player);
        } finally {
            ANNOUNCE.set(previous);
            CHARGE_RELEASE.set(previousCharge);
        }
    }

    /** 按住续发的后续拍。新按下的第一拍不走这里，避免吞掉必须重新按的升温或引导。 */
    static boolean offerFromHold(ServerPlayer player, int slotIndex, boolean announce) {
        boolean previousHold = HOLD_REPEAT.get();
        HOLD_REPEAT.set(Boolean.TRUE);
        try {
            return offer(player, slotIndex, announce);
        } finally {
            HOLD_REPEAT.set(previousHold);
        }
    }

    private static void tell(ServerPlayer player, String text) {
        if (!Boolean.TRUE.equals(ANNOUNCE.get()) || player == null || text == null) {
            return;
        }
        player.sendSystemMessage(Component.literal(text));
    }

    private boolean offerNow(ServerPlayer player) {
        CastTiming timing = offerTimed(player);
        if (timing.kind() == CastTiming.HELD) {
            return true;
        }
        return timing.accepted() ? true : timing.lacksMana();
    }

    private CastTiming offerTimed(ServerPlayer player) {
        ItemStack mainHand = player.getItemInHand(InteractionHand.MAIN_HAND);
        boolean staff = StaffItem.holds(mainHand);
        double cooldownReduction = 0.0;
        Double attributeDamageBonus = null;
        if (staff) {
            if (slotIndex != 0) {
                return CastTiming.rejected();
            }
            String staffRefusal = StaffSkills.castRefusal(player, mainHand);
            if (staffRefusal != null) {
                player.displayClientMessage(Component.translatable(staffRefusal), true);
                return CastTiming.rejected();
            }
            StaffData data = ((StaffItem) mainHand.getItem()).data();
            cooldownReduction = data.cooldownReduction();
            attributeDamageBonus = data.attributeDamageBonus();
        } else {
            if (slotIndex == 0 && com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.readsMixedChain(player)) {
                return castPeachMixed(player, mainHand);
            }
            if (slotIndex < 0 || slotIndex > 3) {
                return CastTiming.rejected();
            }
            if (!SkillCarrier.canRelease(mainHand)) {
                if (slotIndex == 0 && mainHand.isEmpty() && TrainingDummyInteraction.aimedAtDummy(player)) {
                    return CastTiming.rejected();
                }
                Skill peek = PlayerBoundSkills.get(player, slotIndex);
                if (peek == null || !SkillSegmentMath.allowsEmptyHandSwordCast(player, peek)) {
                    return CastTiming.rejected();
                }
            }
        }

        Skill skill = staff ? StaffSkills.asSkill(mainHand) : PlayerBoundSkills.get(player, slotIndex);
        if (skill == null) {
            tell(player, "§c这个槽位还没有装配剑技");
            return CastTiming.rejected();
        }
        if (!TechniqueAccess.skillAllowed(skill)) {
            tell(player, TechniqueAccess.DENIAL_TEXT);
            return CastTiming.rejected();
        }
        List<Integer> capturedSwordIndexes = List.of();
        if (staff) {
            CaptureCarrierCheck checked = ActorCaptureCarrierGate.inspect(skill, true, false);
            if (checked.decision() == CaptureCarrierDecision.REFUSED
                    || checked.decision() == CaptureCarrierDecision.DRAFT) {
                tell(player, checked.playerText());
                return CastTiming.rejected();
            }
            List<Technique> listedChain = skill.getTechniques();
            if (checked.decision() == CaptureCarrierDecision.READY && checked.plan() != null) {
                List<Integer> exemptions = new ArrayList<>();
                for (int techniqueIndex = 0; techniqueIndex < listedChain.size(); techniqueIndex++) {
                    Technique listed = listedChain.get(techniqueIndex);
                    if (ActorCaptureCarrierGate.permitsCapturedType(checked, techniqueIndex, listed)) {
                        exemptions.add(techniqueIndex);
                    }
                }
                capturedSwordIndexes = exemptions;
            }
            for (int techniqueIndex = 0; techniqueIndex < listedChain.size(); techniqueIndex++) {
                Technique listed = listedChain.get(techniqueIndex);
                if (listed == null || listed.getType() != TechniqueType.SWORD) {
                    continue;
                }
                if (checked.decision() == CaptureCarrierDecision.READY
                        && ActorCaptureCarrierGate.permitsCapturedType(checked, techniqueIndex, listed)) {
                    continue;
                }
                tell(player, "§c剑术不能由法杖释放");
                return CastTiming.rejected();
            }
        }
        String heldSwordRefusal = HeldSwordGate.refusal(mainHand, skill.getTechniques(), capturedSwordIndexes);
        if (heldSwordRefusal != null) {
            if (Boolean.TRUE.equals(ANNOUNCE.get())) {
                HeldSwordGate.tellLimited(player, heldSwordRefusal);
            }
            return CastTiming.rejected();
        }

        if (CastCooldown.busy(player, mainHand, slotIndex)) {
            if (Boolean.TRUE.equals(ANNOUNCE.get())) {
                DebugLog.log("释放中断：槽" + (slotIndex + 1) + " 链条尚未结束");
            }
            if (staff && slotIndex == 0 && com.bslx.XueXiMod.item.DaojueChargeStaff.marked(mainHand)) {
                return CastTiming.rejected();
            }
            return CastTiming.held();
        }
        if (staff && slotIndex == 0 && com.bslx.XueXiMod.item.DaojueChargeStaff.marked(mainHand)
                && !Boolean.TRUE.equals(CHARGE_RELEASE.get())) {
            return CastTiming.rejected();
        }
        DebugLog.log("释放槽" + (slotIndex + 1) + " " + skill.getName());

        if (skill.getType() == SkillType.SWORD) {
            VineMarkActions.armSword(player);
        }
        try {
        CastTiming timing = executeSkill(player, skill, mainHand, slotIndex, cooldownReduction, attributeDamageBonus);
        if (!timing.accepted()) {
            return timing;
        }
        finishAcceptedCast(player, mainHand, slotIndex, timing);
        PlayerShuData data = PlayerShuData.get(player);
        boolean leveledUp = false;
        for (Technique technique : timing.fired()) {
            data.incrementUsage(technique.getId());
            if (data.addUsageAndTryLevelUp(technique.getType(), player)) {
                leveledUp = true;
            }
        }
        PlayerShuData.save(player, data);

        if (leveledUp) {
            ModNetwork.sendToPlayer(player, new ShuSyncPacket(data));
        }
        return timing;
        } finally {
            VineMarkActions.disarmSword();
        }
    }

    private CastTiming castPeachMixed(ServerPlayer player, ItemStack mainHand) {
        if (!com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.holdsBoundSword(player)) {
            return CastTiming.rejected();
        }
        Skill skill = com.bslx.XueXiMod.status.wood.peach.PeachMixedChain.read(player);
        if (skill == null) {
            tell(player, "§c灼灼混合链还没有装配");
            return CastTiming.rejected();
        }
        String refusal = ChainAdmission.refusal(skill.getTechniques());
        if (refusal != null) {
            tell(player, "§c" + refusal);
            return CastTiming.rejected();
        }
        if (CastCooldown.busy(player, mainHand, 0)) {
            return CastTiming.held();
        }
        CastTiming timing = executeSkill(player, skill, mainHand, 0, 0.0d, null);
            if (timing.accepted()) {
                finishAcceptedCast(player, mainHand, 0, timing);
                syncProficiency(player, timing.fired());
            }
            return timing;
    }

    /** 和普通载体同一套熟练度同步。条件链的 fired 为空，不会把结算时已经记下的术式再记一次。 */
    private static void syncProficiency(ServerPlayer player, List<Technique> fired) {
        if (player == null || fired == null || fired.isEmpty()) {
            return;
        }
        PlayerShuData data = PlayerShuData.get(player);
        boolean leveledUp = false;
        for (Technique technique : fired) {
            if (technique == null) {
                continue;
            }
            data.incrementUsage(technique.getId());
            if (data.addUsageAndTryLevelUp(technique.getType(), player)) {
                leveledUp = true;
            }
        }
        PlayerShuData.save(player, data);
        if (leveledUp) {
            ModNetwork.sendToPlayer(player, new ShuSyncPacket(data));
        }
    }

    /** 普通载体和烁灼混合链共用成功收尾。延迟会话仍由实际结算者提交一次冷却。 */
    private static void finishAcceptedCast(ServerPlayer player, ItemStack weapon, int slot, CastTiming timing) {
        if (!timing.settlesLater()) {
            CastCooldown.mark(player, weapon, slot, timing.replayTick());
            DebugLog.log("释放时刻 开始=" + timing.startedTick() + " 末段=" + timing.finishedTick() + " 重放=" + timing.replayTick());
            return;
        }
        DebugLog.log("延迟释放已接受，冷却等到这一发结束");
    }

    private CastTiming castPeachToggle(ServerPlayer player) {
        com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.ToggleResult result =
                com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.tryToggle(player);
        if (result == com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.ToggleResult.REFUSED) {
            return CastTiming.rejected();
        }
        int nowTick = player.getServer().getTickCount();
        return CastTiming.accepted(nowTick, nowTick, nowTick, List.of(TechniqueManager.getById("peach_zhuozhuo")));
    }

    private static boolean peachToggleOnly(List<Technique> techniques) {
        return SkillSegmentMath.peachToggleOnly(techniques);
    }

    /** 原始链是否应在批量编译和分步前交给灼灼桃花开关。切片后的单步不能反过来冒充整链。 */
    static boolean routesPeachToggle(Skill skill) {
        return skill != null && peachToggleOnly(skill.getTechniques());
    }

    /**
     * 捕获整链在批量编译之前结束。普通链返回 null，继续原来的释放。
     * 计划或拒绝都不再回到主人循环。
     */
    private CastTiming routeCapture(ServerPlayer player, Skill skill, ItemStack weapon, int slot,
                                    double cooldownReduction, Double attributeDamageBonus, float weaponBonus,
                                    List<List<Integer>> steps, int cursor) {
        boolean staffCarrier = StaffItem.holds(weapon) && slot == 0;
        if (StaffItem.holds(weapon)) {
            String rawFault = StaffSkills.rawEntryFault(weapon);
            if (rawFault != null || !StaffSkills.matchesSkill(weapon, skill)) {
                HoldRepeat.drop(player, slot);
                tell(player, rawFault != null ? rawFault : ActorCaptureTexts.CHAIN_MISMATCH);
                return CastTiming.rejected();
            }
        }
        ActorCaptureInspection inspection = ActorCaptureCompiler.inspect(skill);
        if (inspection.status() == ActorCaptureStatus.NOT_APPLICABLE) {
            return null;
        }
        if (!captureStep(skill, steps, cursor)) {
            return null;
        }
        Vec3 rawLook = player.getLookAngle();
        Vec3 lookUnit = rawLook;
        double lookLength = rawLook.length();
        if (Double.isFinite(lookLength) && lookLength > 1.0E-6D) {
            lookUnit = rawLook.scale(1.0D / lookLength);
        }
        int serverGameTick = player.getServer() == null ? 0 : player.getServer().getTickCount();
        CapturedInput input = new CapturedInput(
                player.isShiftKeyDown(),
                player.position(),
                player.getEyePosition(),
                lookUnit,
                weaponBonus,
                attributeDamageBonus,
                cooldownReduction,
                weapon.copy(),
                slot,
                staffCarrier,
                serverGameTick);
        HoldRepeat.drop(player, slot);
        if (inspection.status() != ActorCaptureStatus.PLAN || inspection.plan() == null) {
            tell(player, inspection.playerText());
            return CastTiming.rejected();
        }
        CaptureDispatchResult result = ActorCaptureDispatcher.tryExecute(player, skill, inspection.plan(), input);
        if (!result.accepted()) {
            if (result.lacksMana()) {
                return CastTiming.insufficient();
            }
            tell(player, result.playerText());
            return CastTiming.rejected();
        }
        int scaledTicks = SkillSegmentMath.scaleCooldown(result.unscaledCooldownTicks(), cooldownReduction);
        int nowTick = player.getServer().getTickCount();
        int replayTick = scaledTicks <= 0 ? nowTick : nowTick + scaledTicks;
        Technique fired = result.captureTechnique();
        if (fired == null) {
            tell(player, ActorCaptureTexts.CHAIN_MISMATCH);
            return CastTiming.rejected();
        }
        return CastTiming.accepted(nowTick, nowTick, replayTick, List.of(fired));
    }

    private static boolean captureStep(Skill skill, List<List<Integer>> steps, int cursor) {
        if (skill == null || steps == null || steps.isEmpty()) {
            return true;
        }
        if (cursor < 0 || cursor >= steps.size()) {
            return false;
        }
        List<Technique> techniques = skill.getTechniques();
        for (int index : steps.get(cursor)) {
            if (index >= 0 && index < techniques.size()
                    && ActorCaptureCompiler.hostsCapture(techniques.get(index))) {
                return true;
            }
        }
        return false;
    }


    /**
     * 单独的弹道规则走有限视觉预览。
     * 组合、普通规则和未知装配返回空，继续原来的拒绝。
     */
    private static CastTiming routeStandaloneTrajectoryPreview(ServerPlayer player, Skill skill, int slot,
                                                               double cooldownReduction) {
        if (!TrajectoryRulePreview.isStandalone(skill)) {
            return null;
        }
        HoldRepeat.drop(player, slot);
        Technique technique = skill.getTechniques().get(0);
        int quotedCost = SkillSegmentMath.quotedMana(technique);
        if (!TrajectoryRulePreview.play(player, technique, quotedCost)) {
            return CastTiming.insufficient();
        }
        int nowTick = player.getServer().getTickCount();
        int scaledTicks = SkillSegmentMath.scaleCooldown(
                SkillSegmentMath.configuredBaseCooldown(technique), cooldownReduction);
        int replayTick = scaledTicks <= 0 ? nowTick : nowTick + scaledTicks;
        return CastTiming.accepted(nowTick, nowTick, replayTick, List.of(technique));
    }

    private CastTiming executeSkill(ServerPlayer player, Skill skill, ItemStack weapon, int slot,
                             double cooldownReduction, Double attributeDamageBonus) {
        if (!TechniqueAccess.skillAllowed(skill)) {
            tell(player, TechniqueAccess.DENIAL_TEXT);
            return CastTiming.rejected();
        }
        String mixedRefusal = ChainAdmission.refusal(skill.getTechniques());
        if (mixedRefusal != null) {
            String shownRefusal = mixedRefusal.startsWith("自身") ? mixedRefusal : "这个" + mixedRefusal;
            tell(player, "§c" + shownRefusal);
            return CastTiming.rejected();
        }
        CastTiming cooperativeTiming = CooperativeCastRouter.route(player, skill, weapon, slot, cooldownReduction);
        if (cooperativeTiming != null) {
            return cooperativeTiming;
        }
        CastTiming trajectoryPreview = routeStandaloneTrajectoryPreview(player, skill, slot, cooldownReduction);
        if (trajectoryPreview != null) {
            return trajectoryPreview;
        }
        double weaponDamage = player.getAttribute(Attributes.ATTACK_DAMAGE).getValue();
        float weaponBonus = (float) Math.max(0, weaponDamage - 1.0);
        boolean openedHere = DaojueCastPose.currentMark() == 0;
        int daojueMark = openedHere ? DaojueCastPose.open(player) : DaojueCastPose.currentMark();
        CastStepCommit stepCommit = null;
        DomainOpening trackedOpening = null;
        boolean progressHanded = false;
        try {
        if (routesPeachToggle(skill)) {
            return castPeachToggle(player);
        }
        Skill rawSkill = skill;
        if (StaffItem.holds(weapon)) {
            String rawFault = StaffSkills.rawEntryFault(weapon);
            if (rawFault != null || !StaffSkills.matchesSkill(weapon, rawSkill)) {
                HoldRepeat.drop(player, slot);
                tell(player, rawFault != null ? rawFault : ActorCaptureTexts.CHAIN_MISMATCH);
                return CastTiming.rejected();
            }
        }
        ActorCaptureInspection captureInspection = ActorCaptureCompiler.inspect(rawSkill);
        if (captureInspection.status() == ActorCaptureStatus.REFUSED) {
            HoldRepeat.drop(player, slot);
            tell(player, captureInspection.playerText());
            return CastTiming.rejected();
        }
        BindingLayout bindingLayout = BindingLayout.compile(rawSkill);
        if (bindingLayout.failed()) {
            List<StructureFault> layoutFaults = bindingLayout.faults();
            String faultText = layoutFaults.isEmpty() ? "领域绑定后面没有可绑定的攻击" : layoutFaults.get(0).message();
            tell(player, "§c" + faultText);
            return CastTiming.rejected();
        }
        String captureConflict = CastStepSelector.captureConflict(rawSkill, bindingLayout,
                captureInspection.status() == ActorCaptureStatus.PLAN ? captureInspection.plan() : null);
        if (captureConflict != null) {
            tell(player, "§c" + captureConflict);
            return CastTiming.rejected();
        }
        Skill projectedSkill = bindingLayout.projectedSkill();

        List<Technique> assembled = projectedSkill.getTechniques();
        String heldSwordRefusal = HeldSwordGate.refusal(weapon, assembled);
        if (heldSwordRefusal != null) {
            if (Boolean.TRUE.equals(ANNOUNCE.get())) {
                HeldSwordGate.tellLimited(player, heldSwordRefusal);
            }
            return CastTiming.rejected();
        }
        CastSource castSource = WaterBeatBridge.capture(player, slot);
        boolean peachMixed = slot == 0 && !StaffItem.holds(weapon)
                && com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.readsMixedChain(player);
        String laneName = ChainSteps.progressLane(StaffItem.holds(weapon), peachMixed);
        CompiledCastPlan castPlan = CastPlanCache.lookup(player.getServer(), projectedSkill);
        CastStepChoice stepChoice = CastStepSelector.choose(player, weapon, slot, rawSkill, projectedSkill,
                bindingLayout, castPlan, laneName, Boolean.TRUE.equals(HOLD_REPEAT.get()));
        if (stepChoice.kind() == CastStepChoice.COOLING || stepChoice.kind() == CastStepChoice.WAIT_PRESS) {
            return CastTiming.held();
        }
        CastStepSelection selection = stepChoice.selection();
        DomainCooldownClaim cooldownClaim = DomainCooldownClaim.reserve(player, stepChoice.hosts(), cooldownReduction);
        if (cooldownClaim.denied()) {
            return CastTiming.held();
        }
        trackedOpening = new DomainOpening(bindingLayout, selection.projectedIndexes(), UUID.randomUUID(), cooldownClaim);
        stepCommit = new CastStepCommit(player, weapon, slot, selection);
        final CastStepCommit frozenCommit = stepCommit;
        skill = selection.executionSkill();
        if (selection.captureStep()) {
            CastTiming captureTiming = routeCapture(player, rawSkill, weapon, slot, cooldownReduction,
                    attributeDamageBonus, weaponBonus, List.of(selection.originalIndexes()), 0);
            if (captureTiming == null) {
                tell(player, ActorCaptureTexts.CHAIN_MISMATCH);
                return CastTiming.rejected();
            }
            if (captureTiming.accepted() && selection.stepCount() > 0) {
                frozenCommit.allowCursor();
                frozenCommit.commitSuccess(player, weapon);
            }
            return captureTiming;
        }
        BatchReleasePlan batchPlan = BatchReleaseCompiler.compile(skill, cooldownReduction);
        if (batchPlan != null) {
            if (batchPlan.refusalKey() != null) {
                player.displayClientMessage(Component.translatable(batchPlan.refusalKey()), true);
                return CastTiming.rejected();
            }
            CastTiming batchTiming = BatchCastSession.open(player, weapon, slot, skill, batchPlan, weaponBonus,
                    attributeDamageBonus, frozenCommit);
            if (batchTiming.settlesLater()) {
                progressHanded = true;
            }
            return batchTiming;
        }

        final boolean stepped;
        final int stepCooldown;
        final String stepSignature;
        final int stepCount;
        final CastPlanContext planContext;
        stepped = selection.stepCount() > 0;
        stepCount = selection.stepCount();
        stepSignature = selection.signature();
        stepCooldown = stepped
                ? ChainSteps.cooldown(projectedSkill, selection.projectedIndexes(), cooldownReduction)
                : 0;
        planContext = selection.planContext();
        final DomainOpening domainOpening = trackedOpening;
        final int frozenStepCooldown = stepCooldown;

        List<Technique> techniques = skill.getTechniques();
        final Skill replaySkill = skill;
        List<ChainSegment> segments = planContext != null ? planContext.segments() : TechniqueChain.split(skill);

        boolean hasPlayable = false;
        for (ChainSegment segment : segments) {
            Technique listed = techniques.get(segment.actionIndex());
            if (SkillSegmentMath.isRemovedRule(listed.getId()) || SkillSegmentMath.isChainModifier(listed)) {
                continue;
            }
            hasPlayable = true;
            break;
        }
        if (!stepped && segments.isEmpty() && legalEnchantChain(techniques)) {
            return imprintEnchantChain(player, skill, techniques, cooldownReduction);
        }
        if (!stepped && peachToggleOnly(techniques)) {
            return castPeachToggle(player);
        }
        boolean hasSwordManip = SkillSegmentMath.hasSwordManipulation(techniques);
        if (!hasPlayable) {
            tell(player, "§c当前剑技没有可释放的伤害术式");
            return CastTiming.rejected();
        }
        if (hasSwordManip) {
            boolean holdingSword = weapon.getItem() instanceof SwordItem;
            boolean worldSword = SkillSegmentMath.hasPlantedWorldSword(player);
            if (!holdingSword && !worldSword) {
                tell(player, "§c需要手持剑");
                return CastTiming.rejected();
            }
        }
        PlayerShuData casterData = PlayerShuData.get(player);
        for (Technique listed : techniques) {
            ReleaseDefinition listedDefinition = ReleaseRegistry.get(listed.getId());
            if (listedDefinition != null && listedDefinition.domain() != null && !casterData.isUnlocked(listed)) {
                tell(player, "§c还没有学会释放" + listed.getName());
                return CastTiming.rejected();
            }
        }

        CompiledReleaseStep dualPlan = CompiledReleaseStep.compile(skill, techniques, segments, cooldownReduction, planContext);
        if (dualPlan != null) {
            if (dualPlan.chargeRefusal != null) {
                tell(player, "§c" + dualPlan.chargeRefusal);
                return CastTiming.rejected();
            }
            String memberRefusal = dualPlan.multicast()
                    ? ContactCast.refusal(skill, techniques, segments, dualPlan)
                    : ContactCast.refusal(skill, segments);
            if (memberRefusal != null) {
                tell(player, "§c" + memberRefusal);
                return CastTiming.rejected();
            }
            CastTiming dualTiming = CastExecutionSession.open(player, weapon, slot, castSource, skill, techniques, segments, dualPlan, weaponBonus,
                    stepSignature, stepCount, planContext, domainOpening, frozenCommit);
            if (dualTiming.settlesLater()) {
                progressHanded = true;
            }
            return dualTiming;
        }

        String contactRefusal = ContactCast.refusal(skill, segments);
        if (contactRefusal != null) {
            tell(player, "§c" + contactRefusal);
            return CastTiming.rejected();
        }

        final boolean conditionalChain = chainHasConditional(techniques, segments);
        final String conditionalLockKey = conditionalChain ? CastCooldown.carrierKey(player, weapon, slot) : null;
        final AtomicBoolean conditionalLockReleased = new AtomicBoolean(!conditionalChain);
        if (conditionalChain && !CastCooldown.acquire(conditionalLockKey)) {
            return CastTiming.rejected();
        }

        Integer cost = SkillChainPlan.pressCommitCost(techniques, segments, planContext);
        if (cost == null) {
            releaseConditionalLock(conditionalLockKey, conditionalLockReleased);
            player.displayClientMessage(Component.translatable("gui.xueximod.batch.quote_overflow"), true);
            return CastTiming.rejected();
        }
        if (!MagicPool.trySpend(player, cost)) {
            releaseConditionalLock(conditionalLockKey, conditionalLockReleased);
            return CastTiming.insufficient();
        }
        ManaPaymentReceipt pressReceipt = MagicPool.lastReceipt(player.getUUID());
        DaojueCastPose.noteCharge(daojueMark, pressReceipt);
        if (cost > 0) {
            MagicPool.showBalance(player);
        }
        boolean roseArmed = skill.getTechniques().stream()
                .anyMatch(technique -> technique != null && "vine_mark".equals(technique.getId()));
        if (roseArmed) {
            com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum.armPending(player,
                    pressReceipt == null ? null : pressReceipt.receiptId());
        }

        final HostCast conditionalCast;
        try {
            conditionalCast = openConditionalCast(player, techniques, segments, castSource);
        } catch (RuntimeException failure) {
            if (roseArmed) {
                com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum.clearPending(player);
            }
            releaseConditionalLock(conditionalLockKey, conditionalLockReleased);
            throw failure;
        }
        final AtomicInteger pendingConditional = new AtomicInteger();
        final AtomicInteger conditionalCommitted = new AtomicInteger();
        final AtomicBoolean conditionalFailed = new AtomicBoolean();
        final AtomicBoolean conditionalAborted = new AtomicBoolean();
        final AtomicBoolean handedOff = new AtomicBoolean();
        final AtomicBoolean parentSettled = new AtomicBoolean();
        final AtomicInteger succeededConditionalScaled = new AtomicInteger();
        final AtomicInteger capturedLastStart = new AtomicInteger();
        final AtomicReference<Technique> capturedTail = new AtomicReference<>();
        final AtomicBoolean enchantApplied = new AtomicBoolean();
        final Set<String> recordedUsage = new HashSet<>();
        final Set<String> succeededConditionalIds = new HashSet<>();
        final List<Technique> ordinarySucceeded = new ArrayList<>();
        final List<UncommittedShare> conditionalClaims = new ArrayList<>();
        final String frozenSignature = stepSignature;
        final int openedTick = player.getServer().getTickCount();
        int lastStartTick = openedTick;
        Technique tailTechnique = null;
        int failedFromIndex = -1;
        boolean stepFailed = false;
        final UUID trainingCastId = UUID.randomUUID();
        TrainingDamage.beginCast(trainingCastId);
        TrainingDamage.rememberOrigin(trainingCastId, weapon, skill == null || skill.getName() == null ? "" : skill.getName(), slot);
        try {
        try (TrainingDamage.Scope trainingCast = TrainingDamage.cast(trainingCastId)) {
        ReleaseBatch.open(player, skill);
        if (ReleaseBatch.current() != null) {
            ReleaseBatch.current().bindSustainSlot(slot);
            ReleaseBatch.current().installPiercing(ChainModifierPlan.compile(techniques,
                    skill.assemblySlots(), ChainModifierPlan.layoutColumns(skill)));
            ExplicitHostOffers.capture(ReleaseBatch.current(), skill, techniques, segments, domainOpening, player,
                    "chain:" + domainOpening.laneToken());
        }
        int startTick = openedTick;
        lastStartTick = startTick;
        ChainSegment previous = null;
        boolean removedRuleWarned = false;
        boolean enchantImprinted = false;

        int segmentIndex = 0;
        while (segmentIndex < segments.size()) {
            ChainSegment segment = segments.get(segmentIndex);
            Technique action = techniques.get(segment.actionIndex());

            int gap = 0;
            if (previous != null && !stepped) {
                gap = SkillSegmentMath.scaleCooldown(TechniqueChain.gapBefore(segment, previous, skill), cooldownReduction);
                startTick += gap;
            }
            lastStartTick = startTick;
            tailTechnique = action;

            if (SkillSegmentMath.isRemovedRule(action.getId())) {
                if (!removedRuleWarned) {
                    removedRuleWarned = true;
                    tell(player, "§c链里有已移除的术式，请重新装配");
                }
                segmentIndex += 1;
                previous = segment;
                continue;
            }

            ReleaseDefinition actionDef = ReleaseRegistry.get(action.getId());
            if (action != null && "peach_zhuozhuo".equals(action.getId())) {
                com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.tryToggle(player);
                tailTechnique = action;
                segmentIndex += 1;
                previous = segment;
                continue;
            }
            if (action.isEnchantment() && (actionDef == null || actionDef.domain() == null)) {
                if (!enchantImprinted) {
                    SkillChainPlan.imprintEnchant(player, skill, techniques, 1);
                    enchantImprinted = true;
                    enchantApplied.set(true);
                    if (roseArmed && pressReceipt != null) {
                        pressReceipt.retainShare(Math.max(0, cost));
                        com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.afterShareCommitted(pressReceipt);
                    }
                }
                tailTechnique = action;
                segmentIndex += 1;
                previous = segment;
                continue;
            }

            ChainRole role = SkillSegmentMath.roleOf(action);
            if (SkillSegmentMath.commitsSelfState(action)) {
                if (actionDef == null || actionDef.kind() != ReleaseKind.SELF_STATUS || actionDef.selfStatus() == null) {
                    tell(player, SelfStatusCommit.playerText());
                    if (roseArmed) {
                        com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum.clearPending(player);
                    }
                    return CastTiming.rejected();
                }
                SelfStatusCommit.Result statusResult = SelfStatusCommit.attempt(player, actionDef);
                if (statusResult == SelfStatusCommit.Result.NOT_APPLICABLE) {
                    if (cost > 0 && pressReceipt != null) {
                        pressReceipt.refund(player);
                    }
                    if (roseArmed) {
                        com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum.clearPending(player);
                    }
                    if (stepped && stepCount > 1) {
                        frozenCommit.allowCursor();
                        frozenCommit.commitSuccess(player, weapon);
                        tell(player, "§c这段当前不适用，松开后重新按");
                    } else {
                        tell(player, SelfStatusCommit.playerText());
                    }
                    return CastTiming.rejected();
                }
                if (statusResult == SelfStatusCommit.Result.INSUFFICIENT) {
                    tell(player, SelfStatusCommit.playerText());
                    if (roseArmed) {
                        com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum.clearPending(player);
                    }
                    return CastTiming.insufficient();
                }
                if (statusResult != SelfStatusCommit.Result.COMMITTED) {
                    tell(player, SelfStatusCommit.playerText());
                    if (roseArmed) {
                        com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum.clearPending(player);
                    }
                    return CastTiming.rejected();
                }
                if (stepped) {
                    frozenCommit.allowCursor();
                    frozenCommit.commitSuccess(player, weapon);
                }
                if (roseArmed && pressReceipt != null) {
                    pressReceipt.retainShare(Math.max(0, cost));
                    com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.afterShareCommitted(pressReceipt);
                }
                int nowTick = player.getServer().getTickCount();
                int scaledCooldown = SkillSegmentMath.scaleCooldown(
                        SkillSegmentMath.configuredBaseCooldown(action), cooldownReduction);
                int replayTick = scaledCooldown <= 0 ? nowTick : nowTick + scaledCooldown;
                return CastTiming.accepted(nowTick, nowTick, replayTick, List.of(action));
            }
            if (SkillSegmentMath.isOperationHost(role) || (actionDef != null && actionDef.manipulatesSwordEntities())) {
                ReleaseInput chainInput = SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex(), planContext);
                                ChainScheduler.schedule(player.getServer(), startTick,
                        SkillSegmentRunner.withTrainingCast(trainingCastId,
                        SkillSegmentRunner.buildSegmentRunner(player, action, techniques, segment.actionIndex(), weapon, 0f, false,
                                EnchantmentResolution.empty(), null, false, false, null, 0, 1, ReleaseBatch.current(),
                                EnchantBonus.NONE, 0, null, chainInput, planContext)));
                if (conditionalChain) {
                    rememberOrdinarySuccess(ordinarySucceeded, action);
                }
                tailTechnique = action;
                segmentIndex += 1;
                previous = segment;
                continue;
            }
            if (ChainSteps.opensActionWindow(action)) {
                SkillChainPlan.ModifierPlan plan = SkillChainPlan.collectModifiers(skill, segments, techniques, segmentIndex + 1, planContext);
                if (plan.attackSegment >= 0) {
                    SkillChainPlan.ModifierPlan captured = plan;
                    ServerLevel castLevel = player.serverLevel();
                    int castEpoch = ChargeGate.epoch(player.getUUID());
                    final Skill castSkill = skill;
                    if (captured.dualRuleSegment < 0) {
                        Integer attackShare = SkillSegmentMath.segmentManaCost(techniques, segments.get(captured.attackSegment));
                        if (attackShare == null) {
                            stepFailed = true;
                            failedFromIndex = segmentIndex;
                            break;
                        }
                        Technique pricedAttack = techniques.get(segments.get(captured.attackSegment).actionIndex());
                        int memberCount = Math.max(0, captured.volleys)
                                * Math.max(0, SkillChainPlan.pricedCopies(pricedAttack, captured.copies));
                        UncommittedShare.Pool reservedShares = UncommittedShare.reserve(pressReceipt, attackShare, memberCount);
                        AttackBudgetWindow window = AttackBudgetWindow.open(player, castLevel, castEpoch, reservedShares,
                                castSkill, techniques, segments, captured, weaponBonus, castSource, planContext, pressReceipt);
                        ReleaseInput actionInput = SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex(), planContext);
                                                ChainScheduler.schedule(player.getServer(), startTick, SkillSegmentRunner.withTrainingCast(trainingCastId, () -> {
                            if (!window.ownerPresent() || !HeldSwordGate.allows(action, player.getMainHandItem())) {
                                window.finish();
                                return;
                            }
                            if (!SkillSegmentRunner.playAction(player, action, techniques, segment.actionIndex(), weapon, window, actionInput, planContext)) {
                                window.finish();
                            }
                        }));
                    } else {
                        ReleaseInput actionInput = SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex(), planContext);
                                                ChainScheduler.schedule(player.getServer(), startTick,
                                SkillSegmentRunner.withTrainingCast(trainingCastId,
                                SkillSegmentRunner.buildSegmentRunner(player, action, techniques, segment.actionIndex(), weapon, 0f, false,
                                        EnchantmentResolution.empty(), position -> {
                                            if (!player.isAlive() || player.level() != castLevel
                                                    || !ChargeGate.same(player.getUUID(), castEpoch)) {
                                                SkillChainPlan.refundDualQuote(player, techniques, segments, captured,
                                                        planContext, pressReceipt);
                                                return;
                                            }
                                            SkillChainPlan.firePlan(player, castSkill, techniques, segments, captured, weaponBonus,
                                                    player.getServer().getTickCount(), pressReceipt, castSource, planContext);
                                        },
                                        false, false, null, 0, 1, ReleaseBatch.current(), EnchantBonus.NONE, 0, null, actionInput, planContext)));
                    }
                    if (conditionalChain) {
                        rememberOrdinarySuccess(ordinarySucceeded, action);
                    }
                    tailTechnique = action;
                    segmentIndex = plan.resume;
                    previous = segment;
                    continue;
                }
            }
            if (SkillSegmentMath.isChainModifier(action)) {
                SkillChainPlan.ModifierPlan plan = SkillChainPlan.collectModifiers(skill, segments, techniques, segmentIndex, planContext);
                if (plan.attackSegment < 0) {
                    if (plan.dualRuleSegment >= 0) {
                        int firedUntil = SkillChainPlan.fireDualSequence(player, skill, techniques, segments, plan, weaponBonus, startTick, castSource, planContext, domainOpening, pressReceipt);
                        if (firedUntil == SkillChainPlan.DUAL_SEQUENCE_SETTLED) {
                            stepFailed = true;
                            failedFromIndex = plan.resume;
                            break;
                        }
                        if (firedUntil < 0) {
                            stepFailed = true;
                            failedFromIndex = segmentIndex;
                            break;
                        }
                        if (firedUntil > lastStartTick) {
                            lastStartTick = firedUntil;
                        }
                    } else if (!ContactCast.keptForContact(techniques, segments, segmentIndex)) {
                        SkillChainPlan.imprintEnchant(player, skill, techniques, plan.copies);
                        enchantImprinted = true;
                        enchantApplied.set(true);
                        if (roseArmed && pressReceipt != null) {
                            pressReceipt.retainShare(Math.max(0, cost));
                            com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.afterShareCommitted(pressReceipt);
                        }
                    }
                    segmentIndex = Math.max(plan.resume, segmentIndex + 1);
                    previous = segment;
                    continue;
                }
                    int firedUntil = SkillChainPlan.firePlan(player, skill, techniques, segments, plan, weaponBonus, startTick, pressReceipt, castSource, planContext);
                if (firedUntil == SkillChainPlan.DUAL_SEQUENCE_SETTLED) {
                    stepFailed = true;
                    failedFromIndex = plan.resume;
                    break;
                }
                if (firedUntil < 0) {
                    stepFailed = true;
                    failedFromIndex = segmentIndex;
                    break;
                }
                if (firedUntil > lastStartTick) {
                    lastStartTick = firedUntil;
                }
                Technique closing = SkillChainPlan.closingAttack(techniques, segments, plan, planContext);
                if (closing != null) {
                    tailTechnique = closing;
                    if (conditionalChain) {
                        rememberOrdinarySuccess(ordinarySucceeded, closing);
                    }
                }
                segmentIndex = plan.resume;
                previous = segments.get(plan.attackSegment);
                continue;
            }

            if (actionDef != null && actionDef.domain() != null && action.getBaseDamage() <= 0) {
                int domainCopies = SkillChainPlan.copiesBefore(segments, techniques, segmentIndex, planContext);
                EnchantmentSnapshot domainSnapshot = ContactCast.snapshot(skill, segment, player);
                ReleaseInput chainInput = SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex(), planContext);
                BoundReleasePlan boundPlan = domainOpening.planFor(segment.actionIndex());
                String boundClaim = domainOpening.claimFor(boundPlan);
                DomainWave.Held domainHeld = DomainWave.hold(player, skill, action, segment.enchantIndexes());
                boolean domainPlaced;
                DomainCastContext domainContext = SkillSegmentRunner.domainSpace(player, techniques,
                        segment.actionIndex(), domainOpening.releaseIdentity(), false, null, null);
                try {
                    domainPlaced = DomainWave.open(player, action, actionDef.domain(), domainCopies, domainSnapshot,
                            chainInput, boundPlan, boundClaim, domainHeld, domainContext, domainOpening::notePlaced);
                } finally {
                    DomainWave.release(domainHeld);
                }
                if (!domainPlaced) {
                    stepFailed = true;
                    failedFromIndex = segmentIndex;
                    break;
                }
                if (conditionalChain) {
                    rememberOrdinarySuccess(ordinarySucceeded, action);
                }
                tailTechnique = action;
                segmentIndex += 1;
                previous = segment;
                continue;
            }

            if (actionDef != null && actionDef.barrier() != null && action.getBaseDamage() <= 0) {
                int barrierCopies = SkillChainPlan.copiesBefore(segments, techniques, segmentIndex, planContext);
                EnchantmentSnapshot barrierSnapshot = ContactCast.snapshot(skill, segment, player);
                ReleaseInput chainInput = SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex(), planContext);
                if (!BarrierService.tryPlace(
                        player, actionDef.barrier(), barrierCopies, barrierSnapshot, chainInput)) {
                    stepFailed = true;
                    failedFromIndex = segmentIndex;
                    break;
                }
                if (conditionalChain) {
                    rememberOrdinarySuccess(ordinarySucceeded, action);
                }
                tailTechnique = action;
                segmentIndex += 1;
                previous = segment;
                continue;
            }

            if (actionDef != null && actionDef.guard() != null && action.getBaseDamage() <= 0) {
                long waveKey = ((long) openedTick << 8) + segmentIndex;
                ReleaseInput chainInput = SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex(), planContext);
                if (!GuardStates.schedule(player, actionDef.guard(), startTick, waveKey, chainInput)) {
                    stepFailed = true;
                    failedFromIndex = segmentIndex;
                    break;
                }
                if (conditionalChain) {
                    rememberOrdinarySuccess(ordinarySucceeded, action);
                }
                EnchantmentSnapshot guardSnapshot = ContactCast.snapshot(skill, segment, player);
                if (guardSnapshot != null) {
                    GuardStates.bindContact(player, guardSnapshot);
                }
                tailTechnique = action;
                segmentIndex += 1;
                previous = segment;
                continue;
            }

            if (actionDef != null && action.getBaseDamage() <= 0f && actionDef.conditionalEffect() != null) {
                Integer segmentShare = SkillSegmentMath.settledSegmentCost(techniques, segment);
                if (segmentShare == null) {
                    stepFailed = true;
                    failedFromIndex = segmentIndex;
                    break;
                }
                EnchantmentSnapshot conditionalSnapshot = ContactCast.snapshot(skill, segment, player);
                UUID operationId = conditionalCast == null
                        ? null
                        : ConditionalIntent.operationId(conditionalCast.tokenId(), segmentIndex, 0, null);
                UncommittedShare claim = UncommittedShare.open(pressReceipt, segmentShare);
                conditionalClaims.add(claim);
                ReleaseInput chainInput = SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex(), planContext);
                final int scaledCooldown = SkillSegmentMath.scaleCooldown(
                        SkillSegmentMath.configuredBaseCooldown(action), cooldownReduction);
                if (startTick <= openedTick) {
                    Vec3 frozenLanding = SkillChainPlan.spaceLanding(player, skill, techniques, segment.actionIndex());
                    ReleaseOutcome outcome = SkillSegmentRunner.commitConditional(player, actionDef, operationId,
                            conditionalSnapshot, chainInput, pressReceipt, frozenLanding);
                    if (!outcome.committed()) {
                        claim.cancel(player);
                        com.bslx.XueXiMod.shu.technique.effects.RoseThornDrawEffect.restoreLast(player);
                        Integer laterCost = SkillChainPlan.pressCommitCost(techniques, segments, segmentIndex + 1, planContext);
                        if (pressReceipt != null && laterCost == null) {
                            pressReceipt.refund(player);
                        } else if (laterCost != null && laterCost > 0 && pressReceipt != null) {
                            pressReceipt.refundShare(player, laterCost);
                        }
                        if (!outcome.reason().isEmpty()) {
                            tell(player, "§c" + outcome.reason());
                        }
                        conditionalFailed.set(true);
                        break;
                    }
                    claim.commitRetained();
                    conditionalCommitted.incrementAndGet();
                    succeededConditionalIds.add(action.getId());
                    succeededConditionalScaled.updateAndGet(alreadyScaled -> Math.max(alreadyScaled, scaledCooldown));
                } else {
                    pendingConditional.incrementAndGet();
                    if (conditionalCast != null) {
                        conditionalCast.hold();
                    }
                    ServerLevel conditionalLevel = player.serverLevel();
                    int conditionalEpoch = ChargeGate.epoch(player.getUUID());
                    ReleaseDefinition scheduledDefinition = actionDef;
                    Technique scheduledTechnique = action;
                    Vec3 frozenLanding = SkillChainPlan.spaceLanding(player, skill, techniques, segment.actionIndex());
                    AtomicBoolean entered = new AtomicBoolean();
                                        ChainScheduler.schedule(player.getServer(), startTick, SkillSegmentRunner.withTrainingCast(trainingCastId, () -> {
                        if (!entered.compareAndSet(false, true)) {
                            return;
                        }
                        boolean committedNow = false;
                        try {
                            if (conditionalAborted.get() || conditionalFailed.get() || !player.isAlive()
                                    || player.level() != conditionalLevel || !ChargeGate.same(player.getUUID(), conditionalEpoch)) {
                                if (!claim.kept()) {
                                    claim.cancel(player);
                                }
                                return;
                            }
                            ReleaseOutcome outcome = SkillSegmentRunner.commitConditional(
                                    player, scheduledDefinition, operationId, conditionalSnapshot, chainInput, pressReceipt,
                                    frozenLanding);
                            if (outcome.committed()) {
                                claim.commitRetained();
                                committedNow = true;
                                conditionalCommitted.incrementAndGet();
                                succeededConditionalIds.add(scheduledTechnique.getId());
                                succeededConditionalScaled.updateAndGet(alreadyScaled -> Math.max(alreadyScaled, scaledCooldown));
                            } else {
                                claim.cancel(player);
                                com.bslx.XueXiMod.shu.technique.effects.RoseThornDrawEffect.restoreLast(player);
                                conditionalFailed.set(true);
                                if (!outcome.reason().isEmpty()) {
                                    tell(player, "§c" + outcome.reason());
                                }
                            }
                        } catch (RuntimeException failure) {
                            if (!committedNow && !claim.kept()) {
                                claim.cancel(player);
                                com.bslx.XueXiMod.shu.technique.effects.RoseThornDrawEffect.restoreLast(player);
                                conditionalFailed.set(true);
                            }
                            DebugLog.log("条件释放失败：" + failure);
                        } finally {
                            try {
                                if (pendingConditional.decrementAndGet() == 0) {
                                    settleConditionalParent(player, weapon, slot, stepped, openedTick, frozenStepCooldown,
                                            capturedLastStart.get(), capturedTail.get(), cooldownReduction, replaySkill, techniques,
                                            frozenSignature, stepCount, conditionalCommitted, succeededConditionalScaled,
                                            ordinarySucceeded, succeededConditionalIds, enchantApplied, recordedUsage, parentSettled, true, frozenCommit);
                                }
                            } finally {
                                if (pendingConditional.get() <= 0) {
                                    releaseConditionalLock(conditionalLockKey, conditionalLockReleased);
                                }
                                if (conditionalCast != null) {
                                    conditionalCast.release();
                                }
                            }
                        }
                    }));
                }
                tailTechnique = action;
                segmentIndex += 1;
                previous = segment;
                continue;
            }

            if (actionDef != null && actionDef.fieldRadius() > 0f && action.getBaseDamage() <= 0) {
                int fieldCopies = SkillChainPlan.copiesBefore(segments, techniques, segmentIndex, planContext);
                int epoch = ChargeGate.epoch(player.getUUID());
                WaterMomentum.Hold hold = WaterMomentum.reserve(player, actionDef.momentumSpend());
                int fireTick = startTick + Math.max(0, actionDef.chargeTicks());
                EnchantmentSnapshot fieldSnapshot = ContactCast.snapshot(skill, segment, player);
                ReleaseInput chainInput = SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex(), planContext);
                                ChainScheduler.schedule(player.getServer(), fireTick, SkillSegmentRunner.withTrainingCast(trainingCastId, () -> {
                    if (!ChargeGate.same(player.getUUID(), epoch) || !player.isAlive()) {
                        WaterMomentum.release(hold);
                        return;
                    }
                    WaterMomentum.commit(player, hold);
                    int createdTick = player.getServer().getTickCount();
                    FieldSpawner.releaseFromChain(player, techniques, segment.actionIndex(), actionDef, fieldCopies, chainInput);
                    if (fieldSnapshot != null) {
                        FieldZones.bindBorn(player.getUUID(), fieldSnapshot, createdTick);
                    }
                    TechniqueEffect fieldEffect = TechniqueEffectRegistry.get(action.getId());
                    if (fieldEffect != null) {
                        fieldEffect.execute(player, action, weapon, new TechniqueCastContext(0f, player.getLookAngle(), player.position()));
                    }
                }));
                if (conditionalChain) {
                    rememberOrdinarySuccess(ordinarySucceeded, action);
                }
                segmentIndex += 1;
                previous = segment;
                continue;
            }

            EnchantmentResolution enchantments = SkillSegmentMath.resolveSegmentEnchantments(skill, segment);
            int magicDamage = SkillSegmentMath.segmentMagicDamage(skill, segment);
            final EnchantBonus bonus = DomainSpawnInheritance.finish(player, action, skill, segment.enchantIndexes(),
                    EnchantBonus.resolve(skill, segment.enchantIndexes(), action.getBaseDamage(), 1));

            final boolean carries = action.getBaseDamage() > 0 && (!segment.enchantIndexes().isEmpty()
                    || (bonus.resourceLoad != null && !bonus.resourceLoad.empty()));
            final float finalDamage = SkillSegmentMath.configuredSegmentDamage(action, segment, weaponBonus,
                    magicDamage, attributeDamageBonus, bonus);
            if (!segment.enchantIndexes().isEmpty() && bonus.cooldownMultiplier > 0f && bonus.cooldownMultiplier < 0.999f && gap > 0) {
                int adjusted = Math.max(1, Math.round(gap * bonus.cooldownMultiplier));
                startTick += adjusted - gap;
                lastStartTick = startTick;
            }
            DebugLog.log("链段 " + action.getId() + " 魔法伤害=" + magicDamage + " 间隔=" + gap);

            final int currentTick = startTick;

            ChainSegment nextSegment = (segmentIndex + 1 < segments.size()) ? segments.get(segmentIndex + 1) : null;
            boolean chainedToTrigger = nextSegment != null
                    && SkillSegmentMath.releaseKind(action.getId()) == ReleaseKind.ACTION
                    && SkillSegmentMath.releaseKind(techniques.get(nextSegment.actionIndex()).getId()) != ReleaseKind.RULE
                    && SkillSegmentMath.isTriggerRelease(techniques.get(nextSegment.actionIndex()).getId())
                    && !SkillSegmentMath.manipulatesSwordEntities(techniques.get(nextSegment.actionIndex()).getId())
                    && !SkillSegmentMath.isConditionalRelease(techniques.get(nextSegment.actionIndex()));

            if (chainedToTrigger) {
                Technique nextAction = techniques.get(nextSegment.actionIndex());
                EnchantmentResolution nextEnchantments = SkillSegmentMath.resolveSegmentEnchantments(skill, nextSegment);
                int nextMagicDamage = SkillSegmentMath.segmentMagicDamage(skill, nextSegment);
                final EnchantBonus nextBonus = DomainSpawnInheritance.finish(player, nextAction, skill, nextSegment.enchantIndexes(),
                        EnchantBonus.resolve(skill, nextSegment.enchantIndexes(), nextAction.getBaseDamage(), 1));
                boolean nextCarries = nextAction.getBaseDamage() > 0 && (!nextSegment.enchantIndexes().isEmpty()
                        || (nextBonus.resourceLoad != null && !nextBonus.resourceLoad.empty()));
                float nextDamage = SkillSegmentMath.configuredSegmentDamage(nextAction, nextSegment, weaponBonus,
                        nextMagicDamage, attributeDamageBonus, nextBonus);
                DebugLog.log("链段 " + nextAction.getId() + " 由冲刺命中触发");
                ReleaseInput actionInput = SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex(), planContext);
                ReleaseInput nextInput = SkillChainPlan.frozenChainInput(skill, techniques, nextSegment.actionIndex(), planContext);
                Runnable runNext = () -> {
                    if (!HeldSwordGate.allows(nextAction, player.getMainHandItem())) {
                        return;
                    }
                    Integer nextCost = SkillSegmentMath.segmentManaCost(techniques, nextSegment);
                    if (nextCost == null || !MagicPool.trySpend(player, nextCost)) {
                        return;
                    }
                    if (nextCost > 0) {
                        MagicPool.showBalance(player);
                    }
                    SkillSegmentRunner.buildSegmentRunner(player, nextAction, techniques, nextSegment.actionIndex(), weapon, nextDamage, nextCarries, nextEnchantments, null,
                            SkillChainPlan.lockThisCast(techniques, nextSegment.actionIndex(), planContext), SkillChainPlan.dropThisCast(techniques, segments, nextSegment.actionIndex(), planContext),
                            null, 0, 1, ReleaseBatch.current(), nextBonus, 0, castSource, nextInput, planContext).run();
                };
                                ChainScheduler.schedule(player.getServer(), currentTick,
                        SkillSegmentRunner.withTrainingCast(trainingCastId,
                        SkillSegmentRunner.buildSegmentRunner(player, action, techniques, segment.actionIndex(), weapon, finalDamage, carries, enchantments, position -> runNext.run(),
                                SkillChainPlan.lockThisCast(techniques, segment.actionIndex(), planContext), SkillChainPlan.dropThisCast(techniques, segments, segment.actionIndex(), planContext),
                                null, 0, 1, ReleaseBatch.current(), bonus, 0, null, actionInput, planContext)));
                tailTechnique = action;
                segmentIndex += 2;
            } else {
                Integer segmentShare = SkillSegmentMath.segmentManaCost(techniques, segment);
                if (segmentShare == null) {
                    stepFailed = true;
                    failedFromIndex = segmentIndex;
                    break;
                }
                ReleaseDefinition segmentDefinition = ReleaseRegistry.get(action.getId());
                ReleaseInput chainInput = SkillChainPlan.frozenChainInput(skill, techniques, segment.actionIndex(), planContext);
                if (segmentDefinition != null && segmentDefinition.submitsHostGroup()) {
                    ServerLevel castLevel = player.serverLevel();
                    int castEpoch = ChargeGate.epoch(player.getUUID());
                    HostCast hostCast = HostCast.open(player.getUUID(), castSource);
                    hostCast.hold();
                    UUID hostGroup = hostCast.hostId(0, 0);
                    UncommittedShare claim = UncommittedShare.open(pressReceipt, segmentShare);
                    AtomicBoolean once = new AtomicBoolean(false);
                    AtomicBoolean released = new AtomicBoolean(false);
                    Runnable releaseCast = () -> {
                        if (released.compareAndSet(false, true)) {
                            hostCast.release();
                        }
                    };
                    try {
                                                ChainScheduler.schedule(player.getServer(), currentTick, SkillSegmentRunner.withTrainingCast(trainingCastId, () -> {
                            if (!once.compareAndSet(false, true)) {
                                return;
                            }
                            try {
                                int nowTick = player.getServer() == null ? currentTick : player.getServer().getTickCount();
                                if (!player.isAlive() || player.level() != castLevel || !ChargeGate.same(player.getUUID(), castEpoch)
                                        || !HeldSwordGate.allows(action, player.getMainHandItem())) {
                                    HostGroupCommit.cancel(hostCast, hostGroup, nowTick, "施法已经中断");
                                    claim.cancel(player);
                                    return;
                                }
                                ReleaseOutcome outcome = SkillSegmentRunner.commitHostGroup(player, action, techniques, segment.actionIndex(), weapon,
                                            finalDamage, carries, enchantments,
                                            SkillChainPlan.lockThisCast(techniques, segment.actionIndex(), planContext),
                                            SkillChainPlan.dropThisCast(techniques, segments, segment.actionIndex(), planContext),
                                            null, 1, ReleaseBatch.current(), bonus, 0, null, null, null, null, hostCast, hostGroup, null,
                                            chainInput, planContext);
                                if (outcome.committed()) {
                                    if (conditionalChain) {
                                        claim.commitRetained();
                                        rememberOrdinarySuccess(ordinarySucceeded, action);
                                    } else {
                                        claim.commit();
                                    }
                                } else {
                                    claim.cancel(player);
                                }
                            } finally {
                                releaseCast.run();
                            }
                        }));
                    } catch (RuntimeException failure) {
                        releaseCast.run();
                        throw failure;
                    }
                } else {
                    Runnable keptHook = conditionalChain
                            ? () -> rememberOrdinarySuccess(ordinarySucceeded, action)
                            : null;
                    UUID vineActionId = skill.insertsSwordBranch(action)
                            ? new UUID(player.getUUID().getMostSignificantBits() ^ (long) currentTick,
                            player.getUUID().getLeastSignificantBits() ^ (long) segmentIndex)
                            : null;
                    boolean vineSpectrum = VineMarkActions.swordSpectrum();
                    if (vineActionId != null) {
                        VineMarkRuntime.rememberAction(vineActionId, player, vineSpectrum);
                    }
                                        ChainScheduler.schedule(player.getServer(), currentTick, SkillSegmentRunner.withTrainingCast(trainingCastId, () -> {
                        VineMarkActions.Action previousAction = VineMarkActions.current();
                        if (vineActionId != null) {
                            VineMarkActions.open(new VineMarkActions.Action(
                                    player.getUUID(), vineActionId, VineMarkActions.Source.SWORD, vineSpectrum));
                        }
                        try {
                            refundIfBlocked(player, action, pressReceipt, segmentShare,
                                    SkillSegmentRunner.buildSegmentRunner(player, action, techniques, segment.actionIndex(), weapon, finalDamage, carries, enchantments, null,
                                            SkillChainPlan.lockThisCast(techniques, segment.actionIndex(), planContext), SkillChainPlan.dropThisCast(techniques, segments, segment.actionIndex(), planContext),
                                            null, 0, 1, ReleaseBatch.current(), bonus, 0, castSource, chainInput, planContext), keptHook).run();
                        } finally {
                            VineMarkActions.open(previousAction);
                        }
                    }));
                }
                tailTechnique = action;
                segmentIndex += 1;
            }

            previous = segment;
        }


        if (stepFailed && !conditionalChain) {
            if (pressReceipt != null) {
                pressReceipt.refund(player);
            }
            if (roseArmed) {
                com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum.clearPending(player);
            }
            return CastTiming.insufficient();
        }
        if (stepFailed) {
            conditionalAborted.set(true);
            cancelUnkept(conditionalClaims, player);
            if (pressReceipt != null && failedFromIndex >= 0) {
                Integer tailCost = SkillChainPlan.pressCommitCost(techniques, segments, failedFromIndex, planContext);
                if (tailCost == null) {
                    pressReceipt.refund(player);
                } else if (tailCost > 0) {
                    pressReceipt.refundShare(player, tailCost);
                }
            }
        }

        capturedLastStart.set(lastStartTick);
        capturedTail.set(tailTechnique);
        if (conditionalChain) {
            if (pendingConditional.get() > 0) {
                handedOff.set(true);
                progressHanded = true;
                return CastTiming.deferred(openedTick, List.of());
            }
            int settledReplay = settleConditionalParent(player, weapon, slot, stepped, openedTick, frozenStepCooldown,
                    lastStartTick, tailTechnique, cooldownReduction, replaySkill, techniques, frozenSignature, stepCount,
                    conditionalCommitted, succeededConditionalScaled, ordinarySucceeded, succeededConditionalIds,
                    enchantApplied, recordedUsage, parentSettled, false, frozenCommit);
            if (settledReplay < 0) {
                return CastTiming.insufficient();
            }
            return CastTiming.accepted(openedTick, lastStartTick, settledReplay, List.of());
        }

        int replayTick = conditionalReplayTick(stepped, openedTick, stepCooldown, lastStartTick, tailTechnique, cooldownReduction);
        if (stepped) {
            frozenCommit.allowCursor();
            frozenCommit.commitSuccess(player, weapon);
        }
        return CastTiming.accepted(openedTick, lastStartTick, replayTick, techniques);
        }
        } catch (RuntimeException failure) {
            conditionalAborted.set(true);
            cancelUnkept(conditionalClaims, player);
            if (roseArmed && !enchantApplied.get()) {
                com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum.clearPending(player);
            }
            capturedLastStart.set(lastStartTick);
            capturedTail.set(tailTechnique);
            if (pendingConditional.get() > 0) {
                handedOff.set(true);
                progressHanded = true;
            } else {
                settleConditionalParent(player, weapon, slot, stepped, openedTick, frozenStepCooldown,
                        lastStartTick, tailTechnique, cooldownReduction, replaySkill, techniques, frozenSignature, stepCount,
                        conditionalCommitted, succeededConditionalScaled, ordinarySucceeded, succeededConditionalIds,
                        enchantApplied, recordedUsage, parentSettled, true, frozenCommit);
            }
            throw failure;
        } finally {
            ReleaseBatch.unbind();
            if (conditionalCast != null) {
                conditionalCast.release();
            }
            if (!handedOff.get()) {
                releaseConditionalLock(conditionalLockKey, conditionalLockReleased);
            }
        }
        } finally {
            if (openedHere) {
                DaojueCastPose.close(daojueMark);
            }
            if (trackedOpening != null) {
                trackedOpening.finishSynchronously();
            }
            if (!progressHanded && stepCommit != null && stepCommit.open()) {
                stepCommit.cancel();
            }
        }
    }

    private static HostCast openConditionalCast(ServerPlayer player, List<Technique> techniques,
                                                List<ChainSegment> segments, CastSource castSource) {
        for (ChainSegment listedSegment : segments) {
            Technique listedTechnique = techniques.get(listedSegment.actionIndex());
            ReleaseDefinition listedDefinition = ReleaseRegistry.get(listedTechnique.getId());
            if (listedTechnique.getBaseDamage() <= 0f && listedDefinition != null
                    && listedDefinition.conditionalEffect() != null) {
                HostCast opened = HostCast.open(player.getUUID(), castSource);
                opened.hold();
                return opened;
            }
        }
        return null;
    }

    private static int conditionalReplayTick(boolean stepped, int openedTick, int stepCooldown, int lastStartTick,
                                             Technique tailTechnique, double cooldownReduction) {
        if (stepped) {
            return openedTick + Math.max(stepCooldown, 1);
        }
        return lastStartTick + Math.max(tailCooldownOf(tailTechnique, cooldownReduction), 1);
    }

    private static int tailCooldownOf(Technique tailTechnique, double cooldownReduction) {
        if (tailTechnique == null) {
            return 0;
        }
        ReleaseDefinition tailDefinition = ReleaseRegistry.get(tailTechnique.getId());
        boolean conditionalTail = tailTechnique.getBaseDamage() <= 0f
                && tailDefinition != null && tailDefinition.conditionalEffect() != null;
        if (tailTechnique.getBaseDamage() > 0f || conditionalTail) {
            return SkillSegmentMath.scaleCooldown(
                    SkillSegmentMath.configuredBaseCooldown(tailTechnique), cooldownReduction);
        }
        return 0;
    }

    private static Runnable refundIfBlocked(ServerPlayer player, Technique action, ManaPaymentReceipt receipt, int share,
                                            Runnable body, Runnable keptHook) {
        ServerLevel castLevel = player.serverLevel();
        int castEpoch = ChargeGate.epoch(player.getUUID());
        UncommittedShare claim = UncommittedShare.open(receipt, share);
        AtomicBoolean once = new AtomicBoolean(false);
        return () -> {
            if (!once.compareAndSet(false, true)) {
                return;
            }
            if (!player.isAlive() || player.level() != castLevel || !ChargeGate.same(player.getUUID(), castEpoch)
                    || !HeldSwordGate.allows(action, player.getMainHandItem())) {
                claim.cancel(player);
                return;
            }
            body.run();
            if (keptHook == null) {
                claim.commit();
                return;
            }
            claim.commitRetained();
            keptHook.run();
        };
    }

    static void recordTechniqueUse(ServerPlayer player, Technique technique, Set<String> recorded) {
        if (player == null || technique == null || recorded == null || technique.getId() == null) {
            return;
        }
        if (!recorded.add(technique.getId())) {
            return;
        }
        PlayerShuData data = PlayerShuData.get(player);
        data.incrementUsage(technique.getId());
        boolean leveledUp = data.addUsageAndTryLevelUp(technique.getType(), player);
        PlayerShuData.save(player, data);
        if (leveledUp) {
            ModNetwork.sendToPlayer(player, new ShuSyncPacket(data));
        }
    }

    private static void rememberOrdinarySuccess(List<Technique> succeeded, Technique technique) {
        if (technique == null || technique.getId() == null) {
            return;
        }
        for (Technique existing : succeeded) {
            if (technique.getId().equals(existing.getId())) {
                return;
            }
        }
        succeeded.add(technique);
    }

    private static void cancelUnkept(List<UncommittedShare> claims, ServerPlayer player) {
        for (UncommittedShare claim : claims) {
            if (!claim.kept()) {
                claim.cancel(player);
            }
        }
    }

    private static void releaseConditionalLock(String carrierKey, AtomicBoolean released) {
        if (carrierKey == null || released == null) {
            return;
        }
        if (released.compareAndSet(false, true)) {
            CastCooldown.release(carrierKey);
        }
    }

    private static boolean isZeroDamageConditional(Technique technique) {
        if (technique == null || technique.getBaseDamage() > 0f) {
            return false;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        return definition != null && definition.conditionalEffect() != null;
    }

    private static boolean chainHasConditional(List<Technique> techniques, List<ChainSegment> segments) {
        for (ChainSegment listedSegment : segments) {
            if (isZeroDamageConditional(techniques.get(listedSegment.actionIndex()))) {
                return true;
            }
        }
        return false;
    }

    private static int settleConditionalParent(ServerPlayer player, ItemStack weapon, int slot, boolean stepped,
                                               int openedTick, int frozenStepCooldown, int lastStartTick,
                                               Technique tailTechnique, double cooldownReduction, Skill replaySkill,
                                               List<Technique> techniques, String stepSignature, int stepCount,
                                               AtomicInteger conditionalCommitted, AtomicInteger succeededConditionalScaled,
                                               List<Technique> ordinarySucceeded, Set<String> succeededConditionalIds,
                                               AtomicBoolean enchantApplied, Set<String> recordedUsage,
                                               AtomicBoolean parentSettled, boolean markCooldown,
                                               CastStepCommit stepCommit) {
        if (!parentSettled.compareAndSet(false, true)) {
            return -1;
        }
        boolean conditionalSuccess = conditionalCommitted.get() > 0;
        boolean ordinarySuccess = !ordinarySucceeded.isEmpty();
        if (!conditionalSuccess && !ordinarySuccess) {
            return -1;
        }
        for (Technique technique : ordinarySucceeded) {
            recordTechniqueUse(player, technique, recordedUsage);
        }
        if (enchantApplied.get()) {
            for (Technique technique : techniques) {
                if (technique.isEnchantment()) {
                    recordTechniqueUse(player, technique, recordedUsage);
                }
            }
        }
        if (conditionalSuccess) {
            for (Technique technique : techniques) {
                if (isZeroDamageConditional(technique) && succeededConditionalIds.contains(technique.getId())) {
                    recordTechniqueUse(player, technique, recordedUsage);
                }
            }
        }
        int replayTick = conditionalParentReplay(stepped, openedTick, frozenStepCooldown, lastStartTick, tailTechnique,
                cooldownReduction, replaySkill, techniques, conditionalCommitted.get(), succeededConditionalScaled.get());
        if (markCooldown) {
            CastCooldown.mark(player, weapon, slot, replayTick);
        }
        if (stepped) {
            if (stepCommit != null) {
                stepCommit.allowCursor();
                stepCommit.commitSuccess(player, weapon);
            }
        }
        return replayTick;
    }

    private static int conditionalParentReplay(boolean stepped, int openedTick, int frozenStepCooldown, int lastStartTick,
                                               Technique tailTechnique, double cooldownReduction, Skill replaySkill,
                                               List<Technique> techniques, int conditionalCommittedCount,
                                               int succeededConditionalScaled) {
        if (stepped) {
            int cooldown = frozenStepCooldown;
            if (conditionalCommittedCount <= 0) {
                cooldown = steppedReplayCooldown(replaySkill, techniques, cooldownReduction);
            }
            return openedTick + Math.max(cooldown, 1);
        }
        int tailPart = tailCooldownOf(tailTechnique, cooldownReduction);
        if (conditionalCommittedCount <= 0 && isZeroDamageConditional(tailTechnique)) {
            tailPart = 0;
        }
        int conditionalPart = conditionalCommittedCount > 0 ? succeededConditionalScaled : 0;
        int piece = Math.max(tailPart, conditionalPart);
        return lastStartTick + Math.max(piece, 1);
    }

    private static int steppedReplayCooldown(Skill replaySkill, List<Technique> techniques, double cooldownReduction) {
        List<Integer> keptIndexes = new ArrayList<>();
        for (int techniqueIndex = 0; techniqueIndex < techniques.size(); techniqueIndex++) {
            if (!isZeroDamageConditional(techniques.get(techniqueIndex))) {
                keptIndexes.add(techniqueIndex);
            }
        }
        if (keptIndexes.isEmpty()) {
            return 0;
        }
        return ChainSteps.cooldown(replaySkill, keptIndexes, cooldownReduction);
    }

    private CastTiming imprintEnchantChain(ServerPlayer player, Skill skill, List<Technique> techniques, double cooldownReduction) {
        Integer enchantCost = 0;
        int cooldownSum = 0;
        for (Technique technique : techniques) {
            enchantCost = SkillSegmentMath.exactAdd(enchantCost, SkillSegmentMath.quotedMana(technique));
            if (enchantCost == null) {
                player.displayClientMessage(Component.translatable("gui.xueximod.batch.quote_overflow"), true);
                return CastTiming.rejected();
            }
            cooldownSum += SkillSegmentMath.scaleCooldown(
                    SkillSegmentMath.configuredBaseCooldown(technique), cooldownReduction);
        }
        if (!MagicPool.trySpend(player, enchantCost)) {
            return CastTiming.insufficient();
        }
        if (enchantCost > 0) {
            MagicPool.showBalance(player);
        }
        SkillChainPlan.imprintEnchant(player, skill, techniques, 1);
        if (techniques.stream().anyMatch(technique -> technique != null && "vine_mark".equals(technique.getId()))) {
            com.bslx.XueXiMod.player.ManaPaymentReceipt roseReceipt =
                    com.bslx.XueXiMod.player.MagicPool.lastReceipt(player.getUUID());
            com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum.armPending(player,
                    roseReceipt == null ? null : roseReceipt.receiptId());
            com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.afterShareCommitted(MagicPool.lastReceipt(player.getUUID()));
        }
        int nowTick = player.getServer().getTickCount();
        return CastTiming.accepted(nowTick, nowTick, nowTick + Math.max(cooldownSum, 1), techniques);
    }

    private static boolean legalEnchantChain(List<Technique> techniques) {
        if (techniques.isEmpty()) {
            return false;
        }
        for (Technique technique : techniques) {
            if (!technique.isEnchantment()) {
                return false;
            }
            ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
            if (definition != null && definition.fieldRadius() > 0f) {
                return false;
            }
        }
        return true;
    }

    public static void register(SimpleChannel channel, int messageId) {
        BindingLayout.installCompiler(BindingStructureCompiler.compiler());
        BoundReleases.install(AutomaticRound.executor());
        channel.registerMessage(messageId,
                SkillUsePacket.class,
                SkillUsePacket::encode,
                SkillUsePacket::decode,
                SkillUsePacket::handle);
    }
}
