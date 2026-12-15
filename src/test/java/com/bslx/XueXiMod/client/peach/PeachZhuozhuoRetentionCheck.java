package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoAttach.RawBox;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.MountData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.PointData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.SprigTemplate;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.TrackData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPetals.NodeDraw;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoVisualLife.PetalWitness;
import com.bslx.XueXiMod.playeranim.PeachZhuozhuoPlayerAnim;

import com.bslx.XueXiMod.status.wood.peach.PeachPointOrder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.security.MessageDigest;
import java.util.zip.ZipFile;

/** 催花接触退休、重复包、枝身退场和贯穿木端。不启动游戏。 */
public final class PeachZhuozhuoRetentionCheck {
    private static int assertions;

    private PeachZhuozhuoRetentionCheck() {
    }

    public static void main(String[] args) throws Exception {
        contact();
        packets();
        rounds();
        fastAttack();
        petals();
        buds();
        geometry();
        directions();
        System.out.println("PeachZhuozhuoRetentionCheck assertions " + assertions);
    }

    private static void contact() {
        check(!PeachZhuozhuoVisualLife.groupRetired(true, 9.9D, 10.0D), "接触前不退休");
        check(PeachZhuozhuoVisualLife.showPlanted(false, 9.9D, 10.0D), "接触前留旧含苞");
        check(!PeachZhuozhuoVisualLife.showBloom(true, 9.9D, 10.0D), "接触前不画催花");
        check(PeachZhuozhuoVisualLife.groupRetired(true, 10.0D, 10.0D), "接触帧退休");
        check(!PeachZhuozhuoVisualLife.showPlanted(true, 10.0D, 10.0D), "接触后不留旧组");
        check(PeachZhuozhuoVisualLife.showBloom(true, 10.0D, 10.0D), "接触帧只画催花");
        check(!PeachZhuozhuoVisualLife.groupRetired(false, 12.0D, 10.0D), "另一轮键不退休");
        check(PeachZhuozhuoVisualLife.showBloom(false, 12.0D, 10.0D) == false, "另一轮不借用催花");
        check(PeachZhuozhuoVisualLife.finishedGroup(true), "周期 tick 清已退休组");
        check(!PeachZhuozhuoVisualLife.finishedGroup(false), "未退休组继续保留");
    }

    private static void packets() {
        check(PeachZhuozhuoVisualLife.duplicateEvent(true), "重复催花包");
        check(!PeachZhuozhuoVisualLife.duplicateEvent(false), "首次催花包");
        double kept = PeachZhuozhuoVisualLife.preservedStart(true, 20.0D, 30.0D);
        check(kept == 20.0D, "重复包不后移开始");
        check(PeachZhuozhuoVisualLife.preservedStart(false, 20.0D, 30.0D) == 30.0D, "新事件可用新开始");
        long tomb = PeachZhuozhuoVisualLife.tombNotice(8L, 10L);
        check(tomb == 10L, "催花写入墓碑");
        check(!PeachZhuozhuoVisualLife.groupRevives(10L, tomb), "同序号迟到组不复活");
        check(!PeachZhuozhuoVisualLife.groupRevives(9L, tomb), "更早组不复活");
        check(PeachZhuozhuoVisualLife.groupRevives(11L, tomb), "更新序号仍可成组");
        check(!PeachZhuozhuoVisualLife.bloomAccepted(10L, 10L), "旧通知不覆盖墓碑");
        check(PeachZhuozhuoVisualLife.bloomAccepted(10L, 11L), "新通知可登记");
    }

    private static void rounds() {
        long roundOne = PeachZhuozhuoVisualLife.tombNotice(0L, 125L);
        check(PeachZhuozhuoVisualLife.groupRevives(72L, roundOne) == false, "旧轮迟到不回");
        check(PeachZhuozhuoVisualLife.groupRetired(false, 200.0D, 100.0D) == false, "新轮键独立");
        check(PeachZhuozhuoVisualLife.showPlanted(false, 200.0D, 210.0D), "新轮接触前可见");
    }

