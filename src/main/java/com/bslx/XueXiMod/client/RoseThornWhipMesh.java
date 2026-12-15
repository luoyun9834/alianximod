package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipInputStream;

/** 读取确认版棘鞭 FX 包。几何、UV、键和插值保持原值。 */
public final class RoseThornWhipMesh {
    public static final ResourceLocation PACKAGE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/rose_thorn_whip/rose_thorn_whip_v1r1.fx.zip");
    public static final ResourceLocation MAIN_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/rose_thorn_whip/rose_thorn_whip_v1r1.png");
    public static final ResourceLocation SHARED_TEXTURE = RoseCaneMesh.TEXTURE;
    public static final ResourceLocation DISTAL_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/rose_thorn_whip/rose_thorn_whip_distal_v1r1.png");
    public static final int MAIN = 0;
    public static final int SHARED = 1;
    public static final int DISTAL = 3;
    public static final float HIDDEN = 0.0001F;
    public static final double CAST_TIME = 0.30d;
    public static final double CONTACT_TIME = 0.70d;
    public static final double HANDOFF_TIME = 1.00d;
    public static final double RETRACT_TIME = 1.30d;
    public static final double CLIP_LENGTH = 1.90d;
    public static final String HIT = "WHIP_01_first_branch";
    public static final String BLOCK = "WHIP_02_block_first";
    public static final String MISS = "WHIP_03_empty_six_blocks";
    public static final double HIT_REACH = 74.0d;
    public static final double BLOCK_REACH = 50.0d;
    public static final double MISS_REACH = 96.0d;
    private static final String HANDOFF = "FX_before_marker_handoff";
    private static RoseThornWhipMesh current;
    private static boolean failed;

    private final Node[] nodes;
    private final Map<String, Clip> clips;
    private final int handoff;

    private RoseThornWhipMesh(Node[] nodes, Map<String, Clip> clips) {
        this.nodes = nodes;
        this.clips = clips;
        this.handoff = index(HANDOFF);
    }

    public static RoseThornWhipMesh current() {
        if (current == null && !failed) {
            try {
                current = load();
            } catch (RuntimeException | IOException exception) {
                failed = true;
                com.mojang.logging.LogUtils.getLogger().error("棘鞭 v1r1 网格无法读取", exception);
            }
        }
        return current;
    }

    public static boolean available() {
        return current() != null;
    }

    public int nodeCount() {
        return this.nodes.length;
    }

    public void apply(String clipName, double second, float[] translation, float[] rotation, float[] scale) {
        for (int index = 0; index < this.nodes.length; index++) {
            int offset = index * 3;
            translation[offset] = 0.0F;
            translation[offset + 1] = 0.0F;
            translation[offset + 2] = 0.0F;
            rotation[offset] = 0.0F;
            rotation[offset + 1] = 0.0F;
            rotation[offset + 2] = 0.0F;
            scale[offset] = 1.0F;
            scale[offset + 1] = 1.0F;
            scale[offset + 2] = 1.0F;
        }
        Clip clip = this.clips.get(clipName);
        if (clip == null) {
            return;
        }
        for (Channel channel : clip.channels) {
            float[] value = sample(channel, second);
            int offset = channel.node * 3;
            if ("position".equals(channel.path)) {
                System.arraycopy(value, 0, translation, offset, 3);
            } else if ("rotation".equals(channel.path)) {
                System.arraycopy(value, 0, rotation, offset, 3);
            } else if ("scale".equals(channel.path)) {
                System.arraycopy(value, 0, scale, offset, 3);
            }
        }
    }

    public void hideHandoff(float[] scale) {
        if (this.handoff < 0) {
            return;
        }
        int offset = this.handoff * 3;
        scale[offset] = HIDDEN;
        scale[offset + 1] = HIDDEN;
        scale[offset + 2] = HIDDEN;
    }

    public void draw(PoseStack pose, VertexConsumer[] consumers, int[] lights, float[] translation,
                     float[] rotation, float[] scale) {
        draw(pose, consumers, lights, translation, rotation, scale, 0, true);
    }

    public void drawMaterial(PoseStack pose, VertexConsumer consumer, int light, float[] translation,
                             float[] rotation, float[] scale, int material) {
        drawMaterial(pose, consumer, light, translation, rotation, scale, 0, true, material);
    }

