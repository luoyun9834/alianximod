package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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

/** 曳棘 v2 的本地网格、动作和重定位采样。只读正式 FX 包。 */
public final class RoseThornDrawMesh {
    public static final ResourceLocation PACKAGE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/rose_thorn_draw/rose_thorn_draw_v2.fx.zip");
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/rose_thorn_draw/rose_draw_v2.png");
    public static final float HIDDEN = 0.0001F;
    private static RoseThornDrawMesh current;
    private static boolean failed;
    private final Node[] nodes;
    private final Map<String, Clip> clips;
    private final Map<String, int[]> masks;
    private final Map<String, Stream> streams;

    private RoseThornDrawMesh(Node[] nodes, Map<String, Clip> clips, Map<String, int[]> masks,
                              Map<String, Stream> streams) {
        this.nodes = nodes;
        this.clips = clips;
        this.masks = masks;
        this.streams = streams;
    }

    public static RoseThornDrawMesh current() {
        if (current == null && !failed) {
            try {
                current = load();
            } catch (RuntimeException | IOException failure) {
                failed = true;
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

    public void retarget(String clipName, int tick, float[] translation, float[] rotation, float[] scale,
                         Vector3f actualPick, Vector3f actualFoot, boolean anchorFrame) {
        Stream stream = this.streams.get(clipName);
        if (stream == null || tick < 0 || tick >= stream.frames.length) {
            return;
        }
        Frame frame = stream.frames[tick];
        float eased = stream.pullEase(tick);
        Vector3f referenceFoot = stream.referenceFoot(eased);
        for (int joint = 0; joint < frame.joints.length && joint < stream.jointNodes.length; joint++) {
            int node = stream.jointNodes[joint];
            if (node < 0) {
                continue;
            }
            Point start = moved(frame.points[frame.joints[joint].start], frame, stream, actualPick, actualFoot,
                    referenceFoot, anchorFrame);
            Point end = moved(frame.points[frame.joints[joint].end], frame, stream, actualPick, actualFoot,
                    referenceFoot, anchorFrame);
            Point left = moved(frame.points[frame.joints[joint].left], frame, stream, actualPick, actualFoot,
                    referenceFoot, anchorFrame);
            Point right = moved(frame.points[frame.joints[joint].right], frame, stream, actualPick, actualFoot,
                    referenceFoot, anchorFrame);
            writeJoint(node, start, end, left, right, frame.thickness, translation, rotation, scale);
        }
        for (int leaf = 0; leaf < frame.leaves.length && leaf < stream.leafNodes.length; leaf++) {
            int node = stream.leafNodes[leaf];
            if (node < 0) {
                continue;
            }
            Point position = moved(frame.points[frame.leaves[leaf].point], frame, stream, actualPick, actualFoot,
                    referenceFoot, anchorFrame);
            Point left = moved(frame.points[frame.leaves[leaf].left], frame, stream, actualPick, actualFoot,
                    referenceFoot, anchorFrame);
            Point right = moved(frame.points[frame.leaves[leaf].right], frame, stream, actualPick, actualFoot,
                    referenceFoot, anchorFrame);
            float yaw = yawOf(right.x - left.x, right.z - left.z) + frame.leaves[leaf].extraYaw;
            int offset = node * 3;
            translation[offset] = position.x;
            translation[offset + 1] = position.y;
            translation[offset + 2] = position.z;
            rotation[offset + 1] = yaw;
        }
    }

    public void draw(PoseStack pose, VertexConsumer consumer, int light, float[] translation, float[] rotation,
                     float[] scale, int[] roots) {
        if (consumer == null || roots == null) {
            return;
        }
        for (int root : roots) {
            draw(pose, consumer, light, translation, rotation, scale, root);
        }
    }

    public void draw(PoseStack pose, VertexConsumer consumer, int light, float[] translation, float[] rotation,
                     float[] scale, int root) {
        if (root < 0 || consumer == null || hidden(root, scale)) {
            return;
        }
        pose.pushPose();
        int offset = root * 3;
        pose.translate(translation[offset] / 16.0F, translation[offset + 1] / 16.0F, translation[offset + 2] / 16.0F);
        pose.mulPose(new Quaternionf().rotateZYX(
                (float) Math.toRadians(rotation[offset + 2]),
                (float) Math.toRadians(rotation[offset + 1]),
                (float) Math.toRadians(rotation[offset])));
        pose.scale(scale[offset], scale[offset + 1], scale[offset + 2]);
        drawNode(pose, consumer, light, root);
        for (int child : this.nodes[root].children) {
            draw(pose, consumer, light, translation, rotation, scale, child);
        }
        pose.popPose();
    }

    public int[] mask(String clipName) {
        return this.masks.getOrDefault(clipName, new int[0]);
    }

    public RenderType cutout(MultiBufferSource ignored) {
        return RoseCaneMaterial.of(TEXTURE);
    }

    private void drawNode(PoseStack pose, VertexConsumer consumer, int light, int index) {
        Node node = this.nodes[index];
        if (node.corners.length == 0) {
            return;
        }
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        Vector3f transformed = new Vector3f();
        Vector3f normal = new Vector3f();
        for (Corner corner : node.corners) {
            transformed.set(corner.position).mulPosition(matrix);
            normal.set(corner.normal).mul(normalMatrix).normalize();
            consumer.vertex(transformed.x, transformed.y, transformed.z)
                    .color(255, 255, 255, 255)
                    .uv(corner.u, corner.v)
                    .overlayCoords(0)
                    .uv2(light)
                    .normal(normal.x, normal.y, normal.z)
                    .endVertex();
        }
    }

    private static boolean hidden(int index, float[] scale) {
        int offset = index * 3;
        return Math.abs(scale[offset]) <= HIDDEN && Math.abs(scale[offset + 1]) <= HIDDEN
                && Math.abs(scale[offset + 2]) <= HIDDEN;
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

    private static Point moved(Point source, Frame frame, Stream stream, Vector3f pick, Vector3f foot,
                               Vector3f referenceFoot, boolean anchorFrame) {
        float weight = source.weight;
        float pickX = pick == null ? stream.referencePick.x : pick.x;
        float pickY = pick == null ? stream.referencePick.y : pick.y;
        float pickZ = pick == null ? stream.referencePick.z : pick.z;
        float footX = referenceFoot.x;
        float footY = referenceFoot.y;
        float footZ = referenceFoot.z;
        if (anchorFrame && foot != null) {
            footX = foot.x;
            footY = foot.y;
            footZ = foot.z;
        }
        float deltaPickX = pickX - stream.referencePick.x;
        float deltaPickY = pickY - stream.referencePick.y;
        float deltaPickZ = pickZ - stream.referencePick.z;
        float deltaFootX = footX - referenceFoot.x;
        float deltaFootY = footY - referenceFoot.y;
        float deltaFootZ = footZ - referenceFoot.z;
        return new Point(source.x + weight * deltaPickX + (1.0F - weight) * deltaFootX,
                source.y + weight * deltaPickY + (1.0F - weight) * deltaFootY,
                source.z + weight * deltaPickZ + (1.0F - weight) * deltaFootZ, weight);
    }

    private static void writeJoint(int node, Point start, Point end, Point left, Point right, float thickness,
                                   float[] translation, float[] rotation, float[] scale) {
        float dx = end.x - start.x;
        float dy = end.y - start.y;
        float dz = end.z - start.z;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length <= 0.002F) {
            dx = right.x - left.x;
            dy = right.y - left.y;
            dz = right.z - left.z;
            length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        int offset = node * 3;
        translation[offset] = start.x;
        translation[offset + 1] = start.y;
        translation[offset + 2] = start.z;
        rotation[offset + 1] = yawOf(dx, dz);
        rotation[offset + 2] = elevationOf(dx, dy, dz);
        scale[offset] = Math.max(HIDDEN, length / 4.0F);
        float girth = length > 0.008F ? thickness : HIDDEN;
        scale[offset + 1] = girth;
        scale[offset + 2] = girth;
    }

    private static float yawOf(float dx, float dz) {
        return (float) Math.toDegrees(-Math.atan2(dz, dx));
    }

    private static float elevationOf(float dx, float dy, float dz) {
        return (float) Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
    }

    private static RoseThornDrawMesh load() throws IOException {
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
        JsonObject bindings = JsonParser.parseString(entries.get("bindings.json")).getAsJsonObject();
        JsonObject retarget = JsonParser.parseString(entries.get("retarget.json")).getAsJsonObject();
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
        Map<String, Clip> clips = clips(animations, indexes);
        Map<String, int[]> masks = masks(bindings, indexes);
        Map<String, Stream> streams = streams(retarget, bindings, indexes);
        return new RoseThornDrawMesh(nodes.toArray(Node[]::new), clips, masks, streams);
    }

    private static Map<String, Clip> clips(JsonArray animations, Map<String, Integer> indexes) {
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
        return clips;
    }

    private static Map<String, int[]> masks(JsonObject bindings, Map<String, Integer> indexes) {
        Map<String, int[]> masks = new HashMap<>();
        JsonObject roots = bindings.getAsJsonObject("rootMasks");
        Map<String, int[]> named = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : roots.entrySet()) {
            JsonArray values = entry.getValue().getAsJsonArray();
            int[] nodes = new int[values.size()];
            for (int index = 0; index < values.size(); index++) {
                Integer node = indexes.get(values.get(index).getAsString());
                nodes[index] = node == null ? -1 : node;
            }
            named.put(entry.getKey(), nodes);
        }
        for (Map.Entry<String, JsonElement> entry : bindings.getAsJsonObject("clipMasks").entrySet()) {
            List<Integer> combined = new ArrayList<>();
            for (JsonElement mask : entry.getValue().getAsJsonArray()) {
                for (int node : named.getOrDefault(mask.getAsString(), new int[0])) {
                    if (node >= 0) {
                        combined.add(node);
                    }
                }
            }
            masks.put(entry.getKey(), combined.stream().mapToInt(Integer::intValue).toArray());
        }
        return masks;
    }

    private static Map<String, Stream> streams(JsonObject retarget, JsonObject bindings, Map<String, Integer> indexes) {
        Map<String, Stream> streams = new HashMap<>();
        JsonObject canonical = bindings.getAsJsonObject("canonical");
        float[] ease = pairs(canonical.getAsJsonArray("pullEase"));
        JsonObject shapes = canonical.getAsJsonObject("shapes");
        for (Map.Entry<String, JsonElement> entry : retarget.getAsJsonObject("streams").entrySet()) {
            JsonObject source = entry.getValue().getAsJsonObject();
            String role = source.get("role").getAsString();
            JsonObject shape = shapes.getAsJsonObject(role);
            if (shape == null) {
                continue;
            }
            JsonArray frames = source.getAsJsonArray("frames");
            Frame[] decoded = new Frame[frames.size()];
            for (int index = 0; index < frames.size(); index++) {
                if (frames.get(index).isJsonNull()) {
                    decoded[index] = Frame.empty();
                    continue;
                }
                decoded[index] = Frame.read(frames.get(index).getAsJsonObject());
            }
            streams.put(entry.getKey(), new Stream(vector(source, "referencePickU"), vector(source, "startU"),
                    vector(source, "endU"), ease, nodes(shape, "joints", indexes, role), nodes(shape, "leaves", indexes, role),
                    decoded));
        }
        return streams;
    }

    private static int[] nodes(JsonObject shape, String kind, Map<String, Integer> indexes, String role) {
        int count = "joints".equals(kind) ? shape.get("joints").getAsInt() : shape.getAsJsonArray("leafPathAndYaw").size();
        int[] nodes = new int[count];
        String prefix = "name:" + shape.get("name").getAsString() + "_"
                + ("joints".equals(kind) ? "joint_" : "leaf_");
        for (int index = 0; index < count; index++) {
            nodes[index] = indexOfName(indexes, prefix + String.format("%02d",
                    index + ("joints".equals(kind) ? 1 : 0)));
        }
        return nodes;
    }

    private static int indexOfName(Map<String, Integer> indexes, String name) {
        for (Map.Entry<String, Integer> entry : indexes.entrySet()) {
            if (name.equals(entry.getKey())) {
                return entry.getValue();
            }
        }
        return -1;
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
        indexes.put("name:" + source.get("name").getAsString(), index);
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
        if (exported == null) {
            return new Corner[0];
        }
        JsonObject vertices = mesh.getAsJsonObject("vertices");
        JsonObject faces = mesh.getAsJsonObject("faces");
        List<Corner> corners = new ArrayList<>();
        Map<String, float[]> normals = new HashMap<>();
        for (JsonElement element : exported) {
            JsonArray triangle = element.getAsJsonArray();
            JsonObject face = faces.getAsJsonObject(triangle.get(0).getAsString());
            float[] normal = normals.computeIfAbsent(triangle.get(0).getAsString(), ignored -> normal(vertices, face));
            JsonObject uvs = face.getAsJsonObject("uv");
            for (int corner = 1; corner <= 3; corner++) {
                String vertexId = triangle.get(corner).getAsString();
                JsonArray position = vertices.getAsJsonArray(vertexId);
                JsonArray uv = uvs.getAsJsonArray(vertexId);
                corners.add(new Corner(new Vector3f(position.get(0).getAsFloat() / 16.0F,
                        position.get(1).getAsFloat() / 16.0F, position.get(2).getAsFloat() / 16.0F),
                        normal, uv.get(0).getAsFloat() / 48.0F, uv.get(1).getAsFloat() / 32.0F));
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

    private static Vector3f vector(JsonObject object, String name) {
        JsonArray value = object.getAsJsonArray(name);
        return new Vector3f(value.get(0).getAsFloat(), value.get(1).getAsFloat(), value.get(2).getAsFloat());
    }

    private static float[] pairs(JsonArray values) {
        float[] pairs = new float[values.size() * 2];
        for (int index = 0; index < values.size(); index++) {
            JsonArray pair = values.get(index).getAsJsonArray();
            pairs[index * 2] = pair.get(0).getAsFloat();
            pairs[index * 2 + 1] = pair.get(1).getAsFloat();
        }
        return pairs;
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
        private final int[] children;
        private final Corner[] corners;

        private Node(String ignoredName, int[] children, Corner[] corners) {
            this.children = children;
            this.corners = corners;
        }
    }

    private static final class Corner {
        private final Vector3f position;
        private final float[] normal;
        private final float u;
        private final float v;

        private Corner(Vector3f position, float[] normal, float u, float v) {
            this.position = position;
            this.normal = normal;
            this.u = u;
            this.v = v;
        }
    }

    private static final class Clip {
        private final Channel[] channels;

        private Clip(Channel[] channels) {
            this.channels = channels;
        }
    }

    private static final class Channel {
        private final int node;
        private final String path;
        private final Key[] keys;

        private Channel(int node, String path, Key[] keys) {
            this.node = node;
            this.path = path;
            this.keys = keys;
        }
    }

    private static final class Key {
        private final double time;
        private final String interpolation;
        private final float[] value;

        private Key(double time, String interpolation, float[] value) {
            this.time = time;
            this.interpolation = interpolation;
            this.value = value;
        }
    }

    private static final class Stream {
        private final Vector3f referencePick;
        private final Vector3f start;
        private final Vector3f end;
        private final float[] ease;
        private final int[] jointNodes;
        private final int[] leafNodes;
        private final Frame[] frames;

        private Stream(Vector3f referencePick, Vector3f start, Vector3f end, float[] ease, int[] jointNodes,
                       int[] leafNodes, Frame[] frames) {
            this.referencePick = referencePick;
            this.start = start;
            this.end = end;
            this.ease = ease;
            this.jointNodes = jointNodes;
            this.leafNodes = leafNodes;
            this.frames = frames;
        }

        private float pullEase(int tick) {
            if (this.ease.length == 0) {
                return 1.0F;
            }
            if (tick <= this.ease[0]) {
                return this.ease[1];
            }
            for (int index = 2; index < this.ease.length; index += 2) {
                if (tick <= this.ease[index]) {
                    float span = this.ease[index] - this.ease[index - 2];
                    float weight = span <= 1.0E-6F ? 1.0F : (tick - this.ease[index - 2]) / span;
                    return this.ease[index - 1] + (this.ease[index + 1] - this.ease[index - 1]) * weight;
                }
            }
            return this.ease[this.ease.length - 1];
        }

        private Vector3f referenceFoot(float eased) {
            return new Vector3f(this.start.x + (this.end.x - this.start.x) * eased,
                    this.start.y + (this.end.y - this.start.y) * eased,
                    this.start.z + (this.end.z - this.start.z) * eased);
        }
    }

    private static final class Frame {
        private final Point[] points;
        private final Joint[] joints;
        private final Leaf[] leaves;
        private final float thickness;

        private Frame(Point[] points, Joint[] joints, Leaf[] leaves, float thickness) {
            this.points = points;
            this.joints = joints;
            this.leaves = leaves;
            this.thickness = thickness;
        }

        private static Frame empty() {
            return new Frame(new Point[0], new Joint[0], new Leaf[0], HIDDEN);
        }

        private static Frame read(JsonObject object) {
            JsonArray points = object.getAsJsonArray("points");
            Point[] decoded = new Point[points.size()];
            for (int index = 0; index < points.size(); index++) {
                JsonArray point = points.get(index).getAsJsonArray();
                decoded[index] = new Point(point.get(0).getAsFloat(), point.get(1).getAsFloat(),
                        point.get(2).getAsFloat(), point.get(3).getAsFloat());
            }
            JsonArray joints = object.getAsJsonArray("joints");
            Joint[] decodedJoints = new Joint[joints.size()];
            for (int index = 0; index < joints.size(); index++) {
                JsonArray joint = joints.get(index).getAsJsonArray();
                decodedJoints[index] = new Joint(joint.get(1).getAsInt(), joint.get(2).getAsInt(),
                        joint.get(3).getAsInt(), joint.get(4).getAsInt());
            }
            JsonArray leaves = object.getAsJsonArray("leaves");
            Leaf[] decodedLeaves = new Leaf[leaves.size()];
            for (int index = 0; index < leaves.size(); index++) {
                JsonArray leaf = leaves.get(index).getAsJsonArray();
                decodedLeaves[index] = new Leaf(leaf.get(1).getAsInt(), leaf.get(2).getAsInt(),
                        leaf.get(3).getAsInt(), leaf.get(4).getAsFloat());
            }
            return new Frame(decoded, decodedJoints, decodedLeaves, object.get("thickness").getAsFloat());
        }
    }

    private static final class Point {
        private final float x;
        private final float y;
        private final float z;
        private final float weight;

        private Point(float x, float y, float z, float weight) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.weight = weight;
        }
    }

    private record Joint(int start, int end, int left, int right) {
    }

    private record Leaf(int point, int left, int right, float extraYaw) {
    }
}
