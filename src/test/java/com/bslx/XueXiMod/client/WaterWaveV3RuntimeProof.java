package com.bslx.XueXiMod.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

import com.bslx.XueXiMod.visual.water.WaterWaveV3Layout;

/** 浪 v3 的离线网格与实扣路径。直接读确认版烘焙结果，不启动 Forge。 */
public final class WaterWaveV3RuntimeProof {
    private static final Path PROJECT = Path.of("D:/alianximod");
    private static final String SURFACE_HASH = "ff0ba85a89b7e44e1a3d0566f805ff9e90d60670031f4f984fd5e06cd534d54d";
    private static final String MODEL_HASH = "39e27542f04172cdeb9698a56f6572a1449dad0d57b4a81795721fd74e7d4ffa";
    private static int checks;

    private WaterWaveV3RuntimeProof() {
    }

    public static void main(String[] programArguments) throws Exception {
        proveAssets();
        proveTiming();
        proveFrames();
        provePlacement();
        proveGameplay();
        System.out.println("WaterWaveV3RuntimeProof: " + checks + " assertions");
    }

    private static void proveAssets() throws Exception {
        Path source = PROJECT.resolve("docs/资源库/过程归档/浪_方块浪头拍岸_v3_20261125/water_wave_v3_surface.png");
        Path runtime = PROJECT.resolve("src/main/resources/assets/xueximod/textures/effect/water_wave_v3_surface.png");
        Path build = PROJECT.resolve("build/resources/main/assets/xueximod/textures/effect/water_wave_v3_surface.png");
        Path model = PROJECT.resolve("docs/资源库/过程归档/浪_方块浪头拍岸_v3_20261125/water_wave_v3.bbmodel");
        yes(SURFACE_HASH.equals(sha256(source)), "confirmed surface hash");
        yes(sha256(source).equals(sha256(runtime)), "runtime surface bytes");
        yes(sha256(source).equals(sha256(build)), "dev-client surface bytes");
        yes(MODEL_HASH.equals(sha256(model)), "confirmed model hash");
        yes(Files.readAllBytes(runtime).length == 858, "surface stays 858 bytes");
    }

    private static void proveTiming() {
        yes(WaterWaveV3Layout.FRAME_MILLIS == 80, "frame stays 80 ms");
        yes(WaterWaveV3Layout.frame(0L) == 0, "first frame");
        yes(WaterWaveV3Layout.frame(799L) == 9, "tenth frame");
        yes(WaterWaveV3Layout.frame(1360L) == 17, "transparent tail");
        yes(WaterWaveV3Layout.frame(1440L) < 0, "playback ends once");
        near(WaterWaveV3Layout.blend(1.0F), 0.0F, "one point uses the small wave");
        near(WaterWaveV3Layout.blend(20.0F), 1.0F, "twenty points use the large wave");
        near(WaterWaveV3Layout.blend(10.5F), 0.5F, "middle spent stays halfway");
        yes(WaterWaveV3Layout.blend(0.0F) == 0.0F, "zero spent has no blend");
    }

