package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.IndependentCooldown;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 剑技四个链条各自记冷却。法杖的冷却写在这根法杖上，不占用剑技槽，也不跟另一根法杖共用。
 */
public final class CastCooldown {
    private static final String STAFF_READY = "xueximod_cast_ready";
    private static final String STAFF_SESSION = "xueximod_cast_session";
    private static final String STAFF_START = "xueximod_cast_start";
    private static final String STAFF_WORLD = "xueximod_cast_world";
    private static final ConcurrentHashMap<UUID, SwordGaps> SWORD_GAPS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Boolean> EXECUTING = new ConcurrentHashMap<>();
    // 伞的锁键仍只含物品身份，另记本次持锁人，避免一次施法刷新全服背包。
    private static final ConcurrentHashMap<String, UUID> STAFF_OWNERS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Long> PLAYER_REVISION = new ConcurrentHashMap<>();
    private static final AtomicLong SHARED_REVISION = new AtomicLong();
    private static long castSession = System.nanoTime();
    private static long sessionGameTime;
    /** 临时测试。为真时不看重放时刻，正在结算的那一发仍占着执行锁。 */
    private static boolean cooldownIgnored = false;

    private CastCooldown() {
    }

    /** 新的一局服务器开始。法杖上旧的绝对 tick 不再当成冷却。 */
    public static void beginSession() {
        castSession = System.nanoTime();
        sessionGameTime = 0L;
        cooldownIgnored = false;
        SWORD_GAPS.clear();
        EXECUTING.clear();
        STAFF_OWNERS.clear();
        HoldRepeat.clear();
        PLAYER_REVISION.clear();
        SHARED_REVISION.incrementAndGet();
        IndependentCooldownStore.clearAll();
    }

    public static void endSession() {
        cooldownIgnored = false;
        sessionGameTime = 0L;
        SWORD_GAPS.clear();
        EXECUTING.clear();
        STAFF_OWNERS.clear();
        HoldRepeat.clear();
        PLAYER_REVISION.clear();
        SHARED_REVISION.incrementAndGet();
        IndependentCooldownStore.clearAll();
    }

    public static boolean cooldownIgnored() {
        return cooldownIgnored;
    }

    /** 打开时清掉已经记上的重放时刻。正在执行的锁不动。 */
    public static void setCooldownIgnored(boolean ignored) {
        if (cooldownIgnored == ignored) {
            return;
        }
        cooldownIgnored = ignored;
        SHARED_REVISION.incrementAndGet();
        if (!ignored) {
            return;
        }
        castSession = System.nanoTime();
        sessionGameTime = 0L;
        SWORD_GAPS.clear();
    }

    /** 这一局开始时的主世界时间。旧短冷却仍按服务器 tick 比较，快照再用它换回世界时间。 */
    public static long sessionGameTime() {
        return sessionGameTime;
    }

    public static void rememberSessionClock(long gameTime) {
        if (sessionGameTime == 0L && gameTime > 0L) {
            sessionGameTime = gameTime;
        }
    }

    public static String carrierKey(ServerPlayer player, ItemStack weapon, int slot) {
        if (StaffItem.holds(weapon)) {
            return staffLockKey(player.getUUID(), StaffItem.payIdentity(weapon));
        }
        return "sword:" + player.getUUID() + ":" + slot;
    }

    static String staffLockKey(UUID playerId, UUID staffId) {
        String key = "staff:" + staffId;
        STAFF_OWNERS.putIfAbsent(key, playerId);
        return key;
    }

    public static boolean acquire(String carrierKey) {
        if (carrierKey == null) {
            return false;
        }
        boolean acquired = EXECUTING.putIfAbsent(carrierKey, Boolean.TRUE) == null;
        if (acquired) {
            bumpCarrier(carrierKey);
        }
        return acquired;
    }

    public static void release(String carrierKey) {
        if (carrierKey != null && EXECUTING.remove(carrierKey) != null) {
            bumpCarrier(carrierKey);
            STAFF_OWNERS.remove(carrierKey);
        }
    }

    public static boolean busy(ServerPlayer player, ItemStack weapon, int slot) {
        if (executionVisible(player, weapon, slot)) {
            return true;
        }
        if (cooldownIgnored) {
            return false;
        }
        int gameTick = player.getServer().getTickCount();
        if (StaffItem.holds(weapon)) {
            return gameTick < staffReady(weapon);
        }
        if (slot < 0 || slot > 3) {
            return true;
        }
        int ready = swordReadyTick(player.getUUID(), slot);
        return ready > 0 && gameTick < ready;
    }

