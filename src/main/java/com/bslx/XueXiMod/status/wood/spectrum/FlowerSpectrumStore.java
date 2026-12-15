package com.bslx.XueXiMod.status.wood.spectrum;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 玩家身上并存的花谱。不同种类互不清除；同一种类再次开启只替换自己。
 * 通用攻击先取当前武器专属花谱，再取最近开启且仍有效的花谱。
 */
public final class FlowerSpectrumStore {
    private static final String ROOT = "xueximod_flower_spectra";
    private static final String KIND = "Kind";
    private static final String OPENED = "OpenedGameTime";
    private static final String EXPIRE = "ExpireGameTime";
    private static final String WEAPON = "BoundItem";

    private FlowerSpectrumStore() {
    }

    public static void replace(ServerPlayer player, FlowerSpectrumRecord record) {
        if (player == null || player.level().isClientSide() || record == null || record.kind() == null) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        List<FlowerSpectrumRecord> kept = live(player, now);
        kept.removeIf(existing -> existing.kind() == record.kind());
        kept.add(record);
        write(player, kept);
    }

    public static void clear(ServerPlayer player, FlowerSpectrumKind kind) {
        if (player == null || player.level().isClientSide() || kind == null) {
            return;
        }
        List<FlowerSpectrumRecord> kept = live(player, player.serverLevel().getGameTime());
        kept.removeIf(existing -> existing.kind() == kind);
        write(player, kept);
    }

    public static FlowerSpectrumRecord get(Player player, FlowerSpectrumKind kind) {
        if (player == null || kind == null || player.level().isClientSide()
                || !(player instanceof ServerPlayer serverPlayer)) {
            return null;
        }
        for (FlowerSpectrumRecord record : live(serverPlayer, serverPlayer.serverLevel().getGameTime())) {
            if (record.kind() == kind) {
                return record;
            }
        }
        return null;
    }

    public static boolean active(Player player, FlowerSpectrumKind kind) {
        return get(player, kind) != null;
    }

    /** 当前武器专属花谱优先，否则取最近开启且没有武器限制的花谱。 */
    public static FlowerSpectrumKind generalKind(Player player, String heldItemKey) {
        if (player == null || player.level().isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return null;
        }
        String held = heldItemKey == null ? "" : heldItemKey;
        List<FlowerSpectrumRecord> records = live(serverPlayer, serverPlayer.serverLevel().getGameTime());
        FlowerSpectrumRecord bound = null;
        FlowerSpectrumRecord latest = null;
        for (FlowerSpectrumRecord record : records) {
            if (record.weaponBound()) {
                if (record.boundItemKey().equals(held) && newer(record, bound)) {
                    bound = record;
                }
            } else if (newer(record, latest)) {
                latest = record;
            }
        }
        FlowerSpectrumRecord chosen = bound != null ? bound : latest;
        return chosen == null ? null : chosen.kind();
    }

    private static boolean newer(FlowerSpectrumRecord candidate, FlowerSpectrumRecord current) {
        if (current == null) {
            return true;
        }
        int opened = Long.compare(candidate.openedGameTime(), current.openedGameTime());
        if (opened != 0) {
            return opened > 0;
        }
        return candidate.kind().ordinal() > current.kind().ordinal();
    }

    private static List<FlowerSpectrumRecord> live(ServerPlayer player, long now) {
        List<FlowerSpectrumRecord> records = new ArrayList<>();
        CompoundTag root = player.getPersistentData();
        if (!root.contains(ROOT, Tag.TAG_LIST)) {
            return records;
        }
        ListTag list = root.getList(ROOT, Tag.TAG_COMPOUND);
        boolean stale = false;
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            FlowerSpectrumKind kind = FlowerSpectrumKind.fromName(entry.getString(KIND));
            long expire = entry.getLong(EXPIRE);
            if (kind == null || now >= expire) {
                stale = true;
                continue;
            }
            records.add(new FlowerSpectrumRecord(kind, entry.getLong(OPENED), expire, entry.getString(WEAPON)));
        }
        if (stale) {
            write(player, records);
        }
        records.sort(Comparator.comparingLong(FlowerSpectrumRecord::openedGameTime));
        return records;
    }

    private static void write(ServerPlayer player, List<FlowerSpectrumRecord> records) {
        CompoundTag root = player.getPersistentData();
        if (records.isEmpty()) {
            root.remove(ROOT);
            return;
        }
        ListTag list = new ListTag();
        for (FlowerSpectrumRecord record : records) {
            CompoundTag entry = new CompoundTag();
            entry.putString(KIND, record.kind().name());
            entry.putLong(OPENED, record.openedGameTime());
            entry.putLong(EXPIRE, record.expireGameTime());
            if (!record.boundItemKey().isEmpty()) {
                entry.putString(WEAPON, record.boundItemKey());
            }
            list.add(entry);
        }
        root.put(ROOT, list);
    }
}
