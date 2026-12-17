package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.player.LearningGraph;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinitions;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.enchant.resource.ResourceEnchantLoad;
import com.bslx.XueXiMod.shu.technique.enchant.resource.ResourceEnchantSlice;
import com.bslx.XueXiMod.worldinteraction.WorldContacts.Surface;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.List;

/** 只调用世界接触的纯判定。不创建世界、玩家或命中实体。 */
public final class WorldContactCheck {
    private static int assertions;

    private WorldContactCheck() {
    }

    public static void main(String[] arguments) {
        ReleaseDefinitions.registerAll();
        declaredTechniques();
        ring();
        durations();
        stages();
        seeds();
        members();
        faces();
        hammerPriority();
        paths();
        occlusion();
        eligibility();
        traversal();
        System.out.println("断言 " + assertions);
        System.out.println("世界接触检查通过");
    }

    private static void declaredTechniques() {
        check(ReleaseRegistry.get("fire_orb").worldHeatContact(), "火球声明触热");
        check(ReleaseRegistry.get("fire_burst").worldHeatContact(), "爆燃声明触热");
        check(ReleaseRegistry.get("heat_beam").worldHeatContact(), "热光束声明触热");
        check(ReleaseRegistry.get("fire_spark").worldHeatContact(), "火花声明触热");
        check(ReleaseRegistry.get("fire_meteorite").worldHeatContact(), "陨岩声明触热");
        check(ReleaseRegistry.get("metal_needle").worldMineralContact(), "金针声明叩矿");
        check(ReleaseRegistry.get("stone_hammer").worldEarthContact(), "岩槌声明触土");
        check(!ReleaseRegistry.get("water_weeping_arc").declaresWorldContact(), "垂丝不进火金土触地");
        check(!ReleaseRegistry.get("parasite_seed").declaresWorldContact(), "伏棘不进统一触地");
        check(!ReleaseRegistry.get("fire_liaoli").declaresWorldContact(), "未声明的燎里不从编号推断");
        check(ReleaseRegistry.get("fire_meteorite").worldContactAfterTerrain(), "陨岩先改地再认顶面");
        check(!ReleaseRegistry.get("fire_orb").worldContactAfterTerrain(), "火球不等落地改地");
    }

    private static void durations() {
        WorldRules.resetForCheck();
        check(WorldRules.value("grassTicks", 60) == 160, "新基线");
        int[] old = {120, 200, 60, 120, 180, 60, 60, 120, 240, 10};
        load(old);
        check(WorldRules.value("grassTicks", 0) == 160 && old[2] == 60
                && WorldRules.fireLink() == WorldRules.LinkMode.TRIAL, "旧整组只改内存草火");
        for (int index = 0; index < old.length; index++) {
            int[] custom = old.clone();
            custom[index]++;
            load(custom);
            check(WorldRules.value("grassTicks", 0) == custom[2], "自定义时长保留 " + index);
        }
        load(new int[]{120, 200, 60});
        check(WorldRules.value("grassTicks", 0) == 60, "缺字段不迁移");
        WorldRules.resetForCheck();
        check(!WorldRules.loaded() && WorldRules.value("grassTicks", 0) == 160, "卸载恢复");
    }

    private static void load(int[] values) {
        WorldRules.applyForCheck(true, WorldRules.LinkMode.OFF, WorldRules.LinkMode.TRIAL,
                false, false, false, false, true, true, true, false, true, false, false, false, values);
    }

