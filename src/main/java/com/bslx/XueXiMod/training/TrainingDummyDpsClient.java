package com.bslx.XueXiMod.training;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 屏幕 HUD 的 DPS。有效受击刷新，不跟随准星，也不受头顶 50 tick 限制。 */
public final class TrainingDummyDpsClient {
    private static final int VISIBLE_TICKS = 15 * 20;
    private static final Map<Integer, Reading> READINGS = new ConcurrentHashMap<>();
    private static final TrainingDisplayState.Hud HUD = new TrainingDisplayState.Hud();

    private TrainingDummyDpsClient() {
    }

    public static void bind() {
        TrainingDummyDpsBridge.bind(TrainingDummyDpsClient::accept);
    }

    @Nullable
    public static Component current() {
        prune();
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        double value = player == null ? 0.0D : HUD.current(player.tickCount);
        return value <= 0.0D ? null : line(value);
    }

    private static void accept(int dummyId, long revision, double perSecond) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null || !Double.isFinite(perSecond) || perSecond <= 0.0D) {
            return;
        }
        if (!(minecraft.level.getEntity(dummyId) instanceof TrainingDummyEntity dummy) || dummy.level() != player.level()) {
            return;
        }
        if (!HUD.accept(dummy.getUUID(), player.level().dimension().location().toString(),
                revision, perSecond, player.tickCount)) {
            return;
        }
        READINGS.put(dummyId, new Reading(dummy.getUUID(), player.level().dimension(),
                revision, player.tickCount));
    }

    private static void prune() {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null) {
            HUD.nextSession();
            READINGS.clear();
            return;
        }
        Iterator<Map.Entry<Integer, Reading>> iterator = READINGS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Reading> entry = iterator.next();
            Reading reading = entry.getValue();
            if (!(minecraft.level.getEntity(entry.getKey()) instanceof TrainingDummyEntity dummy)
                    || !sameTarget(reading, player, dummy) || player.tickCount - reading.receivedTick > VISIBLE_TICKS) {
                HUD.forget(reading.dummyUuid);
                iterator.remove();
            }
        }
    }

    private static boolean sameTarget(Reading reading, Player player, TrainingDummyEntity dummy) {
        return dummy.getUUID().equals(reading.dummyUuid)
                && player.level() == dummy.level() && player.level().dimension().equals(reading.dimension);
    }

    private static Component line(double perSecond) {
        return Component.translatable("message.xueximod.training_dummy.dps", shown(perSecond));
    }

    private static String shown(double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0D) {
            return "0";
        }
        if (amount < 0.01D) {
            return "<0.01";
        }
        double rounded = Math.rint(amount * 100.0D) / 100.0D;
        if (Math.abs(rounded - Math.rint(rounded)) < 0.001D) {
            return Long.toString(Math.round(rounded));
        }
        return String.format(java.util.Locale.ROOT, "%.2f", rounded);
    }

    private record Reading(UUID dummyUuid, ResourceKey<Level> dimension, long revision, int receivedTick) {
    }
}
