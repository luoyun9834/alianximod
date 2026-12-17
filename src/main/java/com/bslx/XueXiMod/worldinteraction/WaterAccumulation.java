package com.bslx.XueXiMod.worldinteraction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * 积水三阶段、去重、造水门禁和过期回收。不读世界，也不放置方块。
 */
public final class WaterAccumulation {
    public static final int SOURCE_MEMBERS = 3;
    /** 同格去重窗口。垂丝迟到复制共用成员标识，窗满就拒绝新人，不淘汰旧成员。 */
    public static final int MEMBER_LIMIT = 12;
    public static final int REAP_LIMIT = 64;
    public static final int PRODUCED_CAP = 256;
    /** 距离上限还剩这么多时就开始轮转复核旧登记。 */
    public static final int PRODUCED_RECLAIM_SLACK = 16;
    public static final int GUIDE_DROP_LIMIT = 2;

    public enum Refusal {
        NONE,
        DUPLICATE,
        UNKNOWN_MEMBER,
        QUENCHED,
        TEMP_DISABLED,
        NOT_MANUAL,
        NOT_SNEAKING,
        OPEN,
        DENIED,
        EVAPORATING,
        OCCUPIED,
        CREATE_DISABLED,
        SATURATED
    }

    public record Memory(List<UUID> members, int settled, long wetUntil, long shallowUntil,
                         boolean shallowLive, boolean consumed, UUID recent, long recentUntil) {
        public Memory {
            if (members == null || members.isEmpty()) {
                members = List.of();
            } else if (members.size() > MEMBER_LIMIT) {
                members = List.copyOf(members.subList(0, MEMBER_LIMIT));
            } else {
                members = List.copyOf(members);
            }
            if (settled < 0) {
                settled = 0;
            } else if (settled > SOURCE_MEMBERS) {
                settled = SOURCE_MEMBERS;
            }
        }

        public static Memory empty() {
            return new Memory(List.of(), 0, 0L, 0L, false, false, null, 0L);
        }

        public boolean contains(UUID member) {
            return member != null && this.members.contains(member);
        }
    }

    public record Gates(boolean manual, boolean known, boolean sneaking, boolean enclosed,
                        boolean createWater, boolean tempTerrain, boolean evaporating,
                        boolean permission, boolean cellEmpty) {
    }

    public record Result(Memory memory, boolean wantWet, boolean wantShallow, boolean wantSource,
                         boolean quenched, boolean hintSneak, Refusal refusal) {
    }

    public record Timed(long expiry, boolean loaded) {
    }

    /** 过期进度清掉后的结果。clearProgress 为真时，调用方要撤掉浅洼索引。 */
    public record Opened(Memory memory, boolean clearProgress) {
    }

    private WaterAccumulation() {
    }

    public static boolean alreadyCounted(Memory memory, UUID member) {
        return memory != null && memory.contains(member);
    }

