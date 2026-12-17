package com.bslx.XueXiMod.worldinteraction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/**
 * 自然借势的纯判定。临水托底不要求领悟；河流与瀑布要求借势，且不接受自产水和浅洼。
 * 免费托底要一片相互连通的真实静水源，不把隔开的小水洼或静止无源流动格加在一起。
 * 主动溯源只认真实静水源，不用流速为零或旁边无关的静水代替。
 */
public final class WaterBorrowRules {
    public static final float RAIN_FLOOR = 20f;
    public static final float STILL_FLOOR = 30f;
    public static final float FLOW_GAIN = 8f;
    public static final float FALL_MID_GAIN = 15f;
    public static final float FALL_HIGH_GAIN = 22f;
    public static final int FLOOR_INTERVAL = 20;
    public static final int REST_AFTER_SPEND = 60;
    public static final int CAST_COOLDOWN = 200;
    public static final int ANCHOR_COOLDOWN = 400;
    public static final int STILL_SAMPLE_CAP = 12;
    public static final int SAMPLE_VISIT_CAP = 16;
    public static final int SOURCE_RADIUS = 6;
    public static final int SOURCE_VISITS = 64;
    public static final int NEAR_XZ = 2;
    public static final int NEAR_Y = 3;
    public static final int CONTACT_XZ = 1;
    public static final int CONTACT_Y = 1;
    public static final int FLOW_CELL_MIN = 4;
    public static final int FALL_SAMPLE_CAP = 8;

    private WaterBorrowRules() {
    }

    public static boolean stillQualifies(int naturalSamples) {
        return naturalSamples >= STILL_SAMPLE_CAP;
    }

    public static boolean downstream(double lookX, double lookZ, double flowX, double flowZ) {
        if (Math.hypot(lookX, lookZ) < 1.0E-6 || Math.hypot(flowX, flowZ) < 1.0E-6) {
            return false;
        }
        return lookX * flowX + lookZ * flowZ >= 0.0D;
    }

    public static float floorStep(float current, boolean rain, boolean wading, boolean shore, boolean resting) {
        if (resting || !Float.isFinite(current)) {
            return 0f;
        }
        float target = 0f;
        if (rain) {
            target = RAIN_FLOOR;
        }
        if (shore || wading) {
            target = Math.max(target, STILL_FLOOR);
        }
        if (current >= target) {
            return 0f;
        }
        float step = wading ? 3f : 2f;
        return Math.min(step, target - current);
    }

    public static boolean floorResting(long now, long lastSpend) {
        return lastSpend >= 0L && now - lastSpend < REST_AFTER_SPEND;
    }

    /** 到了静水托底上限，或还在消费后的蓄息里，就不必再采样周围的水。 */
    public static boolean skipFloorSurvey(float current, boolean resting) {
        return resting || !Float.isFinite(current) || current >= STILL_FLOOR;
    }

    /** 只有成功提交的正费用才蓄息。同一次返还多少都不抵消这笔消费。 */
    public static boolean restFromSettlement(float charge, float refund, boolean paid) {
        return paid && Float.isFinite(charge) && charge > 0f;
    }

    /** 预留、取消和零额提交都不蓄息。 */
    public static boolean restFromHold(boolean wasReserved, boolean committed, float amount) {
        return wasReserved && committed && Float.isFinite(amount) && amount > 0f;
    }

    public static boolean castReady(long now, long lastCast) {
        return lastCast < 0L || now - lastCast >= CAST_COOLDOWN;
    }

    public static boolean anchorReady(long now, long lastAnchor) {
        return lastAnchor < 0L || now - lastAnchor >= ANCHOR_COOLDOWN;
    }

    public static boolean sameCast(long now, long lastAttempt) {
        return lastAttempt == now;
    }

    public static long anchor(int x, int y, int z) {
        long gridX = x >> 3;
        long gridY = y >> 3;
        long gridZ = z >> 3;
        return (gridX & 0x1FFFFFL) << 42 | (gridY & 0x1FFFFFL) << 21 | (gridZ & 0x1FFFFFL);
    }

