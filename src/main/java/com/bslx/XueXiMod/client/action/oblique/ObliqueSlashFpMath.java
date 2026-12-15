package com.bslx.XueXiMod.client.action.oblique;

/**
 * Blockbench ZYX 欧拉的线性采样。公式与空间切割的骨骼解算同一套，不引入游戏类。
 */
public final class ObliqueSlashFpMath {
    public static final float MODEL_UNITS_PER_BLOCK = 16.0F;
    public static final float TEXEL_MODEL_UNITS = 0.68F;
    public static final float GRIP_PIXEL_X = 3.5F;
    public static final float GRIP_PIXEL_Y = 3.5F;
    public static final float GRIP_PIXEL_Z = 8.0F;
    public static final float BAKED_CENTER = 0.5F;
    /** 确认预览的眼点和视轴，不是工程里留下的编辑器环绕机位。 */
    public static final float EYE_X = 0.0F;
    public static final float EYE_Y = 26.0F;
    public static final float EYE_Z = 0.0F;
    public static final float LOOK_X = 0.0F;
    public static final float LOOK_Y = 22.0F;
    public static final float LOOK_Z = -44.0F;
    /** 与 {@code FlowRoundLedger.FLUSH_DELAY} 同一个结算延迟。 */
    public static final int SETTLEMENT_DELAY_TICKS = 6;
    public static final int RETAIN_MARGIN_TICKS = 40;
    public static final int RETAIN_CAP_TICKS = 1_200_000 + SETTLEMENT_DELAY_TICKS + RETAIN_MARGIN_TICKS;

    private static final float[] CAMERA_RIGHT;
    private static final float[] CAMERA_UP;
    private static final float[] CAMERA_BACK;
    private static long claimedDraw = Long.MIN_VALUE;

    static {
        float backwardX = EYE_X - LOOK_X;
        float backwardY = EYE_Y - LOOK_Y;
        float backwardZ = EYE_Z - LOOK_Z;
        float backwardLength = (float) Math.sqrt(backwardX * backwardX + backwardY * backwardY + backwardZ * backwardZ);
        backwardX /= backwardLength;
        backwardY /= backwardLength;
        backwardZ /= backwardLength;
        float rightX = backwardZ;
        float rightY = 0.0F;
        float rightZ = -backwardX;
        float rightLength = (float) Math.sqrt(rightX * rightX + rightY * rightY + rightZ * rightZ);
        rightX /= rightLength;
        rightY /= rightLength;
        rightZ /= rightLength;
        float upX = backwardY * rightZ - backwardZ * rightY;
        float upY = backwardZ * rightX - backwardX * rightZ;
        float upZ = backwardX * rightY - backwardY * rightX;
        CAMERA_RIGHT = new float[] {rightX, rightY, rightZ};
        CAMERA_UP = new float[] {upX, upY, upZ};
        CAMERA_BACK = new float[] {backwardX, backwardY, backwardZ};
    }

    private ObliqueSlashFpMath() {
    }

    public static float[] sample(float[][] keys, float seconds) {
        if (keys == null || keys.length == 0 || keys[0].length < 4) {
            return new float[] {0.0F, 0.0F, 0.0F};
        }
        float[] first = keys[0];
        if (seconds <= first[0]) {
            return new float[] {first[1], first[2], first[3]};
        }
        float[] last = keys[keys.length - 1];
        if (seconds >= last[0]) {
            return new float[] {last[1], last[2], last[3]};
        }
        for (int keyIndex = 1; keyIndex < keys.length; keyIndex++) {
            float[] right = keys[keyIndex];
            if (seconds <= right[0]) {
                float[] left = keys[keyIndex - 1];
                float span = right[0] - left[0];
                float ratio = span <= 1.0E-6F ? 0.0F : (seconds - left[0]) / span;
                return new float[] {
                        left[1] + (right[1] - left[1]) * ratio,
                        left[2] + (right[2] - left[2]) * ratio,
                        left[3] + (right[3] - left[3]) * ratio
                };
            }
        }
        return new float[] {last[1], last[2], last[3]};
    }

    /** Blockbench 的 step：保持最近一个不晚于当前时间的键，到下一键才跳。 */
    public static float[] sampleStep(float[][] keys, float seconds) {
        if (keys == null || keys.length == 0 || keys[0].length < 4) {
            return new float[] {1.0F, 1.0F, 1.0F};
        }
        float[] chosen = keys[0];
        for (float[] key : keys) {
            if (key[0] > seconds) {
                break;
            }
            chosen = key;
        }
        return new float[] {chosen[1], chosen[2], chosen[3]};
    }

