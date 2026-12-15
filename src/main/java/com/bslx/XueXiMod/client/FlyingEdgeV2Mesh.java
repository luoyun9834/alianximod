package com.bslx.XueXiMod.client;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.visual.sword.FlyingEdgeV2Layout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.slf4j.Logger;

/**
 * 飞锋 v2 确认版效果网格。顶点相对锋尖，尾迹沿负 X。
 * 只含主锋和三道余痕，缺文件时什么都不画。
 */
public final class FlyingEdgeV2Mesh {
    static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/flying_edge_v2.bin");
    static final ResourceLocation HEAD = texture("head.png");
    static final ResourceLocation WAKE_UPPER = texture("wake_upper.png");
    static final ResourceLocation WAKE_LOWER = texture("wake_lower.png");
    static final ResourceLocation WAKE_THREAD = texture("wake_thread.png");
    static final ResourceLocation PALM = texture("palm.png");
    private static final int PARTS = 4;
    private static final int HEADER_BYTES = 16;
    private static final int QUAD_BYTES = 81;
    private static final float MODEL_UNIT = (float) (1.0D / FlyingEdgeV2Layout.MODEL_UNITS_PER_BLOCK);
    private static final ResourceLocation[] TEXTURES = { HEAD, WAKE_UPPER, WAKE_LOWER, WAKE_THREAD };
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final FlyingEdgeV2Mesh EMPTY = new FlyingEdgeV2Mesh(new int[PARTS + 1], ByteBuffer.allocate(0));
    private static volatile FlyingEdgeV2Mesh cached;

    private final int[] partOffsets;
    private final ByteBuffer quads;

    private FlyingEdgeV2Mesh(int[] partOffsets, ByteBuffer quads) {
        this.partOffsets = partOffsets;
        this.quads = quads;
    }

    static boolean available() {
        return current().quads.capacity() > 0;
    }

