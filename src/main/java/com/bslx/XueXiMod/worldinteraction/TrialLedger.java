package com.bslx.XueXiMod.worldinteraction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * 试验记录的内存账本。容量、去重、单格消耗和到期回收都不依赖世界对象。
 * 单面身份是维度、主人、冷热和承托点。回收只走到期索引。
 */
public final class TrialLedger {
    public static final int CHUNK_CAP = 64;
    public static final int SERVER_CAP = 2048;
    public static final int RECLAIM_PER_TICK = 64;
    public static final int MEMBER_FACE_CAP = 8;
    public static final int SEEN_CAP = 4096;
    public static final int SEEN_HOLD = 240;

    public record Key(String dimension, UUID owner, boolean hot, long ground) {
    }

    public record Surface(Key key, long expiresAt, long version, boolean consumed) {
    }

    public record Admission(boolean accepted, String reason) {
        public static Admission accept() {
            return new Admission(true, "accepted");
        }

        public static Admission refused(String reason) {
            return new Admission(false, reason);
        }
    }

    public record Attempt(boolean queried, boolean consumed, String reason) {
    }

    private record ChunkRef(String dimension, int x, int z) {
    }

    private record BlindKey(ChunkRef chunk, UUID owner, boolean hot) {
    }

    private record SeenKey(String dimension, UUID owner, UUID member, String action, long ground) {
    }

    private final Map<Key, Surface> surfaces = new HashMap<>();
    private final Map<ChunkRef, Set<Key>> chunks = new HashMap<>();
    private final Map<String, TreeMap<Long, Set<Key>>> expiry = new HashMap<>();
    private final Map<UUID, Set<Key>> owners = new HashMap<>();
    private final Map<Boolean, Set<Key>> temperatures = new HashMap<>();
    private final Map<String, Set<Key>> dimensions = new HashMap<>();
    private final Map<String, Map<Long, Set<UUID>>> occupants = new HashMap<>();
    private final Map<SeenKey, Long> seenUntil = new HashMap<>();
    private final Map<String, TreeMap<Long, Set<SeenKey>>> seenExpiry = new HashMap<>();
    private final Map<UUID, Set<SeenKey>> seenByOwner = new HashMap<>();
    private final Map<String, Set<SeenKey>> seenByDimension = new HashMap<>();
    private final Map<String, Set<SeenKey>> seenFaces = new HashMap<>();
    private final Map<BlindKey, Map<Key, Long>> omitted = new HashMap<>();
    private final Map<String, TreeMap<Long, Set<Key>>> omissionExpiry = new HashMap<>();
    private final Map<BlindKey, Long> blindUntil = new HashMap<>();
    private final Map<String, TreeMap<Long, Set<BlindKey>>> blindExpiry = new HashMap<>();
    private final Map<ChunkRef, Set<BlindKey>> omissionChunks = new HashMap<>();
    private final Map<UUID, Set<BlindKey>> omissionOwners = new HashMap<>();
    private final Map<String, Set<BlindKey>> omissionDimensions = new HashMap<>();
    private final Map<Boolean, Set<BlindKey>> omissionTemperatures = new HashMap<>();
    private int omissionMarks;
    private long overflowUntil = Long.MIN_VALUE;
    private int reclaimLeft;
    private long version;

    public int size() {
        return surfaces.size();
    }

    public boolean isEmpty() {
        return surfaces.isEmpty() && seenUntil.isEmpty() && omitted.isEmpty() && blindUntil.isEmpty()
                && omissionExpiry.isEmpty() && blindExpiry.isEmpty() && overflowUntil == Long.MIN_VALUE;
    }

    /** 客户端事件在这个判断失败时必须直接返回，不能先移交账本。 */
    public static boolean logicalServerFirst(boolean logicalServer) {
        return logicalServer;
    }

    /** 两侧都关闭时，单系退出不再查找索引。任意一侧仍开时保留精确移除。 */
    public static boolean retirementLookup(boolean woodOpen, boolean fireOpen) {
        return woodOpen || fireOpen;
    }

    public int seenSize() {
        return seenUntil.size();
    }

    public int activeSeen(long now) {
        int active = 0;
        for (Long until : seenUntil.values()) {
            if (until != null && now < until) {
                active++;
            }
        }
        return active;
    }

    public int chunkCount(String dimension, int chunkX, int chunkZ) {
        Set<Key> keys = chunks.get(new ChunkRef(dimension, chunkX, chunkZ));
        return keys == null ? 0 : keys.size();
    }

    public boolean saturated(String dimension, int chunkX, int chunkZ) {
        return surfaces.size() >= SERVER_CAP || chunkCount(dimension, chunkX, chunkZ) >= CHUNK_CAP;
    }