    /**
     * 同一次出手只取最高一档。自产水、浅洼、自动轮、未领悟和冷却都不给主动回势。
     */
    public static float activeGain(boolean learned, boolean manual, boolean automatic, boolean producedAnchor,
                                   boolean shallowOnly, boolean aligned, int flowingCells, int fallHeight,
                                   boolean cooledDown, boolean anchorOpen) {
        if (!learned || !manual || automatic || producedAnchor || shallowOnly || !cooledDown || !anchorOpen) {
            return 0f;
        }
        float best = 0f;
        if (aligned && flowingCells >= FLOW_CELL_MIN) {
            best = FLOW_GAIN;
        }
        if (fallHeight >= 6) {
            best = Math.max(best, FALL_HIGH_GAIN);
        } else if (fallHeight >= 3) {
            best = Math.max(best, FALL_MID_GAIN);
        }
        return best;
    }

    /** 自产水、未加载边界或有界回溯没走完，都不能确认成天然源。 */
    public static boolean activeSourceRejected(boolean produced, boolean unresolved) {
        return produced || unresolved;
    }

    /** 主动借势还要看到天然来源。光是没碰到自产水不够。 */
    public static boolean activeAccepted(boolean produced, boolean unresolved, boolean naturalSource) {
        return !activeSourceRejected(produced, unresolved) && naturalSource;
    }

    /**
     * 主动借势要同时是水术、手动发布、非自动、非分身响应、发布被接受，并且施术者仍有效。
     * 免费的雨水托底和临水静水不走这里。
     */
    public static boolean manualBorrow(boolean waterCast, boolean automatic, boolean cloneResponse,
                                       boolean publicationAccepted, boolean actorReady) {
        return waterCast && !automatic && !cloneResponse && publicationAccepted && actorReady;
    }

    /**
     * 流速会读本格、四邻和上下。这七格都已加载才能探流向，缺一格就不能当空气或天然源。
     */
    public static boolean flowReady(boolean self, boolean north, boolean east, boolean south, boolean west,
                                    boolean above, boolean below) {
        return self && north && east && south && west && above && below;
    }

    public record Probe(boolean loaded, boolean water, boolean produced, boolean source, double flowX, double flowY,
                        double flowZ) {
        public static Probe unloaded() {
            return new Probe(false, false, false, false, 0.0D, 0.0D, 0.0D);
        }

        public static Probe air() {
            return new Probe(true, false, false, false, 0.0D, 0.0D, 0.0D);
        }

        /** 真实静水源，对应流体的 isSource，不是流速为零。 */
        public static Probe still() {
            return source(0.0D, 0.0D, 0.0D);
        }

        /** 真实静水源。周围有落差时它仍可以带流速。 */
        public static Probe source(double flowX, double flowY, double flowZ) {
            return new Probe(true, true, false, true, flowX, flowY, flowZ);
        }

        /** 有水、流速为零，但不是水源。 */
        public static Probe flat() {
            return new Probe(true, true, false, false, 0.0D, 0.0D, 0.0D);
        }

        public static Probe flow(double flowX, double flowY, double flowZ) {
            return new Probe(true, true, false, false, flowX, flowY, flowZ);
        }

        /** 自产水源或临时静水。溯源遇到就拒绝。 */
        public static Probe produced(double flowX, double flowY, double flowZ) {
            return new Probe(true, true, true, false, flowX, flowY, flowZ);
        }

        public static Probe sampled(boolean produced, boolean source, double flowX, double flowY, double flowZ) {
            return new Probe(true, true, produced, source, flowX, flowY, flowZ);
        }
    }

    @FunctionalInterface
    public interface ProbeFn {
        Probe at(int x, int y, int z);
    }

    public record Trace(int naturalStill, boolean stillFloor, boolean producedContact, boolean unresolved,
                        boolean naturalSource, int flowingCells, boolean aligned, int fallHeight, int visits) {
    }

    public static boolean contact(int dx, int dy, int dz) {
        return Math.max(Math.abs(dx), Math.abs(dz)) <= CONTACT_XZ && Math.abs(dy) <= CONTACT_Y;
    }

    public static int surveyCount() {
        return SLOTS.length;
    }

    public static int surveyDx(int index) {
        return SLOTS[index][0];
    }

    public static int surveyDy(int index) {
        return SLOTS[index][1];
    }

    public static int surveyDz(int index) {
        return SLOTS[index][2];
    }

