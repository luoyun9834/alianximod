package com.bslx.XueXiMod.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 玩家持久长冷却和本次登录的预留。预留不进存档，换服时按服务器身份隔离。 */
public final class IndependentCooldownStore {
    public static final String ROOT = "xueximod_independent_cooldowns";
    private static final String WINDOWS = "Windows";
    private static final String TECHNIQUE = "Technique";
    private static final String START = "Start";
    private static final String READY = "Ready";
    private static final String REVISION = "Revision";
    private static final Map<String, Map<UUID, Reservation>> RESERVATIONS = new LinkedHashMap<>();

    private IndependentCooldownStore() {
    }

    public static long clock(ServerPlayer player) {
        if (player == null || player.getServer() == null || player.getServer().overworld() == null) {
            return 0L;
        }
        return player.getServer().overworld().getGameTime();
    }

    public static long remaining(ServerPlayer player, String techniqueId, long now) {
        return remaining(view(player), techniqueId, now);
    }

    public static long remaining(CooldownOwner owner, String techniqueId, long now) {
        Window stored = window(owner, techniqueId);
        if (stored == null || now >= stored.readyTick) {
            return 0L;
        }
        return stored.readyTick - Math.max(now, stored.startTick);
    }

    public static boolean reserve(ServerPlayer player, String techniqueId, UUID castId, long now) {
        return reserve(view(player), techniqueId, castId, now);
    }

    public static boolean reserve(CooldownOwner owner, String techniqueId, UUID castId, long now) {
        if (owner == null || !validTechnique(techniqueId) || castId == null
                || remaining(owner, techniqueId, now) > 0L) {
            return false;
        }
        Map<UUID, Reservation> held = peekReservations(owner);
        if (held != null) {
            Reservation existing = held.get(castId);
            if (existing != null) {
                return owner.playerId().equals(existing.ownerId) && techniqueId.equals(existing.techniqueId);
            }
            for (Reservation reservation : held.values()) {
                if (owner.playerId().equals(reservation.ownerId) && techniqueId.equals(reservation.techniqueId)) {
                    return false;
                }
            }
        } else {
            held = new LinkedHashMap<>();
            RESERVATIONS.put(reservationToken(owner), held);
        }
        held.put(castId, new Reservation(owner.playerId(), techniqueId));
        CastCooldown.bumpPlayer(owner.playerId());
        return true;
    }

    public static boolean commit(ServerPlayer player, String techniqueId, UUID castId, long now, int durationTicks) {
        return commit(view(player), techniqueId, castId, now, durationTicks);
    }

    public static boolean commit(CooldownOwner owner, String techniqueId, UUID castId, long now, int durationTicks) {
        if (owner == null || !validTechnique(techniqueId) || castId == null || durationTicks < 0) {
            return false;
        }
        Map<UUID, Reservation> held = peekReservations(owner);
        if (held == null) {
            return false;
        }
        Reservation reservation = held.get(castId);
        if (reservation == null || !owner.playerId().equals(reservation.ownerId)
                || !techniqueId.equals(reservation.techniqueId)) {
            return false;
        }
        held.remove(castId);
        dropIfEmpty(owner, held);
        if (durationTicks == 0) {
            bump(owner);
            return true;
        }
        write(owner, techniqueId, new Window(now, saturatingAdd(now, durationTicks)));
        return true;
    }

    public static boolean release(ServerPlayer player, UUID castId) {
        return release(view(player), castId);
    }

    public static boolean release(CooldownOwner owner, UUID castId) {
        if (owner == null || castId == null) {
            return false;
        }
        Map<UUID, Reservation> held = peekReservations(owner);
        if (held == null) {
            return false;
        }
        Reservation reservation = held.get(castId);
        if (reservation == null || !owner.playerId().equals(reservation.ownerId)) {
            return false;
        }
        held.remove(castId);
        dropIfEmpty(owner, held);
        CastCooldown.bumpPlayer(owner.playerId());
        return true;
    }

    public static void clearPlayer(ServerPlayer player) {
        clearOwner(view(player));
    }