    private static void fastAttack() {
        List<PeachZhuozhuoPlayerAnim.VisualWait> waits = new ArrayList<>();
        waits.add(new Wait(false, 40L, 48.0D));
        waits.add(new Wait(true, 41L, 50.0D));
        PeachZhuozhuoPlayerAnim.alignWaits(waits, true, 41.0D, 41L, 2.5F);
        Wait branch = (Wait) waits.get(0);
        Wait bloom = (Wait) waits.get(1);
        check(branch.start == 41.0D, "高攻速清旧枝延迟");
        check(Math.abs(bloom.start - 43.5D) < 1.0E-6D, "同类催花改到接触帧");
        check(branch.carrierRetired, "清延迟同帧旧组退出");
        check(!bloom.carrierRetired, "催花接触前保留载体");
    }

    private static void petals() {
        List<PetalWitness> consumed = List.of(new PetalWitness(null, false, false, 0.31F));
        check(PeachZhuozhuoVisualLife.branchReleased(consumed, 0.05F, 0.34F, null), "不可见瓣不挡枝身");
        List<PetalWitness> visible = List.of(new PetalWitness(null, true, false, 0.31F));
        check(!PeachZhuozhuoVisualLife.branchReleased(visible, 0.05F, 0.34F, null), "可见瓣继续等待");
        TrackData track = new TrackData("T/A/0", 0.31F, 0.0F, 0.0F, new float[0]);
        check(PeachZhuozhuoVisualLife.branchReleased(visible, 0.31F, 0.34F, track), "到离萼时刻终结枝身");
        check(!PeachZhuozhuoVisualLife.branchReleased(visible, 0.30F, 0.34F, track), "未到离萼不缩短");
        List<PetalWitness> released = List.of(new PetalWitness(null, true, true, 0.31F));
        check(PeachZhuozhuoVisualLife.branchReleased(released, 0.20F, 0.34F, null), "已离萼立即退枝");
    }

    private static void buds() {
        for (int slot = 0; slot < 3; slot++) {
            List<NodeDraw> nodes = PeachZhuozhuoVisualLife.calyxNodes(slot, 0.0F);
            boolean bud = false;
            boolean bloom = false;
            boolean sprig = false;
            for (NodeDraw node : nodes) {
                if (node.nodeId().startsWith("BUD_")) {
                    bud = node.scale() <= 0.001F;
                }
                if (node.nodeId().startsWith("BLOOM_")) {
                    bloom = node.scale() <= 0.001F;
                }
                if (node.nodeId().startsWith("SPRIG_")) {
                    sprig = node.scale() > 0.5F;
                }
            }
            check(bud && bloom && sprig, "凋萼隐藏花苞 " + slot);
        }
    }

    private static void geometry() {
        try {
            geometryFromPack();
        } catch (RuntimeException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new AssertionError(failure);
        }
    }

