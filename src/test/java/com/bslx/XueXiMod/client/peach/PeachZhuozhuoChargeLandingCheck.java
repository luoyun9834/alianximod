package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.LandingData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.TrackData;
import com.bslx.XueXiMod.status.wood.peach.PeachLandingLayout;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;
import java.util.zip.ZipFile;

/** 核对蓄力原轨采样和真实落点相位。不启动游戏，也不读取世界。 */
public final class PeachZhuozhuoChargeLandingCheck {
    private static final Path ZIP = Path.of("src/main/resources/assets/xueximod/models/effect/peach_zhuozhuo/peach_zhuozhuo_v3r2.fx.zip");

    private PeachZhuozhuoChargeLandingCheck() {
    }

    public static void main(String[] args) throws Exception {
        checkCharge();
        checkLanding();
        checkScatter();
        System.out.println("PeachZhuozhuoChargeLandingCheck ok");
    }

    private static void checkCharge() throws Exception {
        JsonObject attached;
        JsonArray landing;
        try (ZipFile zip = new ZipFile(ZIP.toFile())) {
            attached = json(zip, "petal-attached.json").getAsJsonObject();
            landing = json(zip, "petal-landing.json").getAsJsonArray();
        }
        TrackData outer = track(attached, "A1/A/0");
        TrackData inner = track(attached, "A1/A/7");
        require(outer.release() > PeachChargeBloom.OPEN_SOURCE_SECONDS, "outer release");
        require(inner.release() > PeachChargeBloom.OPEN_SOURCE_SECONDS, "inner release");
        float[] closed = PeachChargeBloom.attachedSample(outer, 0.0F, 0.0F);
        float[] half = PeachChargeBloom.attachedSample(outer, PeachChargeBloom.sourceSeconds(0.5F), 0.0F);
        float[] full = PeachChargeBloom.attachedSample(outer, PeachChargeBloom.sourceSeconds(1.0F), 0.0F);
        require(closed[7] < half[7] && half[7] < full[7], "outer scale " + closed[7] + " " + half[7] + " " + full[7]);
        require(full[7] > 0.95F, "full outer scale");
        float[] innerHalf = PeachChargeBloom.attachedSample(inner, PeachChargeBloom.sourceSeconds(0.5F), 0.0F);
        require(innerHalf[7] < half[7], "slot delay " + innerHalf[7] + " " + half[7]);
        float[] held = PeachChargeBloom.attachedSample(outer, 0.0F, PeachChargeBloom.OPEN_SOURCE_SECONDS);
        require(distance(held, full) < 1.0E-4F, "held full");
        require(distance(held, closed) > 0.02F, "held is not closed");
        require(PeachChargeBloom.budScale(0.0F) > 0.99F, "bud closed");
        require(PeachChargeBloom.budScale(PeachChargeBloom.OPEN_SOURCE_SECONDS) < 0.01F, "bud open");
        require(landing.size() == 24, "landing count");
    }

    private static void checkLanding() {
        UUID owner = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID target = UUID.fromString("22222222-2222-2222-2222-222222222222");
        double[] first = PeachLandingLayout.anchors(owner, target, 1L, 10.0d, 20.0d, 4, new double[0], new double[0]);
        double[] again = PeachLandingLayout.anchors(owner, target, 1L, 10.0d, 20.0d, 4, new double[0], new double[0]);
        double[] next = PeachLandingLayout.anchors(owner, target, 2L, 10.0d, 20.0d, 4, new double[0], new double[0]);
        require(same(first, again), "stable anchors");
        require(!same(first, next), "rounds differ");
        require(distinct(first, 0.2d), "lots differ");
        require(inside(first, 10.0d, 20.0d, 2.51d), "radius");
        double[] single = PeachLandingLayout.anchors(owner, target, 1L, 10.0d, 20.0d, 1, new double[0], new double[0]);
        double[] blocked = PeachLandingLayout.anchors(owner, target, 1L, 10.0d, 20.0d, 1,
                new double[] {single[0]}, new double[] {single[1]});
        require(Math.hypot(blocked[0] - single[0], blocked[1] - single[1]) > 0.7d, "occupied moved");

        PeachLandingLayout.Span self = new PeachLandingLayout.Span(0.0d, 1.0d, 0.0d, 1.0d, 1.0d);
        double[] narrow = PeachLandingLayout.safeHalf(0.98d, 0.5d, self, null, null, null, null);
        require(narrow[0] < 0.03d && narrow[1] > 0.4d, "edge half");
        PeachLandingLayout.Span east = new PeachLandingLayout.Span(1.0d, 2.0d, 0.0d, 1.0d, 1.0d);
        double[] seam = PeachLandingLayout.safeHalf(0.98d, 0.5d, self, east, null, null, null);
        require(seam[0] > 0.8d && seam[0] <= PeachLandingLayout.HALF_CAP, "seam widened " + seam[0]);
        PeachLandingLayout.Span step = new PeachLandingLayout.Span(1.0d, 2.0d, 0.0d, 1.0d, 1.5d);
        double[] stepped = PeachLandingLayout.safeHalf(0.98d, 0.5d, self, step, null, null, null);
        require(Math.abs(stepped[0] - narrow[0]) < 1.0E-6d, "step ignored");
        PeachLandingLayout.Span gap = new PeachLandingLayout.Span(1.2d, 2.0d, 0.0d, 1.0d, 1.0d);
        double[] gapped = PeachLandingLayout.safeHalf(0.98d, 0.5d, self, gap, null, null, null);
        require(Math.abs(gapped[0] - narrow[0]) < 1.0E-6d, "gap ignored");
        PeachLandingLayout.Span thin = new PeachLandingLayout.Span(0.4d, 0.6d, 0.0d, 1.0d, 1.0d);
        double[] thinHalf = PeachLandingLayout.safeHalf(0.5d, 0.5d, thin, east, null, null, null);
        require(thinHalf[0] <= 0.1d + 1.0E-6d, "narrow stays");
    }

