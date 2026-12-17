package com.bslx.XueXiMod.worldinteraction;

import java.util.UUID;

/**
 * 直接调用附生选格、狭道回退和反馈选择。不启动游戏，因此不覆盖真实碰撞、岸向配额和落体。
 */
public final class WoodAttachCheck {
    public static void main(String[] arguments) {
        shoreLines();
        shoreRejectsInsteadOfAnotherMode();
        wallThenPassage();
        passageSeal();
        unreliableWallsStayFlat();
        radiusOverlapAndGround();
        materialFeedback();
        claimBoundaries();
        shoreAdmission();
        memberIdentity();
        shoreGroupOnce();
        bankAdoption();
        blockedShoreSameWall();
        System.out.println("木系附生布局检查通过");
    }

    private static void shoreLines() {
        Grid ground = Grid.open(-1, 0, 0, 0, 1, 0);
        check(same(WoodAttachLayout.cells(1.2d, WoodAttachLayout.NORTH, walls(true, false, false, false), ground),
                new int[] {-1, 0, 0, 0, 1, 0}), "北岸应沿东西排开");
        check(WoodAttachLayout.mode(WoodAttachLayout.NORTH, walls(true, true, false, true)) == WoodAttachLayout.SHORE,
                "有岸时不改判墙");
        check(same(WoodAttachLayout.cells(1.2d, WoodAttachLayout.SOUTH, null, Grid.open(-1, 0, 0, 0, 1, 0)),
                new int[] {-1, 0, 0, 0, 1, 0}), "南岸也沿东西");
        check(same(WoodAttachLayout.cells(1.2d, WoodAttachLayout.EAST, null, Grid.open(0, -1, 0, 0, 0, 1)),
                new int[] {0, -1, 0, 0, 0, 1}), "东岸应沿南北排开");
        check(same(WoodAttachLayout.cells(1.2d, WoodAttachLayout.WEST, null, Grid.open(0, -1, 0, 0, 0, 1)),
                new int[] {0, -1, 0, 0, 0, 1}), "西岸也沿南北");
    }

    private static void shoreRejectsInsteadOfAnotherMode() {
        Grid ground = Grid.open(-1, 0, 0, 0, 0, -1, 0, 1);
        int[] cells = WoodAttachLayout.cells(1.2d, WoodAttachLayout.NORTH,
                walls(false, true, false, true), ground);
        check(cells == null, "岸线有一处不合法时整组回平地");
        check(!ground.seen("0,-1") && !ground.seen("0,1"), "岸线失败后不再改试狭道");
        check(WoodAttachLayout.cells(1.2d, WoodAttachLayout.EAST,
                walls(true, false, false, false), Grid.open(-1, 0, 0, 0, 1, 0)) == null,
                "东岸线不合法时不借用墙根线");
    }

    private static void wallThenPassage() {
        check(same(WoodAttachLayout.cells(1.2d, -1, walls(true, false, false, false), Grid.open(-1, 0, 0, 0, 1, 0)),
                new int[] {-1, 0, 0, 0, 1, 0}), "单面北墙沿墙根东西排");
        check(WoodAttachLayout.mode(-1, walls(false, true, false, false)) == WoodAttachLayout.WALL, "东墙是墙根");
        check(same(WoodAttachLayout.cells(1.2d, -1, walls(false, false, false, true), Grid.open(0, -1, 0, 0, 0, 1)),
                new int[] {0, -1, 0, 0, 0, 1}), "西墙沿南北排");
        Grid blockedWall = Grid.open(0, -1, 0, 0, 0, 1);
        check(WoodAttachLayout.cells(1.2d, -1, walls(true, false, false, false), blockedWall) == null,
                "墙根线不合法时不改成狭道");
        check(!blockedWall.seen("0,-1") && !blockedWall.seen("0,1"), "墙根失败后不再取狭道格");
        check(same(WoodAttachLayout.cells(1.2d, -1, walls(false, true, false, true), Grid.open(0, -1, 0, 0, 0, 1)),
                new int[] {0, -1, 0, 0, 0, 1}), "东西墙窄到不能横排时沿通道");
        check(WoodAttachLayout.mode(-1, walls(true, false, true, false)) == WoodAttachLayout.PASSAGE, "南北两墙是狭道");
        check(same(WoodAttachLayout.cells(1.2d, -1, walls(true, false, true, false), Grid.open(-1, 0, 0, 0, 1, 0)),
                new int[] {-1, 0, 0, 0, 1, 0}), "南北墙窄到不能横排时沿通道");
    }

