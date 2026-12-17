package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.terrain.BatchTerrainBreakSwitch;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * 世界改地开关和可调时长。数值未加载时使用守则基线。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WorldRules {
    public static final String CONFIG_FILE = "xueximod-world.toml";
    public static final int VALUE_LIMIT = 1_000_000;

    public enum Flag {
        BREAK_EXISTING,
        CREATE_WATER,
        SPREAD_FIRE,
        PERMANENT_EARTH,
        TEMP_TERRAIN,
        ENV_DAMAGE,
        ORE_ECHO,
        ORE_GUARD
    }

    public enum LinkMode {
        OFF,
        OBSERVE,
        TRIAL
    }

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    private static final ForgeConfigSpec.BooleanValue BREAK_EXISTING = BUILDER
            .comment("Singleplayer permission to break existing blocks. The old breakExistingBlocks gate still applies everywhere.")
            .define("breakExistingBlocks", true);
    private static final ForgeConfigSpec.BooleanValue CREATE_WATER = BUILDER
            .comment("Singleplayer permission to create a real water source.")
            .define("createWater", true);
    private static final ForgeConfigSpec.BooleanValue SPREAD_FIRE = BUILDER
            .comment("Whether technique contact may start vanilla fire spread. Default off in every preset.")
            .define("spreadFire", false);
    private static final ForgeConfigSpec.BooleanValue PERMANENT_EARTH = BUILDER
            .comment("Singleplayer permission to add permanent earth.")
            .define("permanentEarth", true);
    private static final ForgeConfigSpec.BooleanValue TEMP_TERRAIN = BUILDER
            .define("temporaryTerrain", true);
    private static final ForgeConfigSpec.BooleanValue ENV_DAMAGE = BUILDER
            .define("environmentDamage", true);
    private static final ForgeConfigSpec.BooleanValue ORE_ECHO = BUILDER
            .comment("Singleplayer permission for ore echo. Dedicated servers stay off unless multiplayerOreEcho is enabled.")
            .define("oreEcho", true);
    private static final ForgeConfigSpec.BooleanValue MULTI_ORE_ECHO = BUILDER
            .comment("Explicit host permission for ore echo while the world is open to other players.")
            .define("multiplayerOreEcho", false);
    private static final ForgeConfigSpec.BooleanValue MULTI_BREAK = BUILDER
            .comment("Explicit host permission to break existing blocks while the world is open to other players. The old break gate still applies.")
            .define("multiplayerBreakExisting", false);
    private static final ForgeConfigSpec.BooleanValue MULTI_WATER = BUILDER
            .comment("Explicit host permission to create real water while the world is open to other players.")
            .define("multiplayerCreateWater", false);
    private static final ForgeConfigSpec.BooleanValue MULTI_EARTH = BUILDER
            .comment("Explicit host permission to add permanent earth while the world is open to other players.")
            .define("multiplayerPermanentEarth", false);
    private static final ForgeConfigSpec.BooleanValue ORE_GUARD = BUILDER
            .define("oreGuard", true);
    private static final ForgeConfigSpec.EnumValue<LinkMode> WOOD_LINK = BUILDER
            .comment("Water-grows-wood trial. OFF builds no trial index.")
            .defineEnum("woodLink", LinkMode.OFF);
    private static final ForgeConfigSpec.EnumValue<LinkMode> FIRE_LINK = BUILDER
            .comment("Water-quenches-fire trial. OFF builds no trial index.")
            .defineEnum("fireLink", LinkMode.OFF);

    private static final String[] KEYS = {
            "wetTicks", "shallowTicks", "grassTicks", "soilTicks", "rockTicks",
            "emberTicks", "hurtInterval", "ridgeTicks", "compactTicks", "echoInterval"
    };
    private static final int[] LEGACY = {120, 200, 60, 120, 180, 60, 60, 120, 240, 10};
    private static final int[] BASELINE = {120, 200, 160, 120, 180, 60, 60, 120, 240, 10};
    private static final ForgeConfigSpec.IntValue[] CONFIGURED = new ForgeConfigSpec.IntValue[KEYS.length];
    public static final ForgeConfigSpec SPEC;

    private static volatile boolean loaded;
    private static volatile boolean breakExisting = true;
    private static volatile boolean createWater = true;
    private static volatile boolean spreadFire;
    private static volatile boolean permanentEarth = true;
    private static volatile boolean temporaryTerrain = true;
    private static volatile boolean environmentDamage = true;
    private static volatile boolean oreEcho = true;
    private static volatile boolean multiplayerOreEcho;
    private static volatile boolean multiplayerBreakExisting;
    private static volatile boolean multiplayerCreateWater;
    private static volatile boolean multiplayerPermanentEarth;
    private static volatile boolean oreGuard = true;
    private static volatile LinkMode woodLink = LinkMode.OFF;
    private static volatile LinkMode fireLink = LinkMode.OFF;
    private static final int[] DURATIONS = BASELINE.clone();

    static {
        for (int index = 0; index < KEYS.length; index++) {
            CONFIGURED[index] = ticks(KEYS[index], BASELINE[index]);
        }
        SPEC = BUILDER.build();
    }

    private WorldRules() {
    }

    public static boolean allows(ServerLevel level, Flag flag) {
        if (level == null || flag == null) {
            return false;
        }
        return switch (flag) {
            case BREAK_EXISTING -> BatchTerrainBreakSwitch.allowsBreakingExisting()
                    && (sharedWorld(level) ? multiplayerBreakExisting : breakExisting);
            case CREATE_WATER -> sharedWorld(level) ? multiplayerCreateWater : createWater;
            case SPREAD_FIRE -> spreadFire;
            case PERMANENT_EARTH -> sharedWorld(level) ? multiplayerPermanentEarth : permanentEarth;
            case TEMP_TERRAIN -> temporaryTerrain;
            case ENV_DAMAGE -> environmentDamage;
            case ORE_ECHO -> sharedWorld(level) ? multiplayerOreEcho : oreEcho;
            case ORE_GUARD -> oreGuard;
        };
    }

    public static int value(String key, int fallback) {
        int safeFallback = clamp(fallback);
        if (!loaded || key == null) {
            return baseline(key, safeFallback);
        }
        int index = index(key);
        return index < 0 ? safeFallback : DURATIONS[index];
    }

    public static LinkMode woodLink() {
        return woodLink;
    }

    public static LinkMode fireLink() {
        return fireLink;
    }

    public static boolean linksEnabled() {
        return woodLink != LinkMode.OFF || fireLink != LinkMode.OFF;
    }

    public static boolean loaded() {
        return loaded;
    }

    public static void applyForCheck(boolean configurationLoaded, LinkMode wood, LinkMode fire,
                                     boolean breaking, boolean water, boolean fireSpread, boolean earth,
                                     boolean temporary, boolean damage, boolean echo, boolean sharedEcho,
                                     boolean guard, boolean sharedBreak, boolean sharedWater, boolean sharedEarth,
                                     int[] durations) {
        loaded = configurationLoaded;
        breakExisting = breaking;
        createWater = water;
        spreadFire = fireSpread;
        permanentEarth = earth;
        temporaryTerrain = temporary;
        environmentDamage = damage;
        oreEcho = echo;
        multiplayerOreEcho = sharedEcho;
        multiplayerBreakExisting = sharedBreak;
        multiplayerCreateWater = sharedWater;
        multiplayerPermanentEarth = sharedEarth;
        oreGuard = guard;
        woodLink = wood == null ? LinkMode.OFF : wood;
        fireLink = fire == null ? LinkMode.OFF : fire;
        readDurations(durations);
    }

    private static void readDurations(int[] durations) {
        System.arraycopy(BASELINE, 0, DURATIONS, 0, BASELINE.length);
        if (durations == null || java.util.Arrays.equals(durations, LEGACY)) {
            return;
        }
        for (int index = 0; index < DURATIONS.length && index < durations.length; index++) {
            DURATIONS[index] = clamp(durations[index]);
        }
    }

    public static void resetForCheck() {
        applyForCheck(false, LinkMode.OFF, LinkMode.OFF,
                true, true, false, true, true, true, true, false, true, false, false, false, null);
    }

    @SubscribeEvent
    public static void onLoad(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) {
            return;
        }
        if (event instanceof ModConfigEvent.Unloading) {
            resetForCheck();
            WorldReactions.publishConfig(LinkMode.OFF, LinkMode.OFF, true);
            return;
        }
        if (!(event instanceof ModConfigEvent.Loading) && !(event instanceof ModConfigEvent.Reloading)) {
            return;
        }
        breakExisting = BREAK_EXISTING.get();
        createWater = CREATE_WATER.get();
        spreadFire = SPREAD_FIRE.get();
        permanentEarth = PERMANENT_EARTH.get();
        temporaryTerrain = TEMP_TERRAIN.get();
        environmentDamage = ENV_DAMAGE.get();
        oreEcho = ORE_ECHO.get();
        multiplayerOreEcho = MULTI_ORE_ECHO.get();
        multiplayerBreakExisting = MULTI_BREAK.get();
        multiplayerCreateWater = MULTI_WATER.get();
        multiplayerPermanentEarth = MULTI_EARTH.get();
        oreGuard = ORE_GUARD.get();
        woodLink = WOOD_LINK.get();
        fireLink = FIRE_LINK.get();
        int[] values = new int[KEYS.length];
        boolean complete = true;
        for (int index = 0; index < CONFIGURED.length; index++) {
            complete &= event.getConfig().getConfigData().contains(KEYS[index]);
            values[index] = CONFIGURED[index].get();
        }
        if (complete) {
            readDurations(values);
        } else {
            System.arraycopy(values, 0, DURATIONS, 0, values.length);
        }
        loaded = true;
        WorldReactions.publishConfig(woodLink, fireLink, false);
    }

    private static boolean sharedWorld(ServerLevel level) {
        if (level == null) {
            return true;
        }
        MinecraftServer server = level.getServer();
        if (server == null) {
            return TrialBudget.sharedServer(null, null);
        }
        return TrialBudget.sharedServer(server.isDedicatedServer(), server.isPublished());
    }

    private static ForgeConfigSpec.IntValue ticks(String key, int baseline) {
        return BUILDER.comment("Baseline " + baseline + " ticks.")
                .defineInRange(key, baseline, 1, VALUE_LIMIT);
    }

    private static int baseline(String key, int fallback) {
        int index = index(key);
        if (index < 0) {
            return fallback;
        }
        return BASELINE[index];
    }

    private static int index(String key) {
        return switch (key) {
            case "wetTicks" -> 0;
            case "shallowTicks" -> 1;
            case "grassTicks" -> 2;
            case "soilTicks" -> 3;
            case "rockTicks" -> 4;
            case "emberTicks" -> 5;
            case "hurtInterval" -> 6;
            case "ridgeTicks" -> 7;
            case "compactTicks" -> 8;
            case "echoInterval" -> 9;
            default -> -1;
        };
    }

    private static int clamp(int value) {
        if (value < 1) {
            return 1;
        }
        return Math.min(value, VALUE_LIMIT);
    }
}
