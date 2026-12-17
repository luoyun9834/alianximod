package com.bslx.XueXiMod.worldinteraction;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 金土纯规则离线断言。只依赖 JDK，不启动游戏。
 */
public final class MetalEarthCheck {
    private MetalEarthCheck() {
    }

    public static void main(String[] args) {
        silentCases();
        veinCases();
        guardCases();
        earthCases();
        regressionCases();
        roundTwoCases();
        roundFourCases();
        roundFiveCases();
        roundSixCases();
        roundSevenCases();
        System.out.println("MetalEarthCheck passed");
    }

    private static void silentCases() {
        Map<MetalEarthRules.FaceEdge, MetalEarthRules.Vein> linked = neighbors("iron", MetalEarthRules.FaceEdge.RIGHT);
        check(!MetalEarthRules.echo(false, true, true, true, true, MetalEarthRules.Vein.one("iron"), linked).reported(),
                "非手动不报");
        check(!MetalEarthRules.echo(true, false, true, true, true, MetalEarthRules.Vein.one("iron"), linked).reported(),
                "非矿面不报");
        check(!MetalEarthRules.echo(true, true, false, true, true, MetalEarthRules.Vein.one("iron"), linked).reported(),
                "外侧遮挡不报");
        check(!MetalEarthRules.echo(true, true, true, false, true, MetalEarthRules.Vein.one("iron"), linked).reported(),
                "限流不报矿尽");
        check(!MetalEarthRules.echo(true, true, true, true, false, MetalEarthRules.Vein.one("iron"), linked).reported(),
                "权限不明不报");
    }

    private static void veinCases() {
        Map<MetalEarthRules.FaceEdge, MetalEarthRules.Vein> links = neighbors("iron",
                MetalEarthRules.FaceEdge.RIGHT, MetalEarthRules.FaceEdge.INWARD);
        MetalEarthRules.Echo shown = MetalEarthRules.echo(
                true, true, true, true, true, MetalEarthRules.Vein.one("iron"), links);
        check(shown.reported() && shown.right() && shown.inward() && !shown.exhausted(), "边缘与向里同时显示");

        MetalEarthRules.Echo bare = MetalEarthRules.echo(
                true, true, true, true, true, MetalEarthRules.Vein.one("iron"), neighbors("copper"));
        check(bare.exhausted(), "六面无同族才报矿尽");

        links.put(MetalEarthRules.FaceEdge.LEFT, MetalEarthRules.Vein.conflict());
        check(!MetalEarthRules.echo(true, true, true, true, true, MetalEarthRules.Vein.one("iron"), links).reported(),
                "邻格冲突不报方向");

        Map<String, MetalEarthRules.Vein> catalog = MetalEarthRules.families(Map.of(
                "minecraft:iron_ore", List.of("iron"),
                "minecraft:deepslate_iron_ore", List.of("iron"),
                "minecraft:diamond_ore", List.of("diamond"),
                "minecraft:deepslate_diamond_ore", List.of("diamond"),
                "minecraft:emerald_ore", List.of("emerald"),
                "minecraft:deepslate_emerald_ore", List.of("emerald"),
                "minecraft:copper_ore", List.of("copper", "iron")));
        check(MetalEarthRules.usable(catalog.get("minecraft:iron_ore")), "普通铁可指向");
        check(MetalEarthRules.usable(catalog.get("minecraft:deepslate_iron_ore")), "深层铁同族");
        check(MetalEarthRules.usable(catalog.get("minecraft:diamond_ore")), "钻石可指向");
        check(MetalEarthRules.usable(catalog.get("minecraft:deepslate_diamond_ore")), "深层钻石同族");
        check(MetalEarthRules.usable(catalog.get("minecraft:emerald_ore")), "绿宝石独立成族");
        check(MetalEarthRules.usable(catalog.get("minecraft:deepslate_emerald_ore")), "深层绿宝石同族");
        check(!catalog.get("minecraft:diamond_ore").family().equals(catalog.get("minecraft:emerald_ore").family()),
                "钻石与绿宝石不同族");
        check(!MetalEarthRules.usable(catalog.get("minecraft:copper_ore")), "多族冲突停用方向");
        check(!MetalEarthRules.usable(catalog.get("minecraft:raw_iron_block")), "未登记不猜");

        Map<MetalEarthRules.FaceEdge, MetalEarthRules.Vein> mixed = neighbors("diamond", MetalEarthRules.FaceEdge.INWARD);
        mixed.put(MetalEarthRules.FaceEdge.RIGHT, MetalEarthRules.Vein.one("emerald"));
        MetalEarthRules.Echo separate = MetalEarthRules.echo(
                true, true, true, true, true, MetalEarthRules.Vein.one("diamond"), mixed);
        check(separate.reported() && separate.inward() && !separate.right() && !separate.exhausted(),
                "钻石不把相邻绿宝石报成同族");
        MetalEarthRules.Echo unknown = MetalEarthRules.echo(
                true, true, true, true, true, MetalEarthRules.Vein.none(), neighbors("diamond", MetalEarthRules.FaceEdge.RIGHT));
        check(!unknown.reported(), "未知矿不报方向也不报矿尽");
    }

