package com.bslx.XueXiMod.client.peach;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 用确认包样帧核对首人称父变换。不启动游戏，也不依赖皮肤资产开关。
 */
public final class PeachZhuozhuoNativeHandCheck {
    private static final String ARCHIVE =
            "docs/资源库/特效/木系/灼灼桃花_错落生枝_v3r2/runtime/peach_zhuozhuo_v3r2.fx.zip";
    private static final float[] SAMPLES = {0.0F, 0.86F, 1.15F, 2.50F, 3.50F};
    private static final float BLOCK = 1.0F / 16.0F;

    private PeachZhuozhuoNativeHandCheck() {
    }

    public static void main(String[] args) throws Exception {
        JsonObject frames;
        try (ZipFile zip = new ZipFile(ARCHIVE)) {
            ZipEntry entry = zip.getEntry("actor-poses.json");
            if (entry == null) {
                throw new IllegalStateException("确认包没有 actor-poses.json");
            }
            try (InputStream input = zip.getInputStream(entry)) {
                frames = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                        .getAsJsonObject().getAsJsonObject("frames");
            }
        }
        checkContext(frames, "firstperson_righthand", false);
        checkContext(frames, "firstperson_lefthand", true);
        checkSelection();
        System.out.println("PeachZhuozhuoNativeHandCheck passed");
    }

    private static void checkContext(JsonObject frames, String context, boolean leftHand) {
        JsonArray table = frames.getAsJsonArray(context);
        if (table == null || table.size() < 2) {
            throw new IllegalStateException(context + " 没有样帧");
        }
        for (float sample : SAMPLES) {
            JsonObject frame = nearest(table, sample);
            float[] arm = rows(frame, "ArmRight");
            float[] forearm = rows(frame, "ForearmRight");
            float[] offArm = rows(frame, "ArmLeft");
            float[] offForearm = rows(frame, "ForearmLeft");
            float[] item = rows(frame, "beforeItemDisplay");
            float[] elbow = parentPoint(arm, forearm, new float[] {0.0F, 5.0F * BLOCK, 0.0F});
            float[] offElbow = parentPoint(offArm, offForearm, new float[] {0.0F, 5.0F * BLOCK, 0.0F});
            assertNear(context, frame, "持剑肘", elbow, new float[] {0.0F, 0.0F, 0.0F}, 0.02F);
            assertNear(context, frame, "抚剑肘", offElbow, new float[] {0.0F, 0.0F, 0.0F}, 0.02F);
            float carrySide = arm[3];
            float offSide = offArm[3];
            boolean handsCross = leftHand ? carrySide >= offSide : carrySide <= offSide;
            if (handsCross || Math.abs(carrySide) < 0.2F || Math.abs(offSide) < 0.2F) {
                throw new IllegalStateException(context + " " + frame.get("time")
                        + " 左右手交叉：持剑 " + carrySide + "，抚剑 " + offSide);
            }
            if (Math.abs(item[0]) + Math.abs(item[5]) + Math.abs(item[10]) < 0.5F) {
                throw new IllegalStateException(context + " 的 beforeItemDisplay 不是可绘制矩阵");
            }
        }
    }

    private static void checkSelection() throws Exception {
        String stroke = read("src/main/java/com/bslx/XueXiMod/client/peach/PeachZhuozhuoStroke.java");
        String mixin = read("src/main/java/com/bslx/XueXiMod/mixin/client/ItemInHandRendererActionMixin.java");
        require(stroke.contains("applyFirstPersonItem(pose, frame.item())"), "首人称剑没有直接使用 beforeItemDisplay");
        require(!stroke.contains("drawVanillaArms"), "首人称回退仍调用第三人称整臂");
        require(stroke.contains("PeachZhuozhuoNativeArms.draw"), "首人称回退没有画分段臂");
        require(stroke.contains("rememberHeldMain") && mixin.contains("rememberHeldMain(this.mainHandItem)"),
                "本帧主手缓存没有接到手部批次");
        require(stroke.contains("selectedMainHand(player, stack, context)"), "饰件入口没有核对选中主手");
    }

    private static String read(String path) throws Exception {
        return java.nio.file.Files.readString(java.nio.file.Path.of(path));
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private static JsonObject nearest(JsonArray frames, float time) {
        JsonObject nearest = frames.get(0).getAsJsonObject();
        float best = Math.abs(nearest.get("time").getAsFloat() - time);
        for (int index = 1; index < frames.size(); index++) {
            JsonObject frame = frames.get(index).getAsJsonObject();
            float gap = Math.abs(frame.get("time").getAsFloat() - time);
            if (gap < best) {
                nearest = frame;
                best = gap;
            }
        }
        return nearest;
    }

    private static float[] rows(JsonObject frame, String name) {
        JsonArray rows = frame.getAsJsonArray(name);
        float[] values = new float[12];
        for (int row = 0; row < 3; row++) {
            JsonArray source = rows.get(row).getAsJsonArray();
            for (int column = 0; column < 4; column++) {
                float value = source.get(column).getAsFloat();
                values[row * 4 + column] = column == 3 ? value * BLOCK : value;
            }
        }
        return values;
    }

    /** 子矩阵原点在父局部坐标里的位置，和运行时同一行主序。 */
    private static float[] parentPoint(float[] parent, float[] child, float[] local) {
        float originX = child[3] - parent[3];
        float originY = child[7] - parent[7];
        float originZ = child[11] - parent[11];
        float worldX = child[3] - (parent[0] * local[0] + parent[1] * local[1] + parent[2] * local[2] + parent[3]);
        float worldY = child[7] - (parent[4] * local[0] + parent[5] * local[1] + parent[6] * local[2] + parent[7]);
        float worldZ = child[11] - (parent[8] * local[0] + parent[9] * local[1] + parent[10] * local[2] + parent[11]);
        return new float[] {
                parent[0] * worldX + parent[4] * worldY + parent[8] * worldZ,
                parent[1] * worldX + parent[5] * worldY + parent[9] * worldZ,
                parent[2] * worldX + parent[6] * worldY + parent[10] * worldZ,
                originX,
                originY,
                originZ
        };
    }

    private static void assertNear(String context, JsonObject frame, String label, float[] actual, float[] expected,
                                   float tolerance) {
        for (int index = 0; index < 3; index++) {
            if (Math.abs(actual[index] - expected[index]) > tolerance) {
                throw new IllegalStateException(context + " " + frame.get("time") + " " + label
                        + " 偏差 " + actual[index] + "，允许 " + tolerance);
            }
        }
    }
}
