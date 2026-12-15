package com.bslx.XueXiMod.client.peach;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix3d;
import org.joml.Quaterniond;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 灼灼桃花第一人称运行轨的纯采样。
 * 亚帧先去掉几何校准，父局部平移线性、旋转走最短弧，再合成并重算物品矩阵。
 */
public final class PeachZhuozhuoFpMath {
    private static final String[] BONES = {
            "ArmRight", "ForearmRight", "SwordHand", "SwordSocket", "ArmLeft", "ForearmLeft", "OffWrist"
    };

    private PeachZhuozhuoFpMath() {
    }

    public static Document parse(String json) throws IOException {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        float fps = root.get("fps").getAsFloat();
        if (!(fps > 0.0F)) {
            throw new IOException("peach fp fps");
        }
        String[] bones = texts(root.getAsJsonArray("boneOrder"));
        int[] parents = ints(root.getAsJsonArray("parents"));
        if (bones.length != BONES.length || parents.length != bones.length) {
            throw new IOException("peach fp bones");
        }
        for (int index = 0; index < BONES.length; index++) {
            if (!BONES[index].equals(bones[index]) || parents[index] >= index) {
                throw new IOException("peach fp bone order");
            }
        }
        JsonObject calibration = root.getAsJsonObject("calibration");
        double[][] mounts = matrices(calibration.getAsJsonArray("localToPoseFrame"), bones.length);
        double[][] itemToSocket = sideMatrices(calibration.getAsJsonObject("centeredItemToSocket"));
        double[][] display = sideMatrices(calibration.getAsJsonObject("vanillaDisplay"));
        float[][] artBind = sideFloats(calibration.getAsJsonObject("afterDisplayBeforeOriginalArtBind"));
        Map<String, Clip> clips = new LinkedHashMap<>();
        JsonObject clipObject = root.getAsJsonObject("clips");
        for (String name : List.of("present", "idle", "rise", "cross", "point", "bloom")) {
            JsonObject clip = clipObject.getAsJsonObject(name);
            if (clip == null) {
                throw new IOException("peach fp clip " + name);
            }
            boolean loop = "loop".equals(clip.get("mode").getAsString());
            float duration = clip.get("duration").getAsFloat();
            JsonObject frames = clip.getAsJsonObject("frames");
            clips.put(name, new Clip(loop, duration, track(frames, "firstperson_righthand", bones),
                    track(frames, "firstperson_lefthand", bones)));
        }
        return new Document(fps, parents, mounts, itemToSocket, display, artBind, clips, skin(root));
    }

    public static final class Document {
        private final float fps;
        private final int[] parents;
        private final double[][] mounts;
        private final double[][] itemToSocket;
        private final double[][] display;
        private final float[][] artBind;
        private final Map<String, Clip> clips;
        private final Skin skin;

        private Document(float fps, int[] parents, double[][] mounts, double[][] itemToSocket, double[][] display,
                         float[][] artBind, Map<String, Clip> clips, Skin skin) {
            this.fps = fps;
            this.parents = parents;
            this.mounts = mounts;
            this.itemToSocket = itemToSocket;
            this.display = display;
            this.artBind = artBind;
            this.clips = clips;
            this.skin = skin;
        }

        public float fps() {
            return this.fps;
        }

        public float duration(String clip) {
            Clip found = this.clips.get(clip);
            return found == null ? 0.0F : found.duration;
        }

        public float[] artBind(boolean leftHand) {
            return this.artBind[leftHand ? 1 : 0].clone();
        }

        public Skin skin() {
            return this.skin;
        }

        public Frame sample(String clip, boolean leftHand, double seconds) {
            Clip found = this.clips.get(clip);
            if (found == null) {
                return null;
            }
            Key[] track = leftHand ? found.left : found.right;
            double time = found.loop ? floorMod(seconds, found.duration) : clamp(seconds, 0.0D, found.duration);
            double cursor = time * this.fps;
            int low = Math.min((int) Math.floor(cursor), track.length - 1);
            int high = Math.min(low + 1, track.length - 1);
            Key first = track[Math.max(0, low)];
            if (Math.abs(cursor - low) < 1.0E-10D || low == high) {
                return frame(first, first.item);
            }
            double weight = cursor - low;
            double[][] blended = blend(first.bones, track[high].bones, this.mounts, this.parents, weight);
            double[] socket = blended[3];
            double[] item = mul(mul(socket, this.itemToSocket[leftHand ? 1 : 0]),
                    invert(this.display[leftHand ? 1 : 0]));
            return new Frame(first.showOff, floats(blended[0]), floats(blended[1]), floats(blended[4]),
                    floats(blended[5]), floats(item));
        }
    }

    public static final class Frame {
        public final boolean showOff;
        public final float[] armRight;
        public final float[] forearmRight;
        public final float[] armLeft;
        public final float[] forearmLeft;
        public final float[] item;