    public static void clearOwner(CooldownOwner owner) {
        if (owner == null) {
            return;
        }
        Map<UUID, Reservation> held = peekReservations(owner);
        if (held == null) {
            return;
        }
        if (held.values().removeIf(reservation -> owner.playerId().equals(reservation.ownerId))) {
            CastCooldown.bumpPlayer(owner.playerId());
        }
        dropIfEmpty(owner, held);
    }

    public static void clearServer(MinecraftServer server) {
        clearServerToken(serverToken(server));
    }

    /** 开服、关服清掉全部未决预留，包括在线服务器和离线玩家令牌。 */
    public static void clearAll() {
        RESERVATIONS.clear();
    }

    static void clearServerToken(String token) {
        if (token != null) {
            RESERVATIONS.remove(token);
        }
    }

    static int reservationTables() {
        return RESERVATIONS.size();
    }

    public static boolean reserved(ServerPlayer player, String techniqueId) {
        return reserved(view(player), techniqueId);
    }

    public static boolean reserved(CooldownOwner owner, String techniqueId) {
        if (owner == null || !validTechnique(techniqueId)) {
            return false;
        }
        Map<UUID, Reservation> held = peekReservations(owner);
        if (held == null) {
            return false;
        }
        for (Reservation reservation : held.values()) {
            if (owner.playerId().equals(reservation.ownerId) && techniqueId.equals(reservation.techniqueId)) {
                return true;
            }
        }
        return false;
    }

    public static Map<String, CooldownSnapshot.Window> active(ServerPlayer player, long now) {
        return active(view(player), now);
    }

    public static Map<String, CooldownSnapshot.Window> active(CooldownOwner owner, long now) {
        Map<String, Window> stored = read(owner, now);
        Map<String, CooldownSnapshot.Window> visible = new LinkedHashMap<>();
        for (Map.Entry<String, Window> entry : stored.entrySet()) {
            Window window = entry.getValue();
            visible.put(entry.getKey(), new CooldownSnapshot.Window(window.startTick, window.readyTick));
        }
        return Map.copyOf(visible);
    }

    /** 已提交长冷却的原始起止。过期或不存在时不活动，不把当前时刻写成起点。 */
    public static CooldownSnapshot.Window activeWindow(ServerPlayer player, String techniqueId, long now) {
        return activeWindow(view(player), techniqueId, now);
    }

    public static CooldownSnapshot.Window activeWindow(CooldownOwner owner, String techniqueId, long now) {
        Window stored = window(owner, techniqueId);
        if (stored == null || now >= stored.readyTick || stored.readyTick <= stored.startTick) {
            return CooldownSnapshot.INACTIVE;
        }
        return new CooldownSnapshot.Window(stored.startTick, stored.readyTick);
    }

    public static long revision(ServerPlayer player) {
        return revision(view(player));
    }

    public static long revision(CooldownOwner owner) {
        CompoundTag root = root(owner, false);
        return root == null ? 0L : root.getLong(REVISION);
    }

