package com.bslx.XueXiMod.worldinteraction;

import java.util.ArrayList;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * 热地纯裁决。不碰世界、方块、实体、配置和 Gradle。
 * 运行：java -cp <含本类与 HeatPlans 的编译输出> com.bslx.XueXiMod.worldinteraction.WorldHeatCheck
 */
public final class WorldHeatCheck {
    private static int checks;
    private static int failures;

    private WorldHeatCheck() {
    }

    public static void main(String[] arguments) {
        contact();
        materials();
        duration();
        copies();
        overlapAndSeeds();
        hurtGate();
        surfaces();
        stages();
        columnMatrix();
        custody();
        bounds();
        stay();
        grassPhases();
        capacity();
        focus();
        seam();
        System.out.println("断言 " + checks + " 失败 " + failures);
        System.out.println("未运行：真实触地、流体读取、粒子、伤害入账、浅洼消耗、配置加载、Gradle 与游戏。接缝和清理只核对源码。");
        if (failures != 0) {
            System.exit(1);
        }
    }

    private static void contact() {
        UUID member = UUID.randomUUID();
        check(HeatPlans.acceptsContact(true, true, 1, member), "一档已派发可接");
        check(HeatPlans.acceptsContact(true, true, 2, member), "二档已派发可接");
        check(HeatPlans.acceptsContact(true, true, 3, member), "三档已派发可接");
        check(!HeatPlans.acceptsContact(false, true, 3, member), "未声明的三档不接");
        check(!HeatPlans.acceptsContact(false, true, 1, member), "旧火场和未声明接触不接");
        check(!HeatPlans.acceptsContact(true, false, 3, member), "自动轮不接");
        check(!HeatPlans.acceptsContact(true, true, 0, member), "零档不接");
        check(!HeatPlans.acceptsContact(true, true, 4, member), "超档不接");
        check(!HeatPlans.acceptsContact(true, true, 3, null), "没有成员不接");
    }

    private static void materials() {
        check(HeatPlans.plan(HeatPlans.Material.GRASS, 1, false).kind() == HeatPlans.Kind.OPEN_FIRE, "凡胎草地明火");
        check(HeatPlans.plan(HeatPlans.Material.SOIL, 1, false).kind() == HeatPlans.Kind.SCORCH, "凡胎干土只留焦痕");
        check(HeatPlans.plan(HeatPlans.Material.SOIL, 1, true).kind() == HeatPlans.Kind.HOT_SOIL, "灼地后干土发烫");
        check(HeatPlans.plan(HeatPlans.Material.ROCK, 1, true).kind() == HeatPlans.Kind.EMBER, "灼地后普通岩余温");
        check(HeatPlans.plan(HeatPlans.Material.ROCK, 2, false).kind() == HeatPlans.Kind.SPARK, "未领悟岩石只冒火星");
        check(HeatPlans.plan(HeatPlans.Material.ROCK, 3, false).kind() == HeatPlans.Kind.HOT_ROCK, "化境灼红岩石");
        check(HeatPlans.plan(HeatPlans.Material.SOIL, 3, false).kind() == HeatPlans.Kind.HOT_SOIL, "化境干土也发烫");
        check(HeatPlans.plan(HeatPlans.Material.SOIL, 2, false).kind() == HeatPlans.Kind.SCORCH, "未学灼地时二档不烫干土");
        check(HeatPlans.plan(HeatPlans.Material.SOIL, 2, true).kind() == HeatPlans.Kind.HOT_SOIL, "灼地后二档干土发烫");
        check(HeatPlans.plan(HeatPlans.Material.ROCK, 2, true).kind() == HeatPlans.Kind.EMBER, "灼地后二档岩石只余温");
        check(HeatPlans.plan(HeatPlans.Material.DEEPSLATE, 2, true).kind() == HeatPlans.Kind.SPARK, "通玄深板岩不留热");
        check(HeatPlans.plan(HeatPlans.Material.DEEPSLATE, 3, false).kind() == HeatPlans.Kind.HOT_ROCK, "化境灼红深板岩");
        HeatPlans.Plan steam = HeatPlans.plan(HeatPlans.Material.WATER, 2, true);
        check(steam.kind() == HeatPlans.Kind.STEAM && !steam.evaporateShallow() && !steam.persistent(), "二档灼地水面仍只冒白汽");
        check(!HeatPlans.plan(HeatPlans.Material.WATER, 1, false).evaporateShallow(), "凡胎水面只冒白汽");
        check(HeatPlans.plan(HeatPlans.Material.WATER, 1, false).damage() == 0, "水面白汽不造成伤害");
        check(!HeatPlans.plan(HeatPlans.Material.WATER, 3, true).persistent(), "水面不留下热地");
        check(HeatPlans.plan(HeatPlans.Material.OTHER, 3, true).kind() == HeatPlans.Kind.NONE, "未知材质不留热");
        check(HeatPlans.fromTokens(true, true, true, true, true) == HeatPlans.Material.WATER, "水优先于其他材质");
        check(HeatPlans.fromTokens(false, true, true, true, true) == HeatPlans.Material.DEEPSLATE, "深板岩优先于岩石");
    }

    private static void surfaces() {
        check(!HeatPlans.rejectsSurface(true, true, false), "原版水面不被拒绝");
        check(HeatPlans.rejectsSurface(false, true, false), "含水方块和未知液体不留热");
        check(HeatPlans.rejectsSurface(true, true, true), "世界边界外不留热");
        check(!HeatPlans.rejectsSurface(false, false, false), "干燥固体可以判定");
        check(!HeatPlans.spendsShallow(true, false), "联动关闭不消耗浅洼");
        check(!HeatPlans.spendsShallow(false, true), "没有蒸发请求不消耗浅洼");
        check(HeatPlans.spendsShallow(true, true), "试行且请求蒸发才允许消耗");
        check(HeatPlans.strongestIndex(new int[] {1, 3, 2}) == 1, "同刻多格先取最高伤害");
        check(HeatPlans.strongestIndex(new int[] {2, 2}) == 0, "同伤害不让后格抢先");
        check(HeatPlans.strongestIndex(new int[0]) == -1, "没有热面就没有结算");
    }

