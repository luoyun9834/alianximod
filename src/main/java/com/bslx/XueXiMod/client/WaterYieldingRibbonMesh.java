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
 * 确认版断潮一次施放的紧凑四边形。位置按 1/64 格保存，读出后直接变成格。
 * 贴图坐标按 1/128 像素保存。文件按原生 20 tick/s 保留 33 帧，帧间不插值。
 */
public final class WaterYieldingRibbonMesh {
    static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/water_yielding_ribbon_a02.bin");
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/water_yielding_ribbon.png");
    private static final int FORMAT = 1;
    private static final int FRAME_COUNT = 33;
    private static final int ATLAS_WIDTH = 128;
    private static final int ATLAS_HEIGHT = 96;
    private static final int QUAD_STRIDE = 41;
    private static final float POSITION_SCALE = 1024.0F;
    private static final float TEXTURE_SCALE = 128.0F;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final WaterYieldingRibbonMesh EMPTY = new WaterYieldingRibbonMesh(
            new int[FRAME_COUNT + 1], new byte[0]);
    private static volatile WaterYieldingRibbonMesh cached;

    private final int[] frameOffsets;
    private final byte[] quads;

    private WaterYieldingRibbonMesh(int[] frameOffsets, byte[] quads) {
        this.frameOffsets = frameOffsets;
        this.quads = quads;
    }

    static WaterYieldingRibbonMesh current() {
        WaterYieldingRibbonMesh held = cached;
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
            LOGGER.error("断潮确认版网格不在资源包里 {}", LOCATION);
            cached = EMPTY;
            return;
        }
        try (InputStream stream = resource.get().open();
             BufferedInputStream buffered = new BufferedInputStream(stream)) {
            cached = decode(buffered.readAllBytes());
        } catch (IOException | RuntimeException failure) {
            LOGGER.error("断潮确认版网格没有读入 {}", LOCATION, failure);
            cached = EMPTY;
        }
    }

    static WaterYieldingRibbonMesh decode(byte[] packed) throws IOException {
        if (packed.length < 8
                || packed[0] != 'D' || packed[1] != 'C' || packed[2] != '0' || packed[3] != '2') {
            throw new IOException("断潮确认版网格头不匹配");
        }
        byte[] decoded = decodedPayload(packed);
        if (decoded.length < 12 + FRAME_COUNT * 2) {
            throw new IOException("断潮确认版网格头无效");
        }
        int format = unsignedShort(decoded, 0);
        int frameCount = unsignedShort(decoded, 2);
        int atlasWidth = unsignedShort(decoded, 4);
        int atlasHeight = unsignedShort(decoded, 6);
        int plainTotal = signedInt(decoded, 8);
        boolean plain = acceptsTotal(plainTotal)
                && payloadLength(12, frameCount, plainTotal) == decoded.length;
        boolean paddedCandidate = decoded.length >= 14 + FRAME_COUNT * 2
                && decoded[8] == 0 && decoded[9] == 0;
        int paddedTotal = paddedCandidate ? signedInt(decoded, 10) : -1;
        boolean padded = paddedCandidate && acceptsTotal(paddedTotal)
                && payloadLength(14, frameCount, paddedTotal) == decoded.length;
        if (format != FORMAT || frameCount != FRAME_COUNT
                || atlasWidth != ATLAS_WIDTH || atlasHeight != ATLAS_HEIGHT
                || plain == padded) {
            throw new IOException("断潮确认版网格头无效");
        }
        int quadTotal = padded ? paddedTotal : plainTotal;
        int frameTable = padded ? 14 : 12;
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(decoded))) {
            input.skipNBytes(frameTable);
            int[] frameOffsets = new int[frameCount + 1];
            int cursor = 0;
            for (int frameIndex = 0; frameIndex < frameCount; frameIndex++) {
                int quadCount = input.readUnsignedShort();
                if ((long) cursor + quadCount > quadTotal) {
                    throw new IOException("断潮确认版网格帧越界");
                }
                frameOffsets[frameIndex] = cursor;
                cursor += quadCount;
            }
            frameOffsets[frameCount] = cursor;
            if (cursor != quadTotal) {
                throw new IOException("断潮确认版网格数量不一致");
            }
            byte[] quads = new byte[quadTotal * QUAD_STRIDE];
            for (int quadIndex = 0; quadIndex < quadTotal; quadIndex++) {
                int quadStart = quadIndex * QUAD_STRIDE;
                int lane = input.readUnsignedByte();
                if (lane > 1) {
                    throw new IOException("断潮确认版网格分路无效");
                }
                quads[quadStart] = (byte) lane;
                for (int valueIndex = 0; valueIndex < 20; valueIndex++) {
                    int encoded = input.readShort();
                    int valueStart = quadStart + 1 + valueIndex * 2;
                    quads[valueStart] = (byte) (encoded >> 8);
                    quads[valueStart + 1] = (byte) encoded;
                }
            }
            if (input.read() >= 0) {
                throw new IOException("断潮确认版网格尾部多余");
            }
            return new WaterYieldingRibbonMesh(frameOffsets, quads);
        }
    }

    private static boolean acceptsTotal(int quadTotal) {
        return quadTotal >= 0 && quadTotal <= 100_000;
    }

    private static long payloadLength(int headerLength, int frameCount, int quadTotal) {
        return headerLength + frameCount * 2L + (long) quadTotal * QUAD_STRIDE;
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
        int limit = 100_000 * QUAD_STRIDE + 256;
        try (InputStream input = new GZIPInputStream(
                new ByteArrayInputStream(packed, 4, packed.length - 4))) {
            byte[] decoded = input.readNBytes(limit + 1);
            if (decoded.length > limit) {
                throw new IOException("断潮确认版网格头无效");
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

    /** 远水为 0，近水为 1。刀闪和水花跟着同侧水身。 */
    int shore(int quadIndex) {
        return this.quads[quadIndex * QUAD_STRIDE] & 0xFF;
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