    private static void ring() {
        var ring = ReleaseRegistry.get("fire_shock_ring");
        var beam = ReleaseRegistry.get("heat_beam");
        check(ring.heatRing() && ring.worldHeatContact() && ring.worldContactTier() == 2
                && !ring.heatFocus() && !ring.volumeContact(), "热波二档，静默体不触地");
        check(beam.heatFocus() && beam.volumeContact() && !beam.heatRing()
                && !ReleaseRegistry.get("fire_meteorite").heatFocus(), "聚焦能力独立");
        Vec3 center = new Vec3(0.5, 1.62, 0.5);
        List<BlockPos> cells = HeatRing.columns(center, 1.5, 5);
        check(cells.size() >= 64 && cells.stream().distinct().count() == cells.size(), "默认环各列不重复");
        int sectors = 0;
        for (BlockPos column : cells.subList(0, 64)) {
            double east = column.getX();
            double south = column.getZ();
            double radius = Math.hypot(east, south);
            check(radius >= 1.5 && radius <= 5, "环内空心环外不烧");
            sectors |= 1 << Math.floorMod((int) Math.floor(Math.atan2(south, east) * 8 / Math.PI), 16);
        }
        check(sectors == 65535, "全角度覆盖");
        check(HeatRing.columns(center, 1.5, Double.MAX_VALUE).stream()
                .allMatch(column -> Math.hypot(column.getX(), column.getZ()) <= 8), "半径上限");
        check(HeatRing.columns(center, 1, Double.NaN).isEmpty() && HeatRing.reach(Double.MAX_VALUE) == 3
                && HeatRing.reach(3) >= 1.62 && HeatRing.reach(-1) == 0, "垂向与异常值限幅");
        HeatRing.Budget budget = new HeatRing.Budget();
        int lasting = 0;
        int brief = 0;
        for (int attempt = 0; attempt < 100; attempt++) {
            if (budget.take(true)) lasting++;
            if (budget.take(false)) brief++;
        }
        check(lasting == 64 && brief == 16, "双预算");
        Vec3 end = new Vec3(5.5, 0.01, 0.5);
        check(HeatRing.clear(center, end, block -> true, block -> true, block -> true), "空旷列可达");
        check(!HeatRing.clear(center, end, block -> block.getX() != 2, block -> true, block -> true), "路径中间缺块");
        check(!HeatRing.clear(center, end, block -> true, block -> !block.equals(new BlockPos(2, -1, 0)),
                block -> true), "高射线下的水沟阻断");
        check(HeatRing.clear(center, end, block -> true, block -> block.getZ() != 1, block -> true), "邻列水不挡");
        check(!HeatRing.clear(center, end, block -> true, block -> true, block -> block.getX() != 1), "矮墙阻断");
    }

    private static void stages() {
        check(WorldSources.stage("fire_orb") == 1, "火球是一档");
        check(WorldSources.stage("fire_spark") == 1, "火花是一档");
        check(WorldSources.stage("heat_beam") == 1, "普通热光束是一档");
        check(WorldSources.stage("fire_burst") == 2, "爆燃是二档");
        check(WorldSources.stage("fire_meteorite") == 3, "陨岩是三档");
        check(WorldSources.stage("stone_hammer") == 1, "岩槌不因火档提升");
        check(WorldSources.stage("metal_needle") == 1, "金针不因火档提升");
        check(LearningGraph.stage("fire_liaoli") == LearningGraph.Stage.TRANSCENDENT, "对照：燎里仍是化境");
        check(WorldSources.stage("fire_liaoli") == 1, "学习图化境不提升触地档");
    }

    private static void seeds() {
        ResourceEnchantLoad sow = ResourceEnchantLoad.of(0, 0, 10, false, false, List.of(ResourceEnchantSlice.sow()));
        ResourceEnchantLoad kindle = ResourceEnchantLoad.of(0, 0, 0, true, false, List.of(ResourceEnchantSlice.kindle()));
        check(WorldSources.seeded(sow, 0, 0), "继承的种火才算附魔种火");
        check(!WorldSources.seeded(ResourceEnchantLoad.EMPTY, 3, 0), "火球自己的 3 点不是种火");
        check(!WorldSources.seeded(ResourceEnchantLoad.EMPTY, 1, 0), "热光束自己的 1 点不是种火");
        check(!WorldSources.seeded(ResourceEnchantLoad.EMPTY, 0, 2), "火花本体产种不是种火");
        check(!WorldSources.seeded(kindle, 3, 2), "引燃不能充当种火");
        check(!WorldSources.seeded(null, 3, 1), "没有载荷就没有种火");
    }