    private static void geometryFromPack() throws Exception {
        near(rotation("WOOD_A_axis"), new float[] {0.0F, 0.0F, 0.0F}, "归零木轴不作为穿刺轴");
        SprigTemplate sprigA = sprig("A");
        SprigTemplate sprigB = sprig("B");
        SprigTemplate sprigC = sprig("C");
        near(sprigA.axisInSprig(), new float[] {-0.706099204F, 0.30214403F, 0.640416192F}, "A 轴来自运行包");
        near(sprigB.axisInSprig(), new float[] {0.360109811F, 0.226262905F, 0.905055811F}, "B 轴来自运行包");
        near(sprigC.axisInSprig(), new float[] {0.339841781F, 0.247456498F, 0.907343841F}, "C 轴来自运行包");
        check(columnDot(sprigA) < -0.999F, "A 短端 +Y 沿入体反方向");
        check(columnDot(sprigB) < -0.999F, "B 短端 +Y 沿入体反方向");
        check(columnDot(sprigC) < -0.999F, "C 短端 +Y 沿入体反方向");
        float[] upright = new float[] {0.0F, 0.0F, 0.0F};
        float[] tilted = new float[] {67.4662F, -11.51727F, -83.55618F};
        RawBox cube = new RawBox(-8, -8, -8, 8, 8, 8);
        assertExit(aimY(0, 1, 0, 0, 0, 0), upright, cube, "正交盒");
        assertExit(aimY(0.3F, 0.8F, 0.2F, 0, 0, 0), tilted, cube, "斜向盒");
        assertExit(aimY(1, 0, 0, 0, 0, 0), upright, cube, "+X 面");
        assertExit(aimY(-1, 0, 0, 0, 0, 0), upright, cube, "-X 面");
        assertExit(aimY(0, 1, 0, 0, 0, 0), upright, cube, "+Y 面");
        assertExit(aimY(0, -1, 0, 0, 0, 0), upright, cube, "-Y 面");
        assertExit(aimY(0, 0, 1, 0, 0, 0), upright, cube, "+Z 面");
        assertExit(aimY(0, 0, -1, 0, 0, 0), upright, cube, "-Z 面");
        assertExit(aimY(0, 1, 0, 0, 0, 0), upright, new RawBox(-3, -0.2F, -3, 3, 0.2F, 3), "薄盒");
        assertExit(aimY(0, 1, 0, 0, 0, 0), upright, new RawBox(-16, -16, -16, 16, 16, 16), "厚盒");
        float[] missed = PeachZhuozhuoPierce.exitRoot(aimY(0, 1, 0, 3, 0, 0), upright,
                new RawBox(-1, -1, -1, 1, 1, 1));
        check(missed == null, "无交点不画");
        float[] dead = new float[16];
        dead[15] = 1.0F;
        check(PeachZhuozhuoPierce.growthDirection(dead, upright) == null, "近零方向无轴");
        check(PeachZhuozhuoPierce.exitRoot(dead, upright, cube) == null, "近零方向不画");
        float[] chord = PeachZhuozhuoPierce.placedChord(new float[] {0.0F, 8.0F, 0.0F},
                new float[] {0.0F, 1.0F, 0.0F}, new float[] {0.0F, 1.0F, 0.0F}, cube);
        check(chord != null && Math.abs(chord[0] - 16.0F) < 1.0E-3F && Math.abs(chord[1] - 0.368F) < 1.0E-3F,
                "新轴内嵌取 0.368 px");
        check(PeachZhuozhuoPierce.placedChord(new float[] {0.0F, 8.0F, 0.0F}, new float[] {0.0F, 1.0F, 0.0F},
                new float[] {0.0F, -1.0F, 0.0F}, cube) == null, "法线不朝外不画");

        RawBox body = new RawBox(-4, 0, -2, 4, 12, 2);
        RawBox arm = new RawBox(-3, -2, -2, 1, 10, 2);
        RawBox dummy = PeachZhuozhuoAttach.dummyBox(PeachZhuozhuoAttach.BODY);
        PointData chest = point("A1");
        PointData upper = point("B2");
        PointData right = point("B1");
        PointData stake = point("C1");
        float[] entity = PeachZhuozhuoAttach.root(chest, slotOf(chest), body, sprigA);
        float[] back = PeachZhuozhuoAttach.shortRoot(chest, slotOf(chest), body, sprigA);
        float[] second = PeachZhuozhuoAttach.root(upper, slotOf(upper), body, sprigB);
        float[] limb = PeachZhuozhuoAttach.root(right, slotOf(right), arm, sprigB);
        float[] stakeRoot = PeachZhuozhuoAttach.root(stake, slotOf(stake), dummy, sprigC);
        check(entity != null && back != null && second != null && limb != null && stakeRoot != null, "十二点模板能落地");
        float apart = Math.abs(entity[3] - back[3]) + Math.abs(entity[7] - back[7]) + Math.abs(entity[11] - back[11]);
        check(apart > 0.05F, "短端与长端不是同一个根");
        float[] partAxis = normalize(entity, new float[] {
                sprigA.axisInSprig()[0], sprigA.axisInSprig()[1], sprigA.axisInSprig()[2]});
        float aligned = back[1] * partAxis[0] + back[5] * partAxis[1] + back[9] * partAxis[2];
        check(aligned < -0.999F, "短端只画一次且轴向反平行 " + aligned);
        check(Math.abs(PeachZhuozhuoPierce.backScale(0.5F) - 0.5F) < 1.0E-6F, "短端只跟随生长倍率");
        check(Math.abs(PeachZhuozhuoPierce.backScale(1.0F) - 1.0F) < 1.0E-6F, "短端不再乘 0.65");
        check(PeachZhuozhuoPierce.backScale(0.0F) == 0.0F, "隐藏枝没有木端");
        mountedPackage();
    }


