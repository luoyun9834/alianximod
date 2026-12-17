package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.firecast.DamagePermission;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.status.fire.seed.FireSeedProduction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.common.util.FakePlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 单格热地。不改方块，不扫描世界，也不接管燎原、焚天和旧灼地火场。
 * 同一实例同时供触地和查询使用，避免落点和 hot/cool 分成两套状态。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class HeatRuntime {
    public static final HeatRuntime SHARED = new HeatRuntime();
    private static final String SCORCH_INSIGHT = "fire_scorch_field";
    private static HeatPlans.Capacity capacity = new HeatPlans.Capacity();
    private static HeatPlans.HurtGate hurts = new HeatPlans.HurtGate();
    private static final Map<ResourceKey<Level>, LevelHeat> LEVELS = new HashMap<>();
    private static boolean settling;

    private HeatRuntime() {
    }

    static boolean keepsFocus(ServerLevel level, ServerPlayer owner, BlockPos ground, UUID member,
                              HeatPlans.Focus focus) {
        if (!casterReady(level, owner)) return false;
        Cell cell = live(level, owner.getUUID(), ground);
        return cell != null && cell.material == HeatPlans.Material.ROCK && cell.plot.kind() == HeatPlans.Kind.EMBER
                && focus.sourceIs(cell.plot, member) && present(level, cell, level.getGameTime())
                && WorldInsights.active(owner, SCORCH_INSIGHT);
    }

    static boolean claimRing(ServerLevel level, ServerPlayer owner, UUID member) {
        return !settling && server(level) && casterReady(level, owner)
                && LEVELS.computeIfAbsent(level.dimension(), ignored -> new LevelHeat())
                .rings.claim(owner.getUUID(), member, 0L, level.getGameTime(), HeatPlans.COPY_MEMORY);
    }

    public void accept(WorldImpact impact) {
        accept(impact, null, 0, null);
    }

    void accept(WorldImpact impact, HeatPlans.Focus focus, int interval, HeatRing.Budget budget) {
        try {
            land(impact, focus, interval, budget);
        } finally {
            if (focus != null) focus.finish(impact.level().getGameTime());
        }
    }

    private void land(WorldImpact impact, HeatPlans.Focus focus, int interval, HeatRing.Budget budget) {
        if (settling || impact == null || impact.owner() == null || !server(impact.level())) {
            return;
        }
        ServerLevel level = impact.level();
        UUID ownerId = impact.owner().getUUID();
        ServerPlayer owner = listed(level, ownerId);
        if (!casterReady(level, owner)) {
            return;
        }
        if (!HeatPlans.acceptsContact(declared(impact, focus, budget), impact.manual(), impact.stage(), impact.member())) {
            return;
        }
        BlockPos ground = impact.pos();
        if (!level.isInWorldBounds(ground) || !level.isLoaded(ground)) {
            return;
        }
        BlockPos stable = ground.immutable();
        if (HeatPlans.rejectsSurface(false, false, !level.getWorldBorder().isWithinBounds(stable))) {
            return;
        }
        HeatPlans.Material material = HeatSurfaces.material(level.getBlockState(stable));
        if (material == null) {
            return;
        }
        if (!HeatSurfaces.exposed(level, stable, material != HeatPlans.Material.WATER)) {
            return;
        }
        long now = level.getGameTime();
        LevelHeat heat = LEVELS.computeIfAbsent(level.dimension(), ignored -> new LevelHeat());
        boolean fresh = heat.flashes.claim(ownerId, impact.member(), stable.asLong(), now,
                focus == null ? HeatPlans.COPY_MEMORY : focus.memory);
        if (!fresh && focus == null) return;
        HeatPlans.Plan plan = HeatPlans.plan(material, impact.stage(), WorldInsights.active(owner, SCORCH_INSIGHT));
        if (plan.kind() == HeatPlans.Kind.NONE) {
            return;
        }
        boolean hold = plan.persistent()
                && impact.face() == Direction.UP
                && WorldRules.allows(level, WorldRules.Flag.TEMP_TERRAIN);
        if (!hold) {
            if (fresh && (budget == null || budget.take(false))) show(level, point(impact, stable), plan);
            return;
        }
        int ticks = configured(plan.durationKey(), plan.fallbackTicks());
        if (ticks <= 0) return;
        CellKey key = new CellKey(ownerId, stable);
        Cell cell = heat.cells.get(key);
        if (cell != null && (!present(level, cell, now) || cell.material != material)) {
            discard(level, heat, cell, now, loadedExit(level, cell));
            cell = null;
        }
        if (focus != null && cell != null && plan.kind() == HeatPlans.Kind.EMBER
                && focus.sourceIs(cell.plot, impact.member())) {
            int beat = focus.beat(cell.plot, impact.member(), now, interval);
            if (beat == 2) show(level, anchor(stable), HeatPlans.Kind.SPARK);
            if (beat == 3 && focus.promote(cell.plot, now, configured("rockTicks", HeatPlans.FALLBACK_ROCK),
                    impact.seeded())) {
                WorldReactions.track(level, ownerId, stable, true, cell.plot.expiry());
                cell.shown = now;
                show(level, anchor(stable), cell.plot.kind());
            }
            return;
        }
        if (!fresh || (budget != null && !budget.take(true))) return;
        if (cell == null) {
            if (!capacity.reserve(ownerId, heat.chunks.facesIn(stable.getX() >> 4, stable.getZ() >> 4))) return;
            cell = new Cell(ownerId, stable, material, now);
            heat.cells.put(key, cell);
            heat.chunks.add(ownerId, stable.getX(), stable.getY(), stable.getZ());
            heat.owners.computeIfAbsent(stable, ignored -> new LinkedHashSet<>()).add(ownerId);
        }
        if (!HeatPlans.applyLanding(cell.plot, cell.seen, impact.member(), plan.kind(), now, ticks, impact.seeded())) {
            if (!cell.seen.occupied() && !cell.tracked) {
                discard(level, heat, cell, now, Discard.QUIET);
            }
            return;
        }
        if (focus != null && plan.kind() == HeatPlans.Kind.EMBER && cell.plot.kind() == HeatPlans.Kind.EMBER) {
            focus.bind(cell.plot, impact.member());
            focus.beat(cell.plot, impact.member(), now, interval);
        }
        share(heat, stable);
        WorldReactions.track(level, ownerId, stable, true, cell.plot.expiry());
        cell.tracked = true;
        cell.shown = now;
        display(level, cell, now, true, heat.cells.size());
    }

    public boolean hot(ServerLevel level, UUID owner, BlockPos ground) {
        Cell cell = live(level, owner, ground);
        return cell != null && present(level, cell, level.getGameTime());
    }

    public boolean canCool(ServerLevel level, UUID owner, BlockPos ground) {
        Cell cell = live(level, owner, ground);
        if (cell == null) {
            return false;
        }
        return coolable(level, cell, level.getGameTime());
    }

    public boolean cool(ServerLevel level, UUID owner, BlockPos ground) {
        Cell cell = live(level, owner, ground);
        if (cell == null) {
            return false;
        }
        long now = level.getGameTime();
        if (!coolable(level, cell, now)) {
            if (!present(level, cell, now)) {
                discard(level, cellHeat(level), cell, now, loadedExit(level, cell));
            }
            return false;
        }
        discard(level, cellHeat(level), cell, now, Discard.QUENCH);
        return true;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer() == null || LEVELS.isEmpty() || settling) {
            return;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            LevelHeat heat = LEVELS.get(level.dimension());
            if (heat == null) {
                continue;
            }
            long now = level.getGameTime();
            if (!heat.cells.isEmpty()) {
                tick(level, heat, now);
            }
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !server(level) || event.getChunk() == null) {
            return;
        }
        LevelHeat heat = LEVELS.get(level.dimension());
        if (heat == null) {
            return;
        }
        ChunkPos chunk = event.getChunk().getPos();
        List<HeatPlans.ChunkBook.Face> faces = heat.chunks.removeChunk(chunk.x, chunk.z);
        if (faces.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        for (int index = 0; index < faces.size(); index++) {
            HeatPlans.ChunkBook.Face face = faces.get(index);
            Cell cell = heat.cells.get(new CellKey(face.owner(), new BlockPos(face.x(), face.y(), face.z())));
            if (cell != null) {
                discard(level, heat, cell, now, Discard.QUIET);
            }
        }
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !server(level)) {
            return;
        }
        LevelHeat heat = LEVELS.remove(level.dimension());
        if (heat == null) {
            return;
        }
        for (Cell cell : new ArrayList<>(heat.cells.values())) {
            capacity.release(cell.owner);
            if (cell.tracked) {
                WorldReactions.untrack(level, cell.owner, cell.ground, true);
            }
        }
    }

    @SubscribeEvent
    public static void onStop(ServerStoppingEvent event) {
        if (event.getServer() != null) {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                LevelHeat heat = LEVELS.get(level.dimension());
                if (heat == null) {
                    continue;
                }
                for (Cell cell : heat.cells.values()) {
                    if (cell.tracked) {
                        WorldReactions.untrack(level, cell.owner, cell.ground, true);
                    }
                }
            }
        }
        LEVELS.clear();
        capacity = new HeatPlans.Capacity();
        hurts = new HeatPlans.HurtGate();
        settling = false;
    }

    private static void tick(ServerLevel level, LevelHeat heat, long now) {
        int interval = configured("hurtInterval", HeatPlans.FALLBACK_HURT);
        heat.interval = interval <= 0 ? HeatPlans.FALLBACK_HURT : interval;
        List<Cell> snapshot = new ArrayList<>(heat.cells.values());
        List<Cell> burning = new ArrayList<>();
        for (int index = 0; index < snapshot.size(); index++) {
            Cell cell = snapshot.get(index);
            if (heat.cells.get(new CellKey(cell.owner, cell.ground)) != cell) {
                continue;
            }
            if (!present(level, cell, now)) {
                discard(level, heat, cell, now, loadedExit(level, cell));
                continue;
            }
            display(level, cell, now, false, snapshot.size());
            if (cell.plot.priority(now) > 0 && WorldRules.allows(level, WorldRules.Flag.ENV_DAMAGE)) {
                burning.add(cell);
            }
        }
        burn(level, heat, burning, now, heat.interval);
    }

    private static void burn(ServerLevel level, LevelHeat heat, List<Cell> cells, long now, int interval) {
        if (cells.isEmpty() || settling) {
            return;
        }
        List<Offer> offers = new ArrayList<>();
        for (int index = 0; index < cells.size(); index++) {
            Cell cell = cells.get(index);
            if (!stillMapped(heat, cell)) {
                continue;
            }
            if (!present(level, cell, now)) {
                discard(level, heat, cell, now, loadedExit(level, cell));
                continue;
            }
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(cell.owner);
            if (!casterReady(level, owner)) {
                continue;
            }
            AABB box = new AABB(cell.ground.getX(), cell.ground.getY() + 0.95D, cell.ground.getZ(),
                    cell.ground.getX() + 1.0D, cell.ground.getY() + 2.0D, cell.ground.getZ() + 1.0D);
            List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive);
            for (int targetIndex = 0; targetIndex < targets.size(); targetIndex++) {
                LivingEntity target = targets.get(targetIndex);
                if (!DamagePermission.allows(owner, target) || !HeatPlans.mayBurn(true, true, targetReady(level, target),
                        WorldRules.allows(level, WorldRules.Flag.ENV_DAMAGE),
                        hurts.canAdmit(target.getUUID(), now, interval), HeatPlans.hopDamage(cell.plot.kind()))) {
                    continue;
                }
                offers.add(new Offer(cell, target, HeatPlans.hopDamage(cell.plot.kind()), cell.plot.priority(now)));
            }
        }
        offers.sort((left, right) -> Integer.compare(right.priority(), left.priority()));
        Set<Cell> seeded = new HashSet<>();
        settling = true;
        try {
            for (int index = 0; index < offers.size(); index++) {
                Offer offer = offers.get(index);
                Cell cell = offer.cell();
                LivingEntity target = offer.target();
                if (!stillMapped(heat, cell) || !present(level, cell, now)) {
                    if (stillMapped(heat, cell)) {
                        discard(level, heat, cell, now, loadedExit(level, cell));
                    }
                    continue;
                }
                ServerPlayer owner = listed(level, cell.owner);
                UUID targetId = offer.target().getUUID();
                if (owner == null || !DamagePermission.allows(owner, target) || !HeatPlans.mayBurn(true,
                        casterReady(level, owner), targetReady(level, target),
                        WorldRules.allows(level, WorldRules.Flag.ENV_DAMAGE),
                        hurts.canAdmit(targetId, now, interval), offer.hop())) {
                    continue;
                }
                if (!target.hurt(level.damageSources().inFire(), offer.hop())) {
                    continue;
                }
                if (!hurts.commit(targetId, now, interval)) {
                    continue;
                }
                owner = listed(level, cell.owner);
                boolean surfaceOpen = stillMapped(heat, cell) && present(level, cell, now);
                if (!surfaceOpen && stillMapped(heat, cell)) {
                    discard(level, heat, cell, now, loadedExit(level, cell));
                    surfaceOpen = false;
                }
                if (!HeatPlans.maySeed(true, surfaceOpen, casterReady(level, owner), targetReady(level, target),
                        WorldRules.allows(level, WorldRules.Flag.ENV_DAMAGE)) || owner == null || !seeded.add(cell)) {
                    continue;
                }
                if (cell.plot.canSeed(now) && cell.plot.takeSeed() > 0) {
                    FireSeedProduction.produce(target, owner, 1);
                }
            }
        } finally {
            settling = false;
        }
    }

    private static ServerPlayer listed(ServerLevel level, UUID ownerId) {
        if (!server(level) || ownerId == null) {
            return null;
        }
        return level.getServer().getPlayerList().getPlayer(ownerId);
    }

    private static boolean casterReady(ServerLevel level, ServerPlayer owner) {
        return HeatPlans.casterReady(owner != null, owner != null && owner.serverLevel() == level,
                owner != null && owner.isAlive(), owner != null && owner.isSpectator(),
                owner != null && (owner.isRemoved() || owner instanceof FakePlayer),
                owner != null && owner.connection != null && !owner.hasDisconnected());
    }

    private static boolean targetReady(ServerLevel level, LivingEntity target) {
        return HeatPlans.targetReady(target != null && target.level() == level, target != null && target.isAlive(),
                target == null || target.isRemoved());
    }

    private static boolean stillMapped(LevelHeat heat, Cell cell) {
        return cell != null && heat.cells.get(new CellKey(cell.owner, cell.ground)) == cell;
    }

    private static Discard loadedExit(ServerLevel level, Cell cell) {
        if (!level.isLoaded(cell.ground) || !HeatSurfaces.exposed(level, cell.ground, true)) {
            return Discard.QUIET;
        }
        return Discard.END;
    }

    private static Cell live(ServerLevel level, UUID owner, BlockPos ground) {
        if (!server(level) || owner == null || ground == null) {
            return null;
        }
        LevelHeat heat = LEVELS.get(level.dimension());
        return heat == null ? null : heat.cells.get(new CellKey(owner, ground.immutable()));
    }

    private static LevelHeat cellHeat(ServerLevel level) {
        return level == null ? null : LEVELS.get(level.dimension());
    }

    private static boolean present(ServerLevel level, Cell cell, long now) {
        if (cell == null || level == null) {
            return false;
        }
        boolean loaded = level.isLoaded(cell.ground);
        boolean sameMaterial = loaded && HeatSurfaces.material(level.getBlockState(cell.ground)) == cell.material;
        boolean exposed = loaded && HeatSurfaces.exposed(level, cell.ground, true);
        return exposed && HeatPlans.surfaceOpen(WorldRules.allows(level, WorldRules.Flag.TEMP_TERRAIN), loaded,
                level.isInWorldBounds(cell.ground), level.getWorldBorder().isWithinBounds(cell.ground), sameMaterial,
                now < cell.plot.expiry());
    }

    private static boolean coolable(ServerLevel level, Cell cell, long now) {
        return HeatPlans.mayCool(present(level, cell, now), cell.plot.coolable(true, true, true, now));
    }



    private static void discard(ServerLevel level, LevelHeat heat, Cell cell, long now, Discard mode) {
        if (heat == null || cell == null || heat.cells.remove(new CellKey(cell.owner, cell.ground)) == null) {
            return;
        }
        capacity.release(cell.owner);
        Set<UUID> owners = heat.owners.get(cell.ground);
        if (owners != null && owners.remove(cell.owner) && owners.isEmpty()) {
            heat.owners.remove(cell.ground);
        }
        heat.chunks.remove(cell.owner, cell.ground.getX(), cell.ground.getY(), cell.ground.getZ());
        share(heat, cell.ground);
        if (cell.tracked) {
            WorldReactions.untrack(level, cell.owner, cell.ground, true);
            cell.tracked = false;
        }
        if (level.isLoaded(cell.ground)) {
            HeatPlans.Retirement retirement = switch (mode) {
                case QUIET -> HeatPlans.Retirement.QUIET;
                case END -> HeatPlans.Retirement.END;
                case QUENCH -> HeatPlans.Retirement.QUENCH;
            };
            Vec3 at = anchor(cell.ground);
            if (HeatPlans.replayHeat(retirement)) {
                show(level, at, HeatPlans.Kind.EMBER);
            }
            if (HeatPlans.extinguishOnce(retirement)) {
                extinguish(level, at);
            }
        }
    }

    private static void share(LevelHeat heat, BlockPos ground) {
        Set<UUID> owners = heat.owners.get(ground);
        if (owners == null) {
            return;
        }
        boolean shared = owners.size() > 1;
        for (UUID owner : owners) {
            Cell cell = heat.cells.get(new CellKey(owner, ground));
            if (cell != null) {
                cell.plot.setFaceShared(shared);
            }
        }
    }

    private static int configured(String key, int fallback) {
        return HeatPlans.clampTicks(WorldRules.value(key, fallback), fallback);
    }

    private static boolean server(ServerLevel level) {
        return level != null && !level.isClientSide() && level.getServer() != null && level.getServer().isSameThread();
    }

    /** 声明只读 T 的能力入口。没有这份声明时，直接构造的接触不能落地。 */
    private static boolean declared(WorldImpact impact, HeatPlans.Focus focus, HeatRing.Budget budget) {
        ReleaseDefinition definition = ReleaseRegistry.get(impact.technique());
        return definition != null && definition.worldHeatContact() && definition.worldContactTier() == impact.stage()
                && definition.heatRing() == (budget != null) && (focus == null || definition.heatFocus());
    }

    private static Vec3 anchor(BlockPos ground) {
        return new Vec3(ground.getX() + 0.5D, ground.getY() + 1.02D, ground.getZ() + 0.5D);
    }

    private static Vec3 point(WorldImpact impact, BlockPos ground) {
        Vec3 point = impact.point();
        return Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z) ? point : anchor(ground);
    }

    private static void display(ServerLevel level, Cell cell, long now, boolean first, int count) {
        boolean grass = cell.plot.kind() == HeatPlans.Kind.OPEN_FIRE;
        boolean weak = cell.plot.weak(now);
        int gap = grass && !weak ? 5 : 10;
        int phase = Math.floorMod(cell.ground.hashCode(), 997);
        if (grass && count > 32) gap *= count > 128 ? 4 : 2;
        if (!first && (now == cell.shown || (now + phase) % gap != 0)) return;
        cell.shown = now;
        Vec3 point = anchor(cell.ground);
        if (!grass) {
            show(level, point, cell.plot.kind());
            return;
        }
        boolean sparse = count > 32;
        if (weak) {
            long left = cell.plot.expiry() - now;
            level.sendParticles(ParticleTypes.SMALL_FLAME, point.x, point.y, point.z,
                    sparse ? 1 : 1 + (int) (left / 20), 0.21, 0.05, 0.21, 0.002);
            if (!sparse || phase % 4 == 0) {
                level.sendParticles(left > 30 ? ParticleTypes.SMOKE : ParticleTypes.ASH,
                        point.x, point.y, point.z, 1, 0.2, 0.06, 0.2, 0.003);
            }
            return;
        }
        point = point.add(0, 0.08, 0);
        level.sendParticles(ParticleTypes.FLAME, point.x, point.y, point.z,
                sparse ? 7 : first ? 16 : 11, 0.27, 0.18, 0.27, 0.012);
        if (first && (!sparse || phase % 4 == 0)) {
            level.sendParticles(ParticleTypes.SMOKE, point.x, point.y, point.z, 3, 0.22, 0.1, 0.22, 0.012);
            level.sendParticles(ParticleTypes.SMALL_FLAME, point.x, point.y, point.z, 2, 0.18, 0.15, 0.18, 0.04);
        }
    }

    private static void show(ServerLevel level, Vec3 at, HeatPlans.Plan plan) {
        show(level, at, plan.kind());
        if (plan.evaporateShallow()) {
            level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 10, 0.25D, 0.2D, 0.25D, 0.02D);
        }
    }

    private static void show(ServerLevel level, Vec3 at, HeatPlans.Kind kind) {
        switch (kind) {
            case OPEN_FIRE -> level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 8, 0.25D, 0.15D, 0.25D, 0.01D);
            case HOT_SOIL -> level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 4, 0.2D, 0.05D, 0.2D, 0.0D);
            case HOT_ROCK -> level.sendParticles(DustParticleOptions.REDSTONE, at.x, at.y, at.z, 6, 0.25D, 0.05D, 0.25D, 0.0D);
            case EMBER, SCORCH -> level.sendParticles(kind == HeatPlans.Kind.SCORCH ? ParticleTypes.ASH : ParticleTypes.SMOKE,
                    at.x, at.y, at.z, 4, 0.18D, 0.03D, 0.18D, 0.0D);
            case SPARK -> level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 2, 0.05D, 0.05D, 0.05D, 0.02D);
            case STEAM -> level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 8, 0.2D, 0.15D, 0.2D, 0.01D);
            default -> {
            }
        }
    }

    private static void extinguish(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 6, 0.2D, 0.1D, 0.2D, 0.02D);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    private enum Discard {
        QUIET,
        END,
        QUENCH
    }

    private static final class LevelHeat {
        private final Map<CellKey, Cell> cells = new HashMap<>();
        private final Map<BlockPos, Set<UUID>> owners = new HashMap<>();
        private final HeatPlans.ChunkBook chunks = new HeatPlans.ChunkBook();
        private final HeatPlans.FlashBook flashes = new HeatPlans.FlashBook();
        private final HeatPlans.FlashBook rings = new HeatPlans.FlashBook();

        private int interval = HeatPlans.FALLBACK_HURT;
    }

    private static final class Cell {
        private final UUID owner;
        private final BlockPos ground;
        private final HeatPlans.Material material;
        private final HeatPlans.Plot plot = new HeatPlans.Plot();
        private final HeatPlans.FaceSeen seen = new HeatPlans.FaceSeen();
        private boolean tracked;
        private long shown;

        private Cell(UUID owner, BlockPos ground, HeatPlans.Material material, long shown) {
            this.owner = owner;
            this.ground = ground;
            this.material = material;
            this.shown = shown;
        }
    }

    private record CellKey(UUID owner, BlockPos ground) {
    }

    private record Offer(Cell cell, LivingEntity target, int hop, int priority) {
    }
}
