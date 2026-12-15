package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.XueXiMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * v3r2 基包上的 v4r1 增量。只在已经去重的第四击绘制六把短刀，
 * 并给仍附着的花瓣提供参考枝局部偏移。不读 v4 增量，也不替换基包。
 */
public final class PeachZhuozhuoBloomDelta {
    public static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/peach_zhuozhuo/peach_zhuozhuo_v4r1_bloom_delta.fx.zip");
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/peach_zhuozhuo/cuifeng.png");
    private static final String DELTA_SHA = "88DE47CB8A1D8B6631C2550A7D3E4E51242A96B1B5EE2540A13F725FCEF3EA5B";
    private static final String TEXTURE_SHA = "3C01314E8DF1154BD16A60C03CAA57BD2E59CEDC84D40DCED884A12B64A37B85";
    private static final String BASE_SHA = "FA89F44B98832F9346A02DAB9A774F93191B11B02C5C3EB9E032901BC067CAB9";
    private static final float NEAR_FACTOR = 0.84F;
    private static final float NEAR_REFERENCE_BLOCKS = 0.548F;
    private static final float[] ZERO = {0.0F, 0.0F, 0.0F};
    private static final Logger LOGGER = LogUtils.getLogger();

    private static Loaded loaded;
    private static ResourceManager loadedManager;
    private static ResourceManager failedManager;
    private static String failedReason = "";

    private PeachZhuozhuoBloomDelta() {
    }

    public static void invalidate() {
        loaded = null;
        loadedManager = null;
        failedManager = null;
        failedReason = "";
    }

    public static String failureReason() {
        return failedReason;
    }

    /** 附着期的参考枝局部位移，单位格。缺资源或缺槽时为零，不改基轨。 */
    public static float[] offset(String letter, int flowerSlot, float seconds) {
        Loaded current = current();
        if (current == null || letter == null) {
            return ZERO.clone();
        }
        PetalOffset offset = current.offsets.get(letter + "/" + flowerSlot);
        return offset == null ? ZERO.clone() : offset.sample(seconds);
    }

    /** 离萼当下冻结的非零偏移。飞行只加这一次，不随后续帧回到零。 */
    public static float[] releaseDelta(String letter, int flowerSlot) {
        Loaded current = current();
        if (current == null || letter == null) {
            return ZERO.clone();
        }
        PetalOffset offset = current.offsets.get(letter + "/" + flowerSlot);
        return offset == null ? ZERO.clone() : offset.releaseDelta.clone();
    }

    /**
     * 世界阶段绘制已成立第四击的入锋和返锋。
     * 第三击闭苞不要调用；没有花托的枝不画。
     */
    public static void draw(PoseStack pose, MultiBufferSource buffers, Vec3 camera, String[] pointIds,
                            float[][] sockets, float seconds) {
        Loaded current = current();
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft == null ? null : minecraft.level;
        if (current == null || pack == null || level == null || pose == null || buffers == null || camera == null
                || pointIds == null || sockets == null) {
            return;
        }
        VertexConsumer consumer = buffers.getBuffer(PeachZhuozhuoMaterial.cached(TEXTURE));
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        int branches = Math.min(3, Math.min(pointIds.length, sockets.length));
        for (int slot = 0; slot < branches; slot++) {
            if (pointIds[slot] == null || sockets[slot] == null || sockets[slot].length < 12) {
                continue;
            }
            float[] correction = PeachZhuozhuoPetals.rotationOf(
                    PeachZhuozhuoPetals.calyxCorrection(pack, pack.point(pointIds[slot]), slot));
            if (correction == null || correction.length < 12) {
                continue;
            }
            float shorten = shorten(sockets, slot);
            int light = LevelRenderer.getLightColor(level,
                    BlockPos.containing(sockets[slot][3], sockets[slot][7], sockets[slot][11]));
            String letter = letter(slot);
            for (Blade blade : current.blades) {
                if (!letter.equals(blade.letter) || seconds < blade.begin || seconds >= blade.end) {
                    continue;
                }
                drawBlade(pose, consumer, light, blade, current.meshes.get(blade.meshId), sockets[slot], correction,
                        seconds, shorten);
            }
        }
        pose.popPose();
    }