    /** 只看执行锁，不把短冷却算进去。 */
    public static boolean executing(ServerPlayer player, ItemStack weapon, int slot) {
        return executionVisible(player, weapon, slot);
    }

    /** 当前载体短冷却的服务器 tick 截止点。没有时返回 0。 */
    public static int readyTick(ServerPlayer player, ItemStack weapon, int slot) {
        if (cooldownIgnored || player == null || player.getServer() == null) {
            return 0;
        }
        if (StaffItem.holds(weapon)) {
            return staffReady(weapon);
        }
        if (slot < 0 || slot > 3) {
            return 0;
        }
        return swordReadyTick(player.getUUID(), slot);
    }

    public static void mark(ServerPlayer player, ItemStack weapon, int slot, int untilTick) {
        UmbrellaVisual.released(player, weapon);
        if (cooldownIgnored) {
            return;
        }
        if (player == null || player.getServer() == null) {
            return;
        }
        int nowTick = player.getServer().getTickCount();
        long worldNow = IndependentCooldownStore.clock(player);
        if (StaffItem.holds(weapon)) {
            CompoundTag updated = applyStaffMark(player.getUUID(), weapon.getTag(), nowTick, worldNow, untilTick);
            if (updated != null && weapon.getTag() == null) {
                weapon.setTag(updated);
            }
            return;
        }
        rememberSword(player.getUUID(), slot, nowTick, worldNow, untilTick);
    }

    private static int staffReady(ItemStack weapon) {
        CompoundTag tag = weapon.getTag();
        if (tag == null || !tag.contains(STAFF_READY) || tag.getLong(STAFF_SESSION) != castSession) {
            return 0;
        }
        return tag.getInt(STAFF_READY);
    }

    /** 该玩家这个独立术式还要多久。没有声明、已结束或标识为空时是 0。 */
    public static long remaining(ServerPlayer player, String techniqueId) {
        return IndependentCooldownStore.remaining(player, techniqueId, IndependentCooldownStore.clock(player));
    }

    /** 为一次真实开域占住这个术式。同一施法标识重复调用保持原预留，另一把伞不能同时占入。 */
    public static boolean tryReserve(ServerPlayer player, String techniqueId, UUID castId) {
        if (!declared(techniqueId)) {
            return false;
        }
        return IndependentCooldownStore.reserve(player, techniqueId, castId, IndependentCooldownStore.clock(player));
    }

    /**
     * 用真实开域回传的寿命和合计减免提交长冷却。
     * 只接受本次预留，旧回调不能提交后来的新锁。
     */
    public static void commitOpening(ServerPlayer player, String techniqueId, UUID castId,
                                     int actualLife, double reduction) {
        IndependentCooldown capability = capability(techniqueId);
        if (capability == null || player == null) {
            return;
        }
        Technique technique = com.bslx.XueXiMod.shu.TechniqueManager.getById(techniqueId);
        int duration = IndependentCooldownRules.openingTicks(
                IndependentCooldownRules.effectiveBaseTicks(technique), Math.max(0, actualLife),
                reduction, capability.lifetimeBufferTicks());
        IndependentCooldownStore.commit(player, techniqueId, castId, IndependentCooldownStore.clock(player), duration);
    }

    /** 取消或身份失效时释放未使用的预留。已经提交的长冷却不退回。 */
    public static void releaseReservation(ServerPlayer player, UUID castId) {
        IndependentCooldownStore.release(player, castId);
    }

    /** 独立宿主的短间隔。普通宿主返回 0，调用方继续用原冷却。 */
    public static int carrierGap(Technique host, double reduction) {
        return IndependentCooldownRules.carrierGap(host, reduction);
    }

    /** 当前玩家的冷却快照。短间隔和长冷却都换算成主世界时间。 */
    public static CooldownSnapshot snapshot(ServerPlayer player) {
        long now = IndependentCooldownStore.clock(player);
        rememberSessionClock(now);
        java.util.ArrayList<CooldownSnapshot.Carrier> carriers = new java.util.ArrayList<>();
        for (CooldownAvailability.CarrierView view : CooldownAvailability.visibleCarriers(player, now)) {
            carriers.add(new CooldownSnapshot.Carrier(view.staff(), view.staffId(), view.inventorySlot(), view.logicalSlot(),
                    view.peach(), view.gap(), view.allBlocked(), view.executing(), view.independentSlots()));
        }
        return new CooldownSnapshot(now, revision(player), carriers, IndependentCooldownStore.active(player, now));
    }