    private static void members() {
        UUID cast = UUID.fromString("11111111-2222-3333-4444-555555555555");
        UUID first = WorldSources.memberKey(cast, 0);
        UUID second = WorldSources.memberKey(cast, 1);
        UUID third = WorldSources.memberKey(cast, 2);
        check(first.equals(WorldSources.memberKey(cast, 0)), "同成员分裂和同格复制共用标识");
        check(!first.equals(second) && !second.equals(third) && !first.equals(third), "三重独立成员分离");
        check(WorldSources.memberKey(cast, -1) == null, "默认 -1 不生成第一名的键");
        check(WorldSources.publishedOrdinal(-1, -1, false) == -1, "发布前不把 -1 收成 0");
        check(WorldSources.publishedOrdinal(0, -1, false) == 0, "飞弹第一名成员仍是 0");
        check(WorldSources.publishedOrdinal(1, -1, true) == 1, "出生槽没写序号时保留帧上的成员");
        check(WorldSources.publishedOrdinal(-1, 2, true) == 2, "出生槽写明的第三名在发布前写入");
        check(!first.equals(WorldSources.memberKey(
                new UUID(cast.getMostSignificantBits(), cast.getLeastSignificantBits() ^ 1L), 0)),
                "不同施放不共用成员");
        check(WorldSources.rootMemberOrdinal(4, false, -1, false, -1, false, false, true) == 4,
                "普通单链用同段序号分开三份");
        check(WorldSources.rootMemberOrdinal(0, false, -1, false, -1, false, false, true) == 0,
                "链首仍是第一名，不是空序号");
        check(WorldSources.rootMemberOrdinal(4, true, 1, false, -1, false, false, true) == 1,
                "真实成员视图优先于同段序号");
        check(WorldSources.rootMemberOrdinal(4, false, -1, true, 2, false, false, true) == 2,
                "出生槽优先于同段序号");
        check(WorldSources.rootMemberOrdinal(4, false, -1, true, -1, false, false, true) == -1,
                "出生槽明确没写时不另绑同段");
        check(WorldSources.rootMemberOrdinal(4, false, -1, false, -1, true, false, true) == -1,
                "自动路径不赋永久成员");
        check(WorldSources.rootMemberOrdinal(4, false, -1, false, -1, false, true, true) == -1,
                "回放不赋永久成员");
        check(WorldSources.rootMemberOrdinal(-1, false, -1, false, -1, false, false, false) == -1,
                "空根不硬绑第一名");
        check(WorldSources.memberKey(cast, WorldSources.rootMemberOrdinal(1, false, -1, false, -1, false, false, true))
                .equals(WorldSources.memberKey(cast, 1)), "同段复制共用成员");
        check(!WorldSources.memberKey(cast, WorldSources.rootMemberOrdinal(1, false, -1, false, -1, false, false, true))
                .equals(WorldSources.memberKey(cast, WorldSources.rootMemberOrdinal(2, false, -1, false, -1, false, false, true))),
                "不同段保持独立成员");
    }

    private static void faces() {
        Vec3 outside = new Vec3(1.2D, 4.0D, 2.4D);
        BlockHitResult estimated = new BlockHitResult(outside, Direction.UP, BlockPos.containing(outside).below(), true);
        BlockHitResult clipped = new BlockHitResult(outside, Direction.UP, BlockPos.containing(outside).below(), false);
        check(!WorldContacts.actualFace(estimated), "尺寸扫掠估出的面不能叩矿");
        check(WorldContacts.actualFace(clipped), "裁剪得到的方块面可以进入触地");
        check(WorldContacts.actualFace(null) == false, "空命中不是触地");
        BlockHitResult side = new BlockHitResult(outside, Direction.EAST, BlockPos.containing(outside).below(), false);
        check(WorldContacts.supportingTop(clipped), "陨岩只认承托顶面");
        check(!WorldContacts.supportingTop(side), "碰到侧面不在脚下造热");
        check(!WorldContacts.supportingTop(estimated), "体素内部不算顶面");
        check(WorldContacts.admitDeferredTop(clipped, true), "改地后仍在的顶面只派发一次");
        check(!WorldContacts.admitDeferredTop(clipped, false), "同一命中已经用掉就不再派发");
        check(!WorldContacts.admitDeferredTop(null, true), "没碰上、到期或只打中实体时没有顶面");
    }