    /** 返回 x、y、z、w。对应空间切割里的 blockbenchZyx。 */
    public static float[] blockbenchZyx(float degreesX, float degreesY, float degreesZ) {
        double halfX = Math.toRadians(degreesX) * 0.5;
        double halfY = Math.toRadians(degreesY) * 0.5;
        double halfZ = Math.toRadians(degreesZ) * 0.5;
        double cosX = Math.cos(halfX);
        double sinX = Math.sin(halfX);
        double cosY = Math.cos(halfY);
        double sinY = Math.sin(halfY);
        double cosZ = Math.cos(halfZ);
        double sinZ = Math.sin(halfZ);
        return new float[] {
                (float) (sinX * cosY * cosZ - cosX * sinY * sinZ),
                (float) (cosX * sinY * cosZ + sinX * cosY * sinZ),
                (float) (cosX * cosY * sinZ - sinX * sinY * cosZ),
                (float) (cosX * cosY * cosZ + sinX * sinY * sinZ)
        };
    }

    public static float[] cameraRight() {
        return CAMERA_RIGHT.clone();
    }

    public static float[] cameraUp() {
        return CAMERA_UP.clone();
    }

    public static float[] cameraBack() {
        return CAMERA_BACK.clone();
    }

    /**
     * 列向量矩阵的三列，依次是画面右、画面上、视线反方向。
     * 变换是新坐标 = 列0·点、列1·点、列2·点，和 {@link #viewPoint} 同一套。
     */
    public static float[] cameraColumns() {
        return new float[] {
                CAMERA_RIGHT[0], CAMERA_RIGHT[1], CAMERA_RIGHT[2],
                CAMERA_UP[0], CAMERA_UP[1], CAMERA_UP[2],
                CAMERA_BACK[0], CAMERA_BACK[1], CAMERA_BACK[2]
        };
    }

    /** 把绝对模型点换到手部相机空间，单位是方块。只有左手选项镜像 X。 */
    public static float[] viewPoint(float blockbenchX, float blockbenchY, float blockbenchZ, boolean mirrorX) {
        float offsetX = blockbenchX - EYE_X;
        float offsetY = blockbenchY - EYE_Y;
        float offsetZ = blockbenchZ - EYE_Z;
        float viewX = (offsetX * CAMERA_RIGHT[0] + offsetY * CAMERA_RIGHT[1] + offsetZ * CAMERA_RIGHT[2])
                / MODEL_UNITS_PER_BLOCK;
        float viewY = (offsetX * CAMERA_UP[0] + offsetY * CAMERA_UP[1] + offsetZ * CAMERA_UP[2])
                / MODEL_UNITS_PER_BLOCK;
        float viewZ = (offsetX * CAMERA_BACK[0] + offsetY * CAMERA_BACK[1] + offsetZ * CAMERA_BACK[2])
                / MODEL_UNITS_PER_BLOCK;
        if (mirrorX) {
            viewX = -viewX;
        }
        return new float[] {viewX, viewY, viewZ};
    }

    public static float itemUnitScale() {
        return MODEL_UNITS_PER_BLOCK * TEXEL_MODEL_UNITS;
    }

    /** 抵消 ItemRenderer 在 NONE 下固定做的 -0.5，使烘焙后的某个纹素落在骨原点。 */
    public static float itemGripShift(float gripPixel) {
        return BAKED_CENTER - gripPixel / MODEL_UNITS_PER_BLOCK;
    }

    /** 纹素点经过 ÷16、NONE 的 -0.5、16×0.68 和握点补偿后的骨骼部坐标。 */
    public static float[] itemLocal(float pixelX, float pixelY, float pixelZ) {
        float scale = itemUnitScale();
        return new float[] {
                scale * (pixelX / MODEL_UNITS_PER_BLOCK - BAKED_CENTER + itemGripShift(GRIP_PIXEL_X)),
                scale * (pixelY / MODEL_UNITS_PER_BLOCK - BAKED_CENTER + itemGripShift(GRIP_PIXEL_Y)),
                scale * (pixelZ / MODEL_UNITS_PER_BLOCK - BAKED_CENTER + itemGripShift(GRIP_PIXEL_Z))
        };
    }

    public static boolean playingTick(float elapsedTicks, float lengthSeconds) {
        return elapsedTicks >= 0.0F && elapsedTicks <= lengthSeconds * 20.0F;
    }

    /** 收包和渲染都用这一份 0 到 1 的帧间分数，暂停时它不变。 */
    public static float frameFraction(float partialTick) {
        if (!Float.isFinite(partialTick) || partialTick <= 0.0F) {
            return 0.0F;
        }
        return Math.min(partialTick, 1.0F);
    }

