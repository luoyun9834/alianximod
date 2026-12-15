package com.bslx.XueXiMod.training;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 只保留当前观察者、当前维度和当前会话里的最新报告。 */
public final class TrainingDummyReportClient {
    private static final int VISIBLE_TICKS = 50;
    private static final Map<Integer, VisibleReport> REPORTS = new ConcurrentHashMap<>();
    private static final TrainingDisplayState.Head HEAD = new TrainingDisplayState.Head();

    private TrainingDummyReportClient() {
    }

    public static void bind() {
        TrainingDummyReportBridge.bind(TrainingDummyReportClient::accept);
    }

    public static List<Component> linesFor(TrainingDummyEntity dummy, float partialTick) {
        prune();
        if (dummy == null) {
            return List.of();
        }
        VisibleReport report = REPORTS.get(dummy.getId());
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (report == null || player == null || !report.sameTarget(player, dummy)) {
            return List.of();
        }
        return report.lines;
    }

    private static void accept(int dummyId, UUID casterId, long castOrder, long roundOrder,
                               UUID reportId, long revision, List<Component> lines) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null || reportId == null || !player.getUUID().equals(casterId)
                || lines == null || lines.isEmpty()) {
            return;
        }
        if (!(minecraft.level.getEntity(dummyId) instanceof TrainingDummyEntity dummy) || dummy.level() != player.level()) {
            return;
        }
        List<Component> shown = new ArrayList<>();
        for (Component line : lines) {
            if (line != null && !line.getString().isBlank() && shown.size() < 8) {
                shown.add(line);
            }
        }
        if (shown.isEmpty()) {
            return;
        }
        if (!HEAD.accept(casterId, dummy.getUUID(), player.level().dimension().location().toString(),
                revision, shown.get(0).getString(), player.tickCount)) {
            return;
        }
        REPORTS.put(dummyId, new VisibleReport(casterId, dummy.getUUID(), player.level().dimension(),
                castOrder, roundOrder, reportId, revision, List.copyOf(shown), player.tickCount));
    }

    private static void prune() {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null) {
            HEAD.nextSession();
            REPORTS.clear();
            return;
        }
        Iterator<Map.Entry<Integer, VisibleReport>> iterator = REPORTS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, VisibleReport> entry = iterator.next();
            VisibleReport report = entry.getValue();
            if (!(minecraft.level.getEntity(entry.getKey()) instanceof TrainingDummyEntity dummy)
                    || report == null || !report.sameTarget(player, dummy)
                    || player.tickCount - report.receivedTick > VISIBLE_TICKS) {
                iterator.remove();
            }
        }
    }

    private record VisibleReport(UUID viewerId, UUID dummyUuid, ResourceKey<Level> dimension,
                                 long castOrder, long roundOrder, UUID reportId,
                                 long revision, List<Component> lines, int receivedTick) {
        private boolean sameTarget(Player player, TrainingDummyEntity dummy) {
            return player.getUUID().equals(this.viewerId) && dummy.getUUID().equals(this.dummyUuid)
                    && player.level() == dummy.level() && player.level().dimension().equals(this.dimension);
        }
    }
}