    /**
     * 雨水不在这里判断。静水只数近身天然静水，满额就停。
     * 满额指同一片面相邻连通的真实静水源，不是附近水格的总数。
     * 主动借势只从最近的动水出发，沿上游或正上方一路追溯，直到真实静水源。
     * 仍在流动的上游、流速为零的非水源、空气和旁侧静水都不算源头。
     * 同一次查询最多 {@link #SOURCE_VISITS} 格，同一格不重复读取，也不探半径外。
     */
    public static Trace trace(int originX, int originY, int originZ, double lookX, double lookZ, ProbeFn world) {
        return new Tracer(originX, originY, originZ, lookX, lookZ, world).run();
    }

    private static final int[][] SLOTS = buildSlots();

    private static int[][] buildSlots() {
        ArrayList<int[]> slots = new ArrayList<>();
        for (int dy = -NEAR_Y; dy <= NEAR_Y; dy++) {
            for (int dx = -NEAR_XZ; dx <= NEAR_XZ; dx++) {
                for (int dz = -NEAR_XZ; dz <= NEAR_XZ; dz++) {
                    slots.add(new int[] {dx, dy, dz});
                }
            }
        }
        slots.sort((left, right) -> {
            int contactOrder = Boolean.compare(contact(right[0], right[1], right[2]),
                    contact(left[0], left[1], left[2]));
            if (contactOrder != 0) {
                return contactOrder;
            }
            int horizontal = Integer.compare(Math.max(Math.abs(left[0]), Math.abs(left[2])),
                    Math.max(Math.abs(right[0]), Math.abs(right[2])));
            if (horizontal != 0) {
                return horizontal;
            }
            int absY = Integer.compare(Math.abs(left[1]), Math.abs(right[1]));
            if (absY != 0) {
                return absY;
            }
            int y = Integer.compare(left[1], right[1]);
            if (y != 0) {
                return y;
            }
            int x = Integer.compare(left[0], right[0]);
            if (x != 0) {
                return x;
            }
            return Integer.compare(left[2], right[2]);
        });
        return slots.toArray(int[][]::new);
    }

    private static final class Tracer {
        private final int originX;
        private final int originY;
        private final int originZ;
        private final double lookX;
        private final double lookZ;
        private final ProbeFn world;
        private final HashMap<Long, Probe> cache = new HashMap<>();
        private int visits;
        private int naturalStill;
        private boolean produced;
        private boolean budgetHit;
        private boolean hitUnloaded;
        private boolean leftRadius;
        private boolean incomplete;
        private boolean naturalSource;
        private int flowingCells;
        private boolean aligned;
        private int fallHeight;
        private boolean haveSeed;
        private int seedX;
        private int seedY;
        private int seedZ;
        private Probe seed = Probe.air();
        private final int[] stillX = new int[SOURCE_VISITS];
        private final int[] stillY = new int[SOURCE_VISITS];
        private final int[] stillZ = new int[SOURCE_VISITS];
        private final HashSet<Long> stillKeys = new HashSet<>();
        private final HashSet<Long> component = new HashSet<>();
        private int stillCount;
        private static final int[][] FACES = {
                {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}
        };

        private Tracer(int originX, int originY, int originZ, double lookX, double lookZ, ProbeFn world) {
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
            this.lookX = lookX;
            this.lookZ = lookZ;
            this.world = world;
        }

        private Trace run() {
            int cursor = 0;
            boolean open = true;
            while (open && cursor < SLOTS.length && contact(SLOTS[cursor][0], SLOTS[cursor][1], SLOTS[cursor][2])) {
                open = absorb(SLOTS[cursor]);
                if (open) {
                    cursor++;
                }
            }
            if (open && haveSeed && !produced) {
                traceSource();
            }
            finishStill();
            if (open && naturalStill < STILL_SAMPLE_CAP && !produced) {
                while (cursor < SLOTS.length) {
                    if (!absorb(SLOTS[cursor])) {
                        break;
                    }
                    cursor++;
                    if (naturalStill >= STILL_SAMPLE_CAP) {
                        break;
                    }
                }
                finishStill();
            }
            if (produced) {
                naturalSource = false;
            }
            boolean unknown = !produced && !naturalSource && (hitUnloaded || leftRadius || incomplete || budgetHit);
            boolean confirmed = naturalSource && !produced;
            boolean stillFloor = naturalStill >= STILL_SAMPLE_CAP && !produced;
            return new Trace(naturalStill, stillFloor, produced, unknown, confirmed, flowingCells, aligned,
                    fallHeight, visits);
        }

