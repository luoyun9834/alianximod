package com.bslx.XueXiMod.worldinteraction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 热地裁决。不读世界、不放火、不产种。
 * 一档与二档保留各自声明：未领悟走基础列，灼地已生效才走通玄列。
 * 只有这一发实际是三档才进化境列。学习高阶不抬升别的术式。档外拒绝。
 * 真实水面只冒白汽，不反查浅洼。
 */
public final class HeatPlans {
    public static final int FALLBACK_GRASS = 160;
    public static final int FALLBACK_SOIL = 120;
    public static final int FALLBACK_ROCK = 180;
    public static final int FALLBACK_EMBER = 60;
    public static final int FALLBACK_HURT = 60;
    public static final int TICK_CAP = 72000;
    public static final long COPY_MEMORY = 200L;

    public enum Material {
        GRASS,
        SOIL,
        ROCK,
        DEEPSLATE,
        WATER,
        OTHER
    }

    /** 这一发自己的声明档。三档互不改写，学习进度不能冒充。 */
    public enum Band {
        ONE,
        TWO,
        THREE
    }

    /** 材质列。基础列是未领悟，通玄列要灼地生效，化境列只收实际三档。 */
    public enum Column {
        MORTAL,
        MYSTIC,
        TRANSCENDENT
    }

    public enum Kind {
        NONE,
        SPARK,
        SCORCH,
        STEAM,
        EMBER,
        OPEN_FIRE,
        HOT_SOIL,
        HOT_ROCK
    }

    public record Plan(Kind kind, int damage, String durationKey, int fallbackTicks, boolean persistent,
                       boolean evaporateShallow) {
        public static final Plan NONE = new Plan(Kind.NONE, 0, "", 0, false, false);
    }

    private HeatPlans() {
    }

    /**
     * 只认 T 已经声明并派发的手动接触。不按术式名再做一份名单。
     * 一档、二档、三档都收；自动轮、回放和没有成员的直接输入不收。
     */
    public static boolean acceptsContact(boolean declared, boolean manual, int stage, UUID member) {
        return declared && manual && member != null && stage >= 1 && stage <= 3;
    }

    public static Material fromTokens(boolean water, boolean deepslate, boolean grass, boolean soil, boolean rock) {
        if (water) {
            return Material.WATER;
        }
        if (deepslate) {
            return Material.DEEPSLATE;
        }
        if (grass) {
            return Material.GRASS;
        }
        if (soil) {
            return Material.SOIL;
        }
        if (rock) {
            return Material.ROCK;
        }
        return Material.OTHER;
    }

    /** 原版水面保留给白汽。含水方块、未知液体和世界边界外都不留热地。 */
    public static boolean rejectsSurface(boolean vanillaWater, boolean occupiedFluid, boolean outsideBorder) {
        if (outsideBorder) {
            return true;
        }
        return occupiedFluid && !vanillaWater;
    }

    /** 同刻多格时下标越小越先结算；伤害更高的永远排在前面。 */
    public static int strongestIndex(int[] damages) {
        if (damages == null || damages.length == 0) {
            return -1;
        }
        int best = 0;
        for (int index = 1; index < damages.length; index++) {
            if (damages[index] > damages[best]) {
                best = index;
            }
        }
        return best;
    }

    /** 浅洼消耗只在已有蒸发请求且试行开启时成立。关闭和观察都不消耗。 */
    public static boolean spendsShallow(boolean evaporateRequested, boolean trialOpen) {
        return evaporateRequested && trialOpen;
    }

    /**
     * 临时地形关掉、过期、卸载、越界或材质变了，这一面就不再存在。
     * 关闭后不能灼伤，也不能被水消耗。
     */
    public static boolean surfaceOpen(boolean temporaryTerrain, boolean loaded, boolean inBounds, boolean insideBorder,
                                      boolean materialSame, boolean beforeExpiry) {
        return temporaryTerrain && loaded && inBounds && insideBorder && materialSame && beforeExpiry;
    }