    private static void stages() {
        check(HeatPlans.plan(HeatPlans.Material.GRASS, 1, false).damage() == 1, "凡胎只有草地造成伤害");
        check(HeatPlans.plan(HeatPlans.Material.SOIL, 1, false).damage() == 0, "凡胎干土无伤");
        check(HeatPlans.plan(HeatPlans.Material.ROCK, 1, false).damage() == 0, "凡胎岩石无伤");
        check(HeatPlans.plan(HeatPlans.Material.DEEPSLATE, 1, false).damage() == 0, "凡胎深板岩无伤");
        check(HeatPlans.plan(HeatPlans.Material.ROCK, 1, true).kind() == HeatPlans.Kind.EMBER, "灼地只把低阶岩石留成余温");
        check(HeatPlans.plan(HeatPlans.Material.ROCK, 2, true).kind() != HeatPlans.Kind.HOT_ROCK, "学会化境术也不抬升这一发");
        check(HeatPlans.plan(HeatPlans.Material.DEEPSLATE, 3, false).kind() == HeatPlans.Kind.HOT_ROCK, "这一发是化境才灼红深板岩");
    }

    private static void custody() {
        check(HeatPlans.surfaceOpen(true, true, true, true, true, true), "临时地形开着且未过期才存在");
        check(!HeatPlans.surfaceOpen(false, true, true, true, true, true), "临时地形关闭后当刻退役");
        check(!HeatPlans.surfaceOpen(true, false, true, true, true, true), "卸载后热面不存在");
        check(!HeatPlans.surfaceOpen(true, true, false, true, true, true), "世界外热面不存在");
        check(!HeatPlans.surfaceOpen(true, true, true, false, true, true), "边界外热面不存在");
        check(!HeatPlans.surfaceOpen(true, true, true, true, false, true), "材质变了热面不存在");
        check(!HeatPlans.surfaceOpen(true, true, true, true, true, false), "过期热面不存在");
        check(HeatPlans.casterReady(true, true, true, false, false, true), "同维在线主人可以灼伤");
        check(!HeatPlans.casterReady(false, true, true, false, false, true), "不在全服名单不能远程灼伤");
        check(!HeatPlans.casterReady(true, false, true, false, false, true), "换维不能远程灼伤或产种");
        check(!HeatPlans.casterReady(true, true, false, false, false, true), "死亡主人不能产种");
        check(!HeatPlans.casterReady(true, true, true, true, false, true), "旁观不能灼伤");
        check(!HeatPlans.casterReady(true, true, true, false, true, true), "失效主人不能灼伤");
        check(!HeatPlans.casterReady(true, true, true, false, false, false), "掉线不能灼伤");
        check(HeatPlans.targetReady(true, true, false), "同维活目标可打");
        check(!HeatPlans.targetReady(false, true, false), "目标换维不打");
        check(!HeatPlans.targetReady(true, false, false), "目标已死不打");
        check(!HeatPlans.targetReady(true, true, true), "目标已移除不打");
        check(!HeatPlans.mayBurn(false, true, true, true, true, 3), "已关闭热面不再灼伤");
        check(!HeatPlans.mayBurn(true, false, true, true, true, 3), "失效主人不再灼伤");
        check(!HeatPlans.mayBurn(true, true, false, true, true, 3), "失效目标不再灼伤");
        check(!HeatPlans.mayBurn(true, true, true, false, true, 3), "环境伤害关闭不再灼伤");
        check(!HeatPlans.mayBurn(true, true, true, true, false, 3), "共享间隔未到不再灼伤");
        check(!HeatPlans.mayBurn(true, true, true, true, true, 0), "无伤热面不打");
        check(!HeatPlans.mayCool(false, true), "已关闭热面不能被水消耗");
        check(HeatPlans.mayCool(true, true), "仍在的单面可以熄灭");
        check(!HeatPlans.mayCool(true, false), "重叠或产种仍禁消");
        for (HeatPlans.Retirement retirement : HeatPlans.Retirement.values()) {
            check(!(HeatPlans.replayHeat(retirement) && HeatPlans.extinguishOnce(retirement)), retirement + " 不重复表现");
        }
        check(!HeatPlans.replayHeat(HeatPlans.Retirement.QUENCH) && HeatPlans.extinguishOnce(HeatPlans.Retirement.QUENCH),
                "成功熄灭只一次白汽和灭火声");
        check(HeatPlans.replayHeat(HeatPlans.Retirement.END) && !HeatPlans.extinguishOnce(HeatPlans.Retirement.END),
                "自然结束不发灭火声");
        check(!HeatPlans.replayHeat(HeatPlans.Retirement.QUIET) && !HeatPlans.extinguishOnce(HeatPlans.Retirement.QUIET),
                "静默退出没有表现");

        HeatPlans.Plot rejected = new HeatPlans.Plot();
        HeatPlans.HurtGate rejectedGate = new HeatPlans.HurtGate();
        UUID rejectedTarget = UUID.randomUUID();
        check(HeatPlans.applyLanding(rejected, new HeatPlans.FaceSeen(), UUID.randomUUID(), HeatPlans.Kind.HOT_ROCK, 0L, 180, true),
                "拒伤前种火池还在");
        check(HeatPlans.mayBurn(true, true, true, true, rejectedGate.canAdmit(rejectedTarget, 20L, 60), rejected.damage()),
                "拒伤前允许询问");
        check(!HeatPlans.maySeed(false, true, true, true, true) && rejectedGate.canAdmit(rejectedTarget, 20L, 60)
                && rejected.seedLeft() == 3, "伤害没打中不扣冷却和种火");

        HeatPlans.Plot interrupted = new HeatPlans.Plot();
        HeatPlans.HurtGate interruptedGate = new HeatPlans.HurtGate();
        UUID interruptedTarget = UUID.randomUUID();
        check(HeatPlans.applyLanding(interrupted, new HeatPlans.FaceSeen(), UUID.randomUUID(), HeatPlans.Kind.HOT_SOIL, 0L, 120, true),
                "回调前热土额度还在");
        check(interruptedGate.commit(interruptedTarget, 40L, 60), "伤害已经打中才记间隔");
        check(!HeatPlans.maySeed(true, false, true, true, true) && interrupted.seedLeft() == 2, "回调拆掉热面后不再产种");
        check(!HeatPlans.mayBurn(true, true, true, true, interruptedGate.canAdmit(interruptedTarget, 40L, 60), 2),
                "同一目标这一刻不再继续受伤");

        HeatPlans.Plot kept = new HeatPlans.Plot();
        check(HeatPlans.applyLanding(kept, new HeatPlans.FaceSeen(), UUID.randomUUID(), HeatPlans.Kind.OPEN_FIRE, 0L, 60, true),
                "热面还在时可以产种");
        check(HeatPlans.maySeed(true, true, true, true, true) && kept.takeSeed() == 1 && kept.seedLeft() == 0,
                "有效落地仍按种火池给一份");

        int[] damage = {1, 3};
        int strongest = HeatPlans.strongestIndex(damage);
        HeatPlans.HurtGate shared = new HeatPlans.HurtGate();
        UUID sharedTarget = UUID.randomUUID();
        boolean strongClosed = !HeatPlans.mayBurn(false, true, true, true, shared.canAdmit(sharedTarget, 10L, 60), damage[strongest]);
        boolean weakOpen = HeatPlans.mayBurn(true, true, true, true, shared.canAdmit(sharedTarget, 10L, 60), damage[0]);
        check(strongest == 1 && strongClosed && weakOpen, "关掉的强面不占间隔，弱面仍可打");
    }

