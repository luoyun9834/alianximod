package com.bslx.XueXiMod.worldinteraction;

import java.util.Arrays;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

/**
 * 调用 C 侧纯函数，核对 V3 的选岸、名额、容量、去重、到期和统计样例。
 * 不构造世界，也不启动游戏。
 */
public final class WorldInteractionCheck {
    private static int checks;
    private static int failures;

    private WorldInteractionCheck() {
    }

    public static void main(String[] arguments) {
        checkBanks();
        checkBudget();
        checkCapacity();
        checkQuench();
        checkLifecycle();
        checkReview();
        checkPlacement();
        checkHandoff();
        checkExpiry();
        checkRound5();
        checkAdmission();
        checkDetached();
        if (failures > 0) {
            throw new AssertionError(failures + " 项未通过，共核对 " + checks + " 项");
        }
        System.out.println("WorldInteractionCheck 通过 " + checks + " 项");
    }

    private static void checkBanks() {
        int selected = 0;
        int[] directions = new int[4];
        boolean[] cells = new boolean[BankSelector.CELLS];
        for (int mask = 0; mask < 512; mask++) {
            for (int cell = 0; cell < cells.length; cell++) {
                cells[cell] = (mask & (1 << cell)) != 0;
            }
            String bank = BankSelector.select(cells);
            if (bank != null) {
                selected++;
                directions[BankSelector.ORDER.indexOf(bank)]++;
            }
        }
        check(selected == 56 && Arrays.equals(directions, new int[] {14, 14, 14, 14}),
                "512 种分布应有 56 个选岸，四向各 14 个，实际 " + selected + " " + Arrays.toString(directions));
        check(BankSelector.countSelections(true) == 56 && BankSelector.countSelections(false) == 0,
                "合法布设才保留选岸，不合法布设应全部回到原布局");

        check("north".equals(BankSelector.select(cells(1))), "正北一格浅洼没有选北岸");
        check(BankSelector.select(cells(0)) == null, "角落单独有水仍选了岸");
        check(BankSelector.select(cells(4)) == null, "只有中心有水仍选了岸");
        check("north".equals(BankSelector.select(cells(0, 1))), "正北中点加一个边角没有选北岸");
        check(BankSelector.select(cells(1, 7)) == null, "南北岸打平仍选出了岸");
        check(BankSelector.select(cells(0, 2)) == null, "一边两个角但没有中点仍选了岸");
        check(BankSelector.select(new boolean[8]) == null, "取样格数不足没有拒绝");
        check(BankSelector.select(null) == null, "空取样没有拒绝");
    }

    private static void checkBudget() {
        int ticks = 0;
        for (int players = 1; players <= 160; players++) {
            long[] totals = TrialBudget.rotationTotals(players);
            for (int start = 0; start < players; start++) {
                int[] grants = TrialBudget.grant(players, start);
                ticks++;
                check(TrialBudget.sum(grants) <= TrialBudget.SERVER_CAP
                                && TrialBudget.max(grants) <= TrialBudget.PLAYER_CAP,
                        "人数 " + players + " 起点 " + start + " 超出每刻总限或个人上限");
            }
            long first = totals[0];
            for (long total : totals) {
                check(total == first, "人数 " + players + " 转完整轮后个人总额不相等");
            }
        }
        check(ticks == 12_880, "1 到 160 人各转完整轮应为 12880 刻，实际 " + ticks);
        int[] sixteen = TrialBudget.grant(16, 0);
        check(sixteen[0] == 4 && TrialBudget.sum(sixteen) == 64, "16 人应每人 4 次且总额 64");
        int[] nine = TrialBudget.grant(9, 3);
        check(Arrays.equals(nine, new int[] {7, 7, 7, 8, 7, 7, 7, 7, 7}),
                "9 人从第 3 位轮换时余数位置不对 " + Arrays.toString(nine));
        check(TrialBudget.grant(1, 0)[0] == 8, "单人高速施法超过了每人 8 次");
        check(TrialBudget.grant(0, 0).length == 0, "无人时仍发出了名额");
        int[] crowded = TrialBudget.grant(100, 90);
        int ones = 0;
        for (int grant : crowded) {
            if (grant == 1) {
                ones++;
            }
        }
        check(ones == 64 && TrialBudget.sum(crowded) == 64, "超过 64 人时没有把总额停在 64");
    }

    private static void checkCapacity() {
        TrialLedger ledger = new TrialLedger();
        UUID owner = UUID.fromString("00000000-0000-0000-0000-000000000001");
        int admitted = 0;
        int refused = 0;
        for (int chunk = 0; chunk < 40; chunk++) {
            for (int face = 0; face < 68; face++) {
                TrialLedger.Admission admission = ledger.track("overworld", owner,
                        chunk * 16 + (face % 16), face / 16, 0, face % 2 == 0, 100L);
                if (admission.accepted()) {
                    admitted++;
                } else {
                    refused++;
                }
            }
        }
        check(admitted == 2_048 && refused == 672 && ledger.size() == 2_048,
                "40 个区块各申请 68 面应接纳 2048、拒绝 672，实际接纳 " + admitted + " 拒绝 " + refused);
        check(ledger.chunkCount("overworld", 0, 0) == 64, "单区块超过了 64 面");

        int released = ledger.unloadChunk("overworld", 0, 0);
        check(released == 64 && ledger.size() == 1_984, "卸载满区块没有释放 64 面");
        TrialLedger.Admission reused = ledger.track("overworld", owner, 1, 0, 0, true, 100L);
        check(reused.accepted() && ledger.size() == 1_985, "卸载释放的容量不能复用");

        check(!ledger.readable("overworld", owner, 1, 0, 0, true, 100L), "到期时刻仍可读");
        check(ledger.readable("overworld", owner, 1, 0, 0, true, 99L), "到期前不可读");
        for (int tick = 0; tick < 32; tick++) {
            ledger.reclaim(100L);
        }
        check(ledger.size() == 0, "32 刻后到期索引没有归零，剩余 " + ledger.size());

        ledger.track("overworld", owner, 5, 0, 5, false, 10L);
        check(!ledger.readable("overworld", UUID.randomUUID(), 5, 0, 5, false, 0L), "异主记录被读到");
        check(!ledger.readable("the_nether", owner, 5, 0, 5, false, 0L), "异维度记录被读到");
        check(!ledger.readable("overworld", owner, 5, 1, 5, false, 0L), "异层记录被读到");
        check(!ledger.readable("overworld", owner, 5, 0, 5, true, 0L), "冷热类型被混读");
    }

    private static void checkQuench() {
        TrialLedger ledger = new TrialLedger();
        UUID owner = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID member = UUID.fromString("00000000-0000-0000-0000-000000000003");
        ledger.track("overworld", owner, 8, 2, 8, true, 50L);
        int queries = 0;
        int consumed = 0;
        for (int copy = 0; copy < 8; copy++) {
            TrialLedger.Attempt attempt = ledger.attempt("overworld", owner, member, 7L, "quench",
                    8, 2, 8, true, 7L, false);
            if (attempt.queried()) {
                queries++;
            }
            if (attempt.consumed()) {
                consumed++;
            }
        }
        check(queries == 1 && consumed == 0, "同成员同面同节拍 8 次应只查询 1 次且观察不消耗");

        UUID[] members = new UUID[3];
        int independent = 0;
        for (int index = 0; index < members.length; index++) {
            members[index] = new UUID(0L, 10L + index);
            TrialLedger.Attempt attempt = ledger.attempt("overworld", owner, members[index], 7L, "quench",
                    8, 2, 8, true, 7L, true);
            if (attempt.queried()) {
                independent++;
            }
        }
        check(independent == 3, "三个独立成员没有各自查询一次");
        check(!ledger.readable("overworld", owner, 8, 2, 8, true, 7L), "第一份消耗后热面仍可读");
        TrialLedger.Attempt second = ledger.attempt("overworld", owner, new UUID(0L, 20L), 8L, "quench",
                8, 2, 8, true, 7L, true);
        check(second.queried() && !second.consumed(), "后一份水仍消耗了已经抵消的热面");

        ledger.track("overworld", owner, 4, 2, 4, true, 50L);
        TrialLedger.Attempt foreign = ledger.attempt("overworld", UUID.randomUUID(), new UUID(0L, 21L), 8L,
                "quench", 4, 2, 4, true, 7L, true);
        TrialLedger.Attempt wrongLayer = ledger.attempt("overworld", owner, new UUID(0L, 22L), 8L,
                "quench", 4, 3, 4, true, 7L, true);
        TrialLedger.Attempt expired = ledger.attempt("overworld", owner, new UUID(0L, 23L), 8L,
                "quench", 4, 2, 4, true, 50L, true);
        check(!foreign.consumed() && !wrongLayer.consumed() && !expired.consumed(),
                "异主、异层或过期热面被误消");
        check(ledger.readable("overworld", owner, 4, 2, 4, true, 7L), "误消尝试改掉了原热面");

        TrialLedger capped = new TrialLedger();
        capped.track("overworld", owner, 0, 0, 0, true, 20L);
        int retained = 0;
        for (int face = 0; face < 9; face++) {
            TrialLedger.Attempt attempt = capped.attempt("overworld", owner, member, 3L, "bank",
                    face, 0, 0, true, 3L, false);
            if (!attempt.reason().equals("member")) {
                retained++;
            }
        }
        check(retained == 8, "一个成员同一节拍保留的面超过 8 个");
    }