    /** 全服名单取出主人后还要复核。换维、掉线、死亡、旁观或已失效都不能远程灼伤或产种。 */
    public static boolean casterReady(boolean listed, boolean sameDimension, boolean alive, boolean spectator,
                                      boolean invalid, boolean connected) {
        return listed && sameDimension && alive && !spectator && !invalid && connected;
    }

    /** 目标必须仍在这一维，并且还活着。 */
    public static boolean targetReady(boolean sameDimension, boolean alive, boolean removed) {
        return sameDimension && alive && !removed;
    }

    /** 出手前的权威状态。关闭的热面、失效主人和已死目标都不打。 */
    public static boolean mayBurn(boolean surfaceOpen, boolean casterReady, boolean targetReady, boolean damageAllowed,
                                  boolean admitted, int damage) {
        return surfaceOpen && casterReady && targetReady && damageAllowed && admitted && damage > 0;
    }

    /** 伤害已经打中之后。回调若拆掉热面、主人或目标，就不再产种。 */
    public static boolean maySeed(boolean hurtLanded, boolean surfaceOpen, boolean casterReady, boolean targetReady,
                                  boolean damageAllowed) {
        return hurtLanded && surfaceOpen && casterReady && targetReady && damageAllowed;
    }

    /** 水要消耗热面，面必须仍开着，并且本来就允许消。 */
    public static boolean mayCool(boolean surfaceOpen, boolean coolable) {
        return surfaceOpen && coolable;
    }

    public enum Retirement {
        QUIET,
        END,
        QUENCH
    }

    /** 自然结束只留余烬。成功熄灭不重放明火或红石。 */
    public static boolean replayHeat(Retirement retirement) {
        return retirement == Retirement.END;
    }

    /** 成功熄灭只发一次白汽和灭火声。 */
    public static boolean extinguishOnce(Retirement retirement) {
        return retirement == Retirement.QUENCH;
    }

    /** 档外返回 null。不把二档收成一档，也不把学习进度写成三档。 */
    public static Band band(int stage) {
        return switch (stage) {
            case 1 -> Band.ONE;
            case 2 -> Band.TWO;
            case 3 -> Band.THREE;
            default -> null;
        };
    }

    /**
     * 一二档未领悟是基础列，灼地生效后是通玄列。
     * 只有声明档就是三档时直接化境列；灼地不能把一二档送进化境。
     */
    public static Column column(int stage, boolean scorch) {
        Band declared = band(stage);
        if (declared == null) {
            return null;
        }
        if (declared == Band.THREE) {
            return Column.TRANSCENDENT;
        }
        return scorch ? Column.MYSTIC : Column.MORTAL;
    }

    /** 先定这一发的材质列，再取该列结果。水面在三列都只冒白汽。 */
    public static Plan plan(Material material, int stage, boolean scorch) {
        return plan(material, column(stage, scorch));
    }

    public static Plan plan(Material material, Column column) {
        if (material == null || column == null) {
            return Plan.NONE;
        }
        return switch (material) {
            case GRASS -> lasting(Kind.OPEN_FIRE, 1, "grassTicks", FALLBACK_GRASS);
            case SOIL -> column == Column.MORTAL
                    ? brief(Kind.SCORCH)
                    : lasting(Kind.HOT_SOIL, 2, "soilTicks", FALLBACK_SOIL);
            case ROCK -> switch (column) {
                case MORTAL -> brief(Kind.SPARK);
                case MYSTIC -> lasting(Kind.EMBER, 0, "emberTicks", FALLBACK_EMBER);
                case TRANSCENDENT -> lasting(Kind.HOT_ROCK, 3, "rockTicks", FALLBACK_ROCK);
            };
            case DEEPSLATE -> column == Column.TRANSCENDENT
                    ? lasting(Kind.HOT_ROCK, 3, "rockTicks", FALLBACK_ROCK)
                    : brief(Kind.SPARK);
            case WATER -> brief(Kind.STEAM);
            case OTHER -> Plan.NONE;
        };
    }

