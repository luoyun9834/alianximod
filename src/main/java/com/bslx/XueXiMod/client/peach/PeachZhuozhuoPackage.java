package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.XueXiMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 从确认版运行包读取层级、网格、姿态、枝点和花瓣轨道。
 * 组 UUID 保留为节点；网格顶点相对自己的原点，同一顶点在不同面上的 UV 不合并。
 * 读取失败按资源管理器实例记下路径和原因，同一次管理器不再反复打开。
 */
public final class PeachZhuozhuoPackage {
    public static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/peach_zhuozhuo/peach_zhuozhuo_v3r2.fx.zip");
    private static final Map<Integer, String> MATERIAL_PATHS = Map.of(
            0, "textures/effect/peach_zhuozhuo/hushou.png",
            1, "textures/effect/peach_zhuozhuo/taozhi.png",
            2, "textures/effect/peach_zhuozhuo/liuban.png",
            7, "textures/effect/peach_zhuozhuo/sanzhi.png",
            8, "textures/effect/peach_zhuozhuo/fangmu.png");
    private static PeachZhuozhuoPackage loaded;
    private static ResourceManager loadedManager;
    private static ResourceManager failedManager;
    private static String failedPath = "";
    private static String failedReason = "";

    private final Map<String, MeshData> meshes;
    private final Map<String, NodeData> nodes;
    private final Map<String, ClipData> clips;
    private final Map<String, String[]> events;
    private final Map<Integer, MaterialData> materialData;
    private final String rootId;
    private final Coverage coverage;
    private final PeachZhuozhuoNodePose restPose;
    private final String[] seamedMeshes;
    private final Map<String, PointData> points;
    private final LandingData[] landings;
    private final Map<String, TrackData> tracks;
    private final Map<String, String[]> domains;
    private final Map<String, PoseFrame[]> poses;
    private final float[] liveBase;
    private final float[] echoHold;
    private final float[] echoLife;
    private final int[] echoSource;
    private final int[] echoShape;
    private final float[] socketArtToCenteredItemPx;
    private final Map<Integer, SprigTemplate> templates;

    private PeachZhuozhuoPackage(Map<String, MeshData> meshes, Map<String, NodeData> nodes, Map<String, ClipData> clips,
                                 Map<String, String[]> events, Map<Integer, MaterialData> materialData, String rootId,
                                 Coverage coverage, String[] seamedMeshes, Map<String, PointData> points,
                                 LandingData[] landings, Map<String, TrackData> tracks, Map<String, String[]> domains,
                                 Map<String, PoseFrame[]> poses, float[] liveBase, float[] echoHold, float[] echoLife,
                                 int[] echoSource, int[] echoShape, float[] socketArtToCenteredItemPx,
                                 Map<Integer, SprigTemplate> templates) {
        this.meshes = meshes;
        this.nodes = nodes;
        this.clips = clips;
        this.events = events;
        this.materialData = materialData;
        this.rootId = rootId;
        this.coverage = coverage;
        this.seamedMeshes = seamedMeshes;
        this.points = points;
        this.landings = landings;
        this.tracks = tracks;
        this.domains = domains;
        this.poses = poses;
        this.liveBase = liveBase;
        this.echoHold = echoHold;
        this.echoLife = echoLife;
        this.echoSource = echoSource;
        this.echoShape = echoShape;
        this.socketArtToCenteredItemPx = socketArtToCenteredItemPx;
        this.templates = templates;
        this.restPose = PeachZhuozhuoNodePose.rest(this);
    }

    public static void invalidate() {
        loaded = null;
        loadedManager = null;
        failedManager = null;
        failedPath = "";
        failedReason = "";
        PeachZhuozhuoMesh.invalidate();
        PeachZhuozhuoMaterial.clear();
    }

    public static String failurePath() {
        return failedPath;
    }

    public static String failureReason() {
        return failedReason;
    }

