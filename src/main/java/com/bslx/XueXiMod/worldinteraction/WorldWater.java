package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.block.StillDomainFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.UUID;

/**
 * 垂丝落水后的湿痕、浅洼和有限度真实水源。状态直接留在本类，不经空查询桥。
 * 只留内存，不逐格写入存档。
 */
public final class WorldWater {
    private static final Direction[] GUIDE_ORDER = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };
    private static final int HINT_GAP = 40;

    private static final Map<SpotKey, WaterAccumulation.Memory> SPOTS = new HashMap<>();
    private static final WaterAccumulation.FairDrain<SpotKey> DRAIN = new WaterAccumulation.FairDrain<>();
    private static final Map<ResourceKey<Level>, WaterAccumulation.ChunkIndex<SpotKey>> GROUPS = new HashMap<>();
    private static final Map<FluidKey, Boolean> PRODUCED = new HashMap<>();
    private static final Map<ResourceKey<Level>, WaterAccumulation.ChunkIndex<FluidKey>> PRODUCED_GROUPS =
            new HashMap<>();
    private static final Map<HintKey, Long> HINTS = new LinkedHashMap<>();

    private WorldWater() {
    }

    public static boolean shallow(ServerLevel level, UUID owner, BlockPos ground) {
        if (level == null || owner == null || ground == null || !loaded(level, ground)) {
            return false;
        }
        SpotKey spot = key(level, owner, ground);
        WaterAccumulation.Memory memory = SPOTS.get(spot);
        if (memory == null) {
            return false;
        }
        long now = level.getGameTime();
        if (WaterAccumulation.needsShallowRetirement(
                WorldRules.allows(level, WorldRules.Flag.TEMP_TERRAIN), memory, now)) {
            retireShallow(level, owner, ground, spot, memory, now);
            return false;
        }
        return WaterAccumulation.shallowVisible(owner, owner, true, true, support(level, ground),
                memory.shallowLive(), memory.consumed(), now, memory.shallowUntil());
    }

    public static boolean produced(ServerLevel level, BlockPos waterCell) {
        if (level == null || waterCell == null) {
            return false;
        }
        boolean domain = loaded(level, waterCell) && stillDomain(level, waterCell);
        if (domain && !WaterAccumulation.naturalSourceCell(true, domain, false)) {
            return true;
        }
        FluidKey key = fluidKey(level, waterCell);
        boolean marked = PRODUCED.containsKey(key) || ProducedWaterLedger.contains(level, waterCell);
        if (!marked) {
            return false;
        }
        if (!loaded(level, waterCell)) {
            return true;
        }
        if (level.getFluidState(waterCell).isSource() && level.getFluidState(waterCell).is(FluidTags.WATER)) {
            rememberProduced(key);
            return true;
        }
        forgetProduced(key);
        ProducedWaterLedger.unmark(level, waterCell);
        return false;
    }

    public static boolean markProduced(ServerLevel level, BlockPos waterCell) {
        if (level == null || waterCell == null) {
            return false;
        }
        healProduced(level);
        FluidKey key = fluidKey(level, waterCell);
        if (PRODUCED.containsKey(key) || ProducedWaterLedger.contains(level, waterCell)) {
            rememberProduced(key);
            return true;
        }
        if (!ProducedWaterLedger.mark(level, waterCell)) {
            return false;
        }
        rememberProduced(key);
        return true;
    }

    public static void unmarkProduced(ServerLevel level, BlockPos waterCell) {
        if (level == null || waterCell == null) {
            return;
        }
        forgetProduced(fluidKey(level, waterCell));
        ProducedWaterLedger.unmark(level, waterCell);
    }

    public static boolean consumeShallow(ServerLevel level, UUID owner, BlockPos ground) {
        if (!shallow(level, owner, ground)) {
            return false;
        }
        SpotKey spot = key(level, owner, ground);
        WaterAccumulation.Memory memory = SPOTS.get(spot);
        if (memory == null) {
            return false;
        }
        long now = level.getGameTime();
        WaterAccumulation.Memory spent = new WaterAccumulation.Memory(memory.members(), memory.settled(),
                memory.wetUntil(), now, false, true, memory.recent(), memory.recentUntil());
        if (WaterAccumulation.expired(spent, now)) {
            drop(spot);
        } else {
            SPOTS.put(spot, spent);
        }
        WorldReactions.untrack(level, owner, ground, false);
        return !shallow(level, owner, ground);
    }

    /**
     * 一次独立水头到达承托格。同一成员同格只计一次，造水失败时不放永久方块。
     */
    public static void land(ServerLevel level, ServerPlayer owner, BlockPos ground, UUID member, boolean manual) {
        if (level == null || owner == null || ground == null || member == null || !loaded(level, ground)) {
            return;
        }
        if (!support(level, ground)) {
            BlockPos below = ground.below();
            boolean singlePit = pitCell(level, ground);
            boolean supportBelow = loaded(level, below) && support(level, below);
            if (!WaterAccumulation.useLowerSupport(false, singlePit, supportBelow)) {
                return;
            }
            ground = below;
        }
        BlockPos origin = ground;
        if (!manual || !canEdit(level, owner, origin)) {
            return;
        }
        if (WorldInsights.active(owner, "water_guide")) {
            BlockPos lower = lowerNeighbor(level, owner, ground);
            if (lower != null && !lower.equals(ground) && canEdit(level, owner, lower)) {
                ground = lower;
                drip(level, origin);
                drip(level, ground);
            }
        }
        SpotKey spot = key(level, owner.getUUID(), ground);
        long now = level.getGameTime();
        WaterAccumulation.Memory stored = SPOTS.get(spot);
        WaterAccumulation.Opened opened = WaterAccumulation.open(stored, now);
        if (opened.clearProgress()) {
            WorldReactions.untrack(level, owner.getUUID(), ground, false);
            if (opened.memory().recent() == null) {
                drop(spot);
            } else {
                save(spot, opened.memory());
            }
        }
        WaterAccumulation.Memory prior = opened.memory();
        if (WaterAccumulation.alreadyCounted(prior, member) || WaterAccumulation.recent(prior, member, now)) {
            return;
        }
        if (WaterAccumulation.membersSaturated(prior)) {
            return;
        }
        boolean quenched = WorldReactions.quench(level, owner, ground, member);
        int wetTicks = span("wetTicks", 120);
        int shallowTicks = span("shallowTicks", 200);
        BlockPos waterCell = ground.above();
        boolean temporary = WorldRules.allows(level, WorldRules.Flag.TEMP_TERRAIN);
        WaterAccumulation.Gates gates = new WaterAccumulation.Gates(
                manual,
                true,
                owner.isShiftKeyDown(),
                enclosed(level, waterCell),
                WorldRules.allows(level, WorldRules.Flag.CREATE_WATER),
                temporary,
                level.dimensionType().ultraWarm(),
                canEdit(level, owner, waterCell) && canEdit(level, owner, ground),
                emptyCell(level, waterCell));
        WaterAccumulation.Result result = WaterAccumulation.arrive(
                prior, member, quenched, gates, now, wetTicks, shallowTicks);
        if (!WaterAccumulation.vanillaFollowThrough(result.quenched())) {
            save(spot, result.memory());
            return;
        }
        if (result.refusal() == WaterAccumulation.Refusal.DUPLICATE
                || result.refusal() == WaterAccumulation.Refusal.UNKNOWN_MEMBER
                || result.refusal() == WaterAccumulation.Refusal.NOT_MANUAL
                || result.refusal() == WaterAccumulation.Refusal.SATURATED) {
            return;
        }
        WaterAccumulation.Memory memory = result.memory();
        boolean placed = false;
        if (result.wantSource()) {
            placed = tryPlace(level, owner, ground, waterCell);
            memory = placed
                    ? WaterAccumulation.resetAfterSource(memory, now, wetTicks)
                    : WaterAccumulation.retainShallow(memory, now, wetTicks, shallowTicks, temporary);
        } else if (!temporary && memory.shallowLive()) {
            memory = WaterAccumulation.retainShallow(memory, now, wetTicks, shallowTicks, false);
        }
        if (WaterAccumulation.expired(memory, now)) {
            WorldReactions.untrack(level, owner.getUUID(), ground, false);
            drop(spot);
        } else {
            save(spot, memory);
        }
        extinguishOne(level, owner, ground);
        moisten(level, owner, ground);
        if (placed) {
            splash(level, waterCell, 6);
            level.playSound(null, waterCell, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.45F, 1.0F);
            WorldReactions.untrack(level, owner.getUUID(), ground, false);
            return;
        }
        if (memory.shallowLive()) {
            splash(level, ground.above(), 4);
            WorldReactions.track(level, owner.getUUID(), ground, false, memory.shallowUntil());
        } else if (result.wantWet()) {
            WorldReactions.untrack(level, owner.getUUID(), ground, false);
            drip(level, ground);
        } else {
            WorldReactions.untrack(level, owner.getUUID(), ground, false);
        }
        if (result.hintSneak()) {
            hint(owner, ground, now);
        }
    }

    public static void tick(MinecraftServer server) {
        if (server == null || DRAIN.size() == 0) {
            return;
        }
        DRAIN.pump(WaterAccumulation.REAP_LIMIT, WaterAccumulation.REAP_LIMIT, spot -> retireOrDrop(server, spot));
        if (HINTS.size() > 256) {
            HINTS.clear();
        }
    }

    public static void onChunkUnload(ServerLevel level, ChunkPos chunk) {
        if (level == null || chunk == null) {
            return;
        }
        dropSpots(level, takeSpots(level.dimension(), chunk.toLong()));
        dropProduced(level.dimension(), chunk.toLong());
    }

    public static void onLevelUnload(ServerLevel level) {
        if (level == null) {
            return;
        }
        WaterAccumulation.ChunkIndex<SpotKey> spots = GROUPS.remove(level.dimension());
        if (spots != null) {
            for (LinkedHashSet<SpotKey> group : spots.values()) {
                dropSpots(level, group);
            }
        }
        WaterAccumulation.ChunkIndex<FluidKey> produced = PRODUCED_GROUPS.remove(level.dimension());
        if (produced != null) {
            for (LinkedHashSet<FluidKey> group : produced.values()) {
                for (FluidKey key : group) {
                    PRODUCED.remove(key);
                }
            }
        }
        ProducedWaterLedger.forgetRotation(level.dimension());
    }

    public static void onServerStopping(MinecraftServer server) {
        if (server != null) {
            SpotKey[] spots = SPOTS.keySet().toArray(SpotKey[]::new);
            for (SpotKey spot : spots) {
                ServerLevel level = server.getLevel(spot.dimension());
                if (level != null) {
                    WorldReactions.untrack(level, spot.owner(), BlockPos.of(spot.pos()), false);
                }
            }
        }
        SPOTS.clear();
        DRAIN.clear();
        GROUPS.clear();
        PRODUCED.clear();
        PRODUCED_GROUPS.clear();
        HINTS.clear();
        ProducedWaterLedger.clearRotation();
    }

    public static boolean loaded(ServerLevel level, BlockPos pos) {
        return level != null
                && pos != null
                && level.isInWorldBounds(pos)
                && level.isLoaded(pos)
                && level.getWorldBorder().isWithinBounds(pos);
    }

    private static boolean tryPlace(ServerLevel level, ServerPlayer owner, BlockPos ground, BlockPos waterCell) {
        healProduced(level);
        if (!WorldRules.allows(level, WorldRules.Flag.CREATE_WATER)
                || !ProducedWaterLedger.canReserve(level)
                || !canEdit(level, owner, waterCell)
                || !canEdit(level, owner, ground)
                || level.dimensionType().ultraWarm()
                || !emptyCell(level, waterCell)
                || !enclosed(level, waterCell)
                || !support(level, ground)) {
            return false;
        }
        BlockState supportState = level.getBlockState(ground);
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, waterCell);
        BlockState placed = Blocks.WATER.defaultBlockState();
        if (!level.setBlock(waterCell, placed, Block.UPDATE_ALL)) {
            return false;
        }
        boolean cancelled = MinecraftForge.EVENT_BUS.post(
                new BlockEvent.EntityPlaceEvent(snapshot, supportState, owner));
        BlockState current = level.getBlockState(waterCell);
        boolean replaced = !current.equals(placed);
        boolean realSource = !replaced && current.getFluidState().isSource() && current.getFluidState().is(FluidTags.WATER);
        boolean supportRemains = level.getBlockState(ground).equals(supportState) && support(level, ground);
        boolean permitted = canEdit(level, owner, waterCell) && canEdit(level, owner, ground);
        boolean createWater = WorldRules.allows(level, WorldRules.Flag.CREATE_WATER);
        boolean walls = enclosed(level, waterCell);
        WaterAccumulation.Placement decision = WaterAccumulation.placedSource(
                cancelled, permitted, createWater, realSource, replaced, supportRemains, walls);
        if (!decision.keep()) {
            if (decision.rollback()) {
                snapshot.restore(true, false);
            }
            return false;
        }
        if (!markProduced(level, waterCell) || !realWaterSource(level, waterCell)) {
            unmarkProduced(level, waterCell);
            if (level.getBlockState(waterCell).equals(placed)) {
                snapshot.restore(true, false);
            }
            return false;
        }
        return true;
    }

    private static void extinguishOne(ServerLevel level, ServerPlayer owner, BlockPos ground) {
        BlockPos above = ground.above();
        if (!canEdit(level, owner, above)) {
            return;
        }
        BlockState state = level.getBlockState(above);
        if (!state.is(BlockTags.FIRE)) {
            return;
        }
        BlockEvent.BreakEvent breaking = new BlockEvent.BreakEvent(level, above, state, owner);
        breaking.setExpToDrop(0);
        boolean cancelled = MinecraftForge.EVENT_BUS.post(breaking);
        BlockState current = level.getBlockState(above);
        boolean stillFire = current.equals(state) && current.is(BlockTags.FIRE);
        if (!WaterAccumulation.mutationKept(cancelled, canEdit(level, owner, above), stillFire)) {
            return;
        }
        level.removeBlock(above, false);
        level.playSound(null, above, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.35F, 1.0F);
    }

    private static void moisten(ServerLevel level, ServerPlayer owner, BlockPos ground) {
        if (!canEdit(level, owner, ground)) {
            return;
        }
        BlockState state = level.getBlockState(ground);
        if (!(state.getBlock() instanceof FarmBlock) || !state.hasProperty(FarmBlock.MOISTURE)) {
            return;
        }
        if (state.getValue(FarmBlock.MOISTURE) >= FarmBlock.MAX_MOISTURE) {
            return;
        }
        BlockState moist = state.setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE);
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, ground);
        if (!level.setBlock(ground, moist, Block.UPDATE_CLIENTS)) {
            return;
        }
        boolean cancelled = MinecraftForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot, state, owner));
        boolean stillOurs = level.getBlockState(ground).equals(moist);
        boolean permitted = canEdit(level, owner, ground);
        if (!WaterAccumulation.mutationKept(cancelled, permitted, stillOurs)) {
            if (WaterAccumulation.rollbackOwnChange(cancelled, permitted, stillOurs)) {
                snapshot.restore(true, false);
            }
        }
    }

    private static BlockPos lowerNeighbor(ServerLevel level, ServerPlayer owner, BlockPos ground) {
        int[] drops = new int[GUIDE_ORDER.length];
        for (int index = 0; index < GUIDE_ORDER.length; index++) {
            drops[index] = localDrop(level, owner, ground, GUIDE_ORDER[index]);
        }
        int chosen = WaterAccumulation.chooseLower(drops[0], drops[1], drops[2], drops[3]);
        if (chosen < 0) {
            return null;
        }
        BlockPos lower = ground.relative(GUIDE_ORDER[chosen]).below(drops[chosen]);
        if (!loaded(level, lower) || !support(level, lower)) {
            return null;
        }
        return lower;
    }

    private static int localDrop(ServerLevel level, ServerPlayer owner, BlockPos ground, Direction direction) {
        BlockPos beside = ground.relative(direction);
        WaterAccumulation.Passage overhead = passage(level, owner, beside.above());
        if (!WaterAccumulation.waterLayerOpen(overhead)) {
            return 0;
        }
        BlockPos one = beside.below();
        BlockPos two = one.below();
        return WaterAccumulation.guideDrop(overhead, passage(level, owner, beside), passage(level, owner, one),
                passage(level, owner, two));
    }

    /** 没加载或不许改时不读方块。含水、容器和有碰撞的格子都不能当成空气通道。 */
    private static WaterAccumulation.Passage passage(ServerLevel level, ServerPlayer owner, BlockPos cell) {
        if (!loaded(level, cell)) {
            return WaterAccumulation.classifyPassage(false, false, false, false, false, false, false);
        }
        if (!canEdit(level, owner, cell)) {
            return WaterAccumulation.classifyPassage(true, false, false, false, false, false, false);
        }
        BlockState state = level.getBlockState(cell);
        boolean container = state.hasBlockEntity() || level.getBlockEntity(cell) != null;
        boolean fluid = !state.getFluidState().isEmpty();
        VoxelShape shape = state.getCollisionShape(level, cell, CollisionContext.empty());
        boolean collision = shape != null && !shape.isEmpty();
        return WaterAccumulation.classifyPassage(true, true, support(level, cell), container, fluid, collision,
                state.isAir());
    }

    private static boolean enclosed(ServerLevel level, BlockPos waterCell) {
        if (!loaded(level, waterCell)) {
            return false;
        }
        for (Direction side : GUIDE_ORDER) {
            BlockPos neighbor = waterCell.relative(side);
            if (!loaded(level, neighbor)) {
                return false;
            }
            BlockState state = level.getBlockState(neighbor);
            if (!state.isFaceSturdy(level, neighbor, side.getOpposite())) {
                return false;
            }
        }
        return true;
    }

    private static boolean emptyCell(ServerLevel level, BlockPos waterCell) {
        if (!loaded(level, waterCell)) {
            return false;
        }
        BlockState state = level.getBlockState(waterCell);
        if (!state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()
                || level.getBlockEntity(waterCell) != null) {
            return false;
        }
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(waterCell),
                living -> living.isAlive() && !living.isSpectator()).isEmpty();
    }

    private static boolean support(ServerLevel level, BlockPos pos) {
        if (!loaded(level, pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
            return false;
        }
        if (state.getBlock() instanceof FarmBlock) {
            return true;
        }
        return state.isFaceSturdy(level, pos, Direction.UP);
    }

    private static boolean canEdit(ServerLevel level, ServerPlayer owner, BlockPos cell) {
        if (!editor(level, owner) || !owner.mayBuild()) {
            return false;
        }
        if (!loaded(level, cell)) {
            return false;
        }
        GameType mode = owner.gameMode.getGameModeForPlayer();
        if (mode.isBlockPlacingRestricted()) {
            return false;
        }
        return !owner.blockActionRestricted(level, cell, mode) && level.mayInteract(owner, cell);
    }

    private static boolean editor(ServerLevel level, ServerPlayer owner) {
        if (level == null || owner == null) {
            return false;
        }
        MinecraftServer server = level.getServer();
        boolean connected = owner.connection != null && !owner.hasDisconnected();
        boolean sameDimension = owner.serverLevel() == level;
        boolean sameServer = server != null && owner.getServer() == server;
        return WaterAccumulation.editorReady(owner.isAlive(), connected, sameDimension, sameServer,
                owner.isRemoved(), owner instanceof FakePlayer, owner.isSpectator());
    }

    /** 单格蓄水坑：这一格是空的，四面能拦住水，不是宽帘悬空的那一层。 */
    private static boolean pitCell(ServerLevel level, BlockPos cell) {
        if (!loaded(level, cell)) {
            return false;
        }
        BlockState state = level.getBlockState(cell);
        if (!state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()
                || level.getBlockEntity(cell) != null) {
            return false;
        }
        return enclosed(level, cell);
    }

    private static boolean realWaterSource(ServerLevel level, BlockPos waterCell) {
        return loaded(level, waterCell)
                && level.getFluidState(waterCell).isSource()
                && level.getFluidState(waterCell).is(FluidTags.WATER);
    }

    private static void retireAt(ServerLevel level, SpotKey spot, BlockPos ground,
                                 WaterAccumulation.Memory memory, long now) {
        WorldReactions.untrack(level, spot.owner(), ground, false);
        WaterAccumulation.Memory retired = WaterAccumulation.retireShallow(memory);
        if (WaterAccumulation.expired(retired, now)) {
            detach(spot);
            return;
        }
        SPOTS.put(spot, retired);
    }

    private static void retireShallow(ServerLevel level, UUID owner, BlockPos ground, SpotKey spot,
                                      WaterAccumulation.Memory memory, long now) {
        WorldReactions.untrack(level, owner, ground, false);
        WaterAccumulation.Memory retired = WaterAccumulation.retireShallow(memory);
        if (WaterAccumulation.expired(retired, now)) {
            drop(spot);
            return;
        }
        save(spot, retired);
    }

    private static boolean stillDomain(ServerLevel level, BlockPos waterCell) {
        return level.getBlockState(waterCell).getBlock() == StillDomainFluids.BLOCK.get();
    }

    private static int span(String name, int fallback) {
        int value = WorldRules.value(name, fallback);
        return value > 0 ? value : fallback;
    }

    private static void save(SpotKey spot, WaterAccumulation.Memory memory) {
        if (SPOTS.put(spot, memory) == null) {
            DRAIN.add(spot);
            spotGroups(spot.dimension()).add(spot.chunk(), spot);
        }
    }

    private static void drop(SpotKey spot) {
        detach(spot);
        DRAIN.remove(spot);
    }

    /** 从地图和区块桶拿掉，但不动轮转队列。队列自己的删除由 pump 完成。 */
    private static void detach(SpotKey spot) {
        if (SPOTS.remove(spot) == null) {
            return;
        }
        WaterAccumulation.ChunkIndex<SpotKey> index = GROUPS.get(spot.dimension());
        if (index == null) {
            return;
        }
        index.remove(spot.chunk(), spot);
        if (index.isEmpty()) {
            GROUPS.remove(spot.dimension());
        }
    }

    private static boolean retireOrDrop(MinecraftServer server, SpotKey spot) {
        ServerLevel level = server.getLevel(spot.dimension());
        WaterAccumulation.Memory memory = SPOTS.get(spot);
        if (level == null || memory == null) {
            detach(spot);
            return true;
        }
        BlockPos ground = BlockPos.of(spot.pos());
        long now = level.getGameTime();
        if (!loaded(level, ground) || WaterAccumulation.expired(memory, now)) {
            WorldReactions.untrack(level, spot.owner(), ground, false);
            detach(spot);
            return true;
        }
        if (WaterAccumulation.needsShallowRetirement(
                WorldRules.allows(level, WorldRules.Flag.TEMP_TERRAIN), memory, now)) {
            retireAt(level, spot, ground, memory, now);
            return !SPOTS.containsKey(spot);
        }
        return false;
    }

    private static WaterAccumulation.ChunkIndex<SpotKey> spotGroups(ResourceKey<Level> dimension) {
        return GROUPS.computeIfAbsent(dimension, key -> new WaterAccumulation.ChunkIndex<>());
    }

    private static LinkedHashSet<SpotKey> takeSpots(ResourceKey<Level> dimension, long chunk) {
        WaterAccumulation.ChunkIndex<SpotKey> index = GROUPS.get(dimension);
        if (index == null) {
            return null;
        }
        LinkedHashSet<SpotKey> group = index.take(chunk);
        if (index.isEmpty()) {
            GROUPS.remove(dimension);
        }
        return group;
    }

    private static void dropSpots(ServerLevel level, LinkedHashSet<SpotKey> group) {
        if (group == null) {
            return;
        }
        for (SpotKey spot : group) {
            SPOTS.remove(spot);
            DRAIN.remove(spot);
            WorldReactions.untrack(level, spot.owner(), BlockPos.of(spot.pos()), false);
        }
    }

    private static void dropProduced(ResourceKey<Level> dimension, long chunk) {
        WaterAccumulation.ChunkIndex<FluidKey> index = PRODUCED_GROUPS.get(dimension);
        if (index == null) {
            return;
        }
        LinkedHashSet<FluidKey> group = index.take(chunk);
        if (index.isEmpty()) {
            PRODUCED_GROUPS.remove(dimension);
        }
        if (group == null) {
            return;
        }
        for (FluidKey key : group) {
            PRODUCED.remove(key);
        }
    }

    private static void healProduced(ServerLevel level) {
        long[] removed = ProducedWaterLedger.reclaimLoaded(level, WaterAccumulation.REAP_LIMIT);
        for (long packed : removed) {
            forgetProduced(fluidKey(level, BlockPos.of(packed)));
        }
    }

    private static void rememberProduced(FluidKey key) {
        if (PRODUCED.put(key, Boolean.TRUE) == null) {
            producedGroups(key.dimension()).add(key.chunk(), key);
        }
    }

    private static void forgetProduced(FluidKey key) {
        if (PRODUCED.remove(key) == null) {
            return;
        }
        WaterAccumulation.ChunkIndex<FluidKey> index = PRODUCED_GROUPS.get(key.dimension());
        if (index == null) {
            return;
        }
        index.remove(key.chunk(), key);
        if (index.isEmpty()) {
            PRODUCED_GROUPS.remove(key.dimension());
        }
    }

    private static WaterAccumulation.ChunkIndex<FluidKey> producedGroups(ResourceKey<Level> dimension) {
        return PRODUCED_GROUPS.computeIfAbsent(dimension, key -> new WaterAccumulation.ChunkIndex<>());
    }

    private static void hint(ServerPlayer owner, BlockPos ground, long now) {
        HintKey hintKey = new HintKey(owner.getUUID(), ground.asLong());
        Long previous = HINTS.get(hintKey);
        if (previous != null && now - previous < HINT_GAP) {
            return;
        }
        HINTS.put(hintKey, now);
        owner.displayClientMessage(Component.literal("潜行后再浇这里，才会留下水源"), true);
    }

    private static void drip(ServerLevel level, BlockPos ground) {
        splash(level, ground.above(), 3);
        level.playSound(null, ground.above(), SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.BLOCKS, 0.25F, 1.2F);
    }

    private static void splash(ServerLevel level, BlockPos cell, int count) {
        level.sendParticles(ParticleTypes.SPLASH, cell.getX() + 0.5D, cell.getY() + 0.05D, cell.getZ() + 0.5D,
                count, 0.15D, 0.02D, 0.15D, 0.01D);
    }

    private static SpotKey key(ServerLevel level, UUID owner, BlockPos ground) {
        return new SpotKey(level.dimension(), owner, ground.asLong(),
                ChunkPos.asLong(ground.getX() >> 4, ground.getZ() >> 4));
    }

    private static FluidKey fluidKey(ServerLevel level, BlockPos waterCell) {
        return new FluidKey(level.dimension(), waterCell.asLong(),
                ChunkPos.asLong(waterCell.getX() >> 4, waterCell.getZ() >> 4));
    }

    private record SpotKey(ResourceKey<Level> dimension, UUID owner, long pos, long chunk) {
    }

    private record FluidKey(ResourceKey<Level> dimension, long pos, long chunk) {
    }

    private record HintKey(UUID owner, long pos) {
    }
}