    public static int clampTicks(int configured, int fallback) {
        int value = configured > 0 ? configured : fallback;
        if (value <= 0) {
            return 0;
        }
        return Math.min(value, TICK_CAP);
    }

    public static int rank(Kind kind) {
        return switch (kind) {
            case EMBER -> 1;
            case OPEN_FIRE -> 2;
            case HOT_SOIL -> 3;
            case HOT_ROCK -> 4;
            default -> 0;
        };
    }

    public static boolean persistent(Kind kind) {
        return rank(kind) > 0;
    }

    public static int damageOf(Kind kind) {
        return switch (kind) {
            case OPEN_FIRE -> 1;
            case HOT_SOIL -> 2;
            case HOT_ROCK -> 3;
            default -> 0;
        };
    }

    static int tail(Kind kind, int ticks) {
        return kind == Kind.OPEN_FIRE ? (int) Math.min(60L, Math.max(0L, ticks * 3L / 8L)) : 0;
    }

    /** 每跳只打 1 点。热度优先级与种火池不随草火时长增加。 */
    public static int hopDamage(Kind kind) {
        return damageOf(kind) > 0 ? 1 : 0;
    }

    /** 从第 0 刻用同一扇受伤门走到截止。余温没有跳跃。 */
    public static int stayTotal(Kind kind, int duration, int interval) {
        int hop = hopDamage(kind);
        if (hop <= 0 || duration <= 0 || interval <= 0) {
            return 0;
        }
        HurtGate gate = new HurtGate();
        UUID target = new UUID(0L, kind.ordinal() + 1L);
        int total = 0;
        for (long now = 0L; now < duration - tail(kind, duration); now++) {
            if (!gate.canAdmit(target, now, interval) || !gate.commit(target, now, interval)) {
                continue;
            }
            total += hop;
        }
        return total;
    }

    /** 上方覆液或实心碰撞挡住，或支撑不再承托，热面就不可见。调用方要先把原版火当成不挡。 */
    public static boolean faceOpen(boolean supportLoaded, boolean supportHolds, boolean aboveLoaded,
                                    boolean aboveCovered) {
        return supportLoaded && supportHolds && aboveLoaded && !aboveCovered;
    }

    /** 明火、热土、灼岩对应基线伤害次数。余温和瞬时表现不产种。 */
    public static int seedPool(Kind kind) {
        return switch (kind) {
            case OPEN_FIRE -> 1;
            case HOT_SOIL -> 2;
            case HOT_ROCK -> 3;
            default -> 0;
        };
    }

    public static boolean applyLanding(Plot plot, FaceSeen seen, UUID member, Kind kind, long now, int ticks,
                                       boolean seeded) {
        if (plot == null || seen == null || !seen.admit(member, now)) {
            return false;
        }
        if (!plot.place(kind, now, ticks, seeded, seen.distinctNow())) {
            seen.undo();
            return false;
        }
        return true;
    }

    /** 每束独有。以实际热面实例为凭据，熄灭后同坐标的新面不能续拍。 */
    public static final class Focus {
        private Plot source;
        private UUID member;
        private long previous;
        private int beats;
        final long memory;

        public Focus(int lifetime) {
            memory = Math.max(COPY_MEMORY, (long) lifetime + 1);
        }

        public boolean tracking() {
            return beats > 0;
        }

        public void reset() {
            beats = 0;
        }

        void finish(long now) {
            if (previous != now) reset();
        }

        void bind(Plot plot, UUID origin) {
            source = plot;
            member = origin;
            reset();
        }

        boolean sourceIs(Plot plot, UUID origin) {
            return source == plot && origin != null && origin.equals(member);
        }

