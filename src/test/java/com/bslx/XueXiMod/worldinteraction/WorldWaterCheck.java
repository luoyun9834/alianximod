package com.bslx.XueXiMod.worldinteraction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.LinkedHashSet;

/**
 * 直接调用积水和借势纯函数。不启动游戏，也不改总测试入口。
 */
public final class WorldWaterCheck {
    private static int assertions;
    private static int failures;

    private WorldWaterCheck() {
    }

    public static void main(String[] arguments) {
        section("三阶段", WorldWaterCheck::stages);
        section("去重与热地", WorldWaterCheck::dedupAndQuench);
        section("造水门禁", WorldWaterCheck::gates);
        section("引流", WorldWaterCheck::guide);
        section("浅洼与回收", WorldWaterCheck::shallowAndReap);
        section("借势", WorldWaterCheck::borrow);
        section("返修门禁", WorldWaterCheck::repair);
        section("过期积水", WorldWaterCheck::expiredProgressRestarts);
        section("借势溯源", WorldWaterCheck::borrowSources);
        section("上游追溯", WorldWaterCheck::sourceTrace);
        section("第四轮门禁", WorldWaterCheck::roundFour);
        section("第五轮边界", WorldWaterCheck::roundFive);
        section("第六轮边界", WorldWaterCheck::roundSix);
        section("第七轮边界", WorldWaterCheck::roundSeven);
        System.out.println("断言 " + assertions + " 失败 " + failures);
        System.out.println("未运行：方块放置、粒子、权限事件、存档读写、游戏内水帘触地和旋流成卷。没有游戏世界。");
        if (failures != 0) {
            System.exit(1);
        }
    }

    private static void stages() {
        UUID one = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID two = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID three = UUID.fromString("00000000-0000-0000-0000-000000000003");
        WaterAccumulation.Gates open = gates(true, true, false, false, false, true, false, true, false);
        WaterAccumulation.Result first = WaterAccumulation.arrive(null, one, false, open, 1_000L, 120, 200);
        check(first.wantWet() && !first.wantShallow() && !first.wantSource()
                        && first.memory().settled() == 1 && first.memory().wetUntil() == 1_120L,
                "第一次只留湿痕");
        WaterAccumulation.Gates pit = gates(true, true, false, true, true, true, false, true, true);
        WaterAccumulation.Result second = WaterAccumulation.arrive(first.memory(), two, false, pit, 1_100L, 120, 200);
        check(second.wantShallow() && second.memory().shallowLive() && second.memory().shallowUntil() == 1_300L
                        && second.memory().settled() == 2,
                "第二次形成浅洼");
        WaterAccumulation.Gates full = gates(true, true, true, true, true, true, false, true, true);
        WaterAccumulation.Result third = WorldAccumulation(second.memory(), three, full, 1_200L);
        check(third.wantSource() && !third.memory().shallowLive() && third.memory().settled() == 3,
                "第三次门禁全过才要求水源，并不再把浅洼留给余泽");
        WaterAccumulation.Gates noTemp = gates(true, true, false, true, true, false, false, true, true);
        WaterAccumulation.Result blockedShallow = WaterAccumulation.arrive(first.memory(), two, false, noTemp, 1_100L, 120, 200);
        check(blockedShallow.refusal() == WaterAccumulation.Refusal.TEMP_DISABLED && blockedShallow.wantWet()
                        && !blockedShallow.wantShallow(),
                "关掉临时地形时第二次仍是湿痕");
        WaterAccumulation.Gates sourceDespiteTemp = gates(true, true, true, true, true, false, false, true, true);
        WaterAccumulation.Result directSource = WorldAccumulation(blockedShallow.memory(), three, sourceDespiteTemp, 1_200L);
        check(directSource.wantSource(), "临时地形关着也不阻止单独的造水开关");
    }

    private static void dedupAndQuench() {
        UUID one = UUID.fromString("00000000-0000-0000-0000-000000000011");
        UUID two = UUID.fromString("00000000-0000-0000-0000-000000000012");
        UUID three = UUID.fromString("00000000-0000-0000-0000-000000000013");
        UUID four = UUID.fromString("00000000-0000-0000-0000-000000000014");
        WaterAccumulation.Gates ready = gates(true, true, true, true, true, true, false, true, true);
        WaterAccumulation.Result quenched = WaterAccumulation.arrive(null, one, true, ready, 50L, 120, 200);
        check(quenched.quenched() && quenched.memory().settled() == 0 && !quenched.wantWet() && quenched.memory().members().size() == 1,
                "第一份水抵掉热地，不计入湿痕");
        WaterAccumulation.Result repeat = WaterAccumulation.arrive(quenched.memory(), one, true, ready, 51L, 120, 200);
        check(repeat.refusal() == WaterAccumulation.Refusal.DUPLICATE && !repeat.quenched()
                        && repeat.memory().settled() == 0
                        && WaterAccumulation.recent(repeat.memory(), one, 51L),
                "同一成员同格不再次抵消，也不推进阶段");
        check(WaterAccumulation.alreadyCounted(quenched.memory(), one) && !WaterAccumulation.alreadyCounted(quenched.memory(), two),
                "只拦住已经计过的成员");
        WaterAccumulation.Result wet = WaterAccumulation.arrive(quenched.memory(), two, false, ready, 60L, 120, 200);
        WaterAccumulation.Result shallow = WaterAccumulation.arrive(wet.memory(), three, false, ready, 70L, 120, 200);
        WaterAccumulation.Result source = WorldAccumulation(shallow.memory(), four, ready, 80L);
        check(wet.memory().settled() == 1 && shallow.memory().settled() == 2 && source.wantSource(),
                "热地消耗掉第一份后，还要三次独立落水才造水");
        WaterAccumulation.Result unknown = WaterAccumulation.arrive(null, null, false, ready, 10L, 120, 200);
        check(unknown.refusal() == WaterAccumulation.Refusal.UNKNOWN_MEMBER && unknown.memory().settled() == 0,
                "没有成员标识就不积水");
        WaterAccumulation.Result hidden = WaterAccumulation.arrive(null, one,
                false, gates(true, false, true, true, true, true, false, true, true), 10L, 120, 200);
        check(hidden.refusal() == WaterAccumulation.Refusal.UNKNOWN_MEMBER, "来源未确认时不推进");
    }

