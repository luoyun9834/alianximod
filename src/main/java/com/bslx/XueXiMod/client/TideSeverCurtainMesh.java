package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.zip.GZIPInputStream;

/**
 * 薄水切确认版水幕。位置按 1/64 格、贴图按 1/128 像素保存，
 * 49 帧覆盖 0 到 960 毫秒，帧间不插值。
 */
public final class TideSeverCurtainMesh {
    static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/tide_sever_reverse_upcut_v1r6.bin");
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/tide_sever_reverse_upcut_v1r6.png");
    private static final int FORMAT = 1;
    private static final int FRAME_COUNT = 49;
    private static final int ATLAS_WIDTH = 192;
    private static final int ATLAS_HEIGHT = 48;
    private static final int QUAD_STRIDE = 41;
    private static final float POSITION_SCALE = 1024.0F;
    private static final float TEXTURE_SCALE = 128.0F;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final TideSeverCurtainMesh EMPTY = new TideSeverCurtainMesh(
            new int[FRAME_COUNT + 1], new byte[0]);
    private static volatile TideSeverCurtainMesh cached;

    private final int[] frameOffsets;
    private final byte[] quads;

    private TideSeverCurtainMesh(int[] frameOffsets, byte[] quads) {
        this.frameOffsets = frameOffsets;
        this.quads = quads;
    }

    static TideSeverCurtainMesh current() {
        TideSeverCurtainMesh held = cached;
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

    static void publish(ResourceManager resourceManager) {
        if (resourceManager == null) {
            cached = EMPTY;
            return;
        }
        Optional<Resource> resource = resourceManager.getResource(LOCATION);
        if (resource.isEmpty()) {
            LOGGER.error("薄水切确认版水幕不在资源包里 {}", LOCATION);
            cached = EMPTY;
            return;
        }
        try (InputStream stream = resource.get().open();
             BufferedInputStream buffered = new BufferedInputStream(stream)) {
            cached = decode(buffered.readAllBytes());
        } catch (IOException | RuntimeException failure) {
            LOGGER.error("薄水切确认版水幕没有读入 {}", LOCATION, failure);
            cached = EMPTY;
        }
    }

    static TideSeverCurtainMesh decode(byte[] packed) throws IOException {
        if (packed.length < 8 || packed[0] != 'T' || packed[1] != 'S' || packed[2] != '0' || packed[3] != '6') {
            throw new IOException("薄水切确认版水幕头不匹配");
        }
        byte[] decoded = decodedPayload(packed);
        if (decoded.length < 12 + FRAME_COUNT * 2) {
            throw new IOException("薄水切确认版水幕头无效");
        }
        int format = unsignedShort(decoded, 0);
        int frameCount = unsignedShort(decoded, 2);
        int atlasWidth = unsignedShort(decoded, 4);
        int atlasHeight = unsignedShort(decoded, 6);
        int quadTotal = signedInt(decoded, 8);
        if (format != FORMAT || frameCount != FRAME_COUNT
                || atlasWidth != ATLAS_WIDTH || atlasHeight != ATLAS_HEIGHT
                || quadTotal < 0 || quadTotal > 20_000
                || payloadLength(quadTotal) != decoded.length) {
            throw new IOException("薄水切确认版水幕头无效");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(decoded))) {
            input.skipNBytes(12);
            int[] frameOffsets = new int[frameCount + 1];
            int cursor = 0;
            for (int frameIndex = 0; frameIndex < frameCount; frameIndex++) {
                int quadCount = input.readUnsignedShort();
                if ((long) cursor + quadCount > quadTotal) {
                    throw new IOException("薄水切确认版水幕帧越界");
                }
                frameOffsets[frameIndex] = cursor;
                cursor += quadCount;
            }
            frameOffsets[frameCount] = cursor;
            if (cursor != quadTotal) {
                throw new IOException("薄水切确认版水幕数量不一致");
            }
            byte[] quads = new byte[quadTotal * QUAD_STRIDE];
            for (int quadIndex = 0; quadIndex < quadTotal; quadIndex++) {
                int quadStart = quadIndex * QUAD_STRIDE;
                int lane = input.readUnsignedByte();
                if (lane != 0) {
                    throw new IOException("薄水切确认版水幕分路无效");
                }
                quads[quadStart] = 0;
                for (int valueIndex = 0; valueIndex < 20; valueIndex++) {
                    int encoded = input.readShort();
                    int valueStart = quadStart + 1 + valueIndex * 2;
                    quads[valueStart] = (byte) (encoded >> 8);
                    quads[valueStart + 1] = (byte) encoded;
                }
            }
            if (input.read() >= 0) {
                throw new IOException("薄水切确认版水幕尾部多余");
            }
            return new TideSeverCurtainMesh(frameOffsets, quads);
        }
    }

    private static long payloadLength(int quadTotal) {
        return 12L + FRAME_COUNT * 2L + (long) quadTotal * QUAD_STRIDE;
    }

    private static int unsignedShort(byte[] decoded, int offset) {
        return ((decoded[offset] & 0xFF) << 8) | (decoded[offset + 1] & 0xFF);
    }

    private static int signedInt(byte[] decoded, int offset) {
        return ((decoded[offset] & 0xFF) << 24)
                | ((decoded[offset + 1] & 0xFF) << 16)
                | ((decoded[offset + 2] & 0xFF) << 8)
                | (decoded[offset + 3] & 0xFF);
    }

    private static byte[] decodedPayload(byte[] packed) throws IOException {
        int limit = 20_000 * QUAD_STRIDE + 256;
        try (InputStream input = new GZIPInputStream(new ByteArrayInputStream(packed, 4, packed.length - 4))) {
            byte[] decoded = input.readNBytes(limit + 1);
            if (decoded.length > limit) {
                throw new IOException("薄水切确认版水幕头无效");
            }
            return decoded;
        }
    }

    int frameCount() {
        return FRAME_COUNT;
    }

    int quadCount(int frameIndex) {
        if (frameIndex < 0 || frameIndex >= FRAME_COUNT) {
            return 0;
        }
        return this.frameOffsets[frameIndex + 1] - this.frameOffsets[frameIndex];
    }

    int quadOffset(int frameIndex) {
        if (frameIndex < 0 || frameIndex >= FRAME_COUNT) {
            return 0;
        }
        return this.frameOffsets[frameIndex];
    }

    float component(int quadIndex, int cornerIndex, int axis) {
        int valueStart = quadIndex * QUAD_STRIDE + 1 + (cornerIndex * 5 + axis) * 2;
        int encoded = (this.quads[valueStart] << 8) | (this.quads[valueStart + 1] & 0xFF);
        if (axis < 3) {
            return encoded / POSITION_SCALE;
        }
        float pixels = encoded / TEXTURE_SCALE;
        return pixels / (axis == 3 ? ATLAS_WIDTH : ATLAS_HEIGHT);
    }
}
