package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.network.CastCooldownSyncPacket;
import com.bslx.XueXiMod.network.CooldownSnapshot;
import com.bslx.XueXiMod.network.IndependentCooldownRules;
import com.bslx.XueXiMod.shu.ModTechniques;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 冷却倒计时、白罩、载体匹配和断线清理。不启动 Forge。 */
public final class CastCooldownDisplayCheck {
    private static final UUID LEFT_STAFF = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID RIGHT_STAFF = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static int failures;

    private CastCooldownDisplayCheck() {
    }

    public static void main(String[] arguments) {
        expiry();
        fractionalTick();
        repeatedPacket();
        connectionClock();
        mask();
        matching();
        swapWithoutIdentity();
        executionOnly();
        heldWeapon();
        assemblyIndexes();
        lifecycle();
        if (failures != 0) {
            throw new IllegalStateException("cooldown display checks failed: " + failures);
        }
        System.out.println("PASS cast cooldown display");
    }

    private static void expiry() {
        for (int duration : new int[] {1, 3, 5, 10, 220}) {
            CastCooldownDisplay.Anchor anchor = new CastCooldownDisplay.Anchor(100L, 0D, true);
            CooldownSnapshot.Window window = new CooldownSnapshot.Window(100L, 100L + duration);
            check(CastCooldownDisplay.coverage(window, CastCooldownDisplay.shownTick(anchor, 0D)) == 1f,
                    duration + " tick 起点应仍在冷却");
            check(CastCooldownDisplay.coverage(window, CastCooldownDisplay.shownTick(anchor, duration - 0.25D)) > 0f,
                    duration + " tick 结束前应仍在冷却");
            check(CastCooldownDisplay.coverage(window, CastCooldownDisplay.shownTick(anchor, duration)) == 0f,
                    duration + " tick 无新包应自然到期");
            check(CastCooldownDisplay.shownTick(anchor, duration) == 100D + duration,
                    duration + " tick 应精确走到结束时刻");
        }
        CastCooldownDisplay.Anchor paused = new CastCooldownDisplay.Anchor(100L, 4D, true);
        check(CastCooldownDisplay.shownTick(paused, 4D) == 100D, "暂停时客户端 tick 不前进");
    }

    private static void fractionalTick() {
        CastCooldownDisplay.Anchor anchor = new CastCooldownDisplay.Anchor(100L, 0D, true);
        CooldownSnapshot.Window window = new CooldownSnapshot.Window(100L, 101L);
        float quarter = CastCooldownDisplay.coverage(window, CastCooldownDisplay.shownTick(anchor, 0.25D));
        float half = CastCooldownDisplay.coverage(window, CastCooldownDisplay.shownTick(anchor, 0.5D));
        float threeQuarters = CastCooldownDisplay.coverage(window, CastCooldownDisplay.shownTick(anchor, 0.75D));
        check(quarter == 0.75f, "1 tick 在 0.25 应覆盖四分之三");
        check(half == 0.5f, "1 tick 在 0.5 应覆盖一半");
        check(threeQuarters == 0.25f, "1 tick 在 0.75 应覆盖四分之一");
        check(quarter != half && half != threeQuarters && quarter != threeQuarters, "1 tick 三个采样点必须不同");
        check(CastCooldownDisplay.shownTick(anchor, 0.25D) == 100.25D, "显示时间不能截掉小数");
        check(CastCooldownDisplay.coveredPixels(16, quarter) == 12, "0.25 时白罩应按四分之三收");
        check(CastCooldownDisplay.coveredPixels(16, half) == 8, "0.5 时白罩应留一半");
        check(CastCooldownDisplay.coveredPixels(16, threeQuarters) == 4, "0.75 时白罩应留四分之一");
        CooldownSnapshot.Window ten = new CooldownSnapshot.Window(100L, 110L);
        CooldownSnapshot.Window longWindow = new CooldownSnapshot.Window(100L, 320L);
        check(CastCooldownDisplay.coverage(ten, CastCooldownDisplay.shownTick(anchor, 10D)) == 0f, "10 tick 无新包应自然到期");
        check(CastCooldownDisplay.coverage(longWindow, CastCooldownDisplay.shownTick(anchor, 220D)) == 0f,
                "220 tick 无新包应自然到期");
    }

