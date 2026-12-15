package com.bslx.XueXiMod.client.peach;

/** 飞花牵引、直飞和沿面散开的纯计算。角度不取模，旋转顺序是 Rz、Ry、Rx。 */
public final class PeachFlyingPetalsMath {
    private static final double REFERENCE_DEGREES = 28.0d;

    private PeachFlyingPetalsMath() {
    }

    public static double smooth(double amount) {
        double clamped = Math.max(0.0d, Math.min(1.0d, amount));
        return clamped * clamped * (3.0d - 2.0d * clamped);
    }

    public static boolean ownsShape(int shapeIndex, int pieceCount, int intervalLow, int intervalHigh,
                                    int capacityUnits) {
        if (shapeIndex < 0 || pieceCount <= 0 || shapeIndex >= pieceCount) {
            return false;
        }
        if (capacityUnits <= 0 || intervalHigh <= intervalLow) {
            return true;
        }
        int unitIndex = Math.floorDiv(shapeIndex * capacityUnits, pieceCount);
        return unitIndex >= intervalLow && unitIndex < intervalHigh;
    }

    public static double[] basis(double[] direction, double[] sideHint) {
        double[] forward = normalize(direction, new double[] {0.0d, 0.0d, 1.0d});
        double[] hinted = sideHint == null ? new double[] {1.0d, 0.0d, 0.0d} : sideHint;
        double[] side = normalize(reject(hinted, forward), new double[] {0.0d});
        if (side.length != 3) {
            double[] emergency = Math.abs(forward[1]) > 0.9d
                    ? new double[] {1.0d, 0.0d, 0.0d} : new double[] {0.0d, 1.0d, 0.0d};
            side = normalize(reject(emergency, forward), new double[] {1.0d, 0.0d, 0.0d});
        }
        double[] lifted = cross(side, forward);
        return new double[] {
                forward[0], lifted[0], side[0],
                forward[1], lifted[1], side[1],
                forward[2], lifted[2], side[2]
        };
    }

    public static double[] supportBasis(double[] normal, double[] sideHint) {
        double[] outward = normalize(normal, new double[] {0.0d, 1.0d, 0.0d});
        double[] flat = new double[] {outward[0], 0.0d, outward[2]};
        if (lengthSquared(flat) < 1.0E-8d) {
            return basis(new double[] {0.0d, 0.0d, 1.0d}, sideHint);
        }
        return basis(normalize(flat, new double[] {0.0d, 0.0d, 1.0d}), sideHint);
    }

    public static double[] euler(double degreesX, double degreesY, double degreesZ) {
        double radiansX = Math.toRadians(degreesX);
        double radiansY = Math.toRadians(degreesY);
        double radiansZ = Math.toRadians(degreesZ);
        double[] rotationX = new double[] {
                1.0d, 0.0d, 0.0d,
                0.0d, Math.cos(radiansX), -Math.sin(radiansX),
                0.0d, Math.sin(radiansX), Math.cos(radiansX)
        };
        double[] rotationY = new double[] {
                Math.cos(radiansY), 0.0d, Math.sin(radiansY),
                0.0d, 1.0d, 0.0d,
                -Math.sin(radiansY), 0.0d, Math.cos(radiansY)
        };
        double[] rotationZ = new double[] {
                Math.cos(radiansZ), -Math.sin(radiansZ), 0.0d,
                Math.sin(radiansZ), Math.cos(radiansZ), 0.0d,
                0.0d, 0.0d, 1.0d
        };
        return multiply(rotationZ, multiply(rotationY, rotationX));
    }

    public static double[] sample(double[][] keys, double millis) {
        if (keys == null || keys.length == 0 || keys[0].length < 7) {
            return new double[] {0.0d, 0.0d, 0.0d, 0.0d, 0.0d, 0.0d};
        }
        if (millis <= keys[0][0]) {
            return copySample(keys[0]);
        }
        int last = keys.length - 1;
        if (millis >= keys[last][0]) {
            return copySample(keys[last]);
        }
        for (int index = 1; index < keys.length; index++) {
            double[] next = keys[index];
            double[] previous = keys[index - 1];
            if (millis > next[0]) {
                continue;
            }
            double span = next[0] - previous[0];
            double amount = span <= 1.0E-8d ? 0.0d : (millis - previous[0]) / span;
            double[] sample = new double[6];
            for (int component = 0; component < 6; component++) {
                sample[component] = previous[component + 1] + (next[component + 1] - previous[component + 1]) * amount;
            }
            return sample;
        }
        return copySample(keys[last]);
    }