    private static void gates() {
        UUID one = id(21);
        UUID two = id(22);
        UUID three = id(23);
        WaterAccumulation.Memory ready = twoMembers(one, two);
        expectRefusal(ready, three, gates(true, true, false, true, true, true, false, true, true),
                WaterAccumulation.Refusal.NOT_SNEAKING, true, "只差潜行时提示并续浅洼");
        expectRefusal(ready, three, gates(true, true, false, false, true, true, false, true, true),
                WaterAccumulation.Refusal.OPEN, false, "平地不提示，也不造水");
        WaterAccumulation.Result automatic = WaterAccumulation.arrive(ready, three, true,
                gates(false, true, true, true, true, true, false, true, true), 100L, 120, 200);
        check(automatic.refusal() == WaterAccumulation.Refusal.NOT_MANUAL && automatic.memory() == ready
                        && automatic.memory().settled() == 2 && !automatic.quenched() && !automatic.wantSource(),
                "自动或未知来源不推进进度，也不消耗热地");
        expectRefusal(ready, three, gates(true, true, true, true, false, true, false, true, true),
                WaterAccumulation.Refusal.CREATE_DISABLED, false, "造水开关关闭只走临时退路");
        expectRefusal(ready, three, gates(true, true, true, true, true, true, false, false, true),
                WaterAccumulation.Refusal.DENIED, false, "权限拒绝不放永久水");
        expectRefusal(ready, three, gates(true, true, true, true, true, true, true, true, true),
                WaterAccumulation.Refusal.EVAPORATING, false, "超高温维度不造水");
        expectRefusal(ready, three, gates(true, true, true, true, true, true, false, true, false),
                WaterAccumulation.Refusal.OCCUPIED, false, "占用格不覆盖已有方块");
        WaterAccumulation.Memory kept = WaterAccumulation.retainShallow(
                WorldAccumulation(ready, three, gates(true, true, true, true, true, true, false, true, true), 100L).memory(),
                100L, 120, 200);
        check(kept.shallowLive() && kept.shallowUntil() == 300L && !WaterAccumulation.sourceAllowed(
                        gates(true, true, true, true, true, true, false, true, false)),
                "放置被取消后退回浅洼，不留永久水");
    }

    private static void guide() {
        check(WaterAccumulation.chooseLower(0, 0, 0, 0) == -1, "四向同高不改道");
        check(WaterAccumulation.chooseLower(1, 1, 0, 0) == 0, "同落差取北而不取东");
        check(WaterAccumulation.chooseLower(1, 2, 2, 0) == 1, "更低的东侧优先于南侧同高");
        check(WaterAccumulation.chooseLower(-1, 0, 3, 2) == 3, "未加载和超出两格的落差不算");
        check(WaterAccumulation.chooseLower(0, 0, 0, 1) == 3, "只有西侧更低时汇向西");
    }

    private static void shallowAndReap() {
        UUID owner = id(31);
        UUID other = id(32);
        check(WaterAccumulation.shallowVisible(owner, owner, true, true, true, true, false, 100L, 200L), "本人有效浅洼可见");
        check(!WaterAccumulation.shallowVisible(other, owner, true, true, true, true, false, 100L, 200L), "别人看不到");
        check(!WaterAccumulation.shallowVisible(owner, owner, false, true, true, true, false, 100L, 200L), "异维度不见");
        check(!WaterAccumulation.shallowVisible(owner, owner, true, false, true, true, false, 100L, 200L), "区块未加载不强加载");
        check(!WaterAccumulation.shallowVisible(owner, owner, true, true, false, true, false, 100L, 200L), "承托消失后浅洼失效");
        check(!WaterAccumulation.shallowVisible(owner, owner, true, true, true, true, true, 100L, 200L), "余泽成卷后立刻失效");
        check(!WaterAccumulation.shallowVisible(owner, owner, true, true, true, true, false, 200L, 200L), "到期当刻失效");
        WaterAccumulation.Memory shallow = WaterAccumulation.arrive(null, id(33), false,
                gates(true, true, false, false, false, true, false, true, false), 10L, 120, 200).memory();
        WaterAccumulation.Memory second = WaterAccumulation.arrive(shallow, id(34), false,
                gates(true, true, false, false, false, true, false, true, false), 20L, 120, 200).memory();
        check(!WaterAccumulation.expired(second, 20L) && WaterAccumulation.expired(second, 220L), "浅洼寿命结束后整格可回收");
        ArrayList<WaterAccumulation.Timed> rows = new ArrayList<>();
        for (int index = 0; index < 100; index++) {
            rows.add(new WaterAccumulation.Timed(10L, true));
        }
        rows.add(new WaterAccumulation.Timed(500L, true));
        rows.add(new WaterAccumulation.Timed(500L, false));
        int removed = WaterAccumulation.reap(rows, 20L, WaterAccumulation.REAP_LIMIT);
        check(removed == 64 && rows.size() == 38, "每刻至多回收 64 条，剩余留到下一刻");
        check(WaterAccumulation.reap(rows, 20L, 64) == 37, "第二刻收完剩余过期，并断开后面的未加载记录");
        check(rows.size() == 1 && rows.get(0).loaded() && rows.get(0).expiry() == 500L, "仍有效的记录保留");
        check(!WaterAccumulation.admitProduced(WaterAccumulation.PRODUCED_CAP)
                        && WaterAccumulation.admitProduced(WaterAccumulation.PRODUCED_CAP - 1),
                "自产水源登记有上限");
    }

    private static void borrow() {
        check(WaterBorrowRules.floorStep(10f, true, false, false, false) == 2f, "雨天托底每拍加 2");
        check(WaterBorrowRules.floorStep(19f, true, false, false, false) == 1f, "雨天不超过 20");
        check(WaterBorrowRules.floorStep(20f, true, false, false, false) == 0f, "雨天到顶停");
        check(WaterBorrowRules.floorStep(20f, false, false, true, false) == 2f, "岸畔托底走向 30");
        check(WaterBorrowRules.floorStep(28f, false, true, false, false) == 2f
                        && WaterBorrowRules.floorStep(29f, false, true, false, false) == 1f,
                "涉水每拍加 3，仍不超过 30");
        check(WaterBorrowRules.floorStep(0f, true, true, true, true) == 0f, "消耗后的蓄息间隔内不托底");
        check(WaterBorrowRules.floorResting(100L, 50L) && !WaterBorrowRules.floorResting(110L, 50L), "蓄息 60 拍");
        check(WaterBorrowRules.activeGain(false, true, false, false, false, true, 8, 8, true, true) == 0f,
                "没领悟借势没有河流回势");
        check(WaterBorrowRules.activeGain(true, true, false, false, false, true, 4, 0, true, true) == 8f, "顺流回 8");
        check(WaterBorrowRules.activeGain(true, true, false, false, false, true, 3, 0, true, true) == 0f, "三格流水不算河");
        check(WaterBorrowRules.activeGain(true, true, false, false, false, false, 8, 0, true, true) == 0f, "逆流不借");
        check(WaterBorrowRules.activeGain(true, true, false, false, false, true, 8, 4, true, true) == 15f, "河流加中落差只取 15");
        check(WaterBorrowRules.activeGain(true, true, false, false, false, true, 8, 6, true, true) == 22f, "高瀑布取 22，不与河流相加");
        check(WaterBorrowRules.activeGain(true, true, true, false, false, true, 8, 6, true, true) == 0f, "自动轮不借势");
        check(WaterBorrowRules.activeGain(true, false, false, false, false, true, 8, 6, true, true) == 0f, "非手动不借势");
        check(WaterBorrowRules.activeGain(true, true, false, true, false, true, 8, 6, true, true) == 0f, "自产水源不借势");
        check(WaterBorrowRules.activeGain(true, true, false, false, true, true, 8, 6, true, true) == 0f, "只有浅洼时不借势");
        check(WaterBorrowRules.activeGain(true, true, false, false, false, true, 8, 6, false, true) == 0f, "施术者冷却未到不借");
        check(WaterBorrowRules.activeGain(true, true, false, false, false, true, 8, 6, true, false) == 0f, "同一水体锚点节流");
        check(WaterBorrowRules.downstream(1.0D, 0.0D, 1.0D, 0.0D)
                        && WaterBorrowRules.downstream(1.0D, 0.0D, 0.0D, 1.0D)
                        && !WaterBorrowRules.downstream(1.0D, 0.0D, -1.0D, 0.0D),
                "顺流含直角，逆流拒绝");
        check(WaterBorrowRules.anchor(0, 0, 0) == WaterBorrowRules.anchor(7, 7, 7)
                        && WaterBorrowRules.anchor(0, 0, 0) != WaterBorrowRules.anchor(8, 0, 0),
                "水体锚点按 8 格网格");
        check(WaterBorrowRules.castReady(200L, 0L) && !WaterBorrowRules.castReady(199L, 0L), "借势冷却 200 拍");
        check(WaterBorrowRules.anchorReady(400L, 0L) && !WaterBorrowRules.anchorReady(399L, 0L), "锚点冷却 400 拍");
        check(WaterBorrowRules.sameCast(8L, 8L) && !WaterBorrowRules.sameCast(9L, 8L), "同一拍的复制只算一次施法");
        check(WaterBorrowRules.stillQualifies(12) && !WaterBorrowRules.stillQualifies(11), "临水托底至少 12 格自然水");
        check(WaterBorrowRules.STILL_SAMPLE_CAP == 12 && WaterBorrowRules.SAMPLE_VISIT_CAP == 16
                        && WaterBorrowRules.FALL_SAMPLE_CAP == 8
                        && WaterBorrowRules.SOURCE_VISITS == 64
                        && WaterBorrowRules.SOURCE_RADIUS == 6, "采样和来源回溯都有上限");
    }