    private static void checkLifecycle() {
        String closed = WorldObservation.format("OFF", "OFF", 0, Map.of());
        check(Arrays.equals(lines(closed), new String[] {
                "世界联动状态",
                "woodLink 关闭",
                "这一档不取样，也不建立索引",
                "fireLink 关闭",
                "这一档不取样，也不建立索引",
                "活跃面 0",
                "已回收 0",
                "额外尝试 0",
                "限额跳过 0",
                "同源去重 0",
                "有效候选 0",
                "试行成功 0",
                "原因 无"
        }), "关闭样例不可读 " + closed);
        check(!closed.contains(",") && !closed.contains("BlockPos"), "关闭样例带了坐标");

        WorldObservation sample = new WorldObservation();
        for (int count = 0; count < 4; count++) {
            sample.attempt();
        }
        sample.skip("budget");
        sample.skip("duplicate");
        sample.skip("duplicate");
        sample.candidate(9);
        sample.skip("absent");
        sample.observe("bank");
        sample.success();
        sample.reclaim(5);
        String mixed = WorldObservation.format("OBSERVE", "TRIAL", 3, sample.snapshot());
        check(Arrays.equals(lines(mixed), new String[] {
                "世界联动状态",
                "woodLink 观察",
                "这一档只计数，不改变本次结果",
                "fireLink 试行",
                "这一档确认后才改变本次结果",
                "活跃面 3",
                "已回收 5",
                "额外尝试 4",
                "限额跳过 1",
                "同源去重 2",
                "有效候选 9",
                "试行成功 1",
                "原因 没有目标 1 限额 1 去重 2"
        }), "观察和试行样例不可读 " + mixed);
        check(!mixed.contains("observed") && !mixed.contains(","), "样例混入了内部键或坐标");

        String unknown = WorldObservation.format("NOPE", null, -4, null);
        check(unknown.contains("woodLink 关闭") && unknown.contains("fireLink 关闭")
                        && unknown.contains("活跃面 0"),
                "未知档位没有按关闭显示");
        sample.reset();
        check(sample.count("attempt") == 0L && sample.snapshot().isEmpty(), "计数清空后还留着旧值");

        TrialLedger ledger = new TrialLedger();
        UUID owner = UUID.fromString("00000000-0000-0000-0000-000000000040");
        check(ledger.track("overworld", owner, 0, 0, 0, true, 10L).accepted(), "短期记录没有入账");
        check(ledger.track("overworld", owner, 1, 0, 0, false, 40L).accepted(), "长期记录没有入账");
        check(ledger.reclaim(10L) == 1, "到期回收没有先清到期记录");
        check(!ledger.readable("overworld", owner, 0, 0, 0, true, 9L), "已回收的记录仍可读");
        check(ledger.readable("overworld", owner, 1, 0, 0, false, 10L), "未到期的记录被提前清掉");
        check(ledger.reclaim(10L) == 0, "没有新到期时仍回收了记录");
        check(ledger.unloadChunk("overworld", 0, 0) == 1 && ledger.size() == 0, "区块卸载没有清掉剩余索引");
        ledger.track("overworld", owner, 2, 0, 0, true, 80L);
        ledger.clear();
        check(ledger.size() == 0 && ledger.chunkCount("overworld", 0, 0) == 0
                        && !ledger.readable("overworld", owner, 2, 0, 0, true, 0L),
                "清空后索引、区块计数或读取还在");

        int[] first = TrialBudget.grant(9, 3);
        check(Arrays.equals(first, TrialBudget.grant(9, 3)), "同一人数和起点的名额不稳定");
        check(TrialBudget.sum(TrialBudget.grant(9, 4)) == TrialBudget.sum(first), "下一轮名额总额变了");
        check(TrialBudget.grant(0, 5).length == 0, "无人时发出了名额");
    }