    private static void hammerPriority() {
        Vec3 center = new Vec3(0.5D, 1.5D, 0.5D);
        AABB ground = new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
        BlockHitResult top = WorldContacts.volumeContact(center, new Vec3(0.0D, 0.0D, 1.0D), 2.0D, 2.0D, 2.0D,
                ground, BlockPos.ZERO, true);
        check(top != null && top.getDirection() == Direction.UP && !top.isInside(), "默认静止体积压到真实顶面");
        BlockHitResult side = WorldContacts.volumeContact(new Vec3(1.4D, 0.5D, 0.5D), new Vec3(1.0D, 0.0D, 0.0D),
                2.0D, 2.0D, 2.0D, ground, BlockPos.ZERO, true);
        check(side != null && side.getDirection() == Direction.EAST && !side.isInside(), "体积贴侧面时保留侧面");
        BlockHitResult buried = WorldContacts.volumeContact(new Vec3(0.5D, 0.5D, 0.5D), new Vec3(0.0D, 0.0D, 1.0D),
                2.0D, 2.0D, 2.0D, ground, BlockPos.ZERO, true);
        check(buried != null && buried.isInside(), "埋进方块时不伪造外表面");
        check(WorldContacts.nearestVisible(center, List.of(buried), List.of(ground)) == null, "埋入时不另取脚下");
        check(WorldContacts.volumeContact(center, Vec3.ZERO, 0.0D, 0.0D, 0.0D, ground, BlockPos.ZERO, true) == null,
                "零长线段不是静止体积");
        check(WorldContacts.stationaryShape(false, 0.0D, 2.0D, 2.0D, 2.0D), "原地真实体积走静止采样");
        check(!WorldContacts.stationaryShape(false, 0.25D, 2.0D, 2.0D, 2.0D), "移动弹丸不改走静止采样");
        check(!WorldContacts.admitsStationary(true, true, false), "首个实体命中后不再起垄");
        check(!WorldContacts.admitsStationary(true, false, true), "寿命结束不补脚下");
        check(!WorldContacts.admitsStationary(false, false, false), "已用掉的接触不再采样");
        check(WorldContacts.volumeContact(center, Vec3.ZERO, 2.0D, 2.0D, 2.0D, ground, BlockPos.ZERO, false) == null,
                "未加载方块不采样");
        AABB near = new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
        AABB far = new AABB(2.0D, 0.0D, 0.0D, 3.0D, 1.0D, 1.0D);
        BlockHitResult nearHit = WorldContacts.volumeContact(new Vec3(0.5D, 1.2D, 0.5D), Vec3.ZERO,
                1.0D, 1.0D, 1.0D, near, BlockPos.ZERO, true);
        BlockHitResult farHit = WorldContacts.volumeContact(new Vec3(1.5D, 0.5D, 0.5D), Vec3.ZERO,
                2.0D, 2.0D, 2.0D, far, new BlockPos(2, 0, 0), true);
        BlockHitResult chosen = WorldContacts.nearestVisible(new Vec3(1.0D, 0.5D, 0.5D), List.of(farHit, nearHit),
                List.of(far, near));
        check(chosen == nearHit, "近墙挡住后面的方块");
    }

    private static void paths() {
        check(WorldContacts.firstSurface(1.0D, 4.0D, 9.0D, true) == Surface.ENTITY, "实体先于墙和水");
        check(WorldContacts.firstSurface(Double.POSITIVE_INFINITY, 1.0D, 4.0D, true) == Surface.SOLID, "墙挡住后面的水");
        check(WorldContacts.firstSurface(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 1.0D, true) == Surface.WATER,
                "第一有效面可以是水");
        check(WorldContacts.firstSurface(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 1.0D, false) == Surface.NONE,
                "非水流体不算水面");
        check(!WorldContacts.withinWaterReach(WorldContacts.WATER_REACH * WorldContacts.WATER_REACH + 0.1D),
                "水面探测有界");
        BlockPos cell = new BlockPos(4, 8, 6);
        Vec3 point = new Vec3(4.4D, 9.0D, 6.6D);
        Vec3 start = WorldContacts.supportProbeStart(cell, Direction.UP, point);
        Vec3 end = WorldContacts.supportProbeEnd(cell, Direction.UP, point);
        check(start != null && end != null && start.y > end.y && end.y > cell.getY(), "陨岩只向下复核原格");
        check(WorldContacts.supportProbeStart(cell, Direction.EAST, point) == null, "侧面不另找顶面");
        check(WorldContacts.sameRemainingTop(cell, Direction.UP, cell, Direction.UP, new Vec3(4.4D, 9.0D, 6.6D), true, false),
                "原格仍在的顶面可派发");
        check(!WorldContacts.sameRemainingTop(cell, Direction.UP, cell.below(), Direction.UP, new Vec3(4.4D, 8.0D, 6.6D), true, false),
                "挖空后不猜下一格");
        check(!WorldContacts.sameRemainingTop(cell, Direction.UP, cell, Direction.EAST, new Vec3(5.0D, 8.5D, 6.6D), true, false),
                "改成侧面后不补热地");
        check(!WorldContacts.sameRemainingTop(cell, Direction.UP, cell, Direction.UP, new Vec3(4.4D, 9.0D, 6.6D), true, true),
                "埋进方块不算改地后的顶面");
        check(!WorldContacts.sameRemainingTop(cell, Direction.UP, cell, Direction.UP, new Vec3(4.4D, 9.0D, 6.6D), false, false),
                "同一命中只复核一次");
    }