    /**
     * 只用一份单调视觉时间。暂停时调用方传入的时间不增加，不把收包前的世界刻和渲染后的世界刻相减。
     */
    public static float elapsedSeconds(double startSeconds, double nowSeconds) {
        if (!Double.isFinite(startSeconds) || !Double.isFinite(nowSeconds) || nowSeconds <= startSeconds) {
            return 0.0F;
        }
        double elapsed = nowSeconds - startSeconds;
        if (elapsed > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (float) elapsed;
    }

    /**
     * 保留覆盖成员寿命、原账本的结算延迟和一段网络余量。
     * 超过平衡上限时截断，不会无界留着。
     */
    public static int retainTicks(int lifetimeTicks) {
        long life = lifetimeTicks < 1 ? 1L : lifetimeTicks;
        long total = life + SETTLEMENT_DELAY_TICKS + RETAIN_MARGIN_TICKS;
        if (total > RETAIN_CAP_TICKS) {
            total = RETAIN_CAP_TICKS;
        }
        return (int) total;
    }

    public static int boundedRetain(int requestedTicks) {
        if (requestedTicks < 1) {
            return 1;
        }
        return Math.min(requestedTicks, RETAIN_CAP_TICKS);
    }

    /**
     * 运行轨存的是背面 north 的左右。
     * 朝向施法者的 south 面左右相反，屏幕左边读存储的右边。
     */
    public static float facingCardU(float storedLeft, float storedRight, boolean screenLeft) {
        return screenLeft ? storedRight : storedLeft;
    }

    /** 接触世界点相对当拍目标位置的偏移。调用方必须传入记下世界点时的位置。 */
    public static double[] relativeOffset(double pointX, double pointY, double pointZ,
                                           double anchorX, double anchorY, double anchorZ) {
        return new double[] {pointX - anchorX, pointY - anchorY, pointZ - anchorZ};
    }

    /**
     * 两体相交时，取目标迎向斜盒中心的外表面与斜盒的公共点。
     * 没有表面交点时，回退到斜盒中心最近的目标外表点。不读玩家视线。
     */
    public static double[] contactPoint(
            double centerX, double centerY, double centerZ,
            double forwardX, double forwardY, double forwardZ, double rollDegrees,
            double depth, double width, double thickness,
            double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double[] axes = explicitAxes(forwardX, forwardY, forwardZ, rollDegrees);
        double halfDepth = Math.abs(depth) * 0.5D;
        double halfWidth = Math.abs(width) * 0.5D;
        double halfThickness = Math.abs(thickness) * 0.5D;
        double lowX = Math.min(minX, maxX);
        double highX = Math.max(minX, maxX);
        double lowY = Math.min(minY, maxY);
        double highY = Math.max(minY, maxY);
        double lowZ = Math.min(minZ, maxZ);
        double highZ = Math.max(minZ, maxZ);
        if (insideAabb(centerX, centerY, centerZ, lowX, lowY, lowZ, highX, highY, highZ)) {
            return closestOnBox(centerX, centerY, centerZ, lowX, lowY, lowZ, highX, highY, highZ);
        }
        int face = facingFace(centerX, centerY, centerZ, lowX, lowY, lowZ, highX, highY, highZ);
        double[] clipped = clipFacingFace(face, centerX, centerY, centerZ, axes,
                halfDepth, halfWidth, halfThickness, lowX, lowY, lowZ, highX, highY, highZ);
        if (clipped != null) {
            return clipped;
        }
        return closestOnBox(centerX, centerY, centerZ, lowX, lowY, lowZ, highX, highY, highZ);
    }

    public static double[] closestOnBox(double pointX, double pointY, double pointZ,
                                         double minX, double minY, double minZ,
                                         double maxX, double maxY, double maxZ) {
        return new double[] {
                clampDouble(pointX, minX, maxX),
                clampDouble(pointY, minY, maxY),
                clampDouble(pointZ, minZ, maxZ)
        };
    }

    public static long drawToken(int playerId, long gameTime, float partialTick) {
        long mixed = gameTime * 0x9E3779B97F4A7C15L;
        mixed ^= (long) playerId * 0xC2B2AE3D27D4EB4FL;
        mixed ^= Float.floatToRawIntBits(partialTick) & 0xFFFFFFFFL;
        return mixed;
    }

    public static boolean claimDraw(long token) {
        if (claimedDraw == token) {
            return false;
        }
        claimedDraw = token;
        return true;
    }

    public static void resetDrawClaim() {
        claimedDraw = Long.MIN_VALUE;
    }

    public static float[] place(float worldX, float worldY, float worldZ, float[] rotation, float[] scale,
                                 float localX, float localY, float localZ) {
        float[] turned = rotate(rotation, localX * scale[0], localY * scale[1], localZ * scale[2]);
        return new float[] {worldX + turned[0], worldY + turned[1], worldZ + turned[2]};
    }

    /** 实体上一拍到这一拍的正常插值，再加上命中时记下的相对受击点。 */
    public static double follow(double previous, double current, float partialTick, double offset) {
        return previous + (current - previous) * partialTick + offset;
    }

    /** 与游戏相机相同的 YXZ 朝向。返回把 (0,0,1) 转去的前方。 */
    public static float[] cameraForward(float yawDegrees, float pitchDegrees) {
        return rotate(cameraQuaternion(yawDegrees, pitchDegrees), 0.0F, 0.0F, 1.0F);
    }

    public static float[] cameraQuaternion(float yawDegrees, float pitchDegrees) {
        float yaw = (float) Math.toRadians(-yawDegrees);
        float pitch = (float) Math.toRadians(pitchDegrees);
        float[] aroundY = new float[] {
                0.0F, (float) Math.sin(yaw * 0.5F), 0.0F, (float) Math.cos(yaw * 0.5F)};
        float[] aroundX = new float[] {
                (float) Math.sin(pitch * 0.5F), 0.0F, 0.0F, (float) Math.cos(pitch * 0.5F)};
        return product(aroundY, aroundX);
    }

    /**
     * 卡片四角。先按游戏相机朝向，再转 180° 让正面朝向施法者。
     * 顺序是左上、右上、右下、左下。
     */
    public static float[][] facingCorners(float centerX, float centerY, float centerZ, float[] cameraQuaternion,
                                           float halfWidth, float halfHeight) {
        float[] facing = product(cameraQuaternion, new float[] {0.0F, 1.0F, 0.0F, 0.0F});
        float[] right = rotate(facing, 1.0F, 0.0F, 0.0F);
        float[] cardUp = rotate(facing, 0.0F, 1.0F, 0.0F);
        return new float[][] {
                corner(centerX, centerY, centerZ, right, cardUp, -halfWidth, halfHeight),
                corner(centerX, centerY, centerZ, right, cardUp, halfWidth, halfHeight),
                corner(centerX, centerY, centerZ, right, cardUp, halfWidth, -halfHeight),
                corner(centerX, centerY, centerZ, right, cardUp, -halfWidth, -halfHeight)
        };
    }

    /** 游戏世界相机：先绕竖轴（视角加 180°），再绕侧轴。点是相对相机的偏移。 */
    public static float[] gameView(float offsetX, float offsetY, float offsetZ, float yawDegrees, float pitchDegrees) {
        float yaw = (float) Math.toRadians(yawDegrees + 180.0F);
        float pitch = (float) Math.toRadians(pitchDegrees);
        float cosYaw = (float) Math.cos(yaw);
        float sinYaw = (float) Math.sin(yaw);
        float turnedX = cosYaw * offsetX + sinYaw * offsetZ;
        float turnedZ = -sinYaw * offsetX + cosYaw * offsetZ;
        float cosPitch = (float) Math.cos(pitch);
        float sinPitch = (float) Math.sin(pitch);
        return new float[] {
                turnedX,
                cosPitch * offsetY - sinPitch * turnedZ,
                sinPitch * offsetY + cosPitch * turnedZ
        };
    }

    /** 纵向视野的归一化高度。视野用调用方传入的角度，不写死预览的 65°。 */
    public static float verticalNdc(float viewY, float viewZ, float verticalFovDegrees) {
        float focal = 1.0F / (float) Math.tan(Math.toRadians(verticalFovDegrees) * 0.5);
        return focal * viewY / -viewZ;
    }

    private static float[] corner(float centerX, float centerY, float centerZ, float[] right, float[] cardUp,
                                   float rightAmount, float upAmount) {
        return new float[] {
                centerX + right[0] * rightAmount + cardUp[0] * upAmount,
                centerY + right[1] * rightAmount + cardUp[1] * upAmount,
                centerZ + right[2] * rightAmount + cardUp[2] * upAmount
        };
    }

    public static float[][] solve(float[][] localPivots, int[] parents, float[][][] rotations,
                                   float[][][] positions, float seconds) {
        BonePose[] posed = poses(localPivots, parents, rotations, positions, null, seconds);
        float[][] solved = new float[posed.length][];
        for (int boneIndex = 0; boneIndex < posed.length; boneIndex++) {
            solved[boneIndex] = new float[] {posed[boneIndex].worldX, posed[boneIndex].worldY, posed[boneIndex].worldZ};
        }
        return solved;
    }

    /** 旋转和位移按线性键，缩放按 step。缩放缺失时视为 1。 */
    public static BonePose[] poses(float[][] localPivots, int[] parents, float[][][] rotations,
                                    float[][][] positions, float[][][] scales, float seconds) {
        BonePose[] solved = new BonePose[localPivots.length];
        for (int boneIndex = 0; boneIndex < localPivots.length; boneIndex++) {
            float[] rotation = sample(rotations[boneIndex], seconds);
            float[] shift = sample(positions[boneIndex], seconds);
            float[] scale = scales == null
                    ? new float[] {1.0F, 1.0F, 1.0F}
                    : sampleStep(scales[boneIndex], seconds);
            float[] local = blockbenchZyx(rotation[0], rotation[1], rotation[2]);
            float pivotX = localPivots[boneIndex][0] + shift[0];
            float pivotY = localPivots[boneIndex][1] + shift[1];
            float pivotZ = localPivots[boneIndex][2] + shift[2];
            int parent = parents[boneIndex];
            if (parent < 0) {
                solved[boneIndex] = new BonePose(pivotX, pivotY, pivotZ, local, scale);
                continue;
            }
            float[] turned = rotate(solved[parent].rotation, pivotX, pivotY, pivotZ);
            solved[boneIndex] = new BonePose(
                    solved[parent].worldX + turned[0],
                    solved[parent].worldY + turned[1],
                    solved[parent].worldZ + turned[2],
                    product(solved[parent].rotation, local),
                    new float[] {
                            solved[parent].scale[0] * scale[0],
                            solved[parent].scale[1] * scale[1],
                            solved[parent].scale[2] * scale[2]
                    });
        }
        return solved;
    }

    public static final class BonePose {
        public final float worldX;
        public final float worldY;
        public final float worldZ;
        public final float[] rotation;
        public final float[] scale;

        public BonePose(float worldX, float worldY, float worldZ, float[] rotation, float[] scale) {
            this.worldX = worldX;
            this.worldY = worldY;
            this.worldZ = worldZ;
            this.rotation = rotation;
            this.scale = scale;
        }

        public float[] place(float localX, float localY, float localZ) {
            return ObliqueSlashFpMath.place(worldX, worldY, worldZ, rotation, scale, localX, localY, localZ);
        }
    }

    public static float[] point(float[] origin, float[] quaternion, float localX, float localY, float localZ) {
        float[] turned = rotate(quaternion, localX, localY, localZ);
        return new float[] {origin[0] + turned[0], origin[1] + turned[1], origin[2] + turned[2]};
    }

    private static float[] product(float[] left, float[] right) {
        return new float[] {
                left[3] * right[0] + left[0] * right[3] + left[1] * right[2] - left[2] * right[1],
                left[3] * right[1] - left[0] * right[2] + left[1] * right[3] + left[2] * right[0],
                left[3] * right[2] + left[0] * right[1] - left[1] * right[0] + left[2] * right[3],
                left[3] * right[3] - left[0] * right[0] - left[1] * right[1] - left[2] * right[2]
        };
    }

    private static double[] explicitAxes(double forwardX, double forwardY, double forwardZ, double rollDegrees) {
        double length = Math.sqrt(forwardX * forwardX + forwardY * forwardY + forwardZ * forwardZ);
        if (length < 1.0E-8D) {
            forwardX = 0.0D;
            forwardY = 0.0D;
            forwardZ = 1.0D;
        } else {
            forwardX /= length;
            forwardY /= length;
            forwardZ /= length;
        }
        double helperX = Math.abs(forwardY) > 0.9D ? 1.0D : 0.0D;
        double helperY = Math.abs(forwardY) > 0.9D ? 0.0D : 1.0D;
        double helperZ = 0.0D;
        double rightX = helperY * forwardZ - helperZ * forwardY;
        double rightY = helperZ * forwardX - helperX * forwardZ;
        double rightZ = helperX * forwardY - helperY * forwardX;
        double rightLength = Math.sqrt(rightX * rightX + rightY * rightY + rightZ * rightZ);
        if (rightLength < 1.0E-8D) {
            rightX = 1.0D;
            rightY = 0.0D;
            rightZ = 0.0D;
        } else {
            rightX /= rightLength;
            rightY /= rightLength;
            rightZ /= rightLength;
        }
        double thicknessX = forwardY * rightZ - forwardZ * rightY;
        double thicknessY = forwardZ * rightX - forwardX * rightZ;
        double thicknessZ = forwardX * rightY - forwardY * rightX;
        double radians = Math.toRadians(rollDegrees);
        double cosine = Math.cos(radians);
        double sine = Math.sin(radians);
        return new double[] {
                forwardX, forwardY, forwardZ,
                rightX * cosine + thicknessX * sine,
                rightY * cosine + thicknessY * sine,
                rightZ * cosine + thicknessZ * sine,
                thicknessX * cosine - rightX * sine,
                thicknessY * cosine - rightY * sine,
                thicknessZ * cosine - rightZ * sine
        };
    }

    private static boolean insideAabb(double pointX, double pointY, double pointZ,
                                       double lowX, double lowY, double lowZ,
                                       double highX, double highY, double highZ) {
        return pointX >= lowX && pointX <= highX
                && pointY >= lowY && pointY <= highY
                && pointZ >= lowZ && pointZ <= highZ;
    }

    /** 0/1 为 X 负/正，2/3 为 Y 负/正，4/5 为 Z 负/正。 */
    private static int facingFace(double centerX, double centerY, double centerZ,
                                   double lowX, double lowY, double lowZ,
                                   double highX, double highY, double highZ) {
        int nearest = -1;
        double nearestDistance = Double.POSITIVE_INFINITY;
        double[] outside = {
                centerX < lowX ? lowX - centerX : -1.0D,
                centerX > highX ? centerX - highX : -1.0D,
                centerY < lowY ? lowY - centerY : -1.0D,
                centerY > highY ? centerY - highY : -1.0D,
                centerZ < lowZ ? lowZ - centerZ : -1.0D,
                centerZ > highZ ? centerZ - highZ : -1.0D
        };
        for (int face = 0; face < outside.length; face++) {
            if (outside[face] >= 0.0D && outside[face] < nearestDistance) {
                nearest = face;
                nearestDistance = outside[face];
            }
        }
        return nearest;
    }

    private static double[] clipFacingFace(int face, double centerX, double centerY, double centerZ, double[] axes,
                                             double halfDepth, double halfWidth, double halfThickness,
                                             double lowX, double lowY, double lowZ,
                                             double highX, double highY, double highZ) {
        double plane = face == 0 ? lowX : face == 1 ? highX : face == 2 ? lowY : face == 3 ? highY
                : face == 4 ? lowZ : highZ;
        double normalX = face < 2 ? 1.0D : 0.0D;
        double normalY = face >= 2 && face < 4 ? 1.0D : 0.0D;
        double normalZ = face >= 4 ? 1.0D : 0.0D;
        double[][] planeHits = new double[12][];
        int hitCount = 0;
        for (int corner = 0; corner < 8; corner++) {
            double depth = (corner & 1) == 0 ? -halfDepth : halfDepth;
            double across = (corner & 2) == 0 ? -halfWidth : halfWidth;
            double thickness = (corner & 4) == 0 ? -halfThickness : halfThickness;
            double[] cornerPoint = axisPoint(centerX, centerY, centerZ, axes, depth, across, thickness);
            double side = (cornerPoint[0] - plane) * normalX + (cornerPoint[1] - plane) * normalY
                    + (cornerPoint[2] - plane) * normalZ;
            if (Math.abs(side) <= 1.0E-8D) {
                planeHits[hitCount++] = cornerPoint;
            }
        }
        int[][] edges = {
                {0, 1}, {2, 3}, {4, 5}, {6, 7},
                {0, 2}, {1, 3}, {4, 6}, {5, 7},
                {0, 4}, {1, 5}, {2, 6}, {3, 7}
        };
        for (int[] edge : edges) {
            double[] first = obbCorner(edge[0], centerX, centerY, centerZ, axes, halfDepth, halfWidth, halfThickness);
            double[] second = obbCorner(edge[1], centerX, centerY, centerZ, axes, halfDepth, halfWidth, halfThickness);
            double firstSide = (first[0] - plane) * normalX + (first[1] - plane) * normalY + (first[2] - plane) * normalZ;
            double secondSide = (second[0] - plane) * normalX + (second[1] - plane) * normalY + (second[2] - plane) * normalZ;
            if (firstSide * secondSide >= -1.0E-10D || Math.abs(firstSide - secondSide) <= 1.0E-10D) {
                continue;
            }
            double ratio = firstSide / (firstSide - secondSide);
            if (ratio < -1.0E-7D || ratio > 1.0D + 1.0E-7D) {
                continue;
            }
            planeHits[hitCount++] = new double[] {
                    first[0] + (second[0] - first[0]) * ratio,
                    first[1] + (second[1] - first[1]) * ratio,
                    first[2] + (second[2] - first[2]) * ratio
            };
        }
        if (hitCount < 3) {
            return null;
        }
        double[][] flat = new double[hitCount][];
        double centroidU = 0.0D;
        double centroidV = 0.0D;
        for (int index = 0; index < hitCount; index++) {
            flat[index] = facePoint(planeHits[index], face);
            centroidU += flat[index][0];
            centroidV += flat[index][1];
        }
        centroidU /= hitCount;
        centroidV /= hitCount;
        Integer[] order = new Integer[hitCount];
        for (int index = 0; index < hitCount; index++) {
            order[index] = index;
        }
        double sortU = centroidU;
        double sortV = centroidV;
        java.util.Arrays.sort(order, (left, right) -> {
            double leftAngle = Math.atan2(flat[left][1] - sortV, flat[left][0] - sortU);
            double rightAngle = Math.atan2(flat[right][1] - sortV, flat[right][0] - sortU);
            return Double.compare(leftAngle, rightAngle);
        });
        double[][] ordered = new double[hitCount][];
        for (int index = 0; index < hitCount; index++) {
            ordered[index] = flat[order[index]];
        }
        double[] bounds = faceBounds(face, lowX, lowY, lowZ, highX, highY, highZ);
        double[][] clipped = clipRectangle(ordered, bounds[0], bounds[1], bounds[2], bounds[3]);
        if (clipped.length == 0) {
            return null;
        }
        double[] nearest = nearestToAxis(clipped, face, plane, centerX, centerY, centerZ, axes);
        return face < 2
                ? new double[] {plane, nearest[0], nearest[1]}
                : face < 4
                ? new double[] {nearest[0], plane, nearest[1]}
                : new double[] {nearest[0], nearest[1], plane};
    }

    private static double[] faceBounds(int face, double lowX, double lowY, double lowZ,
                                         double highX, double highY, double highZ) {
        if (face < 2) {
            return new double[] {lowY, highY, lowZ, highZ};
        }
        if (face < 4) {
            return new double[] {lowX, highX, lowZ, highZ};
        }
        return new double[] {lowX, highX, lowY, highY};
    }

    /** 公共多边形里离斜斩中轴最近的平面坐标。中轴穿过多边形时距离为零。 */
    private static double[] nearestToAxis(double[][] polygon, int face, double plane, double centerX,
                                            double centerY, double centerZ, double[] axes) {
        double normalX = face < 2 ? 1.0D : 0.0D;
        double normalY = face >= 2 && face < 4 ? 1.0D : 0.0D;
        double normalZ = face >= 4 ? 1.0D : 0.0D;
        double forwardDot = axes[0] * normalX + axes[1] * normalY + axes[2] * normalZ;
        double[] linePoint;
        double[] lineDirection;
        if (Math.abs(forwardDot) > 1.0E-8D) {
            double centerPlane = face < 2 ? centerX : face < 4 ? centerY : centerZ;
            double travel = (plane - centerPlane) / forwardDot;
            linePoint = facePoint(new double[] {
                    centerX + axes[0] * travel, centerY + axes[1] * travel, centerZ + axes[2] * travel}, face);
            lineDirection = null;
        } else {
            linePoint = facePoint(new double[] {centerX, centerY, centerZ}, face);
            lineDirection = facePoint(new double[] {axes[0], axes[1], axes[2]}, face);
        }
        if (lineDirection == null) {
            return nearestInPolygon(polygon, linePoint[0], linePoint[1]);
        }
        if (insidePolygon(polygon, linePoint[0], linePoint[1])) {
            return linePoint;
        }
        double bestU = polygon[0][0];
        double bestV = polygon[0][1];
        double best = Double.POSITIVE_INFINITY;
        for (int index = 0; index < polygon.length; index++) {
            double[] start = polygon[index];
            double[] end = polygon[(index + 1) % polygon.length];
            double edgeU = end[0] - start[0];
            double edgeV = end[1] - start[1];
            double edgeSpan = edgeU * edgeU + edgeV * edgeV;
            double lineSpan = lineDirection[0] * lineDirection[0] + lineDirection[1] * lineDirection[1];
            double mixed = edgeU * lineDirection[0] + edgeV * lineDirection[1];
            double fromU = start[0] - linePoint[0];
            double fromV = start[1] - linePoint[1];
            double edgeFrom = edgeU * fromU + edgeV * fromV;
            double lineFrom = lineDirection[0] * fromU + lineDirection[1] * fromV;
            double denominator = edgeSpan * lineSpan - mixed * mixed;
            double ratio = Math.abs(denominator) <= 1.0E-12D ? 0.0D
                    : clampDouble((mixed * lineFrom - lineSpan * edgeFrom) / denominator, 0.0D, 1.0D);
            double candidateU = start[0] + edgeU * ratio;
            double candidateV = start[1] + edgeV * ratio;
            double along = ((candidateU - linePoint[0]) * lineDirection[0]
                    + (candidateV - linePoint[1]) * lineDirection[1]) / Math.max(lineSpan, 1.0E-12D);
            double awayU = candidateU - linePoint[0] - lineDirection[0] * along;
            double awayV = candidateV - linePoint[1] - lineDirection[1] * along;
            double distance = awayU * awayU + awayV * awayV;
            if (distance < best) {
                best = distance;
                bestU = candidateU;
                bestV = candidateV;
            }
        }
        return new double[] {bestU, bestV};
    }

    private static double[][] clipRectangle(double[][] polygon, double minU, double maxU, double minV, double maxV) {
        double[][] clipped = polygon;
        clipped = clipHalfPlane(clipped, 0, minU, true);
        clipped = clipHalfPlane(clipped, 0, maxU, false);
        clipped = clipHalfPlane(clipped, 1, minV, true);
        return clipHalfPlane(clipped, 1, maxV, false);
    }

    private static double[][] clipHalfPlane(double[][] polygon, int axis, double limit, boolean keepGreater) {
        if (polygon.length == 0) {
            return polygon;
        }
        double[][] output = new double[polygon.length * 2][];
        int count = 0;
        for (int index = 0; index < polygon.length; index++) {
            double[] start = polygon[index];
            double[] end = polygon[(index + 1) % polygon.length];
            boolean startInside = keepGreater ? start[axis] >= limit - 1.0E-9D : start[axis] <= limit + 1.0E-9D;
            boolean endInside = keepGreater ? end[axis] >= limit - 1.0E-9D : end[axis] <= limit + 1.0E-9D;
            if (startInside && endInside) {
                output[count++] = end;
            } else if (startInside || endInside) {
                double span = end[axis] - start[axis];
                double ratio = Math.abs(span) <= 1.0E-12D ? 0.0D : (limit - start[axis]) / span;
                double[] crossed = {
                        start[0] + (end[0] - start[0]) * ratio,
                        start[1] + (end[1] - start[1]) * ratio
                };
                crossed[axis] = limit;
                output[count++] = crossed;
                if (endInside) {
                    output[count++] = end;
                }
            }
        }
        return java.util.Arrays.copyOf(output, count);
    }

    private static double[] facePoint(double[] point, int face) {
        if (face < 2) {
            return new double[] {point[1], point[2]};
        }
        if (face < 4) {
            return new double[] {point[0], point[2]};
        }
        return new double[] {point[0], point[1]};
    }

    private static double[] nearestInPolygon(double[][] polygon, double pointU, double pointV) {
        if (insidePolygon(polygon, pointU, pointV)) {
            return new double[] {pointU, pointV};
        }
        double bestU = polygon[0][0];
        double bestV = polygon[0][1];
        double best = Double.POSITIVE_INFINITY;
        for (int index = 0; index < polygon.length; index++) {
            double[] start = polygon[index];
            double[] end = polygon[(index + 1) % polygon.length];
            double edgeU = end[0] - start[0];
            double edgeV = end[1] - start[1];
            double span = edgeU * edgeU + edgeV * edgeV;
            double ratio = span <= 1.0E-12D ? 0.0D
                    : clampDouble(((pointU - start[0]) * edgeU + (pointV - start[1]) * edgeV) / span, 0.0D, 1.0D);
            double candidateU = start[0] + edgeU * ratio;
            double candidateV = start[1] + edgeV * ratio;
            double distanceU = candidateU - pointU;
            double distanceV = candidateV - pointV;
            double distance = distanceU * distanceU + distanceV * distanceV;
            if (distance < best) {
                best = distance;
                bestU = candidateU;
                bestV = candidateV;
            }
        }
        return new double[] {bestU, bestV};
    }

    private static boolean insidePolygon(double[][] polygon, double pointU, double pointV) {
        boolean inside = false;
        for (int index = 0, previous = polygon.length - 1; index < polygon.length; previous = index++) {
            double startU = polygon[previous][0];
            double startV = polygon[previous][1];
            double endU = polygon[index][0];
            double endV = polygon[index][1];
            boolean crossed = (startV > pointV) != (endV > pointV)
                    && pointU < (endU - startU) * (pointV - startV) / (endV - startV + 0.0D) + startU;
            if (crossed) {
                inside = !inside;
            }
        }
        return inside;
    }

    private static double[] obbCorner(int corner, double centerX, double centerY, double centerZ, double[] axes,
                                        double halfDepth, double halfWidth, double halfThickness) {
        double depth = (corner & 1) == 0 ? -halfDepth : halfDepth;
        double across = (corner & 2) == 0 ? -halfWidth : halfWidth;
        double thickness = (corner & 4) == 0 ? -halfThickness : halfThickness;
        return axisPoint(centerX, centerY, centerZ, axes, depth, across, thickness);
    }

    private static double[] axisPoint(double centerX, double centerY, double centerZ, double[] axes,
                                        double depth, double across, double thickness) {
        return new double[] {
                centerX + axes[0] * depth + axes[3] * across + axes[6] * thickness,
                centerY + axes[1] * depth + axes[4] * across + axes[7] * thickness,
                centerZ + axes[2] * depth + axes[5] * across + axes[8] * thickness
        };
    }

    private static double clampDouble(double value, double min, double max) {
        double low = Math.min(min, max);
        double high = Math.max(min, max);
        return Math.max(low, Math.min(high, value));
    }

    private static float[] rotate(float[] quaternion, float pointX, float pointY, float pointZ) {
        float tempX = 2.0F * (quaternion[1] * pointZ - quaternion[2] * pointY);
        float tempY = 2.0F * (quaternion[2] * pointX - quaternion[0] * pointZ);
        float tempZ = 2.0F * (quaternion[0] * pointY - quaternion[1] * pointX);
        return new float[] {
                pointX + quaternion[3] * tempX + (quaternion[1] * tempZ - quaternion[2] * tempY),
                pointY + quaternion[3] * tempY + (quaternion[2] * tempX - quaternion[0] * tempZ),
                pointZ + quaternion[3] * tempZ + (quaternion[0] * tempY - quaternion[1] * tempX)
        };
    }
}