    private static void repeatedPacket() {
        CastCooldownClient.clear();
        CooldownSnapshot first = new CooldownSnapshot(100L, 1L, List.of(), Map.of());
        CastCooldownClient.accept(new CastCooldownSyncPacket(2L, first), 0D);
        CastCooldownClient.accept(new CastCooldownSyncPacket(2L, first), 5D);
        check(CastCooldownClient.displayTick(5D) == 105D, "相同序号不应重置倒计时");
        CooldownSnapshot repeated = new CooldownSnapshot(100L, 1L, List.of(), Map.of());
        CastCooldownClient.accept(new CastCooldownSyncPacket(3L, repeated), 5D);
        check(CastCooldownClient.displayTick(5D) == 105D, "重复快照不应把倒计时拨回起点");
        check(CastCooldownClient.displayTick(8D) == 108D, "重复包之后应继续流逝");
        CooldownSnapshot ahead = new CooldownSnapshot(130L, 2L, List.of(), Map.of());
        CastCooldownClient.accept(new CastCooldownSyncPacket(4L, ahead), 8D);
        check(CastCooldownClient.displayTick(8D) == 130D, "更晚的服务端时间应向前对齐");
        CastCooldownClient.clear();
        check(CastCooldownClient.current() == null, "断线后快照应清空");
        check(CastCooldownClient.acceptedSequence() == -1L, "断线后序号应清空");
        check(CastCooldownClient.displayTick(20D) == 0D, "断线后旧锚不能继续计时");
    }

    private static void connectionClock() {
        CastCooldownClient.clear();
        CooldownSnapshot snapshot = new CooldownSnapshot(500L, 1L, List.of(), Map.of());
        CastCooldownClient.advanceConnectionTick(false);
        CastCooldownClient.accept(new CastCooldownSyncPacket(1L, snapshot));
        check(CastCooldownClient.shownConnectionTick() == 500D, "新连接的首个快照应按服务端时间锚定");
        CastCooldownClient.showFrameFraction(0.25f, false);
        check(CastCooldownClient.shownConnectionTick() == 500.25D, "同一连接的小数帧应继续前进");
        CastCooldownClient.advanceConnectionTick(true);
        CastCooldownClient.showFrameFraction(0.9f, true);
        CastCooldownClient.advanceConnectionTick(true);
        check(CastCooldownClient.shownConnectionTick() == 500.25D, "暂停不能推进整 tick，也不能吃掉冻结前的小数");
        CastCooldownClient.advanceConnectionTick(false);
        check(CastCooldownClient.shownConnectionTick() == 501D, "恢复后应从暂停前的时间继续");
        check(CastCooldownClient.shownConnectionTick() == 501D, "替换玩家实例后旧锚仍应单调前进");
        CastCooldownClient.clear();
        check(CastCooldownClient.shownConnectionTick() == 0D, "断线后时钟和锚都应清空");
        CastCooldownClient.advanceConnectionTick(false);
        CooldownSnapshot reconnected = new CooldownSnapshot(10L, 1L, List.of(), Map.of());
        CastCooldownClient.accept(new CastCooldownSyncPacket(1L, reconnected));
        check(CastCooldownClient.shownConnectionTick() == 10D, "重连后序号和时钟都应从头开始");
        check(CastCooldownClient.acceptedSequence() == 1L, "重连后应接受新的首包");
        CastCooldownClient.clear();
    }

    private static void mask() {
        check(CastCooldownDisplay.maskTop(10, 16, 1f) == 10, "满冷却应从顶边开始");
        check(CastCooldownDisplay.maskTop(10, 16, 0.5f) == 18, "半冷却应留在下半部");
        check(CastCooldownDisplay.maskTop(10, 16, 0.5f) > 10, "上沿应向下退");
        check(CastCooldownDisplay.coveredPixels(16, 0f) == 0, "到期后不应留白");
        HashSet<Integer> claimed = new HashSet<>();
        check(CastCooldownDisplay.claimOnce(claimed, 7), "同一实例第一次可以画");
        check(!CastCooldownDisplay.claimOnce(claimed, 7), "同一实例不应画第二次");
        check(CastCooldownDisplay.claimOnce(claimed, 8), "另一实例仍可画");
    }

