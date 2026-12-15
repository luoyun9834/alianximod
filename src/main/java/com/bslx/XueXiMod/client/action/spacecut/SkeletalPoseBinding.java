package com.bslx.XueXiMod.client.action.spacecut;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.bslx.XueXiMod.animation.runtime.SkeletalActionBinding;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;

/**
 * 同一套 Blockbench 九骨骨架上的一份轨道。骨名、父级和局部枢轴固定，曲线按动作分开。
 */
public final class SkeletalPoseBinding {
    private static final String[] BONE_ORDER = {
            "Body", "Head", "ArmRight", "ForearmRight", "SwordHand",
            "ArmLeft", "ForearmLeft", "LegRight", "LegLeft"
    };

    private final ResourceLocation actionId;
    private final ResourceLocation trackLocation;
    private final float durationSeconds;
    private final Map<String, BoneTrack> tracks;

    private SkeletalPoseBinding(
            ResourceLocation actionId,
            ResourceLocation trackLocation,
            float durationSeconds,
            Map<String, BoneTrack> tracks) {
        this.actionId = actionId;
        this.trackLocation = trackLocation;
        this.durationSeconds = durationSeconds;
        this.tracks = Map.copyOf(tracks);
    }

    public static SkeletalPoseBinding read(
            SkeletalActionBinding binding,
            ResourceProvider resources) {
        if (binding == null || resources == null) {
            throw new IllegalArgumentException("skeletal pose binding is missing");
        }
        Optional<Resource> resource = resources.getResource(binding.trackLocation());
        if (resource.isEmpty()) {
            throw new IllegalArgumentException("skeletal track is missing");
        }
        try (InputStreamReader reader = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) {
                throw new IllegalArgumentException("skeletal track must be an object");
            }
            return read(binding, parsed.getAsJsonObject());
        } catch (IllegalArgumentException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new IllegalArgumentException("skeletal track cannot be read", failure);
        }
    }

    public static SkeletalPoseBinding read(SkeletalActionBinding binding, JsonObject root) {
        if (root == null || !root.has("bones") || !root.get("bones").isJsonObject()) {
            throw new IllegalArgumentException("skeletal track bones must be an object");
        }
        if (root.has("euler") && !"ZYX".equals(text(root, "euler"))) {
            throw new IllegalArgumentException("skeletal track euler order is unsupported");
        }
        float durationSeconds = number(root, "duration", true);
        if (Math.abs(durationSeconds - binding.durationSeconds()) > 0.002F) {
            throw new IllegalArgumentException("skeletal track duration does not match the action");
        }
        JsonObject bones = root.getAsJsonObject("bones");
        if (bones.size() != BONE_ORDER.length) {
            throw new IllegalArgumentException("skeletal track bone set does not match the shared armature");
        }
        Map<String, BoneTrack> tracks = new LinkedHashMap<>();
        for (String boneName : BONE_ORDER) {
            if (!bones.has(boneName) || !bones.get(boneName).isJsonObject()) {
                throw new IllegalArgumentException("skeletal track is missing bone " + boneName);
            }
            tracks.put(boneName, BoneTrack.read(bones.getAsJsonObject(boneName), durationSeconds));
        }
        return new SkeletalPoseBinding(binding.actionId(), binding.trackLocation(), durationSeconds, tracks);
    }

    public ResourceLocation actionId() {
        return this.actionId;
    }

    public ResourceLocation trackLocation() {
        return this.trackLocation;
    }

    public float durationSeconds() {
        return this.durationSeconds;
    }

    public boolean hasBone(String boneName) {
        return this.tracks.containsKey(boneName);
    }

    public BoneTrack boneTrack(String boneName) {
        BoneTrack track = this.tracks.get(boneName);
        if (track == null) {
            throw new IllegalArgumentException("skeletal track is missing bone " + boneName);
        }
        return track;
    }

    public static String parentName(String boneName) {
        return switch (boneName) {
            case "Head", "ArmRight", "ArmLeft" -> "Body";
            case "ForearmRight" -> "ArmRight";
            case "SwordHand" -> "ForearmRight";
            case "ForearmLeft" -> "ArmLeft";
            case "Body", "LegRight", "LegLeft" -> null;
            default -> throw new IllegalArgumentException("skeletal bone is not on the shared armature");
        };
    }

    public static float[] pivot(String boneName) {
        return switch (boneName) {
            case "Body" -> new float[] {0.0F, 12.0F, 0.0F};
            case "Head" -> new float[] {0.0F, 12.0F, 0.0F};
            case "ArmRight" -> new float[] {-6.0F, 12.0F, 0.0F};
            case "ForearmRight", "SwordHand", "ForearmLeft" -> new float[] {0.0F, -6.0F, 0.0F};
            case "ArmLeft" -> new float[] {6.0F, 12.0F, 0.0F};
            case "LegRight" -> new float[] {-2.0F, 12.0F, 0.0F};
            case "LegLeft" -> new float[] {2.0F, 12.0F, 0.0F};
            default -> throw new IllegalArgumentException("skeletal bone is not on the shared armature");
        };
    }

    private static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(key + " must be text");
        }
        return value.getAsString();
    }

    private static float number(JsonObject object, String key, boolean positive) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(key + " must be a number");
        }
        float parsed = value.getAsFloat();
        if (!Float.isFinite(parsed) || parsed < 0.0F || (positive && parsed <= 0.0F)) {
            throw new IllegalArgumentException(key + " is outside the supported range");
        }
        return parsed;
    }

    public static final class BoneTrack {
        private final float[] times;
        private final float[][] rotation;
        private final float[][] position;

        private BoneTrack(float[] times, float[][] rotation, float[][] position) {
            this.times = times;
            this.rotation = rotation;
            this.position = position;
        }

        private static BoneTrack read(JsonObject bone, float durationSeconds) {
            if (bone.has("scale") || bone.has("translation")) {
                throw new IllegalArgumentException("skeletal track channel is unsupported");
            }
            JsonArray timeValues = array(bone, "times");
            JsonArray rotationValues = array(bone, "rotation");
            int count = timeValues.size();
            if (count < 2 || rotationValues.size() != count) {
                throw new IllegalArgumentException("skeletal track frames do not line up");
            }
            float[] times = new float[count];
            float[][] rotation = new float[count][3];
            float previousTime = Float.NEGATIVE_INFINITY;
            for (int frameSlot = 0; frameSlot < count; frameSlot++) {
                times[frameSlot] = finite(timeValues.get(frameSlot), "time");
                if (!(times[frameSlot] > previousTime)) {
                    throw new IllegalArgumentException("skeletal track times are not strictly increasing");
                }
                previousTime = times[frameSlot];
                readVector(rotationValues.get(frameSlot), rotation[frameSlot]);
            }
            if (Math.abs(times[0]) > 0.0001F || Math.abs(times[count - 1] - durationSeconds) > 0.002F) {
                throw new IllegalArgumentException("skeletal track does not cover the action duration");
            }
            float[][] position = null;
            if (bone.has("position")) {
                JsonArray positionValues = array(bone, "position");
                if (positionValues.size() != count) {
                    throw new IllegalArgumentException("skeletal position frames do not line up");
                }
                position = new float[count][3];
                for (int frameSlot = 0; frameSlot < count; frameSlot++) {
                    readVector(positionValues.get(frameSlot), position[frameSlot]);
                }
            }
            return new BoneTrack(times, rotation, position);
        }

        public float[] sampleRotation(float time) {
            return sample(this.rotation, time);
        }

        public float[] samplePosition(float time) {
            if (this.position == null) {
                return new float[] {0.0F, 0.0F, 0.0F};
            }
            return sample(this.position, time);
        }

        public float[] rotationNear(float time) {
            return copy(this.rotation[nearest(time)]);
        }

        public float[] positionNear(float time) {
            if (this.position == null) {
                return new float[] {0.0F, 0.0F, 0.0F};
            }
            return copy(this.position[nearest(time)]);
        }

        private int nearest(float time) {
            int nearest = 0;
            float best = Float.MAX_VALUE;
            for (int frameSlot = 0; frameSlot < this.times.length; frameSlot++) {
                float gap = Math.abs(this.times[frameSlot] - time);
                if (gap < best) {
                    best = gap;
                    nearest = frameSlot;
                }
            }
            return nearest;
        }

        private float[] sample(float[][] samples, float time) {
            float sampleTime = Float.isFinite(time) ? time : 0.0F;
            if (sampleTime <= this.times[0]) {
                return copy(samples[0]);
            }
            int last = this.times.length - 1;
            if (sampleTime >= this.times[last]) {
                return copy(samples[last]);
            }
            int frameSlot = 0;
            while (frameSlot < last && sampleTime > this.times[frameSlot + 1]) {
                frameSlot++;
            }
            float span = this.times[frameSlot + 1] - this.times[frameSlot];
            float weight = span > 0.0F ? (sampleTime - this.times[frameSlot]) / span : 0.0F;
            float[] from = samples[frameSlot];
            float[] toward = samples[frameSlot + 1];
            return new float[] {
                    from[0] + (toward[0] - from[0]) * weight,
                    from[1] + (toward[1] - from[1]) * weight,
                    from[2] + (toward[2] - from[2]) * weight
            };
        }

        private static JsonArray array(JsonObject object, String key) {
            JsonElement value = object.get(key);
            if (value == null || !value.isJsonArray() || value.getAsJsonArray().isEmpty()) {
                throw new IllegalArgumentException(key + " must be a non-empty array");
            }
            return value.getAsJsonArray();
        }

        private static void readVector(JsonElement element, float[] destination) {
            if (element == null || !element.isJsonArray() || element.getAsJsonArray().size() != 3) {
                throw new IllegalArgumentException("skeletal vector must contain three numbers");
            }
            JsonArray values = element.getAsJsonArray();
            for (int axis = 0; axis < 3; axis++) {
                destination[axis] = finite(values.get(axis), "vector");
            }
        }

        private static float finite(JsonElement element, String label) {
            if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException(label + " must be a number");
            }
            float parsed = element.getAsFloat();
            if (!Float.isFinite(parsed)) {
                throw new IllegalArgumentException(label + " must be finite");
            }
            return parsed;
        }

        private static float[] copy(float[] source) {
            return new float[] {source[0], source[1], source[2]};
        }
    }
}