    public static PeachZhuozhuoPackage current() {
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
            failedPath = "";
            failedReason = "";
            return loaded;
        } catch (RuntimeException | IOException failure) {
            loaded = null;
            loadedManager = null;
            failedManager = manager;
            failedPath = LOCATION.toString();
            failedReason = reason(failure);
            PeachZhuozhuoMesh.invalidate();
            PeachZhuozhuoMaterial.clear();
            return null;
        }
    }

    public Map<String, MeshData> meshes() {
        return this.meshes;
    }

    public Map<String, NodeData> nodes() {
        return this.nodes;
    }

    public NodeData node(String nodeId) {
        return this.nodes.get(nodeId);
    }

    public String root() {
        return this.rootId;
    }

    /** 含自身在内的网格 UUID，不应用事件显隐。点名组时返回其下全部网格。 */
    public String[] meshIds(String nodeId) {
        return meshIds(this.nodes, nodeId);
    }

    public String[] idsNamed(String name) {
        List<String> ids = new ArrayList<>();
        for (NodeData node : this.nodes.values()) {
            if (node.name().equals(name)) {
                ids.add(node.id());
            }
        }
        return ids.toArray(String[]::new);
    }

    public String[] seamedMeshes() {
        return this.seamedMeshes.clone();
    }

    public Coverage coverage() {
        return this.coverage;
    }

    public ClipData clip(String name) {
        return this.clips.get(name);
    }

    public String[] clipNames() {
        return this.clips.keySet().toArray(String[]::new);
    }

    public String[] eventClips(String event) {
        String[] names = this.events.get(event);
        return names == null ? new String[0] : names.clone();
    }

    public MaterialData material(int index) {
        return this.materialData.get(index);
    }

    public PeachZhuozhuoNodePose restPose() {
        return this.restPose;
    }

    public PeachZhuozhuoNodePose poseAt(String clipName, float seconds) {
        return PeachZhuozhuoNodePose.clip(this, clipName, seconds);
    }

    public PointData point(String pointId) {
        return this.points.get(pointId);
    }

    public LandingData landing(int index) {
        return index >= 0 && index < this.landings.length ? this.landings[index] : null;
    }

    public int landingCount() {
        return this.landings.length;
    }

    public TrackData track(String trackId) {
        return this.tracks.get(trackId);
    }

    public String[] domain(String name) {
        String[] values = this.domains.get(name);
        return values == null ? new String[0] : values;
    }

    public PoseFrame[] pose(String context) {
        PoseFrame[] frames = this.poses.get(context);
        return frames == null ? new PoseFrame[0] : frames;
    }

    public float[] liveBase() {
        return this.liveBase.clone();
    }

    public float[] echoHold() {
        return this.echoHold.clone();
    }

    public float[] echoLife() {
        return this.echoLife.clone();
    }

    public int[] echoSource() {
        return this.echoSource.clone();
    }

    public int[] echoShape() {
        return this.echoShape.clone();
    }

    /** bindings.json 的行主序 4×4，单位是美术像素。平移在每行第 4 列。 */
    public float[] socketArtToCenteredItemPx() {
        return this.socketArtToCenteredItemPx.clone();
    }

    /** A/B/C 对应 0/1/2。缺模板时返回 null，调用方不得回退旧硬编码花位。 */
    public SprigTemplate template(int branchIndex) {
        return branchIndex < 0 || branchIndex > 2 ? null : this.templates.get(branchIndex);
    }

    private static PeachZhuozhuoPackage read(ResourceManager manager) throws IOException {
        Resource resource = manager.getResource(LOCATION).orElseThrow(
                () -> new IOException("missing " + LOCATION));
        Map<String, String> entries = new HashMap<>();
        try (InputStream stream = resource.open(); ZipInputStream zip = new ZipInputStream(stream)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    entries.put(entry.getName(), new String(readFully(zip), StandardCharsets.UTF_8));
                }
            }
        }
        JsonObject rig = object(entries, "rig.json");
        JsonObject triangles = object(entries, "triangles.json");
        JsonObject materials = object(entries, "materials.json");
        JsonObject bindings = object(entries, "bindings.json");
        JsonObject retarget = object(entries, "retarget.json");
        JsonObject attached = object(entries, "petal-attached.json");
        JsonArray landing = array(entries, "petal-landing.json");
        JsonObject actor = object(entries, "actor-poses.json");
        JsonArray animations = array(entries, "animations.json");
        JsonObject eventObject = object(entries, "events.json");
        Map<Integer, MaterialData> materialData = materials(materials);
        Map<String, JsonObject> groupObjects = new HashMap<>();
        Map<String, JsonObject> meshObjects = new LinkedHashMap<>();
        for (JsonElement element : rig.getAsJsonArray("groups")) {
            JsonObject group = element.getAsJsonObject();
            groupObjects.put(group.get("uuid").getAsString(), group);
        }
        for (JsonElement element : rig.getAsJsonArray("meshes")) {
            JsonObject mesh = element.getAsJsonObject();
            meshObjects.put(mesh.get("uuid").getAsString(), mesh);
        }
        String rootId = rig.getAsJsonObject("root").get("uuid").getAsString();
        Map<String, NodeData> nodes = new LinkedHashMap<>();
        walk(rig.get("root"), "", groupObjects, meshObjects, nodes);
        checkParents(rig.getAsJsonObject("parents"), nodes);
        List<String> seamed = new ArrayList<>();
        Map<String, MeshData> meshes = new LinkedHashMap<>();
        for (JsonObject mesh : meshObjects.values()) {
            String meshId = mesh.get("uuid").getAsString();
            NodeData node = nodes.get(meshId);
            if (node == null || !node.mesh()) {
                throw new IOException("mesh outside tree " + meshId);
            }
            meshes.put(meshId, meshData(mesh, triangles.getAsJsonArray(meshId), materialData, seamed));
        }
        for (NodeData node : nodes.values()) {
            if (node.mesh() && !meshes.containsKey(node.id())) {
                throw new IOException("node without triangles " + node.id());
            }
        }
        LandingData[] landings = landings(landing);
        int landingEntries = 0;
        for (LandingData item : landings) {
            String[] resolved = meshIds(nodes, item.mesh());
            MeshData resolvedMesh = resolved.length == 1 ? meshes.get(resolved[0]) : null;
            if (resolvedMesh == null || resolvedMesh.faceTextures().length == 0) {
                throw new IOException("landing unresolved " + item.mesh());
            }
            landingEntries++;
        }
        int guardMeshes = meshIds(nodes, idPrefixed(nodes, "FX_guard")).length;
        int sprigA = meshIds(nodes, idNamed(nodes, "SPRIG_A")).length;
        int sprigB = meshIds(nodes, idNamed(nodes, "SPRIG_B")).length;
        int sprigC = meshIds(nodes, idNamed(nodes, "SPRIG_C")).length;
        if (guardMeshes == 0 || sprigA == 0 || sprigB == 0 || sprigC == 0 || seamed.isEmpty()) {
            throw new IOException("domain unresolved guard=" + guardMeshes + " sprigs="
                    + sprigA + "," + sprigB + "," + sprigC + " seams=" + seamed.size());
        }
        Coverage coverage = new Coverage(guardMeshes, sprigA, sprigB, sprigC, landingEntries, seamed.size(), true);
        return new PeachZhuozhuoPackage(Collections.unmodifiableMap(meshes), Collections.unmodifiableMap(nodes),
                clips(animations), events(eventObject), Collections.unmodifiableMap(materialData), rootId, coverage,
                seamed.toArray(String[]::new), points(retarget), landings, tracks(attached), domains(bindings),
                poses(actor), vector(bindings, "liveOrbit", "baseAlongPx"), vector(bindings, "echo", "hold"),
                vector(bindings, "echo", "lifetime"), ints(bindings, "echo", "liveSource"),
                ints(bindings, "echo", "shape"), rows4(bindings, "socketArtPxToCenteredItemPx"),
                templates(bindings, nodes, meshes));
    }

    private static void walk(JsonElement element, String parent, Map<String, JsonObject> groups,
                             Map<String, JsonObject> meshes, Map<String, NodeData> nodes) throws IOException {
        String id;
        JsonArray children;
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            id = object.get("uuid").getAsString();
            children = object.getAsJsonArray("children");
        } else {
            id = element.getAsString();
            children = null;
        }
        if (nodes.containsKey(id)) {
            throw new IOException("duplicate node " + id);
        }
        boolean mesh = meshes.containsKey(id);
        JsonObject source = mesh ? meshes.get(id) : groups.get(id);
        if (source == null || (mesh && groups.containsKey(id))) {
            throw new IOException("unknown node " + id);
        }
        String[] childIds = children == null ? new String[0] : new String[children.size()];
        if (children != null) {
            for (int index = 0; index < children.size(); index++) {
                JsonElement child = children.get(index);
                childIds[index] = child.isJsonObject()
                        ? child.getAsJsonObject().get("uuid").getAsString() : child.getAsString();
            }
        }
        nodes.put(id, new NodeData(id, source.get("name").getAsString(), parent, childIds,
                vector3(source, "origin"), vector3(source, "rotation"), mesh));
        if (children != null) {
            for (JsonElement child : children) {
                walk(child, id, groups, meshes, nodes);
            }
        }
    }

    private static void checkParents(JsonObject parents, Map<String, NodeData> nodes) throws IOException {
        if (parents.size() != nodes.size()) {
            throw new IOException("rig parents " + parents.size() + " != nodes " + nodes.size());
        }
        for (NodeData node : nodes.values()) {
            JsonElement parent = parents.get(node.id());
            String expected = parent == null || parent.isJsonNull() ? "" : parent.getAsString();
            if (!node.parent().equals(expected)) {
                throw new IOException("parent mismatch " + node.id());
            }
        }
    }

    private static MeshData meshData(JsonObject mesh, JsonArray triangles, Map<Integer, MaterialData> materials,
                                     List<String> seamed) throws IOException {
        String meshId = mesh.get("uuid").getAsString();
        if (triangles == null) {
            throw new IOException("triangles missing " + meshId);
        }
        JsonObject vertices = mesh.getAsJsonObject("vertices");
        JsonObject faces = mesh.getAsJsonObject("faces");
        List<Integer> indexes = new ArrayList<>();
        List<Float> positions = new ArrayList<>();
        List<Float> textureCoordinates = new ArrayList<>();
        List<Float> normals = new ArrayList<>();
        List<Integer> textures = new ArrayList<>();
        Map<String, float[]> firstUv = new HashMap<>();
        boolean seam = false;
        for (JsonElement element : triangles) {
            JsonArray triangle = element.getAsJsonArray();
            if (triangle.size() != 4) {
                throw new IOException("triangle width " + meshId);
            }
            JsonObject face = faces.getAsJsonObject(triangle.get(0).getAsString());
            if (face == null) {
                throw new IOException("face missing " + meshId);
            }
            int texture = face.get("texture").getAsInt();
            MaterialData material = materials.get(texture);
            if (material == null || material.width() <= 0 || material.height() <= 0) {
                throw new IOException("texture " + texture + " " + meshId);
            }
            textures.add(texture);
            float[] x = new float[3];
            float[] y = new float[3];
            float[] z = new float[3];
            int base = positions.size() / 3;
            JsonObject faceUv = face.getAsJsonObject("uv");
            for (int corner = 0; corner < 3; corner++) {
                String vertexId = triangle.get(corner + 1).getAsString();
                JsonArray position = vertices.getAsJsonArray(vertexId);
                JsonArray coordinate = faceUv == null ? null : faceUv.getAsJsonArray(vertexId);
                if (position == null || coordinate == null) {
                    throw new IOException("corner missing " + meshId);
                }
                float u = coordinate.get(0).getAsFloat() / material.width();
                float v = coordinate.get(1).getAsFloat() / material.height();
                float[] previous = firstUv.get(vertexId);
                if (previous == null) {
                    firstUv.put(vertexId, new float[]{u, v});
                } else if (previous[0] != u || previous[1] != v) {
                    seam = true;
                }
                x[corner] = position.get(0).getAsFloat() / 16.0F;
                y[corner] = position.get(1).getAsFloat() / 16.0F;
                z[corner] = position.get(2).getAsFloat() / 16.0F;
                positions.add(x[corner]);
                positions.add(y[corner]);
                positions.add(z[corner]);
                textureCoordinates.add(u);
                textureCoordinates.add(v);
                indexes.add(base + corner);
            }
            float edgeAX = x[1] - x[0];
            float edgeAY = y[1] - y[0];
            float edgeAZ = z[1] - z[0];
            float edgeBX = x[2] - x[0];
            float edgeBY = y[2] - y[0];
            float edgeBZ = z[2] - z[0];
            float normalX = edgeAY * edgeBZ - edgeAZ * edgeBY;
            float normalY = edgeAZ * edgeBX - edgeAX * edgeBZ;
            float normalZ = edgeAX * edgeBY - edgeAY * edgeBX;
            float length = (float) Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
            if (length > 1.0E-8F) {
                normalX /= length;
                normalY /= length;
                normalZ /= length;
            } else {
                normalX = 0.0F;
                normalY = 1.0F;
                normalZ = 0.0F;
            }
            for (int corner = 0; corner < 3; corner++) {
                normals.add(normalX);
                normals.add(normalY);
                normals.add(normalZ);
            }
        }
        if (seam) {
            seamed.add(meshId);
        }
        return new MeshData(meshId, ints(textures), ints(indexes), floats(positions), floats(textureCoordinates),
                floats(normals));
    }

    private static Map<Integer, MaterialData> materials(JsonObject json) throws IOException {
        Map<Integer, MaterialData> materials = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            int index = Integer.parseInt(entry.getKey());
            JsonObject material = entry.getValue().getAsJsonObject();
            String path = MATERIAL_PATHS.get(index);
            String resource = material.get("resource").getAsString();
            if (path == null || !resource.equals(XueXiMod.MOD_ID + ":" + path)) {
                throw new IOException("material " + index + " " + resource);
            }
            JsonArray size = material.getAsJsonArray("sizePx");
            boolean depth = material.get("depthTest").getAsBoolean() && material.get("depthWrite").getAsBoolean();
            if (!depth || !"cutout".equals(material.get("alpha").getAsString())
                    || !"nearest".equals(material.get("sampling").getAsString())
                    || !"double".equals(material.get("faces").getAsString())) {
                throw new IOException("material state " + index);
            }
            materials.put(index, new MaterialData(index, resource, size.get(0).getAsInt(), size.get(1).getAsInt(),
                    true, true));
        }
        for (Integer index : MATERIAL_PATHS.keySet()) {
            if (!materials.containsKey(index)) {
                throw new IOException("material missing " + index);
            }
        }
        return materials;
    }

    private static Map<String, ClipData> clips(JsonArray animations) throws IOException {
        Map<String, ClipData> clips = new LinkedHashMap<>();
        for (JsonElement element : animations) {
            JsonObject clip = element.getAsJsonObject();
            Map<String, Channel> channels = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : clip.getAsJsonObject("animators").entrySet()) {
                channels.put(entry.getKey(), channel(entry.getValue().getAsJsonObject().getAsJsonArray("keyframes")));
            }
            clips.put(clip.get("name").getAsString(), new ClipData(clip.get("name").getAsString(),
                    clip.get("length").getAsFloat(), clip.get("loop").getAsString(),
                    Collections.unmodifiableMap(channels)));
        }
        return Collections.unmodifiableMap(clips);
    }

    private static Channel channel(JsonArray keyframes) throws IOException {
        List<Float> rotationTimes = new ArrayList<>();
        List<Float> rotation = new ArrayList<>();
        List<Float> scaleTimes = new ArrayList<>();
        List<Float> scale = new ArrayList<>();
        List<Float> positionTimes = new ArrayList<>();
        List<Float> position = new ArrayList<>();
        for (JsonElement element : keyframes) {
            JsonObject key = element.getAsJsonObject();
            JsonArray points = key.getAsJsonArray("data_points");
            if (points == null || points.isEmpty()) {
                throw new IOException("keyframe missing");
            }
            JsonObject point = points.get(0).getAsJsonObject();
            float time = key.get("time").getAsFloat();
            float x = jsonFloat(point.get("x"));
            float y = jsonFloat(point.get("y"));
            float z = jsonFloat(point.get("z"));
            switch (key.get("channel").getAsString()) {
                case "rotation" -> addSample(rotationTimes, rotation, time, x, y, z);
                case "scale" -> addSample(scaleTimes, scale, time, x, y, z);
                case "position" -> addSample(positionTimes, position, time, x, y, z);
                default -> {
                }
            }
        }
        return new Channel(sortedTimes(rotationTimes, rotation), sortedValues(rotationTimes, rotation),
                sortedTimes(scaleTimes, scale), sortedValues(scaleTimes, scale),
                sortedTimes(positionTimes, position), sortedValues(positionTimes, position));
    }

    private static Map<String, String[]> events(JsonObject json) {
        Map<String, String[]> events = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            JsonElement value = entry.getValue();
            if (value.isJsonArray()) {
                JsonArray array = value.getAsJsonArray();
                String[] names = new String[array.size()];
                for (int index = 0; index < array.size(); index++) {
                    names[index] = array.get(index).getAsString();
                }
                events.put(entry.getKey(), names);
            } else {
                events.put(entry.getKey(), new String[]{value.getAsString()});
            }
        }
        return Collections.unmodifiableMap(events);
    }

    private static String[] meshIds(Map<String, NodeData> nodes, String nodeId) {
        List<String> ids = new ArrayList<>();
        collectMeshes(nodes, nodeId, ids);
        return ids.toArray(String[]::new);
    }

    private static void collectMeshes(Map<String, NodeData> nodes, String nodeId, List<String> ids) {
        NodeData node = nodes.get(nodeId);
        if (node == null) {
            return;
        }
        if (node.mesh()) {
            ids.add(node.id());
        }
        for (String child : node.children()) {
            collectMeshes(nodes, child, ids);
        }
    }

    private static String idNamed(Map<String, NodeData> nodes, String name) throws IOException {
        String found = "";
        for (NodeData node : nodes.values()) {
            if (!node.name().equals(name)) {
                continue;
            }
            if (!found.isEmpty()) {
                throw new IOException("duplicate node " + name);
            }
            found = node.id();
        }
        if (found.isEmpty()) {
            throw new IOException("missing node " + name);
        }
        return found;
    }

    private static String idPrefixed(Map<String, NodeData> nodes, String prefix) throws IOException {
        String found = "";
        for (NodeData node : nodes.values()) {
            if (!node.name().startsWith(prefix)) {
                continue;
            }
            if (!found.isEmpty()) {
                throw new IOException("duplicate node " + prefix);
            }
            found = node.id();
        }
        if (found.isEmpty()) {
            throw new IOException("missing node " + prefix);
        }
        return found;
    }

    private static Map<String, PointData> points(JsonObject retarget) throws IOException {
        Map<String, PointData> points = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : retarget.getAsJsonObject("points").entrySet()) {
            JsonObject point = entry.getValue().getAsJsonObject();
            JsonObject mounts = point.getAsJsonObject("mounts");
            MountData mountA = mount(mounts.getAsJsonObject("A"));
            MountData mountB = mount(mounts.getAsJsonObject("B"));
            MountData mountC = mount(mounts.getAsJsonObject("C"));
            int eligible = (mountA.eligible() ? 1 : 0) + (mountB.eligible() ? 1 : 0) + (mountC.eligible() ? 1 : 0);
            if (eligible != 1) {
                throw new IOException("point needs one eligible mount " + entry.getKey());
            }
            points.put(entry.getKey(), new PointData(entry.getKey(), point.get("part").getAsString(),
                    floats(point.getAsJsonArray("boxUVW")), floats(point.getAsJsonArray("normal")),
                    mountA, mountB, mountC));
        }
        return points;
    }

    private static MountData mount(JsonObject mount) {
        return new MountData(mount.get("eligibleAtThisSlot").getAsBoolean(),
                matrix(mount.getAsJsonArray("orientationModelPart")), matrix(mount.getAsJsonArray("crownInSprig")));
    }

    private static LandingData[] landings(JsonArray landing) {
        LandingData[] values = new LandingData[landing.size()];
        for (int index = 0; index < landing.size(); index++) {
            JsonObject item = landing.get(index).getAsJsonObject();
            values[index] = new LandingData(item.get("mesh").getAsString(), floats(item.getAsJsonArray("groundOffsetXZ")),
                    floats(item.getAsJsonArray("endQ")), item.get("duration").getAsFloat());
        }
        return values;
    }

    private static Map<String, TrackData> tracks(JsonObject attached) {
        Map<String, TrackData> tracks = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : attached.entrySet()) {
            JsonObject track = entry.getValue().getAsJsonObject();
            List<Float> samples = new ArrayList<>();
            for (JsonElement sample : track.getAsJsonArray("samples")) {
                for (JsonElement value : sample.getAsJsonArray()) {
                    samples.add(value.getAsFloat());
                }
            }
            tracks.put(entry.getKey(), new TrackData(entry.getKey(), track.get("release").getAsFloat(),
                    track.get("angle").getAsFloat(), track.get("radialX").getAsFloat(), floats(samples)));
        }
        return tracks;
    }

    private static Map<String, String[]> domains(JsonObject bindings) {
        Map<String, String[]> domains = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : bindings.getAsJsonObject("domains").entrySet()) {
            JsonArray values = entry.getValue().getAsJsonArray();
            String[] ids = new String[values.size()];
            for (int index = 0; index < values.size(); index++) {
                ids[index] = values.get(index).getAsString();
            }
            domains.put(entry.getKey(), ids);
        }
        return domains;
    }

    private static Map<Integer, SprigTemplate> templates(JsonObject bindings, Map<String, NodeData> nodes,
                                                         Map<String, MeshData> meshes) throws IOException {
        JsonObject source = bindings.getAsJsonObject("templates");
        if (source == null) {
            throw new IOException("templates missing");
        }
        Map<Integer, SprigTemplate> templates = new LinkedHashMap<>();
        String[] letters = {"A", "B", "C"};
        for (int index = 0; index < letters.length; index++) {
            JsonObject template = source.getAsJsonObject(letters[index]);
            if (template == null) {
                throw new IOException("template " + letters[index]);
            }
            String root = template.get("root").getAsString();
            String shortRoot = template.get("shortRoot").getAsString();
            String calyxMesh = template.get("calyxMesh").getAsString();
            if (nodes.get(root) == null || nodes.get(shortRoot) == null || !meshes.containsKey(calyxMesh)) {
                throw new IOException("template nodes " + letters[index]);
            }
            JsonArray petals = template.getAsJsonArray("petals");
            if (petals == null || petals.size() != 8) {
                throw new IOException("petals " + letters[index]);
            }
            String[] petalMeshes = new String[8];
            int[] landingVariants = new int[8];
            float[] landingScales = new float[8];
            for (JsonElement element : petals) {
                JsonObject petal = element.getAsJsonObject();
                int slot = petal.get("slot").getAsInt();
                if (slot < 0 || slot > 7 || petalMeshes[slot] != null) {
                    throw new IOException("petal slot " + letters[index] + " " + slot);
                }
                String mesh = petal.get("mesh").getAsString();
                if (!meshes.containsKey(mesh)) {
                    throw new IOException("petal mesh " + mesh);
                }
                petalMeshes[slot] = mesh;
                landingVariants[slot] = petal.get("landingVariant").getAsInt();
                landingScales[slot] = petal.get("scaleToLanding").getAsFloat();
            }
            for (String mesh : petalMeshes) {
                if (mesh == null) {
                    throw new IOException("petal missing " + letters[index]);
                }
            }
            float[] axis = floats(template.getAsJsonArray("axisInSprig"));
            float axisLength = (float) Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
            if (axis.length < 3 || axisLength < 1.0E-5F) {
                throw new IOException("axis " + letters[index]);
            }
            float[] firstRing = floats(template.getAsJsonArray("firstRingPx"));
            float[] socket = floats(template.getAsJsonArray("socketPx"));
            float[] shortX = floats(template.getAsJsonArray("shortXInSprig"));
            if (firstRing.length < 3 || socket.length < 3 || shortX.length < 3) {
                throw new IOException("template vectors " + letters[index]);
            }
            templates.put(index, new SprigTemplate(letters[index], root, shortRoot, calyxMesh,
                    rows4(template, "calyxSocketBlocks"), rows4(template, "referenceCrownInSprig"),
                    firstRing, axis, socket, shortX, matrix(template.getAsJsonArray("shortToSprig")),
                    petalMeshes, landingVariants, landingScales));
        }
        return Collections.unmodifiableMap(templates);
    }

    private static Map<String, PoseFrame[]> poses(JsonObject actor) {
        Map<String, PoseFrame[]> poses = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : actor.getAsJsonObject("frames").entrySet()) {
            JsonArray frames = entry.getValue().getAsJsonArray();
            PoseFrame[] converted = new PoseFrame[frames.size()];
            for (int index = 0; index < frames.size(); index++) {
                JsonObject frame = frames.get(index).getAsJsonObject();
                converted[index] = new PoseFrame(frame.get("time").getAsFloat(), rows(frame, "ArmRight"),
                        rows(frame, "ForearmRight"), rows(frame, "SwordHand"), rows(frame, "ArmLeft"),
                        rows(frame, "ForearmLeft"), rows(frame, "beforeItemDisplay"));
            }
            poses.put(entry.getKey(), converted);
        }
        return poses;
    }

    private static float[] rows(JsonObject frame, String name) {
        JsonArray rows = frame.getAsJsonArray(name);
        float[] values = new float[rows.size() * 4];
        for (int row = 0; row < rows.size(); row++) {
            JsonArray source = rows.get(row).getAsJsonArray();
            for (int column = 0; column < 4; column++) {
                float value = source.get(column).getAsFloat();
                values[row * 4 + column] = column == 3 ? value / 16.0F : value;
            }
        }
        return values;
    }

    private static float[] vector(JsonObject bindings, String group, String name) {
        return floats(bindings.getAsJsonObject(group).getAsJsonArray(name));
    }

    private static float[] rows4(JsonObject bindings, String name) throws IOException {
        JsonArray rows = bindings.getAsJsonArray(name);
        if (rows == null || rows.size() != 4) {
            throw new IOException(name + " is not 4 rows");
        }
        float[] values = new float[16];
        for (int row = 0; row < 4; row++) {
            JsonArray line = rows.get(row).getAsJsonArray();
            if (line.size() != 4) {
                throw new IOException(name + " row " + row);
            }
            for (int column = 0; column < 4; column++) {
                values[row * 4 + column] = line.get(column).getAsFloat();
            }
        }
        return values;
    }

    private static int[] ints(JsonObject bindings, String group, String name) {
        JsonArray values = bindings.getAsJsonObject(group).getAsJsonArray(name);
        int[] result = new int[values.size()];
        for (int index = 0; index < values.size(); index++) {
            result[index] = values.get(index).getAsInt();
        }
        return result;
    }

    private static float[] matrix(JsonArray rows) {
        List<Float> values = new ArrayList<>();
        for (JsonElement row : rows) {
            for (JsonElement value : row.getAsJsonArray()) {
                values.add(value.getAsFloat());
            }
        }
        return floats(values);
    }

    private static JsonObject object(Map<String, String> entries, String name) throws IOException {
        String text = entries.get(name);
        if (text == null) {
            throw new IOException(name + " missing");
        }
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static JsonArray array(Map<String, String> entries, String name) throws IOException {
        String text = entries.get(name);
        if (text == null) {
            throw new IOException(name + " missing");
        }
        return JsonParser.parseString(text).getAsJsonArray();
    }

    private static float[] vector3(JsonObject source, String name) throws IOException {
        JsonArray values = source.getAsJsonArray(name);
        if (values == null || values.size() != 3) {
            throw new IOException(name + " " + source.get("uuid").getAsString());
        }
        return new float[]{values.get(0).getAsFloat(), values.get(1).getAsFloat(), values.get(2).getAsFloat()};
    }

    private static void addSample(List<Float> times, List<Float> values, float time, float x, float y, float z) {
        times.add(time);
        values.add(x);
        values.add(y);
        values.add(z);
    }

    private static float[] sortedTimes(List<Float> times, List<Float> values) {
        int[] order = order(times);
        float[] sorted = new float[order.length];
        for (int index = 0; index < order.length; index++) {
            sorted[index] = times.get(order[index]);
        }
        return sorted;
    }

    private static float[] sortedValues(List<Float> times, List<Float> values) {
        int[] order = order(times);
        float[] sorted = new float[order.length * 3];
        for (int index = 0; index < order.length; index++) {
            int source = order[index] * 3;
            sorted[index * 3] = values.get(source);
            sorted[index * 3 + 1] = values.get(source + 1);
            sorted[index * 3 + 2] = values.get(source + 2);
        }
        return sorted;
    }

    private static int[] order(List<Float> times) {
        Integer[] boxed = new Integer[times.size()];
        for (int index = 0; index < boxed.length; index++) {
            boxed[index] = index;
        }
        Arrays.sort(boxed, Comparator.comparingDouble(times::get));
        int[] order = new int[boxed.length];
        for (int index = 0; index < boxed.length; index++) {
            order[index] = boxed[index];
        }
        return order;
    }

    private static float jsonFloat(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return 0.0F;
        }
        return element.getAsJsonPrimitive().isNumber() ? element.getAsFloat() : Float.parseFloat(element.getAsString());
    }

    private static int[] ints(List<Integer> values) {
        int[] result = new int[values.size()];
        for (int index = 0; index < values.size(); index++) {
            result[index] = values.get(index);
        }
        return result;
    }

    private static float[] floats(JsonArray values) {
        float[] result = new float[values.size()];
        for (int index = 0; index < values.size(); index++) {
            result[index] = values.get(index).getAsFloat();
        }
        return result;
    }

    private static float[] floats(List<Float> values) {
        float[] result = new float[values.size()];
        for (int index = 0; index < values.size(); index++) {
            result[index] = values.get(index);
        }
        return result;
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

    private static String reason(Throwable failure) {
        String message = failure.getMessage();
        String text = failure.getClass().getSimpleName() + (message == null || message.isEmpty() ? "" : ": " + message);
        return text.length() > 400 ? text.substring(0, 400) : text;
    }

    public record MeshData(String meshId, int[] faceTextures, int[] indices, float[] positions, float[] uvs,
                           float[] normals) {
    }

    /** origin、rotation 为包内像素和度。parent 为空表示绑定根。 */
    public record NodeData(String id, String name, String parent, String[] children, float[] origin, float[] rotation,
                           boolean mesh) {
    }

    public record ClipData(String name, float length, String loop, Map<String, Channel> channels) {
    }

    public record Channel(float[] rotationTimes, float[] rotation, float[] scaleTimes, float[] scale,
                          float[] positionTimes, float[] position) {
    }

    public record MaterialData(int index, String resource, int width, int height, boolean depthTest,
                               boolean depthWrite) {
    }

    public record Coverage(int guardMeshes, int sprigAMeshes, int sprigBMeshes, int sprigCMeshes, int landingEntries,
                           int seamedMeshes, boolean cutoutDepth) {
    }

    public record MountData(boolean eligible, float[] orientation, float[] crown) {
    }

    public record PointData(String pointId, String part, float[] box, float[] normal, MountData mountA, MountData mountB,
                            MountData mountC) {
    }

    public record TrackData(String trackId, float release, float angle, float radial, float[] samples) {
    }

    public record LandingData(String mesh, float[] offset, float[] end, float duration) {
    }

    /**
     * v3r6 单枝模板。位移字段仍是包内像素；{@code calyxSocket} 与参考冠是行主序，
     * 萼矩阵的平移已经是格。短端旋转是 3×3，局部 +Y 沿入体反方向。
     */
    public record SprigTemplate(String letter, String rootId, String shortRootId, String calyxMesh,
                                float[] calyxSocket, float[] referenceCrown, float[] firstRingPx, float[] axisInSprig,
                                float[] socketPx, float[] shortXInSprig, float[] shortToSprig, String[] petalMeshes,
                                int[] landingVariants, float[] scaleToLanding) {
        public String petalMesh(int slot) {
            return slot < 0 || slot >= this.petalMeshes.length ? null : this.petalMeshes[slot];
        }

        public int landingVariant(int slot) {
            return slot < 0 || slot >= this.landingVariants.length ? -1 : this.landingVariants[slot];
        }

        public float scaleToLanding(int slot) {
            return slot < 0 || slot >= this.scaleToLanding.length ? 1.0F : this.scaleToLanding[slot];
        }
    }

    public record PoseFrame(float time, float[] arm, float[] forearm, float[] hand, float[] offArm, float[] offForearm,
                            float[] item) {
    }
}