    private static void checkReview() {
        check(!TrialLedger.liveSample(false, false, false), "未纳入的记录被当成有效");
        check(!TrialLedger.liveSample(true, true, false), "已消耗的记录仍有效");
        check(!TrialLedger.liveSample(true, false, true), "已过期的记录仍有效");
        check(TrialLedger.liveSample(true, false, false), "有效记录没有被承认");
        check(BankSelector.complete(new boolean[] {true, true, true, true, true, true, true, true, true}),
                "九格都已加载却被当成不完整");
        check(!BankSelector.complete(new boolean[] {true, true, true, true, true, true, true, true, false}),
                "缺一格时仍允许整组选岸");
        check(!BankSelector.complete(null) && !BankSelector.complete(new boolean[8]), "空取样或不足九格仍被接受");
        check("east".equals(BankSelector.select(cells(5))), "正东一格没有转向东岸");
        check("north".equals(BankSelector.select(cells(0, 1, 2))), "完整北缘没有转向北岸");

        check(TrialBudget.gate(false, 4, true) == TrialBudget.Gate.CLOSED, "关闭后仍进入去重");
        check(TrialBudget.gate(true, 0, true) == TrialBudget.Gate.BUDGET, "没有名额时去重盖过了预算");
        check(TrialBudget.gate(true, 3, true) == TrialBudget.Gate.DUPLICATE, "有名额的重复没有去重");
        check(TrialBudget.gate(true, 3, false) == TrialBudget.Gate.QUERY, "有名额的新面没有查询");
        check(!TrialBudget.indexSide("OFF") && !TrialBudget.indexSide(null), "关闭或未知档位仍会建索引");
        check(TrialBudget.indexSide("OBSERVE") && TrialBudget.indexSide("TRIAL"), "观察或试行没有打开对应侧");
        check(TrialBudget.sharedServer(null, false) && TrialBudget.sharedServer(false, null), "未知服务端没有按共享保护");
        check(TrialBudget.sharedServer(true, false) && TrialBudget.sharedServer(false, true), "专用服或已发布世界没有算作共享");
        check(!TrialBudget.sharedServer(false, false), "未发布的单人世界被当成了共享");

        UUID first = UUID.fromString("00000000-0000-0000-0000-000000000071");
        UUID second = UUID.fromString("00000000-0000-0000-0000-000000000072");
        TrialLedger identities = new TrialLedger();
        check(identities.track("overworld", first, 3, 4, 5, true, 40L).accepted(), "第一份热面没有入账");
        check(identities.track("overworld", second, 3, 4, 5, true, 40L).accepted(), "同格另一人的热面没有入账");
        check(identities.track("overworld", first, 3, 4, 5, false, 40L).accepted(), "同格冷面没有单独入账");
        check(identities.size() == 3, "同格不同人或冷热被合成了一条，实际 " + identities.size());
        check(identities.overlap("overworld", 3, 4, 5, true, 0L), "同格两个热面没有算重叠");
        check(!identities.overlap("overworld", 3, 4, 5, false, 0L), "单独冷面被当成重叠");
        long token = identities.version("overworld", first, 3, 4, 5, true);
        check(identities.matches("overworld", first, 3, 4, 5, true, token, 0L), "原版本不能匹配");
        check(identities.track("overworld", first, 3, 4, 5, true, 90L).accepted(), "同身份更新没有成功");
        check(!identities.matches("overworld", first, 3, 4, 5, true, token, 0L), "更新后旧版本仍能消耗");
        check(identities.readable("overworld", second, 3, 4, 5, true, 0L), "更新一个人时清掉了另一个人");
        check(identities.readable("overworld", first, 3, 4, 5, false, 0L), "更新热面时清掉了冷面");
        long refreshed = identities.version("overworld", first, 3, 4, 5, true);
        check(identities.consume("overworld", first, 3, 4, 5, true, refreshed, 0L), "匹配版本没有消耗");
        check(!identities.consume("overworld", first, 3, 4, 5, true, refreshed, 0L), "同一版本被消耗了两次");
        check(!identities.readable("overworld", first, 3, 4, 5, true, 0L), "消耗后热面仍可读");
        check(identities.untrack("overworld", second, 3, 4, 5, true), "另一人的热面没有移除");
        check(!identities.untrack("overworld", second, 3, 4, 5, true), "重复移除又一次成功");
        check(identities.readable("overworld", first, 3, 4, 5, false, 0L), "移除热面时带走了冷面");
        check(identities.retire(true) == 1, "停用热侧没有只清热面");
        check(!identities.readable("overworld", first, 3, 4, 5, true, 0L), "停用后热面仍在");
        check(identities.readable("overworld", first, 3, 4, 5, false, 0L), "停用热侧时清掉了冷面");
        check(identities.retire(false) == 1 && identities.size() == 0, "停用冷侧后仍有索引");

        TrialLedger stale = new TrialLedger();
        stale.track("overworld", first, 8, 1, 8, false, 5L);
        check(stale.readable("overworld", first, 8, 1, 8, false, 4L), "到期前不可读");
        check(!stale.readable("overworld", first, 8, 1, 8, false, 5L), "到期后、回收前仍被读成有效");
        check(stale.size() == 1, "尚未回收时索引被提前删掉");

        TrialLedger global = new TrialLedger();
        int accepted = 0;
        for (int face = 0; face < TrialLedger.SERVER_CAP; face++) {
            if (global.track("overworld", first, face, 0, 0, true, 20L).accepted()) {
                accepted++;
            }
        }
        TrialLedger.Admission nether = global.track("the_nether", first, 0, 0, 0, false, 20L);
        check(accepted == TrialLedger.SERVER_CAP && !nether.accepted() && global.size() == TrialLedger.SERVER_CAP,
                "全维度合计没有停在 2048，接纳 " + accepted + " 下界 " + nether.reason());

        UUID member = UUID.fromString("00000000-0000-0000-0000-000000000073");
        TrialLedger late = new TrialLedger();
        int remaining = 2;
        int queries = 0;
        int duplicates = 0;
        int budgetSkips = 0;
        for (int step = 0; step < 3; step++) {
            TrialBudget.Gate gate = TrialBudget.gate(true, remaining, false);
            if (gate == TrialBudget.Gate.BUDGET) {
                budgetSkips++;
                continue;
            }
            remaining--;
            TrialLedger.Attempt attempt = late.attempt("overworld", first, member, 10L + step, "quench",
                    1, 2, 3, true, 10L + step, false);
            if (attempt.queried()) {
                queries++;
            }
            if ("duplicate".equals(attempt.reason())) {
                duplicates++;
            }
        }
        check(queries == 1 && duplicates == 1 && budgetSkips == 1 && late.activeSeen(20L) == 1,
                "跨 tick 去重或预算顺序不对，查询 " + queries + " 重复 " + duplicates + " 限额 " + budgetSkips);
        TrialLedger.Attempt opened = late.attempt("overworld", first, member, 10L + TrialLedger.SEEN_HOLD,
                "quench", 1, 2, 3, true, 10L + TrialLedger.SEEN_HOLD, false);
        check(opened.queried(), "去重窗口结束后仍把新一次当成重复");

        TrialLedger seen = new TrialLedger();
        for (int face = 0; face < 70; face++) {
            seen.attempt("overworld", first, new UUID(3L, face), 0L, "bank", face, 0, 0, false, 0L, false);
        }
        check(seen.seenSize() == 70, "去重记录数量不对 " + seen.seenSize());
        check(seen.reclaimSeen(TrialLedger.SEEN_HOLD) == 64, "到期去重没有按每刻 64 条回收");
        check(seen.seenSize() == 6 && seen.activeSeen(TrialLedger.SEEN_HOLD) == 0, "一次回收清掉了尚未轮到的去重记录");

        TrialLedger bounded = new TrialLedger();
        int refused = 0;
        for (int face = 0; face < TrialLedger.SEEN_CAP + 3; face++) {
            TrialLedger.Attempt attempt = bounded.attempt("overworld", first, new UUID(4L, face), 0L, "quench",
                    face, 1, 0, true, 0L, false);
            if ("bounded".equals(attempt.reason())) {
                refused++;
            }
        }
        check(bounded.seenSize() == TrialLedger.SEEN_CAP && bounded.activeSeen(0L) == TrialLedger.SEEN_CAP && refused == 3,
                "活跃去重没有停在上限，现存 " + bounded.seenSize() + " 拒绝 " + refused);
    }