    /** 持久化长冷却和本次会话内的间隔、预留、执行锁及免冷却变化。 */
    public static long revision(ServerPlayer player) {
        UUID playerId = player == null ? null : player.getUUID();
        return combinedRevision(playerId, IndependentCooldownStore.revision(player));
    }

    private static boolean declared(String techniqueId) {
        return capability(techniqueId) != null;
    }

    private static IndependentCooldown capability(String techniqueId) {
        ReleaseDefinition definition = techniqueId == null ? null : ReleaseRegistry.get(techniqueId);
        return definition == null ? null : definition.independentCooldown();
    }

    /** 快照只看已有身份，避免给没施过法的伞创建 UUID。 */
    static boolean executionVisible(ServerPlayer player, ItemStack weapon, int slot) {
        if (StaffItem.holds(weapon)) {
            UUID identity = StaffItem.peekPayIdentity(weapon);
            return identity != null && executionHeld("staff:" + identity);
        }
        if (player == null || slot < 0 || slot > 3) {
            return false;
        }
        return executionHeld("sword:" + player.getUUID() + ":" + slot);
    }

    static boolean executionHeld(String carrierKey) {
        return carrierKey != null && EXECUTING.containsKey(carrierKey);
    }

    static void forgetRuntime(UUID playerId) {
        if (playerId != null) {
            PLAYER_REVISION.remove(playerId);
        }
    }

    static long combinedRevision(UUID playerId, long storedRevision) {
        long total = addRevision(Math.max(0L, storedRevision), SHARED_REVISION.get());
        if (playerId == null) {
            return total;
        }
        Long local = PLAYER_REVISION.get(playerId);
        return local == null ? total : addRevision(total, local);
    }

    /** 记下这一次真实短冷却。延长保留原起点；没有变化时不写标签。 */
    static CompoundTag applyStaffMark(UUID playerId, CompoundTag existing, int nowTick, long worldNow, int untilTick) {
        CompoundTag updated = updateStaffTag(existing, nowTick, worldNow, untilTick);
        if (updated != null) {
            bumpPlayer(playerId);
        }
        return updated;
    }

    static CompoundTag updateStaffTag(CompoundTag existing, int nowTick, long worldNow, int untilTick) {
        if (cooldownIgnored || untilTick <= nowTick) {
            return null;
        }
        boolean sameSession = existing != null && existing.getLong(STAFF_SESSION) == castSession;
        int previousReady = sameSession && existing.contains(STAFF_READY) ? existing.getInt(STAFF_READY) : 0;
        int previousStart = previousReady;
        if (sameSession && existing.contains(STAFF_START)) {
            previousStart = existing.getInt(STAFF_START);
        }
        long previousWorld = sameSession && existing.contains(STAFF_WORLD) ? existing.getLong(STAFF_WORLD) : worldNow;
        GapMark noted = noteGap(previousStart, previousReady, previousWorld, sameSession, nowTick, worldNow, untilTick);
        if (!noted.changed()) {
            return null;
        }
        CompoundTag tag = existing == null ? new CompoundTag() : existing;
        tag.putLong(STAFF_SESSION, castSession);
        tag.putInt(STAFF_START, noted.startTick());
        tag.putInt(STAFF_READY, noted.readyTick());
        tag.putLong(STAFF_WORLD, noted.worldStart());
        return tag;
    }

    static CooldownSnapshot.Window staffWindow(CompoundTag tag, int nowTick) {
        if (cooldownIgnored || tag == null || tag.getLong(STAFF_SESSION) != castSession || !tag.contains(STAFF_READY)) {
            return CooldownSnapshot.INACTIVE;
        }
        int ready = tag.getInt(STAFF_READY);
        int start = tag.contains(STAFF_START) ? tag.getInt(STAFF_START) : ready;
        long worldStart = tag.contains(STAFF_WORLD) ? tag.getLong(STAFF_WORLD) : 0L;
        return gapWindow(start, ready, worldStart, nowTick);
    }

