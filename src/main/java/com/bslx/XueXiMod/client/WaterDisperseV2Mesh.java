package com.bslx.XueXiMod.client;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.visual.water.WaterDisperseV2Layout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.slf4j.Logger;

/**
 * 排澜 v2 确认版的分层水壳。顶面取同版底水和翻唇，侧面取水专用色板。
 * 缺文件或文件头不对时整次为空，不借用别的术式。
 */
public final class WaterDisperseV2Mesh {
    static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/water_disperse_v2.bin");
    static final ResourceLocation BED = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/water_disperse_v2_bed.png");
    static final ResourceLocation FOLD = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/water_disperse_v2_fold.png");
    static final ResourceLocation SIDES = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/water_disperse_v2_water_sides.png");
    private static final int FORMAT = 1;
    private static final int FRAME_COUNT = WaterDisperseV2Layout.FRAME_COUNT;
    private static final int SIDE_WIDTH = 64;
    private static final int SIDE_HEIGHT = 8;
    private static final int ATLAS_WIDTH = 432;
    private static final int ATLAS_HEIGHT = 160;
    private static final int CELL_WIDTH = 72;
    private static final int CELL_HEIGHT = 40;
    private static final int QUAD_BYTES = 33;
    private static final float MODEL_TO_BLOCK = 1.0F / 16.0F;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final WaterDisperseV2Mesh EMPTY = new WaterDisperseV2Mesh(
            new int[FRAME_COUNT + 1], ByteBuffer.allocate(0));
    private static volatile WaterDisperseV2Mesh cached;

    private final int[] frameOffsets;
    private final ByteBuffer quads;

    private WaterDisperseV2Mesh(int[] frameOffsets, ByteBuffer quads) {
        this.frameOffsets = frameOffsets;
        this.quads = quads;
    }

    static boolean available() {
        return current().quads.capacity() > 0;
    }