    private static void checkPlacement() {
        UUID owner = UUID.fromString("00000000-0000-0000-0000-000000000081");
        UUID other = UUID.fromString("00000000-0000-0000-0000-000000000082");
        boolean[] dry = new boolean[BankSelector.CELLS];

        TrialLedger origin = new TrialLedger();
        check(fillChunk(origin, owner, 20, 5) == TrialLedger.CHUNK_CAP, "非原点区块没有装满 64 面");
        check(origin.saturatedAtBlock("overworld", 20, 5), "方块 (20,5) 没有对上已满区块");
        check(origin.saturated("overworld", 20 >> 4, 5 >> 4), "区块 (1,0) 未满");
        check(!origin.saturated("overworld", 20, 5), "方块坐标被当成了区块坐标");
        check(origin.fallBackBank("overworld", owner, 20, 64, 5, null, dry, 0L), "空取样没有整组回退");
        check(blocked(origin, owner, 20, 64, 5, dry), "非原点满 64 面没有整组回退");
        check(!blocked(origin, owner, 36, 64, 5, dry), "满区块抑制了东邻区块");
        check(!origin.saturatedAtBlock("overworld", 36, 5), "东邻方块被算成已满");

        TrialLedger negative = new TrialLedger();
        check(fillChunk(negative, owner, -20, -5) == TrialLedger.CHUNK_CAP, "负坐标区块没有装满");
        check(negative.saturatedAtBlock("overworld", -20, -5), "方块 (-20,-5) 没有对上已满区块");
        check(negative.saturated("overworld", -20 >> 4, -5 >> 4) && !negative.saturated("overworld", -20, -5),
                "负方块坐标被当成了区块坐标");
        check(blocked(negative, owner, -20, 64, -5, dry), "负坐标满 64 面没有整组回退");
        check(!blocked(negative, owner, -4, 64, -5, dry), "负坐标满区块抑制了邻区块");

        TrialLedger west = new TrialLedger();
        check(fillChunk(west, owner, 0, 0) == TrialLedger.CHUNK_CAP, "正边界西侧没有装满");
        check(west.saturatedAtBlock("overworld", 15, 0) && !west.saturatedAtBlock("overworld", 16, 0),
                "正边界两侧的满缺被混在一起");
        check(blocked(west, owner, 16, 64, 0, dry), "正边界跨区块没有整组回退");
        check(!blocked(west, owner, 24, 64, 0, dry), "正边界西侧满面抑制了东侧");

        TrialLedger east = new TrialLedger();
        check(fillChunk(east, owner, 16, 0) == TrialLedger.CHUNK_CAP, "正边界东侧没有装满");
        check(east.saturatedAtBlock("overworld", 16, 0) && !east.saturatedAtBlock("overworld", 15, 0),
                "东侧满面把西侧也算满");
        check(blocked(east, owner, 16, 64, 0, dry), "正边界东侧满面没有整组回退");
        check(!blocked(east, owner, 8, 64, 0, dry), "正边界东侧满面抑制了西侧");

        TrialLedger negativeEdge = new TrialLedger();
        check(fillChunk(negativeEdge, owner, -1, 0) == TrialLedger.CHUNK_CAP, "负边界西侧没有装满");
        check(negativeEdge.saturatedAtBlock("overworld", -1, 0) && !negativeEdge.saturatedAtBlock("overworld", 0, 0),
                "负边界两侧的满缺被混在一起");
        check(blocked(negativeEdge, owner, 0, 64, 0, dry), "负边界跨区块没有整组回退");
        check(!blocked(negativeEdge, owner, 8, 64, 0, dry), "负边界西侧满面抑制了东侧");

        TrialLedger negativeEast = new TrialLedger();
        check(fillChunk(negativeEast, owner, 0, 0) == TrialLedger.CHUNK_CAP, "负边界东侧没有装满");
        check(blocked(negativeEast, owner, 0, 64, 0, dry), "零点边界东侧满面没有整组回退");
        check(!blocked(negativeEast, owner, -8, 64, 0, dry), "零点边界东侧满面抑制了西侧");

        TrialLedger recovered = new TrialLedger();
        check(fillChunk(recovered, owner, 20, 5) == TrialLedger.CHUNK_CAP, "漏收用例没有先装满");
        TrialLedger.Admission missed = recovered.track("overworld", owner, 20, 64, 4, false, 800L);
        check(!missed.accepted() && "chunk".equals(missed.reason()), "满区块仍收下了浅洼，原因 " + missed.reason());
        check(recovered.omitted("overworld", owner, 20, 64, 4, false), "漏收的浅洼没有留下");
        check(recovered.untrack("overworld", owner, chunkOrigin(20), 0, chunkOrigin(5), false),
                "满区块没有腾出一格");
        check(recovered.chunkCount("overworld", 20 >> 4, 5 >> 4) == TrialLedger.CHUNK_CAP - 1,
                "腾出后区块计数不对 " + recovered.chunkCount("overworld", 1, 0));
        check(!recovered.saturatedAtBlock("overworld", 20, 5), "腾出一格后仍把区块当成已满");
        boolean[] world = new boolean[BankSelector.CELLS];
        world[1] = true;
        boolean[] actual = new boolean[BankSelector.CELLS];
        check(recovered.fallBackBank("overworld", owner, 20, 64, 5, world, actual, 0L),
                "容量恢复后把漏收浅洼当成了可靠干格");
        check(!actual[1], "漏收浅洼被提前算进九格");
        check(!blocked(recovered, owner, 18, 64, 12, dry), "同一区块里不含漏收格的九格被一起判废");
        check(!blocked(recovered, other, 20, 64, 5, dry), "别人的干九格被这份漏收带偏");
        boolean[] otherWet = new boolean[BankSelector.CELLS];
        otherWet[1] = true;
        check(recovered.fallBackBank("overworld", other, 20, 64, 5, otherWet, new boolean[BankSelector.CELLS], 0L),
                "别人自己的真实浅洼没有索引时被当成干岸");
        check(recovered.track("overworld", owner, 20, 64, 4, false, 800L).accepted(), "容量恢复后没有补上浅洼");
        boolean[] restored = new boolean[BankSelector.CELLS];
        check(recovered.fallBackBank("overworld", owner, 20, 64, 5, world, restored, 0L) && restored[1],
                "补记后区块再次满 64 面却没有整组回退");
        check(recovered.untrack("overworld", owner, chunkOrigin(20), 1, chunkOrigin(5), false),
                "补记后没有再腾出一格");
        boolean[] open = new boolean[BankSelector.CELLS];
        check(!recovered.fallBackBank("overworld", owner, 20, 64, 5, world, open, 0L)
                        && open[1] && "north".equals(BankSelector.select(open)),
                "容量恢复且浅洼已补记后北岸被判偏了");

        TrialLedger server = new TrialLedger();
        int accepted = 0;
        for (int face = 0; face < TrialLedger.SERVER_CAP; face++) {
            if (server.track("overworld", owner, face, 0, 3, true, 50L).accepted()) {
                accepted++;
            }
        }
        TrialLedger.Admission serverMiss = server.track("overworld", owner, 3, 64, 4, false, 50L);
        check(accepted == TrialLedger.SERVER_CAP && !serverMiss.accepted() && "server".equals(serverMiss.reason()),
                "全服满额时浅洼没有按全服上限拒绝");
        check(server.untrack("overworld", owner, 0, 0, 3, true), "全服满额没有腾出一格");
        check(!server.saturatedAtBlock("overworld", 3, 4), "腾出一格后全服仍算满");
        boolean[] serverWorld = new boolean[BankSelector.CELLS];
        serverWorld[1] = true;
        boolean[] serverActual = new boolean[BankSelector.CELLS];
        check(server.fallBackBank("overworld", owner, 3, 64, 5, serverWorld, serverActual, 0L) && !serverActual[1],
                "全服容量恢复后漏收浅洼使九格失真");
        check(!blocked(server, owner, 40, 64, 40, dry), "全服漏收抑制了没有该格的区块");
    }

    private static void checkHandoff() {
        UUID owner = UUID.fromString("00000000-0000-0000-0000-000000000091");
        TrialLedger ledger = new TrialLedger();
        TrialLedger.ModeHandoff handoff = new TrialLedger.ModeHandoff();
        TrialLedger.ModeHandoff.Modes modes = new TrialLedger.ModeHandoff.Modes();
        TrialLedger.ModeHandoff.apply(ledger, modes, "TRIAL", "TRIAL");
        check(ledger.track("overworld", owner, 4, 2, 4, false, 40L).accepted(), "快速重载用例的冷面没有入账");
        check(ledger.track("overworld", owner, 6, 2, 6, true, 40L).accepted(), "快速重载用例的热面没有入账");
        int[] seenByWatcher = {-1};
        Thread watcher = new Thread(() -> {
            handoff.publish("OFF", "OFF", false);
            handoff.publish("TRIAL", "TRIAL", false);
            seenByWatcher[0] = ledger.size();
        });
        watcher.start();
        try {
            watcher.join();
        } catch (InterruptedException failure) {
            check(false, "配置线程没有跑完");
            Thread.currentThread().interrupt();
        }
        check(seenByWatcher[0] == 2 && handoff.pending() == 2 && ledger.size() == 2,
                "配置线程提前改了账本，待消费 " + handoff.pending() + " 见到 " + seenByWatcher[0]);
        int[] resets = {0};
        check(handoff.consume(ledger, modes, () -> resets[0]++) == 2, "快速关开没有按两次消费");
        check(resets[0] == 0 && ledger.size() == 0 && modes.known()
                        && "TRIAL".equals(modes.wood()) && "TRIAL".equals(modes.fire()),
                "快速关开后旧索引还在，或档位没有回到试行");
        check(ledger.track("overworld", owner, 8, 2, 8, false, 40L).accepted(), "消费后没有接下新冷面");
        check(handoff.consume(ledger, modes, () -> resets[0]++) == 0 && ledger.size() == 1 && resets[0] == 0,
                "重复消费清掉了新索引");

        TrialLedger sided = new TrialLedger();
        TrialLedger.ModeHandoff sideHandoff = new TrialLedger.ModeHandoff();
        TrialLedger.ModeHandoff.Modes sideModes = new TrialLedger.ModeHandoff.Modes();
        TrialLedger.ModeHandoff.apply(sided, sideModes, "TRIAL", "TRIAL");
        sided.track("overworld", owner, 4, 2, 4, false, 40L);
        sided.track("overworld", owner, 6, 2, 6, true, 40L);
        sideHandoff.publish("OFF", "TRIAL", false);
        sideHandoff.consume(sided, sideModes, () -> {
        });
        check(!sided.readable("overworld", owner, 4, 2, 4, false, 0L), "单独关闭水侧后冷面还在");
        check(sided.readable("overworld", owner, 6, 2, 6, true, 0L), "单独关闭水侧时清掉了热面");
        check("OFF".equals(sideModes.wood()) && "TRIAL".equals(sideModes.fire()), "单边关闭后档位不对");

        TrialLedger unchanged = new TrialLedger();
        TrialLedger.ModeHandoff.Modes steady = new TrialLedger.ModeHandoff.Modes();
        TrialLedger.ModeHandoff.apply(unchanged, steady, "TRIAL", "OBSERVE");
        unchanged.track("overworld", owner, 4, 2, 4, false, 40L);
        TrialLedger.ModeHandoff same = new TrialLedger.ModeHandoff();
        same.publish("TRIAL", "OBSERVE", false);
        same.consume(unchanged, steady, () -> {
        });
        check(unchanged.readable("overworld", owner, 4, 2, 4, false, 0L), "同档重载清掉了仍有效的冷面");
        same.publish("OBSERVE", "OBSERVE", false);
        same.consume(unchanged, steady, () -> {
        });
        check(!unchanged.readable("overworld", owner, 4, 2, 4, false, 0L), "水侧换档没有清掉旧冷面");

        TrialLedger stale = new TrialLedger();
        TrialLedger.ModeHandoff off = new TrialLedger.ModeHandoff();
        TrialLedger.ModeHandoff.Modes offModes = new TrialLedger.ModeHandoff.Modes();
        TrialLedger.ModeHandoff.apply(stale, offModes, "OFF", "OFF");
        stale.track("overworld", owner, 4, 2, 4, false, 40L);
        stale.track("overworld", owner, 6, 2, 6, true, 40L);
        off.publish("OFF", "OFF", false);
        check(stale.size() == 2, "双关重载在消费前就清了旧账");
        off.consume(stale, offModes, () -> {
        });
        check(stale.size() == 0 && "OFF".equals(offModes.wood()) && "OFF".equals(offModes.fire()),
                "双 OFF 重载没有清掉旧账");

        TrialLedger unloaded = new TrialLedger();
        TrialLedger.ModeHandoff stopping = new TrialLedger.ModeHandoff();
        TrialLedger.ModeHandoff.Modes stopped = new TrialLedger.ModeHandoff.Modes();
        TrialLedger.ModeHandoff.apply(unloaded, stopped, "TRIAL", "TRIAL");
        unloaded.track("overworld", owner, 4, 2, 4, false, 40L);
        stopping.publish("OFF", "OFF", true);
        check(unloaded.size() == 1 && stopping.pending() == 1, "卸载事件直接清了账本");
        int[] unloadResets = {0};
        check(stopping.consume(unloaded, stopped, () -> unloadResets[0]++) == 1, "卸载没有被主线程消费");
        check(unloadResets[0] == 1 && unloaded.size() == 0 && stopped.known()
                        && "OFF".equals(stopped.wood()) && "OFF".equals(stopped.fire()),
                "配置卸载没有复位并清掉索引");
        check(stopping.consume(unloaded, stopped, () -> unloadResets[0]++) == 0 && unloadResets[0] == 1,
                "重复消费卸载又执行了一次");
    }

