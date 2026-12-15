package com.bslx.XueXiMod.status.wood.peach;

import java.util.UUID;

/** 落点相位与连续顶面半宽。不读世界，也不改落点半径。 */
public final class PeachLandingLayout {
    public static final double SEPARATION = 0.75d;
    public static final double HALF_CAP = 0.9d;
    private static final int TURNS = 8;

    private PeachLandingLayout() {
    }

    public record Span(double minX, double maxX, double minZ, double maxZ, double topY) {
    }

    public static int phaseStep(UUID owner, UUID target, long roundId) {
        int step = (int) Math.floorMod(roundId, 8L);
        if (owner != null) {
            step += (int) Math.floorMod(owner.getLeastSignificantBits(), 8L);
        }
        if (target != null) {
            step += (int) Math.floorMod(target.getLeastSignificantBits(), 8L);
        }
        return Math.floorMod(step, 8);
    }

    public static double[] anchors(UUID owner, UUID target, long roundId, double originX, double originZ,
                                   int lots, double[] occupiedX, double[] occupiedZ) {
        if (lots <= 0) {
            return new double[0];
        }
        double[] chosenX = new double[lots];
        double[] chosenZ = new double[lots];
        double phase = phaseStep(owner, target, roundId) * (Math.PI / 4.0d);
        for (int index = 0; index < lots; index++) {
            double radius = lots <= 1 ? 2.0d : 1.5d + index * (1.0d / (lots - 1));
            double bestX = originX + Math.cos(phase + Math.PI * 2.0d * index / lots) * radius;
            double bestZ = originZ + Math.sin(phase + Math.PI * 2.0d * index / lots) * radius;
            double bestClearance = -1.0d;
            for (int turn = 0; turn < TURNS; turn++) {
                double angle = phase + Math.PI * 2.0d * index / lots + turn * (Math.PI / 4.0d);
                double x = originX + Math.cos(angle) * radius;
                double z = originZ + Math.sin(angle) * radius;
                double clearance = clearance(x, z, chosenX, chosenZ, index, occupiedX, occupiedZ);
                if (clearance > bestClearance) {
                    bestClearance = clearance;
                    bestX = x;
                    bestZ = z;
                }
                if (clearance >= SEPARATION) {
                    break;
                }
            }
            chosenX[index] = bestX;
            chosenZ[index] = bestZ;
        }
        double[] flat = new double[lots * 2];
        for (int index = 0; index < lots; index++) {
            flat[index * 2] = chosenX[index];
            flat[index * 2 + 1] = chosenZ[index];
        }
        return flat;
    }

    public static double[] safeHalf(double anchorX, double anchorZ, Span self, Span positiveX, Span negativeX,
                                    Span positiveZ, Span negativeZ) {
        if (self == null) {
            return new double[] {0.0d, 0.0d};
        }
        double minX = self.minX();
        double maxX = self.maxX();
        double minZ = self.minZ();
        double maxZ = self.maxZ();
        if (joins(self, positiveX, anchorZ, true, true)) {
            maxX = Math.max(maxX, positiveX.maxX());
        }
        if (joins(self, negativeX, anchorZ, true, false)) {
            minX = Math.min(minX, negativeX.minX());
        }
        if (joins(self, positiveZ, anchorX, false, true)) {
            maxZ = Math.max(maxZ, positiveZ.maxZ());
        }
        if (joins(self, negativeZ, anchorX, false, false)) {
            minZ = Math.min(minZ, negativeZ.minZ());
        }
        double halfX = Math.max(0.0d, Math.min(anchorX - minX, maxX - anchorX));
        double halfZ = Math.max(0.0d, Math.min(anchorZ - minZ, maxZ - anchorZ));
        return new double[] {Math.min(HALF_CAP, halfX), Math.min(HALF_CAP, halfZ)};
    }

    private static boolean joins(Span self, Span next, double cross, boolean alongX, boolean positive) {
        if (self == null || next == null || Math.abs(next.topY() - self.topY()) > 0.02d) {
            return false;
        }
        double crossMin = alongX ? next.minZ() : next.minX();
        double crossMax = alongX ? next.maxZ() : next.maxX();
        if (cross < crossMin - 1.0E-4d || cross > crossMax + 1.0E-4d) {
            return false;
        }
        if (alongX && positive) {
            return next.minX() <= self.maxX() + 0.02d && next.maxX() > self.maxX() + 1.0E-4d;
        }
        if (alongX) {
            return next.maxX() >= self.minX() - 0.02d && next.minX() < self.minX() - 1.0E-4d;
        }
        if (positive) {
            return next.minZ() <= self.maxZ() + 0.02d && next.maxZ() > self.maxZ() + 1.0E-4d;
        }
        return next.maxZ() >= self.minZ() - 0.02d && next.minZ() < self.minZ() - 1.0E-4d;
    }

    private static double clearance(double x, double z, double[] chosenX, double[] chosenZ, int chosen,
                                    double[] occupiedX, double[] occupiedZ) {
        double best = Double.POSITIVE_INFINITY;
        for (int index = 0; index < chosen; index++) {
            best = Math.min(best, Math.hypot(x - chosenX[index], z - chosenZ[index]));
        }
        if (occupiedX != null && occupiedZ != null) {
            int count = Math.min(occupiedX.length, occupiedZ.length);
            for (int index = 0; index < count; index++) {
                best = Math.min(best, Math.hypot(x - occupiedX[index], z - occupiedZ[index]));
            }
        }
        return best;
    }
}