    private static void columnMatrix() {
        check(HeatPlans.FALLBACK_GRASS == 160 && HeatPlans.FALLBACK_SOIL == 120
                && HeatPlans.FALLBACK_ROCK == 180 && HeatPlans.FALLBACK_EMBER == 60, "寿命8、6、9秒和余温3秒");
        check(HeatPlans.band(1) == HeatPlans.Band.ONE, "一档保留自己的声明");
        check(HeatPlans.band(2) == HeatPlans.Band.TWO, "二档保留自己的声明");
        check(HeatPlans.band(3) == HeatPlans.Band.THREE, "三档保留自己的声明");
        check(HeatPlans.band(0) == null && HeatPlans.band(4) == null && HeatPlans.column(0, true) == null
                && HeatPlans.column(4, false) == null, "档外拒绝");
        check(HeatPlans.plan(HeatPlans.Material.GRASS, 0, true).kind() == HeatPlans.Kind.NONE, "零档没有热地");
        check(HeatPlans.plan(HeatPlans.Material.ROCK, 4, true).kind() == HeatPlans.Kind.NONE, "超档没有热地");
        check(HeatPlans.plan(null, 3, true).kind() == HeatPlans.Kind.NONE, "没有材质没有热地");
        HeatPlans.Material[] grounds = {
                HeatPlans.Material.GRASS, HeatPlans.Material.SOIL, HeatPlans.Material.ROCK,
                HeatPlans.Material.DEEPSLATE, HeatPlans.Material.WATER
        };
        for (int stage = 1; stage <= 3; stage++) {
            for (int flag = 0; flag < 2; flag++) {
                boolean scorch = flag == 1;
                HeatPlans.Column column = scorch && stage < 3 ? HeatPlans.Column.MYSTIC
                        : stage == 3 ? HeatPlans.Column.TRANSCENDENT : HeatPlans.Column.MORTAL;
                check(HeatPlans.column(stage, scorch) == column, stage + (scorch ? "档灼地列" : "档基础列"));
                for (HeatPlans.Material material : grounds) {
                    String name = stage + (scorch ? "档灼地" : "档未领悟") + material.name();
                    HeatPlans.Plan planned = HeatPlans.plan(material, stage, scorch);
                    check(planned.equals(HeatPlans.plan(material, column)), name + "按列取结果");
                    landed(planned, material, column, name);
                }
            }
        }
    }

