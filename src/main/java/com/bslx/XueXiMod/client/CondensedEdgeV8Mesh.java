package com.bslx.XueXiMod.client;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.visual.sword.CondensedEdgeV8Layout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.slf4j.Logger;

/**
 * 凝锋 v8 的四件网格。顶点相对锋尖，尾沿负 X。
 * 主锋只跟随携带组，上下尾先绕各自铰点，再套携带组。
 */
public final class CondensedEdgeV8Mesh {
    static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "models/effect/condensed_edge_v8.bin");
    static final ResourceLocation GLINT = texture("section_palette.png");
    static final ResourceLocation KEEL = texture("edge.png");
    static final ResourceLocation BACK = texture("back.png");
    static final ResourceLocation UNDER = texture("under.png");
    private static final int PARTS = 4;
    private static final int HEADER_BYTES = 16;
    private static final int TRIANGLE_BYTES = 49;
    private static final float MODEL_UNIT = (float) (1.0D / CondensedEdgeV8Layout.MODEL_UNITS_PER_BLOCK);
    private static final float[] BACK_HINGE = {-33.48F, 0.0412F, 0.50675F};
    private static final float[] UNDER_HINGE = {-31.32F, -3.58293F, 3.90186F};
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final CondensedEdgeV8Mesh EMPTY = new CondensedEdgeV8Mesh(new int[PARTS + 1], ByteBuffer.allocate(0));
    private static volatile CondensedEdgeV8Mesh cached;

    private final int[] partOffsets;
    private final ByteBuffer triangles;

    private CondensedEdgeV8Mesh(int[] partOffsets, ByteBuffer triangles) {
        this.partOffsets = partOffsets;
        this.triangles = triangles;
    }

    static boolean available() {
        return current().triangles.capacity() > 0;
    }

    static CondensedEdgeV8Mesh current() {
        CondensedEdgeV8Mesh held = cached;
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
            LOGGER.error("凝锋 v8 网格不在资源包里 {}", LOCATION);
            cached = EMPTY;
            return;
        }
        try {
            cached = decode(resource.get().open().readAllBytes());
        } catch (IOException | RuntimeException failure) {
            LOGGER.error("凝锋 v8 网格没有读入 {}", LOCATION, failure);
            cached = EMPTY;
        }
    }

    static CondensedEdgeV8Mesh decode(byte[] packed) throws IOException {
        if (packed.length < HEADER_BYTES || packed[0] != 'C' || packed[1] != 'E' || packed[2] != 'V' || packed[3] != '8') {
            throw new IOException("凝锋 v8 网格头不匹配");
        }
        ByteBuffer header = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
        int format = header.getShort(4) & 0xFFFF;
        int triangleTotal = header.getShort(6) & 0xFFFF;
        if (format != 1 || packed.length != HEADER_BYTES + (long) triangleTotal * TRIANGLE_BYTES) {
            throw new IOException("凝锋 v8 网格头无效");
        }
        int[] partOffsets = new int[PARTS + 1];
        int cursor = 0;
        for (int partIndex = 0; partIndex < PARTS; partIndex++) {
            int triangleCount = header.getShort(8 + partIndex * 2) & 0xFFFF;
            if ((long) cursor + triangleCount > triangleTotal) {
                throw new IOException("凝锋 v8 网格分件越界");
            }
            partOffsets[partIndex] = cursor;
            cursor += triangleCount;
        }
        if (cursor != triangleTotal) {
            throw new IOException("凝锋 v8 网格分件数不齐");
        }
        partOffsets[PARTS] = triangleTotal;
        ByteBuffer triangles = ByteBuffer.allocateDirect(triangleTotal * TRIANGLE_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        triangles.put(packed, HEADER_BYTES, triangleTotal * TRIANGLE_BYTES);
        triangles.flip();
        return new CondensedEdgeV8Mesh(partOffsets, triangles);
    }

    /**
     * 以锋尖为原点向后展开。主锋只吃携带组比例；尾先绕铰点，再吃同一比例。
     * 远端超过当前锋尖的部分不提交，终止时不会画到接触面后面。
     */
    void draw(PoseStack pose, PartConsumer parts, double flightSeconds, double visibleLengthBlocks,
              Level level, Vec3 camera) {
        if (parts == null || this.triangles.capacity() == 0 || !Double.isFinite(flightSeconds) || flightSeconds < 0.0D) {
            return;
        }
        float carrierLength = (float) CondensedEdgeV8Layout.lengthScale(flightSeconds);
        float carrierCross = (float) CondensedEdgeV8Layout.crossScale(flightSeconds);
        float limit = (float) (Double.isFinite(visibleLengthBlocks) ? Math.max(0.0D, visibleLengthBlocks) : 0.0D);
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        for (int partIndex = 0; partIndex < PARTS; partIndex++) {
            if (partIndex == 0) {
                continue;
            }
            int from = this.partOffsets[partIndex];
            int until = this.partOffsets[partIndex + 1];
            for (int triangleIndex = from; triangleIndex < until; triangleIndex++) {
                drawFlightTriangle(parts, matrix, normal, triangleIndex, partIndex,
                        flightSeconds, carrierLength, carrierCross, limit, level, pose, camera);
            }
        }
    }

    void drawGlint(PoseStack pose, PartConsumer parts, double scale, int packedLight) {
        if (parts == null || this.triangles.capacity() == 0 || !Double.isFinite(scale) || scale <= 0.001D) {
            return;
        }
        VertexConsumer color = parts.consumer(GLINT);
        if (color == null) {
            return;
        }
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        float held = (float) Math.min(1.0D, scale);
        for (int triangleIndex = this.partOffsets[0]; triangleIndex < this.partOffsets[1]; triangleIndex++) {
            drawHeldTriangle(parts, matrix, normal, triangleIndex, held, packedLight);
        }
    }

    private void drawFlightTriangle(PartConsumer parts, Matrix4f matrix, Matrix3f normal,
                                      int triangleIndex, int partIndex, double flightSeconds,
                                      float carrierLength, float carrierCross, float limit,
                                      Level level, PoseStack pose, Vec3 camera) {
        drawTriangle(parts, matrix, normal, triangleIndex, partIndex, false, flightSeconds,
                carrierLength, carrierCross, limit, level, pose, camera, Integer.MIN_VALUE);
    }

    private void drawHeldTriangle(PartConsumer parts, Matrix4f matrix, Matrix3f normal,
                                  int triangleIndex, float scale, int packedLight) {
        drawTriangle(parts, matrix, normal, triangleIndex, 0, true, 0.0D,
                scale, scale, Float.MAX_VALUE, null, null, null, packedLight);
    }

    private void drawTriangle(PartConsumer parts, Matrix4f matrix, Matrix3f normal,
                              int triangleIndex, int partIndex, boolean handMounted, double flightSeconds,
                              float carrierLength, float carrierCross, float limit,
                              Level level, PoseStack pose, Vec3 camera, int heldLight) {
        int offset = triangleIndex * TRIANGLE_BYTES;
        int slot = this.triangles.get(offset) & 0xFF;
        VertexConsumer color = parts.consumer(textureForSlot(slot));
        if (color == null) {
            return;
        }
        float[] placed = new float[12];
        float normalX = 0.0F;
        float normalY = 0.0F;
        float normalZ = 1.0F;
        boolean visible = true;
        for (int corner = 0; corner < 3; corner++) {
            int cornerOffset = offset + 1 + corner * 16;
            float sourceX = this.triangles.getFloat(cornerOffset);
            float sourceY = this.triangles.getFloat(cornerOffset + 4);
            float sourceZ = this.triangles.getFloat(cornerOffset + 8);
            if (handMounted) {
                float artX = sourceX;
                float artY = sourceY;
                float artZ = sourceZ;
                sourceX = -artZ;
                sourceY = artX;
                sourceZ = artY;
            }
            float[] point = place(partIndex, flightSeconds,
                    sourceX, sourceY, sourceZ,
                    carrierLength, carrierCross);
            placed[corner * 4] = point[0];
            placed[corner * 4 + 1] = point[1];
            placed[corner * 4 + 2] = point[2];
            if (!handMounted && !(point[0] <= 0.05F && -point[0] <= limit + 0.02F)) {
                visible = false;
            }
        }
        if (!visible) {
            return;
        }
        float edgeOneX = placed[4] - placed[0];
        float edgeOneY = placed[5] - placed[1];
        float edgeOneZ = placed[6] - placed[2];
        float edgeTwoX = placed[8] - placed[0];
        float edgeTwoY = placed[9] - placed[1];
        float edgeTwoZ = placed[10] - placed[2];
        float rawX = edgeOneY * edgeTwoZ - edgeOneZ * edgeTwoY;
        float rawY = edgeOneZ * edgeTwoX - edgeOneX * edgeTwoZ;
        float rawZ = edgeOneX * edgeTwoY - edgeOneY * edgeTwoX;
        float rawLength = (float) Math.sqrt(rawX * rawX + rawY * rawY + rawZ * rawZ);
        if (rawLength > 0.000001F) {
            normalX = rawX / rawLength;
            normalY = rawY / rawLength;
            normalZ = rawZ / rawLength;
        }
        int packedLight = heldLight == Integer.MIN_VALUE
                ? packedLight(level, pose, camera, centroid(placed), normalX, normalY, normalZ)
                : heldLight;
        for (int pass = 0; pass < 2; pass++) {
            float facing = pass == 0 ? 1.0F : -1.0F;
            int[] order = pass == 0 ? new int[] {0, 1, 2, 2} : new int[] {2, 1, 0, 0};
            for (int corner : order) {
                int cornerOffset = offset + 1 + corner * 16;
                float textureU = halfToFloat(this.triangles.getShort(cornerOffset + 12));
                float textureV = halfToFloat(this.triangles.getShort(cornerOffset + 14));
                submit(color, matrix, normal, placed[corner * 4], placed[corner * 4 + 1], placed[corner * 4 + 2],
                        textureU, textureV, normalX * facing, normalY * facing, normalZ * facing, packedLight);
            }
        }
    }

    private static float[] centroid(float[] placed) {
        return new float[] {
                (placed[0] + placed[4] + placed[8]) / 3.0F,
                (placed[1] + placed[5] + placed[9]) / 3.0F,
                (placed[2] + placed[6] + placed[10]) / 3.0F
        };
    }

    private static int packedLight(Level level, PoseStack pose, Vec3 camera, float[] local,
                                   float normalX, float normalY, float normalZ) {
        if (level == null || pose == null || camera == null || local == null) {
            return LightTexture.FULL_BRIGHT;
        }
        Vec3 point = CondensedEdgeV8Renderer.worldPoint(pose, camera,
                local[0] * MODEL_UNIT, local[1] * MODEL_UNIT, local[2] * MODEL_UNIT);
        Vec3 facing = CondensedEdgeV8Renderer.worldNormal(pose, normalX, normalY, normalZ);
        BlockPos position = BlockPos.containing(point);
        int here = LevelRenderer.getLightColor(level, position);
        int ahead = LevelRenderer.getLightColor(level, BlockPos.containing(
                point.x + facing.x * 0.12D, point.y + facing.y * 0.12D, point.z + facing.z * 0.12D));
        return brighter(here, ahead);
    }

    private static int brighter(int first, int second) {
        int block = Math.max(first & 0xFFFF, second & 0xFFFF);
        int sky = Math.max((first >>> 16) & 0xFFFF, (second >>> 16) & 0xFFFF);
        return (sky << 16) | block;
    }

    private static float[] place(int partIndex, double flightSeconds, float xValue, float yValue, float zValue,
                                 float carrierLength, float carrierCross) {
        if (partIndex >= 2) {
            float[] hinge = partIndex == 2 ? BACK_HINGE : UNDER_HINGE;
            boolean upper = partIndex == 2;
            float hingeLength = (float) CondensedEdgeV8Layout.tailLength(flightSeconds, upper);
            float hingeCross = (float) CondensedEdgeV8Layout.tailCross(flightSeconds, upper);
            float roll = (float) Math.toRadians(CondensedEdgeV8Layout.tailRollDegrees(flightSeconds, upper));
            float localX = (xValue - hinge[0]) * hingeLength;
            float localY = (yValue - hinge[1]) * hingeCross;
            float localZ = (zValue - hinge[2]) * hingeCross;
            float rolledY = localY * (float) Math.cos(roll) - localZ * (float) Math.sin(roll);
            float rolledZ = localY * (float) Math.sin(roll) + localZ * (float) Math.cos(roll);
            xValue = hinge[0] + localX;
            yValue = hinge[1] + rolledY;
            zValue = hinge[2] + rolledZ;
        }
        return new float[] {xValue * carrierLength, yValue * carrierCross, zValue * carrierCross};
    }

    private static ResourceLocation textureForSlot(int slot) {
        return switch (slot) {
            case 4 -> BACK;
            case 5 -> UNDER;
            case 6 -> KEEL;
            case 7 -> GLINT;
            default -> null;
        };
    }

    private static void submit(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                               float xValue, float yValue, float zValue, float textureU, float textureV,
                               float normalX, float normalY, float normalZ, int packedLight) {
        consumer.vertex(matrix, xValue * MODEL_UNIT, yValue * MODEL_UNIT, zValue * MODEL_UNIT)
                .color(255, 255, 255, 255)
                .uv(textureU, textureV)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(normal, normalX, normalY, normalZ)
                .endVertex();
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
        return ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/effect/condensed_edge_v8/" + name);
    }

    interface PartConsumer {
        VertexConsumer consumer(ResourceLocation texture);
    }
}
