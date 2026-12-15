package com.bslx.XueXiMod.animation.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;

/**
 * 读随模组分发的版本化索引。缺字段、数组结构、重复条目、缺轨道和不支持的骨架或挂点只拒绝当前条目。
 * 只有全部校验通过后才占用动作 ID，坏条目不会遮住后面的有效同 ID 条目。
 */
public final class SkeletalActionIndex {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            "xueximod", "actions/skeletal-actions.json");
    public static final int FORMAT = 1;

    private SkeletalActionIndex() {
    }

    public static List<SkeletalActionBinding> read(InputStream input, TrackProbe tracks) throws IOException {
        if (input == null || tracks == null) {
            throw new IllegalArgumentException("skeletal action index is missing");
        }
        JsonElement parsed;
        try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            parsed = JsonParser.parseReader(reader);
        }
        if (!parsed.isJsonObject()) {
            throw new IllegalArgumentException("skeletal action index must be an object");
        }
        JsonObject root = parsed.getAsJsonObject();
        if (!root.has("format") || !root.get("format").isJsonPrimitive() || !root.get("format").getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("skeletal action index format is missing");
        }
        if (root.get("format").getAsInt() != FORMAT) {
            throw new IllegalArgumentException("skeletal action index format is unsupported");
        }
        if (!root.has("actions") || !root.get("actions").isJsonArray()) {
            throw new IllegalArgumentException("skeletal action index must contain an action array");
        }
        JsonArray actions = root.getAsJsonArray("actions");
        if (actions.isEmpty()) {
            throw new IllegalArgumentException("skeletal action index is empty");
        }
        List<SkeletalActionBinding> bindings = new ArrayList<>();
        Map<ResourceLocation, SkeletalActionBinding> seen = new LinkedHashMap<>();
        for (JsonElement entry : actions) {
            SkeletalActionBinding binding;
            try {
                binding = readEntry(entry, tracks);
            } catch (RuntimeException failure) {
                LOGGER.warn("骨骼动作索引跳过一条：{}", failure.getMessage());
                continue;
            }
            try {
                if (!binding.supportedArmature() || !binding.rightPalmMount()) {
                    throw new IllegalArgumentException("unsupported armature or mount");
                }
                binding.definition();
            } catch (RuntimeException failure) {
                LOGGER.warn("骨骼动作索引跳过不支持的骨架或挂点：{}，{}", binding.actionId(), failure.getMessage());
                continue;
            }
            if (seen.putIfAbsent(binding.actionId(), binding) != null) {
                LOGGER.warn("骨骼动作索引跳过重复条目：{}", binding.actionId());
                continue;
            }
            bindings.add(binding);
        }
        if (bindings.isEmpty()) {
            throw new IllegalArgumentException("skeletal action index contains no usable action");
        }
        return List.copyOf(bindings);
    }

    private static SkeletalActionBinding readEntry(JsonElement entry, TrackProbe tracks) {
        if (entry == null || !entry.isJsonObject()) {
            throw new IllegalArgumentException("skeletal action entry must be an object");
        }
        JsonObject object = entry.getAsJsonObject();
        Map<String, Object> fields = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> field : object.entrySet()) {
            fields.put(field.getKey(), valueOf(field.getValue(), field.getKey()));
        }
        if (!fields.containsKey("track")) {
            throw new IllegalArgumentException("track must be text");
        }
        Object trackValue = fields.remove("track");
        if (!(trackValue instanceof String trackText)) {
            throw new IllegalArgumentException("track must be text");
        }
        ResourceLocation trackLocation = ResourceLocation.tryParse(trackText.trim());
        if (trackLocation == null || !"xueximod".equals(trackLocation.getNamespace())
                || !trackLocation.getPath().startsWith("actions/") || !trackLocation.getPath().endsWith(".json")) {
            throw new IllegalArgumentException("track location is unsupported");
        }
        if (!tracks.available(trackLocation)) {
            throw new IllegalArgumentException("track is missing: " + trackLocation);
        }
        return SkeletalActionBinding.read(fields, trackLocation);
    }

    private static Object valueOf(JsonElement element, String label) {
        if (element == null || element.isJsonNull()) {
            throw new IllegalArgumentException(label + " is missing");
        }
        if (element.isJsonObject()) {
            Map<String, Object> nested = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> field : element.getAsJsonObject().entrySet()) {
                nested.put(field.getKey(), valueOf(field.getValue(), label));
            }
            return nested;
        }
        if (element.isJsonArray()) {
            List<Object> values = new ArrayList<>();
            for (JsonElement child : element.getAsJsonArray()) {
                values.add(valueOf(child, label));
            }
            return values;
        }
        if (!element.isJsonPrimitive()) {
            throw new IllegalArgumentException(label + " has an unsupported value");
        }
        if (element.getAsJsonPrimitive().isBoolean()) {
            return element.getAsBoolean();
        }
        if (element.getAsJsonPrimitive().isNumber()) {
            return element.getAsDouble();
        }
        if (element.getAsJsonPrimitive().isString()) {
            return element.getAsString();
        }
        throw new IllegalArgumentException(label + " has an unsupported value");
    }

    @FunctionalInterface
    public interface TrackProbe {
        boolean available(ResourceLocation trackLocation);
    }
}