    /** 方块坐标转成区块坐标后再判断容量。负坐标使用算术右移，不把方块坐标当成区块坐标。 */
    public boolean saturatedAtBlock(String dimension, int blockX, int blockZ) {
        long packed = BlockKeys.pack(blockX, 0, blockZ);
        return saturated(dimension, BlockKeys.chunkX(packed), BlockKeys.chunkZ(packed));
    }

    public boolean omitted(String dimension, UUID owner, int x, int y, int z, boolean hot) {
        return omitted(dimension, owner, x, y, z, hot, Long.MIN_VALUE);
    }

    public boolean omitted(String dimension, UUID owner, int x, int y, int z, boolean hot, long now) {
        if (dimension == null || owner == null) {
            return false;
        }
        ChunkRef ref = chunk(dimension, x, z);
        BlindKey group = new BlindKey(ref, owner, hot);
        Long until = blindUntil.get(group);
        if (until != null && now < until) {
            return true;
        }
        Map<Key, Long> keys = omitted.get(group);
        if (keys == null) {
            return false;
        }
        Long at = keys.get(key(dimension, owner, hot, x, y, z));
        return at != null && now < at;
    }

    /**
     * 按与生产选岸相同的行顺序填充九格。
     * 未纳入且所在区块已满，或该格曾因容量被漏收时，整组不可判。
     */
    public boolean fallBackBank(String dimension, UUID owner, int centerX, int centerY, int centerZ,
                                boolean[] worldShallow, boolean[] actual, long now) {
        if (dimension == null || owner == null || worldShallow == null || actual == null
                || worldShallow.length != BankSelector.CELLS || actual.length != BankSelector.CELLS) {
            return true;
        }
        boolean blocked = false;
        int cell = 0;
        for (int row = -1; row <= 1; row++) {
            for (int column = -1; column <= 1; column++) {
                int x = centerX + column;
                int z = centerZ + row;
                boolean indexed = readable(dimension, owner, x, centerY, z, false, now);
                boolean reported = worldShallow[cell];
                boolean wet = indexed && reported;
                actual[cell] = wet;
                if ((reported && !indexed) || (!wet && (saturatedAtBlock(dimension, x, z)
                        || omitted(dimension, owner, x, centerY, z, false, now)
                        || omissionOverflow(now)))) {
                    blocked = true;
                }
                cell++;
            }
        }
        return blocked;
    }

    public static boolean liveSample(boolean admitted, boolean consumed, boolean expired) {
        return admitted && !consumed && !expired;
    }

    public Admission track(String dimension, UUID owner, int x, int y, int z, boolean hot, long expiresAt) {
        return track(dimension, owner, x, y, z, hot, expiresAt, Long.MIN_VALUE);
    }

    public Admission track(String dimension, UUID owner, int x, int y, int z, boolean hot, long expiresAt, long now) {
        if (dimension == null || owner == null) {
            return Admission.refused("missing");
        }
        Key key = key(dimension, owner, hot, x, y, z);
        Surface existing = surfaces.get(key);
        if (existing == null) {
            if (now != Long.MIN_VALUE && (surfaces.size() >= SERVER_CAP || chunkFull(dimension, x, z))) {
                makeRoom(dimension, x, z, now);
            }
            if (surfaces.size() >= SERVER_CAP) {
                rememberOmission(key, expiresAt, now);
                return Admission.refused("server");
            }
            ChunkRef chunk = chunk(dimension, x, z);
            Set<Key> inChunk = chunks.get(chunk);
            if (inChunk != null && inChunk.size() >= CHUNK_CAP) {
                rememberOmission(key, expiresAt, now);
                return Admission.refused("chunk");
            }
        } else {
            unlink(existing);
        }
        link(new Surface(key, expiresAt, ++version, false));
        return Admission.accept();
    }

    public boolean readable(String dimension, UUID owner, int x, int y, int z, boolean hot, long now) {
        Surface surface = surfaces.get(key(dimension, owner, hot, x, y, z));
        return live(surface, now);
    }

    public long version(String dimension, UUID owner, int x, int y, int z, boolean hot) {
        Surface surface = surfaces.get(key(dimension, owner, hot, x, y, z));
        return surface == null ? 0L : surface.version();
    }

    public boolean matches(String dimension, UUID owner, int x, int y, int z, boolean hot, long token, long now) {
        Surface surface = surfaces.get(key(dimension, owner, hot, x, y, z));
        return surface != null && token != 0L && surface.version() == token && live(surface, now);
    }

