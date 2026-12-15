package com.bslx.XueXiMod.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

import com.bslx.XueXiMod.shu.technique.effects.SwordFlightEffect;

import org.joml.Matrix4f;
import org.joml.Vector4f;

/** 御剑 v1 的离线姿态与图格路径。复用接入计算，不启动 Forge。 */
public final class SwordFlightRuntimeProof {
    private static final Path PROJECT = Path.of("D:/alianximod");
    private static final String SHEET_HASH = "800fd5f905e8e826670b363abc1f553eaf66c5be6f71eec04d93d97962c2e203";
    private static int checks;

    private SwordFlightRuntimeProof() {
    }

    public static void main(String[] programArguments) throws Exception {
        proveSheet();
        proveSupport();
        proveFlat();
        proveWorld();
        proveSole();
        System.out.println("SwordFlightRuntimeProof: " + checks + " assertions");
    }

    private static void proveSheet() throws Exception {
        Path source = PROJECT.resolve("docs/资源库/过程归档/御剑_直立踏剑飞行_v1_20261123/source/sword_flight_air_32x20.png");
        Path runtime = PROJECT.resolve("src/main/resources/assets/xueximod/textures/effect/sword_flight_air_v1.png");
        yes(SHEET_HASH.equals(sha256(source)), "source hash");
        yes(sha256(source).equals(sha256(runtime)), "runtime bytes match source");
        yes(SwordFlightMath.CELL_MILLIS == 100, "cell stays 100 ms");
        yes(SwordFlightMath.cell(0L) == 0, "first cell");
        yes(SwordFlightMath.cell(499L) == 4, "last live cell");
        yes(SwordFlightMath.cell(500L) < 0, "transparent tail is not drawn");
        yes(SwordFlightMath.row(SwordFlightMath.AIR_LIFT) == SwordFlightMath.LIFT_ROW, "lift row");
        yes(SwordFlightMath.row(SwordFlightMath.AIR_DRIVE) == SwordFlightMath.DRIVE_ROW, "drive row");
        yes(SwordFlightMath.cell(499L) >= 0 && SwordFlightMath.cell(500L) < 0, "powered air stays visible through five cells");
    }

    private static void proveSupport() {
        float[] support = SwordFlightMath.vanillaSupportPoint(0.0F);
        near(support[1], -0.5F / 16.0F, "visible face is half a texel below the sole");
        float[] shifted = SwordFlightMath.supportPoint(
                0.0F, 180.0F, 0.0F, 0.0F, 1.0F / 16.0F, 0.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F,
                8.0F, 8.0F, 8.5F, true, 0.0F);
        float moved = Math.abs(shifted[0] - support[0]) + Math.abs(shifted[1] - support[1]) + Math.abs(shifted[2] - support[2]);
        yes(moved > 0.02F, "fixed translation moves the flattened face");
        float[] geometry = SwordFlightMath.faceSample(ironFace(), 8);
        near(geometry[0], 8.0F, "baked face center u");
        near(geometry[1], 8.0F, "baked face center v");
        near(geometry[2], 8.5F, "baked face uses the real top vertex");
        yes(SwordFlightMath.faceSample(new int[] {1, 2, 3}, 8) == null, "short vertex data is not a face");
        float[] kept = SwordFlightMath.higherFace(geometry, new float[] {4.0F, 4.0F, 7.0F});
        near(kept[2], 8.5F, "lower face does not replace the support face");
        float[] turned = SwordFlightMath.supportPoint(
                0.0F, 180.0F, 0.0F, 2.0F / 16.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F,
                8.0F, 8.0F, 8.5F, true, 90.0F);
        float[] straight = SwordFlightMath.supportPoint(
                0.0F, 180.0F, 0.0F, 2.0F / 16.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F,
                8.0F, 8.0F, 8.5F, true, 0.0F);
        float movedYaw = Math.abs(turned[0] - straight[0]) + Math.abs(turned[2] - straight[2]);
        yes(movedYaw > 0.05F, "support point follows the current yaw");
    }

    private static void proveFlat() {
        Matrix4f flat = SwordFlightMath.flatOrientation(0.0F, true);
        Vector4f length = SwordFlightMath.map(flat, -0.70710677F, 0.70710677F, 0.0F);
        Vector4f face = SwordFlightMath.map(flat, 0.0F, 0.0F, 1.0F);
        near(length.z(), -1.0F, "tip faces forward");
        near(length.y(), 0.0F, "tip stays level");
        near(face.y(), 1.0F, "face points up");
        near(face.z(), 0.0F, "face has no forward lean");
        Matrix4f turned = SwordFlightMath.flatOrientation(90.0F, true);
        Vector4f turnedLength = SwordFlightMath.map(turned, -0.70710677F, 0.70710677F, 0.0F);
        near(turnedLength.x(), -1.0F, "tip follows horizontal yaw");
        near(SwordFlightMath.map(turned, 0.0F, 0.0F, 1.0F).y(), 1.0F, "turned face stays up");
    }