    private static void landed(HeatPlans.Plan plan, HeatPlans.Material material, HeatPlans.Column column, String name) {
        HeatPlans.Kind kind = switch (material) {
            case GRASS -> HeatPlans.Kind.OPEN_FIRE;
            case SOIL -> column == HeatPlans.Column.MORTAL ? HeatPlans.Kind.SCORCH : HeatPlans.Kind.HOT_SOIL;
            case ROCK -> switch (column) {
                case MORTAL -> HeatPlans.Kind.SPARK;
                case MYSTIC -> HeatPlans.Kind.EMBER;
                case TRANSCENDENT -> HeatPlans.Kind.HOT_ROCK;
            };
            case DEEPSLATE -> column == HeatPlans.Column.TRANSCENDENT ? HeatPlans.Kind.HOT_ROCK : HeatPlans.Kind.SPARK;
            case WATER -> HeatPlans.Kind.STEAM;
            default -> HeatPlans.Kind.NONE;
        };
        int ticks = switch (kind) {
            case OPEN_FIRE -> HeatPlans.FALLBACK_GRASS;
            case HOT_SOIL -> HeatPlans.FALLBACK_SOIL;
            case EMBER -> HeatPlans.FALLBACK_EMBER;
            case HOT_ROCK -> HeatPlans.FALLBACK_ROCK;
            default -> 0;
        };
        int damage = switch (kind) {
            case OPEN_FIRE -> 1;
            case HOT_SOIL -> 2;
            case HOT_ROCK -> 3;
            default -> 0;
        };
        int seeds = switch (kind) {
            case OPEN_FIRE -> 1;
            case HOT_SOIL -> 2;
            case HOT_ROCK -> 3;
            default -> 0;
        };
        check(plan.kind() == kind && plan.damage() == damage && plan.fallbackTicks() == ticks
                && plan.persistent() == (ticks > 0) && !plan.evaporateShallow(), name + "结果寿命");
        check(HeatPlans.seedPool(kind) == seeds, name + "种火边界");
        HeatPlans.Plot seeded = new HeatPlans.Plot();
        boolean held = HeatPlans.applyLanding(seeded, new HeatPlans.FaceSeen(), UUID.randomUUID(), kind, 0L, Math.max(ticks, 1), true);
        if (ticks > 0) {
            check(held && seeded.expiry() == ticks && seeded.seedLeft() == seeds && seeded.seedMarked() == (seeds > 0),
                    name + "落地额度");
            HeatPlans.Plot plain = new HeatPlans.Plot();
            check(HeatPlans.applyLanding(plain, new HeatPlans.FaceSeen(), UUID.randomUUID(), kind, 0L, ticks, false)
                    && plain.seedLeft() == 0 && !plain.seedMarked(), name + "未携带不产种");
        } else {
            check(!held && seeded.seedLeft() == 0 && !seeded.seedMarked(), name + "瞬时不产种");
        }
        if (material == HeatPlans.Material.WATER) {
            check(kind == HeatPlans.Kind.STEAM && !HeatPlans.spendsShallow(plan.evaporateShallow(), true),
                    name + "只冒汽不反查浅洼");
        }
    }

    private static void duration() {
        check(HeatPlans.clampTicks(60, 60) == 60, "配置正值保留");
        check(HeatPlans.clampTicks(0, 120) == 120, "空配置回安全默认");
        check(HeatPlans.clampTicks(-8, 180) == 180, "负配置回安全默认");
        check(HeatPlans.clampTicks(Integer.MAX_VALUE, 60) == HeatPlans.TICK_CAP, "超长时限幅");
        check(HeatPlans.damageOf(HeatPlans.Kind.OPEN_FIRE) == 1, "草火热度 1");
        check(HeatPlans.damageOf(HeatPlans.Kind.HOT_SOIL) == 2, "热土完整停留额度 2");
        check(HeatPlans.damageOf(HeatPlans.Kind.HOT_ROCK) == 3, "灼岩完整停留额度 3");
        check(HeatPlans.damageOf(HeatPlans.Kind.EMBER) == 0, "余温完整停留无伤");
    }

    private static void stay() {
        check(HeatPlans.hopDamage(HeatPlans.Kind.OPEN_FIRE) == 1, "明火每跳 1 点");
        check(HeatPlans.hopDamage(HeatPlans.Kind.HOT_SOIL) == 1, "热土每跳 1 点");
        check(HeatPlans.hopDamage(HeatPlans.Kind.HOT_ROCK) == 1, "灼岩每跳 1 点");
        check(HeatPlans.hopDamage(HeatPlans.Kind.EMBER) == 0, "余温每跳无伤");
        check(walked(HeatPlans.Kind.OPEN_FIRE, HeatPlans.FALLBACK_GRASS) == 2, "草地从第 0 刻停满累计 2");
        check(walked(HeatPlans.Kind.HOT_SOIL, HeatPlans.FALLBACK_SOIL) == 2, "热土从第 0 刻停满累计 2");
        check(walked(HeatPlans.Kind.HOT_ROCK, HeatPlans.FALLBACK_ROCK) == 3, "灼岩从第 0 刻停满累计 3");
        check(walked(HeatPlans.Kind.EMBER, HeatPlans.FALLBACK_EMBER) == 0, "余温从第 0 刻停满累计 0");
        check(walked(HeatPlans.Kind.HOT_SOIL, HeatPlans.FALLBACK_SOIL)
                == HeatPlans.stayTotal(HeatPlans.Kind.HOT_SOIL, HeatPlans.FALLBACK_SOIL, HeatPlans.FALLBACK_HURT),
                "热土累计走的是生产门限");
        check(HeatPlans.stayTotal(HeatPlans.Kind.HOT_ROCK, HeatPlans.FALLBACK_ROCK, HeatPlans.FALLBACK_HURT) == 3,
                "灼岩不再打成 9 点");
        check(HeatPlans.stayTotal(HeatPlans.Kind.OPEN_FIRE, HeatPlans.FALLBACK_GRASS, HeatPlans.FALLBACK_HURT) == 2,
                "草地第 120 刻不再伤人");
        check(HeatPlans.rank(HeatPlans.Kind.HOT_ROCK) > HeatPlans.rank(HeatPlans.Kind.HOT_SOIL)
                && HeatPlans.rank(HeatPlans.Kind.HOT_SOIL) > HeatPlans.rank(HeatPlans.Kind.OPEN_FIRE)
                && HeatPlans.hopDamage(HeatPlans.Kind.HOT_ROCK) == HeatPlans.hopDamage(HeatPlans.Kind.OPEN_FIRE),
                "每跳相同仍按热度优先");
        check(HeatPlans.seedPool(HeatPlans.Kind.OPEN_FIRE) == 1 && HeatPlans.seedPool(HeatPlans.Kind.HOT_SOIL) == 2
                && HeatPlans.seedPool(HeatPlans.Kind.HOT_ROCK) == 3, "产种额度仍是 1、2、3");
        check(HeatPlans.faceOpen(true, true, true, false), "露天承托上热面可见");
        check(!HeatPlans.faceOpen(true, true, true, true), "上方覆液或实心碰撞挡住");
        check(!HeatPlans.faceOpen(true, false, true, false), "支撑失效后热面不可见");
        check(!HeatPlans.faceOpen(false, true, true, false), "支撑未加载不读");
        check(!HeatPlans.faceOpen(true, true, false, false), "上方未加载不读");
        check(HeatPlans.faceOpen(true, true, true, false), "原版火由调用方记成不挡");
    }

