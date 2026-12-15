package com.bslx.XueXiMod.client.peach;

/** 确认版旋聚与外翻。只按实际落点和爆心求姿态，不使用预览里的固定坐标。 */
public final class PeachGatheredPetalsMotion {
    private PeachGatheredPetalsMotion() {
    }

    public static int variant(int lotBand, int pieceIndex) {
        return Math.floorMod(pieceIndex * 5 + 2 * Math.floorMod(lotBand, 4), 6);
    }

    public static double[] localHome(int lotBand, int pieceIndex) {
        int band = Math.floorMod(lotBand, 4);
        double[][] footprint = {
                {-0.48d, -0.10d}, {-0.12d, 0.26d}, {0.18d, -0.21d},
                {0.49d, 0.12d}, {0.08d, 0.40d}, {-0.22d, -0.35d}
        };
        double[] angles = {-0.48d, 0.55d, -1.06d, 0.22d};
        double angle = angles[band];
        double cosine = Math.cos(angle);
        double sine = Math.sin(angle);
        double across = footprint[pieceIndex][0];
        double along = footprint[pieceIndex][1];
        return new double[] {
                cosine * across - sine * along,
                0.024d + pieceIndex * 0.003d,
                sine * across + cosine * along
        };
    }

    public static double[] pose(int lotBand, int pieceIndex, double[] home, double homeHeight, double elapsedTicks) {
        int band = Math.floorMod(lotBand, 4);
        int index = band * 6 + pieceIndex;
        double theta = Math.atan2(home[2], home[0]);
        double radius = Math.hypot(home[0], home[2]);
        double[] inward = inward(band, pieceIndex, index, theta, radius, homeHeight, elapsedTicks);
        if (elapsedTicks <= 8.0d) {
            return inward;
        }
        double[] held = inward;
        double spinEnd = held[6];
        double tipRadius = held[7];
        double tipHeight = held[8];
        return outward(index, pieceIndex, band, held, spinEnd, tipRadius, tipHeight, elapsedTicks);
    }

    private static double[] inward(int band, int pieceIndex, int index, double theta, double radius,
                                   double homeHeight, double elapsedTicks) {
        double column = column(band, pieceIndex);
        double offset = (column - 2.5d) * 14.0d;
        double bearing = Math.toRadians(band * 90.0d + 312.0d + offset + 3.0d * Math.sin(index * 3.1d));
        double turn = Math.atan2(Math.sin(bearing - theta), Math.cos(bearing - theta));
        int visualBand = Math.floorMod((int) column + 2 * band, 3);
        double lean = 12.0d * Math.sin(index * 13.7d);
        double[] rest = {
                0.75d * Math.sin(pieceIndex * 8.0d),
                floorMod(index * 137.508d + 27.0d, 360.0d) - 180.0d,
                0.5d * Math.cos(pieceIndex * 4.0d)
        };
        double[] held = {
                -21.0d + lean + 14.0d * visualBand,
                rest[1] - 112.0d + lean,
                (index % 2 == 0 ? -1.0d : 1.0d) * (17.0d + 10.0d * visualBand)
        };
        double tipRadius = 0.115d + 0.16d * (Math.floorMod(pieceIndex + 2 * band, 3) / 2.0d);
        double tipHeight = 0.30d + 0.24d * (Math.floorMod(2 * pieceIndex + band, 5) / 4.0d);
        double progress = clamp(elapsedTicks / 8.0d);
        double phase = (0.54d - 0.216d * pieceIndex) + 0.105d * Math.cos(index * 2.13d);
        double shaped = progress + phase * progress * (1.0d - progress);
        double distanceWeight = shaped * shaped * (1.85d - 0.85d * shaped);
        double turnWeight = 0.60d * shaped + 0.40d * shaped * shaped;
        double arc = Math.min(1.54d + 0.09d * Math.sin(index * 3.0d), turn * 1.35d);
        double azimuth = theta + arc * turnWeight + (turn - arc) * shaped * shaped * shaped;
        double spread = Math.sin(Math.PI * progress);
        double distance = mix(radius, tipRadius, distanceWeight)
                + Math.sin(Math.PI * shaped) * (0.056d * Math.cos(index * 2.0d) - 0.06d);
        double height = mix(homeHeight, tipHeight, smooth(progress))
                + spread * (0.53d + 0.106d * pieceIndex + 0.066d * Math.sin(band * 2.35d)
                + 0.093d * Math.cos(pieceIndex * 3.47d))
                + 0.115d * Math.sin(2.0d * Math.PI * progress);
        return new double[] {
                Math.cos(azimuth) * distance,
                height,
                Math.sin(azimuth) * distance,
                mix(rest[0], held[0], progress) + (-28.0d + lean) * spread,
                mix(rest[1], held[1], progress) + 12.0d * spread,
                mix(rest[2], held[2], progress) + 14.0d * Math.sin(Math.PI * progress * 1.5d) * spread,
                theta + turn,
                tipRadius,
                tipHeight,
                held[0],
                held[1],
                held[2]
        };
    }

