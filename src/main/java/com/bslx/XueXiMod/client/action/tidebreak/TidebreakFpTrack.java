package com.bslx.XueXiMod.client.action.tidebreak;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.bslx.XueXiMod.XueXiMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/** 断潮 v13 第一人称手轨。只读确认工程的 FP_vanilla_recovery，不把全身轨叠进来。 */
public final class TidebreakFpTrack {
    public static final ResourceLocation PATH = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "actions/water_yielding_ribbon_fp_v13.json");
    public static final String FORMAT = "water-yielding-ribbon-first-person-v13";
    public static final String EXPECTED_SOURCE =
            "8254296232e295be2771b72f84f0fdd617d61b4c6f4c705f0c455af5ea285b95";
    public static final String EXPECTED_TEXTURE =
            "0c4b4ff1507ab41c59da4fcc6bc77cdd7805aa781dd00718ca1a1c9ea780a1b6";
    public static final String ANIMATION = "FP_vanilla_recovery";
    public static final float LENGTH_SECONDS = 1.6F;
    public static final float RELEASE_SECONDS = 1.5F;
    public static final float EYE_X = -2.1F;
    public static final float EYE_Y = 25.92F;
    public static final float EYE_Z = -29.4F;
    public static final float PITCH_DEGREES = 13.0F;

    private static Track loaded;
    private static boolean failed;

    private TidebreakFpTrack() {
    }

    public static Track track() {
        if (loaded == null && !failed) {
            loaded = read();
            failed = loaded == null;
        }
        return loaded;
    }

    public static void reload(ResourceManager manager) {
        loaded = read(manager);
        failed = loaded == null;
    }

    public static void installForChecks(Track track) {
        loaded = track;
        failed = track == null;
    }

    private static Track read() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getResourceManager() == null) {
            return null;
        }
        return read(minecraft.getResourceManager());
    }

    private static Track read(ResourceManager manager) {
        if (manager == null) {
            return null;
        }
        try {
            Resource resource = manager.getResource(PATH).orElse(null);
            if (resource == null) {
                return null;
            }
            try (InputStream input = resource.open()) {
                return parse(new String(input.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (RuntimeException | IOException failure) {
            return null;
        }
    }

    public static Track parse(String text) {
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        if (!FORMAT.equals(string(root, "format"))
                || !EXPECTED_SOURCE.equals(string(root, "sourceSha256"))
                || !EXPECTED_TEXTURE.equals(string(root, "textureSha256"))
                || !ANIMATION.equals(string(root, "animation"))
                || number(root, "lengthSeconds") != LENGTH_SECONDS
                || number(root, "releaseSeconds") != RELEASE_SECONDS
                || number(root, "unitsPerBlock") != 16.0F) {
            return null;
        }
        JsonArray eye = root.getAsJsonArray("eye");
        if (eye == null || eye.size() != 3
                || eye.get(0).getAsFloat() != EYE_X
                || eye.get(1).getAsFloat() != EYE_Y
                || eye.get(2).getAsFloat() != EYE_Z
                || number(root, "pitchDegrees") != PITCH_DEGREES) {
            return null;
        }
        List<Bone> bones = new ArrayList<>();
        for (JsonElement element : array(root, "bones")) {
            JsonObject source = element.getAsJsonObject();
            String parent = source.get("parent").isJsonNull() ? null : source.get("parent").getAsString();
            bones.add(new Bone(
                    source.get("name").getAsString(),
                    parent,
                    vector(source.getAsJsonArray("pivot")),
                    rows(source.getAsJsonArray("rotation")),
                    rows(source.getAsJsonArray("position")),
                    rows(source.getAsJsonArray("scale"))));
        }
        List<Part> parts = new ArrayList<>();
        for (JsonElement element : array(root, "parts")) {
            JsonObject source = element.getAsJsonObject();
            parts.add(new Part(
                    source.get("bone").getAsString(),
                    source.get("texture").getAsString(),
                    faces(source.getAsJsonArray("faces"))));
        }
        if (bone(bones, "right_arm") == null || bone(bones, "left_arm") == null
                || bone(bones, "ITEM_arm_end") == null || parts.size() != 4) {
            return null;
        }
        return new Track(List.copyOf(bones), List.copyOf(parts));
    }

    private static JsonArray array(JsonObject root, String name) {
        JsonElement element = root.get(name);
        return element == null || !element.isJsonArray() ? new JsonArray() : element.getAsJsonArray();
    }

    private static String string(JsonObject root, String name) {
        JsonElement element = root.get(name);
        return element == null || !element.isJsonPrimitive() ? "" : element.getAsString();
    }

    private static float number(JsonObject root, String name) {
        JsonElement element = root.get(name);
        return element == null || !element.isJsonPrimitive() ? Float.NaN : element.getAsFloat();
    }

    private static Bone bone(List<Bone> bones, String name) {
        for (Bone bone : bones) {
            if (bone.name.equals(name)) {
                return bone;
            }
        }
        return null;
    }

    private static float[] vector(JsonArray source) {
        return new float[] {source.get(0).getAsFloat(), source.get(1).getAsFloat(), source.get(2).getAsFloat()};
    }

    private static float[][] rows(JsonArray source) {
        float[][] rows = new float[source.size()][];
        for (int rowIndex = 0; rowIndex < source.size(); rowIndex++) {
            JsonArray row = source.get(rowIndex).getAsJsonArray();
            rows[rowIndex] = new float[] {
                    row.get(0).getAsFloat(), row.get(1).getAsFloat(),
                    row.get(2).getAsFloat(), row.get(3).getAsFloat()
            };
        }
        return rows;
    }

    private static Face[] faces(JsonArray source) {
        Face[] faces = new Face[source.size()];
        for (int faceIndex = 0; faceIndex < source.size(); faceIndex++) {
            JsonObject face = source.get(faceIndex).getAsJsonObject();
            JsonArray corners = face.getAsJsonArray("corners");
            float[][] values = new float[corners.size()][];
            for (int cornerIndex = 0; cornerIndex < corners.size(); cornerIndex++) {
                JsonArray corner = corners.get(cornerIndex).getAsJsonArray();
                values[cornerIndex] = new float[] {
                        corner.get(0).getAsFloat(), corner.get(1).getAsFloat(), corner.get(2).getAsFloat(),
                        corner.get(3).getAsFloat(), corner.get(4).getAsFloat()
                };
            }
            faces[faceIndex] = new Face(vector(face.getAsJsonArray("normal")), values);
        }
        return faces;
    }

    public record Track(List<Bone> bones, List<Part> parts) {
        public Bone bone(String name) {
            for (Bone bone : bones) {
                if (bone.name.equals(name)) {
                    return bone;
                }
            }
            return null;
        }
    }

    public record Bone(String name, String parent, float[] pivot, float[][] rotation, float[][] position,
                       float[][] scale) {
    }

    public record Part(String bone, String texture, Face[] faces) {
    }

    public record Face(float[] normal, float[][] corners) {
    }
}