    private static void guardCases() {
        List<MetalEarthRules.Material> materials = List.of(
                MetalEarthRules.Material.WALL,
                MetalEarthRules.Material.ORE,
                MetalEarthRules.Material.CONTAINER,
                MetalEarthRules.Material.UNKNOWN);
        check(MetalEarthRules.guard(false, true, materials).count() == materials.size(), "未选护脉保留原候选");
        check(MetalEarthRules.guard(true, false, materials).count() == 0, "清单失效只停止");
        check(MetalEarthRules.guard(true, true, materials).admitted().equals(List.of(true, false, false, false)),
                "矿石容器和未知块保留");
        List<MetalEarthRules.Material> rejected = List.of(
                MetalEarthRules.Material.ORE,
                MetalEarthRules.Material.CONTAINER,
                MetalEarthRules.Material.MACHINE,
                MetalEarthRules.Material.UNKNOWN,
                MetalEarthRules.Material.FLUID,
                MetalEarthRules.Material.BLOCK_ENTITY,
                MetalEarthRules.Material.CONFLICT);
        check(MetalEarthRules.guard(true, true, rejected).count() == 0, "护脉过滤拒绝全部非围岩");
        check(MetalEarthRules.guard(true, false, List.of(MetalEarthRules.Material.WALL)).count() == 0,
                "清单失效时围岩也不放行");
    }

    private static void earthCases() {
        List<String> cells = MetalEarthRules.ridgeCells("impact", "north");
        check(cells.size() == 3 && cells.stream().noneMatch(cell -> cell.equals("impact")), "土垄在落点前方");
        MetalEarthRules.Ridge blocked = MetalEarthRules.ridge(
                false, true, false, true, cells, List.of(true, false, false));
        check(!blocked.created(), "不覆盖已有块");
        MetalEarthRules.Ridge struck = MetalEarthRules.ridge(
                true, true, false, true, cells, List.of(false, false, false));
        check(!struck.created(), "直接击中敌人不生成");
        MetalEarthRules.Ridge ridge = MetalEarthRules.ridge(
                false, true, false, true, cells, List.of(false, false, false));
        check(ridge.created() && !ridge.permanent() && ridge.ticks() == 120, "临时土垄到期清理");
        MetalEarthRules.Ridge compact = MetalEarthRules.ridge(
                false, false, true, true, cells, List.of(true, true, true));
        check(compact.compacted() && !compact.created() && !compact.permanent() && compact.ticks() == 240,
                "夯土只延长临时结构");
        check(MetalEarthRules.extend(120, 240, true, true) == 240, "同主临时结构可延长");
        check(MetalEarthRules.extend(120, 240, false, true) == 120, "他人土垄不延长");
        check(MetalEarthRules.extend(120, 240, true, false) == 120, "临时地形关闭不延长");
        MetalEarthRules.Ridge first = MetalEarthRules.ridge(
                false, true, true, true, cells, List.of(false, false, false));
        check(first.created() && !first.compacted() && first.ticks() == MetalEarthRules.spawnTicks(true),
                "第一次生成不因夯土加时");
    }

    private static void regressionCases() {
        MetalEarthRules.EchoBudget budget = new MetalEarthRules.EchoBudget();
        check(budget.beginProbe(0) && budget.sample(), "普通石头仍受取样限制");
        check(!MetalEarthRules.chargeFormal(true, true, false), "普通石头没有唯一矿族");
        check(!budget.cooling("miner", 0), "普通石头不写入冷却");
        check(budget.beginProbe(0) && budget.sample(), "下一发露矿不受石头冷却影响");
        check(MetalEarthRules.chargeFormal(true, true, true), "露矿可读后才正式判定");
        check(!MetalEarthRules.chargeFormal(false, true, true), "外侧不合法不正式判定");
        check(!MetalEarthRules.chargeFormal(true, false, true), "权限或区块不明不正式判定");
        check(budget.commit("miner", 0, 10), "唯一矿族才进入冷却");
        check(budget.cooling("miner", 9), "正式听脉后保持间隔");

        MetalEarthRules.EchoBudget limits = new MetalEarthRules.EchoBudget();
        int taken = 0;
        for (int probe = 0; probe < MetalEarthRules.EchoBudget.DECISION_LIMIT; probe++) {
            check(limits.beginProbe(1), "全服判断名额内");
            for (int sample = 0; sample < MetalEarthRules.EchoBudget.READ_LIMIT; sample++) {
                check(limits.sample(), "每次最多七次取样");
                taken++;
            }
            check(!limits.sample(), "超过单次取样就停止");
        }
        check(taken == MetalEarthRules.EchoBudget.SAMPLE_LIMIT, "八次判断共五十六次取样");
        check(!limits.beginProbe(1), "全服八次判断后不再读取");

        check(MetalEarthRules.acceptServerTags(false, true, true), "客户端标签包不覆盖护脉");
        check(!MetalEarthRules.acceptServerTags(true, true, true), "服务端空表拒绝护脉");
        check(MetalEarthRules.acceptServerTags(true, false, false), "服务端有效围岩表才就绪");
        check(!MetalEarthRules.mayBreak(false), "破坏总闸关闭时不改地");
        check(MetalEarthRules.mayBreak(true), "破坏总闸打开才逐块检查");
        check(!MetalEarthRules.stillBreakable(true, true, false, false), "拦截后状态变化就跳过");
        check(!MetalEarthRules.stillBreakable(true, true, true, true), "事件取消后不再破坏");

        check(MetalEarthRules.sameRidgeCell(1, 2, 3, 1, 2, 3), "同格土垄可续");
        check(!MetalEarthRules.sameRidgeCell(1, 2, 3, 2, 2, 3), "相邻格不算同一土垄");
        check(!MetalEarthRules.mayPlaceRidge(false, true, true, false, false), "未加载不生成");
        check(!MetalEarthRules.mayPlaceRidge(true, false, true, false, false), "无权限不生成");
        check(!MetalEarthRules.mayPlaceRidge(true, true, true, true, false), "活物体内不生成");
        check(!MetalEarthRules.mayPlaceRidge(true, true, true, false, true), "不覆盖他人土垄");
        check(!MetalEarthRules.compactExisting(true, false, true), "临时地形关闭时夯土不加时");
        check(!MetalEarthRules.compactExisting(true, true, false), "没有旧土垄不夯实");
        check(MetalEarthRules.compactExisting(true, true, true), "再次作用于旧土垄才夯实");
        check(MetalEarthRules.shouldDiscard(true, false, true), "清理时丢弃实体");
        check(!MetalEarthRules.shouldDiscard(true, false, false), "世界已卸载就不再访问");
    }