    public boolean overlap(String dimension, int x, int y, int z, boolean hot, long now) {
        Map<Long, Set<UUID>> cells = occupants.get(occupantGroup(dimension, hot));
        if (cells == null) {
            return false;
        }
        Set<UUID> present = cells.get(BlockKeys.pack(x, y, z));
        if (present == null) {
            return false;
        }
        int liveOwners = 0;
        for (UUID owner : present) {
            if (readable(dimension, owner, x, y, z, hot, now)) {
                liveOwners++;
            }
        }
        return liveOwners > 1;
    }

    public boolean consume(String dimension, UUID owner, int x, int y, int z, boolean hot, long token, long now) {
        if (!matches(dimension, owner, x, y, z, hot, token, now)) {
            return false;
        }
        Key key = key(dimension, owner, hot, x, y, z);
        Surface surface = surfaces.get(key);
        surfaces.put(key, new Surface(key, surface.expiresAt(), surface.version(), true));
        return true;
    }

    public boolean untrack(String dimension, UUID owner, int x, int y, int z, boolean hot) {
        if (dimension == null || owner == null) {
            return false;
        }
        Surface surface = surfaces.get(key(dimension, owner, hot, x, y, z));
        if (surface == null) {
            return false;
        }
        unlink(surface);
        return true;
    }

    public Attempt attempt(String dimension, UUID owner, UUID member, long beat, String action,
                           int x, int y, int z, boolean hot, long now, boolean consume) {
        if (dimension == null || owner == null || member == null || action == null) {
            return new Attempt(false, false, "missing");
        }
        SeenKey seen = new SeenKey(dimension, owner, member, action, BlockKeys.pack(x, y, z));
        Long until = seenUntil.get(seen);
        if (until != null && now < until) {
            return new Attempt(false, false, "duplicate");
        }
        if (activeFaces(seen, now) >= MEMBER_FACE_CAP) {
            return new Attempt(false, false, "member");
        }
        if (seenUntil.size() >= SEEN_CAP) {
            if (reclaimLeft > 0) {
                int removed = reclaimSeenDimension(dimension, now, reclaimLeft);
                reclaimLeft -= removed;
            }
            if (seenUntil.size() >= SEEN_CAP) {
                return new Attempt(false, false, "bounded");
            }
        }
        Surface surface = surfaces.get(key(dimension, owner, hot, x, y, z));
        long retained = holdUntil(now, beat);
        if (surface != null && surface.expiresAt() > retained) {
            retained = surface.expiresAt();
        }
        remember(seen, retained);
        if (!live(surface, now)) {
            return new Attempt(true, false, "absent");
        }
        if (!consume) {
            return new Attempt(true, false, "observed");
        }
        surfaces.put(surface.key(), new Surface(surface.key(), surface.expiresAt(), surface.version(), true));
        return new Attempt(true, true, "consumed");
    }

    public int reclaim(long now) {
        return walk(new ArrayList<>(expiry.keySet()), now, RECLAIM_PER_TICK, true);
    }

    public int reclaim(String dimension, long now, int limit) {
        return reclaimDimension(dimension, now, limit);
    }

    public int reclaimSeen(long now) {
        return walk(new ArrayList<>(seenExpiry.keySet()), now, RECLAIM_PER_TICK, false);
    }

    public int reclaimSeen(String dimension, long now, int limit) {
        return reclaimSeenDimension(dimension, now, limit);
    }

    /** 每个服务端刻开头调一次。同一刻里的 track 不能再把额度补满。 */
    public void openTick() {
        reclaimLeft = RECLAIM_PER_TICK;
    }

    public int reclaimLeft() {
        return reclaimLeft;
    }

    public int omissionCount() {
        int count = 0;
        for (Map<Key, Long> keys : omitted.values()) {
            count += keys.size();
        }
        return count;
    }

    public int blindCount() {
        return blindUntil.size();
    }

    public int omissionMarks() {
        return omissionCount() + blindCount();
    }

    public boolean omissionOverflow(long now) {
        expireOverflow(now);
        return now < overflowUntil;
    }

    public int reclaimBudgeted(String dimension, long now) {
        if (reclaimLeft <= 0) {
            return 0;
        }
        int removed = reclaimDimension(dimension, now, reclaimLeft);
        reclaimLeft -= removed;
        return removed;
    }

    public int reclaimSeenBudgeted(String dimension, long now) {
        if (reclaimLeft <= 0) {
            return 0;
        }
        int removed = reclaimSeenDimension(dimension, now, reclaimLeft);
        reclaimLeft -= removed;
        return removed;
    }

    public int reclaimOmissionsBudgeted(String dimension, long now) {
        if (reclaimLeft <= 0) {
            return 0;
        }
        int removed = reclaimOmissionDimension(dimension, now, reclaimLeft);
        reclaimLeft -= removed;
        return removed;
    }

    public int retire(boolean hot) {
        discardOmissions(null, null, hot, null);
        return dropKeys(temperatures.get(hot));
    }