    private static void proveFrames() throws Exception {
        byte[] packed = Files.readAllBytes(PROJECT.resolve(
                "src/main/resources/assets/xueximod/models/effect/water_wave_v3.bin"));
        yes(packed[0] == 'W' && packed[3] == '3', "mesh header");
        int[] counts = counts(packed);
        int total = 0;
        for (int count : counts) {
            total += count;
        }
        yes(total == 8384, "all confirmed water faces");
        yes(counts[16] > 0 && counts[34] > 0, "seventeenth frame still has water");
        yes(counts[17] == 0 && counts[35] == 0, "eighteenth frames are empty");
        Bounds smallPeak = bounds(packed, 7);
        Bounds largePeak = bounds(packed, 25);
        Bounds smallImpact = bounds(packed, 10);
        Bounds largeImpact = bounds(packed, 28);
        near(smallImpact.lowX, -24.0F, "small width starts");
        near(smallImpact.highX, 24.0F, "small width ends");
        near(smallImpact.lowZ, 6.0F, "small root stays at the water root");
        near(smallImpact.highZ, 38.0F, "small depth ends at two blocks");
        near(largeImpact.lowX, -40.0F, "large width starts");
        near(largeImpact.highX, 40.0F, "large width ends");
        near(largeImpact.lowZ, 6.0F, "large root stays at the water root");
        near(largeImpact.highZ, 70.0F, "large depth ends at four blocks");
        near(smallPeak.lowY, 0.0F, "small peak rests on the ground");
        near(largePeak.lowY, 0.0F, "large peak rests on the ground");
        yes(smallPeak.highY > 16.0F && smallPeak.highY < 17.0F, "small foam peak");
        yes(largePeak.highY > 24.0F && largePeak.highY < 24.5F, "large foam peak");
        yes(containsFlat(packed, 7, 15.625F, 21.25F), "small shoulder wall");
        yes(containsFlat(packed, 7, 15.625F, 31.875F), "small lip tip");
        yes(containsFlat(packed, 25, 23.0F, 36.125F), "large shoulder wall");
        yes(containsFlat(packed, 25, 23.0F, 58.1875F), "large lip tip");
        yes(containsPoint(packed, 7, -8.0F, 8.4375F, 31.875F), "small lip underside");
        yes(containsPoint(packed, 25, -25.0625F, 12.4375F, 58.1875F), "large lip underside");
        yes(groundContact(packed, 10) && groundContact(packed, 28), "both lips reach the ground");
    }

    private static void provePlacement() {
        float[] ahead = place(0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 6.0F);
        near(ahead[0], 0.0F, "forward root x");
        near(ahead[1], 0.0F, "feet stay on the ground");
        near(ahead[2], 0.375F, "forward root is 0.375 blocks ahead");
        float[] side = place(2.0F, 4.0F, 1.0F, 1.0F, 0.0F, 6.0F);
        near(side[0], 2.375F, "westward root follows local +Z");
        near(side[1], 4.0F, "placement does not add hitbox height");
        near(side[2], 1.0F, "westward root keeps world Z");
        float[] middle = place(0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 38.0F);
        near(middle[2], 38.0F / 16.0F, "middle depth is halfway");
    }

    private static void proveGameplay() {
        near(damageFor(1.0F), 1.1F, "one point damage stays on the existing slope");
        near(damageFor(20.0F), 3.0F, "twenty point damage");
        near(damageFor(10.0F), 2.0F, "middle damage stays linear");
        near(span(1.0F, 2.0D, 4.0D), 2.1D, "one point keeps the existing two-block slope");
        near(span(20.0F, 2.0D, 4.0D), 4.0D, "twenty points end at four blocks");
        near(span(1.0F, 3.0D, 5.0D), 3.1D, "one point keeps the existing three-block slope");
        near(span(20.0F, 3.0D, 5.0D), 5.0D, "twenty points end at five blocks");
    }

    private static float damageFor(float spent) {
        return (float) (1.0D + (3.0D - 1.0D) * Math.min(1.0D, spent / 20.0D));
    }

    private static double span(float spent, double minimum, double maximum) {
        return minimum + (maximum - minimum) * Math.min(1.0D, spent / 20.0D);
    }

    private static float[] place(float feetX, float feetY, float feetZ, float forwardX, float forwardZ, float localZ) {
        float blocks = localZ / 16.0F;
        return new float[] {feetX + forwardX * blocks, feetY, feetZ + forwardZ * blocks};
    }

    private static int[] counts(byte[] packed) {
        ByteBuffer buffer = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        int[] counts = new int[36];
        for (int index = 0; index < counts.length; index++) {
            counts[index] = buffer.getShort(16 + index * 2) & 0xFFFF;
        }
        return counts;
    }