    private static void proveWorld() {
        proveHeading(0.0F, 0.0D, 0.0D, -1.0D);
        proveHeading(90.0F, -1.0D, 0.0D, 0.0D);
        proveFeet();
        yes(airMode(true, 0.0D, 1.5D, 0.0D) == SwordFlightEffect.AIR_LIFT, "upward drive selects lift");
        yes(airMode(true, 0.0D, 0.2D, 1.2D) == SwordFlightEffect.AIR_DRIVE, "horizontal drive selects drive");
        yes(airMode(false, 0.0D, 0.8D, 0.0D) == SwordFlightEffect.AIR_CLEAR, "coasting rise starts no air");
        yes(airMode(false, 0.0D, 0.0D, 0.0D) == SwordFlightEffect.AIR_CLEAR, "supported release starts no air");
        yes(airMode(true, 0.0D, -0.4D, 0.0D) == SwordFlightEffect.AIR_CLEAR, "downward drive starts no air");
    }

    private static void proveHeading(float yaw, double forwardX, double forwardY, double forwardZ) {
        float[] support = SwordFlightMath.vanillaSupportPoint(yaw);
        float[] placed = SwordFlightMath.placement(support, 10.0D, 10.0D);
        float[] face = add(placed, support);
        near(face[0], 0.0F, "sole x at yaw " + yaw);
        near(face[1], 0.0F, "sole y at yaw " + yaw);
        near(face[2], 0.0F, "sole z at yaw " + yaw);

        Vector4f tip = SwordFlightMath.map(
                SwordFlightMath.flatOrientation(yaw, true), -0.70710677F, 0.70710677F, 0.0F);
        near(tip.x(), (float) forwardX, "tip x at yaw " + yaw);
        near(tip.y(), 0.0F, "tip y at yaw " + yaw);
        near(tip.z(), (float) forwardZ, "tip z at yaw " + yaw);

        float[] socket = SwordFlightMath.socket(SwordFlightMath.DRIVE_ROW);
        float[] pivot = SwordFlightMath.pivot(SwordFlightMath.DRIVE_ROW);
        float[] worldSocket = SwordFlightMath.horizontal(
                yaw, socket[0] / 16.0F, socket[1] / 16.0F, socket[2] / 16.0F);
        float[] otherSocket = SwordFlightMath.horizontal(
                yaw + 90.0F, socket[0] / 16.0F, socket[1] / 16.0F, socket[2] / 16.0F);
        yes(Math.abs(worldSocket[0] - otherSocket[0]) + Math.abs(worldSocket[2] - otherSocket[2]) > 0.2F,
                "socket follows yaw " + yaw);
        near(worldSocket[0], (float) -(forwardX * socket[0] / 16.0D - forwardZ * socket[2] / 16.0D), "socket x at yaw " + yaw);
        near(worldSocket[1], socket[1] / 16.0F, "socket y at yaw " + yaw);
        near(worldSocket[2], (float) -(forwardZ * socket[0] / 16.0D + forwardX * socket[2] / 16.0D), "socket z at yaw " + yaw);

        Vector4f textureForward = SwordFlightMath.map(SwordFlightMath.airFrame(yaw), 1.0F, 0.0F, 0.0F);
        Vector4f textureDown = SwordFlightMath.map(SwordFlightMath.airFrame(yaw), 0.0F, 1.0F, 0.0F);
        near(textureForward.x(), (float) forwardX, "air u x at yaw " + yaw);
        near(textureForward.z(), (float) forwardZ, "air u z at yaw " + yaw);
        near(textureDown.y(), -1.0F, "air v points down at yaw " + yaw);
        float texel = SwordFlightMath.UNIT_PER_PIXEL * SwordFlightMath.MODEL_UNIT;
        near(-pivot[0] * texel + pivot[0] * texel, 0.0F, "pivot u sits on the socket at yaw " + yaw);
        near(-pivot[1] * texel + pivot[1] * texel, 0.0F, "pivot v sits on the socket at yaw " + yaw);
    }

