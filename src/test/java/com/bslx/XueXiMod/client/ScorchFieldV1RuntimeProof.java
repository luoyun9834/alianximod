package com.bslx.XueXiMod.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

import com.bslx.XueXiMod.visual.fire.ScorchFieldV1Layout;

/** 灼地 v1 的离线贴图与映射。直接读确认版资源，不启动 Forge。 */
public final class ScorchFieldV1RuntimeProof {
    private static final Path PROJECT = Path.of("D:/alianximod");
    private static final String[] FILES = {
            "field_v1.png", "field_soul_v1.png", "vents_v1.png",
            "vents_soul_v1.png", "cinders_v1.png", "cinders_soul_v1.png"
    };
    private static final String[] HASHES = {
            "aac9b283a7f2137cb65a758dd6a45c97ded63f554b6160ba868e62732f66967c",
            "4a39f5caa139e9d75f925cf6af2c285045bed5b87ba34fec07a4b929a293af82",
            "862ff1c8cd2df647ae3aa757c55355fdefa8dd2744879337acec757691da3685",
            "9bdf086a20201e62c9117a34e0433f2986111863e735a95b34322f61b0b0e772",
            "727f4160463b0253a03a88d481dc69f33275a26d3a498723a95a3834f599e64a",
            "bceef3ac56cd56be4de3905acf7d1d52aa0c9b0ea35834b19e63da94b080cc71"
    };
    private static int checks;

    private ScorchFieldV1RuntimeProof() {
    }

    public static void main(String[] programArguments) throws Exception {
        proveTextures();
        proveTimeline();
        provePlacement();
        System.out.println("ScorchFieldV1RuntimeProof: " + checks + " assertions");
    }

    private static void proveTextures() throws Exception {
        Path archive = PROJECT.resolve("docs/资源库/过程归档/灼地_灼痕火场_v1_20261128/textures");
        Path runtime = PROJECT.resolve("src/main/resources/assets/xueximod/textures/effect/scorch_field_v1");
        Path build = PROJECT.resolve("build/resources/main/assets/xueximod/textures/effect/scorch_field_v1");
        for (int fileIndex = 0; fileIndex < FILES.length; fileIndex++) {
            Path confirmed = archive.resolve(FILES[fileIndex]);
            yes(HASHES[fileIndex].equals(sha256(confirmed)), FILES[fileIndex] + " confirmed");
            yes(sha256(confirmed).equals(sha256(runtime.resolve(FILES[fileIndex]))), FILES[fileIndex] + " runtime");
            yes(sha256(confirmed).equals(sha256(build.resolve(FILES[fileIndex]))), FILES[fileIndex] + " dev client");
        }
    }

    private static void proveTimeline() {
        yes(ScorchFieldV1Layout.pose(0.0D, 100L) == 1, "ignition starts immediately");
        yes(ScorchFieldV1Layout.pose(9.9D, 100L) == 5, "ignition ends before rolling heat");
        yes(ScorchFieldV1Layout.pose(10.0D, 100L) == 6, "rolling heat starts");
        yes(ScorchFieldV1Layout.pose(24.0D, 100L) == 13, "confirmed peak pose");
        yes(ScorchFieldV1Layout.pose(26.0D, 100L) == 6, "rolling heat repeats");
        yes(ScorchFieldV1Layout.pose(86.0D, 100L) == 14, "cooling starts");
        yes(ScorchFieldV1Layout.pose(98.0D, 100L) == 20, "last cooling pose");
        yes(ScorchFieldV1Layout.pose(100.0D, 100L) == 0, "final source frame clears");
        yes(ScorchFieldV1Layout.pose(50.0D, 50L) == 0, "shorter life still reaches the clear pose");
    }

    private static void provePlacement() {
        double centre = 10.0D;
        double half = 2.0D;
        near(place(24, centre, half), 9.5D, "first root stays west of centre");
        near(place(43, centre, half), 10.6875D, "second root stays east of centre");
        near(place(39, centre, half), 10.4375D, "south root follows +Z");
        near(ScorchFieldV1Layout.fieldLeft(13), 5.0F / 8.0F, "peak field column");
        near(ScorchFieldV1Layout.fieldTop(13), 1.0F / 3.0F, "peak field row");
        near(ScorchFieldV1Layout.ventTop(13), 13.0F * 12.0F / 252.0F, "peak vent row");
        yes(ScorchFieldV1Layout.LAUNCH_DELAY[2] == 2 && ScorchFieldV1Layout.FLIGHT_TICKS[1] == 7, "three cinders keep their delays");
        yes(ScorchFieldV1Layout.ROOT_YAW.length == 4, "four vents");
    }

    private static double place(int pixel, double centre, double halfExtent) {
        return centre + (pixel / 64.0D - 0.5D) * 2.0D * halfExtent;
    }

    private static String sha256(Path path) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path));
        StringBuilder hex = new StringBuilder();
        for (byte value : digest) {
            hex.append(String.format("%02x", value));
        }
        return hex.toString();
    }

    private static void yes(boolean condition, String label) {
        checks++;
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    private static void near(double actual, double expected, String label) {
        yes(Math.abs(actual - expected) < 0.0001D, label);
    }
}