    private static int fillChunk(TrialLedger ledger, UUID owner, int blockX, int blockZ) {
        int x = chunkOrigin(blockX);
        int z = chunkOrigin(blockZ);
        int accepted = 0;
        for (int y = 0; y < TrialLedger.CHUNK_CAP; y++) {
            if (ledger.track("overworld", owner, x, y, z, false, 800L).accepted()) {
                accepted++;
            }
        }
        return accepted;
    }

    private static boolean blocked(TrialLedger ledger, UUID owner, int x, int y, int z, boolean[] world) {
        return ledger.fallBackBank("overworld", owner, x, y, z, world, new boolean[BankSelector.CELLS], 0L);
    }

    private static void checkExpiry() {
        UUID owner = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
        UUID other = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
        boolean[] dry = new boolean[BankSelector.CELLS];

        TrialLedger held = new TrialLedger();
        held.openTick();
        check(fillUntil(held, "overworld", owner, 0, 0, 100L) == TrialLedger.CHUNK_CAP, "未到期满区块没有装满");
        TrialLedger.Admission early = held.track("overworld", owner, 1, 0, 1, false, 100L, 0L);
        check(!early.accepted() && "chunk".equals(early.reason()) && held.reclaimLeft() == TrialLedger.RECLAIM_PER_TICK,
                "未到期的满区块消掉了本刻回收额度");

        TrialLedger room = new TrialLedger();
        room.openTick();
        check(fillUntil(room, "overworld", owner, 0, 0, 10L) == TrialLedger.CHUNK_CAP, "同刻失效面没有装满");
        TrialLedger.Admission freed = room.track("overworld", owner, 2, 0, 2, false, 80L, 10L);
        check(freed.accepted() && room.size() == 1 && room.reclaimLeft() == 0,
                "满额且同刻失效时没有用剩余额度腾出空位");
        check(fillUntil(room, "overworld", owner, 32, 0, 10L) == TrialLedger.CHUNK_CAP, "额度用完后没有装满邻区");
        TrialLedger.Admission stuck = room.track("overworld", owner, 34, 0, 2, false, 70L, 10L);
        check(!stuck.accepted() && "chunk".equals(stuck.reason()) && room.reclaimLeft() == 0,
                "本刻额度耗尽后又被 track 补满了");
        check(room.omitted("overworld", owner, 34, 0, 2, false, 10L), "额度耗尽后没有保守地记下漏收");
        check(!room.omitted("overworld", owner, 34, 0, 2, false, 70L), "漏收过了浅洼截止仍然有效");
        check(!room.omitted("the_nether", owner, 34, 0, 2, false, 10L), "主世界漏收带到了下界");
        room.track("overworld", owner, 35, 0, 2, false, 70L, 10L);
        check(room.reclaimLeft() == 0, "同一刻的后续 track 重置了回收额度");

        TrialLedger shared = new TrialLedger();
        check(fillUntil(shared, "overworld", owner, 0, 0, 5L) == 64, "跨维度主世界失效面不足 64");
        check(fillUntil(shared, "the_nether", owner, 0, 0, 5L) == 64, "跨维度下界失效面不足 64");
        shared.openTick();
        check(shared.reclaimBudgeted("overworld", 5L) == 64 && shared.reclaimBudgeted("the_nether", 5L) == 0
                        && shared.reclaimLeft() == 0,
                "同一刻跨维度回收超过了 64");
        shared.openTick();
        check(shared.reclaimBudgeted("the_nether", 5L) == 64 && shared.reclaimLeft() == 0,
                "下一刻没有继续回收下界的失效面");

        TrialLedger server = new TrialLedger();
        int accepted = 0;
        for (int face = 0; face < TrialLedger.SERVER_CAP; face++) {
            if (server.track("overworld", owner, face, 0, 1, true, 12L).accepted()) {
                accepted++;
            }
        }
        server.openTick();
        TrialLedger.Admission tooSoon = server.track("the_nether", owner, 0, 0, 0, false, 90L, 0L);
        check(accepted == TrialLedger.SERVER_CAP && !tooSoon.accepted() && "server".equals(tooSoon.reason())
                        && server.reclaimLeft() == TrialLedger.RECLAIM_PER_TICK,
                "未到期的全服满额被提前回收");
        TrialLedger.Admission reused = server.track("the_nether", owner, 0, 0, 0, false, 90L, 12L);
        check(reused.accepted() && server.size() == TrialLedger.SERVER_CAP - 63 && server.reclaimLeft() == 0,
                "全服满额同刻失效后没有按剩余 64 条腾位，现余 " + server.size());
        int refilled = 0;
        for (int face = 0; face < 63; face++) {
            if (server.track("the_end", owner, face, 1, 1, false, 500L).accepted()) {
                refilled++;
            }
        }
        TrialLedger.Admission capped = server.track("the_end", owner, 3, 1, 3, false, 30L, 12L);
        check(refilled == 63 && server.size() == TrialLedger.SERVER_CAP && !capped.accepted()
                        && "server".equals(capped.reason()) && server.reclaimLeft() == 0,
                "额度耗尽后全服仍接收了新面");
        check(server.omitted("the_end", owner, 3, 1, 3, false, 29L), "全服漏收在截止前失效");
        check(!server.omitted("the_end", owner, 3, 1, 3, false, 30L), "全服漏收过了截止仍然占着判断");
        check(!server.omitted("overworld", owner, 3, 1, 3, false, 29L), "末地漏收带到了主世界");

        TrialLedger area = new TrialLedger();
        check(fillUntil(area, "overworld", owner, 0, 0, 800L) == TrialLedger.CHUNK_CAP, "同区恢复用例没有装满");
        TrialLedger.Admission missed = area.track("overworld", owner, 0, 80, 1, false, 15L);
        check(!missed.accepted() && area.omitted("overworld", owner, 0, 80, 1, false, 14L), "浅洼截止前没有算漏收");
        check(area.untrack("overworld", owner, 0, 0, 0, false), "同区没有腾出一格");
        boolean[] world = new boolean[BankSelector.CELLS];
        world[1] = true;
        boolean[] actual = new boolean[BankSelector.CELLS];
        check(area.fallBackBank("overworld", owner, 0, 80, 2, world, actual, 14L) && !actual[1],
                "截止前把漏收浅洼当成了可靠干格");
        boolean[] later = new boolean[BankSelector.CELLS];
        check(area.fallBackBank("overworld", owner, 0, 80, 2, world, later, 15L) && !later[1]
                        && area.omissionCount() == 1,
                "浅洼仍在但索引已到截止时，被当成了可靠干岸");
        check(!area.fallBackBank("overworld", owner, 0, 80, 2, dry, new boolean[BankSelector.CELLS], 15L),
                "浅洼截止后干取样仍被判成不可靠");
        check(!area.fallBackBank("overworld", owner, 36, 80, 2, dry, new boolean[BankSelector.CELLS], 14L),
                "同一漏收抑制了别的区块");
        check(!area.omitted("the_nether", owner, 0, 80, 1, false, 14L), "同坐标的另一维度也被算漏收");
        check(!area.omitted("overworld", other, 0, 80, 1, false, 14L), "别人被这份漏收带上");
        area.openTick();
        check(area.reclaimOmissionsBudgeted("overworld", 15L) == 1 && area.omissionCount() == 0
                        && area.size() == TrialLedger.CHUNK_CAP - 1,
                "到期漏收没有按额度收掉");

        TrialLedger blind = new TrialLedger();
        check(fillUntil(blind, "overworld", owner, 0, 0, 500L) == TrialLedger.CHUNK_CAP, "盲区用例没有先装满");
        int stored = 0;
        for (int y = 0; y < TrialLedger.CHUNK_CAP; y++) {
            if (!blind.track("overworld", owner, 1, y, 0, false, 20L).accepted()) {
                stored++;
            }
        }
        TrialLedger.Admission overflow = blind.track("overworld", owner, 2, 0, 0, false, 80L);
        check(stored == TrialLedger.CHUNK_CAP && !overflow.accepted() && blind.omissionCount() == 0
                        && blind.blindCount() == 1 && blind.omissionMarks() == 1,
                "超过 64 条漏收没有合并成一条盲区，计数 "
                        + blind.omissionCount() + "/" + blind.blindCount());
        check(blind.omitted("overworld", owner, 3, 0, 0, false, 79L), "盲区在最晚截止前没有覆盖未单独记下的格");
        check(!blind.omitted("overworld", owner, 3, 0, 0, false, 80L), "盲区过了最晚截止仍然有效");
        check(!blind.omitted("overworld", other, 3, 0, 0, false, 79L), "盲区带上了别人");
        check(!blind.omitted("overworld", owner, 3, 0, 0, true, 79L), "冷面盲区带上了热面");
        check(!blind.omitted("overworld", owner, 16, 0, 0, false, 79L), "盲区带上了邻区");
        check(!blind.omitted("the_nether", owner, 3, 0, 0, false, 79L), "盲区带上了另一维度");
        check(!blind.track("overworld", owner, 4, 0, 0, true, 60L).accepted(), "热面漏收被收下了");
        check(blind.omitted("overworld", owner, 4, 0, 0, true, 0L), "热面漏收没有留下");
        check(!blind.omitted("overworld", owner, 5, 0, 0, true, 0L), "一条热面漏收让整个热侧变盲");
        check(blind.retire(false) >= TrialLedger.CHUNK_CAP, "停用冷侧没有退出");
        check(blind.blindCount() == 0 && !blind.omitted("overworld", owner, 3, 0, 0, false, 0L),
                "停用冷侧后盲区还在");
        check(blind.omitted("overworld", owner, 4, 0, 0, true, 0L) && blind.omissionCount() == 1,
                "停用冷侧时清掉了热面漏收");

        TrialLedger unload = new TrialLedger();
        check(fillUntil(unload, "overworld", owner, 0, 0, 400L) == 64, "卸载用例的第一区没有满");
        check(fillUntil(unload, "overworld", owner, 32, 0, 400L) == 64, "卸载用例的第二区没有满");
        check(fillUntil(unload, "the_nether", owner, 0, 0, 400L) == 64, "卸载用例的下界没有满");
        unload.track("overworld", owner, 1, 0, 0, false, 50L);
        unload.track("overworld", owner, 33, 0, 0, false, 50L);
        unload.track("the_nether", owner, 1, 0, 0, false, 50L);
        check(unload.unloadChunk("overworld", 0, 0) == 64, "卸载区块没有清掉区内面");
        check(!unload.omitted("overworld", owner, 1, 0, 0, false, 0L), "卸载区块后漏收还在");
        check(unload.omitted("overworld", owner, 33, 0, 0, false, 0L), "卸载一个区块时清掉了邻区");
        check(unload.unloadDimension("overworld") == 64, "卸载维度没有清掉剩余面");
        check(!unload.omitted("overworld", owner, 33, 0, 0, false, 0L), "卸载维度后主世界漏收还在");
        check(unload.omitted("the_nether", owner, 1, 0, 0, false, 0L), "卸载主世界时清掉了下界");

        TrialLedger metadata = new TrialLedger();
        int base = 0;
        for (int face = 0; face < TrialLedger.SERVER_CAP; face++) {
            if (metadata.track("overworld", owner, face, 2, 2, false, 100L).accepted()) {
                base++;
            }
        }
        int misses = 0;
        for (int face = 0; face < 70; face++) {
            if (!metadata.track("overworld", owner, face * 16, 3, 3, false, 4L).accepted()) {
                misses++;
            }
        }
        check(!metadata.track("the_nether", owner, 0, 3, 3, false, 4L).accepted(), "下界的元数据样例被收下了");
        check(base == TrialLedger.SERVER_CAP && misses == 70 && metadata.omissionCount() == 71,
                "到期元数据没有留下，实际 " + metadata.omissionCount());
        check(!metadata.omitted("overworld", owner, 0, 3, 3, false, 4L) && metadata.omissionCount() == 71,
                "截止刻的判断还要等元数据删掉");
        metadata.openTick();
        check(metadata.reclaimOmissionsBudgeted("overworld", 4L) == 64 && metadata.omissionCount() == 7,
                "一刻把超过 64 条的到期元数据一次清完");
        check(metadata.reclaimOmissionsBudgeted("overworld", 4L) == 0 && metadata.omitted("the_nether", owner, 0, 3, 3, false, 3L),
                "同一刻又给元数据回收补了一份额度，或下界被一并删掉");
        metadata.openTick();
        check(metadata.reclaimOmissionsBudgeted("overworld", 4L) == 6, "下一刻没有收完主世界剩余元数据");
        check(metadata.reclaimOmissionsBudgeted("the_nether", 4L) == 1 && metadata.omissionCount() == 0 && metadata.blindCount() == 0,
                "跨维度的到期元数据没有收完");
    }