    private static void directions() throws Exception {
        String[] points = {"A1", "A2", "A3", "A4", "B1", "B2", "B3", "B4", "C1", "C2", "C3", "C4"};
        String catalog = zipText("retarget.json");
        for (String id : points) {
            check(PeachPointOrder.knownPoint(id), "服务端识别 " + id);
            check(catalog.contains("\"" + id + "\":{"), "运行包挂点 " + id);
            PointData point = point(id);
            int eligible = (point.mountA().eligible() ? 1 : 0) + (point.mountB().eligible() ? 1 : 0)
                    + (point.mountC().eligible() ? 1 : 0);
            check(eligible == 1, id + " 只绑定一个枝型");
        }
        check(!PeachPointOrder.knownPoint("C0"), "木桩不接入");
        check(!catalog.contains("\"C0\":{"), "运行包不含木桩");
        String source = java.nio.file.Files.readString(java.nio.file.Path.of(
                "docs/资源库/过程归档/灼灼桃花_多向贯穿_20261213/directions.json"), StandardCharsets.UTF_8);
        java.util.List<String> expected = PeachPointOrder.combinations();
        check(expected.size() == 10, "十套组合");
        int cursor = source.indexOf("\"compatibleABtoC\"");
        check(cursor > 0, "确认组合表存在");
        for (String order : expected) {
            String[] parts = order.split(",");
            String key = "\"" + parts[0] + "+" + parts[1] + "\":[";
            int at = source.indexOf(key, cursor);
            int end = source.indexOf("]", at);
            check(at > cursor && end > at && source.substring(at, end).contains("\"" + parts[2] + "\""),
                    "组合与确认源一致 " + order);
        }
        UUID target = new UUID(0L, 1L);
        long seed = PeachPointOrder.targetSeed(target);
        Set<String> available = PeachPointOrder.standardParts();
        String first = PeachPointOrder.open(seed, "", available).order();
        check(PeachPointOrder.legal(first), "首次命中有合法组合");
        check(first.equals(PeachPointOrder.open(seed, "", available).order()), "同一目标不重抽");
        String second = PeachPointOrder.open(seed, first, available).order();
        check(PeachPointOrder.legal(second) && !second.equals(first), "连续两次避开上一套");
        check(!second.startsWith(first.substring(0, 2)), "连续两次避开相同首枝");
        check(PeachPointOrder.step(first, 0, available).equals(first.split(",")[0]), "第一击用 A");
        check(PeachPointOrder.step(first, 1, available).equals(first.split(",")[1]), "第二击用 B");
        check(PeachPointOrder.step(first, 2, available).equals(first.split(",")[2]), "第三击用 C");
        Set<String> missing = new LinkedHashSet<>(available);
        missing.remove(PeachPointOrder.BODY);
        check(PeachPointOrder.open(seed, "", missing).order() == null, "缺躯干时拒绝首抽");
        check(PeachPointOrder.step("A1,B1,C1", 1, missing) == null, "缺躯干时拒绝后续");
        check(PeachPointOrder.step("A1,B1,C0", 2, available) == null, "非法组合被拒绝");
        check(PeachPointOrder.step(null, 0, available) == null, "缺失组合被拒绝");
    }

