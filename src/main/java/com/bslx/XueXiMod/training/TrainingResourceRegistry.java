package com.bslx.XueXiMod.training;

import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import com.bslx.XueXiMod.status.WetnessState;
import com.bslx.XueXiMod.status.fire.furnace.FurnaceService;
import com.bslx.XueXiMod.status.fire.seed.FireSeedState;
import com.bslx.XueXiMod.status.wood.resource.FlowerKind;
import com.bslx.XueXiMod.status.wood.resource.PetalCensus;
import com.bslx.XueXiMod.status.wood.resource.SuihuaSnapshot;
import com.bslx.XueXiMod.status.wood.resource.WoodReject;
import com.bslx.XueXiMod.status.wood.resource.WoodResourceService;
import com.bslx.XueXiMod.status.wood.vine.VineMarkSpectrum;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** 右键资源栏。新增资源只注册一个提供者，不改傀儡交互。 */
public final class TrainingResourceRegistry {
    private static final CopyOnWriteArrayList<TrainingResourceProvider> PROVIDERS = new CopyOnWriteArrayList<>();
    private static final Object GUARD = new Object();
    private static boolean builtinsRegistered;

    private TrainingResourceRegistry() {
    }

    public static void register(TrainingResourceProvider provider) {
        if (provider == null) {
            throw new IllegalArgumentException("provider");
        }
        registerBuiltins();
        PROVIDERS.addIfAbsent(provider);
    }

    public static List<Component> lines(ServerPlayer clicker, TrainingDummyEntity target, @Nullable ServerLevel level) {
        registerBuiltins();
        List<Component> lines = new ArrayList<>();
        for (TrainingResourceProvider provider : PROVIDERS) {
            if (provider == null) {
                continue;
            }
            List<Component> provided = provider.lines(clicker, target, level);
            if (provided == null || provided.isEmpty()) {
                continue;
            }
            for (Component line : provided) {
                if (line != null) {
                    lines.add(line);
                }
            }
        }
        return lines;
    }

    private static void registerBuiltins() {
        synchronized (GUARD) {
            if (builtinsRegistered) {
                return;
            }
            builtinsRegistered = true;
            PROVIDERS.add(TrainingResourceRegistry::targetState);
            PROVIDERS.add(TrainingResourceRegistry::personalResources);
            PROVIDERS.add(TrainingResourceRegistry::petals);
        }
    }

    private static List<Component> targetState(ServerPlayer clicker, TrainingDummyEntity target, @Nullable ServerLevel level) {
        if (target == null) {
            return List.of();
        }
        int wetness = WetnessState.read(target);
        return List.of(
                Component.translatable("message.xueximod.training_dummy.fire_seed", FireSeedState.value(target))
                        .withStyle(ChatFormatting.RED),
                Component.translatable("message.xueximod.training_dummy.wetness", wetness, WetnessState.tierOf(wetness))
                        .withStyle(ChatFormatting.AQUA));
    }

    private static List<Component> personalResources(ServerPlayer clicker, TrainingDummyEntity target,
                                                     @Nullable ServerLevel level) {
        if (clicker == null) {
            return List.of();
        }
        SuihuaSnapshot years = clicker.getServer() == null
                ? SuihuaSnapshot.empty() : WoodResourceService.readSuihua(clicker.getServer(), clicker.getUUID());
        return List.of(
                Component.translatable("message.xueximod.training_dummy.momentum", shown(WaterMomentum.available(clicker)))
                        .withStyle(ChatFormatting.BLUE),
                Component.translatable("message.xueximod.training_dummy.spectrum",
                        Component.translatable(VineMarkSpectrum.active(clicker)
                                ? "message.xueximod.training_dummy.active"
                                : "message.xueximod.training_dummy.inactive")).withStyle(ChatFormatting.LIGHT_PURPLE),
                Component.translatable("message.xueximod.training_dummy.furnace",
                        Component.translatable(FurnaceService.active(clicker)
                                ? "message.xueximod.training_dummy.active"
                                : "message.xueximod.training_dummy.inactive"),
                        shown(FurnaceService.fireBonus(clicker))).withStyle(ChatFormatting.GOLD),
                Component.translatable("message.xueximod.training_dummy.suihua", years.degrees(), years.total())
                        .withStyle(ChatFormatting.DARK_GREEN));
    }

    private static List<Component> petals(ServerPlayer clicker, TrainingDummyEntity target, @Nullable ServerLevel level) {
        if (level == null || target == null) {
            return List.of(Component.translatable("message.xueximod.training_dummy.petals_unavailable")
                    .withStyle(ChatFormatting.DARK_RED));
        }
        PetalCensus census = WoodResourceService.census(level, target.position(), 20.0D);
        if (!census.accepted() && census.reject() != WoodReject.NONE) {
            return List.of(Component.translatable("message.xueximod.training_dummy.petals_unavailable")
                    .withStyle(ChatFormatting.DARK_RED));
        }
        if (census.totals().isEmpty()) {
            return List.of(Component.translatable("message.xueximod.training_dummy.petals_none")
                    .withStyle(ChatFormatting.GREEN));
        }
        List<Component> lines = new ArrayList<>();
        for (Map.Entry<FlowerKind, Integer> entry : census.totals().entrySet()) {
            lines.add(Component.translatable("message.xueximod.training_dummy.petal",
                    Component.translatable("message.xueximod.training_dummy.flower."
                            + entry.getKey().name().toLowerCase(Locale.ROOT)),
                    entry.getValue()).withStyle(ChatFormatting.GREEN));
        }
        return lines;
    }

    private static String shown(double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0D) {
            return "0";
        }
        double rounded = Math.rint(amount * 100.0D) / 100.0D;
        if (Math.abs(rounded - Math.rint(rounded)) < 0.001D) {
            return Long.toString(Math.round(rounded));
        }
        return String.format(Locale.ROOT, "%.2f", rounded);
    }
}