    public static double sampleScale(double[][] keys, double millis) {
        if (keys == null || keys.length == 0 || keys[0].length < 2) {
            return 1.0d;
        }
        if (millis <= keys[0][0]) {
            return keys[0][1];
        }
        int last = keys.length - 1;
        if (millis >= keys[last][0]) {
            return keys[last][1];
        }
        for (int index = 1; index < keys.length; index++) {
            if (millis > keys[index][0]) {
                continue;
            }
            double span = keys[index][0] - keys[index - 1][0];
            double amount = span <= 1.0E-8d ? 0.0d : (millis - keys[index - 1][0]) / span;
            return keys[index - 1][1] + (keys[index][1] - keys[index - 1][1]) * amount;
        }
        return keys[last][1];
    }

    public static double[] gatherPoint(double millis, double[] ground, double[] spawn, double[] center,
                                       double[] local, double[] castBasis) {
        double gatherWeight = smooth(millis / 100.0d);
        double flightBlend = smooth((millis - 100.0d) / 60.0d);
        double[] towardFlight = lerp(spawn, center, flightBlend);
        double[] anchor = lerp(ground, towardFlight, gatherWeight);
        return add(anchor, transform(castBasis, local[0], local[1], local[2]));
    }

    public static double[] flightPoint(double[] center, double[] local, double[] castBasis) {
        return add(center, transform(castBasis, local[0], local[1], local[2]));
    }

    public static double[] contactBasis(double[] normal, double[] stableSide) {
        double[] outward = normalize(normal, new double[] {0.0d, 1.0d, 0.0d});
        double[] lifted = reject(new double[] {0.0d, 1.0d, 0.0d}, outward);
        if (lengthSquared(lifted) < 1.0E-8d) {
            lifted = reject(stableSide == null ? new double[] {1.0d, 0.0d, 0.0d} : stableSide, outward);
        }
        if (lengthSquared(lifted) < 1.0E-8d) {
            lifted = reject(new double[] {1.0d, 0.0d, 0.0d}, outward);
        }
        lifted = normalize(lifted, new double[] {1.0d, 0.0d, 0.0d});
        double[] across = cross(lifted, outward);
        return new double[] {
                across[0], lifted[0], outward[0],
                across[1], lifted[1], outward[1],
                across[2], lifted[2], outward[2]
        };
    }

    public static double[] referenceContact() {
        double radians = Math.toRadians(REFERENCE_DEGREES);
        double sine = Math.sin(radians);
        double cosine = Math.cos(radians);
        return new double[] {
                sine, 0.0d, -cosine,
                0.0d, 1.0d, 0.0d,
                cosine, 0.0d, sine
        };
    }

    public static double[] impactPoint(double millis, double[] hit, double[] contact, double[] local,
                                       double[] localStart, double[] frozen) {
        double[] current = add(hit, transform(contact, local[0], local[1], local[2]));
        double[] start = add(hit, transform(contact, localStart[0], localStart[1], localStart[2]));
        double remain = 1.0d - smooth(millis / 120.0d);
        return add(current, scale(subtract(frozen, start), remain));
    }

    public static double[] liftInFront(double[] point, double[] hit, double[] normal, double clearance) {
        double[] outward = normalize(normal, new double[] {0.0d, 1.0d, 0.0d});
        double depth = dot(subtract(point, hit), outward);
        if (depth >= clearance) {
            return point.clone();
        }
        return add(point, scale(outward, clearance - depth));
    }

    public static double[] impactQuaternion(double[] contact, double[] artRotation, double[] artStart,
                                            double[] frozenQuaternion) {
        double[] frame = multiply(contact, transpose(referenceContact()));
        double[] frameQuaternion = quaternion(frame);
        double[] swing = multiplyQuaternion(quaternion(artRotation), inverseQuaternion(quaternion(artStart)));
        double[] turned = multiplyQuaternion(multiplyQuaternion(frameQuaternion, swing),
                inverseQuaternion(frameQuaternion));
        return normalizeQuaternion(multiplyQuaternion(turned, frozenQuaternion));
    }