    public static Result arrive(Memory prior, UUID member, boolean quenched, Gates gates,
                                long now, int wetTicks, int shallowTicks) {
        Memory current = open(prior, now).memory();
        Gates safe = gates == null
                ? new Gates(false, false, false, false, false, false, true, false, false)
                : gates;
        int wetSpan = wetTicks > 0 ? wetTicks : 120;
        int shallowSpan = shallowTicks > 0 ? shallowTicks : 200;
        if (member == null || !safe.known()) {
            return stay(current, Refusal.UNKNOWN_MEMBER);
        }
        if (current.contains(member) || recent(current, member, now)) {
            return stay(current, Refusal.DUPLICATE);
        }
        if (!safe.manual()) {
            return stay(current, Refusal.NOT_MANUAL);
        }
        if (membersSaturated(current)) {
            return stay(current, Refusal.SATURATED);
        }
        List<UUID> members = appendMember(current.members(), member);
        if (quenched) {
            Memory spent = new Memory(members, current.settled(), current.wetUntil(), current.shallowUntil(),
                    current.shallowLive(), current.consumed(), member, now + (long) wetSpan);
            return new Result(spent, false, false, false, true, false, Refusal.QUENCHED);
        }
        int settled = current.settled() + 1;
        if (settled > SOURCE_MEMBERS) {
            settled = SOURCE_MEMBERS;
        }
        long wetUntil = now + (long) wetSpan;
        long holdUntil = now + (long) wetSpan;
        if (settled <= 1) {
            Memory wet = new Memory(members, settled, wetUntil, current.shallowUntil(), false, false,
                    member, holdUntil);
            return new Result(wet, true, false, false, false, false, Refusal.NONE);
        }
        if (settled == 2) {
            if (!safe.tempTerrain()) {
                Memory wet = new Memory(members, settled, wetUntil, current.shallowUntil(), false, false,
                        member, holdUntil);
                return new Result(wet, true, false, false, false, false, Refusal.TEMP_DISABLED);
            }
            Memory shallow = new Memory(members, settled, wetUntil, now + (long) shallowSpan, true, false,
                    member, holdUntil);
            return new Result(shallow, false, true, false, false, false, Refusal.NONE);
        }
        if (sourceAllowed(safe)) {
            Memory sourced = new Memory(members, settled, wetUntil, now, false, false, member, holdUntil);
            return new Result(sourced, false, false, true, false, false, Refusal.NONE);
        }
        Refusal refusal = sourceRefusal(safe);
        boolean hint = refusal == Refusal.NOT_SNEAKING;
        if (safe.tempTerrain()) {
            Memory shallow = new Memory(members, settled, wetUntil, now + (long) shallowSpan, true, false,
                    member, holdUntil);
            return new Result(shallow, false, true, false, false, hint, refusal);
        }
        boolean stillShallow = current.shallowLive() && !current.consumed() && now < current.shallowUntil();
        Memory wet = new Memory(members, settled, wetUntil, current.shallowUntil(), stillShallow, current.consumed(),
                member, holdUntil);
        return new Result(wet, !stillShallow, stillShallow, false, false, hint, refusal);
    }

    /**
     * 真实湿痕或浅洼到期后，进度不再保留。短时同成员防重单独留下，不能拿来升档或造水。
     * 截止当刻（now 等于 until）就算过期。
     */
    public static Opened open(Memory stored, long now) {
        if (stored == null) {
            return new Opened(Memory.empty(), false);
        }
        if (progressLive(stored, now)) {
            return new Opened(stored, false);
        }
        boolean clear = carriedProgress(stored);
        return new Opened(clear ? withoutProgress(stored, now) : stored, clear);
    }

    public static boolean progressLive(Memory memory, long now) {
        if (memory == null) {
            return false;
        }
        boolean shallow = memory.shallowLive() && !memory.consumed() && now < memory.shallowUntil();
        return shallow || now < memory.wetUntil();
    }

    public static boolean progressExpired(Memory memory, long now) {
        return !progressLive(memory, now);
    }

    public static boolean carriedProgress(Memory memory) {
        return memory != null
                && (memory.settled() > 0
                || memory.shallowLive()
                || memory.wetUntil() > 0L
                || memory.shallowUntil() > 0L
                || !memory.members().isEmpty());
    }

    /** 只留尚未结束的同成员防重，积水人数和阶段一律清零。 */
    public static Memory withoutProgress(Memory memory, long now) {
        if (memory != null && memory.recent() != null && now < memory.recentUntil()) {
            return new Memory(List.of(), 0, 0L, 0L, false, false, memory.recent(), memory.recentUntil());
        }
        return Memory.empty();
    }

    public static boolean recent(Memory memory, UUID member, long now) {
        return memory != null && member != null && member.equals(memory.recent()) && now < memory.recentUntil();
    }

    public static boolean sourceAllowed(Gates gates) {
        return gates != null
                && gates.manual()
                && gates.known()
                && gates.sneaking()
                && gates.enclosed()
                && gates.createWater()
                && !gates.evaporating()
                && gates.permission()
                && gates.cellEmpty();
    }

