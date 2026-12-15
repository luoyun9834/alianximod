package com.bslx.XueXiMod.client;

import org.joml.Matrix4f;
import org.joml.Vector4f;

/** 御剑确认版里可离线核对的平置姿态、支撑面和短风图格。运行渲染直接调用这里。 */
final class SwordFlightMath {
    static final int COLUMNS = 6;
    static final int ROWS = 2;
    static final int CELL_WIDTH = 32;
    static final int CELL_HEIGHT = 20;
    static final int CELL_MILLIS = 100;
    static final int LIVE_CELLS = 5;
    static final int LIFT_ROW = 0;
    static final int DRIVE_ROW = 1;
    static final float UNIT_PER_PIXEL = 0.66F;
    static final float MODEL_UNIT = 1.0F / 16.0F;
    static final float PASSENGER_OFFSET = 0.35F;
    static final float PLAYER_RIDING_OFFSET = -0.35F;
    static final float PLAYER_SCALE = 0.9375F;
    static final float MODEL_GROUND = 1.501F;
    static final float LEG_TOP = 12.0F;
    static final float LEG_LENGTH = 12.0F;
    static final float LEG_HALF = 2.0F;
    static final float RIGHT_HIP = -1.9F;
    static final float LEFT_HIP = 1.9F;
    static final float IRON_TOP_Z = 8.5F;
    static final float REAR_FOOT_X = -2.80F;
    static final float REAR_FOOT_Z = -0.65F;
    static final float FRONT_FOOT_X = 3.00F;
    static final float FRONT_FOOT_Z = 0.55F;
    static final int AIR_CLEAR = 0;
    static final int AIR_LIFT = 1;
    static final int AIR_DRIVE = 2;
    private static final float[][] SOCKETS = {
            {-0.8F, -0.65F, 0.8F},
            {-6.8F, -0.65F, 1.1F}
    };
    private static final float[][] PIVOTS = {
            {16.0F, 4.0F},
            {26.0F, 7.0F}
    };

    private SwordFlightMath() {
    }

    static int row(int airMode) {
        return airMode == AIR_DRIVE ? DRIVE_ROW : LIFT_ROW;
    }

    static int cell(long ageMillis) {
        if (ageMillis < 0L || ageMillis >= (long) LIVE_CELLS * CELL_MILLIS) {
            return -1;
        }
        return (int) (ageMillis / CELL_MILLIS);
    }

    static float[] socket(int row) {
        int chosen = row == DRIVE_ROW ? DRIVE_ROW : LIFT_ROW;
        return new float[] {SOCKETS[chosen][0], SOCKETS[chosen][1], SOCKETS[chosen][2]};
    }

    static float[] pivot(int row) {
        int chosen = row == DRIVE_ROW ? DRIVE_ROW : LIFT_ROW;
        return new float[] {PIVOTS[chosen][0], PIVOTS[chosen][1]};
    }

    /** 确认版的原版铁剑可见上表面。自定义模型没有面时运行渲染回退到这里。 */
    static float[] vanillaSupportPoint(float forwardYawDegrees) {
        return supportPoint(0.0F, 180.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F,
                8.0F, 8.0F, IRON_TOP_Z, true, forwardYawDegrees);
    }

    /** 把一次 fixed 变换后的模型点，再放到当前水平朝向的平置剑上。 */
    static float[] supportPoint(
            float rotationX, float rotationY, float rotationZ,
            float translationX, float translationY, float translationZ,
            float scaleX, float scaleY, float scaleZ,
            float rightRotationX, float rightRotationY, float rightRotationZ,
            float modelX, float modelY, float modelZ,
            boolean diagonalSprite,
            float forwardYawDegrees) {
        Vector4f point = new Vector4f(modelX / 16.0F, modelY / 16.0F, modelZ / 16.0F, 1.0F);
        Matrix4f transform = fixedMatrix(
                rotationX, rotationY, rotationZ,
                translationX, translationY, translationZ,
                scaleX, scaleY, scaleZ,
                rightRotationX, rightRotationY, rightRotationZ);
        point.mul(transform);
        point.mul(flatOrientation(forwardYawDegrees, diagonalSprite));
        return new float[] {point.x(), point.y(), point.z()};
    }

    /** 与原版 fixed 应用顺序一致：平移、左侧旋转、缩放、右侧旋转，再把模型中心移到原点。 */
    static Matrix4f fixedMatrix(
            float rotationX, float rotationY, float rotationZ,
            float translationX, float translationY, float translationZ,
            float scaleX, float scaleY, float scaleZ,
            float rightRotationX, float rightRotationY, float rightRotationZ) {
        return new Matrix4f()
                .translate(translationX, translationY, translationZ)
                .rotateY(radians(rotationY))
                .rotateX(radians(rotationX))
                .rotateZ(radians(rotationZ))
                .scale(scaleX, scaleY, scaleZ)
                .rotateY(radians(rightRotationY))
                .rotateX(radians(rightRotationX))
                .rotateZ(radians(rightRotationZ))
                .translate(-0.5F, -0.5F, -0.5F);
    }

    /** 平置真剑：长轴朝水平前方，面法线朝世界上方，不叠加飞剑指向。 */
    static Matrix4f flatOrientation(float forwardYawDegrees, boolean diagonalSprite) {
        float align = diagonalSprite ? 45.0F : 0.0F;
        return new Matrix4f()
                .mul(travelFrame(forwardYawDegrees))
                .rotateY(radians(align))
                .rotateX(radians(-90.0F));
    }

