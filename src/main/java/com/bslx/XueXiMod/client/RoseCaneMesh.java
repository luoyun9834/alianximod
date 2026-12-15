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
import org.joml.Vector3f;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 读取确认版缠枝 GLB。动作只取列出的增量通道，几何保持原三角形。 */
public final class RoseCaneMesh {
    public static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/vine_mark/rose_cane_v1.glb");
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/vine_mark/rose_cane_v1.png");
    public static final float HIDDEN = 0.0001F;
    private static RoseCaneMesh current;
    private static boolean failed;

    private final Node[] nodes;
    private final Map<String, Clip> clips;
    private final int target;
    private final int ground;
    private final int rightArm;
    private final int leftArm;
    private final int[] litter;
    private final int[] sharedSegment;

    private RoseCaneMesh(Node[] nodes, Map<String, Clip> clips) {
        this.nodes = nodes;
        this.clips = clips;
        this.target = index("FX_target_local");
        this.ground = index("FX_ground_world_origin");
        this.rightArm = index("target_arm_right");
        this.leftArm = index("target_arm_left");
        this.litter = new int[] {index("FX_litter_A_fork"), index("FX_litter_B_crook"), index("FX_litter_C_hip")};
        this.sharedSegment = new int[] {
                index("FX_A_hip_loop_06"), index("FX_B_sleeve_mark_06"), index("FX_C_bud_cane_06")
        };
    }

