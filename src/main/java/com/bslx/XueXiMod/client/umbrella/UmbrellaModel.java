package com.bslx.XueXiMod.client.umbrella;

import com.bslx.XueXiMod.XueXiMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 两把伞共用的 Blockbench 导出子集。只读立方体、逐面 UV 和线性开合轨，不依赖额外客户端模组。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class UmbrellaModel {
    private static UmbrellaModel basic;
    private static UmbrellaModel pearl;
    private final ResourceLocation texture;
    private final Bone root;
    private final float duration;

    @SubscribeEvent
    public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            basic = load(manager, "basic_staff");
            pearl = load(manager, "test_staff");
        });
    }

    static UmbrellaModel get(int style) {
        return style == 1 ? basic : style == 2 ? pearl : null;
    }

    private static UmbrellaModel load(ResourceManager manager, String name) {
        try {
            return new UmbrellaModel(manager, name);
        } catch (IOException | RuntimeException error) {
            LogUtils.getLogger().error("伞模型 {} 加载失败，回退物品图标", name, error);
            return null;
        }
    }

    private static JsonObject read(ResourceManager manager, String path) throws IOException {
        try (Reader input = manager.openAsReader(ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, path))) {
            return JsonParser.parseReader(input).getAsJsonObject();
        }
    }

    private UmbrellaModel(ResourceManager manager, String name) throws IOException {
        texture = ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/item/" + name + "_atlas.png");
        JsonObject geometry = read(manager, "geo/" + name + ".geo.json")
                .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonObject animation = read(manager, "animations/" + name + ".animation.json")
                .getAsJsonObject("animations").getAsJsonObject("animation.umbrella.open");
        duration = animation.get("animation_length").getAsFloat();
        Map<String, Bone> parts = new HashMap<>();
        for (var element : geometry.getAsJsonArray("bones")) {
            JsonObject data = element.getAsJsonObject();
            String boneName = data.get("name").getAsString();
            Bone part = new Bone(boneName, data, animation.getAsJsonObject("bones").getAsJsonObject(boneName));
            parts.put(boneName, part);
            if (data.has("parent")) parts.get(data.get("parent").getAsString()).children.add(part);
        }
        root = java.util.Objects.requireNonNull(parts.get("grip"));
    }

    void draw(PoseStack pose, MultiBufferSource buffers, int light, float open, float turn, float sway, float glow) {
        VertexConsumer vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        int lit = LightTexture.pack(Math.round(Mth.lerp(glow, LightTexture.block(light), 15)),
                Math.round(Mth.lerp(glow, LightTexture.sky(light), 15)));
        root.draw(pose, vertices, light, lit, open * duration, turn, sway, glow);
    }

    private static Vector3f vector(JsonArray array) {
        if (array == null) return new Vector3f();
        return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }

    private record Key(float time, Vector3f value) {
        static Key[] read(JsonObject channels, String key) {
            if (channels == null || !channels.has(key)) return new Key[0];
            return channels.getAsJsonObject(key).entrySet().stream()
                    .map(entry -> new Key(Float.parseFloat(entry.getKey()), vector(entry.getValue().getAsJsonArray())))
                    .sorted(java.util.Comparator.comparingDouble(Key::time)).toArray(Key[]::new);
        }

        static float sample(Key[] keys, float time, int axis, float fallback) {
            if (keys.length == 0) return fallback;
            Key before = keys[0];
            for (int index = 1; index < keys.length; index++) {
                Key after = keys[index];
                if (time <= after.time) {
                    return Mth.lerp((time - before.time) / (after.time - before.time),
                            before.value.get(axis), after.value.get(axis));
                }
                before = after;
            }
            return before.value.get(axis);
        }
    }

    private static final class Bone {
        private final List<Bone> children = new ArrayList<>();
        private final List<Face> faces = new ArrayList<>();
        private final Vector3f pivot;
        private final Vector3f rotation;
        private final Key[] hinges;
        private final Key[] scales;
        private final boolean turntable;
        private final boolean pendant;
        private final boolean luminous;

        Bone(String name, JsonObject data, JsonObject channels) {
            pivot = vector(data.getAsJsonArray("pivot"));
            pivot.x = -pivot.x;
            rotation = vector(data.getAsJsonArray("rotation"));
            hinges = Key.read(channels, "rotation");
            scales = Key.read(channels, "scale");
            turntable = name.equals("crown");
            pendant = name.equals("tassel") || name.startsWith("pearl");
            luminous = turntable || name.startsWith("rib") || name.startsWith("pearl");
            if (data.has("cubes")) {
                for (var cube : data.getAsJsonArray("cubes")) bake(cube.getAsJsonObject());
            }
        }

        void draw(PoseStack pose, VertexConsumer vertices, int light, int lit, float time,
                  float turn, float sway, float glow) {
            float width = Key.sample(scales, time, 0, 1);
            if (width <= .002F) return;
            pose.pushPose();
            pose.translate(pivot.x, pivot.y, pivot.z);
            float roll = rotation.z + Key.sample(hinges, time, 2, 0) + (pendant ? sway : 0);
            float yaw = -rotation.y + (turntable ? turn : 0);
            float tilt = -rotation.x - Key.sample(hinges, time, 0, 0);
            if (roll != 0) pose.mulPose(Axis.ZP.rotationDegrees(roll));
            if (yaw != 0) pose.mulPose(Axis.YP.rotationDegrees(yaw));
            if (tilt != 0) pose.mulPose(Axis.XP.rotationDegrees(tilt));
            if (scales.length > 0) pose.scale(width, Key.sample(scales, time, 1, 1), Key.sample(scales, time, 2, 1));
            pose.translate(-pivot.x, -pivot.y, -pivot.z);
            int tint = luminous ? 255 : 255 - Math.round(24 * glow);
            for (Face face : faces) face.emit(pose.last(), vertices, luminous ? lit : light, tint);
            for (Bone child : children) child.draw(pose, vertices, light, lit, time, turn, sway, glow);
            pose.popPose();
        }

        private void bake(JsonObject cube) {
            Vector3f start = vector(cube.getAsJsonArray("origin"));
            Vector3f size = vector(cube.getAsJsonArray("size"));
            float west = -start.x - size.x, east = -start.x;
            float low = start.y, high = start.y + size.y;
            float near = start.z, far = start.z + size.z;
            JsonObject mapping = cube.getAsJsonObject("uv");
            add(mapping, "up", 0,1,0, west,high,near, east,high,near, east,high,far, west,high,far);
            add(mapping, "down", 0,-1,0, west,low,far, east,low,far, east,low,near, west,low,near);
            add(mapping, "north", 0,0,-1, east,high,near, west,high,near, west,low,near, east,low,near);
            add(mapping, "south", 0,0,1, west,high,far, east,high,far, east,low,far, west,low,far);
            add(mapping, "east", -1,0,0, west,high,near, west,high,far, west,low,far, west,low,near);
            add(mapping, "west", 1,0,0, east,high,far, east,high,near, east,low,near, east,low,far);
        }

        private void add(JsonObject mapping, String side, int normalX, int normalY, int normalZ, float... positions) {
            JsonObject face = mapping.getAsJsonObject(side);
            JsonArray origin = face.getAsJsonArray("uv");
            JsonArray extent = face.getAsJsonArray("uv_size");
            float startU = origin.get(0).getAsFloat() / 64;
            float startV = origin.get(1).getAsFloat() / 32;
            float endU = startU + extent.get(0).getAsFloat() / 64;
            float endV = startV + extent.get(1).getAsFloat() / 32;
            boolean flat = normalY != 0;
            faces.add(new Face(positions, normalX, normalY, normalZ,
                    flat ? endU : startU, flat ? startU : endU, flat ? endV : startV, flat ? startV : endV));
        }
    }

    private record Face(float[] points, int normalX, int normalY, int normalZ,
                        float left, float right, float top, float bottom) {
        void emit(PoseStack.Pose matrix, VertexConsumer vertices, int light, int tint) {
            for (int index = 0; index < 4; index++) {
                int offset = index * 3;
                vertices.vertex(matrix.pose(), points[offset], points[offset + 1], points[offset + 2])
                        .color(tint, 255, 255, 255).uv(index == 0 || index == 3 ? left : right, index < 2 ? top : bottom)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                        .normal(matrix.normal(), normalX, normalY, normalZ).endVertex();
            }
        }
    }
}