    public static double[] blendQuaternion(double[] from, double[] toward, double amount) {
        return slerp(from, toward, smooth(amount));
    }

    public static double[] multiply(double[] left, double[] right) {
        double[] result = new double[9];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                result[row * 3 + column] = left[row * 3] * right[column]
                        + left[row * 3 + 1] * right[3 + column]
                        + left[row * 3 + 2] * right[6 + column];
            }
        }
        return result;
    }

    public static double[] transpose(double[] matrix) {
        return new double[] {
                matrix[0], matrix[3], matrix[6],
                matrix[1], matrix[4], matrix[7],
                matrix[2], matrix[5], matrix[8]
        };
    }

    public static double[] transform(double[] matrix, double worldX, double worldY, double worldZ) {
        return new double[] {
                matrix[0] * worldX + matrix[1] * worldY + matrix[2] * worldZ,
                matrix[3] * worldX + matrix[4] * worldY + matrix[5] * worldZ,
                matrix[6] * worldX + matrix[7] * worldY + matrix[8] * worldZ
        };
    }

    public static double[] faceNormal(double[] corners) {
        if (corners == null || corners.length < 15) {
            return new double[] {0.0d, 0.0d, 1.0d};
        }
        double[] first = subtract(new double[] {corners[5], corners[6], corners[7]},
                new double[] {corners[0], corners[1], corners[2]});
        double[] second = subtract(new double[] {corners[10], corners[11], corners[12]},
                new double[] {corners[0], corners[1], corners[2]});
        return normalize(cross(first, second), new double[] {0.0d, 0.0d, 1.0d});
    }

    public static double[] quaternion(double[] matrix) {
        double trace = matrix[0] + matrix[4] + matrix[8];
        double axisX;
        double axisY;
        double axisZ;
        double axisW;
        if (trace > 0.0d) {
            double scale = Math.sqrt(trace + 1.0d) * 2.0d;
            axisW = 0.25d * scale;
            axisX = (matrix[7] - matrix[5]) / scale;
            axisY = (matrix[2] - matrix[6]) / scale;
            axisZ = (matrix[3] - matrix[1]) / scale;
        } else if (matrix[0] > matrix[4] && matrix[0] > matrix[8]) {
            double scale = Math.sqrt(1.0d + matrix[0] - matrix[4] - matrix[8]) * 2.0d;
            axisW = (matrix[7] - matrix[5]) / scale;
            axisX = 0.25d * scale;
            axisY = (matrix[1] + matrix[3]) / scale;
            axisZ = (matrix[2] + matrix[6]) / scale;
        } else if (matrix[4] > matrix[8]) {
            double scale = Math.sqrt(1.0d + matrix[4] - matrix[0] - matrix[8]) * 2.0d;
            axisW = (matrix[2] - matrix[6]) / scale;
            axisX = (matrix[1] + matrix[3]) / scale;
            axisY = 0.25d * scale;
            axisZ = (matrix[5] + matrix[7]) / scale;
        } else {
            double scale = Math.sqrt(1.0d + matrix[8] - matrix[0] - matrix[4]) * 2.0d;
            axisW = (matrix[3] - matrix[1]) / scale;
            axisX = (matrix[2] + matrix[6]) / scale;
            axisY = (matrix[5] + matrix[7]) / scale;
            axisZ = 0.25d * scale;
        }
        return normalizeQuaternion(new double[] {axisX, axisY, axisZ, axisW});
    }

    public static double[] multiplyQuaternion(double[] left, double[] right) {
        return new double[] {
                left[3] * right[0] + left[0] * right[3] + left[1] * right[2] - left[2] * right[1],
                left[3] * right[1] - left[0] * right[2] + left[1] * right[3] + left[2] * right[0],
                left[3] * right[2] + left[0] * right[1] - left[1] * right[0] + left[2] * right[3],
                left[3] * right[3] - left[0] * right[0] - left[1] * right[1] - left[2] * right[2]
        };
    }

    public static double[] inverseQuaternion(double[] rotation) {
        double[] normalized = normalizeQuaternion(rotation);
        return new double[] {-normalized[0], -normalized[1], -normalized[2], normalized[3]};
    }

    public static double[] lerp(double[] from, double[] toward, double amount) {
        return new double[] {
                from[0] + (toward[0] - from[0]) * amount,
                from[1] + (toward[1] - from[1]) * amount,
                from[2] + (toward[2] - from[2]) * amount
        };
    }

    public static double[] add(double[] left, double[] right) {
        return new double[] {left[0] + right[0], left[1] + right[1], left[2] + right[2]};
    }

    public static double[] subtract(double[] left, double[] right) {
        return new double[] {left[0] - right[0], left[1] - right[1], left[2] - right[2]};
    }

    public static double[] scale(double[] value, double amount) {
        return new double[] {value[0] * amount, value[1] * amount, value[2] * amount};
    }

    public static double dot(double[] left, double[] right) {
        return left[0] * right[0] + left[1] * right[1] + left[2] * right[2];
    }

    public static double determinant(double[] matrix) {
        return matrix[0] * (matrix[4] * matrix[8] - matrix[5] * matrix[7])
                - matrix[1] * (matrix[3] * matrix[8] - matrix[5] * matrix[6])
                + matrix[2] * (matrix[3] * matrix[7] - matrix[4] * matrix[6]);
    }

    private static double[] slerp(double[] from, double[] toward, double amount) {
        double[] start = normalizeQuaternion(from);
        double[] end = normalizeQuaternion(toward);
        double cosine = start[0] * end[0] + start[1] * end[1] + start[2] * end[2] + start[3] * end[3];
        if (cosine < 0.0d) {
            cosine = -cosine;
            end = new double[] {-end[0], -end[1], -end[2], -end[3]};
        }
        if (cosine > 0.9995d) {
            return normalizeQuaternion(new double[] {
                    start[0] + (end[0] - start[0]) * amount,
                    start[1] + (end[1] - start[1]) * amount,
                    start[2] + (end[2] - start[2]) * amount,
                    start[3] + (end[3] - start[3]) * amount
            });
        }
        double angle = Math.acos(Math.max(-1.0d, Math.min(1.0d, cosine)));
        double sine = Math.sin(angle);
        double startWeight = Math.sin((1.0d - amount) * angle) / sine;
        double endWeight = Math.sin(amount * angle) / sine;
        return new double[] {
                start[0] * startWeight + end[0] * endWeight,
                start[1] * startWeight + end[1] * endWeight,
                start[2] * startWeight + end[2] * endWeight,
                start[3] * startWeight + end[3] * endWeight
        };
    }

    private static double[] copySample(double[] key) {
        return new double[] {key[1], key[2], key[3], key[4], key[5], key[6]};
    }

    private static double[] reject(double[] vector, double[] axis) {
        if (vector == null || vector.length < 3 || axis == null || axis.length < 3) {
            return new double[] {0.0d};
        }
        return subtract(vector, scale(axis, dot(vector, axis)));
    }

    private static double[] cross(double[] left, double[] right) {
        return new double[] {
                left[1] * right[2] - left[2] * right[1],
                left[2] * right[0] - left[0] * right[2],
                left[0] * right[1] - left[1] * right[0]
        };
    }

    private static double[] normalize(double[] vector, double[] fallback) {
        if (vector == null || vector.length < 3) {
            return fallback.clone();
        }
        double squared = lengthSquared(vector);
        if (squared < 1.0E-12d) {
            return fallback.clone();
        }
        double length = Math.sqrt(squared);
        return new double[] {vector[0] / length, vector[1] / length, vector[2] / length};
    }

    private static double[] normalizeQuaternion(double[] rotation) {
        double squared = rotation[0] * rotation[0] + rotation[1] * rotation[1]
                + rotation[2] * rotation[2] + rotation[3] * rotation[3];
        if (squared < 1.0E-12d) {
            return new double[] {0.0d, 0.0d, 0.0d, 1.0d};
        }
        double length = Math.sqrt(squared);
        return new double[] {rotation[0] / length, rotation[1] / length, rotation[2] / length, rotation[3] / length};
    }

    private static double lengthSquared(double[] vector) {
        if (vector.length < 3) {
            return 0.0d;
        }
        return vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2];
    }
}