    public static RoseCaneMesh current() {
        if (current == null && !failed) {
            try {
                current = load();
            } catch (RuntimeException | IOException exception) {
                failed = true;
                com.mojang.logging.LogUtils.getLogger().error("缠枝 v1 网格无法读取", exception);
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

    public int targetRoot() {
        return this.target;
    }

    public int groundRoot() {
        return this.ground;
    }

    public int rightArm() {
        return this.rightArm;
    }

    public int leftArm() {
        return this.leftArm;
    }

    public int litter(int slot) {
        return slot >= 0 && slot < this.litter.length ? this.litter[slot] : -1;
    }

    /** 棘鞭第 1、2、3 枝实际接管的对应段。序号从 1 计。 */
    public int sharedSegment(int addedBranch) {
        int slot = addedBranch - 1;
        return slot >= 0 && slot < this.sharedSegment.length ? this.sharedSegment[slot] : -1;
    }

    public boolean under(int ancestor, int node) {
        while (node >= 0) {
            if (node == ancestor) {
                return true;
            }
            node = this.nodes[node].parent;
        }
        return false;
    }

    public void base(float[] translation, float[] rotation, float[] scale) {
        for (int index = 0; index < this.nodes.length; index++) {
            Node node = this.nodes[index];
            System.arraycopy(node.translation, 0, translation, index * 3, 3);
            rotation[index * 3] = 0.0F;
            rotation[index * 3 + 1] = 0.0F;
            rotation[index * 3 + 2] = 0.0F;
            System.arraycopy(node.scale, 0, scale, index * 3, 3);
        }
    }

    public void apply(String clipName, float tick, float[] translation, float[] rotation, float[] scale) {
        Clip clip = this.clips.get(clipName);
        if (clip == null) {
            return;
        }
        for (Channel channel : clip.channels) {
            float[] value = sample(channel.keys, tick);
            int offset = channel.node * 3;
            if ("translation".equals(channel.path)) {
                float[] rest = this.nodes[channel.node].localRest;
                translation[offset] = (rest[0] + value[0]) / 16.0F;
                translation[offset + 1] = (rest[1] + value[1]) / 16.0F;
                translation[offset + 2] = (rest[2] + value[2]) / 16.0F;
            } else if ("rotation".equals(channel.path)) {
                System.arraycopy(value, 0, rotation, offset, 3);
            } else if ("scale".equals(channel.path)) {
                System.arraycopy(value, 0, scale, offset, 3);
            }
        }
    }

    public void draw(PoseStack pose, VertexConsumer consumer, int packedLight, float[] translation,
                     float[] rotation, float[] scale, int root, boolean preserveRoot) {
        if (root < 0) {
            return;
        }
        pose.pushPose();
        transform(pose, root, translation, rotation, scale, preserveRoot);
        drawChildren(pose, consumer, packedLight, translation, rotation, scale, root);
        pose.popPose();
    }

    public void drawDetached(PoseStack pose, VertexConsumer consumer, int packedLight, float[] translation,
                             float[] rotation, float[] scale, int node) {
        if (node < 0 || hidden(node, scale)) {
            return;
        }
        pose.pushPose();
        transform(pose, node, translation, rotation, scale, false);
        drawNode(pose, consumer, packedLight, node);
        drawChildren(pose, consumer, packedLight, translation, rotation, scale, node);
        pose.popPose();
    }

    private void drawChildren(PoseStack pose, VertexConsumer consumer, int packedLight, float[] translation,
                              float[] rotation, float[] scale, int parent) {
        for (int child : this.nodes[parent].children) {
            if (hidden(child, scale)) {
                continue;
            }
            pose.pushPose();
            transform(pose, child, translation, rotation, scale, false);
            drawNode(pose, consumer, packedLight, child);
            drawChildren(pose, consumer, packedLight, translation, rotation, scale, child);
            pose.popPose();
        }
    }

    private void drawNode(PoseStack pose, VertexConsumer consumer, int packedLight, int index) {
        Node node = this.nodes[index];
        if (node.positions == null) {
            return;
        }
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        Vector3f transformed = new Vector3f();
        Vector3f normal = new Vector3f();
        for (int triangle = 0; triangle + 2 < node.indices.length; triangle += 3) {
            for (int corner = 0; corner < 3; corner++) {
                int vertex = node.indices[triangle + corner];
                transformed.set(node.positions[vertex * 3], node.positions[vertex * 3 + 1],
                        node.positions[vertex * 3 + 2]).mulPosition(matrix);
                normal.set(node.normals[vertex * 3], node.normals[vertex * 3 + 1],
                        node.normals[vertex * 3 + 2]).mul(normalMatrix).normalize();
                consumer.vertex(transformed.x, transformed.y, transformed.z)
                        .color(255, 255, 255, 255)
                        .uv(node.uvs[vertex * 2], node.uvs[vertex * 2 + 1])
                        .overlayCoords(0)
                        .uv2(packedLight)
                        .normal(normal.x, normal.y, normal.z)
                        .endVertex();
            }
        }
    }

    private static void transform(PoseStack pose, int index, float[] translation, float[] rotation, float[] scale,
                                  boolean preserveRoot) {
        int offset = index * 3;
        if (!preserveRoot) {
            pose.translate(translation[offset], translation[offset + 1], translation[offset + 2]);
        }
        pose.mulPose(new org.joml.Quaternionf().rotateZYX(
                (float) Math.toRadians(rotation[offset + 2]),
                (float) Math.toRadians(rotation[offset + 1]),
                (float) Math.toRadians(rotation[offset])));
        pose.scale(scale[offset], scale[offset + 1], scale[offset + 2]);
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

    private static float[] sample(float[][] keys, float tick) {
        if (tick <= keys[0][0]) {
            return new float[] {keys[0][1], keys[0][2], keys[0][3]};
        }
        for (int index = 1; index < keys.length; index++) {
            if (tick <= keys[index][0]) {
                float span = keys[index][0] - keys[index - 1][0];
                float weight = span <= 1.0E-6F ? 1.0F : (tick - keys[index - 1][0]) / span;
                return new float[] {
                        lerp(keys[index - 1][1], keys[index][1], weight),
                        lerp(keys[index - 1][2], keys[index][2], weight),
                        lerp(keys[index - 1][3], keys[index][3], weight)
                };
            }
        }
        float[] last = keys[keys.length - 1];
        return new float[] {last[1], last[2], last[3]};
    }

    private static float lerp(float from, float to, float weight) {
        return from + (to - from) * weight;
    }

    private static RoseCaneMesh load() throws IOException {
        Resource resource = Minecraft.getInstance().getResourceManager().getResource(MODEL).orElseThrow();
        byte[] bytes;
        try (InputStream stream = resource.open()) {
            bytes = readAll(stream);
        }
        ByteBuffer file = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if (file.getInt() != 0x46546c67) {
            throw new IOException("缠枝 GLB 头不匹配");
        }
        file.getInt();
        file.getInt();
        int jsonLength = file.getInt();
        file.getInt();
        byte[] jsonBytes = new byte[jsonLength];
        file.get(jsonBytes);
        int binaryLength = file.getInt();
        file.getInt();
        byte[] binary = new byte[binaryLength];
        file.get(binary);
        JsonObject root = JsonParser.parseString(new String(jsonBytes, StandardCharsets.UTF_8)).getAsJsonObject();
        ByteBuffer data = ByteBuffer.wrap(binary).order(ByteOrder.LITTLE_ENDIAN);
        JsonArray nodeArray = root.getAsJsonArray("nodes");
        Node[] nodes = new Node[nodeArray.size()];
        for (int index = 0; index < nodes.length; index++) {
            nodes[index] = node(nodeArray.get(index).getAsJsonObject(), root, data);
            nodes[index].parent = -1;
        }
        for (int index = 0; index < nodes.length; index++) {
            for (int child : nodes[index].children) {
                nodes[child].parent = index;
            }
        }
        Map<String, Clip> clips = new HashMap<>();
        for (JsonElement element : root.getAsJsonArray("animations")) {
            JsonObject animation = element.getAsJsonObject();
            List<Channel> channels = new ArrayList<>();
            for (JsonElement channelElement : animation.getAsJsonArray("channels")) {
                JsonObject channel = channelElement.getAsJsonObject();
                JsonArray keys = channel.getAsJsonObject("extras").getAsJsonArray("deltaKeys");
                float[][] values = new float[keys.size()][4];
                for (int key = 0; key < keys.size(); key++) {
                    JsonArray row = keys.get(key).getAsJsonArray();
                    for (int column = 0; column < 4; column++) {
                        values[key][column] = row.get(column).getAsFloat();
                    }
                }
                JsonObject target = channel.getAsJsonObject("target");
                channels.add(new Channel(target.get("node").getAsInt(), target.get("path").getAsString(), values));
            }
            clips.put(animation.get("name").getAsString(), new Clip(channels.toArray(Channel[]::new)));
        }
        return new RoseCaneMesh(nodes, clips);
    }

    private static Node node(JsonObject json, JsonObject root, ByteBuffer data) {
        JsonArray childrenJson = json.getAsJsonArray("children");
        int[] children = new int[childrenJson == null ? 0 : childrenJson.size()];
        for (int index = 0; index < children.length; index++) {
            children[index] = childrenJson.get(index).getAsInt();
        }
        JsonObject extras = json.getAsJsonObject("extras");
        float[] rest = vector(extras, "localRestU");
        float[] translation = json.has("translation") ? vector(json, "translation")
                : new float[] {rest[0] / 16.0F, rest[1] / 16.0F, rest[2] / 16.0F};
        float[] scale = json.has("scale") ? vector(json, "scale") : new float[] {1.0F, 1.0F, 1.0F};
        Node node = new Node(json.get("name").getAsString(), children, rest, translation, scale);
        if (json.has("mesh")) {
            JsonObject primitive = root.getAsJsonArray("meshes").get(json.get("mesh").getAsInt()).getAsJsonObject()
                    .getAsJsonArray("primitives").get(0).getAsJsonObject();
            JsonObject attributes = primitive.getAsJsonObject("attributes");
            node.positions = floats(root, data, attributes.get("POSITION").getAsInt(), 3);
            node.normals = floats(root, data, attributes.get("NORMAL").getAsInt(), 3);
            node.uvs = floats(root, data, attributes.get("TEXCOORD_0").getAsInt(), 2);
            node.indices = shorts(root, data, primitive.get("indices").getAsInt());
        }
        return node;
    }

    private static float[] vector(JsonObject object, String name) {
        JsonArray array = object.getAsJsonArray(name);
        return new float[] {array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()};
    }

    private static float[] floats(JsonObject root, ByteBuffer data, int accessorIndex, int components) {
        JsonObject accessor = root.getAsJsonArray("accessors").get(accessorIndex).getAsJsonObject();
        JsonObject view = root.getAsJsonArray("bufferViews").get(accessor.get("bufferView").getAsInt()).getAsJsonObject();
        int offset = view.get("byteOffset").getAsInt() + (accessor.has("byteOffset") ? accessor.get("byteOffset").getAsInt() : 0);
        int stride = view.has("byteStride") ? view.get("byteStride").getAsInt() : components * 4;
        int count = accessor.get("count").getAsInt();
        float[] values = new float[count * components];
        for (int index = 0; index < count; index++) {
            int position = offset + index * stride;
            for (int component = 0; component < components; component++) {
                values[index * components + component] = data.getFloat(position + component * 4);
            }
        }
        return values;
    }

    private static int[] shorts(JsonObject root, ByteBuffer data, int accessorIndex) {
        JsonObject accessor = root.getAsJsonArray("accessors").get(accessorIndex).getAsJsonObject();
        JsonObject view = root.getAsJsonArray("bufferViews").get(accessor.get("bufferView").getAsInt()).getAsJsonObject();
        int offset = view.get("byteOffset").getAsInt();
        int count = accessor.get("count").getAsInt();
        int[] values = new int[count];
        for (int index = 0; index < count; index++) {
            values[index] = Short.toUnsignedInt(data.getShort(offset + index * 2));
        }
        return values;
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
        private final float[] localRest;
        private final float[] translation;
        private final float[] scale;
        private int parent;
        private float[] positions;
        private float[] normals;
        private float[] uvs;
        private int[] indices;

        private Node(String name, int[] children, float[] localRest, float[] translation, float[] scale) {
            this.name = name;
            this.children = children;
            this.localRest = localRest;
            this.translation = translation;
            this.scale = scale;
        }
    }

    private record Clip(Channel[] channels) {
    }

    private record Channel(int node, String path, float[][] keys) {
    }
}