        private Frame(boolean showOff, float[] armRight, float[] forearmRight, float[] armLeft,
                      float[] forearmLeft, float[] item) {
            this.showOff = showOff;
            this.armRight = armRight;
            this.forearmRight = forearmRight;
            this.armLeft = armLeft;
            this.forearmLeft = forearmLeft;
            this.item = item;
        }
    }

    public static final class Skin {
        public final Map<String, Part[]> parts;

        private Skin(Map<String, Part[]> parts) {
            this.parts = parts;
        }
    }

    public static final class Part {
        public final boolean sleeve;
        public final Face[] faces;

        private Part(boolean sleeve, Face[] faces) {
            this.sleeve = sleeve;
            this.faces = faces;
        }
    }

    public static final class Face {
        public final float[] xyz;
        public final float[] uv;

        private Face(float[] xyz, float[] uv) {
            this.xyz = xyz;
            this.uv = uv;
        }
    }

    private static Frame frame(Key key, double[] item) {
        return new Frame(key.showOff, floats(key.bones[0]), floats(key.bones[1]), floats(key.bones[4]),
                floats(key.bones[5]), floats(item));
    }

    private static double[][] blend(double[][] low, double[][] high, double[][] mounts, int[] parents, double weight) {
        double[][] localLow = locals(low, mounts, parents);
        double[][] localHigh = locals(high, mounts, parents);
        double[][] globals = new double[parents.length][];
        double[][] output = new double[parents.length][];
        for (int index = 0; index < parents.length; index++) {
            double[] local = slerp(localLow[index], localHigh[index], weight);
            globals[index] = parents[index] >= 0 ? mul(globals[parents[index]], local) : local;
            output[index] = mul(globals[index], mounts[index]);
        }
        return output;
    }

    private static double[][] locals(double[][] frames, double[][] mounts, int[] parents) {
        double[][] globals = new double[frames.length][];
        double[][] locals = new double[frames.length][];
        for (int index = 0; index < frames.length; index++) {
            globals[index] = mul(frames[index], invert(mounts[index]));
            locals[index] = parents[index] >= 0
                    ? mul(invert(globals[parents[index]]), globals[index]) : globals[index];
        }
        return locals;
    }

    private static double[] slerp(double[] first, double[] second, double weight) {
        Quaterniond start = rotation(first);
        Quaterniond end = rotation(second);
        start.slerp(end, weight);
        Matrix3d rotated = new Matrix3d().set(start);
        return new double[] {
                rotated.m00(), rotated.m10(), rotated.m20(), lerp(first[3], second[3], weight),
                rotated.m01(), rotated.m11(), rotated.m21(), lerp(first[7], second[7], weight),
                rotated.m02(), rotated.m12(), rotated.m22(), lerp(first[11], second[11], weight)
        };
    }

    private static Quaterniond rotation(double[] matrix) {
        Matrix3d linear = new Matrix3d(
                matrix[0], matrix[4], matrix[8],
                matrix[1], matrix[5], matrix[9],
                matrix[2], matrix[6], matrix[10]);
        return linear.getNormalizedRotation(new Quaterniond());
    }

