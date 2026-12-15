package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.network.PeachZhuozhuoVisualPacket;
import com.bslx.XueXiMod.status.wood.resource.CreateResult;
import com.bslx.XueXiMod.status.wood.resource.FlowerKind;
import com.bslx.XueXiMod.status.wood.resource.FragmentHandle;
import com.bslx.XueXiMod.status.wood.resource.GroundConsumeReceipt;
import com.bslx.XueXiMod.status.wood.resource.GroundFragmentView;
import com.bslx.XueXiMod.status.wood.resource.GroundLotSpec;
import com.bslx.XueXiMod.status.wood.resource.GroundPieceTake;
import com.bslx.XueXiMod.status.wood.resource.ProductionTicket;
import com.bslx.XueXiMod.status.wood.resource.RemoveResult;
import com.bslx.XueXiMod.status.wood.resource.ResourceOrigin;
import com.bslx.XueXiMod.status.wood.resource.SplitResult;
import com.bslx.XueXiMod.status.wood.resource.WoodLimits;
import com.bslx.XueXiMod.status.wood.resource.WoodResourceService;
import com.bslx.XueXiMod.status.wood.spectrum.FlowerSpectrumKind;
import com.bslx.XueXiMod.status.WetnessReactionService;
import com.bslx.XueXiMod.status.wood.vine.VineMarkDamage;
import com.bslx.XueXiMod.shu.technique.release.firecast.DamagePermission;
import com.bslx.XueXiMod.shu.technique.release.relations.HarmPolicy;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 通用花谱的枝印、含苞和桃花绽放。
 * 显式插枝术式不进入这里；蓄薇控制保护仍由原入口判断。
 */
@Mod.EventBusSubscriber(modid = com.bslx.XueXiMod.XueXiMod.MOD_ID)
public final class PeachBranchRuntime {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int ACTION_RETENTION_TICKS = 1200;
    private static final Map<MarkKey, BranchGroup> GROUPS = new HashMap<>();
    private static final Map<MarkKey, Long> STUBS = new HashMap<>();
    private static final Map<ActionKey, Boolean> SETTLED = new LinkedHashMap<>();
    private static final Map<ActionKey, Integer> SETTLED_AT = new HashMap<>();
    private static final Map<UUID, String> HISTORY = new HashMap<>();
    private static final Map<UUID, PublishedLot> PUBLISHED = new LinkedHashMap<>();
    private static final Map<UUID, List<PendingBloom>> PENDING = new LinkedHashMap<>();
    private static final ThreadLocal<ReleaseToken> ARMED = new ThreadLocal<>();
    private static long nextRound = 1L;
    private static boolean restored;

    private PeachBranchRuntime() {
    }

    public static void arm(ServerPlayer caster, LivingEntity target) {
        if (!PeachAttackGuard.allowsStoredRelease()) {
            ARMED.remove();
            return;
        }
        ARMED.set(prepareRelease(caster, target));
    }

    public static void disarm() {
        ARMED.remove();
    }

    public static boolean armedRelease() {
        return ARMED.get() != null;
    }

    public static ReleaseToken takeArmed() {
        ReleaseToken token = ARMED.get();
        ARMED.remove();
        return token;
    }

    public static boolean canRelease(ServerPlayer caster, LivingEntity target) {
        BranchGroup group = liveGroup(caster, target);
        return group != null && group.bud && !group.spent && peachCount(group) > 0;
    }

    public static boolean claimsGeneralHit(ServerPlayer caster, LivingEntity target) {
        return liveGroup(caster, target) != null;
    }

    public static boolean openForJoin(ServerPlayer caster, LivingEntity target) {
        BranchGroup group = liveGroup(caster, target);
        return group != null && !group.bud && !group.spent;
    }

    public static boolean blocksReplant(ServerPlayer caster, LivingEntity target) {
        if (caster == null || target == null || target.level() == null) {
            return false;
        }
        return stubbed(markKey(caster, target), target.level().getGameTime());
    }

    public static ReleaseToken prepareRelease(ServerPlayer caster, LivingEntity target) {
        if (!canRelease(caster, target)) {
            return null;
        }
        MarkKey key = markKey(caster, target);
        BranchGroup group = GROUPS.get(key);
        return group == null ? null : new ReleaseToken(key, group);
    }

    public static void release(ServerPlayer caster, LivingEntity target, UUID actionId) {
        releasePrepared(caster, target, actionId, prepareRelease(caster, target));
    }

    public static void releasePrepared(ServerPlayer caster, LivingEntity target, UUID actionId, ReleaseToken token) {
        if (caster == null || target == null || target.level() == null || actionId == null
                || token == null || token.group == null || token.group.spent || !token.group.bud) {
            return;
        }
        if (!token.key.casterId.equals(caster.getUUID()) || !token.key.targetId.equals(target.getUUID())) {
            return;
        }
        int serverTick = caster.getServer() == null ? 0 : caster.getServer().getTickCount();
        ActionKey action = new ActionKey(caster.getUUID(), actionId, target.getUUID(), token.key.dimensionId);
        if (!rememberAction(action, serverTick)) {
            return;
        }
        BranchGroup current = GROUPS.get(token.key);
        if (current != null && current != token.group) {
            return;
        }
        token.group.spent = true;
        GROUPS.remove(token.key);
        bloom(caster, target, actionId, token.key, token.group, target.level().getGameTime());
    }

    public static void offer(ServerPlayer caster, LivingEntity target, UUID actionId,
                             FlowerSpectrumKind spectrum, boolean explicitSpectrum) {
        if (caster == null || target == null || target.level() == null || actionId == null
                || spectrum == null || explicitSpectrum || !target.isAlive() || immune(target)
                || !DamagePermission.allows(caster, target) || HarmPolicy.denies(caster, target)) {
            return;
        }
        long now = target.level().getGameTime();
        MarkKey key = markKey(caster, target);
        BranchGroup existing = live(key, now, caster.getServer());
        if (spectrum == FlowerSpectrumKind.ROSE
                && (existing == null || existing.bud
                || com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.residualProtected(target)
                || com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.controlImmune(target))) {
            return;
        }
        int serverTick = caster.getServer() == null ? 0 : caster.getServer().getTickCount();
        if (!rememberAction(new ActionKey(caster.getUUID(), actionId, target.getUUID(), key.dimensionId), serverTick)) {
            return;
        }
        BranchGroup group = live(key, now, caster.getServer());
        if (group != null && group.bud) {
            group.spent = true;
            GROUPS.remove(key);
            bloom(caster, target, actionId, key, group, now);
            return;
        }
        if (stubbed(key, now) || (group != null && group.spent)) {
            return;
        }
        int life = spectrum == FlowerSpectrumKind.PEACH
                ? PeachZhuozhuoBalance.branchLife()
                : com.bslx.XueXiMod.status.wood.vine.VineMarkBalance.branchLifetimeTicks();
        boolean ripe = WetnessReactionService.acceptsReaction(target);
        if (ripe) {
            life += WetnessReactionService.WOOD_BONUS_TICKS;
        }
        if (group == null) {
            String order = openOrder(target.getUUID());
            String point = PeachPointOrder.step(order, 0, PeachPointOrder.standardParts());
            if (point == null) {
                return;
            }
            BranchGroup planted = new BranchGroup(nextRound(), spectrum, now + life, order, point);
            GROUPS.put(key, planted);
            if (ripe) {
                WetnessReactionService.noteWood(target);
            }
            show(caster, target, key, planted, 1);
            return;
        }
        if (group.branches >= 3) {
            return;
        }
        String nextPoint = PeachPointOrder.step(group.order(), group.branches, PeachPointOrder.standardParts());
        if (nextPoint == null) {
            return;
        }
        group.append(nextPoint);
        group.kinds.add(spectrum);
        group.branches = group.kinds.size();
        group.expireGameTime = Math.max(group.expireGameTime, now + life);
        if (group.branches >= 3) {
            group.bud = true;
            group.budGameTime = now;
            int budLife = peachCount(group) > 0 ? PeachZhuozhuoBalance.branchLife() : life;
            group.expireGameTime = Math.max(group.expireGameTime, now + budLife);
        }
        if (ripe) {
            WetnessReactionService.noteWood(target);
        }
        show(caster, target, key, group, group.branches);
    }