    private static void write(CooldownOwner owner, String techniqueId, Window window) {
        CompoundTag root = root(owner, true);
        ListTag windows = root.getList(WINDOWS, Tag.TAG_COMPOUND);
        boolean replaced = false;
        for (int index = 0; index < windows.size(); index++) {
            CompoundTag entry = windows.getCompound(index);
            if (techniqueId.equals(entry.getString(TECHNIQUE))) {
                putWindow(entry, window);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            CompoundTag entry = new CompoundTag();
            entry.putString(TECHNIQUE, techniqueId);
            putWindow(entry, window);
            windows.add(entry);
        }
        root.put(WINDOWS, windows);
        root.putLong(REVISION, root.getLong(REVISION) + 1L);
        owner.persistentData().put(ROOT, root);
    }

    private static void bump(CooldownOwner owner) {
        CompoundTag root = root(owner, true);
        root.putLong(REVISION, root.getLong(REVISION) + 1L);
        owner.persistentData().put(ROOT, root);
    }

    private static Window window(CooldownOwner owner, String techniqueId) {
        if (!validTechnique(techniqueId)) {
            return null;
        }
        return read(owner, Long.MIN_VALUE).get(techniqueId);
    }

    private static Map<String, Window> read(CooldownOwner owner, long expiryClock) {
        CompoundTag root = root(owner, false);
        if (root == null || !root.contains(WINDOWS, Tag.TAG_LIST)) {
            return Map.of();
        }
        ListTag windows = root.getList(WINDOWS, Tag.TAG_COMPOUND);
        Map<String, Window> kept = new LinkedHashMap<>();
        ListTag surviving = new ListTag();
        boolean changed = false;
        for (int index = 0; index < windows.size(); index++) {
            CompoundTag entry = windows.getCompound(index);
            String techniqueId = entry.getString(TECHNIQUE);
            if (!validTechnique(techniqueId) || !entry.contains(START, Tag.TAG_LONG)
                    || !entry.contains(READY, Tag.TAG_LONG)) {
                changed = true;
                continue;
            }
            Window stored = new Window(entry.getLong(START), entry.getLong(READY));
            if (expiryClock != Long.MIN_VALUE && expiryClock >= stored.readyTick) {
                changed = true;
                continue;
            }
            if (kept.containsKey(techniqueId)) {
                changed = true;
                continue;
            }
            kept.put(techniqueId, stored);
            surviving.add(entry.copy());
        }
        if (changed && owner != null) {
            root.put(WINDOWS, surviving);
            owner.persistentData().put(ROOT, root);
        }
        return kept;
    }

    private static CompoundTag root(CooldownOwner owner, boolean create) {
        if (owner == null || owner.persistentData() == null) {
            return null;
        }
        CompoundTag persistent = owner.persistentData();
        if (!persistent.contains(ROOT, Tag.TAG_COMPOUND)) {
            if (!create) {
                return null;
            }
            CompoundTag created = new CompoundTag();
            persistent.put(ROOT, created);
            return created;
        }
        return persistent.getCompound(ROOT);
    }

    private static CooldownOwner view(ServerPlayer player) {
        if (player == null) {
            return null;
        }
        return new CooldownOwner(player.getUUID(), player.getPersistentData(), player.getServer());
    }

    private static Map<UUID, Reservation> peekReservations(CooldownOwner owner) {
        if (owner == null) {
            return null;
        }
        return RESERVATIONS.get(reservationToken(owner));
    }

    private static void dropIfEmpty(CooldownOwner owner, Map<UUID, Reservation> held) {
        if (owner != null && held != null && held.isEmpty()) {
            RESERVATIONS.remove(reservationToken(owner), held);
        }
    }

    private static void putWindow(CompoundTag entry, Window window) {
        entry.putLong(START, window.startTick);
        entry.putLong(READY, window.readyTick);
    }

    private static boolean validTechnique(String techniqueId) {
        return techniqueId != null && !techniqueId.isBlank() && techniqueId.length() <= 128;
    }

    private static String serverToken(MinecraftServer server) {
        return server == null ? "offline" : Integer.toHexString(System.identityHashCode(server));
    }

    private static String reservationToken(CooldownOwner owner) {
        if (owner == null) {
            return "offline:none";
        }
        if (owner.serverToken() != null && !owner.serverToken().isBlank()) {
            return owner.serverToken();
        }
        if (owner.server() != null) {
            return serverToken(owner.server());
        }
        return "offline:" + owner.playerId();
    }

    private static long saturatingAdd(long start, int duration) {
        if (start > Long.MAX_VALUE - duration) {
            return Long.MAX_VALUE;
        }
        return start + duration;
    }

    /** 计时所属的玩家、持久数据和服务器。离线检查可以直接构造。 */
    public record CooldownOwner(UUID playerId, CompoundTag persistentData, MinecraftServer server, String serverToken) {
        public CooldownOwner(UUID playerId, CompoundTag persistentData, MinecraftServer server) {
            this(playerId, persistentData, server,
                    server == null ? null : Integer.toHexString(System.identityHashCode(server)));
        }

        public static CooldownOwner onServer(UUID playerId, CompoundTag persistentData, String serverToken) {
            String token = serverToken == null || serverToken.isBlank() ? null : serverToken;
            return new CooldownOwner(playerId, persistentData, null, token);
        }
    }

    private record Window(long startTick, long readyTick) {
    }

    private record Reservation(UUID ownerId, String techniqueId) {
    }
}