    private static Loaded current() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return null;
        }
        ResourceManager manager = minecraft.getResourceManager();
        if (loaded != null && loadedManager == manager) {
            return loaded;
        }
        if (failedManager == manager) {
            return null;
        }
        try {
            loaded = read(manager);
            loadedManager = manager;
            failedManager = null;
            failedReason = "";
            return loaded;
        } catch (RuntimeException | IOException failure) {
            loaded = null;
            loadedManager = null;
            failedManager = manager;
            failedReason = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
            LOGGER.warn("Peach v4r1 delta unavailable: {}", failedReason);
            return null;
        }
    }

    private static Loaded read(ResourceManager manager) throws IOException {
        byte[] base = bytes(manager, PeachZhuozhuoPackage.LOCATION);
        byte[] delta = bytes(manager, LOCATION);
        byte[] texture = bytes(manager, TEXTURE);
        if (!sha256(base).equals(BASE_SHA) || !sha256(delta).equals(DELTA_SHA) || !sha256(texture).equals(TEXTURE_SHA)) {
            throw new IOException("confirmed hash mismatch");
        }
        Map<String, String> entries = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(delta))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    entries.put(entry.getName(), new String(readFully(zip), StandardCharsets.UTF_8));
                }
            }
        }
        JsonObject contract = object(entries, "contract.json");
        if (!"v4r1".equals(contract.get("version").getAsString())
                || contract.get("stackOtherDeltas").getAsBoolean()
                || !"open_on_followup".equals(contract.get("event").getAsString())
                || !BASE_SHA.equals(contract.get("requiresBaseSHA256").getAsString())) {
            throw new IOException("contract");
        }
        JsonObject rig = object(entries, "rig.json");
        JsonObject materials = object(entries, "materials.json");
        JsonObject material = materials.getAsJsonObject("9");
        JsonArray size = material == null ? null : material.getAsJsonArray("sizePx");
        if (size == null || size.get(0).getAsInt() != 24 || size.get(1).getAsInt() != 16
                || !"nearest".equals(material.get("sampling").getAsString())
                || !"double".equals(material.get("faces").getAsString())
                || !"cutout".equals(material.get("alpha").getAsString())
                || !material.get("depthTest").getAsBoolean() || !material.get("depthWrite").getAsBoolean()
                || !(XueXiMod.MOD_ID + ":" + TEXTURE.getPath()).equals(material.get("resource").getAsString())) {
            throw new IOException("material 9");
        }
        Map<String, float[]> origins = new HashMap<>();
        for (JsonElement element : rig.getAsJsonArray("groups")) {
            JsonObject group = element.getAsJsonObject();
            origins.put(group.get("uuid").getAsString(), vector3(group, "origin"));
        }
        Map<String, JsonObject> meshObjects = new HashMap<>();
        for (JsonElement element : rig.getAsJsonArray("meshes")) {
            JsonObject mesh = element.getAsJsonObject();
            meshObjects.put(mesh.get("uuid").getAsString(), mesh);
        }
        JsonObject triangles = object(entries, "triangles.json");
        Map<String, CutMesh> meshes = new HashMap<>();
        int triangleCount = 0;
        for (Map.Entry<String, JsonObject> entry : meshObjects.entrySet()) {
            CutMesh mesh = mesh(entry.getValue(), triangles.getAsJsonArray(entry.getKey()));
            meshes.put(entry.getKey(), mesh);
            triangleCount += mesh.cornerCount() / 3;
        }
        if (triangleCount != 72) {
            throw new IOException("triangles " + triangleCount);
        }
        Map<String, Channel> motion = motion(array(entries, "animations.json"));
        JsonObject bladeObject = object(entries, "bindings.json").getAsJsonObject("blades");
        Blade[] blades = new Blade[6];
        int cursor = 0;
        for (String letter : new String[] {"A", "B", "C"}) {
            JsonArray passes = bladeObject.getAsJsonArray(letter);
            if (passes == null || passes.size() != 2) {
                throw new IOException("blades " + letter);
            }
            for (JsonElement element : passes) {
                blades[cursor++] = blade(letter, element.getAsJsonObject(), origins, motion, meshes);
            }
        }
        Map<String, PetalOffset> offsets = offsets(object(entries, "petal-offsets.json"));
        if (offsets.size() != 24) {
            throw new IOException("offsets " + offsets.size());
        }
        return new Loaded(blades, meshes, offsets);
    }

    private static Blade blade(String letter, JsonObject json, Map<String, float[]> origins,
                               Map<String, Channel> motion, Map<String, CutMesh> meshes) throws IOException {
        String groupId = json.get("group").getAsString();
        String meshId = json.get("mesh").getAsString();
        Channel channel = motion.get(groupId);
        float[] origin = origins.get(groupId);
        if (channel == null || origin == null || !meshes.containsKey(meshId)) {
            throw new IOException("blade " + letter);
        }
        JsonArray travel = json.getAsJsonArray("alongTravelPx");
        float[] travelTimes = new float[travel.size()];
        float[] travelPx = new float[travel.size()];
        for (int index = 0; index < travel.size(); index++) {
            JsonArray sample = travel.get(index).getAsJsonArray();
            travelTimes[index] = sample.get(0).getAsFloat();
            travelPx[index] = sample.get(1).getAsFloat();
        }
        return new Blade(letter, meshId, vector3(json, "axis"), origin, json.get("lengthBlocks").getAsFloat(),
                json.get("begin").getAsFloat(), json.get("end").getAsFloat(), travelTimes, travelPx, channel);
    }

    private static Map<String, Channel> motion(JsonArray animations) throws IOException {
        JsonObject clip = null;
        for (JsonElement element : animations) {
            JsonObject candidate = element.getAsJsonObject();
            if ("cut_on_followup".equals(candidate.get("name").getAsString())) {
                clip = candidate;
            }
        }
        if (clip == null) {
            throw new IOException("clip");
        }
        Map<String, Channel> channels = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : clip.getAsJsonObject("animators").entrySet()) {
            channels.put(entry.getKey(), channel(entry.getValue().getAsJsonObject().getAsJsonArray("keyframes")));
        }
        return channels;
    }

    private static Channel channel(JsonArray keyframes) throws IOException {
        float[] position = sorted(keyframes, "position");
        float[] scale = sorted(keyframes, "scale");
        if (position.length < 8 || scale.length < 8) {
            throw new IOException("channel");
        }
        return new Channel(position, scale);
    }

    private static float[] sorted(JsonArray keyframes, String channel) {
        int count = 0;
        for (JsonElement element : keyframes) {
            if (channel.equals(element.getAsJsonObject().get("channel").getAsString())) {
                count++;
            }
        }
        float[] packed = new float[count * 4];
        int cursor = 0;
        for (JsonElement element : keyframes) {
            JsonObject key = element.getAsJsonObject();
            if (!channel.equals(key.get("channel").getAsString())) {
                continue;
            }
            JsonObject point = key.getAsJsonArray("data_points").get(0).getAsJsonObject();
            packed[cursor++] = key.get("time").getAsFloat();
            packed[cursor++] = jsonFloat(point.get("x"));
            packed[cursor++] = jsonFloat(point.get("y"));
            packed[cursor++] = jsonFloat(point.get("z"));
        }
        Integer[] order = new Integer[count];
        for (int index = 0; index < count; index++) {
            order[index] = index;
        }
        Arrays.sort(order, Comparator.comparingDouble(index -> packed[index * 4]));
        float[] sorted = new float[packed.length];
        for (int index = 0; index < count; index++) {
            System.arraycopy(packed, order[index] * 4, sorted, index * 4, 4);
        }
        return sorted;
    }

    private static Map<String, PetalOffset> offsets(JsonObject json) {
        Map<String, PetalOffset> offsets = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            JsonObject item = entry.getValue().getAsJsonObject();
            JsonArray samples = item.getAsJsonArray("samples");
            float[] times = new float[samples.size()];
            float[] values = new float[samples.size() * 3];
            for (int index = 0; index < samples.size(); index++) {
                JsonArray sample = samples.get(index).getAsJsonArray();
                times[index] = sample.get(0).getAsFloat();
                values[index * 3] = sample.get(1).getAsFloat();
                values[index * 3 + 1] = sample.get(2).getAsFloat();
                values[index * 3 + 2] = sample.get(3).getAsFloat();
            }
            offsets.put(entry.getKey(), new PetalOffset(times, values, vector3(item, "releaseDelta")));
        }
        return offsets;
    }

    private static CutMesh mesh(JsonObject mesh, JsonArray triangles) throws IOException {
        if (triangles == null) {
            throw new IOException("mesh triangles");
        }
        JsonObject vertices = mesh.getAsJsonObject("vertices");
        JsonObject faces = mesh.getAsJsonObject("faces");
        float[] corners = new float[triangles.size() * 15];
        int cursor = 0;
        for (JsonElement element : triangles) {
            JsonArray triangle = element.getAsJsonArray();
            JsonObject face = faces.getAsJsonObject(triangle.get(0).getAsString());
            if (triangle.size() != 4 || face == null || face.get("texture").getAsInt() != 9) {
                throw new IOException("triangle");
            }
            JsonObject faceUv = face.getAsJsonObject("uv");
            for (int corner = 0; corner < 3; corner++) {
                String vertexId = triangle.get(corner + 1).getAsString();
                JsonArray position = vertices.getAsJsonArray(vertexId);
                JsonArray coordinate = faceUv.getAsJsonArray(vertexId);
                if (position == null || coordinate == null) {
                    throw new IOException("corner");
                }
                corners[cursor++] = position.get(0).getAsFloat();
                corners[cursor++] = position.get(1).getAsFloat();
                corners[cursor++] = position.get(2).getAsFloat();
                corners[cursor++] = coordinate.get(0).getAsFloat();
                corners[cursor++] = coordinate.get(1).getAsFloat();
            }
        }
        return new CutMesh(corners);
    }

    private static void drawBlade(PoseStack pose, VertexConsumer consumer, int light, Blade blade, CutMesh mesh,
                                  float[] socket, float[] correction, float seconds, float shorten) {
        if (mesh == null) {
            return;
        }
        float[] position = samplePacked(blade.channel.position, seconds);
        float[] scale = samplePacked(blade.channel.scale, seconds);
        float travel = sampleScalar(blade.travelTimes, blade.travelPx, seconds);
        float squeeze = shorten - 1.0F;
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        Vector3f point = new Vector3f();
        Vector3f normal = new Vector3f();
        for (int corner = 0; corner + 14 < mesh.corners.length; corner += 15) {
            float[] first = placed(blade, mesh, corner, position, scale, travel, squeeze, correction, socket);
            float[] second = placed(blade, mesh, corner + 5, position, scale, travel, squeeze, correction, socket);
            float[] third = placed(blade, mesh, corner + 10, position, scale, travel, squeeze, correction, socket);
            float edgeAX = second[0] - first[0];
            float edgeAY = second[1] - first[1];
            float edgeAZ = second[2] - first[2];
            float edgeBX = third[0] - first[0];
            float edgeBY = third[1] - first[1];
            float edgeBZ = third[2] - first[2];
            normal.set(edgeAY * edgeBZ - edgeAZ * edgeBY, edgeAZ * edgeBX - edgeAX * edgeBZ,
                    edgeAX * edgeBY - edgeAY * edgeBX);
            if (normal.lengthSquared() > 1.0E-10F) {
                normal.normalize();
            }
            write(consumer, matrix, normalMatrix, point, normal, first, mesh.corners[corner + 3] / 24.0F,
                    mesh.corners[corner + 4] / 16.0F, light);
            write(consumer, matrix, normalMatrix, point, normal, second, mesh.corners[corner + 8] / 24.0F,
                    mesh.corners[corner + 9] / 16.0F, light);
            write(consumer, matrix, normalMatrix, point, normal, third, mesh.corners[corner + 13] / 24.0F,
                    mesh.corners[corner + 14] / 16.0F, light);
        }
    }

    private static float[] placed(Blade blade, CutMesh mesh, int offset, float[] position, float[] scale, float travel,
                                  float squeeze, float[] correction, float[] socket) {
        float vertexX = mesh.corners[offset];
        float vertexY = mesh.corners[offset + 1];
        float vertexZ = mesh.corners[offset + 2];
        float along = squeeze * (mesh.corners[offset + 3] / 24.0F - 0.5F) * blade.lengthBlocks * 16.0F;
        float shift = squeeze * travel;
        float localX = (blade.origin[0] + position[0] + blade.axis[0] * shift + scale[0] * (vertexX + blade.axis[0] * along))
                / 16.0F;
        float localY = (blade.origin[1] + position[1] + blade.axis[1] * shift + scale[1] * (vertexY + blade.axis[1] * along))
                / 16.0F;
        float localZ = (blade.origin[2] + position[2] + blade.axis[2] * shift + scale[2] * (vertexZ + blade.axis[2] * along))
                / 16.0F;
        return transform(socket, transform(correction, localX, localY, localZ));
    }

    private static void write(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix, Vector3f point,
                              Vector3f normal, float[] world, float u, float v, int light) {
        point.set(world[0], world[1], world[2]).mulPosition(matrix);
        Vector3f shaded = new Vector3f(normal).mul(normalMatrix);
        if (shaded.lengthSquared() > 1.0E-8F) {
            shaded.normalize();
        }
        consumer.vertex(point.x, point.y, point.z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(shaded.x, shaded.y, shaded.z).endVertex();
    }

    private static float shorten(float[][] sockets, int slot) {
        float[] here = translation(sockets[slot]);
        float nearest = Float.POSITIVE_INFINITY;
        int others = 0;
        for (int other = 0; other < sockets.length; other++) {
            if (other == slot || sockets[other] == null || sockets[other].length < 12) {
                continue;
            }
            others++;
            float[] there = translation(sockets[other]);
            float deltaX = here[0] - there[0];
            float deltaY = here[1] - there[1];
            float deltaZ = here[2] - there[2];
            nearest = Math.min(nearest, (float) Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ));
        }
        if (others == 0 || !Float.isFinite(nearest)) {
            return 1.0F;
        }
        return Math.min(1.0F, NEAR_FACTOR * nearest / NEAR_REFERENCE_BLOCKS);
    }

    private static float[] translation(float[] affine) {
        return new float[] {affine[3], affine[7], affine[11]};
    }

    private static float[] transform(float[] matrix, float x, float y, float z) {
        return new float[] {
                matrix[0] * x + matrix[1] * y + matrix[2] * z + matrix[3],
                matrix[4] * x + matrix[5] * y + matrix[6] * z + matrix[7],
                matrix[8] * x + matrix[9] * y + matrix[10] * z + matrix[11]
        };
    }

    private static float[] transform(float[] matrix, float[] point) {
        return transform(matrix, point[0], point[1], point[2]);
    }

    private static float[] samplePacked(float[] samples, float second) {
        int last = samples.length / 4 - 1;
        if (second <= samples[0]) {
            return new float[] {samples[1], samples[2], samples[3]};
        }
        if (second >= samples[last * 4]) {
            return new float[] {samples[last * 4 + 1], samples[last * 4 + 2], samples[last * 4 + 3]};
        }
        int index = 0;
        while (index < last && samples[(index + 1) * 4] < second) {
            index++;
        }
        float start = samples[index * 4];
        float end = samples[(index + 1) * 4];
        float blend = end <= start ? 0.0F : (second - start) / (end - start);
        return new float[] {
                lerp(samples[index * 4 + 1], samples[(index + 1) * 4 + 1], blend),
                lerp(samples[index * 4 + 2], samples[(index + 1) * 4 + 2], blend),
                lerp(samples[index * 4 + 3], samples[(index + 1) * 4 + 3], blend)
        };
    }

    private static float sampleScalar(float[] times, float[] values, float second) {
        if (times.length == 0) {
            return 0.0F;
        }
        if (second <= times[0]) {
            return values[0];
        }
        int last = times.length - 1;
        if (second >= times[last]) {
            return values[last];
        }
        int index = 0;
        while (index < last && times[index + 1] < second) {
            index++;
        }
        float span = times[index + 1] - times[index];
        float blend = span <= 0.0F ? 0.0F : (second - times[index]) / span;
        return lerp(values[index], values[index + 1], blend);
    }

    private static float lerp(float start, float end, float amount) {
        return start + (end - start) * amount;
    }

    private static String letter(int slot) {
        return slot == 0 ? "A" : slot == 1 ? "B" : "C";
    }

    private static byte[] bytes(ResourceManager manager, ResourceLocation location) throws IOException {
        Resource resource = manager.getResource(location).orElseThrow(() -> new IOException("missing " + location));
        try (InputStream stream = resource.open()) {
            return readFully(stream);
        }
    }

    private static byte[] readFully(InputStream stream) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = stream.read(buffer)) >= 0) {
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static String sha256(byte[] bytes) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                hex.append(Character.forDigit((value >> 4) & 0xF, 16));
                hex.append(Character.forDigit(value & 0xF, 16));
            }
            return hex.toString().toUpperCase();
        } catch (NoSuchAlgorithmException failure) {
            throw new IOException(failure);
        }
    }

    private static JsonObject object(Map<String, String> entries, String name) throws IOException {
        String text = entries.get(name);
        if (text == null) {
            throw new IOException("missing " + name);
        }
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static JsonArray array(Map<String, String> entries, String name) throws IOException {
        String text = entries.get(name);
        if (text == null) {
            throw new IOException("missing " + name);
        }
        return JsonParser.parseString(text).getAsJsonArray();
    }

    private static float[] vector3(JsonObject json, String name) {
        JsonArray array = json.getAsJsonArray(name);
        return new float[] {array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()};
    }

    private static float jsonFloat(JsonElement element) {
        return element.getAsJsonPrimitive().isNumber() ? element.getAsFloat() : Float.parseFloat(element.getAsString());
    }

    private record Loaded(Blade[] blades, Map<String, CutMesh> meshes, Map<String, PetalOffset> offsets) {
    }

    private record Channel(float[] position, float[] scale) {
    }

    private record Blade(String letter, String meshId, float[] axis, float[] origin, float lengthBlocks, float begin,
                         float end, float[] travelTimes, float[] travelPx, Channel channel) {
    }

    private record CutMesh(float[] corners) {
        private int cornerCount() {
            return this.corners.length / 5;
        }
    }

    private record PetalOffset(float[] times, float[] values, float[] releaseDelta) {
        private float[] sample(float seconds) {
            if (this.times.length == 0 || seconds < this.times[0]) {
                return ZERO.clone();
            }
            int last = this.times.length - 1;
            if (seconds >= this.times[last]) {
                return new float[] {this.values[last * 3], this.values[last * 3 + 1], this.values[last * 3 + 2]};
            }
            int index = 0;
            while (index < last && this.times[index + 1] < seconds) {
                index++;
            }
            float span = this.times[index + 1] - this.times[index];
            float blend = span <= 0.0F ? 0.0F : (seconds - this.times[index]) / span;
            return new float[] {
                    lerp(this.values[index * 3], this.values[(index + 1) * 3], blend),
                    lerp(this.values[index * 3 + 1], this.values[(index + 1) * 3 + 1], blend),
                    lerp(this.values[index * 3 + 2], this.values[(index + 1) * 3 + 2], blend)
            };
        }
    }
}