    static double[] mul(double[] left, double[] right) {
        double[] output = new double[12];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                output[row * 4 + column] = left[row * 4] * right[column]
                        + left[row * 4 + 1] * right[4 + column]
                        + left[row * 4 + 2] * right[8 + column];
            }
            output[row * 4 + 3] = left[row * 4] * right[3] + left[row * 4 + 1] * right[7]
                    + left[row * 4 + 2] * right[11] + left[row * 4 + 3];
        }
        return output;
    }

    static double[] invert(double[] matrix) {
        double a = matrix[0];
        double b = matrix[1];
        double c = matrix[2];
        double e = matrix[4];
        double f = matrix[5];
        double g = matrix[6];
        double i = matrix[8];
        double j = matrix[9];
        double k = matrix[10];
        double det = a * (f * k - g * j) - b * (e * k - g * i) + c * (e * j - f * i);
        double inverse = 1.0D / det;
        double r00 = (f * k - g * j) * inverse;
        double r01 = (c * j - b * k) * inverse;
        double r02 = (b * g - c * f) * inverse;
        double r10 = (g * i - e * k) * inverse;
        double r11 = (a * k - c * i) * inverse;
        double r12 = (c * e - a * g) * inverse;
        double r20 = (e * j - f * i) * inverse;
        double r21 = (b * i - a * j) * inverse;
        double r22 = (a * f - b * e) * inverse;
        double tx = matrix[3];
        double ty = matrix[7];
        double tz = matrix[11];
        return new double[] {
                r00, r01, r02, -(r00 * tx + r01 * ty + r02 * tz),
                r10, r11, r12, -(r10 * tx + r11 * ty + r12 * tz),
                r20, r21, r22, -(r20 * tx + r21 * ty + r22 * tz)
        };
    }

    private static Key[] track(JsonObject frames, String name, String[] bones) throws IOException {
        JsonArray array = frames.getAsJsonArray(name);
        if (array == null || array.isEmpty()) {
            throw new IOException("peach fp track " + name);
        }
        Key[] keys = new Key[array.size()];
        for (int index = 0; index < array.size(); index++) {
            JsonObject frame = array.get(index).getAsJsonObject();
            double[][] pose = new double[bones.length][];
            for (int bone = 0; bone < bones.length; bone++) {
                pose[bone] = matrix(frame.getAsJsonArray(bones[bone]));
            }
            keys[index] = new Key(frame.get("showOff").getAsBoolean(), pose, matrix(frame.getAsJsonArray("beforeItemDisplay")));
        }
        return keys;
    }

    private static Skin skin(JsonObject root) throws IOException {
        JsonObject geometry = root.getAsJsonObject("skinGeometry");
        Map<String, Part[]> parts = new LinkedHashMap<>();
        for (String bone : List.of("ArmRight", "ForearmRight", "ArmLeft", "ForearmLeft")) {
            JsonArray layers = geometry.getAsJsonArray(bone);
            if (layers == null) {
                throw new IOException("peach fp skin " + bone);
            }
            Part[] parsed = new Part[layers.size()];
            for (int index = 0; index < layers.size(); index++) {
                JsonObject layer = layers.get(index).getAsJsonObject();
                JsonArray faces = layer.getAsJsonArray("faces");
                Face[] parsedFaces = new Face[faces.size()];
                for (int face = 0; face < faces.size(); face++) {
                    JsonObject source = faces.get(face).getAsJsonObject();
                    parsedFaces[face] = new Face(flat3(source.getAsJsonArray("xyz")), flat2(source.getAsJsonArray("uv")));
                }
                parsed[index] = new Part("sleeve".equals(layer.get("layer").getAsString()), parsedFaces);
            }
            parts.put(bone, parsed);
        }
        return new Skin(parts);
    }

    private static double[][] sideMatrices(JsonObject object) throws IOException {
        return new double[][] {matrix(object.getAsJsonArray("right")), matrix(object.getAsJsonArray("left"))};
    }

    private static float[][] sideFloats(JsonObject object) throws IOException {
        return new float[][] {floats(matrix(object.getAsJsonArray("right"))), floats(matrix(object.getAsJsonArray("left")))};
    }

    private static double[][] matrices(JsonArray array, int count) throws IOException {
        if (array == null || array.size() != count) {
            throw new IOException("peach fp calibration");
        }
        double[][] output = new double[count][];
        for (int index = 0; index < count; index++) {
            output[index] = matrix(array.get(index).getAsJsonArray());
        }
        return output;
    }

    private static double[] matrix(JsonArray rows) throws IOException {
        if (rows == null || rows.size() != 3) {
            throw new IOException("peach fp matrix");
        }
        double[] output = new double[12];
        for (int row = 0; row < 3; row++) {
            JsonArray source = rows.get(row).getAsJsonArray();
            if (source.size() != 4) {
                throw new IOException("peach fp matrix row");
            }
            for (int column = 0; column < 4; column++) {
                output[row * 4 + column] = source.get(column).getAsDouble();
            }
        }
        return output;
    }

    private static float[] flat3(JsonArray points) {
        float[] output = new float[points.size() * 3];
        for (int point = 0; point < points.size(); point++) {
            JsonArray xyz = points.get(point).getAsJsonArray();
            output[point * 3] = xyz.get(0).getAsFloat();
            output[point * 3 + 1] = xyz.get(1).getAsFloat();
            output[point * 3 + 2] = xyz.get(2).getAsFloat();
        }
        return output;
    }

    private static float[] flat2(JsonArray points) {
        float[] output = new float[points.size() * 2];
        for (int point = 0; point < points.size(); point++) {
            JsonArray uv = points.get(point).getAsJsonArray();
            output[point * 2] = uv.get(0).getAsFloat();
            output[point * 2 + 1] = uv.get(1).getAsFloat();
        }
        return output;
    }

    private static String[] texts(JsonArray array) {
        String[] output = new String[array.size()];
        for (int index = 0; index < array.size(); index++) {
            output[index] = array.get(index).getAsString();
        }
        return output;
    }

    private static int[] ints(JsonArray array) {
        int[] output = new int[array.size()];
        for (int index = 0; index < array.size(); index++) {
            output[index] = array.get(index).getAsInt();
        }
        return output;
    }

    private static float[] floats(double[] values) {
        float[] output = new float[values.length];
        for (int index = 0; index < values.length; index++) {
            output[index] = (float) values[index];
        }
        return output;
    }

    private static double floorMod(double value, double period) {
        double modulo = value % period;
        return modulo < 0.0D ? modulo + period : modulo;
    }

    private static double clamp(double value, double low, double high) {
        return Math.max(low, Math.min(high, value));
    }

    private static double lerp(double start, double end, double weight) {
        return start * (1.0D - weight) + end * weight;
    }

    private record Clip(boolean loop, float duration, Key[] right, Key[] left) {
    }

    private record Key(boolean showOff, double[][] bones, double[] item) {
    }
}