    private static void passageSeal() {
        Grid wide = Grid.open(-1, 0, 0, 0, 1, 0, 0, -1, 0, 1);
        boolean[] entrance = WoodAttachLayout.supportWalls(
                walls(false, false, false, false), walls(false, true, false, true));
        check(same(entrance, walls(false, true, false, true)), "两格外的一对墙才是可封的入口");
        check(same(WoodAttachLayout.cells(1.2d, -1, entrance, wide), new int[] {-1, 0, 0, 0, 1, 0}),
                "入口足够宽时横排封住");
        check(!wide.seen("0,-1") && !wide.seen("0,1"), "横排合法后不再沿通道");
        Grid narrow = Grid.open(-1, 0, 0, 0, 0, -1, 0, 1);
        check(same(WoodAttachLayout.cells(1.2d, -1, walls(false, true, false, true), narrow),
                new int[] {0, -1, 0, 0, 0, 1}), "横排有一处不合法才沿通道");
        check(narrow.seen("-1,0") && narrow.seen("1,0"), "窄道仍要先看过封口");
        check(WoodAttachLayout.cells(1.2d, -1, walls(false, true, false, true), Grid.open(0, 0)) == null,
                "横排和通道都不合法时回原散布");
        check(same(WoodAttachLayout.supportWalls(walls(true, false, false, false), walls(false, true, false, true)),
                walls(true, false, false, false)), "近处单墙不被远处狭道换掉");
        check(WoodAttachLayout.supportWalls(null, walls(false, true, false, true)) == null, "近处未知不猜狭道");
    }

    private static void unreliableWallsStayFlat() {
        Grid both = Grid.open(-1, 0, 0, 0, 1, 0, 0, -1, 0, 1);
        check(WoodAttachLayout.cells(1.2d, -1, walls(true, true, false, false), both) == null, "墙角不当直墙或狭道");
        check(WoodAttachLayout.cells(1.2d, -1, walls(true, true, true, false), both) == null, "三面墙没有可靠入口");
        check(WoodAttachLayout.cells(1.2d, -1, walls(true, true, true, true), both) == null, "四面墙保持平地");
        check(WoodAttachLayout.cells(1.2d, -1, walls(false, false, false, false), both) == null, "没有墙时保持平地");
        check(WoodAttachLayout.cells(1.2d, -1, null, both) == null, "墙体未加载时不猜布局");
        check(WoodAttachLayout.mode(4, walls(true, false, false, false)) == WoodAttachLayout.WALL, "非水岸朝向不算有岸");
        check(WoodAttachLayout.mode(-1, null) == WoodAttachLayout.NONE, "没有几何时是平地");
    }

    private static void radiusOverlapAndGround() {
        Grid ground = Grid.open(-1, 0, 0, 0, 1, 0);
        check(WoodAttachLayout.cells(1.0d, WoodAttachLayout.NORTH, null, ground) != null, "半径刚为 1 格可以排开");
        check(WoodAttachLayout.cells(0.999d, WoodAttachLayout.NORTH, null, ground) == null, "小于 1 格不缩距排半组");
        check(WoodAttachLayout.cells(Double.NaN, WoodAttachLayout.NORTH, null, ground) == null, "无效半径回平地");
        check(WoodAttachLayout.cells(1.2d, WoodAttachLayout.NORTH, null, Grid.open(0, 0)) == null, "两侧没有承托时整组回退");
        check(WoodAttachLayout.cells(1.2d, WoodAttachLayout.NORTH, null, Grid.open(-1, 0, 0, 0)) == null, "一处穿墙或水中则整组回退");
        int[] placed = WoodAttachLayout.cells(1.2d, -1, walls(true, false, false, false), ground);
        check(WoodAttachLayout.distinct(placed), "三处不能重叠");
        check(WoodAttachLayout.within(1.2d, 1.0d, 0.0d), "1 格正侧仍在原半径内");
        check(WoodAttachLayout.within(1.2d, 1.2d, 0.0d), "贴着半径边界仍算内");
        check(!WoodAttachLayout.within(1.2d, 1.21d, 0.0d), "超出原半径就回退");
        check(!WoodAttachLayout.within(1.2d, 0.9d, 0.9d), "斜角超出 1.2 不能拿来补位");
        check(!WoodAttachLayout.within(Double.NaN, 0.0d, 0.0d), "无效半径不算范围内");
        int[] again = WoodAttachLayout.cells(1.2d, -1, walls(true, false, false, false), Grid.open(-1, 0, 0, 0, 1, 0));
        check(same(placed, again), "草地、干岩或热地只要格子合法就是同一条线");
    }