    /** 岁岁枯荣只读本人已有的桃枝或含苞，不刷新寿命，也不提前引动。 */
    public static boolean marked(ServerPlayer caster, LivingEntity target) {
        BranchGroup group = liveGroup(caster, target);
        return group != null && peachCount(group) > 0;
    }

    /** 当前本人目标上仍存活的桃花枝数。含苞也算，已催花或到期为 0。 */
    public static int livePeachCount(ServerPlayer caster, LivingEntity target) {
        BranchGroup group = liveGroup(caster, target);
        return group == null ? 0 : peachCount(group);
    }

    /** 死亡清理前只数本人仍有效且未成苞的桃枝。混种中的其他花谱不计。 */
    public static int unbuddedPeachCountAtDeath(ServerPlayer caster, LivingEntity target) {
        BranchGroup group = liveGroup(caster, target);
        if (group == null || group.bud) {
            return 0;
        }
        int branches = peachCount(group);
        return branches >= 1 && branches <= 2 ? branches : 0;
    }

    /** 把这次盛放与本人仍存活的枝苞合并。原枝印不再留给下一次普通催花。 */
    public static void settleWithKurong(ServerPlayer caster, LivingEntity target) {
        BranchGroup group = liveGroup(caster, target);
        if (group == null || peachCount(group) <= 0 || target.level() == null) {
            return;
        }
        MarkKey key = markKey(caster, target);
        group.spent = true;
        GROUPS.remove(key);
        long now = target.level().getGameTime();
        STUBS.put(key, now + PeachZhuozhuoBalance.stubLife());
        remember(caster.getUUID(), group.joined());
        sendOrChunk(target, caster, group.packet(target, key, 0), target.position());
    }

    public static void afterConsume(ServerPlayer actor, Optional<GroundConsumeReceipt> receipt) {
        if (actor == null || receipt == null || receipt.isEmpty()) {
            return;
        }
        List<PeachZhuozhuoVisualPacket.LotFact> changes = new ArrayList<>();
        for (GroundPieceTake take : receipt.get().pieces()) {
            if (take == null || take.flower() != FlowerKind.PEACH) {
                continue;
            }
            PublishedLot known = PUBLISHED.get(take.fragmentId());
            if (known == null) {
                continue;
            }
            if (take.exhaustsFragment()) {
                changes.add(known.absent(Math.max(known.revision + 1, take.nextRevision()),
                        PeachZhuozhuoVisualPacket.REASON_CONSUME));
                PUBLISHED.remove(take.fragmentId());
                forgetVisual(actor.getServer(), take.fragmentId());
            } else {
                GroundFragmentView view = WoodResourceService.viewFragment(actor.getServer(), take.fragmentId());
                if (view == null || view.flower() != FlowerKind.PEACH || view.length() <= 0) {
                    changes.add(known.absent(Math.max(known.revision + 1, take.nextRevision()),
                            PeachZhuozhuoVisualPacket.REASON_CONSUME));
                    PUBLISHED.remove(take.fragmentId());
                    forgetVisual(actor.getServer(), take.fragmentId());
                } else {
                    copyView(known, view);
                    changes.add(known.present(PeachZhuozhuoVisualPacket.REASON_UPDATE, true));
                }
            }
        }
        sendLots(actor.getServer(), actor, changes);
    }

    public record PublishedVisual(int lotIndex, UUID rootId, Vec3 normal, double halfAcross, double halfAlong) {
    }

    public static PublishedVisual visual(UUID fragmentId) {
        PublishedLot lot = fragmentId == null ? null : PUBLISHED.get(fragmentId);
        if (lot == null) {
            return null;
        }
        return new PublishedVisual(lot.lotIndex, lot.rootId, new Vec3(lot.normalX, lot.normalY, lot.normalZ),
                lot.halfX, lot.halfZ);
    }

    public static void afterRestore(ServerPlayer actor, UUID fragmentId, int units, boolean restored) {
        if (!restored || actor == null || fragmentId == null || units <= 0) {
            return;
        }
        PublishedLot known = PUBLISHED.get(fragmentId);
        GroundFragmentView view = WoodResourceService.viewFragment(actor.getServer(), fragmentId);
        if (known == null || view == null || view.flower() != FlowerKind.PEACH) {
            return;
        }
        copyView(known, view);
        sendLots(actor.getServer(), actor, List.of(known.present(PeachZhuozhuoVisualPacket.REASON_RESTORE, true)));
    }

    public static void afterDiscard(ServerPlayer actor, FragmentHandle fragment, RemoveResult result) {
        if (actor == null || fragment == null || result == null || !result.accepted()) {
            return;
        }
        PublishedLot known = PUBLISHED.remove(fragment.fragmentId());
        forgetVisual(actor.getServer(), fragment.fragmentId());
        if (known == null) {
            return;
        }
        sendLots(actor.getServer(), actor, List.of(known.absent(known.revision + 1,
                PeachZhuozhuoVisualPacket.REASON_CLEAR)));
    }

