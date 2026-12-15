package com.bslx.XueXiMod.client.action.oblique;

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

/**
 * 只读 v5 B 的共同手轨。空挥和命中在导出前已经核对成同一条，运行时不再分两套姿态。
 */
public final class ObliqueSlashFpTrack {
    public static final ResourceLocation PATH = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "actions/oblique_slash_fp_v5b.json");
    public static final String EXPECTED_SOURCE = "EFDF93F0549A2F8E537045C541F8D2FD2D777777180711CC28087F6933DB38E0";
    public static final float LENGTH_SECONDS = 0.55F;
    public static final int ACTION_SAMPLES = 33;
    public static final float UNITS_PER_BLOCK = 16.0F;
    public static final float EYE_Y = 26.0F;
    public static final float TEXEL_UNITS = 0.68F;
    public static final float GRIP_ITEM_X = 3.5F;
    public static final float GRIP_ITEM_Y = 3.5F;
    public static final float GRIP_ITEM_Z = 8.0F;

    private static Track loaded;
    private static boolean failed;

    private ObliqueSlashFpTrack() {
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
                String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                return parse(text);
            }
        } catch (RuntimeException | IOException failure) {
            return null;
        }
    }

    public static Track parse(String text) {
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        if (!"oblique-slash-first-person-v5b".equals(root.get("format").getAsString())
                || !EXPECTED_SOURCE.equals(root.get("sourceSha256").getAsString())
                || !"B550_slash_empty".equals(root.get("animation").getAsString())
                || root.get("lengthSeconds").getAsFloat() != LENGTH_SECONDS
                || root.get("actionSamples").getAsInt() != ACTION_SAMPLES) {
            return null;
        }
        List<Bone> bones = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("bones")) {
            JsonObject source = element.getAsJsonObject();
            String name = source.get("name").getAsString();
            String parent = source.get("parent").isJsonNull() ? null : source.get("parent").getAsString();
            bones.add(new Bone(
                    name,
                    parent,
                    vector(source.getAsJsonArray("localPivot")),
                    rows(source.getAsJsonArray("rotation")),
                    rows(source.getAsJsonArray("position")),
                    rows(source.getAsJsonArray("scale"))));
        }
        List<Part> parts = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("parts")) {
            JsonObject source = element.getAsJsonObject();
            parts.add(new Part(
                    source.get("bone").getAsString(),
                    source.get("texture").getAsString(),
                    source.get("emissive").getAsBoolean(),
                    vertices(source.getAsJsonArray("vertices")),
                    faces(source.getAsJsonArray("faces"))));
        }
        List<HitCard> hitCards = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("hitCards")) {
            JsonObject source = element.getAsJsonObject();
            hitCards.add(new HitCard(
                    source.get("startSeconds").getAsFloat(),
                    source.get("endSeconds").getAsFloat(),
                    source.get("width").getAsFloat(),
                    source.get("height").getAsFloat(),
                    source.get("u0").getAsFloat(),
                    source.get("v0").getAsFloat(),
                    source.get("u1").getAsFloat(),
                    source.get("v1").getAsFloat()));
        }
        if (bones.isEmpty() || parts.isEmpty() || hitCards.size() != 4) {
            return null;
        }
        return new Track(List.copyOf(bones), List.copyOf(parts), List.copyOf(hitCards));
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

    private static float[][] vertices(JsonArray source) {
        float[][] vertices = new float[source.size()][];
        for (int vertexIndex = 0; vertexIndex < source.size(); vertexIndex++) {
            JsonArray vertex = source.get(vertexIndex).getAsJsonArray();
            vertices[vertexIndex] = new float[] {
                    vertex.get(0).getAsFloat(), vertex.get(1).getAsFloat(), vertex.get(2).getAsFloat(),
                    vertex.get(3).getAsFloat(), vertex.get(4).getAsFloat()
            };
        }
        return vertices;
    }

    private static int[][] faces(JsonArray source) {
        int[][] faces = new int[source.size()][];
        for (int faceIndex = 0; faceIndex < source.size(); faceIndex++) {
            JsonArray face = source.get(faceIndex).getAsJsonArray();
            faces[faceIndex] = new int[face.size()];
            for (int cornerIndex = 0; cornerIndex < face.size(); cornerIndex++) {
                faces[faceIndex][cornerIndex] = face.get(cornerIndex).getAsInt();
            }
        }
        return faces;
    }

    public record Track(List<Bone> bones, List<Part> parts, List<HitCard> hitCards) {
        public Bone bone(String name) {
            for (Bone bone : bones) {
                if (bone.name.equals(name)) {
                    return bone;
                }
            }
            return null;
        }
    }

    public record Bone(String name, String parent, float[] localPivot, float[][] rotation, float[][] position,
                       float[][] scale) {
    }

    public record Part(String bone, String texture, boolean emissive, float[][] vertices, int[][] faces) {
    }

    public record HitCard(float startSeconds, float endSeconds, float width, float height,
                          float textureLeft, float textureTop, float textureRight, float textureBottom) {
    }
}