    public int retireOwner(UUID owner) {
        discardOmissions(null, owner, null, null);
        int removed = dropKeys(owners.get(owner));
        dropSeen(seenByOwner.remove(owner));
        return removed;
    }

    public int retireOwnerDimension(String dimension, UUID owner) {
        discardOmissions(dimension, owner, null, null);
        Set<Key> keys = owners.get(owner);
        int removed = 0;
        if (keys != null) {
            for (Key key : new ArrayList<>(keys)) {
                if (!dimension.equals(key.dimension())) {
                    continue;
                }
                Surface surface = surfaces.get(key);
                if (surface != null) {
                    unlink(surface);
                    removed++;
                }
            }
        }
        Set<SeenKey> seen = seenByOwner.get(owner);
        if (seen != null) {
            for (SeenKey key : new ArrayList<>(seen)) {
                if (!dimension.equals(key.dimension())) {
                    continue;
                }
                Long until = seenUntil.get(key);
                if (until != null) {
                    forget(key, until);
                }
            }
        }
        return removed;
    }

    public int unloadChunk(String dimension, int chunkX, int chunkZ) {
        ChunkRef ref = new ChunkRef(dimension, chunkX, chunkZ);
        discardOmissions(dimension, null, null, ref);
        return dropKeys(chunks.get(ref));
    }

    public int unloadDimension(String dimension) {
        discardOmissions(dimension, null, null, null);
        int removed = dropKeys(dimensions.get(dimension));
        dropSeen(seenByDimension.remove(dimension));
        seenExpiry.remove(dimension);
        return removed;
    }

    public void clear() {
        surfaces.clear();
        chunks.clear();
        expiry.clear();
        owners.clear();
        temperatures.clear();
        dimensions.clear();
        occupants.clear();
        seenUntil.clear();
        seenExpiry.clear();
        seenByOwner.clear();
        seenByDimension.clear();
        seenFaces.clear();
        omitted.clear();
        omissionExpiry.clear();
        blindUntil.clear();
        blindExpiry.clear();
        omissionChunks.clear();
        omissionOwners.clear();
        omissionDimensions.clear();
        omissionTemperatures.clear();
        omissionMarks = 0;
        overflowUntil = Long.MIN_VALUE;
    }

    private int walk(ArrayList<String> names, long now, int limit, boolean surfaceDue) {
        int left = limit;
        for (String dimension : names) {
            if (left <= 0) {
                break;
            }
            left -= surfaceDue ? reclaimDimension(dimension, now, left) : reclaimSeenDimension(dimension, now, left);
        }
        return limit - Math.max(left, 0);
    }

    private int reclaimDimension(String dimension, long now, int limit) {
        TreeMap<Long, Set<Key>> due = expiry.get(dimension);
        if (due == null || limit <= 0) {
            return 0;
        }
        int removed = 0;
        while (removed < limit && !due.isEmpty()) {
            Map.Entry<Long, Set<Key>> first = due.firstEntry();
            if (first.getKey() > now) {
                break;
            }
            Key key = first.getValue().iterator().next();
            Surface surface = surfaces.get(key);
            if (surface == null || surface.expiresAt() != first.getKey()) {
                first.getValue().remove(key);
                if (first.getValue().isEmpty()) {
                    due.remove(first.getKey());
                }
                continue;
            }
            unlink(surface);
            removed++;
        }
        if (due.isEmpty()) {
            expiry.remove(dimension);
        }
        return removed;
    }

    private int reclaimSeenDimension(String dimension, long now, int limit) {
        TreeMap<Long, Set<SeenKey>> due = seenExpiry.get(dimension);
        if (due == null || limit <= 0) {
            return 0;
        }
        int removed = 0;
        while (removed < limit && !due.isEmpty()) {
            Map.Entry<Long, Set<SeenKey>> first = due.firstEntry();
            if (first.getKey() > now) {
                break;
            }
            SeenKey key = first.getValue().iterator().next();
            Long until = seenUntil.get(key);
            if (until == null || until.longValue() != first.getKey()) {
                first.getValue().remove(key);
                if (first.getValue().isEmpty()) {
                    due.remove(first.getKey());
                }
                continue;
            }
            forget(key, until);
            removed++;
        }
        if (due.isEmpty()) {
            seenExpiry.remove(dimension);
        }
        return removed;
    }

    private int dropKeys(Set<Key> keys) {
        if (keys == null || keys.isEmpty()) {
            return 0;
        }
        int removed = 0;
        for (Key key : new ArrayList<>(keys)) {
            Surface surface = surfaces.get(key);
            if (surface != null) {
                unlink(surface);
                removed++;
            }
        }
        return removed;
    }