    private static void matching() {
        List<CooldownSnapshot.Carrier> carriers = List.of(
                staff(LEFT_STAFF, 0, "fire_nether_gloom"),
                staff(RIGHT_STAFF, 3, "fire_nether_gloom"),
                staff(CastCooldownDisplay.ABSENT_STAFF, 4, "fire_nether_gloom"),
                sword(2, 0, false, Map.of()),
                sword(2, 1, false, Map.of(8, "fire_nether_gloom")),
                sword(2, 2, false, Map.of()),
                sword(2, 3, false, Map.of()),
                sword(5, 0, true, Map.of(0, "fire_nether_gloom")));
        long now = 100L;
        check(CastCooldownDisplay.hotbarIndicator(carriers, true, false, LEFT_STAFF, 0, 0, now).coverage() > 0f, "主手伞应显示自己的冷却");
        check(CastCooldownDisplay.hotbarIndicator(carriers, true, false, RIGHT_STAFF, 0, 0, now).coverage() == 0f, "不同身份的伞不能串到主手");
        check(CastCooldownDisplay.hotbarIndicator(carriers, true, false, RIGHT_STAFF, 3, 0, now).coverage() > 0f, "非主手伞按自己的槽显示");
        check(CastCooldownDisplay.hotbarIndicator(carriers, true, false, null, 4, 0, now).coverage() > 0f, "没有身份的新伞按全零和槽位显示");
        check(CastCooldownDisplay.hotbarIndicator(carriers, true, false, LEFT_STAFF, 4, 0, now).coverage() == 0f, "已有身份不能占用全零伞");
        check(CastCooldownDisplay.hotbarIndicator(carriers, false, false, null, 2, 2, now).coverage() == 0f, "普通剑快捷栏不能整把刷白");
        check(CastCooldownDisplay.hotbarIndicator(carriers, false, true, null, 2, 2, now).coverage() == 0f, "灼灼关闭的木剑不刷白");
        check(CastCooldownDisplay.matchSword(carriers, 2, 2, 1) != null, "普通剑第二条链独立显示");
        check(CastCooldownDisplay.matchSword(carriers, 5, 2, 0) == null, "未选中的剑不读取另一把剑");
        check(CastCooldownDisplay.hotbarIndicator(carriers, false, true, null, 5, 5, now).coverage() > 0f, "选中的灼灼木剑显示右键链");
        check(CastCooldownDisplay.matchSword(carriers, 5, 5, 1) == null, "灼灼链不扩成四条剑技");
        check(CastCooldownDisplay.hotbarIndicator(carriers, false, true, null, 5, 2, now).coverage() == 0f, "换手后旧槽不再显示灼灼");
        check(CastCooldownDisplay.matchStaff(carriers, LEFT_STAFF, 0) == carriers.get(0), "同一伞只取第一条载体");
        check(CastCooldownDisplay.hotbarIndicator(carriers, false, false, null, 5, 5, now).coverage() == 0f,
                "同步间隔内非剑不能继承灼灼白罩");
    }

    private static void swapWithoutIdentity() {
        List<CooldownSnapshot.Carrier> staffOnly = List.of(staff(CastCooldownDisplay.ABSENT_STAFF, 2, "fire_nether_gloom"));
        List<CooldownSnapshot.Carrier> swordOnly = List.of(sword(2, 0, false, Map.of(0, "fire_nether_gloom")));
        check(CastCooldownDisplay.matchSword(staffOnly, 2, 2, 0) == null, "新伞快照不能进入普通剑 HUD");
        check(CastCooldownDisplay.matchStaff(swordOnly, null, 2) == null, "普通剑零槽不能被新伞读取");
        check(CastCooldownDisplay.heldChain(staffOnly, false, true, null, 2, 0) == null, "换剑后装配页不能读旧伞");
        check(CastCooldownDisplay.heldChain(swordOnly, true, false, null, 2, 0) == null, "换伞后装配页不能读旧剑");
        check(CastCooldownDisplay.heldChain(staffOnly, true, false, null, 2, 1) == null, "伞不占第二条剑技");
        check(CastCooldownDisplay.hotbarIndicator(swordOnly, true, false, null, 2, 2, 105).equals(CastCooldownDisplay.Indicator.NONE),
                "主手换成无身份伞不能继承剑零槽白罩");
        check(CastCooldownDisplay.hotbarIndicator(staffOnly, false, true, null, 2, 2, 105).equals(CastCooldownDisplay.Indicator.NONE),
                "主手换木剑不能继承无身份伞白罩");
    }

