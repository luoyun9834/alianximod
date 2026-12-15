package com.bslx.XueXiMod.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

import com.bslx.XueXiMod.visual.water.WaterDisperseV2Layout;

/** 排澜 v2 的离线水壳与施放边界。直接读确认版烘焙结果，不启动 Forge。 */
public final class WaterDisperseV2RuntimeProof {
    private static final Path PROJECT = Path.of("D:/alianximod");
    private static final String BED_HASH = "6d5a24c44ab4b72f39fabd780dca80641a693f19526683f66fdf40b870a342b8";
    private static final String FOLD_HASH = "3c937f0f32f0fe46ae50799e668f91746caf43f2e07537d8edacc7d3a2b50b83";
    private static final String SIDE_HASH = "2a5a03097316a513115fb1fa28540be316c5cd1a25df76917761b1bf269fe136";
    private static final String MESH_HASH = "c4137f3b86aa2dbb391224c2b049006924258c1f5e9297360ef464a23c368efa";
    private static int checks;

    private WaterDisperseV2RuntimeProof() {
    }

    public static void main(String[] programArguments) throws Exception {
        proveAssets();
        proveTiming();
        proveShell();
        proveFacing();
        System.out.println("WaterDisperseV2RuntimeProof: " + checks + " assertions");
    }

    private static void proveAssets() throws Exception {
        Path archive = PROJECT.resolve("docs/资源库/过程归档/排澜_翻水开路_v2_20261127");
        Path runtime = PROJECT.resolve("src/main/resources/assets/xueximod");
        Path build = PROJECT.resolve("build/resources/main/assets/xueximod");
        yes(BED_HASH.equals(sha256(archive.resolve("water_disperse_v2_bed.png"))), "confirmed bed hash");
        yes(FOLD_HASH.equals(sha256(archive.resolve("water_disperse_v2_fold.png"))), "confirmed fold hash");
        yes(SIDE_HASH.equals(sha256(archive.resolve("water_disperse_v2_water_sides.png"))), "confirmed side hash");
        yes(same(archive.resolve("water_disperse_v2_bed.png"), runtime.resolve("textures/effect/water_disperse_v2_bed.png")), "runtime bed");
        yes(same(archive.resolve("water_disperse_v2_fold.png"), runtime.resolve("textures/effect/water_disperse_v2_fold.png")), "runtime fold");
        yes(same(archive.resolve("water_disperse_v2_water_sides.png"), runtime.resolve("textures/effect/water_disperse_v2_water_sides.png")), "runtime sides");
        yes(same(runtime.resolve("textures/effect/water_disperse_v2_bed.png"), build.resolve("textures/effect/water_disperse_v2_bed.png")), "dev bed");
        yes(same(runtime.resolve("textures/effect/water_disperse_v2_fold.png"), build.resolve("textures/effect/water_disperse_v2_fold.png")), "dev fold");
        yes(same(runtime.resolve("textures/effect/water_disperse_v2_water_sides.png"), build.resolve("textures/effect/water_disperse_v2_water_sides.png")), "dev sides");
        yes(MESH_HASH.equals(sha256(runtime.resolve("models/effect/water_disperse_v2.bin"))), "runtime mesh hash");
        yes(same(runtime.resolve("models/effect/water_disperse_v2.bin"), build.resolve("models/effect/water_disperse_v2.bin")), "dev mesh");
    }

    private static void proveTiming() {
        yes(WaterDisperseV2Layout.FRAME_COUNT == 22, "visible frames skip both holds");
        yes(WaterDisperseV2Layout.PLAY_MILLIS == 2760, "visible playback is 2.76 seconds");
        yes(WaterDisperseV2Layout.frame(0L) == 0, "water starts immediately");
        yes(WaterDisperseV2Layout.frame(119L) == 0, "first visible cell holds 120 ms");
        yes(WaterDisperseV2Layout.frame(120L) == 1, "second visible cell");
        yes(WaterDisperseV2Layout.frame(1270L) == 12, "peak is the thirteenth visible cell");
        yes(WaterDisperseV2Layout.frame(2759L) == 21, "last water cell");
        yes(WaterDisperseV2Layout.frame(2760L) < 0, "dry ground clears the shell");
    }

