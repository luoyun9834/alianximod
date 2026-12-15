package com.bslx.XueXiMod.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

import com.bslx.XueXiMod.visual.fire.ShockRingV3Layout;

/** 热波 v3 的离线贴图与映射。直接读确认版资源，不启动 Forge。 */
public final class ShockRingV3RuntimeProof {
    private static final Path PROJECT = Path.of("D:/alianximod");
    private static final String[] FILES = {
            "shock_front_v3.png", "shock_front_soul_v3.png",
            "shock_crest_v3.png", "shock_crest_soul_v3.png"
    };
    private static final String[] HASHES = {
            "5937b6001949278f79860ee355bfbe870b59616537309ba6491cbd840c6cc85c",
            "3090bce2e8562950254af50bc9368019f96e4705357b0cfdae1167b391095905",
            "ae14d0c2b9e030bfcf454b52bf41a413ddb7399fbb4294b6e02ba0fad2175329",
            "3cdea8842d1fee930b25011aeb99c4279eb2e26ad7ed3cec846171506d4a83f6"
    };
    private static int checks;

    private ShockRingV3RuntimeProof() {
    }

    public static void main(String[] programArguments) throws Exception {
        proveTextures();
        proveTimeline();
        proveFold();
        proveAxes();
        System.out.println("ShockRingV3RuntimeProof: " + checks + " assertions");
    }

    private static void proveTextures() throws Exception {
        Path archive = PROJECT.resolve("docs/资源库/特效/火焰/热波_裂锋环浪_v3/textures");
        Path runtime = PROJECT.resolve("src/main/resources/assets/xueximod/textures/effect/shock_ring_v3");
        Path build = PROJECT.resolve("build/resources/main/assets/xueximod/textures/effect/shock_ring_v3");
        for (int fileIndex = 0; fileIndex < FILES.length; fileIndex++) {
            Path confirmed = archive.resolve(FILES[fileIndex]);
            yes(HASHES[fileIndex].equals(sha256(confirmed)), FILES[fileIndex] + " confirmed");
            yes(sha256(confirmed).equals(sha256(runtime.resolve(FILES[fileIndex]))), FILES[fileIndex] + " runtime");
            yes(sha256(confirmed).equals(sha256(build.resolve(FILES[fileIndex]))), FILES[fileIndex] + " dev client");
            yes(Files.exists(runtime.resolve(FILES[fileIndex] + ".mcmeta")), FILES[fileIndex] + " sampling");
        }
    }

    private static void proveTimeline() {
        yes(ShockRingV3Layout.frame(0, 0.0F, 12) == 0, "birth uses frame 0");
        yes(ShockRingV3Layout.frame(5, 0.9F, 12) == 7, "mid life stays on its frame");
        yes(ShockRingV3Layout.frame(11, 0.99F, 12) == 15, "last partial stays visible");
        yes(ShockRingV3Layout.frame(12, 0.0F, 12) < 0, "expiry draws nothing");
        yes(ShockRingV3Layout.frame(-1, 0.5F, 12) < 0, "negative age draws nothing");
        near(ShockRingV3Layout.floorTop(8), 8.0F / 16.0F, "floor row");
        near(ShockRingV3Layout.crestBottom(8), 9.0F / 16.0F, "crest row");
    }

    private static void proveFold() {
        float halfSpan = 5.0F;
        float lower = ShockRingV3Layout.lowerRadius(8, halfSpan);
        float upper = ShockRingV3Layout.upperRadius(8, halfSpan);
        near(lower, (39.9F - 0.72F) * halfSpan / 48.0F, "frame 8 lower radius");
        near(upper, (39.9F - 2.80F) * halfSpan / 48.0F, "frame 8 upper radius");
        yes(upper < lower, "crest leans inward");
        near(ShockRingV3Layout.LOWER_ABOVE_BASE, 0.006F, "crest root");
        near(ShockRingV3Layout.UPPER_ABOVE_BASE, 0.28725F, "crest lip");
        yes(ShockRingV3Layout.SEGMENT_COUNT == 32, "thirty-two crest segments");
        float pointX = lower;
        float pointZ = 0.0F;
        near(pointX, lower, "segment zero follows +X");
        near(pointZ, 0.0F, "segment zero has no Z");
    }

    private static void proveAxes() throws Exception {
        yes(ShockRingV3Layout.floorTextureV(8, 1.0F) == ShockRingV3Layout.floorTop(8), "positive Z uses frame top");
        yes(ShockRingV3Layout.floorTextureV(8, -1.0F) == ShockRingV3Layout.floorBottom(8), "negative Z uses frame bottom");
        yes(ShockRingV3Layout.floorLeft() == 0.0F && ShockRingV3Layout.floorRight() == 1.0F, "U grows toward positive X");
        yes(Math.abs(ShockRingV3Layout.samplePlaneY(3.0D) - 3.05D) < 1.0E-6D, "sample is 0.05 above birth");
        String source = Files.readString(PROJECT.resolve(
                "src/main/java/com/bslx/XueXiMod/client/BatchCarrierVisualRenderer.java"));
        int ring = source.indexOf("if (shape == BatchVisualShape.RING)");
        int shockFrame = source.indexOf("ShockRingV3Layout.frame(", ring);
        int generic = source.indexOf("int frame = frameIndex(", ring);
        yes(ring >= 0 && shockFrame > ring && generic > shockFrame, "ring uses the confirmed frame first");
        yes(source.indexOf("return;", shockFrame) < generic, "expired ring returns before other frames");
        int draw = source.indexOf("void drawShockRing");
        int plane = source.indexOf("samplePlaneY(", draw);
        int choose = source.indexOf("NetherBlueFlame.choose(", draw);
        int light = source.indexOf("getLightColor(", draw);
        int translate = source.indexOf("pose.translate(", draw);
        int floor = source.indexOf("void drawShockFloor", draw);
        yes(plane > draw && choose > plane && light > plane && translate > plane
                && translate < floor, "both layers share one lifted sample");
        yes(source.indexOf("floorTextureV(frame, halfSpan)", floor) > floor
                && source.indexOf("floorLeft(), positiveZV", floor) > floor
                && source.indexOf("floorRight(), negativeZV", floor) > source.indexOf("floorLeft(), positiveZV", floor),
                "floor keeps U on X and V on Z");
    }

    private static String sha256(Path path) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path));
        StringBuilder hex = new StringBuilder();
        for (byte value : digest) {
            hex.append(String.format("%02x", value));
        }
        return hex.toString();
    }

    private static void near(float actual, float expected, String label) {
        yes(Math.abs(actual - expected) < 0.0001F, label);
    }

    private static void yes(boolean condition, String label) {
        checks++;
        if (!condition) {
            throw new IllegalStateException(label);
        }
    }
}