    private static void checkRound5() {
        check(!TrialLedger.logicalServerFirst(false) && TrialLedger.logicalServerFirst(true),
                "客户端事件被当成了可以移交账本");
        check(!TrialLedger.retirementLookup(false, false), "双关时仍要查找单系退出");
        check(TrialLedger.retirementLookup(true, false) && TrialLedger.retirementLookup(false, true),
                "仍有一侧打开时不能跳过精确移除");
        String reactions = source("src/main/java/com/bslx/XueXiMod/worldinteraction/WorldReactions.java");
        for (String method : new String[] {"onLogout", "onDimension", "onChunkUnload", "onLevelUnload", "onTags"}) {
            String body = methodBody(reactions, method);
            int gate = body.indexOf("logicalServerFirst");
            int sync = body.indexOf("syncModes");
            check(gate >= 0 && sync > gate, method + " 在确认逻辑服务器之前就移交了账本");
        }
        String load = methodBody(source("src/main/java/com/bslx/XueXiMod/worldinteraction/WorldRules.java"), "onLoad");
        check(load.contains("publishConfig") && !load.contains("syncModes") && !load.contains("dropForReload"),
                "配置重载仍直接改账本");
        UUID owner = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
        UUID other = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
        TrialLedger shore = new TrialLedger();
        boolean[] both = new boolean[BankSelector.CELLS];
        both[1] = true;
        both[3] = true;
        boolean[] actual = new boolean[BankSelector.CELLS];
        check(shore.fallBackBank("overworld", owner, 0, 64, 0, both, actual, 0L) && !actual[1],
                "没有索引的真实浅洼被当成了干岸");
        check(shore.track("overworld", owner, -1, 64, 0, false, 100L).accepted(), "西侧浅洼没有入账");
        check(shore.fallBackBank("overworld", owner, 0, 64, 0, both, new boolean[BankSelector.CELLS], 0L),
                "只有西侧入账时，北侧真实浅洼仍被用来选岸");
        check(shore.track("overworld", owner, 0, 64, -1, false, 100L).accepted(), "北侧浅洼没有补进索引");
        boolean[] northOnly = new boolean[BankSelector.CELLS];
        northOnly[1] = true;
        boolean[] restored = new boolean[BankSelector.CELLS];
        check(!shore.fallBackBank("overworld", owner, 0, 64, 0, northOnly, restored, 0L)
                        && restored[1] && "north".equals(BankSelector.select(restored)),
                "索引和真实浅洼一致时没有选北岸");
        check(shore.retire(false) == 2, "关掉水侧没有退出冷面");
        check(shore.fallBackBank("overworld", owner, 0, 64, 0, northOnly, new boolean[BankSelector.CELLS], 0L),
                "换档后真实浅洼失去索引，整组却继续选岸");
        shore.track("overworld", owner, 0, 64, -1, false, 100L);
        shore.retireOwner(owner);
        check(shore.fallBackBank("overworld", owner, 0, 64, 0, northOnly, new boolean[BankSelector.CELLS], 0L),
                "退出后真实浅洼失去索引，整组却继续选岸");
        TrialLedger cap = new TrialLedger();
        int faces = 0;
        for (int chunk = 0; chunk < TrialLedger.SERVER_CAP / TrialLedger.CHUNK_CAP; chunk++) {
            for (int y = 0; y < TrialLedger.CHUNK_CAP; y++) {
                if (cap.track("overworld", owner, chunk * 16, y, 0, true, 500L).accepted()) {
                    faces++;
                }
            }
        }
        int admittedMisses = 0;
        for (int index = 0; index < TrialLedger.SERVER_CAP; index++) {
            String dimension = index == 50 ? "the_nether" : "overworld";
            if (cap.track(dimension, owner, (100 + index) * 16, 1, 1, false, 40L).accepted()) {
                admittedMisses++;
            }
        }
        check(faces == TrialLedger.SERVER_CAP && admittedMisses == 0 && cap.size() == TrialLedger.SERVER_CAP
                        && cap.omissionMarks() == TrialLedger.SERVER_CAP && cap.reclaimLeft() == 0,
                "漏收没有停在全服 2048，或活动面被换掉，接纳 " + admittedMisses
                        + " 标记 " + cap.omissionMarks() + " 活动 " + cap.size());
        TrialLedger.Admission extra = cap.track("overworld", other, -32, 1, 1, false, 70L);
        check(!extra.accepted() && cap.omissionMarks() == TrialLedger.SERVER_CAP && cap.reclaimLeft() == 0
                        && cap.size() == TrialLedger.SERVER_CAP,
                "超出全服漏收上限后仍继续堆积，或本刻额度被重置");
        check(cap.unloadChunk("overworld", 100, 0) == 0 && cap.size() == TrialLedger.SERVER_CAP,
                "卸下漏收区块时清掉了活动面");
        check(!cap.omitted("overworld", owner, 100 * 16, 1, 1, false, 0L), "卸区块后该区漏收还在");
        check(cap.omitted("overworld", owner, 101 * 16, 1, 1, false, 0L), "卸一个区块时清掉了邻区漏收");
        check(cap.omitted("the_nether", owner, 150 * 16, 1, 1, false, 0L), "卸主世界区块时清掉了下界漏收");
        check(cap.omissionMarks() == TrialLedger.SERVER_CAP - 1, "卸一个区块没有只减一条漏收");
        for (int chunk = 0; chunk < TrialLedger.SERVER_CAP / TrialLedger.CHUNK_CAP; chunk++) {
            for (int y = 0; y < TrialLedger.CHUNK_CAP; y++) {
                cap.untrack("overworld", owner, chunk * 16, y, 0, true);
            }
        }
        check(cap.size() == 0 && cap.omissionMarks() == TrialLedger.SERVER_CAP - 1, "退出活动面时带走了漏收");
        boolean[] dry = new boolean[BankSelector.CELLS];
        check(cap.fallBackBank("overworld", other, -32, 1, 1, dry, new boolean[BankSelector.CELLS], 0L),
                "记不下的漏收过期前，干取样被当成可靠");
        check(cap.omissionOverflow(69L) && !cap.omissionOverflow(70L), "记不下的漏收没有按自身截止失效");
        check(!cap.fallBackBank("overworld", other, -32, 1, 1, dry, new boolean[BankSelector.CELLS], 70L),
                "溢出截止后仍把干取样判成不可靠");
    }