    private static void occlusion() {
        Vec3 beamStart = Vec3.ZERO;
        Vec3 beamEnd = new Vec3(6.0D, 0.0D, 0.0D);
        AABB body = new AABB(2.6D, -0.5D, -0.5D, 3.4D, 0.5D, 0.5D);
        double geometric = ContactOcclusion.segmentHitSqr(beamStart, beamEnd, body, 0.0D, 0.0D);
        double staleDamage = Double.POSITIVE_INFINITY;
        double used = ContactOcclusion.occlusionSqr(geometric, staleDamage);
        check(geometric > 4.0D && geometric < 9.1D, "热光束前方约 3 格的实体有几何距离");
        check(WorldContacts.firstSurface(used, 36.0D, 36.0D, true) == Surface.ENTITY,
                "下一拍没有新伤害时间，3 格实体仍挡住 6 格水墙");
        check(ContactOcclusion.occlusionSqr(Double.POSITIVE_INFINITY, 0.0D) == Double.POSITIVE_INFINITY,
                "只剩伤害时间或一次性账本时不能遮挡");
        check(WorldContacts.firstSurface(ContactOcclusion.occlusionSqr(Double.POSITIVE_INFINITY, 0.0D), 36.0D, 36.0D, true)
                == Surface.SOLID, "待结算同拍没有几何就不派到实体后面");
        check(ContactOcclusion.occlusionSqr(geometric, 0.0D) == geometric, "本拍扣血也不能改写几何距离");
        double tied = ContactOcclusion.segmentHitSqr(beamStart, new Vec3(8.0D, 0.0D, 0.0D),
                new AABB(6.0D, -0.5D, -0.5D, 7.0D, 0.5D, 0.5D), 0.0D, 0.0D);
        check(WorldContacts.firstSurface(tied, tied, tied, true) == Surface.ENTITY, "实体和墙同距时实体优先");
        check(ContactOcclusion.segmentHitSqr(beamStart, beamEnd, new AABB(8.0D, 0.0D, 0.0D, 9.0D, 1.0D, 1.0D), 0.0D, 0.0D)
                == Double.POSITIVE_INFINITY, "实体离开线段后不再遮挡");
        check(WorldContacts.firstSurface(Double.POSITIVE_INFINITY, 36.0D, 36.0D, true) == Surface.SOLID,
                "实体离开后可以恢复墙或水");
        Vec3 center = new Vec3(0.5D, 3.2D, 0.5D);
        AABB bounds = new AABB(0.0D, 0.0D, 0.0D, 1.0D, 4.0D, 1.0D);
        Vec3 probe = ContactOcclusion.waterProbeStart(center);
        Vec3 probeEnd = ContactOcclusion.waterProbeEnd(center, bounds);
        check(probe != null && probe.y == center.y && probe.y < bounds.maxY, "静止取水从体积中心开始");
        check(probeEnd != null && probeEnd.y == bounds.minY, "静止取水只向下看到体积底");
        AABB ceiling = new AABB(0.0D, 2.0D, 0.0D, 1.0D, 3.0D, 1.0D);
        Vec3 water = new Vec3(0.5D, 0.8D, 0.5D);
        check(!ContactOcclusion.reachesWater(center, water, List.of(ceiling), true), "天花板挡住中心下方的水");
        check(ContactOcclusion.reachesWater(center, water, List.of(), true), "没有实心时中心可以看见水");
        check(!ContactOcclusion.reachesWater(center, water, List.of(), false), "沿程未加载看不见水");
        check(!ContactOcclusion.loadedBetween(center, water, pos -> pos.getY() != 1), "中间有未加载格就中断");
        check(ContactOcclusion.loadedBetween(center, water, pos -> true), "沿程都加载才允许水面");
    }

