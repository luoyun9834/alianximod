package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.XueXiMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** 只读取确认版六列折瓣。庭院、人物和投影都不进入运行。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PeachGatheredPetalsMesh {
    public static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/peach_gathered_petals/juban_v1.json");
    public static final int VARIANT_COUNT = 6;
    private static PeachGatheredPetalsMesh current;
    private static boolean failed;
    private final Variant[] variants;

    private PeachGatheredPetalsMesh(Variant[] variants) {
        this.variants = variants;
    }

    @SubscribeEvent
    public static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((preparationBarrier, resourceManager, preparationsProfiler,
                                      reloadProfiler, backgroundExecutor, gameExecutor) ->
                preparationBarrier.wait(null).thenRunAsync(PeachGatheredPetalsMesh::invalidate, gameExecutor));
    }

    public static void invalidate() {
        current = null;
        failed = false;
    }

    public static PeachGatheredPetalsMesh current() {
        if (current != null || failed) {
            return current;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return null;
        }
        try {
            current = load(minecraft.getResourceManager());
        } catch (RuntimeException failure) {
            failed = true;
            current = null;
        }
        return current;
    }

    public Variant variant(int index) {
        return index < 0 || index >= this.variants.length ? null : this.variants[index];
    }

    private static PeachGatheredPetalsMesh load(ResourceManager resources) {
        Resource resource = resources.getResource(LOCATION).orElseThrow(
                () -> new IllegalStateException("聚瓣运行网格缺失"));
        String text;
        try (InputStream stream = resource.open()) {
            text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new IllegalStateException("聚瓣运行网格无法读取", failure);
        }
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        JsonArray source = root.getAsJsonArray("variants");
        if (source == null || source.size() != VARIANT_COUNT) {
            throw new IllegalStateException("聚瓣瓣形不是 6 列");
        }
        Variant[] loaded = new Variant[VARIANT_COUNT];
        for (int index = 0; index < VARIANT_COUNT; index++) {
            loaded[index] = variant(source.get(index).getAsJsonArray());
        }
        return new PeachGatheredPetalsMesh(loaded);
    }

    private static Variant variant(JsonArray faces) {
        if (faces == null || faces.size() != 4) {
            throw new IllegalStateException("聚瓣折面不是四面");
        }
        Quad[] quads = new Quad[4];
        for (int index = 0; index < 4; index++) {
            quads[index] = quad(faces.get(index).getAsJsonArray());
        }
        return new Variant(quads);
    }

    private static Quad quad(JsonArray corners) {
        if (corners == null || corners.size() != 4) {
            throw new IllegalStateException("聚瓣面不是四边形");
        }
        float[] values = new float[20];
        float[] normal = new float[3];
        float[] positions = new float[12];
        for (int corner = 0; corner < 4; corner++) {
            JsonArray point = corners.get(corner).getAsJsonArray();
            if (point.size() != 5) {
                throw new IllegalStateException("聚瓣顶点不完整");
            }
            for (int axis = 0; axis < 5; axis++) {
                values[corner * 5 + axis] = point.get(axis).getAsFloat();
            }
            positions[corner * 3] = values[corner * 5];
            positions[corner * 3 + 1] = values[corner * 5 + 1];
            positions[corner * 3 + 2] = values[corner * 5 + 2];
        }
        normal(positions, normal);
        return new Quad(values, normal);
    }

    private static void normal(float[] corners, float[] output) {
        float edgeX = corners[3] - corners[0];
        float edgeY = corners[4] - corners[1];
        float edgeZ = corners[5] - corners[2];
        float otherX = corners[6] - corners[0];
        float otherY = corners[7] - corners[1];
        float otherZ = corners[8] - corners[2];
        float normalX = edgeY * otherZ - edgeZ * otherY;
        float normalY = edgeZ * otherX - edgeX * otherZ;
        float normalZ = edgeX * otherY - edgeY * otherX;
        float length = (float) Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (length < 1.0E-6F) {
            output[0] = 0.0F;
            output[1] = 1.0F;
            output[2] = 0.0F;
            return;
        }
        output[0] = normalX / length;
        output[1] = normalY / length;
        output[2] = normalZ / length;
    }

    public record Variant(Quad[] quads) {
    }

    public record Quad(float[] corners, float[] normal) {
    }
}
