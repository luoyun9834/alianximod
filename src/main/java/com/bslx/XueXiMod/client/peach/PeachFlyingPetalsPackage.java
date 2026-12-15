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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 只读取确认版六槽包。道场、人物和镜头都不进入运行。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PeachFlyingPetalsPackage {
    public static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/peach_flying_petals/feihua_v1.zip");
    public static final int SLOT_COUNT = 6;
    private static PeachFlyingPetalsPackage current;
    private static boolean failed;
    private final Slot[] slots;

    private PeachFlyingPetalsPackage(Slot[] slots) {
        this.slots = slots;
    }

    @SubscribeEvent
    public static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((preparationBarrier, resourceManager, preparationsProfiler,
                                      reloadProfiler, backgroundExecutor, gameExecutor) ->
                preparationBarrier.wait(null).thenRunAsync(() -> invalidate(), gameExecutor));
    }

    public static void invalidate() {
        current = null;
        failed = false;
    }

    public static PeachFlyingPetalsPackage current() {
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

    public Slot slot(int index) {
        return index < 0 || index >= this.slots.length ? null : this.slots[index];
    }

    private static PeachFlyingPetalsPackage load(ResourceManager resources) {
        Resource resource = resources.getResource(LOCATION).orElseThrow(
                () -> new IllegalStateException("飞花运行包缺失"));
        String text = null;
        try (InputStream stream = resource.open(); ZipInputStream zip = new ZipInputStream(stream)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if ("feihua_v1.json".equals(entry.getName())) {
                    text = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                    break;
                }
            }
        } catch (Exception failure) {
            throw new IllegalStateException("飞花运行包无法读取", failure);
        }
        if (text == null) {
            throw new IllegalStateException("飞花运行包没有六槽数据");
        }
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        JsonArray slots = root.getAsJsonArray("slots");
        if (slots == null || slots.size() != SLOT_COUNT) {
            throw new IllegalStateException("飞花槽数不是 6");
        }
        Slot[] loaded = new Slot[SLOT_COUNT];
        for (int index = 0; index < SLOT_COUNT; index++) {
            loaded[index] = slot(slots.get(index).getAsJsonObject(), index + 1);
        }
        return new PeachFlyingPetalsPackage(loaded);
    }

    private static Slot slot(JsonObject object, int expectedId) {
        if (object.get("id").getAsInt() != expectedId) {
            throw new IllegalStateException("飞花槽序不连续");
        }
        double[] ground = vector(object.getAsJsonArray("groundOffset"), 3);
        Quad[] quads = quads(object.getAsJsonArray("quads"));
        double[][] gather = keys(object.getAsJsonArray("gather"));
        double[][] flight = keys(object.getAsJsonArray("flight"));
        double[][] impact = keys(object.getAsJsonArray("impact"));
        double[][] scale = pairs(object.getAsJsonArray("impactScale"));
        if (quads.length != 4 || gather.length < 2 || flight.length < 2 || impact.length < 2 || scale.length < 2) {
            throw new IllegalStateException("飞花槽数据不完整");
        }
        return new Slot(ground, quads, gather, flight, impact, scale);
    }

    private static Quad[] quads(JsonArray source) {
        Quad[] quads = new Quad[source == null ? 0 : source.size()];
        for (int index = 0; index < quads.length; index++) {
            JsonArray corners = source.get(index).getAsJsonArray();
            if (corners.size() != 4) {
                throw new IllegalStateException("飞花面不是四边形");
            }
            double[] values = new double[20];
            for (int corner = 0; corner < 4; corner++) {
                double[] point = vector(corners.get(corner).getAsJsonArray(), 5);
                System.arraycopy(point, 0, values, corner * 5, 5);
            }
            quads[index] = new Quad(values, PeachFlyingPetalsMath.faceNormal(values));
        }
        return quads;
    }

    private static double[][] keys(JsonArray source) {
        double[][] keys = new double[source == null ? 0 : source.size()][];
        for (int index = 0; index < keys.length; index++) {
            keys[index] = vector(source.get(index).getAsJsonArray(), 7);
        }
        return keys;
    }

    private static double[][] pairs(JsonArray source) {
        double[][] pairs = new double[source == null ? 0 : source.size()][];
        for (int index = 0; index < pairs.length; index++) {
            pairs[index] = vector(source.get(index).getAsJsonArray(), 2);
        }
        return pairs;
    }

    private static double[] vector(JsonArray source, int size) {
        if (source == null || source.size() < size) {
            throw new IllegalStateException("飞花数组长度不足");
        }
        double[] values = new double[size];
        for (int index = 0; index < size; index++) {
            JsonElement element = source.get(index);
            values[index] = element.getAsDouble();
            if (!Double.isFinite(values[index])) {
                throw new IllegalStateException("飞花数值非有限");
            }
        }
        return values;
    }

    public record Slot(double[] groundOffset, Quad[] quads, double[][] gather, double[][] flight,
                       double[][] impact, double[][] impactScale) {
    }

    public record Quad(double[] corners, double[] normal) {
    }
}