    private static void executionOnly() {
        var activeStaff = new CooldownSnapshot.Carrier(true, LEFT_STAFF, 3, 0, false,
                CooldownSnapshot.INACTIVE, CooldownSnapshot.INACTIVE, true, Map.of());
        var activeSword = new CooldownSnapshot.Carrier(false, CastCooldownDisplay.ABSENT_STAFF, 2, 2, false,
                CooldownSnapshot.INACTIVE, CooldownSnapshot.INACTIVE, true, Map.of());
        var mixed = new CooldownSnapshot.Carrier(false, CastCooldownDisplay.ABSENT_STAFF, 2, 0, true,
                CooldownSnapshot.INACTIVE, CooldownSnapshot.INACTIVE, true, Map.of());
        var carriers = List.of(activeStaff, mixed, sword(2, 1, false, Map.of()), activeSword, sword(2, 3, false, Map.of()));
        var marker = new CastCooldownDisplay.Indicator(0f, true);
        check(CastCooldownDisplay.hotbarIndicator(carriers, true, false, LEFT_STAFF, 3, 2, 500).equals(marker),
                "纯执行伞仅显示静态标记");
        check(!CastCooldownDisplay.hotbarIndicator(carriers, true, false, RIGHT_STAFF, 3, 2, 500).executing(),
                "同格换伞后旧执行标记消失");
        check(CastCooldownDisplay.hotbarIndicator(carriers, false, true, null, 2, 2, 500).equals(marker),
                "灼灼执行只标在当前木剑");
        check(!CastCooldownDisplay.hotbarIndicator(carriers, false, false, null, 2, 2, 500).executing(),
                "其他物品不继承灼灼标记");
        for (int index = 0; index < 4; index++) {
            var state = CastCooldownDisplay.indicator(CastCooldownDisplay.matchSword(carriers, 2, 2, index), 500);
            check(state.executing() == (index == 2) && state.coverage() == 0f, "执行锁错画或伪造计时 " + index);
        }
        check(!CastCooldownDisplay.hotbarIndicator(List.of(activeSword), false, true, null, 2, 2, 500).executing(),
                "普通槽执行不能给物品加标记");
        var released = new CooldownSnapshot.Carrier(true, LEFT_STAFF, 3, 0, false,
                CooldownSnapshot.INACTIVE, CooldownSnapshot.INACTIVE, false, Map.of());
        CastCooldownClient.clear();
        var lockedPacket = new CastCooldownSyncPacket(1, new CooldownSnapshot(500, 1, List.of(activeStaff), Map.of()));
        CastCooldownClient.accept(lockedPacket);
        CastCooldownClient.accept(new CastCooldownSyncPacket(2, new CooldownSnapshot(501, 2, List.of(released), Map.of())));
        CastCooldownClient.accept(lockedPacket);
        check(CastCooldownDisplay.hotbarIndicator(CastCooldownClient.current().carriers(), true, false, LEFT_STAFF, 3, 3, 501)
                .equals(CastCooldownDisplay.Indicator.NONE), "解锁后迟到的执行包不能恢复标记");
        CastCooldownClient.clear();
    }