    private static void proveShell() throws Exception {
        byte[] packed = Files.readAllBytes(PROJECT.resolve(
                "src/main/resources/assets/xueximod/models/effect/water_disperse_v2.bin"));
        yes(packed[0] == 'W' && packed[1] == 'D' && packed[3] == '2', "mesh header");
        int[] counts = counts(packed);
        yes(counts.length == 22, "twenty-two baked frames");
        yes(counts[0] > 0 && counts[21] > 0, "first and last visible frames have water");
        yes(counts[12] == 528, "peak keeps the confirmed shell count");
        Bounds peak = bounds(packed, 12);
        near(peak.lowY, 0.0F, "peak rests on the feet");
        yes(peak.highY <= 6.0F && peak.highY > 5.0F, "lip stays within 0.375 blocks");
        yes(peak.highZ <= 128.0F && peak.lowX >= -24.0F && peak.highX <= 24.0F, "peak stays inside the eight-by-three lane");
        yes(hasGap(packed, 12), "peak keeps a real underside gap");
    }

    private static void proveFacing() {
        float forwardX = 0.0F;
        float forwardZ = 1.0F;
        float yaw = (float) (Math.atan2(forwardZ, forwardX) * (180.0D / Math.PI)) - 90.0F;
        float turned = (float) Math.toRadians(-yaw);
        float worldX = (float) (0.0D * Math.cos(turned) + 16.0D * Math.sin(turned));
        float worldZ = (float) (-0.0D * Math.sin(turned) + 16.0D * Math.cos(turned));
        near(worldX, 0.0F, "local forward has no sideways drift at yaw zero");
        near(worldZ, 16.0F, "local forward follows world +Z at yaw zero");
        yes(WaterDisperseV2Layout.PATH_LENGTH == 8.0D && WaterDisperseV2Layout.PATH_WIDTH == 3.0D, "gameplay lane stays eight by three");
    }

    private static int[] counts(byte[] packed) {
        ByteBuffer header = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        int frameCount = header.getShort(6) & 0xFFFF;
        int[] counts = new int[frameCount];
        for (int frameIndex = 0; frameIndex < frameCount; frameIndex++) {
            counts[frameIndex] = header.getShort(16 + frameIndex * 2) & 0xFFFF;
        }
        return counts;
    }

    private static Bounds bounds(byte[] packed, int frame) {
        ByteBuffer mesh = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        int[] counts = counts(packed);
        int cursor = 0;
        for (int frameIndex = 0; frameIndex < frame; frameIndex++) {
            cursor += counts[frameIndex];
        }
        int start = 16 + counts.length * 2 + cursor * 33;
        Bounds bounds = new Bounds();
        for (int quadIndex = 0; quadIndex < counts[frame]; quadIndex++) {
            int offset = start + quadIndex * 33 + 9;
            for (int corner = 0; corner < 4; corner++) {
                bounds.include(mesh.getShort(offset), mesh.getShort(offset + 2), mesh.getShort(offset + 4));
                offset += 6;
            }
        }
        return bounds;
    }

    private static boolean hasGap(byte[] packed, int frame) {
        ByteBuffer mesh = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        int[] counts = counts(packed);
        int cursor = 0;
        for (int frameIndex = 0; frameIndex < frame; frameIndex++) {
            cursor += counts[frameIndex];
        }
        int start = 16 + counts.length * 2 + cursor * 33;
        for (int quadIndex = 0; quadIndex < counts[frame]; quadIndex++) {
            int offset = start + quadIndex * 33;
            if ((mesh.get(offset) & 0xFF) != 1) {
                continue;
            }
            short low = Short.MAX_VALUE;
            for (int corner = 0; corner < 4; corner++) {
                low = (short) Math.min(low, mesh.getShort(offset + 9 + corner * 6 + 2));
            }
            if (low > 2) {
                return true;
            }
        }
        return false;
    }

    private static boolean same(Path left, Path right) throws Exception {
        return sha256(left).equals(sha256(right));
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

    private static void near(float actual, float expected, String label) {
        yes(Math.abs(actual - expected) < 0.001F, label);
    }

    private static final class Bounds {
        private float lowX = Float.POSITIVE_INFINITY;
        private float lowY = Float.POSITIVE_INFINITY;
        private float lowZ = Float.POSITIVE_INFINITY;
        private float highX = Float.NEGATIVE_INFINITY;
        private float highY = Float.NEGATIVE_INFINITY;
        private float highZ = Float.NEGATIVE_INFINITY;

        private void include(short modelX, short modelY, short modelZ) {
            lowX = Math.min(lowX, modelX);
            lowY = Math.min(lowY, modelY);
            lowZ = Math.min(lowZ, modelZ);
            highX = Math.max(highX, modelX);
            highY = Math.max(highY, modelY);
            highZ = Math.max(highZ, modelZ);
        }
    }
}