        private boolean absorb(int[] slot) {
            Probe probe = read(originX + slot[0], originY + slot[1], originZ + slot[2]);
            if (probe == null) {
                return false;
            }
            if (!probe.loaded() || !probe.water()) {
                return true;
            }
            if (probe.produced()) {
                produced = true;
                return true;
            }
            if (probe.source()) {
                noteStill(originX + slot[0], originY + slot[1], originZ + slot[2]);
            }
            if (flowing(probe)) {
                flowingCells++;
                if (!haveSeed) {
                    haveSeed = true;
                    seedX = originX + slot[0];
                    seedY = originY + slot[1];
                    seedZ = originZ + slot[2];
                    seed = probe;
                }
                if (downstream(lookX, lookZ, probe.flowX(), probe.flowZ())) {
                    aligned = true;
                }
                return true;
            }
            return true;
        }

        /** 先记下近处真实水源，等主动溯源之后再按面相邻连通。 */
        private void noteStill(int x, int y, int z) {
            if (stillCount >= stillX.length || naturalStill >= STILL_SAMPLE_CAP) {
                return;
            }
            if (!stillKeys.add(pack(x, y, z))) {
                return;
            }
            stillX[stillCount] = x;
            stillY[stillCount] = y;
            stillZ[stillCount] = z;
            stillCount++;
        }

        private void finishStill() {
            if (produced || naturalStill >= STILL_SAMPLE_CAP) {
                return;
            }
            for (int index = 0; index < stillCount; index++) {
                rememberStill(stillX[index], stillY[index], stillZ[index]);
                if (produced || naturalStill >= STILL_SAMPLE_CAP) {
                    return;
                }
            }
        }

        /** 只保留最大的一片连通水源，隔开的小水洼不相加。 */
        private void rememberStill(int x, int y, int z) {
            if (naturalStill >= STILL_SAMPLE_CAP || !component.add(pack(x, y, z))) {
                return;
            }
            int size = expandStill(x, y, z);
            if (size > naturalStill) {
                naturalStill = Math.min(STILL_SAMPLE_CAP, size);
            }
        }

        private int expandStill(int x, int y, int z) {
            int[] queueX = new int[STILL_SAMPLE_CAP];
            int[] queueY = new int[STILL_SAMPLE_CAP];
            int[] queueZ = new int[STILL_SAMPLE_CAP];
            queueX[0] = x;
            queueY[0] = y;
            queueZ[0] = z;
            int head = 0;
            int tail = 1;
            int size = 1;
            while (head < tail && size < STILL_SAMPLE_CAP) {
                int currentX = queueX[head];
                int currentY = queueY[head];
                int currentZ = queueZ[head];
                head++;
                for (int[] face : FACES) {
                    int nextX = currentX + face[0];
                    int nextY = currentY + face[1];
                    int nextZ = currentZ + face[2];
                    if (!inside(nextX, nextY, nextZ) || !component.add(pack(nextX, nextY, nextZ))) {
                        continue;
                    }
                    Probe next = read(nextX, nextY, nextZ);
                    if (next != null && next.produced()) {
                        produced = true;
                        return size;
                    }
                    if (next == null || !next.loaded() || !next.water() || !next.source()) {
                        continue;
                    }
                    size++;
                    if (size >= STILL_SAMPLE_CAP) {
                        return size;
                    }
                    queueX[tail] = nextX;
                    queueY[tail] = nextY;
                    queueZ[tail] = nextZ;
                    tail++;
                }
            }
            return size;
        }