    private static void materialFeedback() {
        check(WoodAttachLayout.feedback(false, true, true, true, true) == WoodAttachLayout.FEEDBACK_NONE,
                "未开启时不加材质反馈");
        check(WoodAttachLayout.feedback(true, true, true, true, true) == WoodAttachLayout.FEEDBACK_WITHER,
                "热地优先于贴附、草地和干岩");
        check(WoodAttachLayout.feedback(true, false, true, true, true) == WoodAttachLayout.FEEDBACK_CLIMB,
                "树干或石壁向上延展");
        check(WoodAttachLayout.feedback(true, false, false, true, true) == WoodAttachLayout.FEEDBACK_SPREAD,
                "草地舒展");
        check(WoodAttachLayout.feedback(true, false, false, false, true) == WoodAttachLayout.FEEDBACK_CONCENTRATE,
                "干岩更集中");
        check(WoodAttachLayout.feedback(true, false, false, false, false) == WoodAttachLayout.FEEDBACK_NONE,
                "普通地面保留原表现");
        boolean[] once = new boolean[3];
        check(WoodAttachLayout.claimOnce(once, 0), "第一处落点可以反馈一次");
        check(!WoodAttachLayout.claimOnce(once, 0), "同一落点不再反馈");
        check(WoodAttachLayout.claimOnce(once, 2), "其余落点各自一次");
        check(!once[1], "没有落点的一处不能被顺便放行");
        check(!WoodAttachLayout.claimOnce(once, 3) && !WoodAttachLayout.claimOnce(null, 0),
                "窗口已清或索引越界不补反馈");
    }

    private static void claimBoundaries() {
        boolean[] window = new boolean[3];
        check(!WoodAttachLayout.claimOnce(window, -1), "负下标不能领取");
        check(!window[0] && !window[1] && !window[2], "失败领取不能改动窗口");
        check(WoodAttachLayout.claimOnce(window, 0), "首下标可以首次领取");
        check(!WoodAttachLayout.claimOnce(window, 0), "同一窗口同一下标不能重入");
        check(WoodAttachLayout.claimOnce(window, window.length - 1), "末下标可以首次领取");
        check(!WoodAttachLayout.claimOnce(window, window.length - 1), "末下标也不能重入");
        check(!WoodAttachLayout.claimOnce(window, window.length), "越上界不能领取");
        check(!WoodAttachLayout.claimOnce(null, 0), "空窗口不能领取");
        check(!window[1], "未请求的下标保持未领取");
        boolean[] another = new boolean[3];
        check(WoodAttachLayout.claimOnce(another, 0), "独立窗口的相同下标可以首次领取");
        check(window[0] && another[0], "两个窗口都保留自己的首次领取");
        check(!WoodAttachLayout.claimOnce(window, 0) && !WoodAttachLayout.claimOnce(another, 0),
                "一个窗口的重入不污染另一个窗口");
    }

    private static void shoreAdmission() {
        check(WoodAttachLayout.shoreTrial(false, false, false, true), "手动来源可以选岸");
        check(!WoodAttachLayout.shoreTrial(true, false, false, true), "自动施放不选岸");
        check(!WoodAttachLayout.shoreTrial(false, true, false, true), "分身回放不选岸");
        check(!WoodAttachLayout.shoreTrial(false, false, true, true), "发布拒绝不选岸");
        check(!WoodAttachLayout.shoreTrial(false, false, false, false), "没有可靠来源不选岸");
        check(!WoodAttachLayout.shoreTrial(true, true, true, false), "多重拒绝也不选岸");
    }

