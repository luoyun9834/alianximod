package com.bslx.XueXiMod.client.action.tidebreak;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.zip.GZIPInputStream;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

/** 断潮 v13 的一道浅弧。33 个游戏 tick 各留一次位移、旋转和缩放，帧间不插值。 */
public final class TidebreakArcMesh {
    static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/water_yielding_ribbon_arc_v13.bin");
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/water_yielding_ribbon_arc_v13.png");
    private static final int FORMAT = 1;
    private static final int FRAME_COUNT = 33;
    private static final int VOXEL_COUNT = 53;
    private static final int TEXTURE_WIDTH = 24;
    private static final int TEXTURE_HEIGHT = 12;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final TidebreakArcMesh EMPTY = new TidebreakArcMesh(new float[0], new float[0]);
    private static volatile TidebreakArcMesh cached;

    private final float[] voxels;
    private final float[] frames;

    private TidebreakArcMesh(float[] voxels, float[] frames) {
        this.voxels = voxels;
        this.frames = frames;
    }

    static TidebreakArcMesh current() {
        TidebreakArcMesh held = cached;
        if (held != null) {
            return held;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return EMPTY;
        }
        publish(minecraft.getResourceManager());
        held = cached;
        return held == null ? EMPTY : held;
    }

    public static void publish(ResourceManager resourceManager) {
        if (resourceManager == null) {
            cached = EMPTY;
            return;
        }
        Optional<Resource> resource = resourceManager.getResource(LOCATION);
        if (resource.isEmpty()) {
            LOGGER.error("断潮浅弧网格不在资源包里 {}", LOCATION);
            cached = EMPTY;
            return;
        }
        try (InputStream stream = resource.get().open()) {
            cached = decode(stream.readAllBytes());
        } catch (IOException | RuntimeException failure) {
            LOGGER.error("断潮浅弧网格没有读入 {}", LOCATION, failure);
            cached = EMPTY;
        }
    }

    static TidebreakArcMesh decode(byte[] packed) throws IOException {
        if (packed.length < 8 || packed[0] != 'D' || packed[1] != 'C' || packed[2] != '1' || packed[3] != '3') {
            throw new IOException("断潮浅弧网格头不匹配");
        }
        byte[] decoded;
        try (InputStream input = new GZIPInputStream(new ByteArrayInputStream(packed, 4, packed.length - 4))) {
            decoded = input.readAllBytes();
        }
        int expected = 10 + VOXEL_COUNT * 40 + FRAME_COUNT * 40;
        if (decoded.length != expected) {
            throw new IOException("断潮浅弧网格长度不符");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(decoded))) {
            if (input.readUnsignedShort() != FORMAT || input.readUnsignedShort() != FRAME_COUNT
                    || input.readUnsignedShort() != VOXEL_COUNT
                    || input.readUnsignedShort() != TEXTURE_WIDTH
                    || input.readUnsignedShort() != TEXTURE_HEIGHT) {
                throw new IOException("断潮浅弧网格头无效");
            }
            float[] voxels = new float[VOXEL_COUNT * 10];
            for (int index = 0; index < voxels.length; index++) {
                voxels[index] = input.readFloat();
            }
            float[] frames = new float[FRAME_COUNT * 10];
            for (int index = 0; index < frames.length; index++) {
                frames[index] = input.readFloat();
            }
            if (input.read() >= 0) {
                throw new IOException("断潮浅弧网格尾部多余");
            }
            return new TidebreakArcMesh(voxels, frames);
        }
    }

    int frameCount() {
        return frames.length == 0 ? 0 : FRAME_COUNT;
    }

    int voxelCount() {
        return voxels.length == 0 ? 0 : VOXEL_COUNT;
    }

    boolean visible(int frame) {
        if (frame < 0 || frame >= frameCount()) {
            return false;
        }
        int start = frame * 10 + 7;
        return Math.abs(frames[start]) > 1.0E-4F
                && Math.abs(frames[start + 1]) > 1.0E-4F
                && Math.abs(frames[start + 2]) > 1.0E-4F;
    }

    float frameValue(int frame, int index) {
        return frames[frame * 10 + index];
    }

    float voxelValue(int voxel, int index) {
        return voxels[voxel * 10 + index];
    }
}