    public static Refusal sourceRefusal(Gates gates) {
        if (gates == null || !gates.known() || !gates.manual()) {
            return Refusal.NOT_MANUAL;
        }
        if (!gates.createWater()) {
            return Refusal.CREATE_DISABLED;
        }
        if (gates.evaporating()) {
            return Refusal.EVAPORATING;
        }
        if (!gates.permission()) {
            return Refusal.DENIED;
        }
        if (!gates.cellEmpty()) {
            return Refusal.OCCUPIED;
        }
        if (!gates.enclosed()) {
            return Refusal.OPEN;
        }
        if (!gates.sneaking()) {
            return Refusal.NOT_SNEAKING;
        }
        return Refusal.NONE;
    }

    /** 同维、同服、在线、未移除、存活，且不是旁观或假人，才可以改这一格。 */
    public static boolean editorReady(boolean alive, boolean connected, boolean sameDimension, boolean sameServer,
                                      boolean removed, boolean fake, boolean spectator) {
        return alive && connected && sameDimension && sameServer && !removed && !fake && !spectator;
    }

    /**
     * 事件取消、权限消失、状态被别人换掉，都不能继续改。
     * 状态还是自己刚改的那一格时，调用方可以还原；被别人换过的格子不能再覆盖。
     */
    public static boolean mutationKept(boolean cancelled, boolean permitted, boolean stateUntouched) {
        return !cancelled && permitted && stateUntouched;
    }

    public static boolean rollbackOwnChange(boolean cancelled, boolean permitted, boolean stillOurChange) {
        return stillOurChange && !mutationKept(cancelled, permitted, stillOurChange);
    }

    /**
     * 放置事件之后才决定留不留水源。被其他处理器换成别的方块时，既不登记也不还原。
     * 仍是自己放的水，但取消、没权限、关闭造水、不是真实水源或承托消失，就还原。
     */
    public static Placement placedSource(boolean cancelled, boolean permitted, boolean createWater,
                                         boolean realSource, boolean replaced, boolean supportRemains) {
        return placedSource(cancelled, permitted, createWater, realSource, replaced, supportRemains, true);
    }

    /**
     * 事件后再看四壁。墙被拆、取消或失权时，只回滚仍是我方的水源。
     * 第三者已经换成别的方块时，不覆盖。
     */
    public static Placement placedSource(boolean cancelled, boolean permitted, boolean createWater,
                                         boolean realSource, boolean replaced, boolean supportRemains,
                                         boolean enclosed) {
        if (replaced) {
            return new Placement(false, false);
        }
        boolean keep = !cancelled && permitted && createWater && realSource && supportRemains && enclosed;
        return new Placement(keep, !keep);
    }

    /** 热地抵消成功后，这一份水不再灭原版火、润田或另冒白汽。 */
    public static boolean vanillaFollowThrough(boolean quenched) {
        return !quenched;
    }

    /**
     * 脚下不是承托时，只有这一格本身是单格空坑，并且坑底仍是承托，才下降一格。
     * 宽帘边沿抬高后的悬空格不能把更下面的耕地当成接触点。
     */
    public static boolean useLowerSupport(boolean supportHere, boolean singlePit, boolean supportBelow) {
        return !supportHere && singlePit && supportBelow;
    }

    public static boolean needsShallowRetirement(boolean temporaryTerrain, Memory memory, long now) {
        return !temporaryTerrain
                && memory != null
                && memory.shallowLive()
                && !memory.consumed()
                && now < memory.shallowUntil();
    }

    /** 关掉临时地形时撤掉浅洼，但保留已有人数，不连造水进度一起抹掉。 */
    public static Memory retireShallow(Memory memory) {
        Memory current = memory == null ? Memory.empty() : memory;
        long progressUntil = Math.max(current.wetUntil(), current.shallowUntil());
        return new Memory(current.members(), current.settled(), progressUntil, current.shallowUntil(),
                false, true, current.recent(), current.recentUntil());
    }