        int beat(Plot plot, UUID origin, long now, int interval) {
            if (interval <= 0 || plot == null || !sourceIs(plot, origin)
                    || plot.kind != Kind.EMBER || now >= plot.expiry) {
                reset();
                return 0;
            }
            long gap = now - previous;
            if (beats > 0 && gap >= 0 && gap < interval) {
                return 0;
            }
            beats = beats == 0 || gap < 0 || gap > interval + 2L ? 1 : beats + 1;
            previous = now;
            return beats;
        }

        boolean promote(Plot plot, long now, int ticks, boolean seeded) {
            if (beats != 3 || source != plot || previous != now || plot.kind != Kind.EMBER
                    || now >= plot.expiry || ticks <= 0) {
                return false;
            }
            reset();
            plot.place(Kind.HOT_ROCK, now, ticks, false, false);
            if (seeded) {
                plot.seedCap = seedPool(Kind.HOT_ROCK);
            }
            return true;
        }
    }

    static boolean room(int total, int personal, int chunk) {
        return total < 512 && personal < 128 && chunk < 64;
    }

    /** 服务器与施术者共享额度，区块数量由各维度的区块索引提供。 */
    static final class Capacity {
        private final Map<UUID, Integer> counts = new HashMap<>();
        private int total;

        boolean reserve(UUID owner, int chunk) {
            if (!room(total, counts.getOrDefault(owner, 0), chunk)) return false;
            counts.merge(owner, 1, Integer::sum);
            total++;
            return true;
        }

        void release(UUID owner) {
            Integer count = counts.get(owner);
            if (count == null) return;
            if (count == 1) counts.remove(owner);
            else counts.put(owner, count - 1);
            total--;
        }
    }

    public static final class Plot {
        private long fading;
        private Kind kind = Kind.NONE;
        private long expiry;
        private int seedCap;
        private int seedSpent;
        private boolean overlapped;
        private boolean faceShared;

        public boolean place(Kind incoming, long now, int ticks, boolean seededHit, boolean distinct) {
            if (!persistent(incoming) || ticks <= 0 || now < 0L) {
                return false;
            }
            boolean first = rank(kind) == 0;
            int incomingRank = rank(incoming);
            int currentRank = rank(kind);
            if (incomingRank > currentRank || (incomingRank == currentRank && now + ticks > expiry)) {
                fading = now + ticks - tail(incoming, ticks);
            }
            if (currentRank == 0 || incomingRank > currentRank) {
                kind = incoming;
                expiry = now + ticks;
            } else if (incomingRank == currentRank) {
                kind = incoming;
                long fresh = now + ticks;
                if (fresh > expiry) {
                    expiry = fresh;
                }
            }
            if (distinct) {
                overlapped = true;
            }
            if (seededHit && (first || distinct)) {
                int pool = seedPool(incoming);
                if (pool > seedCap) {
                    seedCap = pool;
                }
            }
            return true;
        }

        public void setFaceShared(boolean shared) {
            faceShared = shared;
        }

        public boolean overlap() {
            return overlapped || faceShared;
        }

        public boolean coolable(boolean topFace, boolean loaded, boolean surfaceSame, long now) {
            return persistent(kind) && topFace && loaded && surfaceSame && now < expiry && !overlap() && seedCap <= 0;
        }

        int priority(long now) {
            return now < fading ? damage() : 0;
        }

        boolean weak(long now) {
            return kind == Kind.OPEN_FIRE && now >= fading && now < expiry;
        }

        boolean canSeed(long now) {
            return priority(now) > 0 && seedSpent < seedCap;
        }

        public int takeSeed() {
            if (seedSpent >= seedCap) {
                return 0;
            }
            seedSpent += 1;
            return 1;
        }

        public Kind kind() {
            return kind;
        }

        public long expiry() {
            return expiry;
        }

        public int damage() {
            return damageOf(kind);
        }

        public boolean seedMarked() {
            return seedCap > 0;
        }

        public int seedLeft() {
            return Math.max(0, seedCap - seedSpent);
        }

        public int memberCount() {
            if (overlapped) {
                return 2;
            }
            return rank(kind) > 0 ? 1 : 0;
        }
    }

