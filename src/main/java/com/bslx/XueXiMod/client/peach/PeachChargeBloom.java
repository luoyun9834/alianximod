package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.PointData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.TrackData;

import java.util.ArrayList;
import java.util.List;

/** 蓄力期按 v3r2 原开放轨采样。满熟停在 0.46 源秒，不离萼。 */
public final class PeachChargeBloom {
    public static final float OPEN_SOURCE_SECONDS = 0.46F;

    private PeachChargeBloom() {
    }

    public static float sourceSeconds(float progress) {
        return OPEN_SOURCE_SECONDS * clamp(progress);
    }

    public static List<PeachZhuozhuoPetals.NodeDraw> nodes(PeachZhuozhuoPackage pack, PointData point,
                                                          int branchIndex, float progress) {
        if (pack == null || point == null || branchIndex < 0 || branchIndex > 2) {
            return List.of();
        }
        float seconds = sourceSeconds(progress);
        String letter = letter(branchIndex);
        List<PeachZhuozhuoPetals.NodeDraw> nodes = new ArrayList<>();
        nodes.add(new PeachZhuozhuoPetals.NodeDraw("SPRIG_" + letter, 1.0F));
        nodes.add(new PeachZhuozhuoPetals.NodeDraw("BUD_" + letter, budScale(seconds)));
        for (int slot = 0; slot < 8; slot++) {
            TrackData track = pack.track(point.pointId() + "/" + letter + "/" + slot);
            float[] sample = track == null ? null : PeachZhuozhuoMath.sample(track, seconds);
            if (sample == null || sample.length < 8 || Math.abs(sample[7]) <= 0.0001F) {
                continue;
            }
            nodes.add(new PeachZhuozhuoPetals.NodeDraw(letter + "/" + slot, sample[7]));
        }
        return List.copyOf(nodes);
    }

    public static float[] local(PeachZhuozhuoPackage pack, PointData point, int branchIndex, int slot,
                                float progress) {
        if (pack == null || point == null || slot < 0 || slot > 7) {
            return null;
        }
        TrackData track = pack.track(point.pointId() + "/" + letter(branchIndex) + "/" + slot);
        return attachedSample(track, sourceSeconds(progress), 0.0F);
    }

    public static float[] attachedSample(TrackData track, float eventSeconds, float heldOpen) {
        if (track == null) {
            return null;
        }
        return PeachZhuozhuoMath.sample(track, Math.max(Math.max(0.0F, eventSeconds), heldOpen));
    }

    public static float budScale(float seconds) {
        if (seconds <= 0.13F) {
            return lerp(1.0F, 0.68F, seconds / 0.13F);
        }
        return lerp(0.68F, 0.0001F, (seconds - 0.13F) / 0.12F);
    }

    private static String letter(int branchIndex) {
        return branchIndex == 0 ? "A" : branchIndex == 1 ? "B" : "C";
    }

    private static float lerp(float start, float end, float amount) {
        return start + (end - start) * clamp(amount);
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