    private static void eligibility() {
        boolean needle = ContactOcclusion.sealsBehindEntity(false, false, false, 0, false, false);
        Surface needleFirst = ContactOcclusion.choose(true, true, false, 1.0D, 4.0D, 0.25D, true);
        check(needle && needleFirst == Surface.ENTITY, "普通金针先碰活物不听脉");
        check(ContactOcclusion.sealOnEntity(needleFirst, needle), "金针由此关闭后面的矿面");
        check(ContactOcclusion.choose(true, true, false, 4.0D, 4.0D, 1.0D, true) == Surface.ENTITY,
                "金针和矿面同距时不听脉");
        check(ContactOcclusion.choose(true, true, false, 9.0D, 1.0D, 0.25D, true) == Surface.SOLID,
                "矿面更近时金针仍听脉");
        check(ContactOcclusion.choose(true, true, false, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 1.0D, true)
                == Surface.NONE, "非火金针不把水当成触地");
        boolean splitOrb = ContactOcclusion.sealsBehindEntity(false, false, false, 0, false, false);
        Surface pending = ContactOcclusion.choose(true, true, true, 9.0D, 36.0D, 36.0D, true);
        check(splitOrb && ContactOcclusion.sealOnEntity(pending, splitOrb), "待结算分裂火球首个实体关闭触地");
        check(!ContactOcclusion.contactOpen(true, false, 0, true, 20L), "关闭后跨拍不再补后方墙或水");
        check(ContactOcclusion.choose(true, false, true, Double.POSITIVE_INFINITY, 1.0D, 1.0D, true) == Surface.NONE,
                "资格关闭后即使实体已离开也不派发");
        boolean beam = ContactOcclusion.sealsBehindEntity(true, false, false, 10, false, false);
        check(!beam && !ContactOcclusion.sealOnEntity(Surface.ENTITY, beam), "光束被挡住时不永久关闭");
        check(!ContactOcclusion.contactOpen(true, true, 10, true, 9L), "光束间隔未到不恢复");
        check(ContactOcclusion.contactOpen(true, true, 10, true, 10L), "活体离开后光束按旧间隔恢复");
        check(!ContactOcclusion.sealsBehindEntity(false, false, false, 0, true, false), "贯穿弹丸不关死后续触地");
        check(!ContactOcclusion.sealsBehindEntity(false, false, false, 0, false, true), "保持飞行的弹丸不关死后续触地");
    }