    /** 短风平面：+u 沿实际剑尖水平前向，+v 沿世界向下。图本身已画好排向。 */
    static Matrix4f airFrame(float forwardYawDegrees) {
        return new Matrix4f()
                .mul(travelFrame(forwardYawDegrees))
                .rotateY(radians(180.0F))
                .rotateX(radians(180.0F));
    }

    static Vector4f map(Matrix4f rotation, float pointX, float pointY, float pointZ) {
        Vector4f point = new Vector4f(pointX, pointY, pointZ, 1.0F);
        point.mul(rotation);
        return point;
    }

    /** 本地 +X 转到实体朝向。yaw 0 的剑尖在世界 +Z，yaw 90 转到世界 −X。 */
    static float[] horizontal(float forwardYawDegrees, float localX, float localY, float localZ) {
        Vector4f point = map(travelFrame(forwardYawDegrees), localX, localY, localZ);
        return new float[] {point.x(), point.y(), point.z()};
    }

    /** 本地 +X 是剑尖，本地 +Z 在 yaw 0 时指向玩家右侧。 */
    static Matrix4f travelFrame(float forwardYawDegrees) {
        return new Matrix4f().rotateY(radians(forwardYawDegrees - 90.0F));
    }

    /** 确认版足底从剑坐标转到玩家模型。模型前方是 −Z，左侧是 +X。 */
    static float[] footModel(float swordYaw, float bodyYaw, float along, float across) {
        float turn = radians(bodyYaw - swordYaw);
        float modelX = -across;
        float modelZ = -along;
        float cosine = (float) Math.cos(turn);
        float sine = (float) Math.sin(turn);
        return new float[] {modelX * cosine - modelZ * sine, modelX * sine + modelZ * cosine};
    }

    /** 刚性腿把脚掌中心放到接触点。返回 xRot、yRot、zRot 和髋部 Y。 */
    static float[] legPose(float hipX, float contactX, float contactZ) {
        float offsetX = contactX - hipX;
        float offsetZ = contactZ;
        float reach = (float) Math.sqrt(offsetX * offsetX + offsetZ * offsetZ);
        float sine = MthClamp(reach / LEG_LENGTH);
        float pitch = (float) Math.asin(sine);
        float yaw = reach < 0.001F ? 0.0F : (float) Math.atan2(offsetX, offsetZ);
        float pivotY = LEG_TOP + LEG_LENGTH * (1.0F - (float) Math.cos(pitch));
        return new float[] {pitch, yaw, 0.0F, pivotY};
    }

    /** 刚性腿脚掌中心。原版没有独立小腿，整条腿会带这点倾斜。 */
    static float[] soleCenter(float hipX, float[] pose) {
        float pitch = pose[0];
        float yaw = pose[1];
        float horizontal = (float) Math.sin(pitch) * LEG_LENGTH;
        return new float[] {
                hipX + horizontal * (float) Math.sin(yaw),
                pose[3] + (float) Math.cos(pitch) * LEG_LENGTH,
                horizontal * (float) Math.cos(yaw)
        };
    }

    /** 乘客位置映射到直立玩家模型的可见足底。不改实体或乘客坐标。 */
    static double visibleSole(double passengerY, float playerScale, float eyeHeight) {
        double standingEyes = 1.62D * playerScale;
        double visualDrop = Math.max(0.0D, standingEyes - eyeHeight);
        return passengerY + playerScale * (MODEL_GROUND - (LEG_TOP + LEG_LENGTH) / 16.0D) - visualDrop;
    }

    static float[] placement(float[] supportPoint, double soleY, double entityY) {
        return new float[] {-supportPoint[0], (float) (soleY - entityY) - supportPoint[1], -supportPoint[2]};
    }

    /** 普通烘焙四边形的最高可见面。顶点按方块格式存放，返回 0–16 模型坐标。 */
    static float[] faceSample(int[] vertices, int stride) {
        if (vertices == null || stride < 3 || vertices.length < stride * 4) {
            return null;
        }
        float sumX = 0.0F;
        float sumY = 0.0F;
        float highest = Float.NEGATIVE_INFINITY;
        for (int vertex = 0; vertex < 4; vertex++) {
            int start = vertex * stride;
            float pointX = Float.intBitsToFloat(vertices[start]);
            float pointY = Float.intBitsToFloat(vertices[start + 1]);
            float pointZ = Float.intBitsToFloat(vertices[start + 2]);
            sumX += pointX;
            sumY += pointY;
            highest = Math.max(highest, pointZ);
        }
        float centerX = sumX / 4.0F * 16.0F;
        float centerY = sumY / 4.0F * 16.0F;
        if (centerX < 0.0F || centerX > 16.0F || centerY < 0.0F || centerY > 16.0F) {
            return null;
        }
        return new float[] {centerX, centerY, highest * 16.0F};
    }

    static float[] higherFace(float[] current, float[] candidate) {
        if (candidate == null) {
            return current;
        }
        if (current == null || candidate[2] > current[2] + 0.001F) {
            return candidate;
        }
        return current;
    }

    private static float radians(float degrees) {
        return degrees * ((float) Math.PI / 180.0F);
    }

    private static float MthClamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