    private static void heldWeapon() {
        List<CooldownSnapshot.Carrier> carriers = List.of(
                new CooldownSnapshot.Carrier(false, CastCooldownDisplay.ABSENT_STAFF, 2, 0, true,
                        CooldownSnapshot.INACTIVE, CooldownSnapshot.INACTIVE, false, Map.of(0, "mixed")),
                sword(2, 1, false, Map.of(1, "c")),
                sword(2, 2, false, Map.of(2, "v")),
                sword(2, 3, false, Map.of(3, "r")));
        check(CastCooldownDisplay.heldChain(carriers, false, true, null, 2, 0) == carriers.get(0), "右键读取桃花链");
        check(CastCooldownDisplay.matchSword(carriers, 2, 2, 0) == null, "右键混合链不能重复画到普通剑技 HUD");
        check(CastCooldownDisplay.hotbarIndicator(carriers, false, true, null, 2, 2, 105).coverage() == 0f,
                "其他三槽冷却不能给可用的桃花链套罩");
        for (int index = 1; index <= 3; index++) {
            var chain = CastCooldownDisplay.heldChain(carriers, false, true, null, 2, index);
            check(chain == carriers.get(index), "灼灼下装配链错位 " + index);
            check(CastCooldownDisplay.matchSword(carriers, 2, 2, index) == carriers.get(index), "HUD 错位 " + index);
            String techniqueId = carriers.get(index).independentSlots().get(index);
            var windows = Map.of(techniqueId, new CooldownSnapshot.Window(100, 110));
            var assembly = new CastCooldownDisplay.Assembly(chain, windows, 105);
            check(assembly.cellCoverage(index, techniqueId) == 0.5f, "原格未显示 " + index);
            check(assembly.cellCoverage(0, techniqueId) == 0f, "白罩串到首格 " + index);
        }
        check(CastCooldownDisplay.heldChain(carriers, false, false, null, 2, 0) == null, "换到非剑时不能沿用剑技冷却");
        check(CastCooldownDisplay.heldChain(carriers, false, false, null, 2, 1) == null, "非剑不能读取普通剑技槽");
        check(CastCooldownDisplay.heldChain(carriers, true, false, LEFT_STAFF, 2, 0) == null, "法器不能误读剑技链");
    }

    private static void assemblyIndexes() {
        Technique spark = ModTechniques.FIRE_SPARK;
        Technique gloom = ModTechniques.FIRE_NETHER_GLOOM;
        var independent = Map.of(gloom.getId(), new CooldownSnapshot.Window(100L, 180L));
        var skill = new Skill("sparse", SkillType.MAGIC, List.of(spark, gloom), List.of(), List.of(2, 8));
        var slots = IndependentCooldownRules.independentSlots(skill);
        check(slots.equals(Map.of(8, gloom.getId())), "服务端投影应保留幽冥原格");
        var staff = new CooldownSnapshot.Carrier(true, LEFT_STAFF, 3, 0, false,
                CooldownSnapshot.INACTIVE, CooldownSnapshot.INACTIVE, false, slots);
        var chain = sword(2, 1, false, slots);
        var peach = sword(2, 0, true, Map.of(15, gloom.getId()));
        var snapshot = new CooldownSnapshot(140L, 1L, List.of(staff, chain, peach), independent);
        var staffView = CastCooldownDisplay.Assembly.forPage(snapshot, staff, true, false, 140);
        var staffEntries = List.of(new StaffSkills.Entry(spark.getId(), ShuAttribute.NONE, 2),
                new StaffSkills.Entry(gloom.getId(), ShuAttribute.NONE, 8));
        check(staffView.staffCell(staffEntries.get(0)) == 0f && staffView.staffCell(staffEntries.get(1)) == 0.5f,
                "压缩伞列表的第二个图标应读取原格 8");
        check(staffView.staffCell(null) == 0f && staffView.staffCell(new StaffSkills.Entry(spark.getId(), null, 8)) == 0f,
                "空格及改装后的伞格不得沿用旧白罩");
        check(staffView.gearIndex(8) == 8 && staffView.gearCell(8, gloom) == 0.5f, "菜单伞原格应直接显示");
        var swordView = CastCooldownDisplay.Assembly.forPage(snapshot, chain, false, false, 140);
        var swordSkill = new Skill("sparse", SkillType.SWORD, skill.getTechniques(), List.of(), skill.assemblySlots());
        check(swordView.swordCell(swordSkill, 0) == 0f && swordView.swordCell(swordSkill, 1) == 0.5f,
                "压缩剑技列表应按 Skill 原格显示");
        check(swordView.swordCell(swordSkill, 8) == 0f && swordView.swordCell(null, 1) == 0f, "压缩列表空格不显示");
        check(swordView.gearIndex(8) == Skill.CHAIN_LIMIT + 8 && swordView.gearCell(8, gloom) == 0.5f,
                "菜单第二条剑技应回到该行第 9 格");
        check(swordView.gearIndex(1) == -1 && swordView.gearCell(8, null) == 0f && swordView.gearCell(8, spark) == 0f,
                "菜单空格、无术式或同格替换后不显示");
        var mixedView = CastCooldownDisplay.Assembly.forPage(snapshot, peach, false, true, 140);
        check(mixedView.gearIndex(15) == 15 && mixedView.gearCell(15, gloom) == 0.5f, "桃花链第 16 格不得截成剑技格");
        check(CastCooldownDisplay.Assembly.forPage(snapshot, peach, false, false, 140).originalSlots().isEmpty(),
                "普通装配页不应套用桃花快照");
        check(CastCooldownDisplay.Assembly.forPage(snapshot, staff, false, false, 140).originalSlots().isEmpty(),
                "剑技装配页不应套用换入的伞");
        var packed = new Skill("packed", SkillType.SWORD, List.of(spark, gloom));
        var packedView = new CastCooldownDisplay.Assembly(sword(2, 0, false, Map.of(1, gloom.getId())), independent, 140);
        check(packedView.swordCell(packed, 1) == 0.5f, "旧档无显式格号时沿用列表顺序");
    }

