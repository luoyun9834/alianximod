package com.bslx.XueXiMod.terrain;

import com.bslx.XueXiMod.block.ModBlocks;
import com.bslx.XueXiMod.shu.technique.enchant.resource.BreakGroundShape;
import com.bslx.XueXiMod.worldinteraction.MetalEarthRules;
import com.bslx.XueXiMod.worldinteraction.MineralGuard;
import com.bslx.XueXiMod.worldinteraction.WorldRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 本批地形入口。崩地只读 {@link BreakGroundShape#offsets()}，不复制坑形。
 * 不读取施法帧，不造成生物伤害，不调用世界爆炸。
 * 破坏和安放分开：开关只挡住破坏已有块。
 * 放置按 Forge 1.20.1 的顺序先记快照、再改块、再发 {@code EntityPlaceEvent}。
 * 监听器已经换成别的方块时不还原。取消、失权、失去承托或占位不再安全时，
 * 只有本次状态仍原样且区块仍已加载才撤自己的放置，不强载区块。
 * 破坏在每次回调之后都重新确认主人仍在同维且可改地；不满足就停止后续候选。
 * 成功与否看事件没有取消且方块确实变成陨石，不把 setBlock 的返回值当成权限通过。
 */
public final class TerrainMutationService {
    public static final int PLACE_VERTICAL_RADIUS = 2;
    private static final int DESTROY_RECURSION = 512;

    private TerrainMutationService() {
    }

    public enum BreakGroundResult {
        INVALID_CALL,
        NOT_REQUESTED,
        ALREADY_DONE,
        OWNER_UNAVAILABLE,
        OWNER_RESTRICTED,
        SWITCH_CLOSED,
        EXECUTED
    }

    public enum PlaceResult {
        INVALID_CALL,
        OWNER_UNAVAILABLE,
        OWNER_RESTRICTED,
        NO_SITE,
        PLACED
    }

    public record PlaceOutcome(PlaceResult placeResult, BlockPos placedCell) {
    }

    /**
     * 一次崩地。主人不在、模式不允许或开关关闭时不调用 {@code markBeforeBlocks}，残骸可以以后重试。
     * 开关开启且主人可操作时，先记一次标记，再按 {@link BreakGroundShape#offsets()} 改块。
     */
    public static BreakGroundResult breakExistingOnce(ServerLevel level, UUID ownerIdentifier, BlockPos impact,
                                                       boolean allowOnce, boolean alreadyExecuted,
                                                       Runnable markBeforeBlocks) {
        return breakExistingOnce(level, ownerIdentifier, impact, allowOnce, alreadyExecuted, 1.0F, markBeforeBlocks,
                MetalEarthRules.PreserveIntent.UNKNOWN);
    }

    /**
     * 一次崩地。{@code volumeScale} 必须是这次飞行出生时冻结的几何倍率，不在落地时另读施法帧。
     * 开关开启且主人可操作时，先记一次标记，再按该倍率的浅碗改块。
     */
    public static BreakGroundResult breakExistingOnce(ServerLevel level, UUID ownerIdentifier, BlockPos impact,
                                                       boolean allowOnce, boolean alreadyExecuted,
                                                       float volumeScale, Runnable markBeforeBlocks,
                                                       MetalEarthRules.PreserveIntent preserve) {
        if (level == null || ownerIdentifier == null || impact == null || markBeforeBlocks == null) {
            return BreakGroundResult.INVALID_CALL;
        }
        if (!allowOnce) {
            return BreakGroundResult.NOT_REQUESTED;
        }
        if (alreadyExecuted) {
            return BreakGroundResult.ALREADY_DONE;
        }
        ServerPlayer owner = resolveOwner(level, ownerIdentifier);
        if (owner == null) {
            return BreakGroundResult.OWNER_UNAVAILABLE;
        }
        if (!ownerCanMutate(owner)) {
            return BreakGroundResult.OWNER_RESTRICTED;
        }
        if (!WorldRules.allows(level, WorldRules.Flag.BREAK_EXISTING)) {
            return BreakGroundResult.SWITCH_CLOSED;
        }
        markBeforeBlocks.run();
        MetalEarthRules.PreserveIntent frozen = preserve == null
                ? MetalEarthRules.PreserveIntent.UNKNOWN : preserve;
        for (BreakGroundShape.BreakOffset offset : BreakGroundShape.offsets(volumeScale)) {
            BlockPos cell = impact.offset(offset.eastSteps(), -offset.downSteps(), offset.southSteps());
            if (MetalEarthRules.stopLaterCandidates(breakOne(level, owner, cell, frozen))) {
                break;
            }
        }
        return BreakGroundResult.EXECUTED;
    }

    /**
     * 在撞击块上方优先，再在水平半径 2、上下 2 里找完整空气。不覆盖已有方块，也不读破坏开关。
     * 每个候选开始前和写块前都重新确认同一个在线主人；主人失效就停止后续写块和事件。
     */
    public static PlaceOutcome placeMeteorite(ServerLevel level, UUID ownerIdentifier, BlockPos impact) {
        if (level == null || ownerIdentifier == null || impact == null || !ModBlocks.METEORITE.isPresent()) {
            return new PlaceOutcome(PlaceResult.INVALID_CALL, null);
        }
        BlockPos preferred = impact.above();
        PlaceResult preferredResult = attemptPlace(level, ownerIdentifier, preferred);
        if (preferredResult == PlaceResult.PLACED) {
            return new PlaceOutcome(PlaceResult.PLACED, preferred.immutable());
        }
        if (preferredResult != PlaceResult.NO_SITE) {
            return new PlaceOutcome(preferredResult, null);
        }
        ArrayList<BlockPos> candidates = placementCandidates(impact);
        candidates.sort((left, right) -> compareSpan(left, right, impact));
        for (BlockPos candidate : candidates) {
            if (candidate.equals(preferred)) {
                continue;
            }
            PlaceResult result = attemptPlace(level, ownerIdentifier, candidate);
            if (result == PlaceResult.PLACED) {
                return new PlaceOutcome(PlaceResult.PLACED, candidate.immutable());
            }
            if (result != PlaceResult.NO_SITE) {
                return new PlaceOutcome(result, null);
            }
        }
        return new PlaceOutcome(PlaceResult.NO_SITE, null);
    }

    private static MetalEarthRules.BreakStep breakOne(ServerLevel level, ServerPlayer owner, BlockPos cell,
                                                      MetalEarthRules.PreserveIntent preserve) {
        UUID ownerId = owner.getUUID();
        MetalEarthRules.BreakStep owners = ownerGate(level, ownerId);
        if (MetalEarthRules.stopLaterCandidates(owners)) {
            return owners;
        }
        if (!cellIsReachable(level, cell)) {
            return MetalEarthRules.BreakStep.SKIP;
        }
        BlockState state = level.getBlockState(cell);
        MetalEarthRules.BreakStep ready = cellGate(level, ownerId, cell, state, false, preserve);
        if (ready != MetalEarthRules.BreakStep.BREAK) {
            return ready;
        }
        ServerPlayer acting = resolveOwner(level, ownerId);
        if (acting == null) {
            return MetalEarthRules.BreakStep.STOP;
        }
        BlockEvent.BreakEvent breakEvent = new BlockEvent.BreakEvent(level, cell, state, acting);
        breakEvent.setExpToDrop(0);
        boolean cancelled = MinecraftForge.EVENT_BUS.post(breakEvent);
        MetalEarthRules.BreakStep afterEvent = cellGate(level, ownerId, cell, state, cancelled, preserve);
        if (afterEvent != MetalEarthRules.BreakStep.BREAK) {
            return afterEvent;
        }
        if (!level.isLoaded(cell)) {
            return MetalEarthRules.BreakStep.SKIP;
        }
        BlockState current = level.getBlockState(cell);
        if (!current.equals(state)) {
            return MetalEarthRules.BreakStep.SKIP;
        }
        acting = resolveOwner(level, ownerId);
        if (acting == null || !ownerCanMutate(acting)) {
            return MetalEarthRules.BreakStep.STOP;
        }
        current.getBlock().playerWillDestroy(level, cell, current, acting);
        MetalEarthRules.BreakStep afterWill = cellGate(level, ownerId, cell, current, false, preserve);
        if (afterWill != MetalEarthRules.BreakStep.BREAK) {
            return afterWill;
        }
        if (!level.isLoaded(cell)) {
            return MetalEarthRules.BreakStep.SKIP;
        }
        BlockState afterWillState = level.getBlockState(cell);
        if (!afterWillState.equals(current)) {
            return MetalEarthRules.BreakStep.SKIP;
        }
        acting = resolveOwner(level, ownerId);
        if (acting == null || !ownerCanMutate(acting)) {
            return MetalEarthRules.BreakStep.STOP;
        }
        level.destroyBlock(cell, !afterWillState.requiresCorrectToolForDrops(), acting, DESTROY_RECURSION);
        if (MetalEarthRules.stopLaterCandidates(ownerGate(level, ownerId))) {
            return MetalEarthRules.BreakStep.STOP;
        }
        return MetalEarthRules.BreakStep.BREAK;
    }

    private static MetalEarthRules.BreakStep ownerGate(ServerLevel level, UUID ownerId) {
        ServerPlayer live = resolveOwner(level, ownerId);
        boolean sameDimension = live != null;
        return MetalEarthRules.breakStep(sameDimension, sameDimension && ownerCanMutate(live), true);
    }

    private static MetalEarthRules.BreakStep cellGate(ServerLevel level, UUID ownerId, BlockPos cell,
                                                      BlockState expected, boolean eventCancelled,
                                                      MetalEarthRules.PreserveIntent preserve) {
        ServerPlayer live = resolveOwner(level, ownerId);
        boolean sameDimension = live != null;
        boolean canMutate = sameDimension && ownerCanMutate(live);
        if (!sameDimension || !canMutate) {
            return MetalEarthRules.breakStep(sameDimension, canMutate, false);
        }
        return MetalEarthRules.breakStep(true, true,
                admittedCell(level, live, cell, expected, eventCancelled, preserve));
    }

    private static boolean admittedCell(ServerLevel level, ServerPlayer owner, BlockPos cell,
                                        BlockState expected, boolean eventCancelled,
                                        MetalEarthRules.PreserveIntent preserve) {
        boolean rulesAllow = WorldRules.allows(level, WorldRules.Flag.BREAK_EXISTING);
        boolean loaded = cellIsReachable(level, cell);
        if (!loaded || expected == null || owner == null) {
            return MetalEarthRules.confirmedBreak(rulesAllow, false, false, false, false, true, false, eventCancelled);
        }
        BlockState current = level.getBlockState(cell);
        boolean permitted = ownerMayAffect(level, owner, cell);
        boolean sameBlock = current.getBlock() == expected.getBlock();
        boolean sameState = current.equals(expected);
        boolean skips = skipsBreak(level, cell, current);
        boolean guardAdmits = MineralGuard.admits(level, owner, cell, current, preserve);
        return MetalEarthRules.confirmedBreak(
                rulesAllow, true, permitted, sameState, sameBlock, skips, guardAdmits, eventCancelled);
    }

    private static PlaceResult attemptPlace(ServerLevel level, UUID ownerId, BlockPos cell) {
        MetalEarthRules.PlaceOwner owner = currentOwner(level, ownerId);
        boolean reachable = false;
        boolean permitted = false;
        boolean legal = false;
        if (owner == MetalEarthRules.PlaceOwner.READY) {
            ServerPlayer actor = liveOwner(level, ownerId);
            reachable = cellIsReachable(level, cell);
            permitted = actor != null && reachable && ownerMayAffect(level, actor, cell);
            legal = permitted && legalEmptySite(level, cell);
        }
        MetalEarthRules.SiteStep begin = MetalEarthRules.beginSite(owner, reachable, permitted, legal);
        PlaceResult stopped = stopped(begin);
        if (stopped != null) {
            return stopped;
        }
        if (begin != MetalEarthRules.SiteStep.WRITE) {
            return PlaceResult.NO_SITE;
        }
        ServerPlayer actor = liveOwner(level, ownerId);
        boolean online = actor != null;
        MetalEarthRules.SiteStep ready = MetalEarthRules.beforeWrite(
                MetalEarthRules.placeOwner(online, online, online && ownerCanMutate(actor)));
        stopped = stopped(ready);
        if (stopped != null) {
            return stopped;
        }
        if (!legalEmptySite(level, cell)) {
            return PlaceResult.NO_SITE;
        }
        BlockPos supportCell = cell.below();
        if (!cellIsReachable(level, cell) || !cellIsReachable(level, supportCell)) {
            return PlaceResult.NO_SITE;
        }
        BlockState supportState = level.getBlockState(supportCell);
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, cell);
        BlockState meteoriteState = ModBlocks.METEORITE.get().defaultBlockState();
        if (!level.setBlock(cell, meteoriteState, Block.UPDATE_ALL)) {
            return PlaceResult.NO_SITE;
        }
        boolean cancelled = MinecraftForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot, supportState, actor));
        boolean loaded = level.isLoaded(cell);
        ServerPlayer live = liveOwner(level, ownerId);
        boolean ownerOnline = live != null;
        boolean mayMutate = ownerOnline && ownerCanMutate(live);
        boolean stillOwn = false;
        boolean landingOk = false;
        boolean supportOk = false;
        boolean territoryOk = false;
        boolean occupancySafe = false;
        if (loaded) {
            stillOwn = level.getBlockState(cell).equals(meteoriteState);
            territoryOk = live != null && ownerMayAffect(level, live, cell);
            landingOk = cellIsReachable(level, cell);
            supportOk = supportStill(level, supportCell);
            occupancySafe = occupancySafe(level, cell);
        }
        MetalEarthRules.PlaceVerdict verdict = MetalEarthRules.afterMeteoritePlace(
                loaded, stillOwn, cancelled, landingOk, supportOk, ownerOnline, mayMutate, territoryOk, occupancySafe);
        if (verdict == MetalEarthRules.PlaceVerdict.ROLLBACK) {
            rollbackOwn(level, cell, meteoriteState, snapshot);
        }
        MetalEarthRules.SiteStep after = MetalEarthRules.afterWrite(
                MetalEarthRules.placeOwner(ownerOnline, ownerOnline, mayMutate), verdict);
        stopped = stopped(after);
        if (stopped != null) {
            return stopped;
        }
        return verdict == MetalEarthRules.PlaceVerdict.KEEP ? PlaceResult.PLACED : PlaceResult.NO_SITE;
    }

    private static PlaceResult stopped(MetalEarthRules.SiteStep step) {
        if (step == MetalEarthRules.SiteStep.STOP_UNAVAILABLE) {
            return PlaceResult.OWNER_UNAVAILABLE;
        }
        if (step == MetalEarthRules.SiteStep.STOP_RESTRICTED) {
            return PlaceResult.OWNER_RESTRICTED;
        }
        return null;
    }

    private static boolean legalEmptySite(ServerLevel level, BlockPos cell) {
        if (!cellIsReachable(level, cell)) {
            return false;
        }
        BlockState current = level.getBlockState(cell);
        if (!MetalEarthRules.meteoriteOnEmpty(current.isAir() && current.getFluidState().isEmpty())) {
            return false;
        }
        return supportStill(level, cell.below()) && occupancySafe(level, cell);
    }

    private static MetalEarthRules.PlaceOwner currentOwner(ServerLevel level, UUID ownerId) {
        ServerPlayer owner = liveOwner(level, ownerId);
        boolean online = owner != null;
        return MetalEarthRules.placeOwner(online, online, online && ownerCanMutate(owner));
    }

    private static ServerPlayer liveOwner(ServerLevel level, UUID ownerId) {
        ServerPlayer owner = resolveOwner(level, ownerId);
        if (owner == null || ownerId == null || !ownerId.equals(owner.getUUID())) {
            return null;
        }
        return owner;
    }

    private static void rollbackOwn(ServerLevel level, BlockPos cell, BlockState placed, BlockSnapshot snapshot) {
        if (snapshot == null || placed == null || !level.isLoaded(cell)) {
            return;
        }
        if (!level.getBlockState(cell).equals(placed)) {
            return;
        }
        level.setBlock(cell, snapshot.getReplacedBlock(), Block.UPDATE_CLIENTS);
    }

    private static boolean supportStill(ServerLevel level, BlockPos support) {
        if (!cellIsReachable(level, support)) {
            return false;
        }
        return level.getBlockState(support).isFaceSturdy(level, support, Direction.UP);
    }

    private static boolean occupancySafe(ServerLevel level, BlockPos cell) {
        if (!level.isLoaded(cell)) {
            return false;
        }
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(cell),
                TerrainMutationService::livingBlocksPlacement).isEmpty();
    }

    private static boolean skipsBreak(ServerLevel level, BlockPos cell, BlockState state) {
        if (state.isAir() || state.liquid() || !state.getFluidState().isEmpty()) {
            return true;
        }
        if (state.getDestroySpeed(level, cell) < 0.0F) {
            return true;
        }
        if (state.hasBlockEntity()) {
            return true;
        }
        BlockEntity blockEntity = level.getBlockEntity(cell);
        if (blockEntity != null) {
            return true;
        }
        Block block = state.getBlock();
        if (block instanceof GameMasterBlock) {
            return true;
        }
        if (state.is(BlockTags.PORTALS) || state.is(BlockTags.WITHER_IMMUNE)) {
            return true;
        }
        return block == Blocks.NETHER_PORTAL
                || block == Blocks.END_PORTAL
                || block == Blocks.END_PORTAL_FRAME
                || block == Blocks.END_GATEWAY;
    }

    private static ArrayList<BlockPos> placementCandidates(BlockPos impact) {
        ArrayList<BlockPos> candidates = new ArrayList<>();
        int horizontalLimit = BreakGroundShape.HORIZONTAL_LIMIT;
        for (int eastOffset = -horizontalLimit; eastOffset <= horizontalLimit; eastOffset++) {
            for (int southOffset = -horizontalLimit; southOffset <= horizontalLimit; southOffset++) {
                long horizontalSpan = (long) eastOffset * eastOffset + (long) southOffset * southOffset;
                if (horizontalSpan > (long) horizontalLimit * horizontalLimit) {
                    continue;
                }
                for (int riseOffset = -PLACE_VERTICAL_RADIUS; riseOffset <= PLACE_VERTICAL_RADIUS; riseOffset++) {
                    candidates.add(impact.offset(eastOffset, riseOffset, southOffset));
                }
            }
        }
        return candidates;
    }

    private static int compareSpan(BlockPos left, BlockPos right, BlockPos impact) {
        int spanOrder = Long.compare(spanFrom(left, impact), spanFrom(right, impact));
        if (spanOrder != 0) {
            return spanOrder;
        }
        if (left.getY() != right.getY()) {
            return Integer.compare(left.getY(), right.getY());
        }
        if (left.getX() != right.getX()) {
            return Integer.compare(left.getX(), right.getX());
        }
        return Integer.compare(left.getZ(), right.getZ());
    }

    private static long spanFrom(BlockPos cell, BlockPos impact) {
        long eastDelta = (long) cell.getX() - impact.getX();
        long riseDelta = (long) cell.getY() - impact.getY();
        long southDelta = (long) cell.getZ() - impact.getZ();
        return eastDelta * eastDelta + riseDelta * riseDelta + southDelta * southDelta;
    }

    private static boolean livingBlocksPlacement(LivingEntity living) {
        return living.isAlive() && !living.isSpectator();
    }

    static ServerPlayer resolveOwner(ServerLevel level, UUID ownerIdentifier) {
        if (level == null || level.getServer() == null || ownerIdentifier == null) {
            return null;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerIdentifier);
        boolean present = owner != null && owner.connection != null && !(owner instanceof FakePlayer)
                && !owner.hasDisconnected() && !owner.isRemoved() && owner.isAlive();
        boolean sameDimension = present && owner.serverLevel() == level;
        if (!MetalEarthRules.sameDimensionOwner(present, sameDimension)) {
            return null;
        }
        return owner;
    }

    private static boolean ownerCanMutate(ServerPlayer owner) {
        if (owner == null || owner.gameMode == null) {
            return false;
        }
        GameType mode = owner.gameMode.getGameModeForPlayer();
        return mode != null && owner.mayBuild() && !owner.isSpectator() && !mode.isBlockPlacingRestricted();
    }

    private static boolean ownerMayAffect(ServerLevel level, ServerPlayer owner, BlockPos cell) {
        GameType mode = owner.gameMode.getGameModeForPlayer();
        return !owner.blockActionRestricted(level, cell, mode) && level.mayInteract(owner, cell);
    }

    private static boolean cellIsReachable(ServerLevel level, BlockPos cell) {
        return level.isInWorldBounds(cell)
                && level.isLoaded(cell)
                && level.getWorldBorder().isWithinBounds(cell);
    }
}