    private static int slotOf(PointData point) {
        if (point.mountA().eligible()) {
            return 0;
        }
        if (point.mountB().eligible()) {
            return 1;
        }
        if (point.mountC().eligible()) {
            return 2;
        }
        throw new IllegalStateException(point.pointId());
    }

    private static void assertExit(float[] front, float[] axisDegrees, RawBox box, String name) {
        float[] exit = PeachZhuozhuoPierce.exitRoot(front, axisDegrees, box);
        check(exit != null, name + "有交点");
        if (exit == null) {
            return;
        }
        float[] direction = PeachZhuozhuoPierce.growthDirection(front, axisDegrees);
        float[] back = PeachZhuozhuoPierce.growthDirection(exit, axisDegrees);
        float dot = back[0] * direction[0] + back[1] * direction[1] + back[2] * direction[2];
        check(dot < -0.999F, name + "方向反平行 " + dot);
        float[] span = raySpan(front, direction, box);
        float inset = Math.min(PeachZhuozhuoMath.INSET_BLOCKS, span[1] * 0.45F);
        float travel = span[0] - inset;
        float error = Math.abs(exit[3] - (front[3] - travel * direction[0]))
                + Math.abs(exit[7] - (front[7] - travel * direction[1]))
                + Math.abs(exit[11] - (front[11] - travel * direction[2]));
        check(error < 0.002F, name + "对侧内嵌 " + error);
        check(inside(exit, box), name + "端点在盒内");
        float determinant = determinant(exit);
        check(determinant > 0.999F && determinant < 1.001F, name + "正交正行列式 " + determinant);
        check(column(exit, 0) > 0.999F && column(exit, 1) > 0.999F && column(exit, 2) > 0.999F,
                name + "无负缩放");
        check(finite(exit) && finite(direction) && finite(back), name + "无非数");
    }

    private static float[] raySpan(float[] front, float[] direction, RawBox box) {
        float enter = Float.NEGATIVE_INFINITY;
        float leave = Float.POSITIVE_INFINITY;
        float[] origin = {front[3], front[7], front[11]};
        float[] low = {Math.min(box.minX(), box.maxX()) / 16.0F, Math.min(box.minY(), box.maxY()) / 16.0F,
                Math.min(box.minZ(), box.maxZ()) / 16.0F};
        float[] high = {Math.max(box.minX(), box.maxX()) / 16.0F, Math.max(box.minY(), box.maxY()) / 16.0F,
                Math.max(box.minZ(), box.maxZ()) / 16.0F};
        for (int axis = 0; axis < 3; axis++) {
            float component = -direction[axis];
            if (Math.abs(component) < 1.0E-8F) {
                continue;
            }
            float near = (low[axis] - origin[axis]) / component;
            float far = (high[axis] - origin[axis]) / component;
            enter = Math.max(enter, Math.min(near, far));
            leave = Math.min(leave, Math.max(near, far));
        }
        return new float[] {leave, leave - enter};
    }

    private static float[] rotation(String name) throws Exception {
        String json = zipText("rig.json");
        int at = json.indexOf("\"name\":\"" + name + "\"");
        int rotation = json.indexOf("\"rotation\":[", at);
        int bracket = json.indexOf('[', rotation);
        int end = json.indexOf(']', bracket);
        return numbers(json.substring(bracket + 1, end));
    }

    private static PointData point(String id) throws Exception {
        String point = objectAfter(zipText("retarget.json"), id);
        String mounts = objectAfter(point, "mounts");
        return new PointData(id, quoted(point, "part"), arrayAfter(point, "boxUVW"), arrayAfter(point, "normal"),
                mount(objectAfter(mounts, "A")), mount(objectAfter(mounts, "B")),
                mount(objectAfter(mounts, "C")));
    }

    private static MountData mount(String json) {
        boolean eligible = json.contains("\"eligibleAtThisSlot\":true");
        return new MountData(eligible, arrayAfter(json, "orientationModelPart"), arrayAfter(json, "crownInSprig"));
    }