    static boolean rememberSword(UUID playerId, int slot, int nowTick, long worldNow, int untilTick) {
        if (cooldownIgnored || playerId == null || slot < 0 || slot > 3 || untilTick <= nowTick) {
            return false;
        }
        SwordGaps marks = SWORD_GAPS.get(playerId);
        int previousStart = marks == null ? 0 : marks.startTick[slot];
        int previousReady = marks == null ? 0 : marks.readyTick[slot];
        long previousWorld = marks == null ? worldNow : marks.worldStart[slot];
        GapMark noted = noteGap(previousStart, previousReady, previousWorld, true, nowTick, worldNow, untilTick);
        if (!noted.changed()) {
            return false;
        }
        if (marks == null) {
            marks = new SwordGaps();
            SWORD_GAPS.put(playerId, marks);
        }
        marks.startTick[slot] = noted.startTick();
        marks.readyTick[slot] = noted.readyTick();
        marks.worldStart[slot] = noted.worldStart();
        bumpPlayer(playerId);
        return true;
    }

    static CooldownSnapshot.Window swordWindow(UUID playerId, int slot, int nowTick) {
        if (cooldownIgnored || playerId == null || slot < 0 || slot > 3) {
            return CooldownSnapshot.INACTIVE;
        }
        SwordGaps marks = SWORD_GAPS.get(playerId);
        if (marks == null) {
            return CooldownSnapshot.INACTIVE;
        }
        return gapWindow(marks.startTick[slot], marks.readyTick[slot], marks.worldStart[slot], nowTick);
    }

    static int swordReadyTick(UUID playerId, int slot) {
        if (playerId == null || slot < 0 || slot > 3) {
            return 0;
        }
        SwordGaps marks = SWORD_GAPS.get(playerId);
        return marks == null ? 0 : marks.readyTick[slot];
    }

    static CooldownSnapshot.Window gapWindow(int startTick, int readyTick, long worldStart, int nowTick) {
        if (cooldownIgnored || readyTick <= nowTick || readyTick <= startTick) {
            return CooldownSnapshot.INACTIVE;
        }
        long duration = (long) readyTick - startTick;
        long worldReady = worldStart > Long.MAX_VALUE - duration ? Long.MAX_VALUE : worldStart + duration;
        return new CooldownSnapshot.Window(worldStart, worldReady);
    }

    private static GapMark noteGap(int previousStart, int previousReady, long previousWorld, boolean sameSession,
                                   int nowTick, long worldNow, int untilTick) {
        int comparableReady = sameSession ? previousReady : 0;
        if (sameSession && untilTick <= comparableReady) {
            return GapMark.kept(previousStart, previousReady, previousWorld);
        }
        boolean fresh = !sameSession || comparableReady <= nowTick;
        int startTick = fresh ? nowTick : previousStart;
        long worldStart = fresh ? worldNow : previousWorld;
        return GapMark.moved(startTick, untilTick, worldStart);
    }

    private static void bumpCarrier(String carrierKey) {
        bumpPlayer(carrierKey.startsWith("staff:") ? STAFF_OWNERS.get(carrierKey) : swordOwner(carrierKey));
    }

    static void bumpPlayer(UUID playerId) {
        if (playerId == null) {
            SHARED_REVISION.incrementAndGet();
            return;
        }
        PLAYER_REVISION.merge(playerId, 1L, Long::sum);
    }

    private static UUID swordOwner(String carrierKey) {
        if (carrierKey == null || !carrierKey.startsWith("sword:")) {
            return null;
        }
        int split = carrierKey.lastIndexOf(':');
        if (split <= "sword:".length()) {
            return null;
        }
        try {
            return UUID.fromString(carrierKey.substring("sword:".length(), split));
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    private static long addRevision(long base, long extra) {
        if (extra <= 0L) {
            return base;
        }
        if (base > Long.MAX_VALUE - extra) {
            return Long.MAX_VALUE;
        }
        return base + extra;
    }

    private record GapMark(int startTick, int readyTick, long worldStart, boolean changed) {
        private static GapMark kept(int startTick, int readyTick, long worldStart) {
            return new GapMark(startTick, readyTick, worldStart, false);
        }

        private static GapMark moved(int startTick, int readyTick, long worldStart) {
            return new GapMark(startTick, readyTick, worldStart, true);
        }
    }

    private static final class SwordGaps {
        private final int[] startTick = new int[4];
        private final int[] readyTick = new int[4];
        private final long[] worldStart = new long[4];
    }
}
