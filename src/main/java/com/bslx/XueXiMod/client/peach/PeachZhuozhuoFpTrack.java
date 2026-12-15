package com.bslx.XueXiMod.client.peach;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoFpMath.Document;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoFpMath.Frame;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

/** 读取灼灼桃花第一人称四式运行轨。采样本身不依赖客户端。 */
public final class PeachZhuozhuoFpTrack {
    public static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "actions/peach_zhuozhuo_fp_v1.json");
    private static final Logger LOGGER = LogUtils.getLogger();
    private static Document loaded;
    private static ResourceManager loadedManager;
    private static ResourceManager failedManager;

    private PeachZhuozhuoFpTrack() {
    }

    public static void invalidate() {
        loaded = null;
        loadedManager = null;
        failedManager = null;
    }

    public static Frame sample(String clip, boolean leftHand, double seconds) {
        Document document = current();
        return document == null ? null : document.sample(clip, leftHand, seconds);
    }

    public static float duration(String clip) {
        Document document = current();
        return document == null ? 0.0F : document.duration(clip);
    }

    public static float fps() {
        Document document = current();
        return document == null ? 40.0F : document.fps();
    }

    public static float[] artBind(boolean leftHand) {
        Document document = current();
        return document == null ? null : document.artBind(leftHand);
    }

    public static PeachZhuozhuoFpMath.Skin skin() {
        Document document = current();
        return document == null ? null : document.skin();
    }

    private static Document current() {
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
            return loaded;
        } catch (RuntimeException | IOException failure) {
            loaded = null;
            loadedManager = null;
            failedManager = manager;
            LOGGER.warn("Peach fp track unreadable: {}", failure.toString());
            return null;
        }
    }

    private static Document read(ResourceManager manager) throws IOException {
        try (InputStream input = manager.getResource(LOCATION).orElseThrow(
                () -> new IOException("missing " + LOCATION)).open()) {
            return PeachZhuozhuoFpMath.parse(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
    }
}
