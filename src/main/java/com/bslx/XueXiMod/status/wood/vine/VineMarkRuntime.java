package com.bslx.XueXiMod.status.wood.vine;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.network.VineMarkLitterPacket;
import com.bslx.XueXiMod.network.VineMarkVisualPacket;
import com.bslx.XueXiMod.registry.ModMobEffects;
import com.bslx.XueXiMod.status.WetnessReactionService;
import com.bslx.XueXiMod.shu.technique.release.firecast.DamagePermission;
import com.bslx.XueXiMod.shu.technique.release.relations.HarmPolicy;
import com.bslx.XueXiMod.status.wood.resource.CreateResult;
import com.bslx.XueXiMod.status.wood.resource.FlowerKind;
import com.bslx.XueXiMod.status.wood.resource.FragmentHandle;
import com.bslx.XueXiMod.status.wood.resource.FragmentTake;
import com.bslx.XueXiMod.status.wood.resource.GroundConsumeReceipt;
import com.bslx.XueXiMod.status.wood.resource.GroundFragmentView;
import com.bslx.XueXiMod.status.wood.resource.GroundLotSpec;
import com.bslx.XueXiMod.status.wood.resource.GroundQueryResult;
import com.bslx.XueXiMod.status.wood.resource.ProductionTicket;
import com.bslx.XueXiMod.status.wood.resource.ResourceOrigin;
import com.bslx.XueXiMod.status.wood.resource.WoodLimits;
import com.bslx.XueXiMod.status.wood.resource.WoodResourceService;
import com.bslx.XueXiMod.player.ManaPaymentReceipt;
import com.bslx.XueXiMod.network.RoseThornDrawVisualPacket;
import com.bslx.XueXiMod.shu.technique.effects.RoseSeedBalance;
import com.bslx.XueXiMod.shu.technique.effects.RoseThornBalance;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** 缠枝花谱、枝印、束缚、刺伤、流血和落英的服务端状态。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class VineMarkRuntime {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<MarkKey, BranchMark> MARKS = new HashMap<>();
    private static final Map<UUID, Long> RESIDUALS = new HashMap<>();
    private static final Map<UUID, MovementTrack> MOVEMENT = new HashMap<>();
    private static final Map<UUID, BleedRecord> BLEEDS = new HashMap<>();
    private static final Map<UUID, BindRecord> BINDS = new HashMap<>();
    private static final Map<ChainKey, DrawChain> DRAWS = new HashMap<>();
    private static final Map<UUID, Long> CONTROL_IMMUNE = new HashMap<>();
    private static final Map<UUID, Long> OPENING_LOCKS = new HashMap<>();
    private static DrawCommit pendingDraw;
    private static final Map<ActionKey, Boolean> CONSUMED_ACTIONS = new HashMap<>();
    private static final Map<ActionKey, Boolean> ACTION_SPECTRUM = new HashMap<>();
    private static final Map<UUID, Vec3> MOVE_STARTS = new HashMap<>();
    private static final Map<UUID, Integer> WHIP_CLAIMS = new HashMap<>();
    private static final Map<VisualKey, VisualState> VISUALS = new HashMap<>();
    private static final Map<UUID, PublishedLitter> PUBLISHED_LITTER = new HashMap<>();

    private VineMarkRuntime() {
    }

    /** 花谱仍在有效期内。新插枝和曳棘都读这一门。 */
    public static boolean spectrumAllowsInsertion(ServerPlayer player) {
        return readyCaster(player) && VineMarkSpectrum.active(player);
    }

    /** 目标身上仍有这位施术者未过期的枝印。 */
    public static boolean hasOwnBranch(ServerPlayer caster, LivingEntity target) {
        if (!readyCaster(caster) || target == null) {
            return false;
        }
        return currentMark(new MarkKey(caster.getUUID(), target.getUUID()), target.level().getGameTime()) != null;
    }

    /** 催花后的残枝保护仍在。 */
    public static boolean residualProtected(LivingEntity target) {
        if (target == null || target.level() == null) {
            return false;
        }
        return residualActive(target.getUUID(), target.level().getGameTime());
    }

    /** 曳棘束缚实际解绑后的蔷薇控制免疫。催花残枝保护不算这一门。 */
    public static boolean controlImmune(LivingEntity target) {
        if (target == null || target.level() == null) {
            return false;
        }
        Long until = CONTROL_IMMUNE.get(target.getUUID());
        return until != null && target.level().getGameTime() < until;
    }

    /** 目标身上仍有这位施术者尚未到期的曳棘束缚。 */
    public static boolean ownDrawBind(ServerPlayer caster, LivingEntity target) {
        if (!readyCaster(caster) || target == null) {
            return false;
        }
        BindRecord bind = BINDS.get(target.getUUID());
        return bind != null && bind.alive(target.level().getGameTime())
                && caster.getUUID().equals(bind.casterId);
    }

    /**
     * 棘鞭的单次插枝入口。含苞只收鞭，不催花。
     * 公共命中接线只调用这一方法，不另计插枝次数。
     */
    public static boolean offerWhip(ServerPlayer caster, LivingEntity target) {
        return offerWhip(caster, target, null);
    }

    /** 选目标前复用的完整插枝准入。控制免疫和残枝保护在这里就排除。 */
    public static boolean whipAdmits(ServerPlayer caster, LivingEntity target) {
        if (!spectrumAllowsInsertion(caster) || target == null || !target.isAlive() || controlImmune(target)) {
            return false;
        }
        if (!DamagePermission.allows(caster, target) || HarmPolicy.denies(caster, target) || immune(target)) {
            return false;
        }
        long now = target.level().getGameTime();
        prune(now);
        return !residualActive(target.getUUID(), now);
    }

    /**
     * 棘鞭插枝。{@code sharedClaim} 为真时，同一次发布的复制份共用一次插枝。
     * 复制份传入同一次发布的身份；单独调用传空，每次各自插枝。
     * 含苞收鞭也返回真，但不催花、不新增枝。同一发布的后续份返回假。
     */
    public static boolean offerWhip(ServerPlayer caster, LivingEntity target, UUID sharedClaim) {
        return settleWhip(caster, target, sharedClaim).accepted();
    }

    /**
     * 只给棘鞭读取的一次结算。拒绝、合法无新增和实际新增 1、2、3 枝分开。
     * 不要再调用 {@link #offerWhip(ServerPlayer, LivingEntity, UUID)} 重复结算。
     */
    public static WhipResult settleWhip(ServerPlayer caster, LivingEntity target, UUID sharedClaim) {
        if (!spectrumAllowsInsertion(caster) || target == null || !target.isAlive()) {
            return WhipResult.REJECTED;
        }
        if (!whipAdmits(caster, target)) {
            return WhipResult.REJECTED;
        }
        if (!DamagePermission.allows(caster, target) || HarmPolicy.denies(caster, target) || immune(target)) {
            return WhipResult.REJECTED;
        }
        long now = target.level().getGameTime();
        prune(now);
        if (residualActive(target.getUUID(), now) || controlImmune(target)) {
            return WhipResult.REJECTED;
        }
        if (sharedClaim != null && WHIP_CLAIMS.containsKey(sharedClaim)) {
            return WhipResult.REJECTED;
        }
        MarkKey markKey = new MarkKey(caster.getUUID(), target.getUUID());
        BranchMark mark = currentMark(markKey, now);
        if (mark != null && mark.stage == Stage.BUD) {
            rememberWhipClaim(sharedClaim);
            return WhipResult.RETRACTED;
        }
        if (mark == null) {
            install(markKey, Stage.ONE, 1, now + VineMarkBalance.branchLifetimeTicks());
            extendFreshMark(currentMark(markKey, now), target);
            tryBind(target, VineMarkBalance.controlTicks());
            ensureMovement(caster, target, now);
            rememberWhipClaim(sharedClaim);
            publishVisual(target);
            return WhipResult.ADDED_ONE;
        }
        if (mark.stage == Stage.ONE) {
            mark.stage = Stage.TWO;
            mark.branches = 2;
            mark.expireGameTime = now + VineMarkBalance.branchLifetimeTicks();
            extendFreshMark(mark, target);
            rememberWhipClaim(sharedClaim);
            publishVisual(target);
            return WhipResult.ADDED_TWO;
        }
        mark.stage = Stage.BUD;
        mark.branches = 3;
        mark.expireGameTime = now + VineMarkBalance.budLifetimeTicks();
        extendFreshMark(mark, target);
        tryBind(target, VineMarkBalance.budControlTicks());
        rememberWhipClaim(sharedClaim);
        publishVisual(target);
        return WhipResult.ADDED_THREE;
    }

    /** 三级潮湿给这次新写的枝印或含苞加 40 tick。同一标记只加一次。 */
    private static void extendFreshMark(BranchMark mark, LivingEntity target) {
        if (mark == null || !WetnessReactionService.acceptsReaction(target)) {
            return;
        }
        mark.expireGameTime += WetnessReactionService.WOOD_BONUS_TICKS;
        WetnessReactionService.noteWood(target);
    }

    private static void rememberWhipClaim(UUID sharedClaim) {
        if (sharedClaim != null) {
            WHIP_CLAIMS.put(sharedClaim, 1);
        }
    }

    /** 一次棘鞭结算。接受不等于新增了枝。 */
    public enum WhipResult {
        REJECTED(false, 0),
        RETRACTED(true, 0),
        ADDED_ONE(true, 1),
        ADDED_TWO(true, 2),
        ADDED_THREE(true, 3);

        private final boolean accepted;
        private final int addedBranch;

        WhipResult(boolean accepted, int addedBranch) {
            this.accepted = accepted;
            this.addedBranch = addedBranch;
        }

        /** 旧布尔入口的接受结果。含苞收鞭为真，拒绝和同次复制为假。 */
        public boolean accepted() {
            return this.accepted;
        }

        /** 本次权威写入后的实际枝数。未新增为 0。 */
        public int addedBranch() {
            return this.addedBranch;
        }
    }

    /** 曳棘已经完成的实际位移。传送和零位移不要调用。 */
    public static void recordExternalMove(LivingEntity target, Vec3 from, Vec3 destination) {
        acceptMove(target, from, destination, false);
    }

    public static void grantCommittedSpectrum(ServerPlayer player) {
        VineMarkSpectrum.refresh(player);
    }

    public static void afterShareCommitted(ManaPaymentReceipt receipt) {
        if (receipt == null || !receipt.roseCommitOnce()) {
            return;
        }
        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(receipt.ownerId());
        if (!readyCaster(player) || !VineMarkSpectrum.matches(player, receipt)) {
            return;
        }
        VineMarkSpectrum.clearPending(player);
        VineMarkSpectrum.refresh(player);
    }

    /** 旧木附魔的附加伤害、元素反应和缓慢不再生效。其他附魔仍走原路径。 */
    public static void suppressLegacyControl(ServerPlayer caster, LivingEntity target) {
    }

    public static void suppressLegacyControl(UUID casterId, LivingEntity target) {
    }

    /** 旧潜行重施入口已取消。保留方法只避免旧调用再发落英飞枝。 */
    public static boolean tryMobilize(ServerPlayer player) {
        return false;
    }

    public static void rememberAction(UUID actionId, ServerPlayer caster, boolean spectrumEligible) {
        if (actionId == null || caster == null) {
            return;
        }
        ACTION_SPECTRUM.put(new ActionKey(caster.getUUID(), actionId, new UUID(0L, 0L)), spectrumEligible);
    }

    public static void stampSword(com.bslx.XueXiMod.shu.technique.sword.SwordEntity sword,
                                  UUID actionId, boolean spectrumEligible) {
        if (sword == null) {
            return;
        }
        sword.vineActionId = actionId;
        sword.vineSpectrumEligible = spectrumEligible;
    }

    public static void stampTally(com.bslx.XueXiMod.shu.technique.release.ReleaseBatch.Tally tally,
                                  UUID actionId, boolean spectrumEligible) {
        if (tally == null) {
            return;
        }
        tally.vineActionId = actionId;
        tally.vineSpectrumEligible = spectrumEligible;
    }

    public static void offerQualifiedHit(ServerPlayer caster, LivingEntity target, UUID actionId,
                                         boolean canceled, boolean positiveDamage) {
        offerQualifiedHit(caster, target, actionId, canceled, positiveDamage, null);
    }

    public static void offerQualifiedHit(ServerPlayer caster, LivingEntity target, UUID actionId,
                                         boolean canceled, boolean positiveDamage, Boolean frozenSpectrum) {
        if (!readyCaster(caster) || target == null || actionId == null || canceled || !positiveDamage) {
            return;
        }
        if (!DamagePermission.allows(caster, target) || HarmPolicy.denies(caster, target)) {
            return;
        }
        long now = target.level().getGameTime();
        prune(now);
        ActionKey actionKey = new ActionKey(caster.getUUID(), actionId, target.getUUID());
        if (CONSUMED_ACTIONS.containsKey(actionKey)) {
            return;
        }
        CONSUMED_ACTIONS.put(actionKey, Boolean.TRUE);
        boolean eligible = resolveEligibility(caster, actionId, frozenSpectrum);
        MarkKey markKey = new MarkKey(caster.getUUID(), target.getUUID());
        BranchMark mark = currentMark(markKey, now);
        if (mark != null && mark.stage == Stage.BUD) {
            bloom(caster, target, mark, now);
            return;
        }
        if (com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.active(caster)
                && com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.holdsBoundSword(caster)) {
            return;
        }
        if (com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.claimsGeneralHit(caster, target)
                || com.bslx.XueXiMod.status.wood.peach.PeachBranchRuntime.blocksReplant(caster, target)) {
            return;
        }
        if (!eligible || !VineMarkSpectrum.active(caster) || residualActive(target.getUUID(), now)) {
            return;
        }
        if (controlImmune(target) || immune(target)) {
            return;
        }
        if (mark == null) {
            install(markKey, Stage.ONE, 1, now + VineMarkBalance.branchLifetimeTicks());
            extendFreshMark(currentMark(markKey, now), target);
            tryBind(target, VineMarkBalance.controlTicks());
            ensureMovement(caster, target, now);
            publishVisual(target);
            return;
        }
        if (mark.stage == Stage.ONE) {
            mark.stage = Stage.TWO;
            mark.branches = 2;
            mark.expireGameTime = now + VineMarkBalance.branchLifetimeTicks();
            extendFreshMark(mark, target);
            publishVisual(target);
            return;
        }
        mark.stage = Stage.BUD;
        mark.branches = 3;
        mark.expireGameTime = now + VineMarkBalance.budLifetimeTicks();
        extendFreshMark(mark, target);
        tryBind(target, VineMarkBalance.budControlTicks());
        publishVisual(target);
    }

    public static void upgradeFromProjectile(ServerPlayer owner, LivingEntity target) {
        if (!readyCaster(owner) || target == null || !target.isAlive()) {
            return;
        }
        BleedRecord bleed = BLEEDS.get(target.getUUID());
        long now = target.level().getGameTime();
        if (bleed == null || bleed.level < 1 || bleed.settledJumps >= bleed.totalJumps) {
            return;
        }
        if (!DamagePermission.allows(owner, target) || HarmPolicy.denies(owner, target)) {
            return;
        }
        int previousLevel = bleed.level;
        bleed.level = Math.max(2, bleed.level);
        if (previousLevel < 2) {
            bleed.nextTick = Math.min(bleed.nextTick, now + VineMarkBalance.bleedEnhancedIntervalTicks());
            publishVisual(target);
        }
    }

    /**
     * 同一施术者、目标和锚圈的一次真实成功。
     * 返回 1、2、3 表示这一段；0 表示这一段没有成立，调用方应退回落英。
     */
    public static int commitDraw(ServerPlayer caster, LivingEntity target, UUID operationId, UUID anchorId,
                                 boolean insideBefore, boolean insideAfter) {
        if (!readyCaster(caster) || target == null || !target.isAlive() || operationId == null || anchorId == null) {
            return 0;
        }
        if (!VineMarkSpectrum.active(caster) || immune(target) || controlImmune(target)) {
            return 0;
        }
        long now = target.level().getGameTime();
        prune(now);
        ChainKey key = new ChainKey(caster.getUUID(), target.getUUID(), anchorId);
        DrawChain chain = DRAWS.get(key);
        if (chain != null && operationId.equals(chain.operationId)) {
            return chain.stage;
        }
        if (chain == null || chain.stage <= 0 || now - chain.committedGameTime > RoseThornBalance.drawLinkTicks()) {
            chain = null;
        }
        int stage = chain == null ? 1 : chain.stage + 1;
        if (stage > 3 || (stage > 1 && !insideBefore) || (stage == 1 && !openingLegal(target, now))) {
            return 0;
        }
        if (stage == 3 && !ownDrawBind(caster, target)) {
            return 0;
        }
        pendingDraw = new DrawCommit(key, operationId, target, anchorId, stage, now);
        return stage;
    }

    /** 这位施术者的该操作号是否已经留下一段。复制不再进入新的提交。 */
    public static boolean drawOperationCommitted(UUID casterId, UUID operationId) {
        if (casterId == null || operationId == null) {
            return false;
        }
        for (Map.Entry<ChainKey, DrawChain> entry : DRAWS.entrySet()) {
            DrawChain committed = entry.getValue();
            if (committed != null && casterId.equals(entry.getKey().casterId())
                    && operationId.equals(committed.operationId)) {
                return true;
            }
        }
        return false;
    }

    /** 落英、位移和法力都已确认后，才留下束缚、流血、链、首段锁和视觉。 */
    public static boolean retainDraw(ServerPlayer caster, LivingEntity target, UUID operationId) {
        DrawCommit pending = pendingDraw;
        if (pending == null || caster == null || target == null || !pending.matches(caster, target, operationId)) {
            return false;
        }
        boolean retained = false;
        try {
            retained = pending.apply(caster, target);
            if (!retained) {
                return false;
            }
            publishVisual(target);
            return true;
        } catch (RuntimeException failure) {
            pending.restore();
            throw failure;
        } finally {
            if (pendingDraw == pending) {
                pendingDraw = null;
            }
        }
    }

    /** 这一段最终没有成立时，退回准备阶段留下的束缚、流血、链和首段锁。 */
    public static void rollbackDraw(ServerPlayer caster, LivingEntity target, UUID operationId) {
        DrawCommit pending = pendingDraw;
        if (pending == null || caster == null || target == null || !pending.matches(caster, target, operationId)) {
            return;
        }
        pendingDraw = null;
        pending.restore();
        if (pending.restored()) {
            publishVisual(target);
        }
    }

    /** 外层最终拒绝这一段时使用。只回退当前施术者尚未确认的准备状态。 */
    public static void rollbackPendingDraw(ServerPlayer caster) {
        DrawCommit pending = pendingDraw;
        if (pending == null || caster == null || !caster.getUUID().equals(pending.key.casterId)) {
            return;
        }
        pendingDraw = null;
        pending.restore();
        LivingEntity target = pending.restored() ? pending.currentTarget() : null;
        if (target != null) {
            publishVisual(target);
        }
    }

    public static int drawBindAge(LivingEntity target) {
        if (target == null || target.level() == null) {
            return 0;
        }
        BindRecord bind = BINDS.get(target.getUUID());
        if (bind == null || !bind.alive(target.level().getGameTime())) {
            return 0;
        }
        return (int) Math.max(0L, target.level().getGameTime() - bind.startedGameTime);
    }

    public static boolean drawCrossed(LivingEntity target) {
        BindRecord bind = target == null ? null : BINDS.get(target.getUUID());
        return bind != null && bind.crossed && bind.alive(target.level().getGameTime());
    }

    /** 这次操作是否还能接同一锚圈的后段。首段返回假。 */
    public static boolean continuesDraw(ServerPlayer caster, LivingEntity target, UUID operationId, UUID anchorId) {
        if (!readyCaster(caster) || target == null || operationId == null || anchorId == null) {
            return false;
        }
        DrawChain chain = DRAWS.get(new ChainKey(caster.getUUID(), target.getUUID(), anchorId));
        if (chain == null || chain.stage <= 0 || chain.stage >= 3) {
            return false;
        }
        if (operationId.equals(chain.operationId)) {
            return chain.stage > 1;
        }
        return target.level().getGameTime() - chain.committedGameTime <= RoseThornBalance.drawLinkTicks();
    }

    public static void captureMove(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide() || !MOVEMENT.containsKey(entity.getUUID())) {
            return;
        }
        MOVE_STARTS.put(entity.getUUID(), entity.position());
    }

    public static void finishMove(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        Vec3 start = MOVE_STARTS.remove(entity.getUUID());
        if (start == null) {
            return;
        }
        acceptMove(entity, start, entity.position(), false);
    }

    public static void resetMove(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        MovementTrack track = MOVEMENT.get(entity.getUUID());
        if (track == null) {
            return;
        }
        track.level = entity.level();
        track.lastPosition = entity.position();
        MOVE_STARTS.remove(entity.getUUID());
    }

    public static void acceptMove(LivingEntity entity, Vec3 from, Vec3 destination, boolean resetSample) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        MovementTrack track = MOVEMENT.get(entity.getUUID());
        if (track == null) {
            return;
        }
        if (resetSample || track.level != entity.level()) {
            track.level = entity.level();
            track.lastPosition = destination;
            return;
        }
        double distance = from.distanceTo(destination);
        if (!Double.isFinite(distance) || distance <= 0.0d || distance > 128.0d) {
            track.lastPosition = destination;
            return;
        }
        float rate = track.bud
                ? VineMarkBalance.movementDamagePerBranchPerBlock() * 3.0f
                : VineMarkBalance.movementDamagePerBranchPerBlock() * Math.max(1, track.pricedBranches);
        double room = track.capDamage - track.settledDamage - track.pendingDamage;
        if (room <= 0.0d) {
            track.lastPosition = destination;
            return;
        }
        double added = Math.min(room, distance * rate);
        if (Double.isFinite(added) && added > 0.0d) {
            track.pendingDamage += added;
        }
        track.lastPosition = destination;
    }

    public static void clearEntity(UUID entityId) {
        if (entityId == null) {
            return;
        }
        for (VisualKey key : new ArrayList<>(VISUALS.keySet())) {
            if (entityId.equals(key.targetId) || entityId.equals(key.casterId)) {
                clearVisual(key);
            }
        }
        MOVEMENT.remove(entityId);
        BLEEDS.remove(entityId);
        BINDS.remove(entityId);
        CONTROL_IMMUNE.remove(entityId);
        OPENING_LOCKS.remove(entityId);
        DRAWS.keySet().removeIf(key -> entityId.equals(key.targetId) || entityId.equals(key.casterId));
        RESIDUALS.remove(entityId);
        MOVE_STARTS.remove(entityId);
        MARKS.keySet().removeIf(key -> entityId.equals(key.targetId) || entityId.equals(key.casterId));
        CONSUMED_ACTIONS.keySet().removeIf(key -> entityId.equals(key.targetId) || entityId.equals(key.casterId));
        ACTION_SPECTRUM.keySet().removeIf(key -> entityId.equals(key.casterId));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().overworld() == null) {
            return;
        }
        long now = event.getServer().overworld().getGameTime();
        settleMovement(event.getServer(), now);
        settleBleeding(event.getServer(), now);
        refreshLitter(event.getServer());
        prune(now);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        BindRecord bind = BINDS.get(entity.getUUID());
        long now = entity.level().getGameTime();
        if (bind != null && (!entity.isAlive() || now >= bind.endGameTime
                || !entity.hasEffect(ModMobEffects.ROSE_BIND.get()))) {
            releaseDraw(entity, bind, now);
        }
        if (!entity.hasEffect(ModMobEffects.ROSE_BIND.get())) {
            return;
        }
        entity.setJumping(false);
        entity.setSprinting(false);
        if (entity instanceof Player player) {
            player.setJumping(false);
        }
    }

    @SubscribeEvent
    public static void onBindApplicable(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance() != null
                && event.getEffectInstance().getEffect() == ModMobEffects.ROSE_BIND.get()
                && (immune(event.getEntity()) || controlImmune(event.getEntity()))) {
            event.setResult(Event.Result.DENY);
        }
    }

    public static void onBindRemoved(LivingEntity entity) {
        if (entity == null || entity.level() == null || entity.level().isClientSide()) {
            return;
        }
        BindRecord bind = BINDS.get(entity.getUUID());
        if (bind != null) {
            releaseDraw(entity, bind, entity.level().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        clearEntity(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearEntity(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer watcher)
                || !(event.getTarget() instanceof LivingEntity living) || living.level().isClientSide()) {
            return;
        }
        for (Map.Entry<VisualKey, VisualState> entry : VISUALS.entrySet()) {
            if (living.getUUID().equals(entry.getKey().targetId)) {
                offerVisual(watcher, living, entry.getKey().casterId, entry.getValue());
            }
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            offerOwnVisual(player);
            offerVisibleLitter(player);
            com.bslx.XueXiMod.shu.technique.effects.ParasiteSeedEffect.offerVisibleBlooms(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            offerOwnVisual(player);
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        resetMove(event.getEntity());
        BindRecord bind = BINDS.get(event.getEntity().getUUID());
        if (bind != null) {
            releaseDraw(event.getEntity(), bind, event.getEntity().level().getGameTime());
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            offerOwnVisual(player);
            offerVisibleLitter(player);
            com.bslx.XueXiMod.shu.technique.effects.ParasiteSeedEffect.offerVisibleBlooms(player);
        }
    }

    private static void bloom(ServerPlayer caster, LivingEntity target, BranchMark mark, long now) {
        MARKS.remove(new MarkKey(caster.getUUID(), target.getUUID()));
        RESIDUALS.put(target.getUUID(), now + VineMarkBalance.residualProtectionTicks());
        VineMarkDamage.pierce(target, caster.getUUID(), VineMarkBalance.bloomFlatDamage());
        openBleed(target, caster.getUUID(), VineMarkBalance.bleedJumpCount(), now);
        settleMovementNow(target, now);
        clearBudBind(target);
        publishFallen(caster, target);
        MovementTrack track = MOVEMENT.get(target.getUUID());
        if (track != null) {
            track.pricedBranches = Math.max(track.pricedBranches, mark.branches);
            track.bud = true;
            track.closing = true;
        }
        publishVisual(target);
    }

    /**
     * 混种里已经确立的一枝或多枝蔷薇，只交接一次完整的蔷薇结果。
     * 伤害由调用方按蔷薇原值结算；这里只补原有的流血和落英，不读取桃花蓄势。
     */
    public static void deliverEstablishedRose(ServerPlayer caster, LivingEntity target, long now) {
        if (caster == null || target == null || !target.isAlive() || target.level().isClientSide()) {
            return;
        }
        openBleed(target, caster.getUUID(), VineMarkBalance.bleedJumpCount(), now);
        publishFallen(caster, target);
        publishVisual(target);
    }

    private static boolean openingLegal(LivingEntity target, long now) {
        if (target.hasEffect(ModMobEffects.ROSE_BIND.get()) || controlImmune(target)) {
            return false;
        }
        Long locked = OPENING_LOCKS.get(target.getUUID());
        return locked == null || now >= locked;
    }

    private static void creditBleed(LivingEntity target, UUID casterId, int requested, long now, boolean raise) {
        BleedRecord bleed = BLEEDS.get(target.getUUID());
        if (bleed == null || bleed.settledJumps >= bleed.totalJumps) {
            if (requested <= 0) {
                return;
            }
            BLEEDS.put(target.getUUID(), new BleedRecord(casterId, 1, requested, 0,
                    now + VineMarkBalance.bleedIntervalTicks(), VineMarkBalance.bleedFlatDamage()));
            return;
        }
        int room = Math.max(0, VineMarkBalance.bleedJumpCount() - bleed.totalJumps);
        bleed.totalJumps += Math.min(Math.max(0, requested), room);
        if (raise) {
            bleed.level = Math.max(2, bleed.level);
            bleed.nextTick = Math.min(bleed.nextTick, now + VineMarkBalance.bleedEnhancedIntervalTicks());
        }
    }

    private static boolean installDrawBind(ServerPlayer caster, LivingEntity target, int ticks, boolean extend,
                                           long now) {
        if (ticks <= 0 || immune(target) || controlImmune(target)) {
            return false;
        }
        BindRecord current = BINDS.get(target.getUUID());
        MobEffectInstance previousEffect = target.getEffect(ModMobEffects.ROSE_BIND.get());
        MobEffectInstance preserved = previousEffect == null ? null : new MobEffectInstance(previousEffect);
        long end = now + ticks;
        boolean crossed = false;
        long started = now;
        if (extend) {
            if (current == null || !current.alive(now) || !caster.getUUID().equals(current.casterId)) {
                return false;
            }
            end = current.endGameTime + ticks;
            started = current.startedGameTime;
            crossed = true;
            BINDS.remove(target.getUUID());
            target.removeEffect(ModMobEffects.ROSE_BIND.get());
        }
        int duration = (int) Math.max(1L, Math.min(Integer.MAX_VALUE, end - now));
        MobEffectInstance instance = new MobEffectInstance(
                ModMobEffects.ROSE_BIND.get(), duration, 0, false, true, true);
        if (!target.addEffect(instance) && target.getEffect(ModMobEffects.ROSE_BIND.get()) == null) {
            if (preserved != null) {
                target.addEffect(new MobEffectInstance(preserved));
            }
            if (extend && current != null) {
                BINDS.put(target.getUUID(), current);
            }
            return false;
        }
        BINDS.put(target.getUUID(), new BindRecord(caster.getUUID(), started, end, crossed));
        return target.getEffect(ModMobEffects.ROSE_BIND.get()) != null;
    }

    private static void clearBudBind(LivingEntity target) {
        if (BINDS.containsKey(target.getUUID())) {
            return;
        }
        target.removeEffect(ModMobEffects.ROSE_BIND.get());
    }

    private static void releaseDraw(LivingEntity target, BindRecord bind, long now) {
        if (target == null || bind == null || !BINDS.remove(target.getUUID(), bind)) {
            return;
        }
        target.removeEffect(ModMobEffects.ROSE_BIND.get());
        CONTROL_IMMUNE.put(target.getUUID(), now + RoseThornBalance.drawControlImmuneTicks());
        DRAWS.entrySet().removeIf(entry -> target.getUUID().equals(entry.getKey().targetId)
                && bind.casterId.equals(entry.getKey().casterId));
        if (target.level() instanceof ServerLevel level) {
            RoseThornDrawVisualPacket.send(level, releasePacket(target, bind, now));
        }
        publishVisual(target);
    }

    private static RoseThornDrawVisualPacket releasePacket(LivingEntity target, BindRecord bind, long now) {
        int age = (int) Math.max(0L, now - bind.startedGameTime);
        return new RoseThornDrawVisualPacket(RoseThornDrawVisualPacket.RELEASE, bind.crossed ? 3 : 2, 0,
                UUID.randomUUID(), bind.casterId, target.getUUID(), target.getId(), null, -1, age, age,
                0.0d, 0.0d, 0.0d, target.getX(), target.getY(), target.getZ(), target.getX(), target.getY(),
                target.getZ(), bind.crossed);
    }

    private static void publishFallen(ServerPlayer caster, LivingEntity target) {
        int units = VineMarkBalance.fallenUnits();
        long requested = (long) units * VineMarkBalance.fallenPotentialPerUnit();
        long potential = Math.min(requested, Math.max(0, VineMarkBalance.bloomBatchPotential()));
        publishLot(caster, target.level().dimension(), target.position(), false, units, potential,
                VineMarkBalance.fallenLifetimeTicks());
    }

    /** 已确认落地的蔷薇落点。区块当时没加载时，只豁免这一处的加载要求。 */
    public static void publishConfirmedRose(ServerPlayer caster, ResourceKey<Level> dimension, Vec3 position) {
    }

    /** 伏棘窗口里按固定下标留下的一处落英。缺位不补发。 */
    public static void publishSeedFallen(ServerPlayer caster, ResourceKey<Level> dimension, Vec3 position,
                                         int seedIndex) {
        if (seedIndex < 0 || seedIndex >= RoseSeedBalance.SEED_COPIES) {
            return;
        }
        publishLot(caster, dimension, position, true, RoseSeedBalance.fallenUnits(),
                RoseSeedBalance.potentialFor(seedIndex), RoseSeedBalance.fallenLifetimeTicks());
    }

    /** 伤害已经获准且目标仍存活时，开启或提升伏棘的一轮流血。 */
    public static void refreshExistingBleed(LivingEntity target, UUID casterId, long now) {
        if (target == null || casterId == null || !target.isAlive()) {
            return;
        }
        openBleed(target, casterId, RoseSeedBalance.bleedJumpCount(), now);
    }

    private static void publishLot(ServerPlayer caster, ResourceKey<Level> dimension, Vec3 position,
                                   boolean allowUnloadedConfirmedRose, int units, long potential, int lifetimeTicks) {
        if (units <= 0 || potential <= 0L || potential > WoodLimits.BATCH_POTENTIAL
                || dimension == null || position == null) {
            LOGGER.warn("落英批次潜力 {} 超过上限，未发布", potential);
            return;
        }
        ProductionTicket ticket = WoodResourceService.beginProduction(caster, ResourceOrigin.NORMAL_BLOOM);
        if (ticket == null) {
            LOGGER.warn("落英票据签发失败");
            return;
        }
        GroundLotSpec lot = new GroundLotSpec(FlowerKind.ROSE, units, (int) potential, lifetimeTicks, dimension, position);
        CreateResult result = allowUnloadedConfirmedRose
                ? WoodResourceService.publishConfirmedRose(ticket, lot)
                : WoodResourceService.publish(ticket, List.of(lot));
        if (!result.accepted()) {
            LOGGER.warn("落英发布失败：{}", result.reject());
            return;
        }
        for (FragmentHandle handle : result.fragments()) {
            publishLitter(caster.getServer(), handle.fragmentId());
        }
    }
    private static void openBleed(LivingEntity target, UUID casterId, int requestedJumps, long now) {
        BleedRecord bleed = BLEEDS.get(target.getUUID());
        int jumps = Math.max(1, requestedJumps);
        if (bleed == null || bleed.settledJumps >= bleed.totalJumps) {
            BLEEDS.put(target.getUUID(), new BleedRecord(casterId, 1, jumps, 0,
                    now + VineMarkBalance.bleedIntervalTicks(), VineMarkBalance.bleedFlatDamage()));
            publishVisual(target);
            return;
        }
        bleed.totalJumps = Math.max(bleed.totalJumps, jumps);
        bleed.level = Math.max(1, bleed.level);
        publishVisual(target);
    }

    private static void settleBleeding(MinecraftServer server, long now) {
        for (Map.Entry<UUID, BleedRecord> entry : new ArrayList<>(BLEEDS.entrySet())) {
            BleedRecord bleed = entry.getValue();
            LivingEntity target = findLiving(server, entry.getKey());
            if (target == null) {
                BLEEDS.remove(entry.getKey(), bleed);
                continue;
            }
            while (bleed.settledJumps < bleed.totalJumps && now >= bleed.nextTick) {
                if (BLEEDS.get(entry.getKey()) != bleed) {
                    break;
                }
                int interval = bleed.level >= 2
                        ? VineMarkBalance.bleedEnhancedIntervalTicks()
                        : VineMarkBalance.bleedIntervalTicks();
                bleed.nextTick += interval;
                boolean paid = VineMarkDamage.bleed(target, bleed.casterId, bleed.amount);
                bleed.settledJumps++;
                if (paid) {
                    bleed.pulse++;
                    bleed.finishing = bleed.settledJumps >= bleed.totalJumps;
                    publishVisual(target);
                }
                if (!paid || BLEEDS.get(entry.getKey()) != bleed || !target.isAlive()) {
                    break;
                }
            }
            if (BLEEDS.get(entry.getKey()) == bleed && bleed.settledJumps >= bleed.totalJumps) {
                BLEEDS.remove(entry.getKey(), bleed);
                publishVisual(target);
            }
        }
    }

    private static void settleMovementNow(LivingEntity target, long now) {
        MovementTrack track = MOVEMENT.get(target.getUUID());
        if (track == null) {
            return;
        }
        payPending(target, track);
        track.closing = true;
        track.nextSettle = now + VineMarkBalance.movementIntervalTicks();
    }

    private static void settleMovement(MinecraftServer server, long now) {
        for (Map.Entry<UUID, MovementTrack> entry : new ArrayList<>(MOVEMENT.entrySet())) {
            MovementTrack track = entry.getValue();
            LivingEntity target = findLiving(server, entry.getKey());
            if (target == null) {
                MOVEMENT.remove(entry.getKey());
                continue;
            }
            int branches = activeBranches(entry.getKey(), now);
        if (branches > 0 && !track.closing) {
            track.pricedBranches = branches;
            track.bud = branches >= 3;
        }
            if (now < track.nextSettle) {
                continue;
            }
            payPending(target, track);
            track.nextSettle = now + VineMarkBalance.movementIntervalTicks();
            if (branches <= 0) {
                MOVEMENT.remove(entry.getKey());
            }
        }
    }

    private static void payPending(LivingEntity target, MovementTrack track) {
        double room = track.capDamage - track.settledDamage;
        double payable = Math.min(Math.max(0.0d, track.pendingDamage), Math.max(0.0d, room));
        if (payable > 0.0d) {
            VineMarkDamage.pierce(target, track.casterId, (float) payable);
            track.settledDamage += payable;
        }
        track.pendingDamage = 0.0d;
    }

    private static void ensureMovement(ServerPlayer caster, LivingEntity target, long now) {
        MovementTrack track = MOVEMENT.computeIfAbsent(target.getUUID(), ignored -> new MovementTrack());
        track.level = target.level();
        track.lastPosition = target.position();
        track.casterId = caster.getUUID();
        track.pricedBranches = Math.max(1, activeBranches(target.getUUID(), now));
        if (!track.capReady) {
            track.capDamage = VineMarkBalance.movementCapDamage();
            track.capReady = true;
        }
        if (track.nextSettle <= 0L) {
            track.nextSettle = now + VineMarkBalance.movementIntervalTicks();
        }
    }

    private static boolean resolveEligibility(ServerPlayer caster, UUID actionId, Boolean frozenSpectrum) {
        if (frozenSpectrum != null) {
            return frozenSpectrum;
        }
        Boolean remembered = ACTION_SPECTRUM.get(new ActionKey(caster.getUUID(), actionId, new UUID(0L, 0L)));
        if (remembered != null) {
            return remembered;
        }
        VineMarkActions.Action open = VineMarkActions.current();
        if (open != null && actionId.equals(open.actionId()) && caster.getUUID().equals(open.casterId())) {
            return open.spectrumEligible();
        }
        return false;
    }

    private static BranchMark currentMark(MarkKey key, long now) {
        BranchMark mark = MARKS.get(key);
        if (mark == null || now >= mark.expireGameTime) {
            MARKS.remove(key);
            return null;
        }
        return mark;
    }

    private static void install(MarkKey key, Stage stage, int branches, long expireGameTime) {
        MARKS.put(key, new BranchMark(stage, branches, expireGameTime));
    }

    private static int activeBranches(UUID targetId, long now) {
        int branches = 0;
        for (Map.Entry<MarkKey, BranchMark> entry : MARKS.entrySet()) {
            if (targetId.equals(entry.getKey().targetId) && now < entry.getValue().expireGameTime) {
                branches = Math.max(branches, entry.getValue().branches);
            }
        }
        return branches;
    }

    private static boolean residualActive(UUID targetId, long now) {
        Long expireGameTime = RESIDUALS.get(targetId);
        return expireGameTime != null && now < expireGameTime;
    }

    private static void tryBind(LivingEntity target, int ticks) {
        if (immune(target) || ticks <= 0) {
            return;
        }
        boolean installed = target.addEffect(new MobEffectInstance(
                ModMobEffects.ROSE_BIND.get(), ticks, 0, false, true, true));
        if (!installed) {
            LOGGER.debug("缠枝束缚被拒绝：{}", target.getUUID());
        }
    }

    private static boolean immune(LivingEntity entity) {
        return entity instanceof EnderDragon || entity instanceof WitherBoss || entity.getType() == EntityType.WARDEN;
    }

    private static LivingEntity aimedBleeding(ServerPlayer player) {
        double range = VineMarkBalance.fallenTargetRange();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        HitResult blockHit = player.serverLevel().clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 limit = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getLocation();
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        AABB bounds = new AABB(eye, limit).inflate(1.0d);
        for (LivingEntity candidate : player.serverLevel().getEntitiesOfClass(LivingEntity.class, bounds,
                entity -> bleedingVisible(player, entity))) {
            var clip = candidate.getBoundingBox().inflate(0.3d).clip(eye, limit);
            if (clip.isEmpty()) {
                continue;
            }
            double distance = eye.distanceToSqr(clip.get());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    private static boolean bleedingVisible(ServerPlayer player, LivingEntity target) {
        BleedRecord bleed = BLEEDS.get(target.getUUID());
        return bleed != null && bleed.level >= 1 && bleed.settledJumps < bleed.totalJumps
                && DamagePermission.allows(player, target) && !HarmPolicy.denies(player, target)
                && player.hasLineOfSight(target);
    }

    private static GroundFragmentView nearestFallen(ServerPlayer player) {
        double radius = VineMarkBalance.fallenSearchRadius();
        GroundQueryResult result = WoodResourceService.query(
                player.serverLevel(), player.getUUID(), player.getBoundingBox().inflate(radius), Integer.MAX_VALUE);
        if (!result.accepted()) {
            return null;
        }
        GroundFragmentView nearest = null;
        double bestDistance = radius * radius;
        for (GroundFragmentView view : result.fragments()) {
            if (view.flower() != FlowerKind.ROSE || view.length() <= 0) {
                continue;
            }
            double distance = player.distanceToSqr(view.coordX(), view.coordY(), view.coordZ());
            if (distance <= bestDistance) {
                bestDistance = distance;
                nearest = view;
            }
        }
        return nearest;
    }

    private static LivingEntity findLiving(MinecraftServer server, UUID entityId) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(entityId);
            if (entity instanceof LivingEntity living && living.isAlive()) {
                return living;
            }
        }
        return null;
    }

    private static boolean readyCaster(ServerPlayer player) {
        return player != null && player.isAlive() && !player.level().isClientSide();
    }

    private static void prune(long now) {
        java.util.Set<UUID> expiredTargets = new java.util.HashSet<>();
        MARKS.entrySet().removeIf(entry -> {
            boolean expired = now >= entry.getValue().expireGameTime;
            if (expired) {
                expiredTargets.add(entry.getKey().targetId);
            }
            return expired;
        });
        MinecraftServer server = currentServer();
        for (UUID targetId : expiredTargets) {
            publishVisual(findLiving(server, targetId));
        }
        RESIDUALS.entrySet().removeIf(entry -> now >= entry.getValue());
        CONTROL_IMMUNE.entrySet().removeIf(entry -> now >= entry.getValue());
        OPENING_LOCKS.entrySet().removeIf(entry -> now >= entry.getValue());
        BINDS.entrySet().removeIf(entry -> now >= entry.getValue().endGameTime);
        DRAWS.entrySet().removeIf(entry -> now - entry.getValue().committedGameTime
                > RoseThornBalance.drawLinkTicks() + RoseThornBalance.drawBindTicks()
                + RoseThornBalance.drawBindExtendTicks());
    }

    private static int consumedSlot(GroundFragmentView before, GroundConsumeReceipt receipt) {
        if (before == null || receipt == null || receipt.pieces().isEmpty()) {
            return -1;
        }
        int consumedLow = before.lowInclusive();
        if (!receipt.pieces().get(0).exhaustsFragment()) {
            consumedLow = before.highExclusive() - receipt.pieces().get(0).units();
        }
        int rootLow = before.lowInclusive() - Math.floorMod(before.lowInclusive(), 3);
        int slot = consumedLow - rootLow;
        return slot >= 0 && slot < 3 ? slot : -1;
    }

    private static void refreshLitter(MinecraftServer server) {
        for (UUID fragmentId : new ArrayList<>(PUBLISHED_LITTER.keySet())) {
            publishLitter(server, fragmentId);
        }
    }

    private static void publishLitter(MinecraftServer server, UUID fragmentId) {
        if (server == null || fragmentId == null) {
            return;
        }
        GroundFragmentView view = WoodResourceService.viewFragment(server, fragmentId);
        PublishedLitter previous = PUBLISHED_LITTER.get(fragmentId);
        if (view == null || view.flower() != FlowerKind.ROSE || view.length() <= 0) {
            if (previous != null) {
                PUBLISHED_LITTER.remove(fragmentId);
                VineMarkLitterPacket removed = VineMarkLitterPacket.removed(fragmentId);
                for (ServerPlayer watcher : server.getPlayerList().getPlayers()) {
                    if (watcher.level().dimension().location().toString().equals(previous.dimensionId)) {
                        ModNetwork.sendToPlayer(watcher, removed);
                    }
                }
            }
            return;
        }
        PublishedLitter published = new PublishedLitter(view);
        PUBLISHED_LITTER.put(fragmentId, published);
        if (previous != null && previous.sameView(published)) {
            return;
        }
        VineMarkLitterPacket packet = published.packet();
        for (ServerPlayer watcher : server.getPlayerList().getPlayers()) {
            if (watcher.level().dimension().location().toString().equals(view.dimensionId())) {
                ModNetwork.sendToPlayer(watcher, packet);
            }
        }
    }

    private static void offerVisibleLitter(ServerPlayer watcher) {
        if (watcher == null || watcher.level() == null) {
            return;
        }
        String dimension = watcher.level().dimension().location().toString();
        for (PublishedLitter litter : PUBLISHED_LITTER.values()) {
            if (dimension.equals(litter.dimensionId)) {
                ModNetwork.sendToPlayer(watcher, litter.packet());
            }
        }
    }

    private static void offerOwnVisual(ServerPlayer player) {
        for (Map.Entry<VisualKey, VisualState> entry : VISUALS.entrySet()) {
            if (player.getUUID().equals(entry.getKey().targetId)) {
                offerVisual(player, player, entry.getKey().casterId, entry.getValue());
            }
        }
    }

    private static void publishVisual(LivingEntity target) {
        if (target == null || target.level() == null || target.level().isClientSide()) {
            return;
        }
        MinecraftServer server = target.level().getServer();
        if (server == null) {
            return;
        }
        long now = target.level().getGameTime();
        Map<UUID, VisualState> next = new HashMap<>();
        for (Map.Entry<MarkKey, BranchMark> entry : MARKS.entrySet()) {
            if (!target.getUUID().equals(entry.getKey().targetId) || now >= entry.getValue().expireGameTime) {
                continue;
            }
            next.put(entry.getKey().casterId, visualOf(target, entry.getKey().casterId, entry.getValue(), now));
        }
        BleedRecord bleed = BLEEDS.get(target.getUUID());
        if (bleed != null && bleed.settledJumps < bleed.totalJumps) {
            VisualState state = next.computeIfAbsent(bleed.casterId,
                    ignored -> new VisualState(0, false, false, false, false, 0, 1, false, 0L));
            state.woundVisible = true;
            state.bleedLevel = bleed.level;
            state.bleedPulse = bleed.pulse;
            state.bleedFinishing = bleed.finishing;
            state.revision++;
        }
        for (VisualKey key : new ArrayList<>(VISUALS.keySet())) {
            if (target.getUUID().equals(key.targetId) && !next.containsKey(key.casterId)) {
                clearVisual(key);
            }
        }
        for (Map.Entry<UUID, VisualState> entry : next.entrySet()) {
            VisualKey key = new VisualKey(entry.getKey(), target.getUUID());
            VisualState previous = VISUALS.get(key);
            if (previous != null && previous.same(entry.getValue())) {
                continue;
            }
            VISUALS.put(key, entry.getValue());
            offerVisual(null, target, entry.getKey(), entry.getValue());
        }
    }

    private static VisualState visualOf(LivingEntity target, UUID casterId, BranchMark mark, long now) {
        boolean bound = target.getEffect(ModMobEffects.ROSE_BIND.get()) != null;
        boolean blooming = residualActive(target.getUUID(), now);
        return new VisualState(mark.branches, mark.stage == Stage.BUD, bound, blooming, false, 0, 0, false, 1L);
    }

    private static void clearVisual(VisualKey key) {
        VISUALS.remove(key);
        MinecraftServer server = currentServer();
        if (server == null) {
            return;
        }
        LivingEntity target = findLiving(server, key.targetId);
        VineMarkVisualPacket packet = new VineMarkVisualPacket(target == null ? -1 : target.getId(), key.targetId,
                key.casterId, 0, false, false, false, false, 0, 0, false, 0L);
        if (target != null && target.isAddedToWorld()) {
            ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target), packet);
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ModNetwork.sendToPlayer(player, packet);
        }
    }

    private static void offerVisual(ServerPlayer watcher, LivingEntity target, UUID casterId, VisualState state) {
        if (target == null || target.getId() <= 0 || !target.isAddedToWorld() || state == null) {
            return;
        }
        VineMarkVisualPacket packet = new VineMarkVisualPacket(target.getId(), target.getUUID(), casterId,
                state.branches, state.bud, state.bound, state.blooming, state.woundVisible, state.bleedPulse,
                state.bleedLevel, state.bleedFinishing, state.revision);
        if (watcher != null) {
            ModNetwork.sendToPlayer(watcher, packet);
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target), packet);
    }

    private static MinecraftServer currentServer() {
        for (MovementTrack track : MOVEMENT.values()) {
            if (track.level != null && track.level.getServer() != null) {
                return track.level.getServer();
            }
        }
        return null;
    }

    private enum Stage {
        ONE,
        TWO,
        BUD
    }

    private record MarkKey(UUID casterId, UUID targetId) {
    }

    private record ChainKey(UUID casterId, UUID targetId, UUID anchorId) {
    }

    private static final class DrawChain {
        private final UUID operationId;
        private final UUID anchorId;
        private final int stage;
        private final long committedGameTime;

        private DrawChain(UUID operationId, UUID anchorId, int stage, long committedGameTime) {
            this.operationId = operationId;
            this.anchorId = anchorId;
            this.stage = stage;
            this.committedGameTime = committedGameTime;
        }
    }

    private static final class DrawCommit {
        private final ChainKey key;
        private final UUID operationId;
        private final UUID targetId;
        private final int targetEntityId;
        private final UUID anchorId;
        private final int stage;
        private final long now;
        private boolean started;
        private boolean undone;
        private LivingEntity rememberedTarget;
        private DrawChain previousChain;
        private boolean hadOpening;
        private long previousOpening;
        private boolean hadBleed;
        private BleedRecord previousBleed;
        private int previousBleedLevel;
        private int previousBleedTotal;
        private long previousBleedNext;
        private boolean hadBind;
        private BindRecord previousBind;
        private MobEffectInstance previousEffect;

        private DrawCommit(ChainKey key, UUID operationId, LivingEntity target, UUID anchorId, int stage, long now) {
            this.key = key;
            this.operationId = operationId;
            this.targetId = target.getUUID();
            this.targetEntityId = target.getId();
            this.anchorId = anchorId;
            this.stage = stage;
            this.now = now;
        }

        private boolean matches(ServerPlayer caster, LivingEntity target, UUID requestedOperation) {
            return requestedOperation != null && requestedOperation.equals(this.operationId)
                    && caster.getUUID().equals(this.key.casterId) && target.getUUID().equals(this.targetId);
        }

        private boolean apply(ServerPlayer caster, LivingEntity target) {
            if (this.started || caster == null || target == null) {
                return false;
            }
            this.remember(target);
            this.started = true;
            try {
                if (this.stage == 2 || this.stage == 3) {
                    boolean extend = this.stage == 3;
                    int ticks = extend ? RoseThornBalance.drawBindExtendTicks() : RoseThornBalance.drawBindTicks();
                    creditBleed(target, caster.getUUID(), RoseThornBalance.drawBleedCredit(), this.now, extend);
                    if (!installDrawBind(caster, target, ticks, extend, this.now)) {
                        this.restore();
                        return false;
                    }
                } else {
                    OPENING_LOCKS.put(this.targetId, this.now + RoseThornBalance.drawOpeningLockTicks());
                }
                DRAWS.put(this.key, new DrawChain(this.operationId, this.anchorId, this.stage, this.now));
                return true;
            } catch (RuntimeException failure) {
                this.restore();
                throw failure;
            }
        }

        private void restore() {
            if (!this.started || this.undone) {
                return;
            }
            this.undone = true;
            if (this.previousChain == null) {
                DRAWS.remove(this.key);
            } else {
                DRAWS.put(this.key, this.previousChain);
            }
            if (this.hadOpening) {
                OPENING_LOCKS.put(this.targetId, this.previousOpening);
            } else {
                OPENING_LOCKS.remove(this.targetId);
            }
            if (!this.hadBleed) {
                BLEEDS.remove(this.targetId);
            } else if (this.previousBleed != null) {
                this.previousBleed.level = this.previousBleedLevel;
                this.previousBleed.totalJumps = this.previousBleedTotal;
                this.previousBleed.nextTick = this.previousBleedNext;
                BLEEDS.put(this.targetId, this.previousBleed);
            }
            BINDS.remove(this.targetId);
            LivingEntity living = this.currentTarget();
            if (living != null) {
                living.removeEffect(ModMobEffects.ROSE_BIND.get());
                if (this.previousEffect != null) {
                    living.addEffect(new MobEffectInstance(this.previousEffect));
                }
            }
            if (this.hadBind && this.previousBind != null) {
                BINDS.put(this.targetId, this.previousBind);
            }
        }

        private boolean restored() {
            return this.undone;
        }

        private void remember(LivingEntity target) {
            this.rememberedTarget = target;
            this.previousChain = DRAWS.get(this.key);
            Long opening = OPENING_LOCKS.get(this.targetId);
            this.hadOpening = opening != null;
            this.previousOpening = opening == null ? 0L : opening;
            this.previousBleed = BLEEDS.get(this.targetId);
            if (this.previousBleed != null) {
                this.hadBleed = true;
                this.previousBleedLevel = this.previousBleed.level;
                this.previousBleedTotal = this.previousBleed.totalJumps;
                this.previousBleedNext = this.previousBleed.nextTick;
            }
            this.previousBind = BINDS.get(this.targetId);
            this.hadBind = this.previousBind != null;
            MobEffectInstance effect = target.getEffect(ModMobEffects.ROSE_BIND.get());
            this.previousEffect = effect == null ? null : new MobEffectInstance(effect);
        }

        private LivingEntity currentTarget() {
            if (this.rememberedTarget != null && this.targetId.equals(this.rememberedTarget.getUUID())) {
                return this.rememberedTarget;
            }
            MinecraftServer server = currentServer();
            if (server == null) {
                return null;
            }
            for (ServerLevel level : server.getAllLevels()) {
                net.minecraft.world.entity.Entity entity = level.getEntity(this.targetEntityId);
                if (entity instanceof LivingEntity living && living.getUUID().equals(this.targetId)) {
                    return living;
                }
            }
            return null;
        }
    }

    private static final class BindRecord {
        private final UUID casterId;
        private final long startedGameTime;
        private final long endGameTime;
        private final boolean crossed;

        private BindRecord(UUID casterId, long startedGameTime, long endGameTime, boolean crossed) {
            this.casterId = casterId;
            this.startedGameTime = startedGameTime;
            this.endGameTime = endGameTime;
            this.crossed = crossed;
        }

        private boolean alive(long now) {
            return now < this.endGameTime;
        }
    }

    private record ActionKey(UUID casterId, UUID actionId, UUID targetId) {
    }

    private static final class BranchMark {
        private Stage stage;
        private int branches;
        private long expireGameTime;

        private BranchMark(Stage stage, int branches, long expireGameTime) {
            this.stage = stage;
            this.branches = branches;
            this.expireGameTime = expireGameTime;
        }
    }

    private static final class MovementTrack {
        private net.minecraft.world.level.Level level;
        private Vec3 lastPosition = Vec3.ZERO;
        private UUID casterId = new UUID(0L, 0L);
        private int pricedBranches = 1;
        private boolean bud;
        private boolean closing;
        private double pendingDamage;
        private double settledDamage;
        private double capDamage;
        private boolean capReady;
        private long nextSettle;
    }

    private static final class BleedRecord {
        private final UUID casterId;
        private final float amount;
        private int level;
        private int totalJumps;
        private int settledJumps;
        private int pulse;
        private boolean finishing;
        private long nextTick;

        private BleedRecord(UUID casterId, int level, int totalJumps, int settledJumps, long nextTick, float amount) {
            this.casterId = casterId;
            this.level = level;
            this.totalJumps = totalJumps;
            this.settledJumps = settledJumps;
            this.nextTick = nextTick;
            this.amount = amount;
        }
    }

    private record VisualKey(UUID casterId, UUID targetId) {
    }

    private static final class VisualState {
        private final int branches;
        private final boolean bud;
        private final boolean bound;
        private final boolean blooming;
        private boolean woundVisible;
        private int bleedPulse;
        private int bleedLevel;
        private boolean bleedFinishing;
        private long revision;

        private VisualState(int branches, boolean bud, boolean bound, boolean blooming, boolean woundVisible,
                            int bleedPulse, int bleedLevel, boolean bleedFinishing, long revision) {
            this.branches = branches;
            this.bud = bud;
            this.bound = bound;
            this.blooming = blooming;
            this.woundVisible = woundVisible;
            this.bleedPulse = bleedPulse;
            this.bleedLevel = bleedLevel;
            this.bleedFinishing = bleedFinishing;
            this.revision = revision;
        }

        private boolean same(VisualState other) {
            return other != null && this.branches == other.branches && this.bud == other.bud
                    && this.bound == other.bound && this.blooming == other.blooming
                    && this.woundVisible == other.woundVisible && this.bleedPulse == other.bleedPulse
                    && this.bleedLevel == other.bleedLevel && this.bleedFinishing == other.bleedFinishing;
        }
    }

    private static final class PublishedLitter {
        private final UUID fragmentId;
        private final int revision;
        private final UUID ownerId;
        private final int lowInclusive;
        private final int highExclusive;
        private final long expireGameTime;
        private final String dimensionId;
        private final double anchorX;
        private final double anchorY;
        private final double anchorZ;

        private PublishedLitter(GroundFragmentView view) {
            this.fragmentId = view.fragmentId();
            this.revision = view.revision();
            this.ownerId = view.ownerId();
            this.lowInclusive = view.lowInclusive();
            this.highExclusive = view.highExclusive();
            this.expireGameTime = view.expireGameTime();
            this.dimensionId = view.dimensionId();
            this.anchorX = view.coordX();
            this.anchorY = view.coordY();
            this.anchorZ = view.coordZ();
        }

        private boolean sameView(PublishedLitter other) {
            return other != null && this.revision == other.revision && this.lowInclusive == other.lowInclusive
                    && this.highExclusive == other.highExclusive && this.expireGameTime == other.expireGameTime
                    && this.dimensionId.equals(other.dimensionId) && this.anchorX == other.anchorX
                    && this.anchorY == other.anchorY && this.anchorZ == other.anchorZ;
        }

        private VineMarkLitterPacket packet() {
            return new VineMarkLitterPacket(true, this.fragmentId, this.revision, this.ownerId, this.lowInclusive,
                    this.highExclusive, this.expireGameTime, this.dimensionId, this.anchorX, this.anchorY,
                    this.anchorZ, 0.0f);
        }
    }
}