    public static Memory retainShallow(Memory memory, long now, int wetTicks, int shallowTicks) {
        return retainShallow(memory, now, wetTicks, shallowTicks, true);
    }

    public static Memory retainShallow(Memory memory, long now, int wetTicks, int shallowTicks, boolean temporary) {
        Memory current = memory == null ? Memory.empty() : memory;
        if (!temporary) {
            return new Memory(current.members(), current.settled(), current.wetUntil(), current.shallowUntil(),
                    false, true, current.recent(), current.recentUntil());
        }
        int wetSpan = wetTicks > 0 ? wetTicks : 120;
        int shallowSpan = shallowTicks > 0 ? shallowTicks : 200;
        return new Memory(current.members(), current.settled(), now + (long) wetSpan,
                now + (long) shallowSpan, true, false, current.recent(), current.recentUntil());
    }

    /** 成源后进度归零，但同一成员在短时内不能重新起步。 */
    public static Memory resetAfterSource(Memory memory, long now, int holdTicks) {
        Memory current = memory == null ? Memory.empty() : memory;
        int hold = holdTicks > 0 ? holdTicks : 120;
        return new Memory(List.of(), 0, now, now, false, true, current.recent(), now + (long) hold);
    }

    public static boolean expired(Memory memory, long now) {
        if (memory == null) {
            return true;
        }
        boolean shallow = memory.shallowLive() && !memory.consumed() && now < memory.shallowUntil();
        boolean wet = now < memory.wetUntil();
        boolean held = memory.recent() != null && now < memory.recentUntil();
        return !shallow && !wet && !held;
    }

    public static boolean shallowVisible(UUID asked, UUID owner, boolean sameDimension, boolean loaded,
                                         boolean support, boolean shallowLive, boolean consumed,
                                         long now, long until) {
        return asked != null
                && asked.equals(owner)
                && sameDimension
                && loaded
                && support
                && shallowLive
                && !consumed
                && now < until;
    }

    /** 四向顺序为北、东、南、西。只接受 1 到 {@link #GUIDE_DROP_LIMIT} 的落差，同高取较早方向。 */
    public static int chooseLower(int north, int east, int south, int west) {
        int[] drops = {north, east, south, west};
        int best = -1;
        int drop = 0;
        for (int index = 0; index < drops.length; index++) {
            int candidate = drops[index];
            if (candidate > drop && candidate <= GUIDE_DROP_LIMIT) {
                drop = candidate;
                best = index;
            }
        }
        return best;
    }

    /** 引流路径上的一格。只有空气能过，承托只能当落点。 */
    public enum Passage {
        AIR,
        SUPPORT,
        BLOCKED,
        UNLOADED,
        DENIED
    }

    /**
     * 未加载和没权限的格子不读成空气。容器、液体、含水和有碰撞的格子都不能穿过。
     * 承托可以有碰撞，但它是落点，不是通道。
     */
    public static Passage classifyPassage(boolean loaded, boolean permitted, boolean support,
                                          boolean container, boolean fluid, boolean collision, boolean air) {
        if (!loaded) {
            return Passage.UNLOADED;
        }
        if (!permitted) {
            return Passage.DENIED;
        }
        if (container || fluid) {
            return Passage.BLOCKED;
        }
        if (support) {
            return Passage.SUPPORT;
        }
        if (collision || !air) {
            return Passage.BLOCKED;
        }
        return Passage.AIR;
    }

    /** 落水层比承托高一格。只有已加载、有权限、可通行的纯空气才能往下看。 */
    public static boolean waterLayerOpen(Passage overhead) {
        return overhead == Passage.AIR;
    }

