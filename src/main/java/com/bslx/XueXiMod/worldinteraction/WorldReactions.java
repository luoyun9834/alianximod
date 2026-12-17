package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.XueXiMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 水生木和水克火的局部试验。单侧关闭时不新增、不查询该侧。
 * 全关时不保留索引，也不做回收或名额后台。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class WorldReactions {
    private static final TrialLedger LEDGER = new TrialLedger();
    private static final TrialLedger.ModeHandoff HANDOFF = new TrialLedger.ModeHandoff();
    private static final TrialLedger.ModeHandoff.Modes MODES = new TrialLedger.ModeHandoff.Modes();
    private static final List<UUID> PLAYERS = new java.util.ArrayList<>();
    private static final Map<UUID, Integer> REMAINING = new ConcurrentHashMap<>();
    private static final WorldObservation OBSERVATION = new WorldObservation();
    private static int rotationStart;
    private static boolean rosterReady;
    private static boolean modesKnown;
    private static WorldRules.LinkMode woodMode = WorldRules.LinkMode.OFF;
    private static WorldRules.LinkMode fireMode = WorldRules.LinkMode.OFF;

    private WorldReactions() {
    }

    public static void track(ServerLevel level, UUID owner, BlockPos ground, boolean hot, long expiresAt) {
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        if (!sideOpen(hot) || !present(level, owner, ground)) {
            return;
        }
        TrialLedger.Admission admission = LEDGER.track(name(level), owner,
                ground.getX(), ground.getY(), ground.getZ(), hot, expiresAt, level.getGameTime());
        OBSERVATION.admission(admission.accepted(), admission.reason());
    }

    /** 只移除同维、同主、同冷热、同承托点的索引。关闭时也可以调用，重复移除没有副作用。 */
    public static void untrack(ServerLevel level, UUID owner, BlockPos ground, boolean hot) {
        if (level == null || owner == null || ground == null) {
            return;
        }
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        if (!TrialLedger.retirementLookup(sideOpen(false), sideOpen(true))) {
            return;
        }
        LEDGER.untrack(name(level), owner, ground.getX(), ground.getY(), ground.getZ(), hot);
    }

    public static <T> T chooseBank(ServerLevel level, ServerPlayer owner, BlockPos center, UUID member,
                                  java.util.function.Function<Direction, T> validate) {
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        if (level == null || owner == null || center == null || member == null || !sideOpen(false)) {
            return null;
        }
        OBSERVATION.attempt();
        if (!allowed(level, owner)) {
            OBSERVATION.skip("permission");
            return null;
        }
        if (TrialBudget.gate(true, peek(owner.getUUID()), false) == TrialBudget.Gate.BUDGET) {
            OBSERVATION.skip("budget");
            return null;
        }
        boolean[] loaded = new boolean[BankSelector.CELLS];
        int cursor = 0;
        for (int row = -1; row <= 1; row++) {
            for (int column = -1; column <= 1; column++) {
                loaded[cursor++] = present(level, owner.getUUID(), center.offset(column, 0, row));
            }
        }
        if (!BankSelector.complete(loaded)) {
            OBSERVATION.skip("unreliable");
            return null;
        }
        if (!reserve(owner.getUUID())) {
            OBSERVATION.skip("budget");
            return null;
        }
        long now = level.getGameTime();
        String dimension = name(level);
        TrialLedger.Attempt attempt = LEDGER.attempt(dimension, owner.getUUID(), member, now, "bank",
                center.getX(), center.getY(), center.getZ(), false, now, false);
        if (!attempt.queried()) {
            OBSERVATION.skip(attempt.reason());
            return null;
        }
        boolean[] world = new boolean[BankSelector.CELLS];
        boolean[] shallow = new boolean[BankSelector.CELLS];
        int sample = 0;
        for (int row = -1; row <= 1; row++) {
            for (int column = -1; column <= 1; column++) {
                world[sample++] = WorldWater.shallow(level, owner.getUUID(), center.offset(column, 0, row));
            }
        }
        if (LEDGER.fallBackBank(dimension, owner.getUUID(), center.getX(), center.getY(), center.getZ(),
                world, shallow, now)) {
            OBSERVATION.skip("unreliable");
            return null;
        }
        Direction direction = direction(BankSelector.select(shallow));
        T placed = null;
        boolean accepted = false;
        if (direction != null && validate != null) {
            placed = validate.apply(direction);
            accepted = placed != null;
        }
        WorldObservation.Effect effect = WorldObservation.bankEffect(
                woodMode == WorldRules.LinkMode.TRIAL, direction != null, accepted);
        OBSERVATION.record(effect, "bank");
        return effect.adopt() ? placed : null;
    }

    public static boolean quench(ServerLevel level, ServerPlayer owner, BlockPos ground, UUID member) {
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        if (level == null || owner == null || ground == null || member == null || !sideOpen(true)) {
            return false;
        }
        OBSERVATION.attempt();
        if (!loaded(level, ground)) {
            OBSERVATION.skip("unloaded");
            return false;
        }
        if (!allowed(level, owner)) {
            OBSERVATION.skip("permission");
            return false;
        }
        if (TrialBudget.gate(true, peek(owner.getUUID()), false) == TrialBudget.Gate.BUDGET) {
            OBSERVATION.skip("budget");
            return false;
        }
        if (!reserve(owner.getUUID())) {
            OBSERVATION.skip("budget");
            return false;
        }
        long now = level.getGameTime();
        String dimension = name(level);
        int x = ground.getX();
        int y = ground.getY();
        int z = ground.getZ();
        TrialLedger.Attempt attempt = LEDGER.attempt(dimension, owner.getUUID(), member, now, "quench",
                x, y, z, true, now, false);
        if (!attempt.queried()) {
            OBSERVATION.skip(attempt.reason());
            return false;
        }
        long token = LEDGER.version(dimension, owner.getUUID(), x, y, z, true);
        if (!LEDGER.matches(dimension, owner.getUUID(), x, y, z, true, token, now)) {
            OBSERVATION.skip("absent");
            return false;
        }
        if (LEDGER.overlap(dimension, x, y, z, true, now)) {
            OBSERVATION.skip("overlap");
            return false;
        }
        boolean canCool = WorldHeat.canCool(level, owner.getUUID(), ground);
        boolean trial = fireMode == WorldRules.LinkMode.TRIAL;
        if (!canCool) {
            OBSERVATION.record(WorldObservation.quenchEffect(trial, false, false), "quench");
            return false;
        }
        if (!trial) {
            OBSERVATION.record(WorldObservation.quenchEffect(false, true, false), "quench");
            return false;
        }
        if (!WorldHeat.cool(level, owner.getUUID(), ground)) {
            OBSERVATION.record(WorldObservation.quenchEffect(true, true, false), "quench");
            return false;
        }
        LEDGER.untrack(dimension, owner.getUUID(), x, y, z, true);
        OBSERVATION.record(WorldObservation.quenchEffect(true, true, true), "quench");
        return true;
    }

    public static WorldObservation observation() {
        return OBSERVATION;
    }

    public static String statusText() {
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        return WorldObservation.format(woodMode.name(), fireMode.name(), activeFaces(), OBSERVATION.snapshot());
    }

    public static int activeFaces() {
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        return LEDGER.size();
    }

    /** 配置线程只入队。不读写账本，也不在这里切换档位。 */
    public static void publishConfig(WorldRules.LinkMode wood, WorldRules.LinkMode fire, boolean unload) {
        HANDOFF.publish(label(wood), label(fire), unload);
    }

    public static void syncModes(WorldRules.LinkMode wood, WorldRules.LinkMode fire) {
        HANDOFF.consume(LEDGER, MODES, () -> REMAINING.clear());
        mirrorModes();
        TrialLedger.ModeHandoff.apply(LEDGER, MODES, label(wood), label(fire));
        mirrorModes();
    }

    public static void dropForReload() {
        HANDOFF.clear();
        LEDGER.clear();
        REMAINING.clear();
        MODES.knownOff();
        mirrorModes();
    }

    public static void clearForCheck() {
        HANDOFF.clear();
        MODES.reset();
        LEDGER.clear();
        PLAYERS.clear();
        REMAINING.clear();
        OBSERVATION.reset();
        rotationStart = 0;
        rosterReady = false;
        mirrorModes();
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.getServer() == null) {
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            LEDGER.openTick();
            return;
        }
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        if (!WorldRules.linksEnabled()) {
            REMAINING.clear();
            return;
        }
        MinecraftServer server = event.getServer();
        if (!rosterReady) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (!PLAYERS.contains(player.getUUID())) {
                    PLAYERS.add(player.getUUID());
                }
            }
            rosterReady = true;
        }
        int[] grants = TrialBudget.grant(PLAYERS, rotationStart);
        REMAINING.clear();
        for (int index = 0; index < PLAYERS.size(); index++) {
            REMAINING.put(PLAYERS.get(index), grants[index]);
        }
        if (!PLAYERS.isEmpty()) {
            rotationStart = Math.floorMod(rotationStart + 1, PLAYERS.size());
        }
        for (ServerLevel level : server.getAllLevels()) {
            String dimension = name(level);
            long now = level.getGameTime();
            OBSERVATION.reclaim(LEDGER.reclaimBudgeted(dimension, now));
            LEDGER.reclaimSeenBudgeted(dimension, now);
            LEDGER.reclaimOmissionsBudgeted(dimension, now);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !PLAYERS.contains(player.getUUID())) {
            PLAYERS.add(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!TrialLedger.logicalServerFirst(event.getEntity() instanceof ServerPlayer)) {
            return;
        }
        ServerPlayer player = (ServerPlayer) event.getEntity();
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        PLAYERS.remove(player.getUUID());
        REMAINING.remove(player.getUUID());
        LEDGER.retireOwner(player.getUUID());
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!TrialLedger.logicalServerFirst(event.getEntity() instanceof ServerPlayer)) {
            return;
        }
        ServerPlayer player = (ServerPlayer) event.getEntity();
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        LEDGER.retireOwnerDimension(event.getFrom().location().toString(), player.getUUID());
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!TrialLedger.logicalServerFirst(event.getLevel() instanceof ServerLevel)) {
            return;
        }
        ServerLevel level = (ServerLevel) event.getLevel();
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        LEDGER.unloadChunk(name(level), event.getChunk().getPos().x, event.getChunk().getPos().z);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (!TrialLedger.logicalServerFirst(event.getLevel() instanceof ServerLevel)) {
            return;
        }
        ServerLevel level = (ServerLevel) event.getLevel();
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        LEDGER.unloadDimension(name(level));
    }

    @SubscribeEvent
    public static void onTags(TagsUpdatedEvent event) {
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (!TrialLedger.logicalServerFirst(server != null && server.isSameThread())) {
            return;
        }
        syncModes(WorldRules.woodLink(), WorldRules.fireLink());
        LEDGER.clear();
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        clearRuntime();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        clearRuntime();
    }

    private static boolean sideOpen(boolean hot) {
        WorldRules.LinkMode mode = hot ? fireMode : woodMode;
        return TrialBudget.indexSide(mode.name());
    }

    private static boolean reserve(UUID owner) {
        Integer remaining = REMAINING.get(owner);
        if (remaining == null || remaining <= 0) {
            return false;
        }
        REMAINING.put(owner, remaining - 1);
        return true;
    }

    private static int peek(UUID owner) {
        Integer remaining = REMAINING.get(owner);
        return remaining == null ? 0 : remaining;
    }

    private static boolean allowed(ServerLevel level, ServerPlayer owner) {
        return owner.serverLevel() == level && !owner.isSpectator();
    }

    private static boolean present(ServerLevel level, UUID owner, BlockPos ground) {
        return level != null && owner != null && ground != null && loaded(level, ground);
    }

    private static boolean loaded(ServerLevel level, BlockPos ground) {
        return level.isLoaded(ground) && level.getWorldBorder().isWithinBounds(ground);
    }

    private static String name(ServerLevel level) {
        return level.dimension().location().toString();
    }

    private static Direction direction(String selected) {
        if (selected == null) {
            return null;
        }
        return switch (selected) {
            case "north" -> Direction.NORTH;
            case "east" -> Direction.EAST;
            case "south" -> Direction.SOUTH;
            case "west" -> Direction.WEST;
            default -> null;
        };
    }

    private static void clearRuntime() {
        HANDOFF.clear();
        MODES.reset();
        LEDGER.clear();
        PLAYERS.clear();
        REMAINING.clear();
        OBSERVATION.reset();
        rosterReady = false;
        rotationStart = 0;
        mirrorModes();
    }

    private static void mirrorModes() {
        woodMode = mode(MODES.wood());
        fireMode = mode(MODES.fire());
        modesKnown = MODES.known();
    }

    private static WorldRules.LinkMode mode(String name) {
        if ("TRIAL".equals(name)) {
            return WorldRules.LinkMode.TRIAL;
        }
        if ("OBSERVE".equals(name)) {
            return WorldRules.LinkMode.OBSERVE;
        }
        return WorldRules.LinkMode.OFF;
    }

    private static String label(WorldRules.LinkMode mode) {
        return mode == null ? "OFF" : mode.name();
    }
}