    private static void checkScatter() {
        UUID root = UUID.fromString("33333333-3333-3333-3333-333333333333");
        UUID other = UUID.fromString("44444444-4444-4444-4444-444444444444");
        float yaw = PeachPetalScatter.yaw(root);
        require(yaw == PeachPetalScatter.yaw(root), "yaw stable");
        require(yaw != PeachPetalScatter.yaw(other), "roots differ");
        float[] offset = {0.42F, -0.18F};
        LandingData landing = new LandingData("mesh", offset, new float[] {0.0F, 0.0F, 0.0F, 1.0F}, 1.0F);
        float[] end = PeachZhuozhuoPetals.supportPoint(new float[] {3.0F, 4.0F, 5.0F}, landing.offset(),
                new float[] {0.0F, 1.0F, 0.0F}, new float[] {0.2F, 0.2F}, root);
        float[] same = PeachZhuozhuoPetals.supportPoint(new float[] {3.0F, 4.0F, 5.0F}, landing.offset(),
                new float[] {0.0F, 1.0F, 0.0F}, new float[] {0.2F, 0.2F}, root);
        float[] moved = PeachZhuozhuoPetals.supportPoint(new float[] {3.0F, 4.0F, 5.0F}, landing.offset(),
                new float[] {0.0F, 1.0F, 0.0F}, new float[] {0.2F, 0.2F}, other);
        require(end[1] == 4.0F && Math.abs(end[0] - 3.0F) <= 0.2F + 1.0E-4F
                && Math.abs(end[2] - 5.0F) <= 0.2F + 1.0E-4F, "inside support");
        require(end[0] == same[0] && end[2] == same[2], "split stable");
        require(end[0] != moved[0] || end[2] != moved[2], "roots place apart");
    }

    private static TrackData track(JsonObject attached, String id) {
        JsonObject track = attached.getAsJsonObject(id);
        JsonArray samples = track.getAsJsonArray("samples");
        float[] flat = new float[samples.size() * 9];
        int cursor = 0;
        for (JsonElement sample : samples) {
            for (JsonElement value : sample.getAsJsonArray()) {
                flat[cursor++] = value.getAsFloat();
            }
        }
        return new TrackData(id, track.get("release").getAsFloat(), track.get("angle").getAsFloat(),
                track.get("radialX").getAsFloat(), flat);
    }

    private static JsonElement json(ZipFile zip, String name) throws Exception {
        try (InputStream input = zip.getInputStream(zip.getEntry(name))) {
            return JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static boolean same(double[] left, double[] right) {
        if (left.length != right.length) {
            return false;
        }
        for (int index = 0; index < left.length; index++) {
            if (Math.abs(left[index] - right[index]) > 1.0E-9d) {
                return false;
            }
        }
        return true;
    }

    private static boolean distinct(double[] points, double gap) {
        for (int left = 0; left < points.length; left += 2) {
            for (int right = left + 2; right < points.length; right += 2) {
                if (Math.hypot(points[left] - points[right], points[left + 1] - points[right + 1]) < gap) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean inside(double[] points, double originX, double originZ, double radius) {
        for (int index = 0; index < points.length; index += 2) {
            if (Math.hypot(points[index] - originX, points[index + 1] - originZ) > radius) {
                return false;
            }
        }
        return true;
    }

    private static float distance(float[] left, float[] right) {
        return (float) Math.sqrt((left[0] - right[0]) * (left[0] - right[0])
                + (left[1] - right[1]) * (left[1] - right[1])
                + (left[2] - right[2]) * (left[2] - right[2]));
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