    /**
     * 四段依次是落水层、同高入口、下一格和再下一格。
     * 落水层有挡板、未加载或没权限就停在原地，不再把下面的空气当成通路。
     */
    public static int guideDrop(Passage overhead, Passage entrance, Passage lower, Passage deeper) {
        if (!waterLayerOpen(overhead) || entrance != Passage.AIR) {
            return 0;
        }
        if (lower == Passage.SUPPORT) {
            return 1;
        }
        if (lower != Passage.AIR) {
            return 0;
        }
        if (deeper == Passage.SUPPORT) {
            return 2;
        }
        return 0;
    }

    /** 垂丝放下的永久水源占名额；静水领域只认专属方块，不进这本永久账。 */
    public enum SourceKind {
        PERMANENT,
        STILL_DOMAIN
    }

    public static boolean reservesPermanentQuota(SourceKind kind) {
        return kind == SourceKind.PERMANENT;
    }

    /** 静水领域不看永久名额。永久水源满额就拒绝，避免先放下没有标记的源。 */
    public static boolean admitSource(SourceKind kind, int occupied) {
        if (kind == SourceKind.STILL_DOMAIN) {
            return true;
        }
        return admitProduced(occupied);
    }

    /** 静水领域到期直接收回，不撤销永久水源标记，也不看名额是否已满。 */
    public static boolean releaseStillDomain(SourceKind kind) {
        return kind == SourceKind.STILL_DOMAIN;
    }

    /** 已加载的静水领域块本身就是自产水，不必写进永久账。 */
    public static boolean domainCountsAsProduced(boolean loadedStillDomain) {
        return loadedStillDomain;
    }

    /** 真实水源只有既不是静水领域、也不在永久账上时才算天然。 */
    public static boolean naturalSourceCell(boolean realSource, boolean stillDomain, boolean ledgerMarked) {
        return realSource && !domainCountsAsProduced(stillDomain) && !ledgerMarked;
    }

    public static boolean admitProduced(int size) {
        return size >= 0 && size < PRODUCED_CAP;
    }

    /** 接近满额或已经满额时，写入前才轮转复核。空表不扫。 */
    public static boolean producedNeedsReclaim(int size) {
        return size >= PRODUCED_CAP - PRODUCED_RECLAIM_SLACK;
    }

    /** 只释放已加载且确认不再是真实水源的登记。未加载和仍是水源的都留下。 */
    public static boolean retainProduced(boolean chunkLoaded, boolean realSource) {
        return !chunkLoaded || realSource;
    }

    /** 访问和删除都还没到上限才继续。上限用非正数时回到每刻 64。 */
    public static boolean reapOpen(int visited, int removed, int visitLimit, int deleteLimit) {
        int visits = visitLimit > 0 ? visitLimit : REAP_LIMIT;
        int deletes = deleteLimit > 0 ? deleteLimit : REAP_LIMIT;
        return visited < visits && removed < deletes;
    }

    public static boolean membersSaturated(Memory memory) {
        return memory != null && memory.members().size() >= MEMBER_LIMIT;
    }

    /** 区块没准备好就停止读地形。这不算空气。 */
    public static boolean abortTerrain(boolean chunkReady) {
        return !chunkReady;
    }

    /** 只有区块确实可读且格子是空的，才能当空气跳过。 */
    public static boolean countsAsAir(boolean chunkReady, boolean empty) {
        return chunkReady && empty;
    }

    public record Placement(boolean keep, boolean rollback) {
    }

    public record Sweep(int visited, int removed, int remaining) {
    }

    /**
     * 轮转队列。加入、按键删除和从游标取下一条都不搬移整表。
     * 一次只访问和删除有限条数，游标留到下一次，不把已经看过的有效记录再看一遍。
     */
    public static final class FairDrain<T> {
        private final class Node {
            private final T value;
            private Node previous;
            private Node next;

            private Node(T value) {
                this.value = value;
            }
        }

        private final HashMap<T, Node> index = new HashMap<>();
        private Node head;
        private Node tail;
        private Node cursor;
        private int size;