    private void link(Surface surface) {
        Key key = surface.key();
        forgetOmission(key);
        surfaces.put(key, surface);
        chunks.computeIfAbsent(chunk(key.dimension(), BlockKeys.x(key.ground()), BlockKeys.z(key.ground())),
                ignored -> new HashSet<>()).add(key);
        expiry.computeIfAbsent(key.dimension(), ignored -> new TreeMap<>())
                .computeIfAbsent(surface.expiresAt(), ignored -> new HashSet<>()).add(key);
        owners.computeIfAbsent(key.owner(), ignored -> new HashSet<>()).add(key);
        temperatures.computeIfAbsent(key.hot(), ignored -> new HashSet<>()).add(key);
        dimensions.computeIfAbsent(key.dimension(), ignored -> new HashSet<>()).add(key);
        occupants.computeIfAbsent(occupantGroup(key.dimension(), key.hot()), ignored -> new HashMap<>())
                .computeIfAbsent(key.ground(), ignored -> new HashSet<>()).add(key.owner());
    }

    private void unlink(Surface surface) {
        Key key = surface.key();
        surfaces.remove(key);
        removeFrom(chunks, chunk(key.dimension(), BlockKeys.x(key.ground()), BlockKeys.z(key.ground())), key);
        TreeMap<Long, Set<Key>> due = expiry.get(key.dimension());
        if (due != null) {
            removeFrom(due, surface.expiresAt(), key);
            if (due.isEmpty()) {
                expiry.remove(key.dimension());
            }
        }
        removeFrom(owners, key.owner(), key);
        removeFrom(temperatures, key.hot(), key);
        removeFrom(dimensions, key.dimension(), key);
        Map<Long, Set<UUID>> cells = occupants.get(occupantGroup(key.dimension(), key.hot()));
        if (cells != null) {
            removeFrom(cells, key.ground(), key.owner());
            if (cells.isEmpty()) {
                occupants.remove(occupantGroup(key.dimension(), key.hot()));
            }
        }
    }

    private void remember(SeenKey key, long until) {
        Long previous = seenUntil.put(key, until);
        if (previous != null) {
            removeSeenExpiry(key, previous);
        }
        seenExpiry.computeIfAbsent(key.dimension(), ignored -> new TreeMap<>())
                .computeIfAbsent(until, ignored -> new HashSet<>()).add(key);
        seenByOwner.computeIfAbsent(key.owner(), ignored -> new HashSet<>()).add(key);
        seenByDimension.computeIfAbsent(key.dimension(), ignored -> new HashSet<>()).add(key);
        seenFaces.computeIfAbsent(faceGroup(key), ignored -> new HashSet<>()).add(key);
    }

    private void forget(SeenKey key, long until) {
        Long current = seenUntil.get(key);
        if (current != null && current.longValue() == until) {
            seenUntil.remove(key);
        }
        removeSeenExpiry(key, until);
        removeFrom(seenByOwner, key.owner(), key);
        removeFrom(seenByDimension, key.dimension(), key);
        removeFrom(seenFaces, faceGroup(key), key);
    }

    private void removeSeenExpiry(SeenKey key, long until) {
        TreeMap<Long, Set<SeenKey>> due = seenExpiry.get(key.dimension());
        if (due == null) {
            return;
        }
        removeFrom(due, until, key);
        if (due.isEmpty()) {
            seenExpiry.remove(key.dimension());
        }
    }

    private int activeFaces(SeenKey key, long now) {
        Set<SeenKey> group = seenFaces.get(faceGroup(key));
        if (group == null) {
            return 0;
        }
        int count = 0;
        Iterator<SeenKey> iterator = group.iterator();
        while (iterator.hasNext()) {
            SeenKey seen = iterator.next();
            Long until = seenUntil.get(seen);
            if (until == null || until <= now) {
                iterator.remove();
                continue;
            }
            count++;
        }
        if (group.isEmpty()) {
            seenFaces.remove(faceGroup(key));
        }
        return count;
    }

    private void dropSeen(Set<SeenKey> keys) {
        if (keys == null) {
            return;
        }
        for (SeenKey key : new ArrayList<>(keys)) {
            Long until = seenUntil.get(key);
            if (until != null) {
                forget(key, until);
            }
        }
    }

    private static boolean live(Surface surface, long now) {
        return liveSample(surface != null, surface != null && surface.consumed(),
                surface != null && now >= surface.expiresAt());
    }

    private static long holdUntil(long now, long beat) {
        long origin = Math.max(now, beat);
        if (origin > Long.MAX_VALUE - SEEN_HOLD) {
            return Long.MAX_VALUE;
        }
        return origin + SEEN_HOLD;
    }