    private static void repair() {
        UUID one = id(41);
        UUID two = id(42);
        UUID three = id(43);
        UUID four = id(44);
        WaterAccumulation.Gates full = gates(true, true, true, true, true, true, false, true, true);
        WaterAccumulation.Memory ready = twoMembers(one, two);
        WaterAccumulation.Memory sourced = WorldAccumulation(ready, three, full, 800L).memory();
        WaterAccumulation.Memory reset = WaterAccumulation.resetAfterSource(sourced, 800L, 120);
        check(reset.settled() == 0 && reset.members().isEmpty() && !reset.shallowLive()
                        && WaterAccumulation.recent(reset, three, 800L),
                "成源后进度归零，并短时记住这一成员");
        WaterAccumulation.Result same = WaterAccumulation.arrive(reset, three, true, full, 810L, 120, 200);
        check(same.refusal() == WaterAccumulation.Refusal.DUPLICATE && !same.quenched() && same.memory().settled() == 0,
                "舀走真水后，同一成员不能立刻再造，也不会再抵热地");
        WaterAccumulation.Result fresh = WaterAccumulation.arrive(reset, four, false,
                gates(true, true, false, false, false, true, false, true, false), 820L, 120, 200);
        check(fresh.wantWet() && fresh.memory().settled() == 1 && !fresh.wantSource(),
                "另一名成员要从湿痕重新开始");
        WaterAccumulation.Memory blocked = WaterAccumulation.retainShallow(sourced, 800L, 120, 200, false);
        check(!blocked.shallowLive() && blocked.consumed()
                        && !WaterAccumulation.shallowVisible(one, one, true, true, true,
                        blocked.shallowLive(), blocked.consumed(), 800L, blocked.shallowUntil()),
                "临时地形关闭时，造水失败不留可供余泽的浅洼");
        WaterAccumulation.Memory kept = WaterAccumulation.retainShallow(sourced, 800L, 120, 200, true);
        check(kept.shallowLive() && !kept.consumed() && kept.shallowUntil() == 1_000L,
                "临时地形允许时，造水失败才续浅洼");
        check(WaterBorrowRules.activeSourceRejected(true, false)
                        && WaterBorrowRules.activeSourceRejected(false, true)
                        && !WaterBorrowRules.activeSourceRejected(false, false),
                "自产水、未加载或回溯未完成都拒绝主动借势");
        check(!WaterAccumulation.admitProduced(WaterAccumulation.PRODUCED_CAP)
                        && WaterAccumulation.admitProduced(0),
                "容量已满时不能先占水源名额");
    }

    private static void expiredProgressRestarts() {
        UUID one = id(51);
        UUID two = id(52);
        UUID three = id(53);
        WaterAccumulation.Memory stale = new WaterAccumulation.Memory(List.of(one, two), 2, 500L, 500L, true, false,
                one, 700L);
        WaterAccumulation.Opened opened = WaterAccumulation.open(stale, 500L);
        check(opened.clearProgress() && opened.memory().settled() == 0 && opened.memory().members().isEmpty()
                        && !opened.memory().shallowLive() && WaterAccumulation.recent(opened.memory(), one, 500L),
                "截止当刻先清掉积水进度，只留短时防重");
        WaterAccumulation.Gates full = gates(true, true, true, true, true, true, false, true, true);
        WaterAccumulation.Result same = WaterAccumulation.arrive(stale, one, true, full, 500L, 120, 200);
        check(same.refusal() == WaterAccumulation.Refusal.DUPLICATE && !same.quenched()
                        && !same.wantShallow() && !same.wantSource() && same.memory().settled() == 0,
                "截止当刻，防重成员不能升浅洼或造水");
        WaterAccumulation.Result other = WaterAccumulation.arrive(stale, three, false, full, 500L, 120, 200);
        check(other.wantWet() && !other.wantShallow() && !other.wantSource() && other.memory().settled() == 1,
                "截止当刻换成员，从第一份湿痕重新开始");
        WaterAccumulation.Result later = WaterAccumulation.arrive(stale, three, false, full, 501L, 120, 200);
        check(later.wantWet() && !later.wantShallow() && !later.wantSource() && later.memory().settled() == 1,
                "过了截止再命中，仍然从湿痕开始");
        ArrayList<WaterAccumulation.Timed> rows = new ArrayList<>();
        for (int index = 0; index < WaterAccumulation.REAP_LIMIT; index++) {
            rows.add(new WaterAccumulation.Timed(500L, true));
        }
        rows.add(new WaterAccumulation.Timed(500L, true));
        int removed = WaterAccumulation.reap(rows, 500L, WaterAccumulation.REAP_LIMIT);
        check(removed == 64 && rows.size() == 1 && rows.get(0).expiry() == 500L,
                "前面 64 条过期记录占满本刻回收后，后面那条还留在表里");
        WaterAccumulation.Result lagged = WaterAccumulation.arrive(stale, three, false, full, 500L, 120, 200);
        check(lagged.wantWet() && !lagged.wantShallow() && !lagged.wantSource() && lagged.memory().settled() == 1,
                "尚未回收的过期进度不能直接造水");
    }