    static FlyingEdgeV2Mesh current() {
        FlyingEdgeV2Mesh held = cached;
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
            LOGGER.error("飞锋 v2 确认版网格不在资源包里 {}", LOCATION);
            cached = EMPTY;
            return;
        }
        try {
            cached = decode(resource.get().open().readAllBytes());
        } catch (IOException | RuntimeException failure) {
            LOGGER.error("飞锋 v2 确认版网格没有读入 {}", LOCATION, failure);
            cached = EMPTY;
        }
    }

    static FlyingEdgeV2Mesh decode(byte[] packed) throws IOException {
        if (packed.length < HEADER_BYTES || packed[0] != 'F' || packed[1] != 'E' || packed[2] != 'V' || packed[3] != '2') {
            throw new IOException("飞锋 v2 网格头不匹配");
        }
        ByteBuffer header = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        int format = header.getShort(4) & 0xFFFF;
        int quadTotal = header.getShort(6) & 0xFFFF;
        if (format != 1 || packed.length != HEADER_BYTES + (long) quadTotal * QUAD_BYTES) {
            throw new IOException("飞锋 v2 网格头无效");
        }
        int[] partOffsets = new int[PARTS + 1];
        int cursor = 0;
        for (int partIndex = 0; partIndex < PARTS; partIndex++) {
            int quadCount = header.getShort(8 + partIndex * 2) & 0xFFFF;
            if ((long) cursor + quadCount > quadTotal) {
                throw new IOException("飞锋 v2 网格分件越界");
            }
            partOffsets[partIndex] = cursor;
            cursor += quadCount;
        }
        if (cursor != quadTotal) {
            throw new IOException("飞锋 v2 网格分件数不齐");
        }
        partOffsets[PARTS] = quadTotal;
        ByteBuffer quads = ByteBuffer.allocateDirect(quadTotal * QUAD_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        quads.put(packed, HEADER_BYTES, quadTotal * QUAD_BYTES);
        quads.flip();
        return new FlyingEdgeV2Mesh(partOffsets, quads);
    }

    /**
     * 以锋尖为原点向后展开。lengthScale 同时截短长度、高度和厚度。
     * 每个分件使用自己的硬边贴图，同一贴图的面连续提交。
     */
    void draw(PoseStack pose, PartConsumer parts, double lengthScale) {
        if (parts == null || this.quads.capacity() == 0 || !Double.isFinite(lengthScale) || lengthScale <= 0.0D) {
            return;
        }
        float scale = (float) Math.min(1.0D, lengthScale);
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        for (int partIndex = 0; partIndex < PARTS; partIndex++) {
            VertexConsumer consumer = parts.consumer(TEXTURES[partIndex]);
            if (consumer == null) {
                continue;
            }
            int from = this.partOffsets[partIndex];
            int until = this.partOffsets[partIndex + 1];
            for (int quadIndex = from; quadIndex < until; quadIndex++) {
                drawQuad(consumer, matrix, normal, quadIndex, scale);
            }
        }
    }

    private void drawQuad(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal, int quadIndex, float scale) {
        int offset = quadIndex * QUAD_BYTES + 1;
        for (int corner = 0; corner < 4; corner++) {
            int cornerOffset = offset + corner * 20;
            float modelX = this.quads.getFloat(cornerOffset) * scale;
            float modelY = this.quads.getFloat(cornerOffset + 4) * scale;
            float modelZ = this.quads.getFloat(cornerOffset + 8) * scale;
            float textureU = halfToFloat(this.quads.getShort(cornerOffset + 12));
            float textureV = halfToFloat(this.quads.getShort(cornerOffset + 14));
            consumer.vertex(matrix, modelX * MODEL_UNIT, modelY * MODEL_UNIT, modelZ * MODEL_UNIT)
                    .color(255, 255, 255, 255)
                    .uv(textureU, textureV)
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(LightTexture.FULL_BRIGHT)
                    .normal(normal, 0.0F, 0.0F, 1.0F)
                    .endVertex();
        }
        for (int corner = 3; corner >= 0; corner--) {
            int cornerOffset = offset + corner * 20;
            float modelX = this.quads.getFloat(cornerOffset) * scale;
            float modelY = this.quads.getFloat(cornerOffset + 4) * scale;
            float modelZ = this.quads.getFloat(cornerOffset + 8) * scale;
            float textureU = halfToFloat(this.quads.getShort(cornerOffset + 12));
            float textureV = halfToFloat(this.quads.getShort(cornerOffset + 14));
            consumer.vertex(matrix, modelX * MODEL_UNIT, modelY * MODEL_UNIT, modelZ * MODEL_UNIT)
                    .color(255, 255, 255, 255)
                    .uv(textureU, textureV)
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(LightTexture.FULL_BRIGHT)
                    .normal(normal, 0.0F, 0.0F, -1.0F)
                    .endVertex();
        }
    }

    private static float halfToFloat(short packed) {
        int bits = packed & 0xFFFF;
        int sign = (bits & 0x8000) << 16;
        int exponent = (bits >>> 10) & 0x1F;
        int mantissa = bits & 0x3FF;
        int floatBits;
        if (exponent == 0) {
            if (mantissa == 0) {
                floatBits = sign;
            } else {
                exponent = 1;
                while ((mantissa & 0x400) == 0) {
                    mantissa <<= 1;
                    exponent--;
                }
                mantissa &= 0x3FF;
                floatBits = sign | ((exponent + (127 - 15)) << 23) | (mantissa << 13);
            }
        } else if (exponent == 31) {
            floatBits = sign | 0x7F800000 | (mantissa << 13);
        } else {
            floatBits = sign | ((exponent + (127 - 15)) << 23) | (mantissa << 13);
        }
        return Float.intBitsToFloat(floatBits);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/effect/flying_edge_v2/" + name);
    }

    interface PartConsumer {
        VertexConsumer consumer(ResourceLocation texture);
    }
}