    private static void traversal() {
        Vec3 diagonalFrom = new Vec3(0.5D, 5.5D, 0.5D);
        Vec3 diagonalTo = new Vec3(1.5D, 5.5D, 1.5D);
        BlockPos diagonalStart = new BlockPos(0, 5, 0);
        BlockPos diagonalCorner = new BlockPos(0, 5, 1);
        BlockPos diagonalWall = new BlockPos(1, 5, 1);
        List<BlockPos> diagonal = ContactOcclusion.clipCells(diagonalFrom, diagonalTo);
        check(diagonal.contains(diagonalStart) && diagonal.contains(diagonalCorner) && diagonal.contains(diagonalWall),
                "短斜线按裁剪顺序经过角点第三格");
        check(!ContactOcclusion.loadedBetween(diagonalFrom, diagonalTo,
                pos -> pos.equals(diagonalStart) || pos.equals(diagonalWall)),
                "只加载两端会漏掉斜线第三格");
        int[] reads = {0};
        check(!ContactOcclusion.loadedBetween(diagonalFrom, diagonalTo, pos -> {
            reads[0]++;
            return !pos.equals(diagonalCorner);
        }), "未加载的角点挡住后面的墙");
        check(reads[0] == diagonal.indexOf(diagonalCorner) + 1, "未加载先退，不再读墙后");
        check(ContactOcclusion.loadedBetween(diagonalFrom, diagonalTo, pos -> true), "沿途都加载时保留这一次合法裁剪");

        List<BlockPos> negative = ContactOcclusion.clipCells(
                new Vec3(-0.2D, 4.5D, -0.2D), new Vec3(-1.8D, 4.5D, -1.8D));
        check(negative.contains(new BlockPos(-1, 4, -1)) && negative.contains(new BlockPos(-1, 4, -2))
                && negative.contains(new BlockPos(-2, 4, -2)), "负坐标向下取整并经过第三格");
        BlockPos originCorner = new BlockPos(-1, 8, 0);
        check(ContactOcclusion.clipCells(new Vec3(-0.5D, 8.5D, -0.5D), new Vec3(0.5D, 8.5D, 0.5D)).contains(originCorner),
                "越过原点的斜线经过另一区块的角点");
        check(!ContactOcclusion.loadedBetween(new Vec3(-0.5D, 8.5D, -0.5D), new Vec3(0.5D, 8.5D, 0.5D),
                pos -> !pos.equals(originCorner)), "原点缝上的第三格未加载就不能裁剪");

        BlockPos seamCorner = new BlockPos(15, 70, 16);
        Vec3 seamFrom = new Vec3(15.5D, 70.5D, 15.5D);
        Vec3 seamTo = new Vec3(16.5D, 70.5D, 16.5D);
        check(ContactOcclusion.clipCells(seamFrom, seamTo).contains(seamCorner), "区块缝斜线经过第三个区块");
        int cornerChunkX = seamCorner.getX() >> 4;
        int cornerChunkZ = seamCorner.getZ() >> 4;
        check(!(cornerChunkX == 0 && cornerChunkZ == 0) && !(cornerChunkX == 1 && cornerChunkZ == 1),
                "第三格不在起点或终点的区块里");
        check(!ContactOcclusion.loadedBetween(seamFrom, seamTo, pos -> !pos.equals(seamCorner)), "区块缝第三格未加载就整段放弃");

        List<BlockPos> flat = ContactOcclusion.clipCells(new Vec3(0.5D, 5.0D, 0.5D), new Vec3(1.5D, 5.0D, 1.5D));
        check(flat.contains(new BlockPos(0, 5, 1)) && flat.size() <= 6, "整数高度不会把斜线步进走飞");

        int[] samples = {0};
        check(!ContactOcclusion.loadedBetween(new Vec3(0.5D, 1.0D, 0.5D), new Vec3(Double.NaN, 1.0D, 0.5D), pos -> {
            samples[0]++;
            return true;
        }) && samples[0] == 0, "非数坐标先拒绝，不采样");
        samples[0] = 0;
        Vec3 tooFar = new Vec3(0.5D + ContactOcclusion.CLIP_SPAN_LIMIT + 2.0D, 0.5D, 0.5D);
        check(!ContactOcclusion.loadedBetween(new Vec3(0.5D, 0.5D, 0.5D), tooFar, pos -> {
            samples[0]++;
            return true;
        }) && samples[0] == 0, "超出跨度先限量，不逐格采样");
        check(ContactOcclusion.clipCells(new Vec3(0.5D, 0.5D, 0.5D), tooFar).isEmpty(), "异常长度不交出半截路径");
        check(ContactOcclusion.loadedBetween(new Vec3(0.5D, 0.5D, 0.5D), new Vec3(16.5D, 0.5D, 0.5D), pos -> true),
                "水面距离内的直线仍可预检");
        samples[0] = 0;
        check(ContactOcclusion.loadedBetween(new Vec3(1.0D, 2.0D, 3.0D), new Vec3(1.0D, 2.0D, 3.0D), pos -> {
            samples[0]++;
            return false;
        }) && samples[0] == 0, "零长度与原版一样不读方块");

        AABB volume = new AABB(0.1D, 0.1D, 0.1D, 0.9D, 0.9D, 0.9D);
        BlockPos volumeCorner = new BlockPos(-1, -1, -1);
        BlockPos volumeFace = new BlockPos(-1, -1, 0);
        check(ContactOcclusion.loadedVolume(volume, pos -> !pos.equals(volumeCorner)), "碰撞游标的角点不参加读取");
        check(!ContactOcclusion.loadedVolume(volume, pos -> !pos.equals(new BlockPos(0, 0, 0))), "体积内部未加载就不采样");
        samples[0] = 0;
        check(!ContactOcclusion.loadedVolume(volume, pos -> {
            samples[0]++;
            return !pos.equals(volumeFace);
        }) && samples[0] == 1, "体积碰到第一个未加载面就退出");
        samples[0] = 0;
        check(!ContactOcclusion.loadedVolume(new AABB(0.0D, 0.0D, 0.0D, 80.0D, 80.0D, 80.0D), pos -> {
            samples[0]++;
            return true;
        }) && samples[0] == 0, "过大的静止体积先限量");
        check(ContactOcclusion.loadedVolume(volume, pos -> true), "已加载的小体积仍可采样");
    }

    private static void check(boolean passed, String label) {
        assertions++;
        if (!passed) {
            throw new IllegalStateException(label);
        }
    }
}