    private void drawMaterial(PoseStack pose, VertexConsumer consumer, int light, float[] translation,
                              float[] rotation, float[] scale, int index, boolean root, int material) {
        if (hidden(index, scale) || consumer == null) {
            return;
        }
        pose.pushPose();
        int offset = index * 3;
        if (!root) {
            pose.translate(translation[offset] / 16.0F, translation[offset + 1] / 16.0F,
                    translation[offset + 2] / 16.0F);
        }
        pose.mulPose(new Quaternionf().rotateZYX(
                (float) Math.toRadians(rotation[offset + 2]),
                (float) Math.toRadians(rotation[offset + 1]),
                (float) Math.toRadians(rotation[offset])));
        pose.scale(scale[offset], scale[offset + 1], scale[offset + 2]);
        drawMaterialNode(pose, consumer, light, index, material);
        for (int child : this.nodes[index].children) {
            drawMaterial(pose, consumer, light, translation, rotation, scale, child, false, material);
        }
        pose.popPose();
    }

    private void draw(PoseStack pose, VertexConsumer[] consumers, int[] lights, float[] translation,
                      float[] rotation, float[] scale, int index, boolean root) {
        if (hidden(index, scale)) {
            return;
        }
        pose.pushPose();
        int offset = index * 3;
        if (!root) {
            pose.translate(translation[offset] / 16.0F, translation[offset + 1] / 16.0F,
                    translation[offset + 2] / 16.0F);
        }
        pose.mulPose(new Quaternionf().rotateZYX(
                (float) Math.toRadians(rotation[offset + 2]),
                (float) Math.toRadians(rotation[offset + 1]),
                (float) Math.toRadians(rotation[offset])));
        pose.scale(scale[offset], scale[offset + 1], scale[offset + 2]);
        drawNode(pose, consumers, lights, index);
        for (int child : this.nodes[index].children) {
            draw(pose, consumers, lights, translation, rotation, scale, child, false);
        }
        pose.popPose();
    }

    private void drawNode(PoseStack pose, VertexConsumer[] consumers, int[] lights, int index) {
        Node node = this.nodes[index];
        if (node.corners.length == 0) {
            return;
        }
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        Vector3f transformed = new Vector3f();
        Vector3f normal = new Vector3f();
        for (Corner corner : node.corners) {
            VertexConsumer consumer = consumers[corner.material];
            int packedLight = lights[corner.material];
            if (consumer == null) {
                continue;
            }
            drawCorner(matrix, normalMatrix, transformed, normal, corner, consumer, packedLight);
        }
    }

    private void drawMaterialNode(PoseStack pose, VertexConsumer consumer, int packedLight,
                                   int index, int material) {
        Node node = this.nodes[index];
        if (node.corners.length == 0 || consumer == null) {
            return;
        }
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        Vector3f transformed = new Vector3f();
        Vector3f normal = new Vector3f();
        for (Corner corner : node.corners) {
            if (corner.material == material) {
                drawCorner(matrix, normalMatrix, transformed, normal, corner, consumer, packedLight);
            }
        }
    }

    private static void drawCorner(Matrix4f matrix, Matrix3f normalMatrix, Vector3f transformed,
                                   Vector3f normal, Corner corner, VertexConsumer consumer, int packedLight) {
        transformed.set(corner.position).mulPosition(matrix);
        normal.set(corner.normal).mul(normalMatrix).normalize();
        consumer.vertex(transformed.x, transformed.y, transformed.z)
                .color(255, 255, 255, 255)
                .uv(corner.u, corner.v)
                .overlayCoords(0)
                .uv2(packedLight)
                .normal(normal.x, normal.y, normal.z)
                .endVertex();
    }

    private static boolean hidden(int index, float[] scale) {
        int offset = index * 3;
        return Math.abs(scale[offset]) <= HIDDEN && Math.abs(scale[offset + 1]) <= HIDDEN
                && Math.abs(scale[offset + 2]) <= HIDDEN;
    }

    private int index(String name) {
        for (int index = 0; index < this.nodes.length; index++) {
            if (name.equals(this.nodes[index].name)) {
                return index;
            }
        }
        return -1;
    }