    private static Key key(String dimension, UUID owner, boolean hot, int x, int y, int z) {
        return new Key(dimension, owner, hot, BlockKeys.pack(x, y, z));
    }

    private static ChunkRef chunk(String dimension, int x, int z) {
        return new ChunkRef(dimension, x >> 4, z >> 4);
    }

    private static String occupantGroup(String dimension, boolean hot) {
        return dimension + (hot ? "|hot" : "|cold");
    }

    private static String faceGroup(SeenKey key) {
        return key.dimension() + "|" + key.member() + "|" + key.action();
    }

    private static <K, V> void removeFrom(Map<K, Set<V>> index, K group, V value) {
        Set<V> values = index.get(group);
        if (values == null) {
            return;
        }
        values.remove(value);
        if (values.isEmpty()) {
            index.remove(group);
        }
    }

    private void makeRoom(String dimension, int x, int z, long now) {
        if (reclaimLeft <= 0) {
            return;
        }
        if (surfaces.size() >= SERVER_CAP) {
            int removed = walk(new ArrayList<>(expiry.keySet()), now, reclaimLeft, true);
            reclaimLeft -= removed;
        }
        if (reclaimLeft > 0 && chunkFull(dimension, x, z)) {
            int removed = reclaimDimension(dimension, now, reclaimLeft);
            reclaimLeft -= removed;
        }
    }

    private boolean chunkFull(String dimension, int x, int z) {
        Set<Key> inChunk = chunks.get(chunk(dimension, x, z));
        return inChunk != null && inChunk.size() >= CHUNK_CAP;
    }

    private int reclaimOmissionDimension(String dimension, long now, int limit) {
        int removed = 0;
        TreeMap<Long, Set<Key>> due = omissionExpiry.get(dimension);
        if (due != null) {
            while (removed < limit && !due.isEmpty()) {
                Map.Entry<Long, Set<Key>> first = due.firstEntry();
                if (first.getKey() > now) {
                    break;
                }
                Key key = first.getValue().iterator().next();
                Long stored = storedMiss(key);
                if (stored == null || stored.longValue() != first.getKey()) {
                    first.getValue().remove(key);
                    if (first.getValue().isEmpty()) {
                        due.remove(first.getKey());
                    }
                    removed++;
                    continue;
                }
                forgetOmission(key);
                removed++;
            }
            if (due.isEmpty()) {
                omissionExpiry.remove(dimension);
            }
        }
        if (removed >= limit) {
            return removed;
        }
        TreeMap<Long, Set<BlindKey>> blinds = blindExpiry.get(dimension);
        if (blinds == null) {
            return removed;
        }
        while (removed < limit && !blinds.isEmpty()) {
            Map.Entry<Long, Set<BlindKey>> first = blinds.firstEntry();
            if (first.getKey() > now) {
                break;
            }
            BlindKey blindKey = first.getValue().iterator().next();
            Long stored = blindUntil.get(blindKey);
            if (stored == null || stored.longValue() != first.getKey()) {
                first.getValue().remove(blindKey);
                if (first.getValue().isEmpty()) {
                    blinds.remove(first.getKey());
                }
                removed++;
                continue;
            }
            unindexBlind(blindKey, stored);
            blindUntil.remove(blindKey);
            omissionMarks--;
            unwatch(blindKey);
            removed++;
        }
        if (blinds.isEmpty()) {
            blindExpiry.remove(dimension);
        }
        return removed;
    }

    private void rememberOmission(Key key, long expiresAt, long now) {
        expireOverflow(now);
        BlindKey group = group(key);
        Long blindAt = blindUntil.get(group);
        if (blindAt != null) {
            if (expiresAt > blindAt) {
                retargetBlind(group, blindAt, expiresAt);
            }
            return;
        }
        Map<Key, Long> keys = omitted.computeIfAbsent(group, ignored -> new HashMap<>());
        watch(group);
        Long previous = keys.get(key);
        if (previous != null) {
            if (expiresAt > previous) {
                unindexMiss(key, previous);
                keys.put(key, expiresAt);
                indexMiss(key, expiresAt);
            }
            return;
        }
        if (keys.size() >= CHUNK_CAP) {
            foldBlind(group, keys, expiresAt);
            return;
        }
        if (omissionMarks >= SERVER_CAP) {
            reclaimExpiredOmissions(now);
            keys = attachOmissions(group);
            if (blindUntil.containsKey(group) || keys.containsKey(key)) {
                return;
            }
            if (omissionMarks >= SERVER_CAP) {
                if (!keys.isEmpty()) {
                    foldBlind(group, keys, expiresAt);
                } else {
                    dropEmptyOmission(group);
                    noteOverflow(expiresAt);
                }
                return;
            }
        }
        if (omitted.get(group) != keys) {
            keys = attachOmissions(group);
        }
        keys.put(key, expiresAt);
        omissionMarks++;
        indexMiss(key, expiresAt);
    }