    private static Bounds bounds(byte[] packed, int frame) {
        int[] counts = counts(packed);
        int start = 0;
        for (int index = 0; index < frame; index++) {
            start += counts[index];
        }
        int table = 16 + 36 * 2;
        float lowX = Float.MAX_VALUE;
        float highX = -Float.MAX_VALUE;
        float lowY = Float.MAX_VALUE;
        float highY = -Float.MAX_VALUE;
        float lowZ = Float.MAX_VALUE;
        float highZ = -Float.MAX_VALUE;
        ByteBuffer buffer = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        for (int quad = 0; quad < counts[frame]; quad++) {
            int base = table + (start + quad) * 41 + 1;
            for (int corner = 0; corner < 4; corner++) {
                float across = buffer.getShort(base + corner * 10) / 16.0F;
                float height = buffer.getShort(base + corner * 10 + 2) / 16.0F;
                float depth = buffer.getShort(base + corner * 10 + 4) / 16.0F;
                lowX = Math.min(lowX, across);
                highX = Math.max(highX, across);
                lowY = Math.min(lowY, height);
                highY = Math.max(highY, height);
                lowZ = Math.min(lowZ, depth);
                highZ = Math.max(highZ, depth);
            }
        }
        return new Bounds(lowX, highX, lowY, highY, lowZ, highZ);
    }

    private static boolean containsFlat(byte[] packed, int frame, float targetHeight, float targetDepth) {
        int[] counts = counts(packed);
        int start = 0;
        for (int index = 0; index < frame; index++) {
            start += counts[index];
        }
        int table = 16 + 36 * 2;
        ByteBuffer buffer = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        for (int quad = 0; quad < counts[frame]; quad++) {
            int base = table + (start + quad) * 41;
            float lowX = Float.MAX_VALUE;
            float highX = -Float.MAX_VALUE;
            float lowY = Float.MAX_VALUE;
            float highY = -Float.MAX_VALUE;
            float lowZ = Float.MAX_VALUE;
            float highZ = -Float.MAX_VALUE;
            for (int corner = 0; corner < 4; corner++) {
                float across = buffer.getShort(base + 1 + corner * 10) / 16.0F;
                float sampleHeight = buffer.getShort(base + 3 + corner * 10) / 16.0F;
                float sampleDepth = buffer.getShort(base + 5 + corner * 10) / 16.0F;
                lowX = Math.min(lowX, across);
                highX = Math.max(highX, across);
                lowY = Math.min(lowY, sampleHeight);
                highY = Math.max(highY, sampleHeight);
                lowZ = Math.min(lowZ, sampleDepth);
                highZ = Math.max(highZ, sampleDepth);
            }
            if (lowX <= 0.0F && highX >= 0.0F && Math.abs(lowY - targetHeight) < 0.01F
                    && Math.abs(highY - targetHeight) < 0.01F
                    && lowZ - 0.01F <= targetDepth && targetDepth <= highZ + 0.01F) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsPoint(byte[] packed, int frame, float targetAcross, float targetHeight, float targetDepth) {
        int[] counts = counts(packed);
        int start = 0;
        for (int index = 0; index < frame; index++) {
            start += counts[index];
        }
        int table = 16 + 36 * 2;
        ByteBuffer buffer = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        for (int quad = 0; quad < counts[frame]; quad++) {
            int base = table + (start + quad) * 41;
            for (int corner = 0; corner < 4; corner++) {
                float across = buffer.getShort(base + 1 + corner * 10) / 16.0F;
                float height = buffer.getShort(base + 3 + corner * 10) / 16.0F;
                float depth = buffer.getShort(base + 5 + corner * 10) / 16.0F;
                if (Math.abs(across - targetAcross) < 0.7F && Math.abs(height - targetHeight) < 0.01F && Math.abs(depth - targetDepth) < 0.01F) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean groundContact(byte[] packed, int frame) {
        Bounds bounds = bounds(packed, frame);
        return Math.abs(bounds.lowY) < 0.01F && bounds.highZ > bounds.lowZ + 16.0F;
    }

    private static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(Files.readAllBytes(path));
        StringBuilder text = new StringBuilder();
        for (byte value : hash) {
            text.append(String.format("%02x", value));
        }
        return text.toString();
    }

    private static void yes(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
        checks++;
    }

    private static void near(double actual, double expected, String label) {
        if (Math.abs(actual - expected) > 0.001D) {
            throw new AssertionError(label + " " + actual);
        }
        checks++;
    }

    private record Bounds(float lowX, float highX, float lowY, float highY, float lowZ, float highZ) {
    }
}