    private static void borrowSources() {
        boolean[] far = {false};
        HashMap<Long, Integer> reads = new HashMap<>();
        WaterBorrowRules.Trace lake = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            note(reads, x, y, z, far);
            return WaterBorrowRules.Probe.still();
        });
        check(lake.stillFloor() && !lake.naturalSource() && lake.naturalStill() == 12
                        && lake.visits() < WaterBorrowRules.SOURCE_VISITS && !far[0],
                "天然大湖凑满 12 格静水就停，不因水体更大而拒绝");
        check(reads.values().stream().allMatch(count -> count == 1), "同一次查询不重复读同一格");

        WaterBorrowRules.Trace shore = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (x == 0 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.air();
            }
            if (WaterBorrowRules.contact(x, y, z)) {
                return WaterBorrowRules.Probe.still();
            }
            return WaterBorrowRules.Probe.air();
        });
        check(shore.stillFloor() && WaterBorrowRules.floorStep(0f, false, false, true, false) == 2f,
                "脚下是岸边空气时，近处静水仍给免费托底");
        check(WaterBorrowRules.floorStep(0f, true, false, false, false) == 2f, "雨天托底不看水体");

        far[0] = false;
        boolean[] sourceRead = {false};
        WaterBorrowRules.Trace river = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (Math.abs(x) >= 10 || Math.abs(z) >= 10 || Math.abs(y) >= 10) {
                far[0] = true;
            }
            if (x == 0 && y == 0 && z == 3) {
                return WaterBorrowRules.Probe.produced(0.0D, 0.0D, 0.0D);
            }
            if (x == -3 && y == 0 && z == 0) {
                sourceRead[0] = true;
                return WaterBorrowRules.Probe.still();
            }
            if (y == 0 && x >= -2 && x <= 6 && Math.abs(z) <= 6) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.air();
        });
        check(!far[0] && sourceRead[0] && !river.producedContact() && !river.unresolved() && river.naturalSource()
                        && river.visits() <= WaterBorrowRules.SOURCE_VISITS
                        && river.flowingCells() >= WaterBorrowRules.FLOW_CELL_MIN && river.aligned()
                        && gain(river) == 8f,
                "天然大河追到近处真实水源后停止，不沿整条河泛洪");

        WaterBorrowRules.Trace fall = WaterBorrowRules.trace(0, 0, 0, 0.0D, 1.0D, (x, y, z) -> {
            if (x == 0 && z == 0 && y == 0) {
                return WaterBorrowRules.Probe.flow(0.0D, -1.0D, 0.0D);
            }
            if (x == 0 && z == 0 && y >= 1 && y <= 5) {
                return WaterBorrowRules.Probe.flow(0.0D, -1.0D, 0.0D);
            }
            if (x == 0 && z == 0 && y == 6) {
                return WaterBorrowRules.Probe.still();
            }
            return WaterBorrowRules.Probe.air();
        });
        check(fall.naturalSource() && fall.fallHeight() == 6 && gain(fall) == 22f, "带源瀑布向上确认后取高档");

        WaterBorrowRules.Trace made = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (x == -1 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.produced(0.0D, 0.0D, 0.0D);
            }
            if (WaterBorrowRules.contact(x, y, z)) {
                return WaterBorrowRules.Probe.still();
            }
            return WaterBorrowRules.Probe.air();
        });
        check(made.producedContact() && !made.stillFloor() && gain(made) == 0f,
                "碰到自产水源时，免费托底和主动借势都拒绝");

        WaterBorrowRules.Trace downstream = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (x == 0 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            if (x == -1 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.produced(1.0D, 0.0D, 0.0D);
            }
            if (WaterBorrowRules.contact(x, y, z)) {
                return WaterBorrowRules.Probe.still();
            }
            return WaterBorrowRules.Probe.air();
        });
        check(downstream.producedContact() && !downstream.stillFloor() && !downstream.naturalSource() && gain(downstream) == 0f,
                "自产下游不能当成天然静水，也不能借势");

        WaterBorrowRules.Trace unknown = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (x == 0 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            if (x == -1 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.unloaded();
            }
            return WaterBorrowRules.Probe.air();
        });
        check(unknown.unresolved() && !unknown.naturalSource() && !unknown.stillFloor() && gain(unknown) == 0f,
                "上游未加载时保守拒绝");

        boolean[] over = {false};
        int capX = WaterBorrowRules.surveyDx(WaterBorrowRules.SOURCE_VISITS);
        int capY = WaterBorrowRules.surveyDy(WaterBorrowRules.SOURCE_VISITS);
        int capZ = WaterBorrowRules.surveyDz(WaterBorrowRules.SOURCE_VISITS);
        WaterBorrowRules.Trace budget = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (x == capX && y == capY && z == capZ) {
                over[0] = true;
            }
            return WaterBorrowRules.Probe.air();
        });
        check(budget.visits() == WaterBorrowRules.SOURCE_VISITS && !over[0] && !budget.stillFloor()
                        && !budget.naturalSource() && !WaterBorrowRules.activeAccepted(false, false, false),
                "查询到第 64 格就停，没有天然来源不能借势");
    }

    private static void sourceTrace() {
        WaterBorrowRules.Trace hops = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (y != 0 || z != 0) {
                return WaterBorrowRules.Probe.air();
            }
            if (x == 0 || x == -1 || x == -2) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            if (x == -3) {
                return WaterBorrowRules.Probe.produced(0.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.air();
        });
        check(hops.producedContact() && !hops.naturalSource() && !hops.stillFloor() && gain(hops) == 0f,
                "两格以上的流动下游仍追到自产源并拒绝");

        WaterBorrowRules.Trace crestMade = WaterBorrowRules.trace(0, 0, 0, 0.0D, 1.0D, (x, y, z) -> {
            if (x == 0 && z == 0 && y >= 0 && y <= 3) {
                return WaterBorrowRules.Probe.flow(0.0D, -1.0D, 0.0D);
            }
            if (y == 4 && z == 0 && (x == 0 || x == -1)) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            if (x == -2 && y == 4 && z == 0) {
                return WaterBorrowRules.Probe.produced(0.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.air();
        });
        check(crestMade.producedContact() && !crestMade.naturalSource() && crestMade.fallHeight() == 4
                        && gain(crestMade) == 0f,
                "瀑顶横流继续追到自产源后拒绝");

        WaterBorrowRules.Trace crestNatural = WaterBorrowRules.trace(0, 0, 0, 0.0D, 1.0D, (x, y, z) -> {
            if (x == 0 && z == 0 && y >= 0 && y <= 3) {
                return WaterBorrowRules.Probe.flow(0.0D, -1.0D, 0.0D);
            }
            if (y == 4 && z == 0 && (x == 0 || x == -1)) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            if (x == -2 && y == 4 && z == 0) {
                return WaterBorrowRules.Probe.source(1.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.air();
        });
        check(crestNatural.naturalSource() && !crestNatural.unresolved() && crestNatural.fallHeight() == 4
                        && gain(crestNatural) == 15f,
                "瀑顶横流确认真实天然源后通过");

        WaterBorrowRules.Trace realSource = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (x == 0 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            if (x == -1 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.source(0.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.air();
        });
        check(realSource.naturalSource() && gain(realSource) == 0f, "真实静水源通过，但单格动水不给河流收益");

        WaterBorrowRules.Trace flat = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (x == 0 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            if (x == -1 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.flat();
            }
            return WaterBorrowRules.Probe.air();
        });
        check(flat.unresolved() && !flat.naturalSource() && !flat.producedContact() && gain(flat) == 0f,
                "流速为零但不是水源时不能确认天然源");

        WaterBorrowRules.Trace radius = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (y == 0 && z == 0 && x <= 0) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.air();
        });
        check(radius.unresolved() && !radius.naturalSource() && gain(radius) == 0f,
                "上游超出六格半径时保守拒绝");

        WaterBorrowRules.Trace visits = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (y == 0 && z == 0 && x <= 0) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.air();
        });
        check(visits.visits() == WaterBorrowRules.SOURCE_VISITS && visits.unresolved() && !visits.naturalSource()
                        && gain(visits) == 0f,
                "总查询预算耗尽且尚未到上游时拒绝");

        boolean[] sideRead = {false};
        WaterBorrowRules.Trace beside = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (x == 0 && y == 0 && z == 1) {
                sideRead[0] = true;
                return WaterBorrowRules.Probe.still();
            }
            if (y == 0 && z == 0 && (x == 0 || x == -1)) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            if (x == -2 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.produced(0.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.air();
        });
        check(beside.producedContact() && !beside.naturalSource() && !beside.stillFloor() && gain(beside) == 0f,
                "旁侧无关静水不能替自产上游放行");

        sideRead[0] = false;
        WaterBorrowRules.Trace unknownSide = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (x == 0 && y == 0 && z == 1) {
                sideRead[0] = true;
                return WaterBorrowRules.Probe.still();
            }
            if (x == 0 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            if (x == -1 && y == 0 && z == 0) {
                return WaterBorrowRules.Probe.unloaded();
            }
            return WaterBorrowRules.Probe.air();
        });
        check(sideRead[0] && unknownSide.unresolved() && !unknownSide.naturalSource() && !unknownSide.stillFloor()
                        && gain(unknownSide) == 0f,
                "旁侧静水不能替未加载的上游放行");
    }

    private static void roundFour() {
        check(WaterAccumulation.editorReady(true, true, true, true, false, false, false), "同维同服且在线存活可以改地");
        check(!WaterAccumulation.editorReady(false, true, true, true, false, false, false), "死亡不能改地");
        check(!WaterAccumulation.editorReady(true, false, true, true, false, false, false), "断线不能改地");
        check(!WaterAccumulation.editorReady(true, true, false, true, false, false, false), "跨维度不能改地");
        check(!WaterAccumulation.editorReady(true, true, true, false, false, false, false), "不同服务器不能改地");
        check(!WaterAccumulation.editorReady(true, true, true, true, true, false, false), "已移除的玩家不能改地");
        check(!WaterAccumulation.editorReady(true, true, true, true, false, true, false), "假人不能改地");
        check(!WaterAccumulation.editorReady(true, true, true, true, false, false, true), "旁观不能改地");
        WaterAccumulation.Placement kept = WaterAccumulation.placedSource(false, true, true, true, false, true);
        check(kept.keep() && !kept.rollback(), "复核通过后才登记真实水源");
        WaterAccumulation.Placement cancelled = WaterAccumulation.placedSource(true, true, true, true, false, true);
        check(!cancelled.keep() && cancelled.rollback(), "放置事件取消后还原自己的水");
        WaterAccumulation.Placement replaced = WaterAccumulation.placedSource(true, true, true, false, true, true);
        check(!replaced.keep() && !replaced.rollback(), "其他处理器换掉的方块不能覆盖，也不能登记");
        WaterAccumulation.Placement notSource = WaterAccumulation.placedSource(false, true, true, false, false, true);
        check(!notSource.keep() && notSource.rollback(), "不是真实水源就不登记");
        WaterAccumulation.Placement denied = WaterAccumulation.placedSource(false, false, true, true, false, true);
        check(!denied.keep() && denied.rollback(), "事件后权限消失就撤掉自己的水");
        WaterAccumulation.Placement closed = WaterAccumulation.placedSource(false, true, false, true, false, true);
        check(!closed.keep() && closed.rollback(), "事件后关闭造水就撤掉自己的水");
        WaterAccumulation.Placement unsupported = WaterAccumulation.placedSource(false, true, true, true, false, false);
        check(!unsupported.keep() && unsupported.rollback(), "承托消失后不保留水源");
        check(WaterAccumulation.mutationKept(false, true, true), "灭火和润田在未取消且状态未变时继续");
        check(!WaterAccumulation.mutationKept(true, true, true), "事件取消后不继续灭火或润田");
        check(!WaterAccumulation.mutationKept(false, false, true), "权限消失后不继续灭火或润田");
        check(!WaterAccumulation.mutationKept(false, true, false), "目标已被换成别的方块时不再改");
        check(WaterAccumulation.rollbackOwnChange(true, true, true), "取消时还原自己还在的改动");
        check(!WaterAccumulation.rollbackOwnChange(true, true, false), "别人换过的格子不还原");
        UUID one = id(61);
        WaterAccumulation.Gates ready = gates(true, true, true, true, true, true, false, true, true);
        WaterAccumulation.Result quenched = WaterAccumulation.arrive(null, one, true, ready, 10L, 120, 200);
        check(quenched.quenched() && !quenched.wantWet() && !quenched.wantShallow() && !quenched.wantSource()
                        && quenched.memory().settled() == 0 && !WaterAccumulation.vanillaFollowThrough(true)
                        && WaterAccumulation.vanillaFollowThrough(false),
                "抵消热地后不再灭火、润田、留湿或另冒白汽");
        UUID two = id(62);
        WaterAccumulation.Memory aged = new WaterAccumulation.Memory(List.of(one, two), 2, 120L, 200L, true, false,
                two, 120L);
        check(WaterAccumulation.needsShallowRetirement(false, aged, 150L), "临时地形关闭后旧浅洼立即不可用");
        check(!WaterAccumulation.needsShallowRetirement(true, aged, 150L), "临时地形开着不清理有效浅洼");
        WaterAccumulation.Memory retired = WaterAccumulation.retireShallow(aged);
        check(!retired.shallowLive() && retired.consumed() && retired.settled() == 2 && retired.members().size() == 2
                        && retired.wetUntil() == 200L && !WaterAccumulation.expired(retired, 150L)
                        && !WaterAccumulation.shallowVisible(one, one, true, true, true, retired.shallowLive(),
                        retired.consumed(), 150L, retired.shallowUntil()),
                "旧浅洼退出后不可查询，人数保留到原截止");
        WaterAccumulation.Gates sourceWithoutTemp = gates(true, true, true, true, true, false, false, true, true);
        WaterAccumulation.Result resumed = WaterAccumulation.arrive(retired, id(63), false, sourceWithoutTemp, 160L, 120, 200);
        check(resumed.wantSource() && WaterAccumulation.sourceAllowed(sourceWithoutTemp),
                "关掉临时地形后，第三次仍可单独造水");
        check(WaterAccumulation.useLowerSupport(false, true, true), "单格蓄水坑下降到坑底");
        check(!WaterAccumulation.useLowerSupport(true, true, true), "本身已是承托时不下降");
        check(!WaterAccumulation.useLowerSupport(false, false, true), "悬空层下面的耕地不算接触");
        check(!WaterAccumulation.useLowerSupport(false, true, false), "坑底不是承托时不下降");
        check(WaterBorrowRules.manualBorrow(true, false, false, true, true), "手动水形、垂丝和旋流可以借势");
        check(!WaterBorrowRules.manualBorrow(false, false, false, true, true), "非水术不借势");
        check(!WaterBorrowRules.manualBorrow(true, true, false, true, true), "自动轮不借势");
        check(!WaterBorrowRules.manualBorrow(true, false, true, true, true), "分身响应不借势");
        check(!WaterBorrowRules.manualBorrow(true, false, false, false, true), "被拒绝的发布不借势");
        check(!WaterBorrowRules.manualBorrow(true, false, false, true, false), "掉线、死亡或已移除时不借势");
        check(WaterBorrowRules.floorStep(0f, true, false, false, false) == 2f, "主动借势被拒绝时，免费雨天托底仍在");
    }

    private static void roundFive() {
        WaterAccumulation.FairDrain<Integer> drain = new WaterAccumulation.FairDrain<>();
        for (int index = 0; index < 200; index++) {
            check(drain.add(index), "回收队列接受新记录");
        }
        WaterAccumulation.Sweep first = drain.pump(WaterAccumulation.REAP_LIMIT, WaterAccumulation.REAP_LIMIT,
                value -> value < 100);
        check(first.visited() == 64 && first.removed() == 64 && drain.size() == 136,
                "每刻访问和删除都停在 64");
        WaterAccumulation.Sweep second = drain.pump(WaterAccumulation.REAP_LIMIT, WaterAccumulation.REAP_LIMIT,
                value -> value < 100);
        check(second.visited() == 64 && second.removed() == 36 && drain.size() == 100,
                "下一轮从上次停下的位置继续，不回头重扫");
        WaterAccumulation.Sweep third = drain.pump(WaterAccumulation.REAP_LIMIT, WaterAccumulation.REAP_LIMIT,
                value -> false);
        check(third.visited() == 64 && third.removed() == 0 && drain.contains(100) && drain.contains(199),
                "有效记录只访问不删除，剩余留到更后面");
        check(drain.remove(150) && !drain.contains(150), "按键删除不搬移整表");

        WaterAccumulation.ChunkIndex<String> chunks = new WaterAccumulation.ChunkIndex<>();
        chunks.add(1L, "here");
        chunks.add(1L, "same");
        chunks.add(2L, "other");
        LinkedHashSet<String> taken = chunks.take(1L);
        check(taken != null && taken.size() == 2 && chunks.size(1L) == 0 && chunks.size(2L) == 1,
                "区块卸载只取走对应桶");

        UUID[] members = new UUID[WaterAccumulation.MEMBER_LIMIT + 2];
        WaterAccumulation.Memory memory = WaterAccumulation.Memory.empty();
        WaterAccumulation.Gates wet = gates(true, true, false, false, false, true, false, true, false);
        long now = 1L;
        for (int index = 0; index < members.length; index++) {
            members[index] = id(700 + index);
            WaterAccumulation.Result result = WaterAccumulation.arrive(memory, members[index], false, wet, now, 120, 200);
            memory = result.memory();
            now += 10L;
            if (index < WaterAccumulation.MEMBER_LIMIT) {
                check(memory.members().size() == index + 1 && memory.members().get(index).equals(members[index]),
                        "成员窗口按到达顺序保留");
            } else {
                check(result.refusal() == WaterAccumulation.Refusal.SATURATED
                                && memory.members().size() == WaterAccumulation.MEMBER_LIMIT
                                && memory.members().get(0).equals(members[0]),
                        "窗口满后拒绝新人，不淘汰最早的成员");
            }
        }
        check(memory.settled() == WaterAccumulation.SOURCE_MEMBERS, "积水进度停在造水所需人数");
        WaterAccumulation.Result oldAgain = WaterAccumulation.arrive(memory, members[0], false, wet, now, 120, 200);
        check(oldAgain.refusal() == WaterAccumulation.Refusal.DUPLICATE && oldAgain.memory().settled() == memory.settled(),
                "旧成员仍在窗口里，不能再次推进");

        int near = WaterAccumulation.PRODUCED_CAP - WaterAccumulation.PRODUCED_RECLAIM_SLACK;
        check(!WaterAccumulation.producedNeedsReclaim(near - 1) && WaterAccumulation.producedNeedsReclaim(near),
                "只在接近 256 时轮转复核");
        check(WaterAccumulation.retainProduced(false, false), "未加载的自产登记不释放");
        check(WaterAccumulation.retainProduced(true, true), "已加载且仍是真实水源不释放");
        check(!WaterAccumulation.retainProduced(true, false), "已加载但不再是水源才释放");

        check(!WaterAccumulation.countsAsAir(false, true), "未加载格不当空气");
        check(WaterAccumulation.countsAsAir(true, true) && !WaterAccumulation.countsAsAir(true, false),
                "只有已加载且为空才跳过");
        check(WaterAccumulation.abortTerrain(false) && !WaterAccumulation.abortTerrain(true),
                "区块没准备好就停止读地形");
        check(WaterBorrowRules.flowReady(true, true, true, true, true, true, true), "七格都加载才读流向");
        check(!WaterBorrowRules.flowReady(true, true, false, true, true, true, true), "缺一邻格就不读流向");
        check(!WaterBorrowRules.flowReady(true, true, true, true, true, false, true), "上方未加载不读流向");
        check(!WaterBorrowRules.flowReady(true, true, true, true, true, true, false), "下方未加载不读流向");

        WaterBorrowRules.Trace river = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (y == 0 && Math.abs(z) <= 1 && x >= -8 && x <= 8) {
                return WaterBorrowRules.Probe.still();
            }
            return WaterBorrowRules.Probe.air();
        });
        check(river.stillFloor() && river.naturalStill() == 12 && river.visits() <= WaterBorrowRules.SOURCE_VISITS,
                "干岸旁的大河按连通静水满 12 格就停");

        WaterBorrowRules.Trace split = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (y == 0 && z == 0 && x >= -6 && x <= -1) {
                return WaterBorrowRules.Probe.still();
            }
            if (y == 0 && z == 2 && x >= -6 && x <= -1) {
                return WaterBorrowRules.Probe.still();
            }
            return WaterBorrowRules.Probe.air();
        });
        check(!split.stillFloor() && split.naturalStill() == 6, "隔开的两组六格水洼不相加");

        WaterBorrowRules.Trace flat = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (y == 0 && Math.abs(z) <= 1 && x >= -8 && x <= 8) {
                return WaterBorrowRules.Probe.flat();
            }
            return WaterBorrowRules.Probe.air();
        });
        check(!flat.stillFloor() && flat.naturalStill() == 0, "静止但不是水源的流动格不能凑满托底");

        WaterBorrowRules.Trace fall = WaterBorrowRules.trace(0, 0, 0, 0.0D, 1.0D, (x, y, z) -> {
            if (x == 0 && z == 0 && y >= 0 && y <= 3) {
                return WaterBorrowRules.Probe.flow(0.0D, -1.0D, 0.0D);
            }
            if (x == -1 && y == 4 && z == 0) {
                return WaterBorrowRules.Probe.source(0.0D, 0.0D, 0.0D);
            }
            if (y == 4 && z == 0 && x == 0) {
                return WaterBorrowRules.Probe.flow(1.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.air();
        });
        check(fall.naturalSource() && gain(fall) == 15f, "有天然源头的瀑布仍可借势");

        WaterBorrowRules.Trace made = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (y == 0 && z == 0 && x >= -8 && x <= 0) {
                return WaterBorrowRules.Probe.produced(0.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.still();
        });
        check(made.producedContact() && !made.stillFloor() && gain(made) == 0f, "连通里碰到自产水仍拒绝托底和借势");
    }

    private static void roundSix() {
        check(WaterBorrowRules.floorResting(1_059L, 1_000L), "消费后 59 拍仍在蓄息");
        check(!WaterBorrowRules.floorResting(1_060L, 1_000L), "满 60 拍蓄息结束");
        check(WaterBorrowRules.restFromSettlement(8f, 8f, true), "同窗扣费再等额返还，净差为零仍蓄息");
        check(!WaterBorrowRules.restFromSettlement(0f, 8f, true), "单纯返还不蓄息");
        check(!WaterBorrowRules.restFromSettlement(0f, 0f, true), "零费用不蓄息");
        check(!WaterBorrowRules.restFromSettlement(8f, 0f, false), "扣费失败不蓄息");
        check(!WaterBorrowRules.restFromHold(true, false, 8f), "只预留或取消预留不蓄息");
        check(!WaterBorrowRules.restFromHold(true, true, 0f), "零额提交不蓄息");
        check(WaterBorrowRules.restFromHold(true, true, 8f), "正消费提交才蓄息");
        check(WaterBorrowRules.skipFloorSurvey(30f, false), "水势到托底上限就跳过采样");
        check(WaterBorrowRules.skipFloorSurvey(10f, true), "蓄息中跳过采样");
        check(!WaterBorrowRules.skipFloorSurvey(29f, false), "还没到顶且不在蓄息时仍要采样");

        WaterAccumulation.Passage air = WaterAccumulation.classifyPassage(true, true, false, false, false, false, true);
        WaterAccumulation.Passage stone = WaterAccumulation.classifyPassage(true, true, true, false, false, true, false);
        WaterAccumulation.Passage wet = WaterAccumulation.classifyPassage(true, true, true, false, true, true, false);
        WaterAccumulation.Passage chest = WaterAccumulation.classifyPassage(true, true, false, true, false, true, false);
        WaterAccumulation.Passage fence = WaterAccumulation.classifyPassage(true, true, false, false, false, true, false);
        WaterAccumulation.Passage missing = WaterAccumulation.classifyPassage(false, true, true, false, false, true, false);
        WaterAccumulation.Passage denied = WaterAccumulation.classifyPassage(true, false, true, false, false, true, false);
        check(air == WaterAccumulation.Passage.AIR && stone == WaterAccumulation.Passage.SUPPORT, "空气可过，实心承托是落点");
        check(wet == WaterAccumulation.Passage.BLOCKED, "含水或未知液体不能通行");
        check(chest == WaterAccumulation.Passage.BLOCKED, "容器不能通行");
        check(fence == WaterAccumulation.Passage.BLOCKED, "有碰撞的非承托格子不能通行");
        check(missing == WaterAccumulation.Passage.UNLOADED, "未加载不当成空气");
        check(denied == WaterAccumulation.Passage.DENIED, "没权限不跨保护边界");
        check(WaterAccumulation.guideDrop(air, air, stone, wet) == 1, "一格普通空气斜坡汇到承托");
        check(WaterAccumulation.guideDrop(air, air, air, stone) == 2, "两格普通空气斜坡汇到承托");
        check(WaterAccumulation.guideDrop(air, wet, stone, stone) == 0, "入口是液体时不汇流");
        check(WaterAccumulation.guideDrop(air, air, wet, stone) == 0, "不能穿过含水格");
        check(WaterAccumulation.guideDrop(air, chest, air, stone) == 0, "容器挡住入口时不汇流");
        check(WaterAccumulation.guideDrop(air, air, fence, stone) == 0, "不能穿过有碰撞的格子");
        check(WaterAccumulation.guideDrop(air, missing, stone, stone) == 0, "入口未加载时不汇流");
        check(WaterAccumulation.guideDrop(air, air, missing, stone) == 0, "下落格未加载时不汇流");
        check(WaterAccumulation.guideDrop(air, air, air, missing) == 0, "两格落点未加载时不汇流");
        check(WaterAccumulation.guideDrop(air, denied, air, stone) == 0, "入口无权时不汇流");
        check(WaterAccumulation.guideDrop(air, air, denied, stone) == 0, "下落格无权时不汇流");
        check(WaterAccumulation.guideDrop(air, air, air, denied) == 0, "落点无权时不汇流");

        WaterAccumulation.Placement stripped = WaterAccumulation.placedSource(false, true, true, true, false, true, false);
        check(!stripped.keep() && stripped.rollback(), "回调拆墙后回滚仍在的我方水源");
        WaterAccumulation.Placement swapped = WaterAccumulation.placedSource(true, true, true, false, true, true, false);
        check(!swapped.keep() && !swapped.rollback(), "回调换成别的方块时不覆盖");
        WaterAccumulation.Placement lost = WaterAccumulation.placedSource(false, false, true, true, false, true, true);
        check(!lost.keep() && lost.rollback(), "事件后失权且仍是我方水源才回滚");
    }

    private static void roundSeven() {
        WaterAccumulation.Passage air = WaterAccumulation.classifyPassage(true, true, false, false, false, false, true);
        WaterAccumulation.Passage stone = WaterAccumulation.classifyPassage(true, true, true, false, false, true, false);
        WaterAccumulation.Passage wet = WaterAccumulation.classifyPassage(true, true, true, false, true, true, false);
        WaterAccumulation.Passage fence = WaterAccumulation.classifyPassage(true, true, false, false, false, true, false);
        WaterAccumulation.Passage plant = WaterAccumulation.classifyPassage(true, true, false, false, false, false, false);
        WaterAccumulation.Passage missing = WaterAccumulation.classifyPassage(false, true, false, false, false, false, true);
        WaterAccumulation.Passage denied = WaterAccumulation.classifyPassage(true, false, false, false, false, false, true);
        check(air == WaterAccumulation.Passage.AIR && WaterAccumulation.waterLayerOpen(air), "落水层纯空气才开放");
        check(fence == WaterAccumulation.Passage.BLOCKED && !WaterAccumulation.waterLayerOpen(fence), "落水层栏杆或玻璃不可通行");
        check(plant == WaterAccumulation.Passage.BLOCKED && !WaterAccumulation.waterLayerOpen(plant), "落水层不是纯空气就不放行");
        check(stone == WaterAccumulation.Passage.SUPPORT && !WaterAccumulation.waterLayerOpen(stone), "落水层实心挡板不是通路");
        check(!WaterAccumulation.waterLayerOpen(missing) && !WaterAccumulation.waterLayerOpen(denied), "落水层未加载或无权就停");
        check(WaterAccumulation.guideDrop(fence, air, stone, stone) == 0, "落水层有挡板时不穿过去汇下一格");
        check(WaterAccumulation.guideDrop(stone, air, stone, air) == 0, "落水层是墙时下面的空气也不汇流");
        check(WaterAccumulation.guideDrop(plant, air, air, stone) == 0, "落水层不是纯空气时不汇两格");
        check(WaterAccumulation.guideDrop(missing, air, stone, stone) == 0, "落水层未加载时不汇流");
        check(WaterAccumulation.guideDrop(denied, air, air, stone) == 0, "落水层无权时不跨保护边界");
        check(WaterAccumulation.guideDrop(wet, air, stone, stone) == 0, "落水层是液体时不汇流");
        check(WaterAccumulation.guideDrop(air, wet, stone, stone) == 0, "同高入口被挡时不汇流");
        check(WaterAccumulation.guideDrop(air, air, fence, stone) == 0, "下一格有碰撞时不能再降一格");
        check(WaterAccumulation.guideDrop(air, air, air, missing) == 0, "再下一格未加载时不汇两格");
        check(WaterAccumulation.guideDrop(air, air, air, denied) == 0, "再下一格无权时不汇两格");
        check(WaterAccumulation.guideDrop(air, air, stone, missing) == 1, "下降一格斜坡汇到承托");
        check(WaterAccumulation.guideDrop(air, air, air, stone) == 2, "下降两格斜坡汇到承托");

        int full = WaterAccumulation.PRODUCED_CAP;
        check(!WaterAccumulation.reservesPermanentQuota(WaterAccumulation.SourceKind.STILL_DOMAIN)
                        && WaterAccumulation.reservesPermanentQuota(WaterAccumulation.SourceKind.PERMANENT),
                "临时静水不占永久名额，垂丝真水仍占");
        check(WaterAccumulation.admitSource(WaterAccumulation.SourceKind.STILL_DOMAIN, full)
                        && WaterAccumulation.releaseStillDomain(WaterAccumulation.SourceKind.STILL_DOMAIN),
                "永久名额已满 256 时仍可生成并清理静水领域");
        check(!WaterAccumulation.releaseStillDomain(WaterAccumulation.SourceKind.PERMANENT), "永久来源不能绕过账本撤销");
        check(WaterAccumulation.domainCountsAsProduced(true)
                        && !WaterAccumulation.naturalSourceCell(true, true, false),
                "静水领域块不被当作天然水");
        check(WaterAccumulation.naturalSourceCell(true, false, false)
                        && !WaterAccumulation.naturalSourceCell(true, false, true)
                        && !WaterAccumulation.naturalSourceCell(false, false, false),
                "只有没进账的真实水源算天然水");
        check(!WaterAccumulation.admitSource(WaterAccumulation.SourceKind.PERMANENT, full)
                        && WaterAccumulation.admitSource(WaterAccumulation.SourceKind.PERMANENT, full - 1),
                "垂丝真实永久来源仍受 256 上限限制");
        WaterBorrowRules.Trace domain = WaterBorrowRules.trace(0, 0, 0, 1.0D, 0.0D, (x, y, z) -> {
            if (y == 0 && z == 0 && x >= -8 && x <= 0) {
                return WaterBorrowRules.Probe.produced(0.0D, 0.0D, 0.0D);
            }
            return WaterBorrowRules.Probe.still();
        });
        check(domain.producedContact() && !domain.naturalSource() && !domain.stillFloor()
                        && !WaterBorrowRules.activeAccepted(domain.producedContact(), domain.unresolved(),
                        domain.naturalSource()) && gain(domain) == 0f,
                "静水领域按自产水拒绝免费托底和主动借势");
    }

    private static void note(HashMap<Long, Integer> reads, int x, int y, int z, boolean[] far) {
        long key = ((long) x & 0xfffffL) << 40 | ((long) y & 0xfffffL) << 20 | ((long) z & 0xfffffL);
        reads.merge(key, 1, Integer::sum);
        if (Math.abs(x) > WaterBorrowRules.NEAR_XZ || Math.abs(y) > WaterBorrowRules.NEAR_Y
                || Math.abs(z) > WaterBorrowRules.NEAR_XZ) {
            far[0] = true;
        }
    }

    private static float gain(WaterBorrowRules.Trace trace) {
        boolean rejected = !WaterBorrowRules.activeAccepted(trace.producedContact(), trace.unresolved(),
                trace.naturalSource());
        return WaterBorrowRules.activeGain(true, true, false, rejected, false, trace.aligned(), trace.flowingCells(),
                trace.fallHeight(), true, true);
    }

    private static WaterAccumulation.Result WorldAccumulation(WaterAccumulation.Memory prior, UUID member,
                                                              WaterAccumulation.Gates gates, long now) {
        return WaterAccumulation.arrive(prior, member, false, gates, now, 120, 200);
    }

    private static void expectRefusal(WaterAccumulation.Memory prior, UUID member, WaterAccumulation.Gates gates,
                                      WaterAccumulation.Refusal refusal, boolean hint, String message) {
        WaterAccumulation.Result result = WorldAccumulation(prior, member, gates, 100L);
        check(!result.wantSource() && result.wantShallow() && result.refusal() == refusal && result.hintSneak() == hint
                        && result.memory().settled() == 3,
                message);
    }

    private static WaterAccumulation.Memory twoMembers(UUID first, UUID second) {
        WaterAccumulation.Gates wet = gates(true, true, false, false, false, true, false, true, false);
        WaterAccumulation.Memory one = WaterAccumulation.arrive(null, first, false, wet, 0L, 120, 200).memory();
        return WaterAccumulation.arrive(one, second, false, wet, 10L, 120, 200).memory();
    }

    private static WaterAccumulation.Gates gates(boolean manual, boolean known, boolean sneaking, boolean enclosed,
                                                 boolean createWater, boolean tempTerrain, boolean evaporating,
                                                 boolean permission, boolean cellEmpty) {
        return new WaterAccumulation.Gates(manual, known, sneaking, enclosed, createWater, tempTerrain,
                evaporating, permission, cellEmpty);
    }

    private static UUID id(int tail) {
        return new UUID(0L, tail);
    }

    private static void section(String name, Runnable body) {
        int before = failures;
        body.run();
        System.out.println((failures == before ? "通过 " : "失败 ") + name);
    }

    private static void check(boolean passed, String message) {
        assertions++;
        if (!passed) {
            failures++;
            System.out.println("失败: " + message);
        }
    }
}