    private static int walked(HeatPlans.Kind kind, int duration) {
        HeatPlans.HurtGate gate = new HeatPlans.HurtGate();
        UUID target = UUID.randomUUID();
        HeatPlans.Plot plot = new HeatPlans.Plot();
        plot.place(kind, 0, duration, false, false);
        int hop = HeatPlans.hopDamage(kind);
        int total = 0;
        for (long now = 0L; now < duration; now++) {
            if (plot.priority(now) > 0 && gate.canAdmit(target, now, HeatPlans.FALLBACK_HURT)
                    && gate.commit(target, now, HeatPlans.FALLBACK_HURT)) {
                total += hop;
            }
        }
        return total;
    }

    private static void grassPhases() {
        HeatPlans.Plot grass = new HeatPlans.Plot();
        grass.place(HeatPlans.Kind.OPEN_FIRE, 0, 160, false, false);
        check(grass.priority(99) == 1 && !grass.weak(99), "第100刻仍旺燃");
        check(grass.weak(100) && grass.priority(100) == 0 && grass.priority(159) == 0, "尾焰不入伤害候选");
        check(grass.coolable(true, true, true, 159) && !grass.coolable(true, true, true, 160), "尾焰能消，截止后不能");
        check(!grass.weak(160) && !grass.weak(161), "过期无尾焰");
        check(HeatPlans.tail(HeatPlans.Kind.OPEN_FIRE, 1) == 0
                && HeatPlans.tail(HeatPlans.Kind.OPEN_FIRE, 8) == 3
                && HeatPlans.tail(HeatPlans.Kind.OPEN_FIRE, Integer.MAX_VALUE) == 60, "短时长和溢出");
        check(HeatPlans.tail(HeatPlans.Kind.HOT_SOIL, 120) == 0
                && HeatPlans.tail(HeatPlans.Kind.HOT_ROCK, 180) == 0, "仅草火衰减");
        HeatPlans.Plot fresh = new HeatPlans.Plot();
        fresh.place(HeatPlans.Kind.OPEN_FIRE, 99, 160, true, false);
        check(HeatPlans.strongestIndex(new int[]{grass.priority(100), fresh.priority(100)}) == 1,
                "尾焰不抢同格有效热面");
        check(!fresh.canSeed(199) && fresh.seedLeft() == 1 && fresh.canSeed(198), "尾焰即使池未耗也不产种");
        check(HeatPlans.room(511, 127, 63) && !HeatPlans.room(512, 0, 0)
                && !HeatPlans.room(0, 128, 0) && !HeatPlans.room(0, 0, 64), "三种热面上限");
    }

    private static void capacity() {
        HeatPlans.Capacity capacity = new HeatPlans.Capacity();
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        boolean admitted = true;
        for (int index = 0; index < 128; index++) {
            admitted &= capacity.reserve(owner, index % 64);
        }
        check(admitted && !capacity.reserve(owner, 0), "跨区块仍限制单人数量");
        check(!capacity.reserve(other, 64) && capacity.reserve(other, 0), "满区块不驱逐他人");
        capacity.release(other);
        check(!capacity.reserve(owner, 0), "其他玩家退出不释放本人的额度");
        capacity.release(owner);
        check(capacity.reserve(owner, 63) && !capacity.reserve(owner, 0), "卸载精确释放一份");
        for (int group = 0; group < 3; group++) {
            UUID player = UUID.randomUUID();
            for (int index = 0; index < 128; index++) {
                admitted &= capacity.reserve(player, index % 64);
            }
        }
        check(admitted && !capacity.reserve(other, 0), "跨玩家共享服务器额度");
        capacity.release(owner);
        check(capacity.reserve(other, 0), "退场释放服务器额度");
    }

    private static void focus() {
        UUID member = UUID.randomUUID();
        HeatPlans.Plot plot = new HeatPlans.Plot();
        plot.place(HeatPlans.Kind.EMBER, 0, 60, false, false);
        HeatPlans.Focus beam = new HeatPlans.Focus(40);
        HeatPlans.Focus copy = new HeatPlans.Focus(40);
        HeatPlans.Focus prolonged = new HeatPlans.Focus(400);
        HeatPlans.FlashBook memory = new HeatPlans.FlashBook(2);
        UUID owner = UUID.randomUUID();
        check(memory.claim(owner, member, 1, 0, prolonged.memory)
                && memory.claim(owner, member, 2, 1, beam.memory)
                && memory.reclaim(201) == 1 && !memory.claim(owner, member, 1, 400, prolonged.memory),
                "长束不续时，短期键仍独立回收");
        beam.bind(plot, member);
        check(beam.beat(plot, member, 0, 10) == 1 && beam.beat(plot, member, 0, 10) == 0, "同刻只计一拍");
        check(copy.beat(plot, member, 10, 10) == 0 && !copy.promote(plot, 10, 180, false), "副本不能拼拍");
        check(beam.beat(plot, member, 10, 10) == 2 && !beam.promote(plot, 10, 180, false), "第二拍不升格");
        check(beam.beat(plot, member, 20, 10) == 3 && beam.promote(plot, 20, 180, false)
                && plot.kind() == HeatPlans.Kind.HOT_ROCK && plot.expiry() == 200, "三拍升格重新起算");
        check(plot.coolable(true, true, true, 199) && !plot.overlap() && plot.seedLeft() == 0, "无附魔可单面消热");
        check(beam.beat(plot, member, 30, 10) == 0 && !beam.promote(plot, 30, 180, true)
                && plot.expiry() == 200 && plot.seedLeft() == 0, "不能续时补种");
        HeatPlans.Plot next = new HeatPlans.Plot();
        next.place(HeatPlans.Kind.EMBER, 0, 100, true, false);
        check(beam.beat(next, member, 30, 10) == 0, "熄灭后同坐标也不能沿用");
        beam.bind(next, member);
        check(beam.beat(next, member, 0, 0) == 0 && beam.beat(next, member, 0, 10) == 1, "无效间隔重置");
        check(beam.beat(next, member, 13, 10) == 1 && beam.beat(next, member, 25, 10) == 2, "间隔容差");
        beam.reset();
        check(beam.beat(next, member, 35, 10) == 1, "遮挡断拍");
        beam.finish(45);
        check(beam.beat(next, member, 46, 10) == 1, "权限失效断拍");
        check(beam.beat(next, UUID.randomUUID(), 56, 10) == 0, "异成员不能续拍");
        check(beam.beat(next, member, 60, 10) == 1 && beam.beat(next, member, 70, 10) == 2
                && beam.beat(next, member, 80, 10) == 3 && beam.promote(next, 80, 42, true)
                && next.expiry() == 122 && next.seedLeft() == 3 && !next.coolable(true, true, true, 90), "继承种火与自定义灼岩时长");
        HeatPlans.Plot shortLife = new HeatPlans.Plot();
        shortLife.place(HeatPlans.Kind.EMBER, 0, 20, false, false);
        beam.bind(shortLife, member);
        check(beam.beat(shortLife, member, 0, 10) == 1 && beam.beat(shortLife, member, 10, 10) == 2
                && beam.beat(shortLife, member, 20, 10) == 0 && !beam.promote(shortLife, 20, 180, false), "余温到期不升格");
    }

