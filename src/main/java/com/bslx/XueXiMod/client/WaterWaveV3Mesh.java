package com.bslx.XueXiMod.client;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.slf4j.Logger;

/**
 * 浪 v3 确认版的两档方块壳。顶点已经烘成确认姿态，运行时只选帧和实扣比例。
 * 缺文件或文件头不对时两档都空，不借用别的术式网格。
 */
public final class WaterWaveV3Mesh {
    static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/water_wave_v3.bin");
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/water_wave_v3_surface.png");
    private static final int FORMAT = 1;
    private static final int FRAME_COUNT = 36;
    private static final int ATLAS = 64;
    private static final int QUAD_BYTES = 41;
    private static final float MODEL_TO_BLOCK = 1.0F / 256.0F;
    private static final float TEXEL_TO_ATLAS = 1.0F / 1024.0F;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final WaterWaveV3Mesh EMPTY = new WaterWaveV3Mesh(new int[FRAME_COUNT + 1], ByteBuffer.allocate(0));
    private static volatile WaterWaveV3Mesh cached;

    private final int[] frameOffsets;
    private final ByteBuffer quads;

    private WaterWaveV3Mesh(int[] frameOffsets, ByteBuffer quads) {
        this.frameOffsets = frameOffsets;
        this.quads = quads;
    }

    static boolean available() {
        return current().quads.capacity() > 0;
    }

    static WaterWaveV3Mesh current() {
        WaterWaveV3Mesh held = cached;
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
            LOGGER.error("\u6d6a v3 \u786e\u8ba4\u7248\u7f51\u683c\u4e0d\u5728\u8d44\u6e90\u5305\u91cc {}", LOCATION);
            cached = EMPTY;
            return;
        }
        try {
            cached = decode(resource.get().open().readAllBytes());
        } catch (IOException | RuntimeException failure) {
            LOGGER.error("\u6d6a v3 \u786e\u8ba4\u7248\u7f51\u683c\u6ca1\u6709\u8bfb\u5165 {}", LOCATION, failure);
            cached = EMPTY;
        }
    }

    static WaterWaveV3Mesh decode(byte[] packed) throws IOException {
        if (packed.length < 16 || packed[0] != 'W' || packed[1] != 'W' || packed[2] != 'V' || packed[3] != '3') {
            throw new IOException("\u6d6a v3 \u7f51\u683c\u5934\u4e0d\u5339\u914d");
        }
        ByteBuffer header = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        int format = header.getShort(4) & 0xFFFF;
        int frameCount = header.getShort(6) & 0xFFFF;
        int atlasWidth = header.getShort(8) & 0xFFFF;
        int atlasHeight = header.getShort(10) & 0xFFFF;
        int quadTotal = header.getInt(12);
        int tableBytes = 16 + frameCount * 2;
        if (format != FORMAT || frameCount != FRAME_COUNT || atlasWidth != ATLAS || atlasHeight != ATLAS
                || quadTotal < 0 || packed.length != tableBytes + (long) quadTotal * QUAD_BYTES) {
            throw new IOException("\u6d6a v3 \u7f51\u683c\u5934\u65e0\u6548");
        }
        int[] frameOffsets = new int[frameCount + 1];
        int cursor = 0;
        for (int frameIndex = 0; frameIndex < frameCount; frameIndex++) {
            int quadCount = header.getShort(16 + frameIndex * 2) & 0xFFFF;
            if ((long) cursor + quadCount > quadTotal) {
                throw new IOException("\u6d6a v3 \u7f51\u683c\u5e27\u8d8a\u754c");
            }
            frameOffsets[frameIndex] = cursor;
            cursor += quadCount;
        }
        if (cursor != quadTotal) {
            throw new IOException("\u6d6a v3 \u7f51\u683c\u5e27\u6570\u4e0d\u9f50");
        }
        frameOffsets[frameCount] = quadTotal;
        ByteBuffer quads = ByteBuffer.allocateDirect(quadTotal * QUAD_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        quads.put(packed, tableBytes, quadTotal * QUAD_BYTES);
        quads.flip();
        return new WaterWaveV3Mesh(frameOffsets, quads);
    }

    /** 小浪在前 17 帧，大浪在后 17 帧。透明尾帧不提交顶点。 */
    void draw(PoseStack pose, VertexConsumer consumer, int frame, boolean large) {
        if (frame < 0 || frame >= 17 || this.quads.capacity() == 0) {
            return;
        }
        int frameIndex = large ? frame + 18 : frame;
        int from = this.frameOffsets[frameIndex];
        int until = this.frameOffsets[frameIndex + 1];
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        for (int quadIndex = from; quadIndex < until; quadIndex++) {
            int offset = quadIndex * QUAD_BYTES;
            int normalCode = this.quads.get(offset) & 0xFF;
            float normalX = normalCode == 0 ? 1.0F : normalCode == 1 ? -1.0F : 0.0F;
            float normalY = normalCode == 2 ? 1.0F : normalCode == 3 ? -1.0F : 0.0F;
            float normalZ = normalCode == 4 ? 1.0F : normalCode == 5 ? -1.0F : 0.0F;
            for (int corner = 0; corner < 4; corner++) {
                int cornerOffset = offset + 1 + corner * 10;
                float modelX = this.quads.getShort(cornerOffset) * MODEL_TO_BLOCK;
                float modelY = this.quads.getShort(cornerOffset + 2) * MODEL_TO_BLOCK;
                float modelZ = this.quads.getShort(cornerOffset + 4) * MODEL_TO_BLOCK;
                float textureU = (this.quads.getShort(cornerOffset + 6) & 0xFFFF) * TEXEL_TO_ATLAS;
                float textureV = (this.quads.getShort(cornerOffset + 8) & 0xFFFF) * TEXEL_TO_ATLAS;
                consumer.vertex(matrix, modelX, modelY, modelZ)
                        .color(255, 255, 255, 255)
                        .uv(textureU, textureV)
                        .overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                        .uv2(net.minecraft.client.renderer.LightTexture.FULL_BRIGHT)
                        .normal(normalMatrix, normalX, normalY, normalZ)
                        .endVertex();
            }
        }
    }
}