    private void forgetOmission(Key key) {
        Map<Key, Long> keys = omitted.get(group(key));
        if (keys == null) {
            return;
        }
        Long at = keys.remove(key);
        if (at == null) {
            return;
        }
        if (keys.isEmpty()) {
            omitted.remove(group(key));
        }
        unindexMiss(key, at);
        omissionMarks--;
        unwatch(group(key));
    }

    private void discardOmissions(String dimension, UUID owner, Boolean hot, ChunkRef only) {
        Set<BlindKey> found = omissionTargets(dimension, owner, hot, only);
        if (found == null || found.isEmpty()) {
            return;
        }
        for (BlindKey group : new ArrayList<>(found)) {
            if (!groupMatches(group, dimension, owner, hot, only)) {
                continue;
            }
            Map<Key, Long> keys = omitted.remove(group);
            if (keys != null) {
                for (Map.Entry<Key, Long> miss : keys.entrySet()) {
                    unindexMiss(miss.getKey(), miss.getValue());
                    omissionMarks--;
                }
            }
            Long until = blindUntil.remove(group);
            if (until != null) {
                unindexBlind(group, until);
                omissionMarks--;
            }
            unwatch(group);
        }
    }

    private Long storedMiss(Key key) {
        Map<Key, Long> keys = omitted.get(group(key));
        return keys == null ? null : keys.get(key);
    }

    private void retargetBlind(BlindKey group, Long previous, long expiresAt) {
        if (previous != null) {
            unindexBlind(group, previous);
        }
        blindUntil.put(group, expiresAt);
        indexBlind(group, expiresAt);
    }

    private void indexMiss(Key key, long expiresAt) {
        omissionExpiry.computeIfAbsent(key.dimension(), ignored -> new TreeMap<>())
                .computeIfAbsent(expiresAt, ignored -> new HashSet<>()).add(key);
    }

    private void unindexMiss(Key key, long expiresAt) {
        TreeMap<Long, Set<Key>> due = omissionExpiry.get(key.dimension());
        if (due == null) {
            return;
        }
        removeFrom(due, expiresAt, key);
        if (due.isEmpty()) {
            omissionExpiry.remove(key.dimension());
        }
    }

    private void indexBlind(BlindKey group, long expiresAt) {
        blindExpiry.computeIfAbsent(group.chunk().dimension(), ignored -> new TreeMap<>())
                .computeIfAbsent(expiresAt, ignored -> new HashSet<>()).add(group);
    }

    private void unindexBlind(BlindKey group, long expiresAt) {
        TreeMap<Long, Set<BlindKey>> due = blindExpiry.get(group.chunk().dimension());
        if (due == null) {
            return;
        }
        removeFrom(due, expiresAt, group);
        if (due.isEmpty()) {
            blindExpiry.remove(group.chunk().dimension());
        }
    }

    private static boolean groupMatches(BlindKey group, String dimension, UUID owner, Boolean hot, ChunkRef only) {
        ChunkRef ref = group.chunk();
        if (only != null && !only.equals(ref)) {
            return false;
        }
        if (dimension != null && !dimension.equals(ref.dimension())) {
            return false;
        }
        if (owner != null && !owner.equals(group.owner())) {
            return false;
        }
        return hot == null || group.hot() == hot.booleanValue();
    }

    private static BlindKey group(Key key) {
        return new BlindKey(chunk(key.dimension(), BlockKeys.x(key.ground()), BlockKeys.z(key.ground())),
                key.owner(), key.hot());
    }

    private Map<Key, Long> attachOmissions(BlindKey group) {
        Map<Key, Long> live = omitted.get(group);
        if (live == null) {
            live = new HashMap<>();
            omitted.put(group, live);
        }
        watch(group);
        return live;
    }

    private void dropEmptyOmission(BlindKey group) {
        Map<Key, Long> live = omitted.get(group);
        if ((live != null && !live.isEmpty()) || blindUntil.containsKey(group)) {
            return;
        }
        omitted.remove(group);
        unwatch(group);
    }

    private void foldBlind(BlindKey group, Map<Key, Long> keys, long expiresAt) {
        long until = expiresAt;
        for (Map.Entry<Key, Long> entry : new ArrayList<>(keys.entrySet())) {
            keys.remove(entry.getKey());
            unindexMiss(entry.getKey(), entry.getValue());
            omissionMarks--;
            if (entry.getValue() != null && entry.getValue() > until) {
                until = entry.getValue();
            }
        }
        omitted.remove(group);
        Long previous = blindUntil.get(group);
        if (previous == null) {
            omissionMarks++;
        }
        retargetBlind(group, previous, until);
        watch(group);
    }