    private static void copies() {
        HeatPlans.FaceSeen members = new HeatPlans.FaceSeen();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        HeatPlans.Plot plot = new HeatPlans.Plot();
        check(HeatPlans.applyLanding(plot, members, first, HeatPlans.Kind.OPEN_FIRE, 100L, 60, false), "第一份落地");
        check(!HeatPlans.applyLanding(plot, members, first, HeatPlans.Kind.OPEN_FIRE, 110L, 60, true), "同成员复制不再积");
        check(HeatPlans.applyLanding(plot, members, second, HeatPlans.Kind.OPEN_FIRE, 120L, 60, false), "另一成员可积");
        check(plot.expiry() == 180L && !plot.seedMarked(), "同级取更晚到期且未产种");

        HeatPlans.FlashBook flashes = new HeatPlans.FlashBook();
        UUID owner = UUID.randomUUID();
        check(flashes.claim(owner, first, 7L, 100L, 200L), "同格首次闪现放行");
        check(!flashes.claim(owner, first, 7L, 120L, 200L), "记忆内复制被挡");
        check(flashes.claim(owner, first, 8L, 120L, 200L), "同成员换格放行");
        check(flashes.claim(owner, first, 7L, 300L, 200L), "记忆过后原格再放行");
    }

    private static void overlapAndSeeds() {
        HeatPlans.Plot plot = new HeatPlans.Plot();
        HeatPlans.FaceSeen members = new HeatPlans.FaceSeen();
        UUID weak = UUID.randomUUID();
        UUID strong = UUID.randomUUID();
        check(HeatPlans.applyLanding(plot, members, weak, HeatPlans.Kind.EMBER, 10L, 60, true), "余温落地");
        check(plot.seedLeft() == 0, "余温不产种");
        check(HeatPlans.applyLanding(plot, members, strong, HeatPlans.Kind.HOT_ROCK, 20L, 180, true), "强热覆盖");
        check(plot.kind() == HeatPlans.Kind.HOT_ROCK && plot.seedLeft() == 3, "只按最终热面限额");
        check(plot.overlap(), "两个成员算重叠");
        check(!plot.coolable(true, true, true, 30L), "重叠禁消");
        check(plot.takeSeed() == 1 && plot.seedLeft() == 2, "一次只取一份种");
        check(!plot.coolable(true, true, true, 30L), "产种后仍禁消");
        check(HeatPlans.applyLanding(plot, members, UUID.randomUUID(), HeatPlans.Kind.HOT_ROCK, 40L, 180, true), "强热再落");
        check(plot.seedLeft() == 2, "已消耗的种不回补");

        HeatPlans.Plot rising = new HeatPlans.Plot();
        HeatPlans.FaceSeen risingMembers = new HeatPlans.FaceSeen();
        check(HeatPlans.applyLanding(rising, risingMembers, UUID.randomUUID(), HeatPlans.Kind.OPEN_FIRE, 10L, 60, true),
                "明火先定产种额度");
        check(HeatPlans.applyLanding(rising, risingMembers, UUID.randomUUID(), HeatPlans.Kind.HOT_ROCK, 20L, 180, true),
                "后落的灼岩可升额");
        check(rising.seedLeft() == 3, "额度只升到更强的热面");

        HeatPlans.Plot single = new HeatPlans.Plot();
        check(HeatPlans.applyLanding(single, new HeatPlans.FaceSeen(), UUID.randomUUID(), HeatPlans.Kind.HOT_SOIL, 10L, 120, false),
                "单格热土落地");
        check(single.coolable(true, true, true, 20L), "单来源可消");
        single.setFaceShared(true);
        check(!single.coolable(true, true, true, 20L), "异主同格禁消");
        single.setFaceShared(false);
        check(!single.coolable(false, true, true, 20L), "非顶面禁消");
        check(!single.coolable(true, false, true, 20L), "未加载禁消");
        check(!single.coolable(true, true, false, 20L), "材质变化禁消");
        check(!single.coolable(true, true, true, 130L), "过期禁消");
    }