    private static void memberIdentity() {
        UUID root = new UUID(11L, 22L);
        UUID first = WorldSources.memberKey(root, 0);
        UUID copy = WorldSources.memberKey(root, 0);
        UUID second = WorldSources.memberKey(root, 1);
        check(first != null && first.equals(copy), "同一成员的复制共用标识");
        check(second != null && !first.equals(second), "同根的独立序号不能并成一个");
        check(WorldSources.memberKey(root, -1) == null, "没有序号时不伪造成员");
        check(WorldSources.memberKey(null, 0) == null, "没有根时不伪造成员");
        check(WorldSources.publishedOrdinal(2, 0, true) == 0, "出生槽的独立序号优先");
        check(WorldSources.publishedOrdinal(2, -1, false) == 2, "没有出生槽时沿用帧序号");
        check(WorldSources.publishedOrdinal(-1, -1, false) == -1, "两边都没有序号时保持空");
    }

    private static void shoreGroupOnce() {
        int[] asked = new int[1];
        double[] north = WoodAttachLayout.shoreOffsets(10.5d, 20.5d, 1.2d, 10, 20, WoodAttachLayout.NORTH,
                (dx, dz) -> {
                    asked[0]++;
                    return true;
                });
        check(asked[0] == 3, "一条北岸只核三处");
        check(near(north, new double[] {-1.0d, 0.0d, 0.0d, 0.0d, 1.0d, 0.0d}), "北岸沿东西");
        check(near(WoodAttachLayout.shoreOffsets(10.5d, 20.5d, 1.2d, 10, 20, WoodAttachLayout.SOUTH, (dx, dz) -> true),
                new double[] {-1.0d, 0.0d, 0.0d, 0.0d, 1.0d, 0.0d}), "南岸沿东西");
        check(near(WoodAttachLayout.shoreOffsets(10.5d, 20.5d, 1.2d, 10, 20, WoodAttachLayout.EAST, (dx, dz) -> true),
                new double[] {0.0d, -1.0d, 0.0d, 0.0d, 0.0d, 1.0d}), "东岸沿南北");
        check(near(WoodAttachLayout.shoreOffsets(10.5d, 20.5d, 1.2d, 10, 20, WoodAttachLayout.WEST, (dx, dz) -> true),
                new double[] {0.0d, -1.0d, 0.0d, 0.0d, 0.0d, 1.0d}), "西岸沿南北");
        int[] blocked = new int[1];
        boolean[] otherAxis = new boolean[1];
        double[] rejected = WoodAttachLayout.shoreOffsets(10.5d, 20.5d, 1.2d, 10, 20, WoodAttachLayout.NORTH,
                (dx, dz) -> {
                    blocked[0]++;
                    if (dz != 0) {
                        otherAxis[0] = true;
                    }
                    return dx < 1;
                });
        check(rejected == null, "堵列时不交出部分三处");
        check(blocked[0] == 3, "堵列后不再改试另一条岸线");
        check(!otherAxis[0], "堵列不改问南北向格子");
        check(WoodAttachLayout.shoreOffsets(15.0d, 20.4d, 1.2d, 10, 20, WoodAttachLayout.NORTH, (dx, dz) -> true) == null,
                "超出原距离整组作废");
    }

    private static void bankAdoption() {
        WorldObservation.Effect watched = WorldObservation.bankEffect(false, true, true);
        WorldObservation.Effect tried = WorldObservation.bankEffect(true, true, true);
        WorldObservation.Effect blocked = WorldObservation.bankEffect(true, true, false);
        check(watched.candidate() && !watched.adopt() && !watched.success(), "观察算出岸也不采用、不计成功");
        check(tried.adopt() && tried.success(), "试行只采用合法整组");
        check(!blocked.candidate() && !blocked.adopt() && !blocked.success(), "堵列不是可成功候选");
        double[] shore = WoodAttachLayout.shoreOffsets(10.5d, 20.5d, 1.2d, 10, 20, WoodAttachLayout.NORTH,
                (dx, dz) -> true);
        check(shore != null && !watched.adopt(), "观察已经算出整组也不布设");
        check(same(WoodAttachLayout.cells(1.2d, -1, walls(true, false, false, false),
                Grid.open(-1, 0, 0, 0, 1, 0)), new int[] {-1, 0, 0, 0, 1, 0}),
                "不采用岸边时仍走原来的墙根布局");
    }