    private void reclaimExpiredOmissions(long now) {
        if (reclaimLeft <= 0) {
            return;
        }
        LinkedHashSet<String> names = new LinkedHashSet<>();
        names.addAll(omissionExpiry.keySet());
        names.addAll(blindExpiry.keySet());
        for (String dimension : names) {
            if (reclaimLeft <= 0) {
                break;
            }
            int removed = reclaimOmissionDimension(dimension, now, reclaimLeft);
            reclaimLeft -= removed;
        }
    }

    private void noteOverflow(long expiresAt) {
        if (expiresAt > overflowUntil) {
            overflowUntil = expiresAt;
        }
    }

    private void expireOverflow(long now) {
        if (overflowUntil != Long.MIN_VALUE && now >= overflowUntil) {
            overflowUntil = Long.MIN_VALUE;
        }
    }

    private void watch(BlindKey group) {
        Set<BlindKey> known = omissionChunks.get(group.chunk());
        if (known != null && known.contains(group)) {
            return;
        }
        omissionChunks.computeIfAbsent(group.chunk(), ignored -> new HashSet<>()).add(group);
        omissionOwners.computeIfAbsent(group.owner(), ignored -> new HashSet<>()).add(group);
        omissionDimensions.computeIfAbsent(group.chunk().dimension(), ignored -> new HashSet<>()).add(group);
        omissionTemperatures.computeIfAbsent(group.hot(), ignored -> new HashSet<>()).add(group);
    }

    private void unwatch(BlindKey group) {
        if (omitted.containsKey(group) || blindUntil.containsKey(group)) {
            return;
        }
        removeFrom(omissionChunks, group.chunk(), group);
        removeFrom(omissionOwners, group.owner(), group);
        removeFrom(omissionDimensions, group.chunk().dimension(), group);
        removeFrom(omissionTemperatures, group.hot(), group);
    }

    private Set<BlindKey> omissionTargets(String dimension, UUID owner, Boolean hot, ChunkRef only) {
        if (only != null) {
            return omissionChunks.get(only);
        }
        if (owner != null) {
            return omissionOwners.get(owner);
        }
        if (hot != null) {
            return omissionTemperatures.get(hot);
        }
        if (dimension != null) {
            return omissionDimensions.get(dimension);
        }
        return null;
    }

    /**
     * 配置线程只负责入队。服务端主线程按发布顺序消费，
     * 中间的关闭不会因为最终档位相同而被吃掉。
     */
    public static final class ModeHandoff {
        public static final class Modes {
            private String wood = "OFF";
            private String fire = "OFF";
            private boolean known;

            public String wood() {
                return wood;
            }

            public String fire() {
                return fire;
            }

            public boolean known() {
                return known;
            }

            public void reset() {
                wood = "OFF";
                fire = "OFF";
                known = false;
            }

            public void knownOff() {
                wood = "OFF";
                fire = "OFF";
                known = true;
            }
        }

        public record Pulse(String wood, String fire, boolean unload) {
        }

        private final ConcurrentLinkedQueue<Pulse> pending = new ConcurrentLinkedQueue<>();

        public void publish(String wood, String fire, boolean unload) {
            pending.add(new Pulse(normalize(wood), normalize(fire), unload));
        }

        public int pending() {
            return pending.size();
        }

        public void clear() {
            pending.clear();
        }

        public int consume(TrialLedger ledger, Modes modes, Runnable unloaded) {
            int applied = 0;
            boolean reset = false;
            Pulse pulse;
            while ((pulse = pending.poll()) != null) {
                if (pulse.unload()) {
                    ledger.clear();
                    modes.knownOff();
                    reset = true;
                } else {
                    apply(ledger, modes, pulse.wood(), pulse.fire());
                }
                applied++;
            }
            if (reset && unloaded != null) {
                unloaded.run();
            }
            return applied;
        }

        public static void apply(TrialLedger ledger, Modes modes, String wood, String fire) {
            String nextWood = normalize(wood);
            String nextFire = normalize(fire);
            if (modes.known && !nextWood.equals(modes.wood)) {
                ledger.retire(false);
            }
            if (modes.known && !nextFire.equals(modes.fire)) {
                ledger.retire(true);
            }
            modes.wood = nextWood;
            modes.fire = nextFire;
            modes.known = true;
            if (!TrialBudget.indexSide(nextWood) && !TrialBudget.indexSide(nextFire) && !ledger.isEmpty()) {
                ledger.clear();
            }
        }

        private static String normalize(String mode) {
            if ("OBSERVE".equals(mode) || "TRIAL".equals(mode)) {
                return mode;
            }
            return "OFF";
        }
    }
}

