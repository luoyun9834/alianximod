package com.bslx.XueXiMod.animation.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;

/**
 * 发行资源和开发夹具共用的文件读取。只认 xueximod 命名空间下的 actions JSON。
 */
public final class SkeletalActionFiles {
    private SkeletalActionFiles() {
    }

    public static List<SkeletalActionBinding> load(Path resourceRoot) throws IOException {
        if (resourceRoot == null) {
            throw new IllegalArgumentException("skeletal resource root is missing");
        }
        Path indexPath = resourceRoot.resolve(pathOf(SkeletalActionIndex.LOCATION));
        try (InputStream input = Files.newInputStream(indexPath)) {
            List<SkeletalActionBinding> bindings = SkeletalActionCatalog.load(
                    input,
                    trackLocation -> Files.isRegularFile(resourceRoot.resolve(pathOf(trackLocation))));
            validateTrackDurations(resourceRoot, bindings);
            return bindings;
        }
    }

    public static List<SkeletalActionBinding> loadPackaged() throws IOException {
        ClassLoader loader = SkeletalActionFiles.class.getClassLoader();
        String indexPath = pathOf(SkeletalActionIndex.LOCATION);
        try (InputStream input = loader.getResourceAsStream(indexPath)) {
            if (input == null) {
                throw new IOException("packaged skeletal action index is missing");
            }
            return SkeletalActionCatalog.load(input, trackLocation -> loader.getResource(pathOf(trackLocation)) != null);
        }
    }

    public static void registerLoaded(List<SkeletalActionBinding> bindings, String sourceLabel) {
        SkeletalActionCatalog.register(bindings, sourceLabel);
    }

    public static String pathOf(ResourceLocation location) {
        if (location == null || !"xueximod".equals(location.getNamespace())) {
            throw new IllegalArgumentException("skeletal resource location is unsupported");
        }
        return "assets/" + location.getNamespace() + "/" + location.getPath();
    }

    public static Map<ResourceLocation, String> tracks(List<SkeletalActionBinding> bindings) {
        Map<ResourceLocation, String> tracks = new LinkedHashMap<>();
        List<SkeletalActionBinding> safeBindings = bindings == null ? List.of() : bindings;
        for (SkeletalActionBinding binding : new ArrayList<>(safeBindings)) {
            tracks.put(binding.actionId(), binding.trackLocation().toString());
        }
        return tracks;
    }

    private static void validateTrackDurations(Path resourceRoot, List<SkeletalActionBinding> bindings) throws IOException {
        for (SkeletalActionBinding binding : bindings) {
            try (InputStream input = Files.newInputStream(resourceRoot.resolve(pathOf(binding.trackLocation())))) {
                JsonElement parsed = JsonParser.parseReader(
                        new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8));
                if (!parsed.isJsonObject() || !parsed.getAsJsonObject().has("duration")) {
                    throw new IllegalArgumentException("skeletal track duration is missing");
                }
                float duration = parsed.getAsJsonObject().get("duration").getAsFloat();
                if (!Float.isFinite(duration) || Math.abs(duration - binding.durationSeconds()) > 0.002F) {
                    throw new IllegalArgumentException("skeletal track duration does not match the action");
                }
            }
        }
    }
}