    /** 同一目标跨格、跨来源共用。时钟倒退不放行。 */
    public static final class HurtGate {
        private final java.util.Map<UUID, Long> last = new java.util.HashMap<>();

        public boolean canAdmit(UUID target, long now, int interval) {
            if (target == null || interval <= 0) {
                return false;
            }
            Long previous = last.get(target);
            return previous == null || (now >= previous.longValue() && now - previous.longValue() >= interval);
        }

        /** 只有伤害已经打中才记冷却。失败的询问不能靠这个方法补记。 */
        public boolean commit(UUID target, long now, int interval) {
            if (!canAdmit(target, now, interval)) {
                return false;
            }
            last.put(target, now);
            if (last.size() > 512) {
                discardExpired(now, interval);
            }
            return true;
        }

        public void discardExpired(long now, int interval) {
            if (interval <= 0) {
                return;
            }
            last.entrySet().removeIf(entry -> {
                long age = now - entry.getValue().longValue();
                return age < 0L || age >= interval;
            });
        }
    }

    private static Plan lasting(Kind kind, int damage, String key, int fallback) {
        return new Plan(kind, damage, key, fallback, true, false);
    }

    private static Plan brief(Kind kind) {
        return new Plan(kind, 0, "", 0, false, false);
    }

    /**
     * 同一热面的成员记忆。只留锚点和近期去重，重叠一旦成立就记住。
     * 回收过期键不会清掉热面，也不会把重叠面降成可消。
     */
    public static final class FaceSeen {
        public static final int CAP = 32;
        private final int cap;
        private final LinkedHashMap<UUID, Long> recent = new LinkedHashMap<>();
        private UUID anchor;
        private boolean overlapped;
        private UUID pending;
        private boolean pendingDistinct;
        private boolean pendingAnchor;
        private boolean pendingOverlap;

        public FaceSeen() {
            this(CAP);
        }

        public FaceSeen(int cap) {
            this.cap = Math.max(1, cap);
        }

        public boolean admit(UUID member, long now) {
            pending = null;
            pendingDistinct = false;
            pendingAnchor = false;
            pendingOverlap = false;
            if (member == null || now < 0L) {
                return false;
            }
            Long until = recent.get(member);
            if (until != null && until.longValue() > now) {
                return false;
            }
            if (until != null) {
                recent.remove(member);
            } else if (recent.size() >= cap) {
                reclaim(now, cap);
                if (recent.size() >= cap) {
                    return false;
                }
            }
            reclaim(now, 32);
            boolean distinct = anchor != null && !anchor.equals(member);
            boolean raised = distinct && !overlapped;
            if (anchor == null) {
                anchor = member;
                pendingAnchor = true;
            }
            if (distinct) {
                overlapped = true;
            }
            recent.put(member, Long.valueOf(now + COPY_MEMORY));
            pending = member;
            pendingDistinct = distinct;
            pendingOverlap = raised;
            return true;
        }

        public boolean distinctNow() {
            return pendingDistinct;
        }

        public void undo() {
            if (pending == null) {
                return;
            }
            recent.remove(pending);
            if (pendingAnchor) {
                anchor = null;
            }
            if (pendingOverlap) {
                overlapped = false;
            }
            pending = null;
            pendingDistinct = false;
            pendingAnchor = false;
            pendingOverlap = false;
        }

        public int reclaim(long now) {
            return reclaim(now, Integer.MAX_VALUE);
        }

        public boolean occupied() {
            return anchor != null;
        }

        public boolean overlapped() {
            return overlapped;
        }

        public int size() {
            return recent.size();
        }

        private int reclaim(long now, int budget) {
            int removed = 0;
            Iterator<Map.Entry<UUID, Long>> entries = recent.entrySet().iterator();
            while (entries.hasNext() && removed < budget) {
                Map.Entry<UUID, Long> entry = entries.next();
                if (entry.getValue().longValue() > now) {
                    break;
                }
                entries.remove();
                removed += 1;
            }
            return removed;
        }
    }