    static WaterDisperseV2Mesh current() {
        WaterDisperseV2Mesh held = cached;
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
            LOGGER.error("\u6392\u6f9c v2 \u786e\u8ba4\u7248\u7f51\u683c\u4e0d\u5728\u8d44\u6e90\u5305\u91cc {}", LOCATION);
            cached = EMPTY;
            return;
        }
        try {
            cached = decode(resource.get().open().readAllBytes());
        } catch (IOException | RuntimeException failure) {
            LOGGER.error("\u6392\u6f9c v2 \u786e\u8ba4\u7248\u7f51\u683c\u6ca1\u6709\u8bfb\u5165 {}", LOCATION, failure);
            cached = EMPTY;
        }
    }

    static WaterDisperseV2Mesh decode(byte[] packed) throws IOException {
        if (packed.length < 16 || packed[0] != 'W' || packed[1] != 'D' || packed[2] != 'V' || packed[3] != '2') {
            throw new IOException("\u6392\u6f9c v2 \u7f51\u683c\u5934\u4e0d\u5339\u914d");
        }
        ByteBuffer header = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        int format = header.getShort(4) & 0xFFFF;
        int frameCount = header.getShort(6) & 0xFFFF;
        int sideWidth = header.getShort(8) & 0xFFFF;
        int sideHeight = header.getShort(10) & 0xFFFF;
        int quadTotal = header.getInt(12);
        int tableBytes = 16 + frameCount * 2;
        if (format != FORMAT || frameCount != FRAME_COUNT || sideWidth != SIDE_WIDTH || sideHeight != SIDE_HEIGHT
                || quadTotal < 0 || packed.length != tableBytes + (long) quadTotal * QUAD_BYTES) {
            throw new IOException("\u6392\u6f9c v2 \u7f51\u683c\u5934\u65e0\u6548");
        }
        int[] frameOffsets = new int[frameCount + 1];
        int cursor = 0;
        for (int frameIndex = 0; frameIndex < frameCount; frameIndex++) {
            int quadCount = header.getShort(16 + frameIndex * 2) & 0xFFFF;
            if ((long) cursor + quadCount > quadTotal) {
                throw new IOException("\u6392\u6f9c v2 \u7f51\u683c\u5e27\u8d8a\u754c");
            }
            frameOffsets[frameIndex] = cursor;
            cursor += quadCount;
        }
        if (cursor != quadTotal) {
            throw new IOException("\u6392\u6f9c v2 \u7f51\u683c\u5e27\u6570\u4e0d\u9f50");
        }
        frameOffsets[frameCount] = quadTotal;
        ByteBuffer quads = ByteBuffer.allocateDirect(quadTotal * QUAD_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        quads.put(packed, tableBytes, quadTotal * QUAD_BYTES);
        quads.flip();
        return new WaterDisperseV2Mesh(frameOffsets, quads);
    }

    /** 可见帧从确认版 F02 开始。末格之后不再提交顶点。 */
    void draw(PoseStack pose, VertexConsumer bedConsumer, VertexConsumer foldConsumer,
              VertexConsumer sideConsumer, int frame, int packedLight) {
        if (frame < 0 || frame >= FRAME_COUNT || this.quads.capacity() == 0) {
            return;
        }
        int from = this.frameOffsets[frame];
        int until = this.frameOffsets[frame + 1];
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        int atlasColumn = (frame + 1) % 6;
        int atlasRow = (frame + 1) / 6;
        for (int quadIndex = from; quadIndex < until; quadIndex++) {
            int offset = quadIndex * QUAD_BYTES;
            int textureKind = this.quads.get(offset) & 0xFF;
            VertexConsumer consumer = textureKind == 0 ? bedConsumer : textureKind == 1 ? foldConsumer : sideConsumer;
            float[] normal = normalOf(offset);
            for (int corner = 0; corner < 4; corner++) {
                int cornerOffset = offset + 9 + corner * 6;
                float modelX = this.quads.getShort(cornerOffset) * MODEL_TO_BLOCK;
                float modelY = this.quads.getShort(cornerOffset + 2) * MODEL_TO_BLOCK;
                float modelZ = this.quads.getShort(cornerOffset + 4) * MODEL_TO_BLOCK;
                float[] texture = textureOf(offset, corner, atlasColumn, atlasRow);
                consumer.vertex(matrix, modelX, modelY, modelZ)
                        .color(255, 255, 255, 255)
                        .uv(texture[0], texture[1])
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(packedLight)
                        .normal(normalMatrix, normal[0], normal[1], normal[2])
                        .endVertex();
            }
        }
    }

    private float[] normalOf(int offset) {
        float firstX = this.quads.getShort(offset + 9);
        float firstY = this.quads.getShort(offset + 11);
        float firstZ = this.quads.getShort(offset + 13);
        float secondX = this.quads.getShort(offset + 15);
        float secondY = this.quads.getShort(offset + 17);
        float secondZ = this.quads.getShort(offset + 19);
        float thirdX = this.quads.getShort(offset + 21);
        float thirdY = this.quads.getShort(offset + 23);
        float thirdZ = this.quads.getShort(offset + 25);
        float edgeAX = secondX - firstX;
        float edgeAY = secondY - firstY;
        float edgeAZ = secondZ - firstZ;
        float edgeBX = thirdX - firstX;
        float edgeBY = thirdY - firstY;
        float edgeBZ = thirdZ - firstZ;
        float normalX = edgeAY * edgeBZ - edgeAZ * edgeBY;
        float normalY = edgeAZ * edgeBX - edgeAX * edgeBZ;
        float normalZ = edgeAX * edgeBY - edgeAY * edgeBX;
        float length = (float) Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (!(length > 1.0E-4F)) {
            return new float[] {0.0F, 1.0F, 0.0F};
        }
        return new float[] {normalX / length, normalY / length, normalZ / length};
    }

    private float[] textureOf(int offset, int corner, int atlasColumn, int atlasRow) {
        int textureKind = this.quads.get(offset) & 0xFF;
        if (textureKind == 2) {
            int tile = this.quads.getShort(offset + 1) & 0xFFFF;
            float left = (tile * 8 + 2) / (float) SIDE_WIDTH;
            float right = (tile * 8 + 6) / (float) SIDE_WIDTH;
            float top = 2.0F / SIDE_HEIGHT;
            float bottom = 6.0F / SIDE_HEIGHT;
            return switch (corner) {
                case 0 -> new float[] {left, bottom};
                case 1 -> new float[] {right, bottom};
                case 2 -> new float[] {right, top};
                default -> new float[] {left, top};
            };
        }
        int leftPixel = (this.quads.getShort(offset + 1) & 0xFFFF) + atlasColumn * CELL_WIDTH;
        int topPixel = (this.quads.getShort(offset + 3) & 0xFFFF) + atlasRow * CELL_HEIGHT;
        int rightPixel = (this.quads.getShort(offset + 5) & 0xFFFF) + atlasColumn * CELL_WIDTH;
        int bottomPixel = (this.quads.getShort(offset + 7) & 0xFFFF) + atlasRow * CELL_HEIGHT;
        float left = leftPixel / (float) ATLAS_WIDTH;
        float right = rightPixel / (float) ATLAS_WIDTH;
        float top = topPixel / (float) ATLAS_HEIGHT;
        float bottom = bottomPixel / (float) ATLAS_HEIGHT;
        boolean downward = this.quads.getShort(offset + 11) > this.quads.getShort(offset + 23);
        if (downward) {
            return switch (corner) {
                case 0 -> new float[] {left, bottom};
                case 1 -> new float[] {right, bottom};
                case 2 -> new float[] {right, top};
                default -> new float[] {left, top};
            };
        }
        return switch (corner) {
            case 0 -> new float[] {left, top};
            case 1 -> new float[] {right, top};
            case 2 -> new float[] {right, bottom};
            default -> new float[] {left, bottom};
        };
    }
}