    private static float[] aimY(float x, float y, float z, float originX, float originY, float originZ) {
        float[] up = normalizeVector(x, y, z);
        float[] helper = Math.abs(up[1]) > 0.9F ? new float[] {1, 0, 0} : new float[] {0, 1, 0};
        float[] ahead = normalizeVector(cross(up, helper));
        float[] side = cross(up, ahead);
        return rigid(new float[] {side[0], up[0], ahead[0], side[1], up[1], ahead[1], side[2], up[2], ahead[2]},
                originX, originY, originZ);
    }

    private static float[] socketDirection(float[] root, int branch) {
        return null;
    }

    private static void mountedPackage() throws Exception {
        Path runtime = Path.of("src/main/resources/assets/xueximod/models/effect/peach_zhuozhuo/peach_zhuozhuo_v3r2.fx.zip");
        Path source = Path.of("docs/资源库/过程归档/灼灼桃花_v3r6运行模型补接_20261214/peach_zhuozhuo_v3r6.fx.zip");
        String base = "FA89F44B98832F9346A02DAB9A774F93191B11B02C5C3EB9E032901BC067CAB9";
        check(sha256(runtime).equals(base) && sha256(runtime).equals(sha256(source)), "运行基包等于确认导出");
        String rig = zipText("rig.json");
        int meshes = 0;
        Matcher meshMatcher = Pattern.compile("\"type\":\"mesh\"").matcher(rig);
        while (meshMatcher.find()) {
            meshes++;
        }
        int triangles = 0;
        Matcher triangleMatcher = Pattern.compile("\\[[^\\[\\]]+\\]").matcher(zipText("triangles.json"));
        while (triangleMatcher.find()) {
            triangles++;
        }
        check(meshes == 73, "网格 " + meshes);
        check(triangles == 1332, "三角 " + triangles);
        String bindings = zipText("bindings.json");
        check(bindings.contains("\"STATIC_A\"") && bindings.contains("\"SHORT_A\"")
                && bindings.contains("\"ATTACHED_A\""), "常显、短端和附着遮罩都在");
        check(!bindings.contains("\"C0\""), "运行包没有木桩模板");
        String attached = zipText("petal-attached.json");
        int tracks = 0;
        Matcher trackMatcher = Pattern.compile("\"release\"").matcher(attached);
        while (trackMatcher.find()) {
            tracks++;
        }
        check(tracks == 96, "花轨 " + tracks);
        Path delta = Path.of("src/main/resources/assets/xueximod/models/effect/peach_zhuozhuo/peach_zhuozhuo_v4r1_bloom_delta.fx.zip");
        String contract;
        try (ZipFile zip = new ZipFile(delta.toFile())) {
            contract = new String(zip.getInputStream(zip.getEntry("contract.json")).readAllBytes(), StandardCharsets.UTF_8);
        }
        check(contract.contains(base) && !contract.contains("D3D249E5012575DD"), "增量契约指向新基包");
        check(sha256(delta).equals("88DE47CB8A1D8B6631C2550A7D3E4E51242A96B1B5EE2540A13F725FCEF3EA5B"), "增量哈希");
    }

    private static SprigTemplate sprig(String letter) throws Exception {
        String block = objectAfter(objectAfter(zipText("bindings.json"), "templates"), letter);
        return new SprigTemplate(letter, "root", "short", "calyx", new float[16], new float[16],
                arrayAfter(block, "firstRingPx"), arrayAfter(block, "axisInSprig"), arrayAfter(block, "socketPx"),
                arrayAfter(block, "shortXInSprig"), arrayAfter(block, "shortToSprig"),
                new String[8], new int[8], new float[8]);
    }

    private static float columnDot(SprigTemplate template) {
        float[] axis = template.axisInSprig();
        float[] local = template.shortToSprig();
        float length = (float) Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
        return (local[1] * axis[0] + local[4] * axis[1] + local[7] * axis[2]) / length;
    }