    public static void afterSplit(ServerPlayer actor, SplitResult result) {
        if (actor == null || result == null || !result.accepted() || result.kept() == null) {
            return;
        }
        List<PeachZhuozhuoVisualPacket.LotFact> changes = new ArrayList<>();
        refresh(actor, result.kept(), changes);
        if (result.created() != null) {
            refresh(actor, result.created(), changes);
        }
        sendLots(actor.getServer(), actor, changes);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer() == null) {
            return;
        }
        ensureRestored(event.getServer());
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            PeachZhuozhuoState.tick(player);
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            refreshBudWetness(level);
            prune(event.getServer(), level.dimension().location().toString(), level.getGameTime());
        }
        pruneActions(event.getServer().getTickCount());
        PeachSnapBlossom.prune();
        flushPending();
        sweepPublished(event.getServer());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() != null) {
            PeachSnapBlossom.beforeDeathClear(event.getEntity());
            clear(event.getEntity().getServer(), event.getEntity().getUUID(), true);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clear(event.getEntity().getServer(), event.getEntity().getUUID(), true);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer watcher)) {
            return;
        }
        Entity target = event.getTarget();
        if (target == null || !(target.level() instanceof ServerLevel level)) {
            return;
        }
        if (target instanceof ServerPlayer caster) {
            PeachZhuozhuoState.resend(caster, watcher);
        }
        String dimensionId = level.dimension().location().toString();
        long now = level.getGameTime();
        for (Map.Entry<MarkKey, BranchGroup> entry : GROUPS.entrySet()) {
            if (!entry.getKey().targetId.equals(target.getUUID()) || !entry.getKey().dimensionId.equals(dimensionId)
                    || now >= entry.getValue().expireGameTime || entry.getValue().spent) {
                continue;
            }
            boolean wet = entry.getValue().bud && target instanceof LivingEntity living
                    && WetnessReactionService.acceptsReaction(living);
            PeachZhuozhuoVisualPacket.sendTo(watcher, entry.getValue().packet(target, entry.getKey(),
                    entry.getValue().branches, wet));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            resendViewer(player);
            PeachCastRuntime.resendGathered(player);
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clear(player.getServer(), player.getUUID(), false);
            resendViewer(player);
            PeachCastRuntime.resendGathered(player);
        }
    }

    @SubscribeEvent
    public static void onWatchChunk(ChunkWatchEvent.Watch event) {
        if (event.getPlayer() == null || event.getLevel() == null || event.getPos() == null) {
            return;
        }
        ensureRestored(event.getLevel().getServer());
        resendLots(event.getPlayer(), event.getLevel().dimension().location().toString(), event.getPos());
    }

    @SubscribeEvent
    public static void onUnwatchChunk(ChunkWatchEvent.UnWatch event) {
        if (event.getPlayer() == null || event.getLevel() == null || event.getPos() == null) {
            return;
        }
        String dimensionId = event.getLevel().dimension().location().toString();
        List<PeachZhuozhuoVisualPacket.LotFact> absent = new ArrayList<>();
        for (PublishedLot lot : PUBLISHED.values()) {
            ChunkPos chunk = new ChunkPos(BlockPos.containing(lot.coordX, lot.coordY, lot.coordZ));
            if (dimensionId.equals(lot.dimensionId) && event.getPos().equals(chunk)) {
                absent.add(lot.hidden());
            }
        }
        if (absent.isEmpty()) {
            PeachZhuozhuoVisualPacket.sendTo(event.getPlayer(),
                    PeachZhuozhuoVisualPacket.lots(null, dimensionId, List.of()));
            return;
        }
        for (int offset = 0; offset < absent.size(); offset += PeachZhuozhuoVisualPacket.LOT_LIMIT) {
            PeachZhuozhuoVisualPacket.sendTo(event.getPlayer(), PeachZhuozhuoVisualPacket.lots(null, dimensionId,
                    absent.subList(offset, Math.min(absent.size(), offset + PeachZhuozhuoVisualPacket.LOT_LIMIT))));
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        ensureRestored(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PeachSnapBlossom.reset();
        GROUPS.clear();
        STUBS.clear();
        SETTLED.clear();
        SETTLED_AT.clear();
        HISTORY.clear();
        PUBLISHED.clear();
        PENDING.clear();
        ARMED.remove();
        nextRound = 1L;
        restored = false;
        PeachZhuozhuoVisualPacket.clearSession();
    }

    private static void ensureRestored(MinecraftServer server) {
        if (restored || server == null) {
            return;
        }
        restored = true;
        List<GroundFragmentView> living = WoodResourceService.livingFragments(server, FlowerKind.PEACH);
        if (living == null) {
            restored = false;
            return;
        }
        PeachZhuozhuoLotMemory memory = PeachZhuozhuoLotMemory.get(server);
        Set<UUID> alive = new java.util.LinkedHashSet<>();
        for (GroundFragmentView view : living) {
            if (view == null || view.fragmentId() == null) {
                continue;
            }
            ServerLevel level = findLevel(server, view.dimensionId());
            if (level != null && view.expireGameTime() > 0L && level.getGameTime() >= view.expireGameTime()) {
                continue;
            }
            alive.add(view.fragmentId());
            if (PUBLISHED.containsKey(view.fragmentId())) {
                continue;
            }
            PeachZhuozhuoLotMemory.Mark mark = memory.mark(view.fragmentId());
            Vec3 normal = mark == null
                    ? new Vec3(0.0d, 1.0d, 0.0d)
                    : new Vec3(mark.normalX(), mark.normalY(), mark.normalZ());
            int lotIndex = mark == null ? 0 : mark.lotIndex();
            PublishedLot lot = new PublishedLot(view.ownerId(), view.fragmentId(), view.revision(), view.length(),
                    view.effectiveUnits(), view.petalPieces(), view.remainingPotential(), view.expireGameTime(),
                    view.dimensionId(), new Vec3(view.coordX(), view.coordY(), view.coordZ()), normal, lotIndex,
                    view.lowInclusive(), view.highExclusive(), view.rootId());
            lot.halfX = mark == null ? 0.0d : mark.halfX();
            lot.halfZ = mark == null ? 0.0d : mark.halfZ();
            PUBLISHED.put(lot.fragmentId, lot);
            if (mark == null) {
                rememberVisual(server, lot);
            }
        }
        memory.retain(alive);
    }

    private static void rememberVisual(MinecraftServer server, PublishedLot lot) {
        if (server == null || lot == null) {
            return;
        }
        PeachZhuozhuoLotMemory.get(server).remember(lot.fragmentId, lot.lotIndex, lot.halfX, lot.halfZ,
                lot.normalX, lot.normalY, lot.normalZ);
    }

    private static void forgetVisual(MinecraftServer server, UUID fragmentId) {
        if (server == null || fragmentId == null) {
            return;
        }
        PeachZhuozhuoLotMemory.get(server).forget(fragmentId);
    }

    private static PublishedLot siblingSupport(UUID rootId) {
        if (rootId == null) {
            return null;
        }
        for (PublishedLot lot : PUBLISHED.values()) {
            if (rootId.equals(lot.rootId)) {
                return lot;
            }
        }
        return null;
    }

    private static void bloom(ServerPlayer caster, LivingEntity target, UUID actionId, MarkKey key,
                              BranchGroup group, long now) {
        int peachBranches = peachCount(group);
        if (peachBranches <= 0) {
            handoffRose(caster, target, group);
        remember(caster.getUUID(), group.joined());
            sendOrChunk(target, caster, group.packet(target, key, 0), target.position());
            return;
        }
        boolean ripe = WetnessReactionService.acceptsReaction(target);
        long age = Math.max(0L, now - group.budGameTime);
        int tier = ripe ? 2 : age >= 60L ? 2 : age >= 30L ? 1 : 0;
        if (ripe) {
            WetnessReactionService.noteWood(target);
        }
        double pure = PeachZhuozhuoBalance.bloomDamage() + tier * PeachZhuozhuoBalance.chargeDamage();
        double share = peachBranches >= 3 ? 1.0d : peachBranches == 2 ? 0.6d : 0.4d;
        float damage = (float) (pure * share);
        if (damage > 0.0f && target.level() instanceof ServerLevel level) {
            AABB area = target.getBoundingBox().inflate(PeachZhuozhuoBalance.bloomRadius());
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, area,
                    candidate -> DamagePermission.allows(caster, candidate)
                            && !HarmPolicy.denies(caster, candidate) && !immune(candidate))) {
                VineMarkDamage.peach(victim, caster.getUUID(), damage);
            }
        }
        remember(caster.getUUID(), group.joined());
        STUBS.put(key, now + PeachZhuozhuoBalance.stubLife());
        if (!(target.level() instanceof ServerLevel bloomLevel)) {
            return;
        }
        int lots = peachBranches >= 3 ? 4 : peachBranches == 2 ? 2 : 1;
        handoffRose(caster, target, group);
        PendingBloom pending = new PendingBloom(caster, target.getId(), target.getUUID(), key, group.roundId,
                group.joined(), group.facts(), 4 + tier, bloomLevel,
                supports(bloomLevel, caster.getUUID(), target.getUUID(), group.roundId, target.position(), lots));
        PENDING.computeIfAbsent(actionId, ignored -> new ArrayList<>()).add(pending);
    }

    /**
     * 同轮已经写入的蔷薇枝，只在这一次消耗时按蔷薇自己的完整绽放交接一次。
     * 桃花蓄势不改变它的伤害、落英或流血。纯蔷薇仍走原入口，不经过这里。
     */
    private static void handoffRose(ServerPlayer caster, LivingEntity target, BranchGroup group) {
        if (group == null || caster == null || target == null || !target.isAlive()) {
            return;
        }
        int roses = 0;
        for (FlowerSpectrumKind kind : group.kinds) {
            if (kind == FlowerSpectrumKind.ROSE) {
                roses++;
            }
        }
        if (roses <= 0) {
            return;
        }
        float amount = com.bslx.XueXiMod.status.wood.vine.VineMarkBalance.bloomFlatDamage();
        if (amount > 0.0f) {
            VineMarkDamage.pierce(target, caster.getUUID(), amount);
        }
        long now = target.level().getGameTime();
        com.bslx.XueXiMod.status.wood.vine.VineMarkRuntime.deliverEstablishedRose(caster, target, now);
    }

    private static List<Support> supports(ServerLevel level, UUID owner, UUID target, long roundId, Vec3 origin,
                                         int lots) {
        List<Support> spots = new ArrayList<>();
        if (origin == null || lots <= 0) {
            return spots;
        }
        double[] occupiedX = new double[PUBLISHED.size()];
        double[] occupiedZ = new double[PUBLISHED.size()];
        int occupied = 0;
        for (PublishedLot lot : PUBLISHED.values()) {
            if (lot.dimensionId.equals(level.dimension().location().toString())
                    && level.getGameTime() < lot.expireGameTime) {
                occupiedX[occupied] = lot.coordX;
                occupiedZ[occupied] = lot.coordZ;
                occupied++;
            }
        }
        double[] anchors = PeachLandingLayout.anchors(owner, target, roundId, origin.x, origin.z, lots,
                java.util.Arrays.copyOf(occupiedX, occupied), java.util.Arrays.copyOf(occupiedZ, occupied));
        for (int index = 0; index < lots; index++) {
            spots.add(landing(level, new Vec3(anchors[index * 2], origin.y, anchors[index * 2 + 1]), origin));
        }
        return spots;
    }

    private static void flushPending() {
        if (PENDING.isEmpty()) {
            return;
        }
        Map<UUID, List<PendingBloom>> waves = new LinkedHashMap<>(PENDING);
        PENDING.clear();
        for (List<PendingBloom> wave : waves.values()) {
            publishWave(wave);
        }
    }

    private static void publishWave(List<PendingBloom> wave) {
        if (wave == null || wave.isEmpty()) {
            return;
        }
        int totalLots = 0;
        for (PendingBloom bloom : wave) {
            totalLots += bloom.supports.size();
        }
        if (totalLots <= 0) {
            return;
        }
        PendingBloom first = wave.get(0);
        ProductionTicket ticket = WoodResourceService.beginProduction(first.caster, ResourceOrigin.NORMAL_BLOOM);
        if (ticket == null) {
            LOGGER.warn("桃花落英未入账：无法开票");
            clearWave(wave);
            return;
        }
        int nominal = WoodLimits.UNITS_PER_DEGREE / 4;
        int budget = (int) Math.min(WoodLimits.BATCH_POTENTIAL, (long) nominal * totalLots);
        int base = budget / totalLots;
        int extra = budget - base * totalLots;
        List<GroundLotSpec> specs = new ArrayList<>();
        int cursor = 0;
        for (PendingBloom bloom : wave) {
            for (Support support : bloom.supports) {
                int potential = base + (cursor < extra ? 1 : 0);
                cursor++;
                specs.add(new GroundLotSpec(FlowerKind.PEACH, 1, potential, PeachZhuozhuoBalance.fallenLife(),
                        bloom.level.dimension(), support.position, bloom.pieces));
            }
        }
        CreateResult result = WoodResourceService.publish(ticket, specs);
        if (!result.accepted() || result.fragments().size() != specs.size()) {
            LOGGER.warn("桃花落英未入账：{}", result.reject());
            clearWave(wave);
            return;
        }
        int fragmentCursor = 0;
        for (PendingBloom bloom : wave) {
            List<PeachZhuozhuoVisualPacket.LotFact> facts = new ArrayList<>();
            int lotIndex = 0;
            for (Support support : bloom.supports) {
                FragmentHandle handle = result.fragments().get(fragmentCursor++);
                GroundFragmentView view = WoodResourceService.viewFragment(
                        bloom.caster.getServer(), handle.fragmentId());
                PublishedLot published = publishedFrom(bloom, handle, view, support, lotIndex);
                lotIndex++;
                PUBLISHED.put(published.fragmentId, published);
                facts.add(published.present(PeachZhuozhuoVisualPacket.REASON_PUBLISH, false));
            }
            Entity target = bloom.level.getEntity(bloom.targetId);
            PeachZhuozhuoVisualPacket packet = PeachZhuozhuoVisualPacket.bloom(bloom.caster.getUUID(),
                    bloom.targetEntityId, bloom.targetId, bloom.key.dimensionId, bloom.roundId, bloom.points,
                    bloom.branches, facts);
            sendBloom(target, bloom.caster, packet, bloom.supports);
        }
    }

    private static PublishedLot publishedFrom(PendingBloom bloom, FragmentHandle handle, GroundFragmentView view,
                                             Support support, int lotIndex) {
        Vec3 spot = support.position;
        PublishedLot published;
        if (view == null) {
            published = new PublishedLot(bloom.caster.getUUID(), handle.fragmentId(), handle.revision(), 1, 1,
                    bloom.pieces, 0, bloom.level.getGameTime() + PeachZhuozhuoBalance.fallenLife(),
                    bloom.key.dimensionId, spot, support.normal, lotIndex, 0, 1, handle.fragmentId());
        } else {
            published = new PublishedLot(view.ownerId(), view.fragmentId(), view.revision(), view.length(),
                    view.effectiveUnits(), view.petalPieces(), view.remainingPotential(), view.expireGameTime(),
                    view.dimensionId(), new Vec3(view.coordX(), view.coordY(), view.coordZ()), support.normal, lotIndex,
                    view.lowInclusive(), view.highExclusive(), view.rootId());
        }
        published.halfX = support.halfX();
        published.halfZ = support.halfZ();
        rememberVisual(bloom.caster.getServer(), published);
        return published;
    }

    private static void clearWave(List<PendingBloom> wave) {
        for (PendingBloom bloom : wave) {
            Entity target = bloom.level.getEntity(bloom.targetId);
            PeachZhuozhuoVisualPacket packet = PeachZhuozhuoVisualPacket.group(bloom.caster.getUUID(),
                    bloom.targetEntityId, bloom.targetId, bloom.key.dimensionId, bloom.roundId, 0, 0L, "",
                    List.of());
            sendOrChunk(target, bloom.caster, packet, bloom.supports.isEmpty() ? Vec3.ZERO : bloom.supports.get(0).position);
        }
    }

    /**
     * 沿锚点水平位置向下找真实碰撞顶面。组合体只取锚点所在的那一块，
     * 不用整个 VoxelShape 的最高点。四格内没有承托时贴目标脚下。
     */
    private static Support landing(ServerLevel level, Vec3 wanted, Vec3 fallback) {
        BlockPos column = BlockPos.containing(wanted.x, wanted.y, wanted.z);
        for (int drop = 0; drop <= 4; drop++) {
            BlockPos floor = column.below(drop);
            if (!level.hasChunkAt(floor)) {
                break;
            }
            Support support = supportAt(level, floor, wanted.x, wanted.z);
            if (support != null) {
                return support;
            }
        }
        BlockPos feet = BlockPos.containing(fallback);
        return new Support(new Vec3(fallback.x, feet.getY(), fallback.z), new Vec3(0.0d, 1.0d, 0.0d), 0.0d, 0.0d);
    }

    private static Support supportAt(ServerLevel level, BlockPos floor, double anchorX, double anchorZ) {
        BlockState state = level.getBlockState(floor);
        VoxelShape shape = state.getCollisionShape(level, floor);
        if (shape.isEmpty()) {
            return null;
        }
        double localX = anchorX - floor.getX();
        double localZ = anchorZ - floor.getZ();
        final double[] found = {Double.NEGATIVE_INFINITY, 0.0d, 0.0d};
        shape.forAllBoxes((lowerX, lowerY, lowerZ, upperX, upperY, upperZ) -> {
            if (localX >= lowerX - 1.0E-6d && localX <= upperX + 1.0E-6d
                    && localZ >= lowerZ - 1.0E-6d && localZ <= upperZ + 1.0E-6d) {
                if (upperY > found[0] + 1.0E-6d) {
                    found[0] = upperY;
                    found[1] = Math.max(0.0d, Math.min(localX - lowerX, upperX - localX));
                    found[2] = Math.max(0.0d, Math.min(localZ - lowerZ, upperZ - localZ));
                }
            }
        });
        if (found[0] == Double.NEGATIVE_INFINITY) {
            return null;
        }
        double top = found[0];
        double[] half = widenedHalf(level, floor, anchorX, anchorZ, top);
        return new Support(new Vec3(anchorX, floor.getY() + top + 0.01d, anchorZ),
                new Vec3(0.0d, 1.0d, 0.0d), half[0], half[1]);
    }

    private static double[] widenedHalf(ServerLevel level, BlockPos floor, double anchorX, double anchorZ,
                                       double top) {
        PeachLandingLayout.Span self = spanAt(level, floor, anchorX, anchorZ, top);
        if (self == null) {
            return new double[] {0.0d, 0.0d};
        }
        return PeachLandingLayout.safeHalf(anchorX, anchorZ, self,
                neighborSpan(level, floor.relative(Direction.EAST), floor.getX() + 1.0d + 1.0E-3d,
                        clampBlock(anchorZ, floor.getZ()), top),
                neighborSpan(level, floor.relative(Direction.WEST), floor.getX() - 1.0E-3d,
                        clampBlock(anchorZ, floor.getZ()), top),
                neighborSpan(level, floor.relative(Direction.SOUTH), clampBlock(anchorX, floor.getX()),
                        floor.getZ() + 1.0d + 1.0E-3d, top),
                neighborSpan(level, floor.relative(Direction.NORTH), clampBlock(anchorX, floor.getX()),
                        floor.getZ() - 1.0E-3d, top));
    }

    private static PeachLandingLayout.Span neighborSpan(ServerLevel level, BlockPos floor, double anchorX,
                                                       double anchorZ, double top) {
        if (!level.hasChunkAt(floor)) {
            return null;
        }
        return spanAt(level, floor, anchorX, anchorZ, top);
    }

    private static double clampBlock(double value, int block) {
        return Math.max(block + 1.0E-3d, Math.min(block + 1.0d - 1.0E-3d, value));
    }

    private static PeachLandingLayout.Span spanAt(ServerLevel level, BlockPos floor, double anchorX, double anchorZ,
                                                 double expectedTop) {
        BlockState state = level.getBlockState(floor);
        VoxelShape shape = state.getCollisionShape(level, floor);
        if (shape.isEmpty()) {
            return null;
        }
        double localX = anchorX - floor.getX();
        double localZ = anchorZ - floor.getZ();
        final double[] found = {Double.NEGATIVE_INFINITY, 0.0d, 0.0d, 0.0d, 0.0d};
        shape.forAllBoxes((lowerX, lowerY, lowerZ, upperX, upperY, upperZ) -> {
            boolean covered = localX >= lowerX - 1.0E-6d && localX <= upperX + 1.0E-6d
                    && localZ >= lowerZ - 1.0E-6d && localZ <= upperZ + 1.0E-6d;
            if (covered && upperY > found[0] + 1.0E-6d) {
                found[0] = upperY;
                found[1] = floor.getX() + lowerX;
                found[2] = floor.getX() + upperX;
                found[3] = floor.getZ() + lowerZ;
                found[4] = floor.getZ() + upperZ;
            }
        });
        if (found[0] == Double.NEGATIVE_INFINITY || Math.abs(found[0] - expectedTop) > 0.02d) {
            return null;
        }
        return new PeachLandingLayout.Span(found[1], found[2], found[3], found[4], found[0]);
    }

    /** 锚点水平位置所在的那一块碰撞顶面。组合盒不取整个形状的最高点。 */
    static Vec3 surfaceAt(ServerLevel level, BlockPos floor, double anchorX, double anchorZ) {
        Support support = supportAt(level, floor, anchorX, anchorZ);
        return support == null ? null : support.position;
    }

    /** 新入账且尚未登记的桃花片段只登记一次，避免重复显示。 */
    public static void syncPublished(ServerPlayer actor, List<com.bslx.XueXiMod.status.wood.resource.FragmentHandle> handles) {
        if (actor == null || handles == null || handles.isEmpty()) {
            return;
        }
        List<PeachZhuozhuoVisualPacket.LotFact> changes = new ArrayList<>();
        for (com.bslx.XueXiMod.status.wood.resource.FragmentHandle handle : handles) {
            if (handle == null || handle.fragmentId() == null || PUBLISHED.containsKey(handle.fragmentId())) {
                continue;
            }
            refresh(actor, handle, changes);
        }
        sendLots(actor.getServer(), actor, changes);
    }

    /** 同一目标只在首次命中抽一套，之后三次命中都读这份组合。 */
    private static String openOrder(UUID targetId) {
        String previous = HISTORY.getOrDefault(targetId, "");
        PeachPointOrder.Draw draw = PeachPointOrder.open(
                PeachPointOrder.targetSeed(targetId), previous, PeachPointOrder.standardParts());
        return draw.order();
    }

    private static void remember(UUID targetId, String order) {
        if (targetId == null || !PeachPointOrder.legal(order)) {
            return;
        }
        HISTORY.put(targetId, order);
    }

    private static BranchGroup liveGroup(ServerPlayer caster, LivingEntity target) {
        if (caster == null || target == null || target.level() == null) {
            return null;
        }
        return live(markKey(caster, target), target.level().getGameTime(), caster.getServer());
    }

    private static BranchGroup live(MarkKey key, long now, MinecraftServer server) {
        BranchGroup group = GROUPS.get(key);
        if (group == null || group.spent) {
            return null;
        }
        if (now >= group.expireGameTime) {
            retire(server, key, group);
            return null;
        }
        return group;
    }

    private static boolean stubbed(MarkKey key, long now) {
        Long until = STUBS.get(key);
        if (until == null || now >= until) {
            STUBS.remove(key);
            return false;
        }
        return true;
    }

    private static boolean rememberAction(ActionKey action, int serverTick) {
        if (SETTLED.putIfAbsent(action, Boolean.TRUE) != null) {
            return false;
        }
        SETTLED_AT.put(action, serverTick);
        return true;
    }


    private static void refreshBudWetness(ServerLevel level) {
        if (level == null) {
            return;
        }
        String dimensionId = level.dimension().location().toString();
        long now = level.getGameTime();
        for (Map.Entry<MarkKey, BranchGroup> entry : GROUPS.entrySet()) {
            BranchGroup group = entry.getValue();
            if (!dimensionId.equals(entry.getKey().dimensionId) || !group.bud || group.spent
                    || now >= group.expireGameTime) {
                continue;
            }
            Entity entity = level.getEntity(entry.getKey().targetId);
            if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
                continue;
            }
            boolean wet = WetnessReactionService.acceptsReaction(living);
            if (wet == group.wetFullSent) {
                continue;
            }
            group.wetFullSent = wet;
            show(serverPlayer(level.getServer(), entry.getKey().casterId), living, entry.getKey(), group,
                    group.branches);
        }
    }

    private static ServerPlayer serverPlayer(MinecraftServer server, UUID playerId) {
        return server == null || playerId == null ? null : server.getPlayerList().getPlayer(playerId);
    }
    private static void prune(MinecraftServer server, String dimensionId, long now) {
        List<Map.Entry<MarkKey, BranchGroup>> expired = new ArrayList<>();
        for (Map.Entry<MarkKey, BranchGroup> entry : GROUPS.entrySet()) {
            if (dimensionId.equals(entry.getKey().dimensionId) && now >= entry.getValue().expireGameTime) {
                expired.add(entry);
            }
        }
        for (Map.Entry<MarkKey, BranchGroup> entry : expired) {
            entry.getValue().place(entityIn(server, entry.getKey()));
            retire(server, entry.getKey(), entry.getValue());
        }
        STUBS.entrySet().removeIf(entry -> dimensionId.equals(entry.getKey().dimensionId) && now >= entry.getValue());
    }

    private static void pruneActions(int serverTick) {
        Iterator<Map.Entry<ActionKey, Integer>> actions = SETTLED_AT.entrySet().iterator();
        while (actions.hasNext()) {
            Map.Entry<ActionKey, Integer> entry = actions.next();
            if (serverTick - entry.getValue() > ACTION_RETENTION_TICKS) {
                actions.remove();
                SETTLED.remove(entry.getKey());
            }
        }
    }

    /**
     * 只结束此人作为施术者或目标的枝组。地面落英和其他人的枝组不动。
     * 序列只在死亡或登出时丢掉；切维保留抽点历史。
     */
    private static void clear(MinecraftServer server, UUID entityId, boolean dropSequence) {
        if (server != null) {
            PeachSnapBlossom.forget(entityId);
        }
        List<Map.Entry<MarkKey, BranchGroup>> matched = new ArrayList<>();
        for (Map.Entry<MarkKey, BranchGroup> entry : GROUPS.entrySet()) {
            if (entityId.equals(entry.getKey().targetId) || entityId.equals(entry.getKey().casterId)) {
                matched.add(entry);
            }
        }
        for (Map.Entry<MarkKey, BranchGroup> entry : matched) {
            entry.getValue().place(entityIn(server, entry.getKey()));
            retire(server, entry.getKey(), entry.getValue());
        }
        if (!dropSequence) {
            return;
        }
        STUBS.keySet().removeIf(key -> entityId.equals(key.targetId) || entityId.equals(key.casterId));
        SETTLED.keySet().removeIf(action -> entityId.equals(action.targetId) || entityId.equals(action.casterId));
        SETTLED_AT.keySet().removeIf(action -> entityId.equals(action.targetId) || entityId.equals(action.casterId));
        HISTORY.remove(entityId);
    }

    private static void retire(MinecraftServer server, MarkKey key, BranchGroup group) {
        GROUPS.remove(key);
        if (group == null || awaitsBloom(key, group)) {
            return;
        }
        announceCleared(server, key, group);
    }

    /** 致死续击的令牌或已经排队的绽放仍要先发 BLOOM，不能先被 stage=0 清掉。 */
    private static boolean awaitsBloom(MarkKey key, BranchGroup group) {
        ReleaseToken armed = ARMED.get();
        if (armed != null && key.equals(armed.key) && armed.group == group && !group.spent) {
            return true;
        }
        for (List<PendingBloom> wave : PENDING.values()) {
            for (PendingBloom pending : wave) {
                if (key.equals(pending.key) && pending.roundId == group.roundId) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void announceCleared(MinecraftServer server, MarkKey key, BranchGroup group) {
        ServerLevel level = findLevel(server, key.dimensionId);
        Entity target = level == null ? null : level.getEntity(key.targetId);
        if (target != null && target.level() instanceof ServerLevel targetLevel
                && !key.dimensionId.equals(targetLevel.dimension().location().toString())) {
            target = null;
        }
        PeachZhuozhuoVisualPacket packet = group.packet(target, key, 0);
        if (target != null && target.isAddedToWorld() && !target.level().isClientSide()) {
            PeachZhuozhuoVisualPacket.send(target, packet);
        }
        if (level == null) {
            return;
        }
        ServerPlayer caster = server == null ? null : server.getPlayerList().getPlayer(key.casterId);
        if (caster != null && (caster.serverLevel() == null
                || !key.dimensionId.equals(caster.serverLevel().dimension().location().toString()))) {
            caster = null;
        }
        PeachZhuozhuoVisualPacket.sendWatching(level, group.anchor(), caster, packet);
    }

    private static Entity entityIn(MinecraftServer server, MarkKey key) {
        ServerLevel level = findLevel(server, key.dimensionId);
        return level == null ? null : level.getEntity(key.targetId);
    }

    private static void sweepPublished(MinecraftServer server) {
        Map<UUID, List<PeachZhuozhuoVisualPacket.LotFact>> byOwner = new LinkedHashMap<>();
        Iterator<PublishedLot> lots = PUBLISHED.values().iterator();
        while (lots.hasNext()) {
            PublishedLot lot = lots.next();
            GroundFragmentView view = WoodResourceService.viewFragment(server, lot.fragmentId);
            if (view == null || view.flower() != FlowerKind.PEACH || view.length() <= 0) {
                ServerLevel level = findLevel(server, lot.dimensionId);
                long now = level == null ? Long.MAX_VALUE : level.getGameTime();
                int reason = now >= lot.expireGameTime
                        ? PeachZhuozhuoVisualPacket.REASON_EXPIRE : PeachZhuozhuoVisualPacket.REASON_CLEAR;
                byOwner.computeIfAbsent(lot.ownerId, ignored -> new ArrayList<>())
                        .add(lot.absent(lot.revision + 1, reason));
                lots.remove();
                forgetVisual(server, lot.fragmentId);
                continue;
            }
            boolean changed = view.revision() != lot.revision || view.length() != lot.remainingUnits
                    || view.lowInclusive() != lot.intervalLow || view.highExclusive() != lot.intervalHigh
                    || view.expireGameTime() != lot.expireGameTime || view.coordX() != lot.coordX
                    || view.coordY() != lot.coordY || view.coordZ() != lot.coordZ;
            if (!changed) {
                continue;
            }
            copyView(lot, view);
            rememberVisual(server, lot);
            byOwner.computeIfAbsent(lot.ownerId, ignored -> new ArrayList<>())
                    .add(lot.present(PeachZhuozhuoVisualPacket.REASON_UPDATE, true));
        }
        for (Map.Entry<UUID, List<PeachZhuozhuoVisualPacket.LotFact>> entry : byOwner.entrySet()) {
            sendLots(server, server.getPlayerList().getPlayer(entry.getKey()), entry.getValue());
        }
    }

    private static void refresh(ServerPlayer actor, FragmentHandle handle,
                                List<PeachZhuozhuoVisualPacket.LotFact> changes) {
        GroundFragmentView view = WoodResourceService.viewFragment(actor.getServer(), handle.fragmentId());
        if (view == null || view.flower() != FlowerKind.PEACH) {
            return;
        }
        PublishedLot known = PUBLISHED.get(handle.fragmentId());
        if (known == null) {
            known = new PublishedLot(view.ownerId(), view.fragmentId(), view.revision(), view.length(),
                    view.effectiveUnits(), view.petalPieces(), view.remainingPotential(), view.expireGameTime(),
                    view.dimensionId(), new Vec3(view.coordX(), view.coordY(), view.coordZ()),
                    inheritLotIndex(view), view.lowInclusive(), view.highExclusive(), view.rootId());
            PublishedLot sibling = siblingSupport(view.rootId());
            if (sibling != null) {
                known.halfX = sibling.halfX;
                known.halfZ = sibling.halfZ;
                known.normalX = sibling.normalX;
                known.normalY = sibling.normalY;
                known.normalZ = sibling.normalZ;
            }
            PUBLISHED.put(handle.fragmentId(), known);
        } else {
            copyView(known, view);
        }
        rememberVisual(actor.getServer(), known);
        changes.add(known.present(PeachZhuozhuoVisualPacket.REASON_UPDATE, true));
    }

    private static void copyView(PublishedLot known, GroundFragmentView view) {
        known.revision = view.revision();
        known.remainingUnits = view.length();
        known.capacityUnits = view.effectiveUnits();
        known.pieceCount = view.petalPieces();
        known.potentialUnits = view.remainingPotential();
        known.expireGameTime = view.expireGameTime();
        known.dimensionId = view.dimensionId();
        known.coordX = view.coordX();
        known.coordY = view.coordY();
        known.coordZ = view.coordZ();
        known.intervalLow = view.lowInclusive();
        known.intervalHigh = view.highExclusive();
        known.rootId = view.rootId();
    }

    /** 拆出来的新片段沿用同一根上已经发布的零基份号；没有记录时用区间下界。 */
    private static int inheritLotIndex(GroundFragmentView view) {
        if (view == null) {
            return 0;
        }
        for (PublishedLot lot : PUBLISHED.values()) {
            if (lot.rootId != null && lot.rootId.equals(view.rootId())) {
                return lot.lotIndex;
            }
        }
        return Math.max(0, view.lowInclusive());
    }

    private static void sendLots(MinecraftServer server, ServerPlayer owner,
                                 List<PeachZhuozhuoVisualPacket.LotFact> changes) {
        if (server == null || changes == null || changes.isEmpty()) {
            return;
        }
        Map<String, List<PeachZhuozhuoVisualPacket.LotFact>> grouped = new LinkedHashMap<>();
        for (PeachZhuozhuoVisualPacket.LotFact fact : changes) {
            if (fact != null) {
                grouped.computeIfAbsent(fact.dimensionId(), ignored -> new ArrayList<>()).add(fact);
            }
        }
        for (Map.Entry<String, List<PeachZhuozhuoVisualPacket.LotFact>> entry : grouped.entrySet()) {
            ServerLevel level = findLevel(server, entry.getKey());
            Map<ChunkPos, List<PeachZhuozhuoVisualPacket.LotFact>> chunks = new LinkedHashMap<>();
            for (PeachZhuozhuoVisualPacket.LotFact fact : entry.getValue()) {
                chunks.computeIfAbsent(new ChunkPos(BlockPos.containing(fact.coordX(), fact.coordY(), fact.coordZ())),
                        ignored -> new ArrayList<>()).add(fact);
            }
            for (Map.Entry<ChunkPos, List<PeachZhuozhuoVisualPacket.LotFact>> chunk : chunks.entrySet()) {
                List<PeachZhuozhuoVisualPacket.LotFact> facts = chunk.getValue();
                for (int offset = 0; offset < facts.size(); offset += PeachZhuozhuoVisualPacket.LOT_LIMIT) {
                    List<PeachZhuozhuoVisualPacket.LotFact> page = facts.subList(offset,
                            Math.min(facts.size(), offset + PeachZhuozhuoVisualPacket.LOT_LIMIT));
                    PeachZhuozhuoVisualPacket packet = PeachZhuozhuoVisualPacket.lots(
                            owner == null ? null : owner.getUUID(), entry.getKey(), page);
                    Vec3 anchor = new Vec3(page.get(0).coordX(), page.get(0).coordY(), page.get(0).coordZ());
                    if (level != null) {
                        PeachZhuozhuoVisualPacket.sendWatching(level, anchor, owner, packet);
                    } else if (owner != null) {
                        PeachZhuozhuoVisualPacket.sendTo(owner, packet);
                    }
                }
            }
        }
    }

    private static void resendViewer(ServerPlayer watcher) {
        if (watcher != null) {
            ensureRestored(watcher.getServer());
        }
        PeachZhuozhuoState.resend(watcher, watcher);
        if (watcher.serverLevel() == null) {
            return;
        }
        String dimensionId = watcher.serverLevel().dimension().location().toString();
        long now = watcher.serverLevel().getGameTime();
        for (Map.Entry<MarkKey, BranchGroup> entry : GROUPS.entrySet()) {
            if (!dimensionId.equals(entry.getKey().dimensionId) || now >= entry.getValue().expireGameTime) {
                continue;
            }
            Entity target = watcher.serverLevel().getEntity(entry.getKey().targetId);
            if (target == null) {
                continue;
            }
            boolean wet = entry.getValue().bud && target instanceof LivingEntity living
                    && WetnessReactionService.acceptsReaction(living);
            PeachZhuozhuoVisualPacket.sendTo(watcher, entry.getValue().packet(target, entry.getKey(),
                    entry.getValue().branches, wet));
        }
        resendLots(watcher, dimensionId, null);
    }

    private static void resendLots(ServerPlayer watcher, String dimensionId, ChunkPos chunk) {
        if (watcher == null) {
            return;
        }
        List<PeachZhuozhuoVisualPacket.LotFact> facts = new ArrayList<>();
        for (PublishedLot lot : PUBLISHED.values()) {
            if (dimensionId != null && !dimensionId.equals(lot.dimensionId)) {
                continue;
            }
            if (chunk != null && !chunk.equals(new ChunkPos(BlockPos.containing(lot.coordX, lot.coordY, lot.coordZ)))) {
                continue;
            }
            facts.add(lot.present(PeachZhuozhuoVisualPacket.REASON_SNAPSHOT, true));
        }
        for (int offset = 0; offset < facts.size(); offset += PeachZhuozhuoVisualPacket.LOT_LIMIT) {
            PeachZhuozhuoVisualPacket.sendTo(watcher, PeachZhuozhuoVisualPacket.lots(null,
                    dimensionId == null ? "" : dimensionId,
                    facts.subList(offset, Math.min(facts.size(), offset + PeachZhuozhuoVisualPacket.LOT_LIMIT))));
        }
    }

    private static void show(ServerPlayer caster, LivingEntity target, MarkKey key, BranchGroup group, int stage) {
        group.place(target);
        boolean wet = stage >= 3 && WetnessReactionService.acceptsReaction(target);
        sendOrChunk(target, caster, group.packet(target, key, stage, wet), target.position());
        if (stage > 0 && target.level() instanceof ServerLevel level) {
            PeachZhuozhuoVisualPacket.send(level, new PeachZhuozhuoVisualPacket(
                    PeachZhuozhuoVisualPacket.PLANT, UUID.randomUUID(), caster.getUUID(), target.getId(),
                    group.latest(), stage, new int[0], new UUID[0]));
        }
    }

    private static void sendOrChunk(Entity target, ServerPlayer caster, PeachZhuozhuoVisualPacket packet, Vec3 anchor) {
        if (packet == null) {
            return;
        }
        if (target != null && target.isAddedToWorld() && !target.level().isClientSide()) {
            PeachZhuozhuoVisualPacket.sendSeen(target, caster, packet);
            return;
        }
        if (caster != null && caster.serverLevel() != null && anchor != null) {
            PeachZhuozhuoVisualPacket.sendWatching(caster.serverLevel(), anchor, caster, packet);
        }
    }

    /** 目标跟踪者收完整 BLOOM；每个落点区块另收同一修订的 ground-only 首发。 */
    private static void sendBloom(Entity target, ServerPlayer caster, PeachZhuozhuoVisualPacket packet,
                                  List<Support> supports) {
        Vec3 first = supports == null || supports.isEmpty() ? Vec3.ZERO : supports.get(0).position;
        sendOrChunk(target, caster, packet, first);
        if (packet == null || caster == null || caster.getServer() == null) {
            return;
        }
        Map<ChunkPos, List<PeachZhuozhuoVisualPacket.LotFact>> chunks = new LinkedHashMap<>();
        for (PeachZhuozhuoVisualPacket.LotFact fact : packet.lots()) {
            chunks.computeIfAbsent(new ChunkPos(BlockPos.containing(fact.coordX(), fact.coordY(), fact.coordZ())),
                    ignored -> new ArrayList<>()).add(fact);
        }
        ServerLevel level = findLevel(caster.getServer(), packet.dimensionId());
        for (List<PeachZhuozhuoVisualPacket.LotFact> facts : chunks.values()) {
            List<PeachZhuozhuoVisualPacket.LotFact> grounded = new ArrayList<>();
            for (PeachZhuozhuoVisualPacket.LotFact fact : facts) {
                grounded.add(new PeachZhuozhuoVisualPacket.LotFact(fact.fragmentId(), fact.revision(),
                        fact.remainingUnits(), fact.capacityUnits(), fact.pieceCount(), fact.potentialUnits(),
                        fact.coordX(), fact.coordY(), fact.coordZ(), fact.expireGameTime(), true, true,
                        PeachZhuozhuoVisualPacket.REASON_PUBLISH, fact.ownerId(), fact.dimensionId(), fact.lotIndex(),
                        fact.intervalLow(), fact.intervalHigh(), fact.rootId(), fact.normalX(), fact.normalY(),
                        fact.normalZ(), fact.supportHalfX(), fact.supportHalfZ()));
            }
            Vec3 anchor = new Vec3(facts.get(0).coordX(), facts.get(0).coordY(), facts.get(0).coordZ());
            PeachZhuozhuoVisualPacket ground = PeachZhuozhuoVisualPacket.lots(
                    caster.getUUID(), packet.dimensionId(), grounded);
            if (level != null) {
                PeachZhuozhuoVisualPacket.sendWatching(level, anchor, caster, ground);
            }
        }
    }

    private static ServerLevel findLevel(MinecraftServer server, String dimensionId) {
        if (server == null || dimensionId == null) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            if (dimensionId.equals(level.dimension().location().toString())) {
                return level;
            }
        }
        return null;
    }

    private static MarkKey markKey(ServerPlayer caster, Entity target) {
        String dimensionId = target.level() == null ? "" : target.level().dimension().location().toString();
        return new MarkKey(caster.getUUID(), target.getUUID(), dimensionId);
    }

    private static long nextRound() {
        long round = nextRound;
        nextRound = round == Long.MAX_VALUE ? 1L : round + 1L;
        return round;
    }

    private static int peachCount(BranchGroup group) {
        int count = 0;
        for (FlowerSpectrumKind kind : group.kinds) {
            if (kind == FlowerSpectrumKind.PEACH) {
                count++;
            }
        }
        return count;
    }

    private static boolean immune(LivingEntity entity) {
        return entity instanceof EnderDragon || entity instanceof WitherBoss || entity.getType() == EntityType.WARDEN;
    }

    private record MarkKey(UUID casterId, UUID targetId, String dimensionId) {
    }

    private record ActionKey(UUID casterId, UUID actionId, UUID targetId, String dimensionId) {
    }

    /** 伤害发生前冻结的本人含苞。目标随后死亡也仍按这份结算。 */
    public static final class ReleaseToken {
        private final MarkKey key;
        private final BranchGroup group;

        private ReleaseToken(MarkKey key, BranchGroup group) {
            this.key = key;
            this.group = group;
        }
    }

    private static final class BranchGroup {
        private final long roundId;
        private final List<FlowerSpectrumKind> kinds = new ArrayList<>();
        private final String order;
        private final List<String> points = new ArrayList<>();
        private int branches;
        private boolean bud;
        private boolean spent;
        private long expireGameTime;
        private long budGameTime;
        private boolean wetFullSent;
        private double anchorX;
        private double anchorY;
        private double anchorZ;

        private BranchGroup(long roundId, FlowerSpectrumKind spectrum, long expireGameTime, String order,
                            String point) {
            this.roundId = roundId;
            this.order = order == null ? "" : order;
            this.kinds.add(spectrum);
            this.points.add(point);
            this.branches = 1;
            this.expireGameTime = expireGameTime;
        }

        private String order() {
            return this.order;
        }

        private void append(String point) {
            this.points.add(point);
        }

        private String point(int index) {
            return index >= 0 && index < this.points.size() ? this.points.get(index) : "";
        }

        private String latest() {
            return point(Math.max(0, this.branches - 1));
        }

        private String joined() {
            int count = Math.min(this.branches, this.points.size());
            return String.join(",", this.points.subList(0, count));
        }

        private List<PeachZhuozhuoVisualPacket.BranchFact> facts() {
            List<PeachZhuozhuoVisualPacket.BranchFact> facts = new ArrayList<>();
            int count = Math.min(this.branches, this.kinds.size());
            for (int index = 0; index < count; index++) {
                FlowerSpectrumKind kind = this.kinds.get(index);
                facts.add(new PeachZhuozhuoVisualPacket.BranchFact(point(index), kind == null ? 0 : kind.ordinal()));
            }
            return facts;
        }

        private void place(Entity target) {
            if (target == null) {
                return;
            }
            this.anchorX = target.getX();
            this.anchorY = target.getY();
            this.anchorZ = target.getZ();
        }

        private Vec3 anchor() {
            return new Vec3(this.anchorX, this.anchorY, this.anchorZ);
        }

        private PeachZhuozhuoVisualPacket packet(Entity target, MarkKey key, int stage) {
            return packet(target, key, stage, false);
        }

        private PeachZhuozhuoVisualPacket packet(Entity target, MarkKey key, int stage, boolean wetFull) {
            return PeachZhuozhuoVisualPacket.group(key.casterId, target == null ? -1 : target.getId(), key.targetId,
                    key.dimensionId, this.roundId, stage, stage <= 0 ? 0L : this.expireGameTime,
                    stage <= 0 ? "" : latest(), stage <= 0 ? List.of() : facts(), this.budGameTime,
                    stage >= 3 && wetFull);
        }
    }

    private static final class PendingBloom {
        private final ServerPlayer caster;
        private final int targetEntityId;
        private final UUID targetId;
        private final MarkKey key;
        private final long roundId;
        private final String points;
        private final List<PeachZhuozhuoVisualPacket.BranchFact> branches;
        private final int pieces;
        private final ServerLevel level;
        private final List<Support> supports;

        private PendingBloom(ServerPlayer caster, int targetEntityId, UUID targetId, MarkKey key, long roundId,
                             String points, List<PeachZhuozhuoVisualPacket.BranchFact> branches, int pieces,
                             ServerLevel level, List<Support> supports) {
            this.caster = caster;
            this.targetEntityId = targetEntityId;
            this.targetId = targetId;
            this.key = key;
            this.roundId = roundId;
            this.points = points == null ? "" : points;
            this.branches = branches == null ? List.of() : List.copyOf(branches);
            this.pieces = pieces;
            this.level = level;
            this.supports = supports == null ? List.of() : List.copyOf(supports);
        }
    }

    private record Support(Vec3 position, Vec3 normal, double halfX, double halfZ) {
    }

    private static final class PublishedLot {
        private final UUID ownerId;
        private final UUID fragmentId;
        private int revision;
        private int remainingUnits;
        private int capacityUnits;
        private int pieceCount;
        private int potentialUnits;
        private long expireGameTime;
        private String dimensionId;
        private double coordX;
        private double coordY;
        private double coordZ;
        private final int lotIndex;
        private int intervalLow;
        private int intervalHigh;
        private UUID rootId;
        private int sentRevision;
        private double normalX = 0.0d;
        private double normalY = 1.0d;
        private double normalZ = 0.0d;
        private double halfX;
        private double halfZ;

        private PublishedLot(UUID ownerId, UUID fragmentId, int revision, int remainingUnits, int capacityUnits,
                             int pieceCount, int potentialUnits, long expireGameTime, String dimensionId, Vec3 spot,
                             int lotIndex, int intervalLow, int intervalHigh, UUID rootId) {
            this(ownerId, fragmentId, revision, remainingUnits, capacityUnits, pieceCount, potentialUnits,
                    expireGameTime, dimensionId, spot, new Vec3(0.0d, 1.0d, 0.0d), lotIndex, intervalLow,
                    intervalHigh, rootId);
        }

        private PublishedLot(UUID ownerId, UUID fragmentId, int revision, int remainingUnits, int capacityUnits,
                             int pieceCount, int potentialUnits, long expireGameTime, String dimensionId, Vec3 spot,
                             Vec3 normal, int lotIndex, int intervalLow, int intervalHigh, UUID rootId) {
            this.ownerId = ownerId;
            this.fragmentId = fragmentId;
            this.revision = revision;
            this.remainingUnits = remainingUnits;
            this.capacityUnits = capacityUnits;
            this.pieceCount = pieceCount;
            this.potentialUnits = potentialUnits;
            this.expireGameTime = expireGameTime;
            this.dimensionId = dimensionId == null ? "" : dimensionId;
            this.coordX = spot == null ? 0.0d : spot.x;
            this.coordY = spot == null ? 0.0d : spot.y;
            this.coordZ = spot == null ? 0.0d : spot.z;
            this.lotIndex = Math.max(0, lotIndex);
            this.intervalLow = Math.max(0, intervalLow);
            this.intervalHigh = Math.max(this.intervalLow, intervalHigh);
            this.rootId = rootId;
            if (normal != null && normal.lengthSqr() > 1.0E-8d) {
                Vec3 unit = normal.normalize();
                this.normalX = unit.x;
                this.normalY = unit.y;
                this.normalZ = unit.z;
            }
        }

        private PeachZhuozhuoVisualPacket.LotFact present(int reason, boolean groundOnly) {
            int wire = this.nextWire(this.revision, reason == PeachZhuozhuoVisualPacket.REASON_SNAPSHOT);
            return new PeachZhuozhuoVisualPacket.LotFact(this.fragmentId, wire,
                    this.remainingUnits, this.capacityUnits, this.pieceCount, Math.max(0, this.potentialUnits),
                    this.coordX, this.coordY, this.coordZ, Math.max(0L, this.expireGameTime), true, groundOnly,
                    reason, this.ownerId, this.dimensionId, this.lotIndex, this.intervalLow, this.intervalHigh,
                    this.rootId, this.normalX, this.normalY, this.normalZ, this.halfX, this.halfZ);
        }

        private PeachZhuozhuoVisualPacket.LotFact absent(int revision, int reason) {
            int wire = this.nextWire(revision, false);
            return new PeachZhuozhuoVisualPacket.LotFact(this.fragmentId, wire, 0, this.capacityUnits,
                    0, 0, this.coordX, this.coordY, this.coordZ, Math.max(0L, this.expireGameTime), false, true,
                    reason, this.ownerId, this.dimensionId, this.lotIndex, this.intervalLow, this.intervalHigh,
                    this.rootId, this.normalX, this.normalY, this.normalZ, this.halfX, this.halfZ);
        }

        private PeachZhuozhuoVisualPacket.LotFact hidden() {
            int wire = this.nextWire(this.revision, true);
            return new PeachZhuozhuoVisualPacket.LotFact(this.fragmentId, wire,
                    this.remainingUnits, this.capacityUnits, this.pieceCount, Math.max(0, this.potentialUnits),
                    this.coordX, this.coordY, this.coordZ, Math.max(0L, this.expireGameTime), false, true,
                    PeachZhuozhuoVisualPacket.REASON_UNWATCH, this.ownerId, this.dimensionId, this.lotIndex,
                    this.intervalLow, this.intervalHigh, this.rootId, this.normalX, this.normalY, this.normalZ,
                    this.halfX, this.halfZ);
        }

        /** 线上修订只增不减。账本修订落后于已经发给离场观察者的修订时继续加一。 */
        private int nextWire(int ledgerRevision, boolean forceNewer) {
            int wire = Math.max(1, ledgerRevision);
            if (forceNewer || wire <= this.sentRevision) {
                wire = this.sentRevision + 1;
            }
            this.sentRevision = wire;
            return wire;
        }
    }
}