    private static void roundTwoCases() {
        check(MetalEarthRules.echoActor(true, true, true, true), "听脉施法者有效");
        check(!MetalEarthRules.echoActor(false, true, true, true), "死亡施法者不听脉");
        check(!MetalEarthRules.echoActor(true, false, true, true), "断线施法者不听脉");
        check(!MetalEarthRules.echoActor(true, true, false, true), "异维施法者不听脉");
        check(!MetalEarthRules.echoActor(true, true, true, false), "无效施法者不听脉");
        check(!MetalEarthRules.cellReadable(false, true, true), "外侧未加载不读");
        check(!MetalEarthRules.cellReadable(true, false, true), "外侧越界不读");
        check(!MetalEarthRules.cellReadable(true, true, false), "外侧无权限不读");
        check(MetalEarthRules.cellReadable(true, true, true), "外侧可读才能取样");
        check(MetalEarthRules.countOutsideRead(true, true), "先占判断和取样再读外侧");
        check(!MetalEarthRules.countOutsideRead(false, true), "没有判断名额不读外侧");
        check(!MetalEarthRules.countOutsideRead(true, false), "没有取样名额不读外侧");
        check(!MetalEarthRules.sameFamilyLink(true, true, false, "iron", "iron"), "已知空隙不再当矿读");
        check(MetalEarthRules.sameFamilyLink(false, true, false, "iron", "iron"), "其余邻格仍可比对同族");
        check(!MetalEarthRules.sameFamilyLink(false, true, false, "diamond", "emerald"), "钻石不指向绿宝石");
        check(!MetalEarthRules.sameFamilyLink(false, true, true, "diamond", "diamond"), "多族冲突停用该方向");
        check(MetalEarthRules.listenSamples(true, true, 5) == MetalEarthRules.EchoBudget.READ_LIMIT,
                "外侧、命中和五邻共七次");
        check(MetalEarthRules.listenSamples(true, true, 6) > MetalEarthRules.EchoBudget.READ_LIMIT,
                "外侧不能在六邻里再读一次");

        MetalEarthRules.EchoBudget stone = new MetalEarthRules.EchoBudget();
        check(stone.beginProbe(4) && stone.sample() && stone.sample(), "石头读取外侧和自身");
        check(!MetalEarthRules.chargeFormal(true, true, false), "石头没有唯一矿族");
        check(!stone.cooling("miner", 4), "石头不占用下一发冷却");
        check(stone.beginProbe(4) && stone.sample(), "同一刻下一发露矿仍可取样");
        check(!stone.cooling("miner", 5), "下一刻真正露矿不被石头冷却");

        check(MetalEarthRules.tagTableEmpty(false, true), "矿石保护空表视为失效");
        check(MetalEarthRules.tagTableEmpty(true, false), "围岩空表视为失效");
        check(!MetalEarthRules.tagTableEmpty(false, false), "两份清单都在才可用");
        check(!MetalEarthRules.acceptServerTags(true, MetalEarthRules.tagTableEmpty(false, true), true),
                "保护表为空则关闭护脉");
        check(MetalEarthRules.acceptServerTags(false, true, true), "客户端包仍不覆盖就绪状态");

        check(!MetalEarthRules.sameDimensionOwner(true, false), "崩地拒绝异维主人");
        check(!MetalEarthRules.sameDimensionOwner(false, true), "主人不在场不崩地");
        check(MetalEarthRules.sameDimensionOwner(true, true), "同维主人才可崩地");
        check(!MetalEarthRules.confirmedBreak(true, true, true, false, true, false, true, false), "事件后状态变化就停止");
        check(!MetalEarthRules.confirmedBreak(true, true, true, true, false, false, true, false), "方块被换掉就停止");
        check(!MetalEarthRules.confirmedBreak(true, true, true, true, true, true, true, false), "换成基岩流体或容器就停止");
        check(!MetalEarthRules.confirmedBreak(true, false, true, true, true, false, true, false), "区块失效后停止");
        check(!MetalEarthRules.confirmedBreak(true, true, false, true, true, false, true, false), "权限失效后停止");
        check(!MetalEarthRules.confirmedBreak(false, true, true, true, true, false, true, false), "破坏配置关闭后停止");
        check(!MetalEarthRules.confirmedBreak(true, true, true, true, true, false, false, false), "护脉拒绝后停止");
        check(!MetalEarthRules.confirmedBreak(true, true, true, true, true, false, true, true), "事件取消后复核失败");
        check(MetalEarthRules.confirmedBreak(true, true, true, true, true, false, true, false), "护脉未选且原状态仍可破坏");
        check(MetalEarthRules.meteoriteOnEmpty(true), "合法空位不看破坏总闸");
        check(!MetalEarthRules.meteoriteOnEmpty(false), "非空位不放陨岩");

        check(MetalEarthRules.mayShapeEarth(true, true, true, true, true), "同维存活可建造才起垄");
        check(!MetalEarthRules.mayShapeEarth(false, true, true, true, true), "异维不塑形");
        check(!MetalEarthRules.mayShapeEarth(true, false, true, true, true), "死亡不塑形");
        check(!MetalEarthRules.mayShapeEarth(true, true, false, true, true), "不能建造不塑形");
        check(!MetalEarthRules.mayShapeEarth(true, true, true, false, true), "冒险或旁观不塑形");
        check(!MetalEarthRules.mayShapeEarth(true, true, true, true, false), "假玩家不塑形");
        check(!MetalEarthRules.mayRenewRidge(true, false, true, true), "夯土拒绝未加载格");
        check(!MetalEarthRules.mayRenewRidge(true, true, false, true), "夯土拒绝越界格");
        check(!MetalEarthRules.mayRenewRidge(true, true, true, false), "夯土拒绝无权限格");
        check(!MetalEarthRules.mayRenewRidge(false, true, true, true), "夯土拒绝不合格施法者");
        check(MetalEarthRules.mayRenewRidge(true, true, true, true), "合格旧土垄才可夯实");
        check(MetalEarthRules.trackOnServer(true), "服务端才登记土垄");
        check(!MetalEarthRules.trackOnServer(false), "客户端土垄不进名册");
        check(!MetalEarthRules.keepRidge(false, true, false), "临时地形关闭立即清理");
        check(!MetalEarthRules.keepRidge(true, false, false), "土垄区块卸载即清理");
        check(!MetalEarthRules.keepRidge(true, true, true), "到期土垄清理");
        check(MetalEarthRules.keepRidge(true, true, false), "临时地形开启且未到期保留");
        check(MetalEarthRules.extend(MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS, true, true)
                        == MetalEarthRules.COMPACT_TICKS,
                "再次夯土才延长到夯实时长");
    }