    /** 岸线被堵时，试行和关闭都只用外层的同一条墙根，不由沿岸验证再发一组。 */
    private static void blockedShoreSameWall() {
        int[] asked = new int[1];
        boolean[] wallAxis = new boolean[1];
        double[] shore = WoodAttachLayout.shoreOffsets(10.5d, 20.5d, 1.2d, 10, 20, WoodAttachLayout.EAST,
                (dx, dz) -> {
                    asked[0]++;
                    if (dx != 0) {
                        wallAxis[0] = true;
                    }
                    return dz < 1;
                });
        Grid wallGround = Grid.open(-1, 0, 0, 0, 1, 0);
        int[] wall = WoodAttachLayout.cells(1.2d, -1, walls(true, false, false, false), wallGround);
        WorldObservation.Effect trial = WorldObservation.bankEffect(true, true, shore != null);
        int[] trialLayout = trial.adopt() ? null : wall;
        int[] closedLayout = wall;
        check(shore == null, "可识别东岸有一列堵住时，沿岸验证不交出三处");
        check(asked[0] == 3 && !wallAxis[0], "沿岸验证只问这一条岸线，不改问旁边墙根");
        check(WoodAttachLayout.cells(1.2d, WoodAttachLayout.EAST, walls(true, false, false, false), wallGround) == null,
                "带岸向的选格自身不改成墙根");
        check(!trial.adopt() && !trial.success() && !trial.candidate(), "堵住的岸线试行不计成功");
        check(same(trialLayout, closedLayout), "试行与关闭得到同一墙根布局");
        check(same(trialLayout, new int[] {-1, 0, 0, 0, 1, 0}), "回退的是旁边那条合法墙根线");
        check(trialLayout.length == 6, "外层只保留一组三处");
    }

    private static boolean near(double[] actual, double[] expected) {
        if (actual == null || expected == null || actual.length != expected.length) {
            return false;
        }
        for (int index = 0; index < actual.length; index++) {
            if (Math.abs(actual[index] - expected[index]) > 1.0E-6d) {
                return false;
            }
        }
        return true;
    }

    private static boolean[] walls(boolean north, boolean east, boolean south, boolean west) {
        return new boolean[] {north, east, south, west};
    }

    private static boolean same(int[] actual, int[] expected) {
        if (actual == null || expected == null || actual.length != expected.length) {
            return false;
        }
        for (int index = 0; index < actual.length; index++) {
            if (actual[index] != expected[index]) {
                return false;
            }
        }
        return true;
    }

    private static boolean same(boolean[] actual, boolean[] expected) {
        if (actual == null || expected == null || actual.length != expected.length) {
            return false;
        }
        for (int index = 0; index < actual.length; index++) {
            if (actual[index] != expected[index]) {
                return false;
            }
        }
        return true;
    }

    private static void check(boolean passed, String message) {
        if (!passed) {
            throw new IllegalStateException(message);
        }
    }

    private static final class Grid implements WoodAttachLayout.Column {
        private final boolean[] open = new boolean[25];
        private final StringBuilder queries = new StringBuilder();

        private static Grid open(int... coordinates) {
            Grid grid = new Grid();
            for (int index = 0; index < coordinates.length; index += 2) {
                grid.allow(coordinates[index], coordinates[index + 1]);
            }
            return grid;
        }

        private void allow(int dx, int dz) {
            open[slot(dx, dz)] = true;
        }

        @Override
        public boolean legal(int dx, int dz) {
            queries.append(dx).append(',').append(dz).append(';');
            return dx >= -2 && dx <= 2 && dz >= -2 && dz <= 2 && open[slot(dx, dz)];
        }

        private boolean seen(String query) {
            return queries.indexOf(query + ";") >= 0;
        }

        private static int slot(int dx, int dz) {
            return (dx + 2) * 5 + (dz + 2);
        }
    }
}