    private static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(Files.readAllBytes(path));
        StringBuilder hex = new StringBuilder();
        for (byte value : digest.digest()) {
            hex.append(String.format("%02X", value));
        }
        return hex.toString();
    }

    private static void near(float[] actual, float[] expected, String message) {
        float error = 0.0F;
        for (int index = 0; index < expected.length; index++) {
            error = Math.max(error, Math.abs(actual[index] - expected[index]));
        }
        check(error < 1.0E-4F, message + " " + error);
    }

    private static String zipText(String name) throws Exception {
        try (ZipFile zip = new ZipFile(java.nio.file.Path.of(
                "src/main/resources/assets/xueximod/models/effect/peach_zhuozhuo/peach_zhuozhuo_v3r2.fx.zip").toFile())) {
            return new String(zip.getInputStream(zip.getEntry(name)).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String objectAfter(String json, String key) {
        int at = json.indexOf("\"" + key + "\":");
        int start = json.indexOf('{', at);
        int depth = 0;
        for (int index = start; index < json.length(); index++) {
            char value = json.charAt(index);
            if (value == '{') {
                depth++;
            } else if (value == '}' && --depth == 0) {
                return json.substring(start, index + 1);
            }
        }
        throw new IllegalStateException(key);
    }

    private static String quoted(String json, String key) {
        int at = json.indexOf("\"" + key + "\":\"");
        int start = at + key.length() + 4;
        return json.substring(start, json.indexOf('"', start));
    }

    private static float[] arrayAfter(String json, String key) {
        int at = json.indexOf("\"" + key + "\":");
        int start = json.indexOf('[', at);
        int depth = 0;
        int end = start;
        for (int index = start; index < json.length(); index++) {
            char value = json.charAt(index);
            if (value == '[') {
                depth++;
            } else if (value == ']' && --depth == 0) {
                end = index;
                break;
            }
        }
        return numbers(json.substring(start, end + 1));
    }

    private static float[] numbers(String text) {
        Matcher matcher = Pattern.compile("-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?").matcher(text);
        ArrayList<Float> values = new ArrayList<>();
        while (matcher.find()) {
            values.add(Float.parseFloat(matcher.group()));
        }
        float[] result = new float[values.size()];
        for (int index = 0; index < values.size(); index++) {
            result[index] = values.get(index);
        }
        return result;
    }

    private static float chord(float[] front, RawBox box, float[] direction) {
        return far(front, box, direction);
    }

    private static float far(float[] front, RawBox box, float[] direction) {
        float minimum = 0.0F;
        float maximum = Float.POSITIVE_INFINITY;
        float[] origin = {front[3], front[7], front[11]};
        float[] low = {Math.min(box.minX(), box.maxX()) / 16.0F, Math.min(box.minY(), box.maxY()) / 16.0F,
                Math.min(box.minZ(), box.maxZ()) / 16.0F};
        float[] high = {Math.max(box.minX(), box.maxX()) / 16.0F, Math.max(box.minY(), box.maxY()) / 16.0F,
                Math.max(box.minZ(), box.maxZ()) / 16.0F};
        for (int axis = 0; axis < 3; axis++) {
            float component = -direction[axis];
            if (Math.abs(component) < 1.0E-8F) {
                continue;
            }
            float near = (low[axis] - origin[axis]) / component;
            float far = (high[axis] - origin[axis]) / component;
            minimum = Math.max(minimum, Math.min(near, far));
            maximum = Math.min(maximum, Math.max(near, far));
        }
        return Math.max(0.0F, maximum - Math.max(0.0F, minimum));
    }

    private static boolean inside(float[] exit, RawBox box) {
        float[] point = {exit[3] * 16.0F, exit[7] * 16.0F, exit[11] * 16.0F};
        float[] low = {Math.min(box.minX(), box.maxX()) - 0.05F, Math.min(box.minY(), box.maxY()) - 0.05F,
                Math.min(box.minZ(), box.maxZ()) - 0.05F};
        float[] high = {Math.max(box.minX(), box.maxX()) + 0.05F, Math.max(box.minY(), box.maxY()) + 0.05F,
                Math.max(box.minZ(), box.maxZ()) + 0.05F};
        return point[0] >= low[0] && point[0] <= high[0] && point[1] >= low[1] && point[1] <= high[1]
                && point[2] >= low[2] && point[2] <= high[2];
    }

    private static float[] normalize(float[] root, float[] socket) {
        float x = root[0] * socket[0] + root[1] * socket[1] + root[2] * socket[2];
        float y = root[4] * socket[0] + root[5] * socket[1] + root[6] * socket[2];
        float z = root[8] * socket[0] + root[9] * socket[1] + root[10] * socket[2];
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[] {x / length, y / length, z / length};
    }

    private static float determinant(float[] row) {
        return row[0] * (row[5] * row[10] - row[6] * row[9])
                - row[1] * (row[4] * row[10] - row[6] * row[8])
                + row[2] * (row[4] * row[9] - row[5] * row[8]);
    }

    private static boolean scalePositive(float[] row) {
        return column(row, 0) > 0.999F && column(row, 1) > 0.999F && column(row, 2) > 0.999F;
    }

    private static float column(float[] row, int column) {
        return (float) Math.sqrt(row[column] * row[column] + row[4 + column] * row[4 + column]
                + row[8 + column] * row[8 + column]);
    }

    private static boolean finite(float[] values) {
        for (float value : values) {
            if (Float.isNaN(value) || Float.isInfinite(value)) {
                return false;
            }
        }
        return true;
    }

    private static float[] rigid(float[] rotation, float x, float y, float z) {
        float[] matrix = new float[16];
        System.arraycopy(rotation, 0, matrix, 0, 3);
        System.arraycopy(rotation, 3, matrix, 4, 3);
        System.arraycopy(rotation, 6, matrix, 8, 3);
        matrix[3] = x;
        matrix[7] = y;
        matrix[11] = z;
        matrix[15] = 1.0F;
        return matrix;
    }

    private static float[] face(float x, float y, float z) {
        float[] normal = normalizeVector(x, y, z);
        float[] helper = Math.abs(normal[1]) > 0.9F ? new float[] {1, 0, 0} : new float[] {0, 1, 0};
        float[] side = normalizeVector(cross(helper, normal));
        float[] up = cross(normal, side);
        return new float[] {side[0], up[0], normal[0], side[1], up[1], normal[1], side[2], up[2], normal[2]};
    }

    private static float[] orthonormal(float x, float y, float z) {
        return face(x, y, z);
    }

    private static float[] normalizeVector(float... value) {
        float length = (float) Math.sqrt(value[0] * value[0] + value[1] * value[1] + value[2] * value[2]);
        return new float[] {value[0] / length, value[1] / length, value[2] / length};
    }

    private static float[] cross(float[] left, float[] right) {
        return new float[] {
                left[1] * right[2] - left[2] * right[1],
                left[2] * right[0] - left[0] * right[2],
                left[0] * right[1] - left[1] * right[0]
        };
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static final class Wait implements PeachZhuozhuoPlayerAnim.VisualWait {
        private final boolean bloom;
        private long received;
        private double start;
        private boolean carrierRetired;

        private Wait(boolean bloom, long received, double start) {
            this.bloom = bloom;
            this.received = received;
            this.start = start;
        }

        @Override
        public boolean sameCategory(boolean bloomCategory) {
            return this.bloom == bloomCategory;
        }

        @Override
        public long receivedTick() {
            return this.received;
        }

        @Override
        public boolean waiting() {
            return this.start > 41.0D;
        }

        @Override
        public void clearDelay(double now) {
            this.start = now;
            this.received = 0L;
            this.carrierRetired = true;
        }

        @Override
        public void schedule(double startTick) {
            this.start = startTick;
        }

        @Override
        public void retainCarrier() {
            this.carrierRetired = false;
        }
    }
}