        private void traceSource() {
            int x = seedX;
            int y = seedY;
            int z = seedZ;
            Probe here = seed;
            HashSet<Long> walked = new HashSet<>();
            for (int guard = 0; guard < SOURCE_VISITS; guard++) {
                if (!begin(here)) {
                    return;
                }
                if (!walked.add(pack(x, y, z))) {
                    incomplete = true;
                    return;
                }
                boolean rising = here.flowY() < -1.0E-4D;
                int nextX = x;
                int nextY = y;
                int nextZ = z;
                if (rising) {
                    if (fallHeight >= FALL_SAMPLE_CAP) {
                        incomplete = true;
                        return;
                    }
                    nextY = y + 1;
                } else {
                    int stepX = -sign(here.flowX());
                    int stepZ = -sign(here.flowZ());
                    if (stepX == 0 && stepZ == 0) {
                        incomplete = true;
                        return;
                    }
                    nextX = x + stepX;
                    nextZ = z + stepZ;
                }
                Probe next = bounded(nextX, nextY, nextZ);
                if (next == null) {
                    return;
                }
                if (rising && !next.water()) {
                    int stepX = -sign(here.flowX());
                    int stepZ = -sign(here.flowZ());
                    if (stepX == 0 && stepZ == 0) {
                        incomplete = true;
                        return;
                    }
                    nextX = x + stepX;
                    nextY = y;
                    nextZ = z + stepZ;
                    next = bounded(nextX, nextY, nextZ);
                    if (next == null) {
                        return;
                    }
                    rising = false;
                }
                if (!next.water()) {
                    Probe above = bounded(nextX, nextY + 1, nextZ);
                    if (above == null) {
                        return;
                    }
                    if (!above.water()) {
                        incomplete = true;
                        return;
                    }
                    nextY = nextY + 1;
                    next = above;
                    rising = false;
                }
                if (next.source()) {
                    if (rising) {
                        fallHeight++;
                    }
                    naturalSource = true;
                    return;
                }
                if (!flowing(next)) {
                    incomplete = true;
                    return;
                }
                if (rising) {
                    fallHeight++;
                }
                x = nextX;
                y = nextY;
                z = nextZ;
                here = next;
            }
            incomplete = true;
        }

        /** 起点本身已是水源、自产、未加载或没有水时，不再往前走。 */
        private boolean begin(Probe here) {
            if (here == null) {
                return false;
            }
            if (!here.loaded()) {
                hitUnloaded = true;
                return false;
            }
            if (here.produced()) {
                produced = true;
                return false;
            }
            if (here.water() && here.source()) {
                naturalSource = true;
                return false;
            }
            if (!here.water()) {
                incomplete = true;
                return false;
            }
            return true;
        }

        /** 超出半径、预算、未加载或自产都停止。空气保留给正上方的那一次改道。 */
        private Probe bounded(int x, int y, int z) {
            if (!inside(x, y, z)) {
                leftRadius = true;
                return null;
            }
            Probe probe = read(x, y, z);
            if (probe == null) {
                return null;
            }
            if (!probe.loaded()) {
                hitUnloaded = true;
                return null;
            }
            if (probe.produced()) {
                produced = true;
                return null;
            }
            return probe;
        }

        private Probe read(int x, int y, int z) {
            if (!inside(x, y, z)) {
                leftRadius = true;
                return null;
            }
            long key = pack(x, y, z);
            Probe cached = cache.get(key);
            if (cached != null) {
                return cached;
            }
            if (visits >= SOURCE_VISITS) {
                budgetHit = true;
                return null;
            }
            visits++;
            Probe probe = world == null ? Probe.unloaded() : world.at(x, y, z);
            if (probe == null) {
                probe = Probe.unloaded();
            }
            cache.put(key, probe);
            return probe;
        }

        private static long pack(int x, int y, int z) {
            return ((long) x & 0xfffffL) << 40 | ((long) y & 0xfffffL) << 20 | ((long) z & 0xfffffL);
        }

        private boolean inside(int x, int y, int z) {
            return Math.abs(x - originX) <= SOURCE_RADIUS
                    && Math.abs(y - originY) <= SOURCE_RADIUS
                    && Math.abs(z - originZ) <= SOURCE_RADIUS;
        }

        private static boolean flowing(Probe probe) {
            double horizontal = probe.flowX() * probe.flowX() + probe.flowZ() * probe.flowZ();
            return horizontal > 1.0E-4D || probe.flowY() < -1.0E-4D;
        }

        private static int sign(double value) {
            if (value > 1.0E-4D) {
                return 1;
            }
            if (value < -1.0E-4D) {
                return -1;
            }
            return 0;
        }
    }
}