    /** 同成员同格按键判断。只从最旧端回收已到期的记录，满员时不挤掉仍有效的去重。 */
    public static final class FlashBook {
        public static final int CAP = 4096;
        private final int cap;
        private final Map<Key, Long> until = new HashMap<>();
        private final java.util.TreeMap<Long, LinkedHashSet<Key>> deadlines = new java.util.TreeMap<>();

        public record Key(UUID owner, UUID member, long packedPos) {
        }

        public FlashBook() {
            this(CAP);
        }

        public FlashBook(int cap) {
            this.cap = Math.max(1, cap);
        }

        public boolean claim(UUID owner, UUID member, long packedPos, long now, long memory) {
            if (owner == null || member == null || memory <= 0L || now < 0L) {
                return false;
            }
            Key key = new Key(owner, member, packedPos);
            Long live = until.get(key);
            if (live != null && live.longValue() > now) {
                return false;
            }
            if (live != null) {
                LinkedHashSet<Key> bucket = deadlines.get(live);
                bucket.remove(key);
                if (bucket.isEmpty()) deadlines.remove(live);
                until.remove(key);
            }
            reclaim(now, 32);
            if (until.size() >= cap) return false;
            long expiry = now + memory;
            until.put(key, expiry);
            deadlines.computeIfAbsent(expiry, ignored -> new LinkedHashSet<>()).add(key);
            return true;
        }

        public int reclaim(long now) {
            return reclaim(now, Integer.MAX_VALUE);
        }

        public int size() {
            return until.size();
        }

        private int reclaim(long now, int budget) {
            int removed = 0;
            while (!deadlines.isEmpty() && removed < budget && deadlines.firstKey() <= now) {
                LinkedHashSet<Key> bucket = deadlines.firstEntry().getValue();
                Iterator<Key> entries = bucket.iterator();
                while (entries.hasNext() && removed < budget) {
                    until.remove(entries.next());
                    entries.remove();
                    removed++;
                }
                if (bucket.isEmpty()) deadlines.pollFirstEntry();
            }
            return removed;
        }
    }

    /** 维度内的区块索引。卸载只取走该区块，不碰其他区块。 */
    public static final class ChunkBook {
        private final Map<Long, LinkedHashSet<Face>> byChunk = new HashMap<>();

        public record Face(UUID owner, int x, int y, int z) {
        }

        public static long key(int chunkX, int chunkZ) {
            return ((long) chunkX & 4294967295L) | (((long) chunkZ & 4294967295L) << 32);
        }

        public static long chunkOf(int blockX, int blockZ) {
            return key(blockX >> 4, blockZ >> 4);
        }

        public boolean add(UUID owner, int x, int y, int z) {
            if (owner == null) {
                return false;
            }
            return byChunk.computeIfAbsent(chunkOf(x, z), ignored -> new LinkedHashSet<>()).add(new Face(owner, x, y, z));
        }

        public boolean remove(UUID owner, int x, int y, int z) {
            if (owner == null) {
                return false;
            }
            long chunk = chunkOf(x, z);
            LinkedHashSet<Face> faces = byChunk.get(chunk);
            if (faces == null) {
                return false;
            }
            boolean removed = faces.remove(new Face(owner, x, y, z));
            if (faces.isEmpty()) {
                byChunk.remove(chunk);
            }
            return removed;
        }

        public List<Face> removeChunk(int chunkX, int chunkZ) {
            LinkedHashSet<Face> faces = byChunk.remove(key(chunkX, chunkZ));
            if (faces == null || faces.isEmpty()) {
                return List.of();
            }
            return new ArrayList<>(faces);
        }

        public int facesIn(int chunkX, int chunkZ) {
            LinkedHashSet<Face> faces = byChunk.get(key(chunkX, chunkZ));
            return faces == null ? 0 : faces.size();
        }

        public int chunks() {
            return byChunk.size();
        }
    }
}