    private static void lifecycle() {
        check(CastCooldownDisplay.clearsCache("logging_out"), "断线应清缓存");
        check(!CastCooldownDisplay.clearsCache("dimension"), "切维不能清掉新包");
        check(!CastCooldownDisplay.clearsCache("clone"), "克隆不能清掉新包");
        try {
            String events = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/client/CastCooldownEvents.java"));
            check(events.contains("ClientPlayerNetworkEvent.LoggingOut"), "没有接上客户端断线事件");
            check(!events.contains("PlayerChangedDimensionEvent"), "切维仍会清空缓存");
            check(!events.contains("PlayerRespawnEvent"), "重生仍会清空缓存");
            check(events.contains("TickEvent.ClientTickEvent"), "没有独立的客户端 tick 时钟");
            check(events.contains("TickEvent.RenderTickEvent"), "没有渲染帧插值");
            check(events.contains("RegisterItemDecorationsEvent"), "物品装饰没有挂在注册事件上");
            check(events.contains("value = Dist.CLIENT"), "客户端事件会在专服加载");
            String client = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/client/CastCooldownClient.java"));
            String hud = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/client/CastCooldownHud.java"));
            check(!client.contains("tickCount"), "显示时钟不能读取玩家实例 tick");
            check(!client.contains("getFrameTime"), "显示时钟不能读取玩家帧时间");
            check(hud.contains("SkillCarrier.acceptsSwordSkill(held)"), "四槽提示没有先确认手持剑技载体");
        } catch (java.io.IOException failure) {
            check(false, "无法读取客户端生命周期");
        }
    }

    private static CooldownSnapshot.Carrier staff(UUID staffId, int inventorySlot, String techniqueId) {
        return new CooldownSnapshot.Carrier(true, staffId, inventorySlot, 0, false,
                new CooldownSnapshot.Window(100L, 110L), CooldownSnapshot.INACTIVE, false,
                Map.of(0, techniqueId));
    }

    private static CooldownSnapshot.Carrier sword(int inventorySlot, int logicalSlot, boolean peach, Map<Integer, String> slots) {
        return new CooldownSnapshot.Carrier(false, CastCooldownDisplay.ABSENT_STAFF, inventorySlot, logicalSlot, peach,
                new CooldownSnapshot.Window(100L, 110L), CooldownSnapshot.INACTIVE, false, slots);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            failures++;
            System.out.println("FAIL " + message);
        }
    }
}