        public boolean add(T value) {
            if (value == null || index.containsKey(value)) {
                return false;
            }
            Node node = new Node(value);
            index.put(value, node);
            if (tail == null) {
                head = node;
                tail = node;
            } else {
                tail.next = node;
                node.previous = tail;
                tail = node;
            }
            size++;
            if (cursor == null) {
                cursor = node;
            }
            return true;
        }

        public boolean remove(T value) {
            Node node = index.remove(value);
            if (node == null) {
                return false;
            }
            unlink(node);
            return true;
        }

        public boolean contains(T value) {
            return value != null && index.containsKey(value);
        }

        public int size() {
            return size;
        }

        public void clear() {
            index.clear();
            head = null;
            tail = null;
            cursor = null;
            size = 0;
        }

        /** 过期谓词返回真才删除。删除上限和访问上限各算各的。 */
        public Sweep pump(int visitLimit, int deleteLimit, Predicate<T> drop) {
            int visited = 0;
            int removed = 0;
            while (reapOpen(visited, removed, visitLimit, deleteLimit) && cursor != null) {
                Node node = cursor;
                cursor = node.next;
                visited++;
                if (drop != null && drop.test(node.value)) {
                    index.remove(node.value);
                    unlink(node);
                    removed++;
                }
            }
            if (cursor == null) {
                cursor = head;
            }
            return new Sweep(visited, removed, size);
        }

        private void unlink(Node node) {
            if (cursor == node) {
                cursor = node.next;
            }
            if (node.previous != null) {
                node.previous.next = node.next;
            } else {
                head = node.next;
            }
            if (node.next != null) {
                node.next.previous = node.previous;
            } else {
                tail = node.previous;
            }
            node.previous = null;
            node.next = null;
            size--;
        }
    }

    /** 按区块分桶。卸载时只取走这一桶，不扫其他区块。 */
    public static final class ChunkIndex<T> {
        private final HashMap<Long, LinkedHashSet<T>> groups = new HashMap<>();

        public void add(long chunk, T value) {
            if (value == null) {
                return;
            }
            groups.computeIfAbsent(chunk, key -> new LinkedHashSet<>()).add(value);
        }

        public void remove(long chunk, T value) {
            LinkedHashSet<T> group = groups.get(chunk);
            if (group == null) {
                return;
            }
            group.remove(value);
            if (group.isEmpty()) {
                groups.remove(chunk);
            }
        }

        public LinkedHashSet<T> take(long chunk) {
            return groups.remove(chunk);
        }

        public int size(long chunk) {
            LinkedHashSet<T> group = groups.get(chunk);
            return group == null ? 0 : group.size();
        }

        public boolean isEmpty() {
            return groups.isEmpty();
        }

        public Collection<LinkedHashSet<T>> values() {
            return groups.values();
        }

        public void clear() {
            groups.clear();
        }
    }

    /** 从列表头开始至多删掉 limit 条过期或未加载记录，返回实际删除数。 */
    public static int reap(List<Timed> rows, long now, int limit) {
        if (rows == null || rows.isEmpty()) {
            return 0;
        }
        int cap = limit > 0 ? limit : REAP_LIMIT;
        int removed = 0;
        Iterator<Timed> iterator = rows.iterator();
        while (iterator.hasNext() && removed < cap) {
            Timed row = iterator.next();
            if (row == null || !row.loaded() || row.expiry() <= now) {
                iterator.remove();
                removed++;
            }
        }
        return removed;
    }

    private static Result stay(Memory memory, Refusal refusal) {
        return new Result(memory, false, false, false, false, false, refusal);
    }

    private static List<UUID> appendMember(List<UUID> existing, UUID member) {
        int count = existing == null ? 0 : existing.size();
        if (count >= MEMBER_LIMIT) {
            return existing == null ? List.of() : existing;
        }
        UUID[] values = new UUID[count + 1];
        for (int index = 0; index < count; index++) {
            values[index] = existing.get(index);
        }
        values[count] = member;
        return List.of(values);
    }
}