    private static String source(String path) {
        try {
            return Files.readString(Path.of(path));
        } catch (Exception failure) {
            check(false, "读不到 " + path);
            return "";
        }
    }

    private static String methodBody(String source, String name) {
        int start = source.indexOf("void " + name + "(");
        if (start < 0) {
            return "";
        }
        String publicHeader = Character.toString((char) 10) + "    public static ";
        String privateHeader = Character.toString((char) 10) + "    private static ";
        int nextPublic = source.indexOf(publicHeader, start + 1);
        int nextPrivate = source.indexOf(privateHeader, start + 1);
        int end = nextPublic < 0 ? nextPrivate : nextPrivate < 0 ? nextPublic : Math.min(nextPublic, nextPrivate);
        if (end < 0) {
            end = source.length();
        }
        return source.substring(start, end);
    }

    private static void checkAdmission() {
        String shore = BankSelector.select(cells(0, 1, 2));
        check("north".equals(shore), "多格北缘没有合成一条岸");
        int[] calls = {0};
        java.util.function.Function<String, String> validate = direction -> {
            calls[0]++;
            return "north".equals(direction) ? direction : null;
        };
        String placed = shore == null ? null : validate.apply(shore);
        check(calls[0] == 1 && shore != null && shore.equals(placed), "唯一岸向没有只校验一次");
        WorldObservation.Effect trial = WorldObservation.bankEffect(true, shore != null, placed != null);
        WorldObservation.Effect observe = WorldObservation.bankEffect(false, true, true);
        WorldObservation.Effect blocked = WorldObservation.bankEffect(true, true, false);
        WorldObservation.Effect plain = WorldObservation.bankEffect(true, BankSelector.select(cells(1, 7)) != null, true);
        check(trial.candidate() && trial.success() && trial.adopt() && trial.skip() == null, "试行合格岸没有采用");
        check(observe.candidate() && !observe.success() && !observe.adopt(), "观察档改了结果或计了成功");
        check(!blocked.candidate() && !blocked.success() && "blocked".equals(blocked.skip()), "三格被挡仍算候选");
        check(!plain.candidate() && "noshore".equals(plain.skip()), "没有岸仍算候选");
        WorldObservation stats = new WorldObservation();
        stats.record(trial, "bank");
        stats.record(observe, "bank");
        stats.record(blocked, "bank");
        stats.record(plain, "bank");
        check(stats.count("candidate") == 2L && stats.count("success") == 1L && stats.count("observed.bank") == 1L,
                "多格一岸被按湿格数计候选，或观察计了成功");
        WorldObservation.Effect cold = WorldObservation.quenchEffect(true, false, true);
        WorldObservation.Effect failed = WorldObservation.quenchEffect(true, true, false);
        WorldObservation.Effect cooled = WorldObservation.quenchEffect(true, true, true);
        WorldObservation.Effect watched = WorldObservation.quenchEffect(false, true, true);
        check(!cold.candidate() && "uncoolable".equals(cold.skip()) && !cold.adopt(), "不能熄灭仍算候选或要求消耗");
        check(failed.candidate() && !failed.success() && "unconfirmed".equals(failed.skip()), "熄灭失败被当成成功");
        check(cooled.candidate() && cooled.success() && cooled.adopt(), "真实熄灭没有成功");
        check(watched.candidate() && !watched.success() && !watched.adopt(), "观察档要求了消耗");
        stats.record(cold, "quench");
        stats.record(failed, "quench");
        stats.record(cooled, "quench");
        stats.record(watched, "quench");
        check(stats.count("candidate") == 5L && stats.count("success") == 2L && stats.count("quench.consumed") == 1L,
                "候选或成功次数不对 " + stats.count("candidate") + "/" + stats.count("success"));
        String text = WorldObservation.format("OBSERVE", "TRIAL", 0, stats.snapshot());
        check(text.contains("有效候选 5") && text.contains("试行成功 2")
                        && text.contains("布设被挡 1") && text.contains("没有岸 1")
                        && text.contains("不能熄灭 1") && text.contains("没有确认消耗 1")
                        && !text.contains("observed") && !text.contains(","),
                "状态没有写出有效候选、成功和跳过原因 " + text);
        String reactions = source("src/main/java/com/bslx/XueXiMod/worldinteraction/WorldReactions.java");
        check(reactions.contains("public static <T> T chooseBank(") && reactions.contains("bankEffect(")
                        && reactions.contains("quenchEffect(") && reactions.contains("validate.apply(direction)"),
                "生产选岸或熄灭没有走统一计数");
        int ask = reactions.indexOf("WorldHeat.canCool(");
        int cool = reactions.indexOf("WorldHeat.cool(");
        check(ask >= 0 && cool > ask && reactions.indexOf("WorldHeat.cool(", cool + 1) < 0,
                "熄灭没有先做只读预检，或消耗了一次以上");
    }