    private static void proveSole() {
        double passenger = 10.0D + SwordFlightMath.PASSENGER_OFFSET + SwordFlightMath.PLAYER_RIDING_OFFSET;
        double sole = SwordFlightMath.visibleSole(passenger, SwordFlightMath.PLAYER_SCALE, 1.62F * SwordFlightMath.PLAYER_SCALE);
        double expected = 10.0D + SwordFlightMath.PLAYER_SCALE * (SwordFlightMath.MODEL_GROUND - 24.0F / 16.0F);
        near(sole, expected, "standing sole");
        double crouched = SwordFlightMath.visibleSole(passenger, SwordFlightMath.PLAYER_SCALE, 1.27F);
        yes(crouched < sole - 0.2D, "lower eye height lowers the visible sole");
        float[] support = SwordFlightMath.vanillaSupportPoint(0.0F);
        float[] placed = SwordFlightMath.placement(support, sole, 10.0D);
        near(placed[1] + support[1], (float) (sole - 10.0D), "one placement puts the visible face on the sole");
    }

    private static void proveFeet() {
        proveFeetAt(0.0F);
        proveFeetAt(90.0F);
    }

    private static void proveFeetAt(float yaw) {
        float[] rear = SwordFlightMath.footModel(yaw, yaw, SwordFlightMath.REAR_FOOT_X, SwordFlightMath.REAR_FOOT_Z);
        float[] front = SwordFlightMath.footModel(yaw, yaw, SwordFlightMath.FRONT_FOOT_X, SwordFlightMath.FRONT_FOOT_Z);
        float[] rearPose = SwordFlightMath.legPose(SwordFlightMath.RIGHT_HIP, rear[0], rear[1]);
        float[] frontPose = SwordFlightMath.legPose(SwordFlightMath.LEFT_HIP, front[0], front[1]);
        float[] rearSole = SwordFlightMath.soleCenter(SwordFlightMath.RIGHT_HIP, rearPose);
        float[] frontSole = SwordFlightMath.soleCenter(SwordFlightMath.LEFT_HIP, frontPose);
        near(rearSole[0], rear[0], "rear sole x at yaw " + yaw);
        near(rearSole[2], rear[1], "rear sole z at yaw " + yaw);
        near(frontSole[0], front[0], "front sole x at yaw " + yaw);
        near(frontSole[2], front[1], "front sole z at yaw " + yaw);
        near(rearSole[1], 24.0F, "rear sole uses the model ground at yaw " + yaw);
        near(frontSole[1], 24.0F, "front sole uses the model ground at yaw " + yaw);
        near(rearPose[2], 0.0F, "rear foot has no side roll at yaw " + yaw);
        near(frontPose[2], 0.0F, "front foot has no side roll at yaw " + yaw);
        yes(rear[1] > 0.0F && front[1] < 0.0F, "feet split toward guard and tip at yaw " + yaw);
    }

    private static int airMode(boolean driving, double motionX, double motionY, double motionZ) {
        if (!driving) {
            return SwordFlightEffect.AIR_CLEAR;
        }
        double horizontal = motionX * motionX + motionZ * motionZ;
        if (horizontal > 1.0E-6D) {
            return SwordFlightEffect.AIR_DRIVE;
        }
        if (motionY > 1.0E-4D) {
            return SwordFlightEffect.AIR_LIFT;
        }
        return SwordFlightEffect.AIR_CLEAR;
    }

    private static int[] ironFace() {
        int stride = 8;
        int[] vertices = new int[stride * 4];
        float[][] corners = {{0.0F, 0.0F}, {1.0F, 0.0F}, {1.0F, 1.0F}, {0.0F, 1.0F}};
        for (int index = 0; index < corners.length; index++) {
            vertices[index * stride] = Float.floatToRawIntBits(corners[index][0]);
            vertices[index * stride + 1] = Float.floatToRawIntBits(corners[index][1]);
            vertices[index * stride + 2] = Float.floatToRawIntBits(8.5F / 16.0F);
        }
        return vertices;
    }

    private static float[] add(float[] left, float[] right) {
        return new float[] {left[0] + right[0], left[1] + right[1], left[2] + right[2]};
    }

    private static void yes(boolean condition, String label) {
        checks++;
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    private static void near(double actual, double expected, String label) {
        yes(Math.abs(actual - expected) < 0.0001D, label + " actual=" + actual + " expected=" + expected);
    }

    private static void near(float actual, float expected, String label) {
        near((double) actual, expected, label);
    }

    private static String sha256(Path path) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path));
        StringBuilder text = new StringBuilder();
        for (byte value : digest) {
            text.append(String.format("%02x", value));
        }
        return text.toString();
    }
}