    private static double[] outward(int index, int pieceIndex, int band, double[] held, double spinEnd,
                                    double tipRadius, double tipHeight, double elapsedTicks) {
        int visualBand = Math.floorMod(column(band, pieceIndex) + 2 * band, 3);
        double[] apexes = {0.71d, 2.36d, 1.45d};
        double apex = apexes[visualBand] + 0.122d * Math.cos(1.7d * index);
        double extent = 2.94d - 0.16d * (0.5d + 0.5d * Math.sin(index * 2.7d)) - (visualBand == 1 ? 0.26d : 0.0d);
        double radius = Math.sqrt(Math.max(0.0d, extent * extent - apex * apex));
        double end = 16.0d + (visualBand == 1 ? 2.0d : 0.0d) + Math.floorMod(pieceIndex * 3 + band * 2, 5) * 0.4d;
        if (elapsedTicks >= end) {
            return null;
        }
        double progress = clamp((elapsedTicks - 8.0d) / (end - 8.0d));
        double stretch = 1.0d - Math.pow(1.0d - progress, 3.65d);
        double turnWeight = 1.0d - Math.pow(1.0d - progress, 2.4d);
        double azimuth = spinEnd + (0.16d + 0.064d * Math.cos(index)) * (1.0d - stretch)
                + 0.21d * progress * progress - 0.16d * (1.0d - Math.min(1.0d, progress * 6.0d));
        double distance = mix(tipRadius, radius, stretch);
        double rise = Math.min(1.0d, progress * 1.45d);
        double height = mix(tipHeight, apex, 1.0d - Math.pow(1.0d - rise, 2.25d))
                - 0.32d * Math.pow(Math.max(0.0d, (progress - 0.68d) / 0.32d), 2.0d);
        int sign = index % 2 == 0 ? -1 : 1;
        int style = Math.floorMod(pieceIndex + 2 * band, 3);
        double[] sweeps = {134.0d, 44.0d, 12.0d};
        double[] rolls = {142.0d, 173.0d, 20.0d};
        return new double[] {
                Math.cos(azimuth) * distance,
                height,
                Math.sin(azimuth) * distance,
                held[9] + (sweeps[style] + 26.0d * Math.cos(index)) * turnWeight + 26.0d * progress,
                held[10] - 80.0d * stretch - 61.0d * progress,
                held[11] - sign * (rolls[style] + 25.0d * Math.cos(index * 1.79d)) * turnWeight
                        - sign * progress * 43.0d
        };
    }

    private static int column(int band, int pieceIndex) {
        return new int[] {2, 4, 0, 5, 3, 1}[pieceIndex];
    }

    private static double mix(double start, double end, double weight) {
        return start + (end - start) * weight;
    }

    private static double smooth(double value) {
        return value * value * (3.0d - 2.0d * value);
    }

    private static double clamp(double value) {
        return Math.max(0.0d, Math.min(1.0d, value));
    }

    private static double floorMod(double value, double modulus) {
        return value - Math.floor(value / modulus) * modulus;
    }
}