    private static void checkDetached() {
        UUID owner = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
        UUID ground = UUID.fromString("00000000-0000-0000-0000-0000000000c2");
        UUID kept = UUID.fromString("00000000-0000-0000-0000-0000000000c3");
        UUID stranger = UUID.fromString("00000000-0000-0000-0000-0000000000c4");
        TrialLedger ledger = new TrialLedger();
        for (int chunk = 0; chunk < 31; chunk++) {
            check(fillUntil(ledger, "overworld", ground, chunk * 16, 0, 100000L) == TrialLedger.CHUNK_CAP,
                    "满额漏收用例的区块没有装满 " + chunk);
        }
        check("chunk".equals(ledger.track("overworld", owner, 1, 4, 1, false, 50L).reason()),
                "目标组的到期漏收没有因区块已满而留下");
        for (int index = 0; index < TrialLedger.SERVER_CAP - 1; index++) {
            int chunk = (index % 30) + 1;
            UUID who = index == 0 ? kept : new UUID(8L, index);
            TrialLedger.Admission admission = ledger.track("overworld", who, chunk * 16 + 1, 1, 1, false, 100000L);
            check(!admission.accepted() && "chunk".equals(admission.reason()),
                    "长期漏收没有被拒绝 " + admission.reason());
        }
        check(ledger.omissionMarks() == TrialLedger.SERVER_CAP && ledger.omissionCount() == TrialLedger.SERVER_CAP
                        && ledger.blindCount() == 0,
                "满额前的漏收计数不对 " + ledger.omissionMarks() + "/" + ledger.omissionCount());
        ledger.openTick();
        TrialLedger.Admission held = ledger.track("overworld", stranger, 3, 3, 3, false, 40L, 1L);
        check(!held.accepted() && !ledger.omitted("overworld", stranger, 3, 3, 3, false, 1L)
                        && ledger.omitted("overworld", owner, 1, 4, 1, false, 1L)
                        && ledger.omitted("overworld", kept, 17, 1, 1, false, 1L)
                        && ledger.omissionMarks() == TrialLedger.SERVER_CAP
                        && ledger.reclaimLeft() == TrialLedger.RECLAIM_PER_TICK,
                "没有到期项时挤掉了仍有效的漏收");
        check(ledger.retireOwner(stranger) == 0 && ledger.omissionMarks() == TrialLedger.SERVER_CAP,
                "空组退出改变了漏收计数");
        long due = 50L;
        boolean[] dry = new boolean[BankSelector.CELLS];
        for (int cycle = 0; cycle < 3; cycle++) {
            long next = due + 40L;
            ledger.openTick();
            check(ledger.omitted("overworld", owner, 1, 4, 1, false, due - 1L), "循环前本组唯一到期项不存在");
            TrialLedger.Admission again = ledger.track("overworld", owner, 2, 8, 2, false, next, due);
            check(!again.accepted() && "chunk".equals(again.reason())
                            && ledger.omitted("overworld", owner, 2, 8, 2, false, due)
                            && !ledger.omitted("overworld", owner, 1, 4, 1, false, due)
                            && ledger.omitted("overworld", kept, 17, 1, 1, false, due)
                            && ledger.omissionMarks() == TrialLedger.SERVER_CAP
                            && ledger.omissionMarks() == ledger.omissionCount() + ledger.blindCount()
                            && ledger.reclaimLeft() == TrialLedger.RECLAIM_PER_TICK - 1,
                    "同组新漏收在容量回收后不可查，循环 " + cycle);
            for (int y = 0; y < TrialLedger.CHUNK_CAP; y++) {
                ledger.untrack("overworld", ground, 0, y, 0, false);
            }
            check(!ledger.saturatedAtBlock("overworld", 2, 2), "腾出区块后仍算满");
            boolean[] actual = new boolean[BankSelector.CELLS];
            check(ledger.fallBackBank("overworld", owner, 2, 8, 2, dry, actual, due) && !actual[4],
                    "新漏收没有让本组整组回退");
            check(!ledger.fallBackBank("overworld", owner, 80 * 16 + 8, 8, 8, dry, new boolean[BankSelector.CELLS], due),
                    "本组漏收抑制了远处区块");
            ledger.openTick();
            check(ledger.reclaimOmissionsBudgeted("overworld", next) == 1
                            && !ledger.omitted("overworld", owner, 2, 8, 2, false, next - 1L)
                            && !ledger.fallBackBank("overworld", owner, 2, 8, 2, dry, new boolean[BankSelector.CELLS], next)
                            && ledger.omissionMarks() == TrialLedger.SERVER_CAP - 1
                            && ledger.omissionMarks() == ledger.omissionCount() + ledger.blindCount(),
                    "新漏收到期后没有回收或计数没有复原");
            check(fillUntil(ledger, "overworld", ground, 0, 0, 100000L) == TrialLedger.CHUNK_CAP, "循环后没有重新装满区块");
            TrialLedger.Admission seed = ledger.track("overworld", owner, 1, 4, 1, false, next);
            check(!seed.accepted() && ledger.omitted("overworld", owner, 1, 4, 1, false, next - 1L)
                            && ledger.omissionMarks() == TrialLedger.SERVER_CAP,
                    "循环后没有把本组重新留成一条到期漏收");
            due = next;
        }
        check(ledger.retireOwner(kept) == 0 && !ledger.omitted("overworld", kept, 17, 1, 1, false, due - 1L)
                        && ledger.omitted("overworld", owner, 1, 4, 1, false, due - 1L)
                        && ledger.omissionMarks() == TrialLedger.SERVER_CAP - 1,
                "退出另一个主人时带走了本组漏收");
        check(ledger.unloadChunk("overworld", 0, 0) == TrialLedger.CHUNK_CAP
                        && !ledger.omitted("overworld", owner, 1, 4, 1, false, due - 1L)
                        && ledger.omissionMarks() == ledger.omissionCount() + ledger.blindCount(),
                "卸载区块后本组漏收还在或计数没有对齐");
    }

    private static int fillUntil(TrialLedger ledger, String dimension, UUID owner, int blockX, int blockZ, long expiresAt) {
        int x = chunkOrigin(blockX);
        int z = chunkOrigin(blockZ);
        int accepted = 0;
        for (int y = 0; y < TrialLedger.CHUNK_CAP; y++) {
            if (ledger.track(dimension, owner, x, y, z, false, expiresAt).accepted()) {
                accepted++;
            }
        }
        return accepted;
    }

    private static int chunkOrigin(int block) {
        return (block >> 4) << 4;
    }

    private static boolean[] cells(int... wet) {
        boolean[] cells = new boolean[BankSelector.CELLS];
        for (int cell : wet) {
            cells[cell] = true;
        }
        return cells;
    }

    private static String[] lines(String text) {
        String[] split = text.split("\\R", -1);
        if (split.length > 0 && split[split.length - 1].isEmpty()) {
            return Arrays.copyOf(split, split.length - 1);
        }
        return split;
    }

    private static void check(boolean passed, String message) {
        checks++;
        if (!passed) {
            failures++;
            System.err.println(message);
        }
    }
}