    private static float[] sample(Channel channel, double second) {
        Key[] keys = channel.keys;
        if (second <= keys[0].time) {
            return keys[0].value;
        }
        if (second >= keys[keys.length - 1].time) {
            return keys[keys.length - 1].value;
        }
        for (int index = 1; index < keys.length; index++) {
            if (second <= keys[index].time) {
                if ("step".equals(keys[index].interpolation)) {
                    return second < keys[index].time ? keys[index - 1].value : keys[index].value;
                }
                double span = keys[index].time - keys[index - 1].time;
                float weight = span <= 1.0E-12d ? 1.0F : (float) ((second - keys[index - 1].time) / span);
                float[] from = keys[index - 1].value;
                float[] to = keys[index].value;
                return new float[] {
                        from[0] + (to[0] - from[0]) * weight,
                        from[1] + (to[1] - from[1]) * weight,
                        from[2] + (to[2] - from[2]) * weight
                };
            }
        }
        return keys[keys.length - 1].value;
    }

    private static RoseThornWhipMesh load() throws IOException {
        Resource resource = Minecraft.getInstance().getResourceManager().getResource(PACKAGE).orElseThrow();
        Map<String, String> entries = new HashMap<>();
        try (InputStream stream = resource.open(); ZipInputStream zip = new ZipInputStream(stream)) {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries.put(entry.getName(), new String(readAll(zip), StandardCharsets.UTF_8));
            }
        }
        JsonObject rig = JsonParser.parseString(entries.get("rig.json")).getAsJsonObject();
        JsonObject triangles = JsonParser.parseString(entries.get("triangles.json")).getAsJsonObject();
        JsonArray animations = JsonParser.parseString(entries.get("animations.json")).getAsJsonArray();
        Map<String, JsonObject> groups = objects(rig.getAsJsonArray("groups"));
        Map<String, JsonObject> meshes = objects(rig.getAsJsonArray("meshes"));
        Map<String, List<String>> children = new HashMap<>();
        for (Map.Entry<String, JsonElement> parent : rig.getAsJsonObject("parents").entrySet()) {
            if (!parent.getValue().isJsonNull()) {
                children.computeIfAbsent(parent.getValue().getAsString(), ignored -> new ArrayList<>())
                        .add(parent.getKey());
            }
        }
        List<Node> nodes = new ArrayList<>();
        Map<String, Integer> indexes = new HashMap<>();
        build(rig.getAsJsonObject("root").get("uuid").getAsString(), groups, meshes, triangles, children,
                nodes, indexes);
        Map<String, Clip> clips = new HashMap<>();
        for (JsonElement element : animations) {
            JsonObject animation = element.getAsJsonObject();
            List<Channel> channels = new ArrayList<>();
            for (Map.Entry<String, JsonElement> animator : animation.getAsJsonObject("animators").entrySet()) {
                Integer node = indexes.get(animator.getKey());
                if (node == null) {
                    continue;
                }
                Map<String, List<Key>> keys = new HashMap<>();
                JsonArray keyframes = animator.getValue().getAsJsonObject().getAsJsonArray("keyframes");
                if (keyframes != null) {
                    for (JsonElement keyElement : keyframes) {
                        JsonObject key = keyElement.getAsJsonObject();
                        JsonObject point = key.getAsJsonArray("data_points").get(0).getAsJsonObject();
                        keys.computeIfAbsent(key.get("channel").getAsString(), ignored -> new ArrayList<>()).add(
                                new Key(key.get("time").getAsDouble(), key.get("interpolation").getAsString(),
                                        new float[] {
                                                Float.parseFloat(point.get("x").getAsString()),
                                                Float.parseFloat(point.get("y").getAsString()),
                                                Float.parseFloat(point.get("z").getAsString())
                                        }));
                    }
                }
                for (Map.Entry<String, List<Key>> channel : keys.entrySet()) {
                    channel.getValue().sort((left, right) -> Double.compare(left.time, right.time));
                    channels.add(new Channel(node, channel.getKey(), channel.getValue().toArray(Key[]::new)));
                }
            }
            clips.put(animation.get("name").getAsString(), new Clip(channels.toArray(Channel[]::new)));
        }
        return new RoseThornWhipMesh(nodes.toArray(Node[]::new), clips);
    }

    private static void build(String uuid, Map<String, JsonObject> groups, Map<String, JsonObject> meshes,
                              JsonObject triangles, Map<String, List<String>> children, List<Node> nodes,
                              Map<String, Integer> indexes) {
        JsonObject source = groups.containsKey(uuid) ? groups.get(uuid) : meshes.get(uuid);
        if (source == null || indexes.containsKey(uuid)) {
            return;
        }
        int index = nodes.size();
        indexes.put(uuid, index);
        nodes.add(null);
        List<Integer> childIndexes = new ArrayList<>();
        for (String child : children.getOrDefault(uuid, List.of())) {
            int before = nodes.size();
            build(child, groups, meshes, triangles, children, nodes, indexes);
            if (nodes.size() > before) {
                childIndexes.add(indexes.get(child));
            }
        }
        int[] childArray = childIndexes.stream().mapToInt(Integer::intValue).toArray();
        Corner[] corners = meshes.containsKey(uuid)
                ? corners(meshes.get(uuid), triangles.getAsJsonArray(uuid)) : new Corner[0];
        nodes.set(index, new Node(source.get("name").getAsString(), childArray, corners));
    }

    private static Corner[] corners(JsonObject mesh, JsonArray exported) {
        JsonObject vertices = mesh.getAsJsonObject("vertices");
        JsonObject faces = mesh.getAsJsonObject("faces");
        List<Corner> corners = new ArrayList<>();
        Map<String, float[]> normals = new HashMap<>();
        for (JsonElement element : exported) {
            JsonArray triangle = element.getAsJsonArray();
            String faceId = triangle.get(0).getAsString();
            JsonObject face = faces.getAsJsonObject(faceId);
            float[] normal = normals.computeIfAbsent(faceId, ignored -> normal(vertices, face));
            int material = face.get("texture").getAsInt();
            JsonObject uvs = face.getAsJsonObject("uv");
            float width = material == SHARED ? 64.0F : 64.0F;
            float height = material == SHARED ? 48.0F : 32.0F;
            for (int corner = 1; corner <= 3; corner++) {
                String vertexId = triangle.get(corner).getAsString();
                JsonArray position = vertices.getAsJsonArray(vertexId);
                JsonArray uv = uvs.getAsJsonArray(vertexId);
                corners.add(new Corner(material, new Vector3f(
                        position.get(0).getAsFloat() / 16.0F,
                        position.get(1).getAsFloat() / 16.0F,
                        position.get(2).getAsFloat() / 16.0F),
                        normal, uv.get(0).getAsFloat() / width, uv.get(1).getAsFloat() / height));
            }
        }
        return corners.toArray(Corner[]::new);
    }

    private static float[] normal(JsonObject vertices, JsonObject face) {
        JsonArray ids = face.getAsJsonArray("vertices");
        Vector3f first = point(vertices, ids.get(0).getAsString());
        Vector3f second = point(vertices, ids.get(1).getAsString());
        Vector3f third = point(vertices, ids.get(2).getAsString());
        Vector3f crossed = second.sub(first, new Vector3f()).cross(third.sub(first, new Vector3f()));
        if (crossed.lengthSquared() <= 1.0E-12F) {
            return new float[] {0.0F, 1.0F, 0.0F};
        }
        crossed.normalize();
        return new float[] {crossed.x, crossed.y, crossed.z};
    }

    private static Vector3f point(JsonObject vertices, String id) {
        JsonArray value = vertices.getAsJsonArray(id);
        return new Vector3f(value.get(0).getAsFloat(), value.get(1).getAsFloat(), value.get(2).getAsFloat());
    }

    private static Map<String, JsonObject> objects(JsonArray array) {
        Map<String, JsonObject> objects = new HashMap<>();
        for (JsonElement element : array) {
            JsonObject object = element.getAsJsonObject();
            objects.put(object.get("uuid").getAsString(), object);
        }
        return objects;
    }

    private static byte[] readAll(InputStream stream) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = stream.read(buffer)) >= 0) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static final class Node {
        private final String name;
        private final int[] children;
        private final Corner[] corners;

        private Node(String name, int[] children, Corner[] corners) {
            this.name = name;
            this.children = children;
            this.corners = corners;
        }
    }

    private record Corner(int material, Vector3f position, float[] normal, float u, float v) {
    }

    private record Clip(Channel[] channels) {
    }

    private record Channel(int node, String path, Key[] keys) {
    }

    private record Key(double time, String interpolation, float[] value) {
    }
}