    private static void hurtGate() {
        HeatPlans.HurtGate gate = new HeatPlans.HurtGate();
        UUID target = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        check(gate.canAdmit(target, 100L, 60), "伤害前只询问，不占冷却");
        check(gate.canAdmit(target, 100L, 60), "伤害失败可以立刻重试");
        check(gate.commit(target, 100L, 60), "伤害成功才记下冷却");
        check(!gate.canAdmit(target, 159L, 60), "同刻另一格或另一玩家不能再伤");
        check(gate.canAdmit(other, 120L, 60), "另一目标不受这扇门影响");
        check(!gate.commit(target, 120L, 60), "冷却期内不能再次记下");
        check(gate.canAdmit(target, 160L, 60), "满三秒后可再伤");
        check(gate.commit(target, 160L, 60), "满三秒后的成功会刷新冷却");
        check(!gate.canAdmit(target, 150L, 60), "时钟倒退不放行");
        check(!gate.canAdmit(null, 200L, 60), "没有目标不放行");
        check(!gate.commit(null, 200L, 60), "没有目标不能记冷却");
        gate.discardExpired(220L, 60);
        check(gate.canAdmit(target, 220L, 60) && gate.commit(target, 220L, 60), "过期门限清掉后重新放行");
    }

    private static void bounds() {
        UUID owner = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        HeatPlans.FaceSeen seen = new HeatPlans.FaceSeen();
        HeatPlans.Plot plot = new HeatPlans.Plot();
        check(HeatPlans.applyLanding(plot, seen, member, HeatPlans.Kind.OPEN_FIRE, 100L, 60, false), "同一面可以持续刷新");
        check(plot.expiry() == 160L && !plot.seedMarked() && plot.coolable(true, true, true, 120L), "单来源刷新前仍可消");
        check(!HeatPlans.applyLanding(plot, seen, member, HeatPlans.Kind.OPEN_FIRE, 299L, 60, true), "记忆内同源副本不刷新");
        check(plot.expiry() == 160L && plot.seedLeft() == 0, "副本不产种也不延时");
        check(HeatPlans.applyLanding(plot, seen, member, HeatPlans.Kind.OPEN_FIRE, 300L, 60, true), "记忆过后同一来源可再刷新");
        check(plot.expiry() == 360L && plot.seedLeft() == 0 && !plot.overlap(), "再刷新不重复产种，也不算重叠");

        HeatPlans.FaceSeen shared = new HeatPlans.FaceSeen(2);
        HeatPlans.Plot sharedPlot = new HeatPlans.Plot();
        check(HeatPlans.applyLanding(sharedPlot, shared, member, HeatPlans.Kind.OPEN_FIRE, 0L, 180, false), "重叠面前一次落地");
        check(HeatPlans.applyLanding(sharedPlot, shared, other, HeatPlans.Kind.OPEN_FIRE, 10L, 60, true), "另一个来源形成重叠");
        long expiry = sharedPlot.expiry();
        int seeds = sharedPlot.seedLeft();
        check(shared.reclaim(1000L) >= 1 && shared.size() == 0, "过期成员记忆可回收");
        check(shared.overlapped() && sharedPlot.overlap() && sharedPlot.expiry() == expiry && sharedPlot.seedLeft() == seeds,
                "回收不驱逐热面，也不取消重叠");
        check(!sharedPlot.coolable(true, true, true, 20L), "重叠面回收后仍禁消");

        HeatPlans.FlashBook flashes = new HeatPlans.FlashBook(2);
        check(flashes.claim(owner, member, 1L, 0L, 10L), "闪现容量内放行");
        check(flashes.claim(owner, other, 1L, 0L, 100L), "另一成员另记一笔");
        check(!flashes.claim(owner, UUID.randomUUID(), 2L, 0L, 10L) && flashes.size() == 2, "满员不挤掉仍有效的去重");
        check(flashes.reclaim(10L) == 1 && flashes.size() == 1, "只回收到期的最旧记录");
        check(!flashes.claim(owner, other, 1L, 10L, 100L), "未到期的相邻记录还在");
        check(flashes.claim(owner, member, 1L, 10L, 10L), "到期边界可以重新占用");

        HeatPlans.ChunkBook overworld = new HeatPlans.ChunkBook();
        HeatPlans.ChunkBook nether = new HeatPlans.ChunkBook();
        check(overworld.add(owner, 1, 64, 1), "主世界第一面入索引");
        check(overworld.add(other, 3, 70, 4), "同区块另一面入索引");
        check(overworld.add(owner, 20, 64, 1), "相邻区块单独索引");
        check(nether.add(owner, 1, 64, 1), "下界同一坐标单独索引");
        List<HeatPlans.ChunkBook.Face> removed = overworld.removeChunk(0, 0);
        check(removed.size() == 2 && overworld.facesIn(0, 0) == 0 && overworld.facesIn(1, 0) == 1,
                "卸载只取走该区块");
        check(nether.facesIn(0, 0) == 1 && nether.chunks() == 1, "卸载不碰到另一维度");
        check(overworld.remove(owner, 20, 64, 1) && overworld.chunks() == 0, "单面退出不带走别的区块");
    }