    private static void roundFourCases() {
        check(MetalEarthRules.topFace("up"), "顶面才进入土垄");
        check(!MetalEarthRules.topFace("down"), "底面直接退出");
        check(!MetalEarthRules.topFace("north"), "北侧墙直接退出");
        check(!MetalEarthRules.topFace("south"), "南侧墙直接退出");
        check(!MetalEarthRules.topFace("east"), "东侧墙直接退出");
        check(!MetalEarthRules.topFace("west"), "西侧墙直接退出");
        check(!MetalEarthRules.topFace(null), "没有命中面直接退出");
        check(MetalEarthRules.groundHolds(true), "稳固承托仍可夯实");
        check(!MetalEarthRules.groundHolds(false), "失效地面不能夯实");

        MetalEarthRules.RidgeLedger cell = new MetalEarthRules.RidgeLedger();
        check(cell.offer("owner", "member-a", "north", true, true, true, true, 0,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.EXIT,
                "侧墙不生成也不夯实");
        check(!cell.placed(), "非顶面没有写入土垄");
        check(cell.offer("owner", "member-a", "up", true, true, true, true, 0,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.CREATE,
                "顶面第一次只起垄");
        check(!cell.compacted() && cell.expiresAt() == MetalEarthRules.RIDGE_TICKS, "同一发不自动加时");
        long created = cell.expiresAt();
        check(cell.offer("owner", "member-a", "up", true, true, true, true, 15,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "同一成员同格只贡献一次");
        check(cell.expiresAt() == created && !cell.compacted(), "重叠不续长");
        check(cell.offer("owner", "member-a", "up", true, true, true, true, 40,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "同一成员稍晚回放不续长");
        check(cell.expiresAt() == created, "回放不改变到期时间");
        check(cell.offer("owner", "member-a", "down", true, true, true, true, 41,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.EXIT,
                "已有土垄碰到底面也直接退出");

        check(cell.offer("owner", "member-b", "up", true, true, true, true, 45,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.COMPACT,
                "另一独立成员可夯实本人旧垄");
        check(cell.compacted() && cell.expiresAt() == 45L + MetalEarthRules.COMPACT_TICKS, "夯实只延长临时土垄");
        long compacted = cell.expiresAt();
        check(cell.offer("owner", "member-b", "up", true, true, true, true, 70,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "夯实成员的回放不再续长");
        check(cell.expiresAt() == compacted, "回放不覆盖夯实期限");
        check(cell.offer("owner", "manual-next", "up", true, true, true, true, 80,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.COMPACT,
                "下一次手动施术可夯实本人合法旧垄");

        MetalEarthRules.RidgeLedger anotherCell = new MetalEarthRules.RidgeLedger();
        check(anotherCell.offer("owner", "member-a", "up", true, true, true, false, 0,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.CREATE,
                "同一成员可以在不同位置起垄");
        check(anotherCell.offer("owner", "member-b", "up", true, true, true, false, 10,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "没有夯土时新成员也不续长旧垄");
        check(!anotherCell.compacted() && anotherCell.expiresAt() == MetalEarthRules.RIDGE_TICKS,
                "只起垄时保持原期限");

        long foreignExpiry = cell.expiresAt();
        check(cell.offer("stranger", "member-c", "up", true, true, true, true, 90,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "别人的土垄不能续命");
        check("owner".equals(cell.owner()) && cell.expiresAt() == foreignExpiry, "越权夯实不改变主人和期限");

        MetalEarthRules.RidgeLedger broken = new MetalEarthRules.RidgeLedger();
        check(broken.offer("owner", "member-a", "up", true, true, true, false, 0,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.CREATE,
                "失效地面之前已有合法土垄");
        check(broken.offer("owner", "member-b", "up", false, true, true, true, 20,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "失效地面不能夯实");
        check(!broken.compacted() && broken.expiresAt() == MetalEarthRules.RIDGE_TICKS, "失效地面不续命");

        MetalEarthRules.RidgeLedger bare = new MetalEarthRules.RidgeLedger();
        check(bare.offer("owner", "member-b", "up", true, true, false, true, 0,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "没有旧土垄不能凭空夯实");
        check(!bare.placed(), "凭空夯实不会生成土垄");

        MetalEarthRules.RidgeLedger stale = new MetalEarthRules.RidgeLedger();
        check(stale.offer("owner", "member-a", "up", true, true, true, false, 0,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.CREATE,
                "到期前土垄仍在");
        check(!stale.live(MetalEarthRules.RIDGE_TICKS), "到期后即使没有 tick 也不算活着");
        check(stale.offer("owner", "member-b", "up", true, true, true, true, MetalEarthRules.RIDGE_TICKS,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "到期未 tick 不能凭空夯实");
        check(!stale.compacted() && stale.expiresAt() == MetalEarthRules.RIDGE_TICKS, "到期土垄不被续命拉起");

        MetalEarthRules.RidgeLedger closed = new MetalEarthRules.RidgeLedger();
        check(closed.offer("owner", "member-a", "up", true, true, true, false, 0,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.CREATE,
                "关闭临时地形前已有土垄");
        check(closed.offer("owner", "member-b", "up", true, false, true, true, 30,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "临时地形关闭时夯土不加时");
        check(closed.expiresAt() == MetalEarthRules.RIDGE_TICKS, "关闭临时地形不改期限");

        MetalEarthRules.RidgeLedger capped = new MetalEarthRules.RidgeLedger();
        check(capped.offer("owner", "seed", "up", true, true, true, true, 0,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.CREATE,
                "限额内的第一次起垄");
        for (int index = 1; index < MetalEarthRules.RidgeLedger.LIMIT; index++) {
            check(capped.offer("owner", "extra-" + index, "up", true, true, true, true, index,
                    MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.COMPACT,
                    "限额内的新成员可夯实");
        }
        long fullExpiry = capped.expiresAt();
        check(capped.offer("owner", "overflow", "up", true, true, true, true, 90,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "成员账满额后不再续命");
        check(capped.expiresAt() == fullExpiry, "满额不改变已有期限");
        check(capped.offer("owner", "seed", "up", true, true, true, true, 91,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "满额也不放过旧成员回放");
    }

    private static void roundFiveCases() {
        boolean manual = MetalEarthRules.terrainAuthorized(true, false, false, true);
        boolean automatic = MetalEarthRules.terrainAuthorized(true, true, false, true);
        boolean cloneReplay = MetalEarthRules.terrainAuthorized(true, false, true, true);
        boolean unconfirmed = MetalEarthRules.terrainAuthorized(false, false, false, false);
        check(manual, "手动且可确认才有改地资格");
        check(!automatic, "自动施放没有改地资格");
        check(!cloneReplay, "分身回放没有改地资格");
        check(!unconfirmed, "无法确认没有改地资格");
        check(!MetalEarthRules.terrainAuthorized(false, false, false, true), "非手动即使其他条件齐也不改地");

        MetalEarthRules.MeteorLanding legal = MetalEarthRules.landing(manual, true, true, false, false);
        check(legal.breaks() && legal.places() && legal.delayedWreckage() && legal.laterBreak(),
                "手动撞地可崩地、安放，安放失败才留会改地的残骸");
        MetalEarthRules.MeteorLanding placed = MetalEarthRules.landing(manual, true, true, true, true);
        check(placed.breaks() && placed.places() && !placed.delayedWreckage() && !placed.laterBreak(),
                "安放成功后不留延迟残骸");
        MetalEarthRules.MeteorLanding noBreak = MetalEarthRules.landing(manual, true, false, false, false);
        check(!noBreak.breaks() && noBreak.places() && noBreak.delayedWreckage() && !noBreak.laterBreak(),
                "没有崩地请求仍可在空位安放");
        check(MetalEarthRules.mayPlaceMeteorite(manual) && MetalEarthRules.meteoriteOnEmpty(true),
                "永久安放不读旧破坏总闸");

        for (boolean denied : new boolean[] {automatic, cloneReplay, unconfirmed}) {
            MetalEarthRules.MeteorLanding impact = MetalEarthRules.landing(denied, true, true, false, false);
            MetalEarthRules.MeteorLanding timeout = MetalEarthRules.landing(denied, false, true, false, false);
            check(!impact.breaks() && !impact.places() && !impact.delayedWreckage() && !impact.laterBreak(),
                    "无资格直接落地不崩地、不安放、不留残骸");
            check(!timeout.delayedWreckage() && !timeout.laterBreak() && !timeout.places(),
                    "无资格超时不生成会改地的残骸");
            check(!MetalEarthRules.maySpawnAlteringWreckage(denied), "无资格不生成延迟改地残骸");
        }
        MetalEarthRules.MeteorLanding manualTimeout = MetalEarthRules.landing(manual, false, true, false, false);
        check(!manualTimeout.breaks() && !manualTimeout.places()
                        && manualTimeout.delayedWreckage() && manualTimeout.laterBreak(),
                "手动超时保留会改地的合法残骸");

        MetalEarthRules.PreserveIntent frozen = MetalEarthRules.freezePreserve(true, true);
        boolean liveSelected = false;
        check(frozen == MetalEarthRules.PreserveIntent.ON && !liveSelected, "出手后关闭护脉仍用冻结意图");
        check(MetalEarthRules.guardAdmit(frozen, true, MetalEarthRules.Material.WALL), "冻结护脉且清单有效时围岩继续");
        check(!MetalEarthRules.guardAdmit(frozen, true, MetalEarthRules.Material.ORE), "冻结护脉不放行矿石");
        check(!MetalEarthRules.guardAdmit(frozen, true, MetalEarthRules.Material.CONTAINER), "冻结护脉不放行容器");
        check(!MetalEarthRules.guardAdmit(frozen, true, MetalEarthRules.Material.UNKNOWN), "冻结护脉不放行未知块");
        check(!MetalEarthRules.guardAdmit(frozen, false, MetalEarthRules.Material.WALL), "标签失效时围岩也停止");
        check(MetalEarthRules.guardAdmit(MetalEarthRules.freezePreserve(true, false), false, MetalEarthRules.Material.ORE),
                "未选护脉保持原候选");
        check(MetalEarthRules.freezePreserve(false, true) == MetalEarthRules.PreserveIntent.UNKNOWN,
                "读不到施法者时护脉意图未知");
        check(!MetalEarthRules.guardAdmit(null, true, MetalEarthRules.Material.ORE), "空意图不退回无过滤");

        check(!MetalEarthRules.confirmedBreak(true, true, true, false, true, false, true, false),
                "事件后状态变化不能沿用旧放行");
        check(!MetalEarthRules.confirmedBreak(false, true, true, true, true, false, true, false),
                "落地时破坏配置关闭就停止");

        MetalEarthRules.LoadedRemnant oldRemnant = MetalEarthRules.loadRemnant(
                false, false, false, false, false, true);
        check(oldRemnant.keep() && oldRemnant.mayPlace(), "缺字段的旧残骸不消失，仍可安放");
        check(oldRemnant.preserve() == MetalEarthRules.PreserveIntent.UNKNOWN, "缺护脉字段不是未选护脉");
        check(MetalEarthRules.guardAdmit(oldRemnant.preserve(), true, MetalEarthRules.Material.WALL)
                        && !MetalEarthRules.guardAdmit(oldRemnant.preserve(), true, MetalEarthRules.Material.ORE),
                "旧残骸只少破坏围岩，不新放行矿石");
        check(!MetalEarthRules.guardAdmit(oldRemnant.preserve(), false, MetalEarthRules.Material.WALL),
                "旧残骸清单失效时停止破坏");
        MetalEarthRules.LoadedRemnant savedManual = MetalEarthRules.loadRemnant(
                true, true, true, true, true, true);
        check(savedManual.keep() && savedManual.mayBreak() && savedManual.mayPlace()
                        && savedManual.preserve() == MetalEarthRules.PreserveIntent.ON,
                "新存档保住手动资格和护脉");
        MetalEarthRules.LoadedRemnant savedPlain = MetalEarthRules.loadRemnant(
                true, true, true, true, false, true);
        check(savedPlain.preserve() == MetalEarthRules.PreserveIntent.OFF
                        && MetalEarthRules.guardAdmit(savedPlain.preserve(), true, MetalEarthRules.Material.ORE),
                "明确未选护脉的新存档保持原破坏");
        MetalEarthRules.LoadedRemnant denied = MetalEarthRules.loadRemnant(
                true, false, true, true, false, true);
        check(!denied.keep() && !denied.mayBreak() && !denied.mayPlace(), "新记录明确无资格后不改地");
    }

    private static void roundSixCases() {
        check(MetalEarthRules.afterMeteoritePlace(true, false, true, false, false, false, false, false, false)
                        == MetalEarthRules.PlaceVerdict.LEAVE,
                "监听器把陨岩换成别的方块后不覆盖");
        check(MetalEarthRules.afterMeteoritePlace(false, true, true, false, false, false, false, false, false)
                        == MetalEarthRules.PlaceVerdict.LEAVE,
                "区块已卸载时不强载也不回滚");
        check(MetalEarthRules.afterMeteoritePlace(true, true, true, true, true, true, true, true, true)
                        == MetalEarthRules.PlaceVerdict.ROLLBACK,
                "取消且自身状态仍原样时回滚");
        check(MetalEarthRules.afterMeteoritePlace(true, true, false, true, true, false, true, true, true)
                        == MetalEarthRules.PlaceVerdict.ROLLBACK,
                "主人已不在同维或不在线时回滚自己的放置");
        check(MetalEarthRules.afterMeteoritePlace(true, true, false, true, true, true, false, true, true)
                        == MetalEarthRules.PlaceVerdict.ROLLBACK,
                "失去改地资格后只回滚仍原样的自身状态");
        check(MetalEarthRules.afterMeteoritePlace(true, true, false, false, true, true, true, true, true)
                        == MetalEarthRules.PlaceVerdict.ROLLBACK,
                "落点不再安全时回滚已加载的自身状态");
        check(MetalEarthRules.afterMeteoritePlace(true, true, false, true, false, true, true, true, true)
                        == MetalEarthRules.PlaceVerdict.ROLLBACK,
                "失去承托且仍是自己的状态时回滚");
        check(MetalEarthRules.afterMeteoritePlace(true, true, false, true, true, true, true, false, true)
                        == MetalEarthRules.PlaceVerdict.ROLLBACK,
                "领地失权后只回滚自己的放置");
        check(MetalEarthRules.afterMeteoritePlace(true, true, false, true, true, true, true, true, false)
                        == MetalEarthRules.PlaceVerdict.ROLLBACK,
                "占位不再安全时回滚已加载的自身状态");
        check(MetalEarthRules.afterMeteoritePlace(true, true, false, true, true, true, true, true, true)
                        == MetalEarthRules.PlaceVerdict.KEEP,
                "合法空位上的陨岩仍然保留");

        check(MetalEarthRules.breakStep(false, true, true) == MetalEarthRules.BreakStep.STOP,
                "破坏回调后主人异维就停止后续候选");
        check(MetalEarthRules.breakStep(true, false, true) == MetalEarthRules.BreakStep.STOP,
                "破坏回调后主人不可改地就停止后续候选");
        check(MetalEarthRules.breakStep(true, true, false) == MetalEarthRules.BreakStep.SKIP,
                "候选换成基岩流体或容器只跳过该格");
        check(MetalEarthRules.breakStep(true, true, true) == MetalEarthRules.BreakStep.BREAK,
                "同维且仍可改的合法候选继续破坏");
        List<MetalEarthRules.BreakStep> stopped = List.of(
                MetalEarthRules.BreakStep.BREAK,
                MetalEarthRules.BreakStep.STOP,
                MetalEarthRules.BreakStep.BREAK);
        check(MetalEarthRules.applyBreaks(stopped) == 1, "主人失效后后续候选不再销毁");
        List<MetalEarthRules.BreakStep> skipped = List.of(
                MetalEarthRules.BreakStep.SKIP,
                MetalEarthRules.BreakStep.BREAK);
        check(MetalEarthRules.applyBreaks(skipped) == 1, "单格失败不阻断后面仍合法的候选");

        check(MetalEarthRules.ridgeInvalid(false, false, false, true), "承托挖空后失效");
        check(MetalEarthRules.ridgeInvalid(true, true, false, true), "上方填入实心方块后失效");
        check(MetalEarthRules.ridgeInvalid(true, false, true, true), "上方填入液体后失效");
        check(!MetalEarthRules.ridgeInvalid(true, false, false, true), "活物贴近不误删");
        check(!MetalEarthRules.retainRidge(true, true, true, false, false, false, false, true),
                "承托挖空后清掉碰撞");
        check(!MetalEarthRules.retainRidge(true, true, true, false, true, true, false, true),
                "上方实心方块清掉碰撞");
        check(!MetalEarthRules.retainRidge(true, true, true, false, true, false, true, true),
                "上方液体清掉碰撞");
        check(MetalEarthRules.retainRidge(true, true, true, false, true, false, false, true),
                "活物正常贴近仍保留土垄");
        check(!MetalEarthRules.retainRidge(false, true, true, false, true, false, false, false),
                "已失效的土垄不会因承托恢复而复活");
        check(!MetalEarthRules.renewRidge(true, true, true, true, false, false, false, true),
                "承托挖空后不续命");
        check(!MetalEarthRules.renewRidge(true, true, true, true, true, true, false, true),
                "上方实心方块不续命");
        check(!MetalEarthRules.renewRidge(true, true, true, true, true, false, true, true),
                "上方液体不续命");
        check(MetalEarthRules.renewRidge(true, true, true, true, true, false, false, true),
                "活物贴近不阻止合法续命");
        check(MetalEarthRules.dropRidgeOnRenew(true, false, false, false, true),
                "读得到承托挖空就清理");
        check(!MetalEarthRules.dropRidgeOnRenew(false, false, true, true, true),
                "读不到格子不把土垄判成挖空");
        check(MetalEarthRules.serverOnly(false), "卸载登出换维只处理服务端");
        check(!MetalEarthRules.serverOnly(true), "客户端事件不处理土垄");
        check(MetalEarthRules.acceptRidgeHost(false), "名册只接受服务端土垄");
        check(!MetalEarthRules.acceptRidgeHost(true), "客户端实体不进名册清理");

        MetalEarthRules.RidgeLedger broken = new MetalEarthRules.RidgeLedger();
        check(broken.offer("owner", "member-a", "up", true, true, true, false, 0,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.CREATE,
                "失效前仍按原期限起垄");
        check(broken.offer("owner", "member-b", "up", false, true, true, true, 20,
                MetalEarthRules.RIDGE_TICKS, MetalEarthRules.COMPACT_TICKS) == MetalEarthRules.RidgeAct.REFUSE,
                "承托失效后不能凭空续命");
        check(broken.expiresAt() == MetalEarthRules.RIDGE_TICKS && !broken.compacted(),
                "失效地面不改变原有到期时间");
    }

    private static void roundSevenCases() {
        MetalEarthRules.OwnerView gone = new MetalEarthRules.OwnerView(false, false, false);
        MetalEarthRules.OwnerView away = new MetalEarthRules.OwnerView(true, false, true);
        MetalEarthRules.OwnerView limited = new MetalEarthRules.OwnerView(true, true, false);
        MetalEarthRules.OwnerView readyOwner = new MetalEarthRules.OwnerView(true, true, true);
        MetalEarthRules.SiteView later = MetalEarthRules.SiteView.ready();

        MetalEarthRules.SiteWalk offline = MetalEarthRules.walkSites(List.of(
                MetalEarthRules.SiteView.ready().after(gone, true), later));
        check(offline.result() == MetalEarthRules.SiteStop.OWNER_UNAVAILABLE
                        && offline.writes() == 1 && offline.examined() == 1,
                "首选格回调中主人离线或死亡后不再尝试后续候选");
        MetalEarthRules.SiteWalk dimension = MetalEarthRules.walkSites(List.of(
                MetalEarthRules.SiteView.ready().after(away, true), later));
        check(dimension.result() == MetalEarthRules.SiteStop.OWNER_UNAVAILABLE
                        && dimension.writes() == 1 && dimension.examined() == 1,
                "首选格回调中主人换维后不再尝试后续候选");
        MetalEarthRules.SiteWalk adventure = MetalEarthRules.walkSites(List.of(
                MetalEarthRules.SiteView.ready().after(limited, true), later));
        check(adventure.result() == MetalEarthRules.SiteStop.OWNER_RESTRICTED
                        && adventure.writes() == 1 && adventure.examined() == 1,
                "首选格回调中变成冒险或旁观后停止后续候选");
        MetalEarthRules.SiteWalk nth = MetalEarthRules.walkSites(List.of(
                MetalEarthRules.SiteView.ready().occupied(),
                MetalEarthRules.SiteView.ready().denied(),
                MetalEarthRules.SiteView.ready().after(gone, true),
                later));
        check(nth.result() == MetalEarthRules.SiteStop.OWNER_UNAVAILABLE
                        && nth.writes() == 1 && nth.examined() == 3,
                "后续格回调中主人失效后不再写后面的候选");

        MetalEarthRules.SiteWalk occupied = MetalEarthRules.walkSites(List.of(
                MetalEarthRules.SiteView.ready().occupied(), later));
        check(occupied.result() == MetalEarthRules.SiteStop.PLACED
                        && occupied.writes() == 1 && occupied.examined() == 2,
                "正常首选被占时仍可另寻合法空位");
        MetalEarthRules.SiteWalk denied = MetalEarthRules.walkSites(List.of(
                MetalEarthRules.SiteView.ready().denied(), later));
        check(denied.result() == MetalEarthRules.SiteStop.PLACED
                        && denied.writes() == 1 && denied.examined() == 2,
                "单格无权限不终止全部选址");
        MetalEarthRules.SiteWalk beforeWrite = MetalEarthRules.walkSites(List.of(
                MetalEarthRules.SiteView.ready().before(gone), later));
        check(beforeWrite.result() == MetalEarthRules.SiteStop.OWNER_UNAVAILABLE
                        && beforeWrite.writes() == 0 && beforeWrite.examined() == 1,
                "写块前主人失效就不写也不继续");
        MetalEarthRules.SiteWalk restricted = MetalEarthRules.walkSites(List.of(
                MetalEarthRules.SiteView.ready().start(limited).denied(), later));
        check(restricted.result() == MetalEarthRules.SiteStop.OWNER_RESTRICTED
                        && restricted.writes() == 0 && restricted.examined() == 1,
                "主人受限不是单格跳过");
        MetalEarthRules.SiteWalk replaced = MetalEarthRules.walkSites(List.of(
                MetalEarthRules.SiteView.ready().after(readyOwner, false), later));
        check(replaced.result() == MetalEarthRules.SiteStop.PLACED && replaced.writes() == 2,
                "监听器换成别的方块后不覆盖，主人仍有效才继续");
        MetalEarthRules.SiteWalk cancelled = MetalEarthRules.walkSites(List.of(
                MetalEarthRules.SiteView.ready().markCancelled(), later));
        check(cancelled.result() == MetalEarthRules.SiteStop.PLACED && cancelled.writes() == 2,
                "取消只回滚当前格，不停止后续合法空位");

        check(MetalEarthRules.placeOwner(false, false, false) == MetalEarthRules.PlaceOwner.UNAVAILABLE,
                "离线或死亡不可用");
        check(MetalEarthRules.placeOwner(true, false, true) == MetalEarthRules.PlaceOwner.UNAVAILABLE,
                "换维不可用");
        check(MetalEarthRules.placeOwner(true, true, false) == MetalEarthRules.PlaceOwner.RESTRICTED,
                "冒险或旁观受限");
        check(MetalEarthRules.beginSite(MetalEarthRules.PlaceOwner.READY, true, false, true)
                        == MetalEarthRules.SiteStep.SKIP,
                "单格无权限只跳过该格");
        check(MetalEarthRules.beginSite(MetalEarthRules.PlaceOwner.RESTRICTED, true, false, true)
                        == MetalEarthRules.SiteStep.STOP_RESTRICTED,
                "主人受限时立即停止而不是继续选址");

        check(MetalEarthRules.collisionOccupied(false), "非空碰撞算占位");
        check(!MetalEarthRules.collisionOccupied(true), "空碰撞不算占位");
        check(MetalEarthRules.ridgeSpaceInvalid(true, false, false, false), "栅栏非空碰撞失效");
        check(MetalEarthRules.ridgeSpaceInvalid(true, false, false, true), "铁栏杆非空碰撞且活物贴近仍失效");
        check(!MetalEarthRules.renewRidge(true, true, true, true, true,
                MetalEarthRules.collisionOccupied(false), false, false), "实心方块占位后不能续命");
        check(MetalEarthRules.ridgeSpaceInvalid(true, true, true, false), "水等液体失效");
        check(!MetalEarthRules.ridgeSpaceInvalid(true, true, false, false), "空气空碰撞不误删");
        check(!MetalEarthRules.ridgeSpaceInvalid(true, true, false, true), "活物贴近不误删");
        check(MetalEarthRules.retainRidge(true, true, true, false, true,
                MetalEarthRules.collisionOccupied(true), false, true), "空碰撞时活物贴近仍保留土垄");
        check(!MetalEarthRules.dropRidgeOnRenew(false, false, true, true, true),
                "未加载不按占位误删也不强载");
    }

    private static Map<MetalEarthRules.FaceEdge, MetalEarthRules.Vein> neighbors(
            String family, MetalEarthRules.FaceEdge... linked) {
        Map<MetalEarthRules.FaceEdge, MetalEarthRules.Vein> result = new EnumMap<>(MetalEarthRules.FaceEdge.class);
        for (MetalEarthRules.FaceEdge edge : MetalEarthRules.FaceEdge.values()) {
            result.put(edge, MetalEarthRules.Vein.none());
        }
        for (MetalEarthRules.FaceEdge edge : linked) {
            result.put(edge, MetalEarthRules.Vein.one(family));
        }
        return result;
    }

    private static void check(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
    }
}
