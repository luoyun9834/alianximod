package com.bslx.XueXiMod.worldinteraction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 金针听脉。只读命中面与其六个共面邻格，不加载区块、不存矿脉。
 */
@Mod.EventBusSubscriber(modid = "xueximod", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WorldMinerals {
    public static final String ORE_ECHO = "metal_needle";
    public static final int GLOBAL_DECISIONS_PER_TICK = 8;
    public static final int GLOBAL_SAMPLES_PER_TICK = 56;

    public enum Family {
        IRON("ore_family_iron"),
        COPPER("ore_family_copper"),
        GOLD("ore_family_gold"),
        DIAMOND("ore_family_diamond"),
        EMERALD("ore_family_emerald"),
        ARS("ore_family_ars");

        private final String path;

        Family(String path) {
            this.path = path;
        }

        public String path() {
            return path;
        }
    }

    public enum Cue {
        NONE,
        EDGE,
        INWARD,
        BOTH,
        EXHAUSTED
    }

    public record VeinView(boolean registered, boolean conflicted, String family) {
        public static VeinView clear() {
            return new VeinView(false, false, "");
        }

        public static VeinView family(String family) {
            return new VeinView(family != null && !family.isBlank(), false, family == null ? "" : family);
        }

        public static VeinView conflict() {
            return new VeinView(false, true, "");
        }
    }

    public record FaceReport(
            boolean reported,
            boolean exhausted,
            boolean up,
            boolean down,
            boolean left,
            boolean right,
            boolean inward) {
        public static FaceReport silent() {
            return new FaceReport(false, false, false, false, false, false, false);
        }

        public static FaceReport exhaustedReport() {
            return new FaceReport(true, true, false, false, false, false, false);
        }

        public Cue cue() {
            if (!reported) {
                return Cue.NONE;
            }
            if (exhausted) {
                return Cue.EXHAUSTED;
            }
            if ((up || down || left || right) && inward) {
                return Cue.BOTH;
            }
            if (inward) {
                return Cue.INWARD;
            }
            return Cue.EDGE;
        }
    }

    public interface OreLookup {
        VeinView inspect(BlockPos pos);
    }

    private static final class Catalog {
        private final Map<ResourceLocation, String> families;
        private final Set<ResourceLocation> conflicts;
        private final boolean usable;

        private Catalog(Map<ResourceLocation, String> families, Set<ResourceLocation> conflicts, boolean usable) {
            this.families = families;
            this.conflicts = conflicts;
            this.usable = usable;
        }

        private static Catalog empty(boolean usable) {
            return new Catalog(Map.of(), Set.of(), usable);
        }

        private VeinView view(ResourceLocation blockId) {
            if (!usable || blockId == null) {
                return VeinView.clear();
            }
            if (conflicts.contains(blockId)) {
                return VeinView.conflict();
            }
            String family = families.get(blockId);
            return family == null ? VeinView.clear() : VeinView.family(family);
        }
    }

    private static volatile Catalog catalog = Catalog.empty(false);
    private static final MetalEarthRules.EchoBudget ADMISSION = new MetalEarthRules.EchoBudget();

    private WorldMinerals() {
    }

    public static void hit(WorldImpact impact) {
        if (impact == null || !impact.manual() || !ORE_ECHO.equals(impact.technique())) {
            return;
        }
        ServerLevel level = impact.level();
        ServerPlayer owner = impact.owner();
        if (level == null || owner == null || impact.pos() == null || impact.face() == null || impact.point() == null) {
            return;
        }
        if (!casterReady(level, owner) || !WorldRules.allows(level, WorldRules.Flag.ORE_ECHO)) {
            return;
        }
        long now = level.getGameTime();
        String actor = owner.getUUID().toString();
        int interval = WorldRules.value("echoInterval", 10);
        if (ADMISSION.cooling(actor, now)) {
            return;
        }
        Direction face = impact.face();
        BlockPos struckPos = impact.pos();
        BlockPos outside = struckPos.relative(face);
        if (!readable(level, owner, struckPos) || !readable(level, owner, outside) || !casterReady(level, owner)) {
            return;
        }
        boolean probed = ADMISSION.beginProbe(now);
        boolean sampled = probed && ADMISSION.sample();
        if (!MetalEarthRules.countOutsideRead(probed, sampled) || !casterReady(level, owner)) {
            return;
        }
        if (!outsideIsVisibleGap(level, outside)) {
            return;
        }
        if (!casterReady(level, owner) || !ADMISSION.sample()) {
            return;
        }
        VeinView struck = inspectLoaded(level, struckPos);
        if (!MetalEarthRules.chargeFormal(true, true, struck.registered() && !struck.conflicted())) {
            return;
        }
        if (!ADMISSION.commit(actor, now, interval) || !casterReady(level, owner)) {
            return;
        }
        Map<Direction, Boolean> links = new EnumMap<>(Direction.class);
        boolean complete = true;
        int neighborReads = 0;
        for (Direction direction : Direction.values()) {
            if (direction == face) {
                links.put(direction, MetalEarthRules.sameFamilyLink(true, false, false, struck.family(), ""));
                continue;
            }
            BlockPos neighbor = struckPos.relative(direction);
            boolean withinRead = MetalEarthRules.listenSamples(true, true, neighborReads + 1)
                    <= MetalEarthRules.EchoBudget.READ_LIMIT;
            if (!readable(level, owner, neighbor) || !withinRead || !ADMISSION.sample()) {
                complete = false;
                links.put(direction, false);
                continue;
            }
            neighborReads++;
            VeinView adjacent = inspectLoaded(level, neighbor);
            links.put(direction, MetalEarthRules.sameFamilyLink(
                    false, adjacent.registered(), adjacent.conflicted(), struck.family(), adjacent.family()));
            if (adjacent.conflicted()) {
                complete = false;
            }
        }
        if (!complete || !casterReady(level, owner)) {
            return;
        }
        FaceReport report = project(face, links);
        if (!report.reported()) {
            return;
        }
        show(level, owner, impact, face, report);
    }

    public static FaceReport project(Direction face, Map<Direction, Boolean> links) {
        if (face == null || links == null || links.size() != Direction.values().length) {
            return FaceReport.silent();
        }
        Direction up = face == Direction.UP || face == Direction.DOWN ? Direction.SOUTH : Direction.UP;
        Direction down = up.getOpposite();
        Direction left = horizontalLeft(face);
        Direction right = left.getOpposite();
        boolean edge = Boolean.TRUE.equals(links.get(up))
                || Boolean.TRUE.equals(links.get(down))
                || Boolean.TRUE.equals(links.get(left))
                || Boolean.TRUE.equals(links.get(right));
        boolean inward = Boolean.TRUE.equals(links.get(face.getOpposite()));
        boolean any = edge || inward || Boolean.TRUE.equals(links.get(face));
        if (!any) {
            return FaceReport.exhaustedReport();
        }
        return new FaceReport(
                true,
                false,
                Boolean.TRUE.equals(links.get(up)),
                Boolean.TRUE.equals(links.get(down)),
                Boolean.TRUE.equals(links.get(left)),
                Boolean.TRUE.equals(links.get(right)),
                inward);
    }

    public static FaceReport judge(
            boolean manual,
            boolean oreFace,
            boolean outsideOpen,
            boolean admitted,
            boolean faceConflict,
            Map<Direction, Boolean> sameFamily,
            Set<Direction> conflicts) {
        if (!manual || !oreFace || !outsideOpen || !admitted || faceConflict) {
            return FaceReport.silent();
        }
        if (conflicts != null && !conflicts.isEmpty()) {
            return FaceReport.silent();
        }
        Map<Direction, Boolean> links = new EnumMap<>(Direction.class);
        for (Direction direction : Direction.values()) {
            links.put(direction, sameFamily != null && Boolean.TRUE.equals(sameFamily.get(direction)));
        }
        return project(Direction.NORTH, links);
    }

    public static Catalog compile(Map<ResourceLocation, List<String>> membership) {
        Map<ResourceLocation, String> accepted = new HashMap<>();
        Set<ResourceLocation> conflicts = new HashSet<>();
        if (membership != null) {
            for (Map.Entry<ResourceLocation, List<String>> entry : membership.entrySet()) {
                Set<String> families = new HashSet<>();
                if (entry.getValue() != null) {
                    for (String family : entry.getValue()) {
                        if (family != null && !family.isBlank()) {
                            families.add(family);
                        }
                    }
                }
                if (families.size() == 1) {
                    accepted.put(entry.getKey(), families.iterator().next());
                } else if (families.size() > 1) {
                    conflicts.add(entry.getKey());
                }
            }
        }
        return new Catalog(Map.copyOf(accepted), Set.copyOf(conflicts), true);
    }

    public static boolean admitsDirection(ResourceLocation blockId, Catalog tested) {
        return tested != null && tested.view(blockId).registered() && !tested.view(blockId).conflicted();
    }

    @SubscribeEvent
    public static void onTags(TagsUpdatedEvent event) {
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
            return;
        }
        replaceFromRegistry();
        ADMISSION.clear();
    }

    public static void replaceFromRegistry() {
        Map<ResourceLocation, List<String>> membership = new HashMap<>();
        for (Family family : Family.values()) {
            TagKey<Block> key = TagKey.create(Registries.BLOCK, new ResourceLocation("xueximod", family.path()));
            for (Block block : ForgeRegistries.BLOCKS.tags().getTag(key)) {
                ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
                if (id != null) {
                    membership.computeIfAbsent(id, ignored -> new ArrayList<>()).add(family.path());
                }
            }
        }
        catalog = compile(membership);
    }

    public static void replaceCatalogForTest(Map<ResourceLocation, List<String>> membership) {
        catalog = compile(membership);
    }

    public static void clearAdmissionForTest() {
        ADMISSION.clear();
    }

    private static VeinView inspectLoaded(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return catalog.view(id);
    }

    private static boolean readable(ServerLevel level, ServerPlayer owner, BlockPos pos) {
        if (pos == null) {
            return MetalEarthRules.cellReadable(false, false, false);
        }
        boolean loaded = level.isLoaded(pos);
        boolean inBounds = level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos);
        if (!loaded || !inBounds) {
            return MetalEarthRules.cellReadable(loaded, inBounds, false);
        }
        boolean permitted = !owner.blockActionRestricted(level, pos, owner.gameMode.getGameModeForPlayer())
                && level.mayInteract(owner, pos);
        return MetalEarthRules.cellReadable(true, true, permitted);
    }

    private static boolean casterReady(ServerLevel level, ServerPlayer owner) {
        boolean alive = owner.isAlive();
        boolean connected = owner.connection != null && !owner.hasDisconnected();
        boolean sameDimension = owner.serverLevel() == level;
        boolean valid = !(owner instanceof FakePlayer) && !owner.isRemoved();
        return MetalEarthRules.echoActor(alive, connected, sameDimension, valid);
    }

    private static Direction horizontalLeft(Direction face) {
        return switch (face) {
            case NORTH -> Direction.EAST;
            case SOUTH -> Direction.WEST;
            case WEST -> Direction.NORTH;
            case EAST -> Direction.SOUTH;
            case UP -> Direction.EAST;
            case DOWN -> Direction.WEST;
        };
    }
    private static boolean outsideIsVisibleGap(ServerLevel level, BlockPos outside) {
        if (!level.isLoaded(outside) || !level.isInWorldBounds(outside)) {
            return false;
        }
        BlockState state = level.getBlockState(outside);
        FluidState fluid = state.getFluidState();
        return state.isAir() && fluid.isEmpty() && state.getCollisionShape(level, outside).isEmpty();
    }

    private static void show(ServerLevel level, ServerPlayer owner, WorldImpact impact, Direction face, FaceReport report) {
        var point = impact.point();
        if (report.exhausted()) {
            owner.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.45F, 1.6F);
            level.sendParticles(owner, net.minecraft.core.particles.ParticleTypes.WAX_OFF,
                    false, point.x, point.y, point.z, 4, 0.04D, 0.04D, 0.04D, 0.0D);
            return;
        }
        Direction up = face == Direction.UP || face == Direction.DOWN ? Direction.SOUTH : Direction.UP;
        Direction left = horizontalLeft(face);
        Direction right = left.getOpposite();
        if (report.up()) {
            spark(level, owner, point, up);
        }
        if (report.down()) {
            spark(level, owner, point, up.getOpposite());
        }
        if (report.left()) {
            spark(level, owner, point, right.getOpposite());
        }
        if (report.right()) {
            spark(level, owner, point, right);
        }
        if (report.inward()) {
            level.sendParticles(owner, net.minecraft.core.particles.ParticleTypes.END_ROD,
                    false, point.x, point.y, point.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private static void spark(ServerLevel level, ServerPlayer owner, net.minecraft.world.phys.Vec3 point, Direction edge) {
        double distance = 0.28D;
        level.sendParticles(owner, net.minecraft.core.particles.ParticleTypes.WAX_ON, false,
                point.x + edge.getStepX() * distance,
                point.y + edge.getStepY() * distance,
                point.z + edge.getStepZ() * distance,
                2, 0.01D, 0.01D, 0.01D, 0.0D);
    }


    public static List<String> familiesForTest() {
        List<String> names = new ArrayList<>();
        Collections.addAll(names, "iron", "copper", "gold", "diamond", "emerald", "ars");
        return List.copyOf(names);
    }
}