    private static void seam() {
        String heat = text("src/main/java/com/bslx/XueXiMod/worldinteraction/WorldHeat.java");
        String runtime = text("src/main/java/com/bslx/XueXiMod/worldinteraction/HeatRuntime.java");
        String plans = text("src/main/java/com/bslx/XueXiMod/worldinteraction/HeatPlans.java");
        check(heat.contains("HeatRuntime.SHARED.accept(impact)"), "hit 直接进热地");
        check(heat.contains("return HeatRuntime.SHARED.hot("), "hot 直接读热地");
        check(heat.contains("return HeatRuntime.SHARED.cool("), "cool 直接消热地");
        check(heat.contains("boolean canCool("), "canCool 先看能不能消");
        check(!heat.contains("bind") && !heat.contains("WorldSurface") && !heat.contains("HeatContact"), "公共入口不再注册");
        check(!runtime.contains("WorldSurface") && !runtime.contains("HeatContact ") && !runtime.contains("shallow("), "热地不挂空接口");
        check(runtime.contains("worldHeatContact()"), "运行时只认 T 的触地声明");
        check(!plans.contains("fire_orb") && !plans.contains("fire_meteorite") && !plans.contains("Set.of"), "裁决不再自带术式名单");
        check(!Files.exists(Path.of("src/main/java/com/bslx/XueXiMod/worldinteraction/HeatContact.java")), "空触地接口已去掉");
        int hurt = runtime.indexOf(".hurt(");
        int commit = runtime.indexOf("hurts.commit(");
        int burnGate = runtime.indexOf("HeatPlans.mayBurn(");
        int seedGate = runtime.indexOf("HeatPlans.maySeed(");
        int seed = runtime.indexOf("takeSeed()");
        check(hurt >= 0 && commit > hurt && seed > commit, "冷却和产种都在伤害成功之后");
        check(burnGate >= 0 && burnGate < hurt && commit < seedGate && seedGate < seed, "出手前复核，失效后不再产种");
        check(runtime.contains("canAdmit(") && !runtime.contains("tryAdmit"), "失败询问不写冷却");
        check(!runtime.contains("discardExpired("), "不每刻清整张冷却表");
        check(runtime.contains("offers.sort"), "同刻先结算更强的热面");
        check(runtime.contains("WorldReactions.untrack(") && !runtime.contains(", false, now"), "失效改走精确移除");
        check(!runtime.contains("WorldWater") && !runtime.contains("consumeShallow"), "火不反向消耗浅洼");
        check(runtime.contains("TEMP_TERRAIN") && runtime.contains("ENV_DAMAGE"), "临时地形和环境伤害仍看配置");
        check(runtime.contains("HeatPlans.surfaceOpen("), "存在判定看临时地形总闸");
        check(runtime.contains("HeatPlans.casterReady(") && runtime.contains("getPlayer("), "主人按全服名单复核");
        check(runtime.contains("target.level()"), "目标复核所在维度");
        check(runtime.contains("HeatPlans.mayCool("), "关闭的热面不能走成功熄灭");
        check(runtime.contains("HeatPlans.replayHeat(") && runtime.contains("HeatPlans.extinguishOnce("), "熄灭表现分开裁决");
        check(count(runtime, "FIRE_EXTINGUISH") == 1, "成功熄灭只发一次灭火声");
        check(!runtime.contains(".setBlock(") && !runtime.contains("Blocks.FIRE") && !runtime.contains("SPREAD_FIRE"),
                "不放原版火也不蔓延");
        int ask = runtime.indexOf("boolean canCool(");
        int act = runtime.indexOf("boolean cool(");
        String askBody = ask >= 0 && act > ask ? runtime.substring(ask, act) : "";
        check(askBody.contains("coolable(") && !askBody.contains("discard(") && !askBody.contains("show(")
                && !askBody.contains("takeSeed") && !askBody.contains("untrack("), "canCool 只读");
        check(runtime.contains("private static boolean coolable("), "查询和熄灭用同一资格");
        check(runtime.contains("offer.hop()") && runtime.contains("right.priority()"), "每跳 1 点，排序仍看热度");
        check(runtime.contains("HeatSurfaces.exposed("), "落点和存在都看热面是否露着");
        check(runtime.contains("new HeatPlans.FlashBook()") && runtime.contains(".claim("), "闪现按键去重");
        check(runtime.contains("new HeatPlans.FaceSeen()"), "同面只留有界成员记忆");
        check(runtime.contains("heat.chunks.add("), "热面写入区块索引");
        check(!runtime.contains("removeIf") && !runtime.contains("claimFlash"), "落地不再扫整张闪现表");
        int unload = runtime.indexOf("void onChunkUnload");
        int levelUnload = runtime.indexOf("void onUnload");
        String chunkUnload = unload >= 0 && levelUnload > unload ? runtime.substring(unload, levelUnload) : "";
        check(chunkUnload.contains("LEVELS.get(level.dimension())") && chunkUnload.contains("removeChunk("),
                "区块卸载只取本维该区块");
        check(chunkUnload.contains("Discard.QUIET") && !chunkUnload.contains("getAllLevels")
                && !chunkUnload.contains("cells.values"), "卸载不全服扫描，未加载不重放热粒子");
        String surfaces = text("src/main/java/com/bslx/XueXiMod/worldinteraction/HeatSurfaces.java");
        check(surfaces.contains("rejectsSurface"), "含水和未知液体在材质层拒绝");
        check(surfaces.contains("faceOpen") && surfaces.contains("Blocks.FIRE") && surfaces.contains("SOUL_FIRE"),
                "原版火不挡热面");
        int supportLoaded = surfaces.indexOf("isLoaded(ground)");
        int supportRead = surfaces.indexOf("getBlockState(ground)");
        int aboveLoaded = surfaces.indexOf("isLoaded(above)");
        int aboveRead = surfaces.indexOf("getBlockState(above)");
        check(supportLoaded >= 0 && supportRead > supportLoaded && aboveLoaded >= 0 && aboveRead > aboveLoaded,
                "读块前先确认区块已加载");
    }

    private static int count(String text, String token) {
        int found = 0;
        int from = 0;
        while (from >= 0) {
            from = text.indexOf(token, from);
            if (from < 0) {
                break;
            }
            found += 1;
            from += token.length();
        }
        return found;
    }

    private static String text(String relative) {
        try {
            return Files.readString(Path.of(relative));
        } catch (Exception failure) {
            check(false, relative + " 读不到");
            return "";
        }
    }

    private static void check(boolean condition, String name) {
        checks += 1;
        if (!condition) {
            failures += 1;
            System.out.println("失败 " + name);
        }
    }
}
