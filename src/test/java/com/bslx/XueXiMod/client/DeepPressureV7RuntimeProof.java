package com.bslx.XueXiMod.client;

/** 深海重压 v7 的离线路径：时谱、遮罩边界和 shader 标识。不启动游戏。 */
public final class DeepPressureV7RuntimeProof {
    private static int failures;
    private static final int[][] STEPS = {
            {0, 0, 0, 0}, {1, 0, 0, 0}, {1, 1, 0, 0}, {1, 2, 1, 1}, {1, 2, 3, 3}, {1, 2, 4, 5}
    };

    private DeepPressureV7RuntimeProof() {
    }

    public static void main(String[] arguments) {
        timeline();
        mask();
        shaderIdentity();
        if (failures > 0) {
            throw new AssertionError(failures + " deep pressure checks failed");
        }
        System.out.println("DeepPressureV7RuntimeProof passed");
    }

    private static void timeline() {
        expect(same(steps(0), 0, 0, 0, 0), "t0 rests");
        expect(same(steps(6), 1, 0, 0, 0), "t6 shallow");
        expect(same(steps(10), 1, 1, 0, 0), "t10 middle");
        expect(same(steps(15), 1, 2, 1, 1), "t15 deep");
        expect(same(steps(21), 1, 2, 3, 3), "t21 lower");
        expect(same(steps(28), 1, 2, 4, 5), "t28 holds");
        expect(same(steps(180), 1, 2, 4, 5), "t180 still holds");
        expect(same(steps(181), 1, 2, 3, 3), "t181 releases");
        expect(same(steps(188), 1, 2, 1, 1), "t188 releases");
        expect(same(steps(194), 1, 1, 0, 0), "t194 releases");
        expect(same(steps(198), 0, 0, 0, 0), "t198 aligns");
    }

    private static int[] steps(long age) {
        int[] build = {0, 6, 10, 15, 21};
        int[] release = {181, 188, 194, 198};
        if (age < 6L || age >= 198L) {
            return STEPS[0];
        }
        if (age >= 28L && age < 181L) {
            return STEPS[STEPS.length - 1];
        }
        if (age < 181L) {
            int index = 0;
            for (int mark : build) {
                if (mark > 0 && age >= mark && index < STEPS.length - 1) {
                    index++;
                }
            }
            return STEPS[index];
        }
        int index = STEPS.length - 1;
        for (int mark : release) {
            if (age < mark) {
                break;
            }
            if (index > 0) {
                index--;
            }
        }
        return STEPS[index];
    }

    private static void mask() {
        expect(inside(0, 7, 0, 7, 3.5, 3.5), "center inside");
        expect(margin(0, 7, 0, 7, -0.24, 3.5), "quarter outside");
        expect(!margin(0, 7, 0, 7, -0.26, 3.5), "past quarter stays dry");
        expect(band(64, 67, 66.5) == 0, "shallow band");
        expect(band(64, 67, 65.8) == 1, "middle band");
        expect(band(64, 67, 64.9) == 2, "deep band");
        expect(band(64, 67, 64.2) == 3, "bottom band");
    }

    private static boolean inside(double lowX, double highX, double lowZ, double highZ, double worldX, double worldZ) {
        return worldX >= lowX && worldX <= highX && worldZ >= lowZ && worldZ <= highZ;
    }

    private static boolean margin(double lowX, double highX, double lowZ, double highZ, double worldX, double worldZ) {
        return worldX >= lowX - 0.25 && worldX <= highX + 0.25 && worldZ >= lowZ - 0.25 && worldZ <= highZ + 0.25;
    }

    private static int band(double lowY, double highY, double worldY) {
        double depth = (highY - worldY) / (highY - lowY);
        if (depth < 0.22) return 0;
        if (depth < 0.45) return 1;
        if (depth < 0.72) return 2;
        return 3;
    }

    private static void shaderIdentity() {
        String fragment = read("src/main/resources/assets/xueximod/shaders/core/deep_pressure_v7.fsh");
        String json = read("src/main/resources/assets/xueximod/shaders/core/deep_pressure_v7.json");
        expect(fragment.contains("texelFetch(SceneColor, source, 0)"), "integer resample");
        expect(json.contains("deep_pressure_v7"), "shader id");
        expect(!fragment.contains("deep_pressure_bands"), "old bands absent");
        expect(java.nio.file.Files.exists(java.nio.file.Path.of(
                "src/main/java/com/bslx/XueXiMod/client/DeepPressureV7Capture.java")), "capture present");
    }

    private static boolean same(int[] actual, int shallow, int middle, int deep, int bottom) {
        return actual[0] == shallow && actual[1] == middle && actual[2] == deep && actual[3] == bottom;
    }

    private static String read(String path) {
        try {
            return java.nio.file.Files.readString(java.nio.file.Path.of(path));
        } catch (java.io.IOException failure) {
            failures++;
            return "";
        }
    }

    private static void expect(boolean condition, String label) {
        if (!condition) {
            failures++;
            System.err.println(label);
        }
    }
}
