package com.bslx.XueXiMod.client;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.domain.motion.DomainMotionPreview;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.slf4j.Logger;

/** 组合水龙卷 v7r1。水体跟随实际柱体，足沫只跟真实插值足点。 */
public final class VortexTornadoV7r1Mesh {
    private static final ResourceLocation LOCATION = new ResourceLocation(
            XueXiMod.MOD_ID, "models/effect/water_vortex_v7r1.bin");
    private static final ResourceLocation SURGE = new ResourceLocation(XueXiMod.MOD_ID, "textures/domain/surge_v7r1.png");
    private static final ResourceLocation SPRAY = new ResourceLocation(XueXiMod.MOD_ID, "textures/domain/spray_v7r1.png");
    private static final ResourceLocation FOOT = new ResourceLocation(XueXiMod.MOD_ID, "textures/domain/zuoxi_v7r1.png");
    private static final float UNIT = 1.0F / 16.0F;
    private static final float SOURCE_RADIUS = 40.0F;
    private static final float SOURCE_HEIGHT = 96.0F;
    private static final float SOCKET_ANCHOR = 42.0F;
    private static final int SOCKET_BONE = 1;
    private static final int NO_PARENT = 0xFFFF;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile Tornado cached;

    private VortexTornadoV7r1Mesh() {
    }

    static void draw(MultiBufferSource.BufferSource buffers, Matrix4f matrix, Matrix3f normalMatrix,
                     double bodyRadius, double columnHeight, float seconds, ClientLevel level,
                     double axisX, double bottom, double axisZ, UUID hostId) {
        Tornado tornado = current();
        if (tornado == null) {
            return;
        }
        float scaleRadius = (float) (bodyRadius * 16.0D / SOURCE_RADIUS);
        float scaleHeight = (float) (columnHeight * 16.0D / SOURCE_HEIGHT);
        tornado.pose(seconds);
        VertexConsumer surge = buffers.getBuffer(WorldFxMaterial.lit(SURGE));
        VertexConsumer spray = buffers.getBuffer(WorldFxMaterial.lit(SPRAY));
        tornado.drawWater(surge, spray, matrix, normalMatrix, scaleRadius, scaleHeight);
        List<UUID> roots = DomainMotionPreview.controlledRoots(hostId);
        if (roots.isEmpty()) {
            return;
        }
        AABB query = new AABB(axisX - 16.0D, bottom - 4.0D, axisZ - 16.0D,
                axisX + 16.0D, bottom + columnHeight + 4.0D, axisZ + 16.0D);
        List<Entity> found = level.getEntities((Entity) null, query, candidate -> roots.contains(candidate.getUUID()));
        if (found.isEmpty()) {
            return;
        }
        VertexConsumer sprayFoot = buffers.getBuffer(WorldFxMaterial.lit(SPRAY));
        VertexConsumer mist = buffers.getBuffer(WorldFxMaterial.lit(FOOT));
        float partial = Minecraft.getInstance().getFrameTime();
        for (Entity carried : found) {
            Vec3 sole = interpolatedSole(carried, partial);
            tornado.drawFoot(sprayFoot, mist, matrix, normalMatrix,
                    (float) ((sole.x - axisX) * 16.0D),
                    (float) ((sole.y - bottom) * 16.0D),
                    (float) ((sole.z - axisZ) * 16.0D));
        }
    }

    private static Vec3 interpolatedSole(Entity entity, float partial) {
        double x = Mth.lerp(partial, entity.xo, entity.getX());
        double y = Mth.lerp(partial, entity.yo, entity.getY());
        double z = Mth.lerp(partial, entity.zo, entity.getZ());
        return new Vec3(x, y, z);
    }

    private static Tornado current() {
        Tornado held = cached;
        if (held != null) {
            return held.available() ? held : null;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return null;
        }
        publish(minecraft.getResourceManager());
        held = cached;
        return held != null && held.available() ? held : null;
    }

    private static void publish(ResourceManager resources) {
        if (resources == null) {
            cached = Tornado.EMPTY;
            return;
        }
        Optional<Resource> resource = resources.getResource(LOCATION);
        if (resource.isEmpty()) {
            cached = Tornado.EMPTY;
            return;
        }
        try {
            byte[] bytes = resource.get().open().readAllBytes();
            cached = Tornado.decode(bytes);
        } catch (IOException | RuntimeException failure) {
            LOGGER.warn("水龙卷 v7r1 网格无法读取", failure);
            cached = Tornado.EMPTY;
        }
    }

    private static final class Tornado {
        private static final Tornado EMPTY = new Tornado(new Bone[0], new float[0], new int[0], new int[0], new Quad[0]);
        private final Bone[] bones;
        private final float[] local;
        private final int[] vertexBones;
        private final boolean[] footBone;
        private final int[] parents;
        private final int[] order;
        private final Quad[] quads;
        private final float[] posed;

        private Tornado(Bone[] bones, float[] vertices, int[] vertexBones, int[] parents, Quad[] quads) {
            this.bones = bones;
            this.local = vertices;
            this.vertexBones = vertexBones;
            this.footBone = footBones(parents);
            this.parents = parents;
            this.order = resolve(parents);
            this.quads = quads;
            this.posed = new float[vertices.length];
        }

        private boolean available() {
            return quads.length > 0;
        }

        private void pose(float seconds) {
            for (int index : order) {
                bones[index].transform(seconds, parents[index] == NO_PARENT ? null : bones[parents[index]].matrix);
            }
            if (bones.length <= SOCKET_BONE) {
                return;
            }
            float[] inverse = inverse(bones[SOCKET_BONE].matrix);
            for (int index = 0; index < vertexBones.length; index++) {
                float[] basis = bones[vertexBones[index]].matrix;
                float x = local[index * 3];
                float y = local[index * 3 + 1];
                float z = local[index * 3 + 2];
                float worldX = basis[0] * x + basis[1] * y + basis[2] * z + basis[3];
                float worldY = basis[4] * x + basis[5] * y + basis[6] * z + basis[7];
                float worldZ = basis[8] * x + basis[9] * y + basis[10] * z + basis[11];
                if (footBone[vertexBones[index]]) {
                    posed[index * 3] = inverse[0] * worldX + inverse[1] * worldY + inverse[2] * worldZ + inverse[3];
                    posed[index * 3 + 1] = inverse[4] * worldX + inverse[5] * worldY + inverse[6] * worldZ + inverse[7]
                            - SOCKET_ANCHOR;
                    posed[index * 3 + 2] = inverse[8] * worldX + inverse[9] * worldY + inverse[10] * worldZ + inverse[11];
                } else {
                    posed[index * 3] = worldX;
                    posed[index * 3 + 1] = worldY;
                    posed[index * 3 + 2] = worldZ;
                }
            }
        }

        private void drawWater(VertexConsumer surge, VertexConsumer spray, Matrix4f view, Matrix3f normals,
                               float scaleRadius, float scaleHeight) {
            for (Quad quad : quads) {
                if (quad.slot > 1 || footBone[vertexBones[quad.vertices[0]]]) {
                    continue;
                }
                VertexConsumer consumer = quad.slot == 0 ? surge : spray;
                write(consumer, view, normals, quad, 0.0F, 0.0F, 0.0F, scaleRadius, scaleHeight, scaleRadius);
            }
        }

        private void drawFoot(VertexConsumer spray, VertexConsumer mist, Matrix4f view, Matrix3f normals,
                              float soleX, float soleY, float soleZ) {
            for (Quad quad : quads) {
                if (footBone[vertexBones[quad.vertices[0]]]) {
                    VertexConsumer consumer = quad.slot == 2 ? mist : spray;
                    write(consumer, view, normals, quad, soleX, soleY, soleZ, 1.0F, 1.0F, 1.0F);
                }
            }
        }

        private void write(VertexConsumer consumer, Matrix4f view, Matrix3f normals, Quad quad,
                           float shiftX, float shiftY, float shiftZ,
                           float scaleX, float scaleY, float scaleZ) {
            float[] normal = faceNormal(quad, shiftX, shiftY, shiftZ, scaleX, scaleY, scaleZ);
            for (int corner = 0; corner < 4; corner++) {
                int vertex = quad.vertices[corner] * 3;
                float x = (posed[vertex] + shiftX) * scaleX * UNIT;
                float y = (posed[vertex + 1] + shiftY) * scaleY * UNIT;
                float z = (posed[vertex + 2] + shiftZ) * scaleZ * UNIT;
                consumer.vertex(view, x, y, z).color(255, 255, 255, 255)
                        .uv(quad.u[corner], quad.v[corner]).overlayCoords(0).uv2(0x00F000F0)
                        .normal(normals, normal[0], normal[1], normal[2]).endVertex();
            }
            for (int corner = 3; corner >= 0; corner--) {
                int vertex = quad.vertices[corner] * 3;
                float x = (posed[vertex] + shiftX) * scaleX * UNIT;
                float y = (posed[vertex + 1] + shiftY) * scaleY * UNIT;
                float z = (posed[vertex + 2] + shiftZ) * scaleZ * UNIT;
                consumer.vertex(view, x, y, z).color(255, 255, 255, 255)
                        .uv(quad.u[corner], quad.v[corner]).overlayCoords(0).uv2(0x00F000F0)
                        .normal(normals, -normal[0], -normal[1], -normal[2]).endVertex();
            }
        }

        private float[] faceNormal(Quad quad, float shiftX, float shiftY, float shiftZ,
                                   float scaleX, float scaleY, float scaleZ) {
            int first = quad.vertices[0] * 3;
            int second = quad.vertices[1] * 3;
            int third = quad.vertices[2] * 3;
            float ax = (posed[second] - posed[first]) * scaleX;
            float ay = (posed[second + 1] - posed[first + 1]) * scaleY;
            float az = (posed[second + 2] - posed[first + 2]) * scaleZ;
            float bx = (posed[third] - posed[first]) * scaleX;
            float by = (posed[third + 1] - posed[first + 1]) * scaleY;
            float bz = (posed[third + 2] - posed[first + 2]) * scaleZ;
            float nx = ay * bz - az * by;
            float ny = az * bx - ax * bz;
            float nz = ax * by - ay * bx;
            float length = Mth.sqrt(nx * nx + ny * ny + nz * nz);
            if (length < 1.0E-5F) {
                return new float[] {0.0F, 1.0F, 0.0F};
            }
            return new float[] {nx / length, ny / length, nz / length};
        }

        private static Tornado decode(byte[] bytes) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            if (buffer.remaining() < 6 || buffer.getInt() != 0x52375657) {
                throw new IllegalArgumentException("水龙卷网格标记不符");
            }
            int boneCount = buffer.getShort() & 0xFFFF;
            Bone[] bones = new Bone[boneCount];
            int[] parents = new int[boneCount];
            for (int index = 0; index < boneCount; index++) {
                parents[index] = buffer.getShort() & 0xFFFF;
                float[] origin = {buffer.getFloat(), buffer.getFloat(), buffer.getFloat()};
                float[] base = {buffer.getFloat(), buffer.getFloat(), buffer.getFloat()};
                float[][] rotation = readKeys(buffer);
                float[][] position = readKeys(buffer);
                float[][] scale = readKeys(buffer);
                bones[index] = new Bone(origin, base, rotation, position, scale);
            }
            int vertexCount = buffer.getInt();
            float[] vertices = new float[vertexCount * 3];
            int[] vertexBones = new int[vertexCount];
            for (int index = 0; index < vertexCount; index++) {
                vertexBones[index] = buffer.getShort() & 0xFFFF;
                vertices[index * 3] = buffer.getFloat();
                vertices[index * 3 + 1] = buffer.getFloat();
                vertices[index * 3 + 2] = buffer.getFloat();
            }
            int quadCount = buffer.getInt();
            Quad[] quads = new Quad[quadCount];
            for (int index = 0; index < quadCount; index++) {
                int flags = buffer.get() & 0xFF;
                int[] ids = {buffer.getInt(), buffer.getInt(), buffer.getInt(), buffer.getInt()};
                float[] u = new float[4];
                float[] v = new float[4];
                for (int corner = 0; corner < 4; corner++) {
                    u[corner] = (buffer.getShort() & 0xFFFF) / 65535.0F;
                    v[corner] = (buffer.getShort() & 0xFFFF) / 65535.0F;
                }
                quads[index] = new Quad(flags & 3, ids, u, v);
            }
            if (buffer.hasRemaining()) {
                throw new IllegalArgumentException("水龙卷网格长度不符");
            }
            Tornado tornado = new Tornado(bones, vertices, vertexBones, parents, quads);
            return tornado;
        }

        private static float[] inverse(float[] matrix) {
            float a00 = matrix[0];
            float a01 = matrix[1];
            float a02 = matrix[2];
            float tx = matrix[3];
            float a10 = matrix[4];
            float a11 = matrix[5];
            float a12 = matrix[6];
            float ty = matrix[7];
            float a20 = matrix[8];
            float a21 = matrix[9];
            float a22 = matrix[10];
            float tz = matrix[11];
            float det = a00 * (a11 * a22 - a12 * a21) - a01 * (a10 * a22 - a12 * a20) + a02 * (a10 * a21 - a11 * a20);
            float i00 = (a11 * a22 - a12 * a21) / det;
            float i01 = (a02 * a21 - a01 * a22) / det;
            float i02 = (a01 * a12 - a02 * a11) / det;
            float i10 = (a12 * a20 - a10 * a22) / det;
            float i11 = (a00 * a22 - a02 * a20) / det;
            float i12 = (a02 * a10 - a00 * a12) / det;
            float i20 = (a10 * a21 - a11 * a20) / det;
            float i21 = (a01 * a20 - a00 * a21) / det;
            float i22 = (a00 * a11 - a01 * a10) / det;
            return new float[] {i00, i01, i02, -(i00 * tx + i01 * ty + i02 * tz),
                    i10, i11, i12, -(i10 * tx + i11 * ty + i12 * tz),
                    i20, i21, i22, -(i20 * tx + i21 * ty + i22 * tz)};
        }

        private static int[] resolve(int[] parents) {
            int[] order = new int[parents.length];
            boolean[] placed = new boolean[parents.length];
            int cursor = 0;
            while (cursor < order.length) {
                boolean progressed = false;
                for (int index = 0; index < parents.length; index++) {
                    if (placed[index]) {
                        continue;
                    }
                    int parent = parents[index];
                    if (parent != NO_PARENT && (parent >= parents.length || !placed[parent])) {
                        continue;
                    }
                    order[cursor++] = index;
                    placed[index] = true;
                    progressed = true;
                }
                if (!progressed) {
                    throw new IllegalArgumentException("水龙卷骨骼层级无法解析");
                }
            }
            return order;
        }

        private static boolean[] footBones(int[] parents) {
            boolean[] foot = new boolean[parents.length];
            if (parents.length <= SOCKET_BONE) {
                return foot;
            }
            boolean changed = true;
            while (changed) {
                changed = false;
                for (int index = 0; index < parents.length; index++) {
                    if (!foot[index] && parents[index] != NO_PARENT && (parents[index] == SOCKET_BONE || foot[parents[index]])) {
                        foot[index] = true;
                        changed = true;
                    }
                }
            }
            return foot;
        }

        private static float[][] readKeys(ByteBuffer buffer) {
            int count = buffer.getShort() & 0xFFFF;
            float[][] keys = new float[count][4];
            for (int index = 0; index < count; index++) {
                keys[index][0] = buffer.getFloat();
                keys[index][1] = buffer.getFloat();
                keys[index][2] = buffer.getFloat();
                keys[index][3] = buffer.getFloat();
            }
            return keys;
        }
    }

    private static final class Bone {
        private final float[] origin;
        private final float[] base;
        private final float[][] rotation;
        private final float[][] position;
        private final float[][] scale;
        private final float[] matrix = new float[12];

        private Bone(float[] origin, float[] base, float[][] rotation, float[][] position, float[][] scale) {
            this.origin = origin;
            this.base = base;
            this.rotation = rotation;
            this.position = position;
            this.scale = scale;
        }

        private void transform(float seconds, float[] parent) {
            float[] turn = sample(rotation, seconds, 0.0F);
            float[] shift = sample(position, seconds, 0.0F);
            float[] size = sample(scale, seconds, 1.0F);
            float rx = (float) Math.toRadians(base[0] + turn[0]);
            float ry = (float) Math.toRadians(base[1] + turn[1]);
            float rz = (float) Math.toRadians(base[2] + turn[2]);
            float cx = Mth.cos(rx);
            float sx = Mth.sin(rx);
            float cy = Mth.cos(ry);
            float sy = Mth.sin(ry);
            float cz = Mth.cos(rz);
            float sz = Mth.sin(rz);
            float r00 = cz * cy;
            float r01 = cz * sy * sx - sz * cx;
            float r02 = cz * sy * cx + sz * sx;
            float r10 = sz * cy;
            float r11 = sz * sy * sx + cz * cx;
            float r12 = sz * sy * cx - cz * sx;
            float r20 = -sy;
            float r21 = cy * sx;
            float r22 = cy * cx;
            float a00 = r00 * size[0];
            float a01 = r01 * size[1];
            float a02 = r02 * size[2];
            float a10 = r10 * size[0];
            float a11 = r11 * size[1];
            float a12 = r12 * size[2];
            float a20 = r20 * size[0];
            float a21 = r21 * size[1];
            float a22 = r22 * size[2];
            float tx = origin[0] + shift[0] - (a00 * origin[0] + a01 * origin[1] + a02 * origin[2]);
            float ty = origin[1] + shift[1] - (a10 * origin[0] + a11 * origin[1] + a12 * origin[2]);
            float tz = origin[2] + shift[2] - (a20 * origin[0] + a21 * origin[1] + a22 * origin[2]);
            if (parent == null) {
                set(a00, a01, a02, tx, a10, a11, a12, ty, a20, a21, a22, tz);
                return;
            }
            set(parent[0] * a00 + parent[1] * a10 + parent[2] * a20,
                    parent[0] * a01 + parent[1] * a11 + parent[2] * a21,
                    parent[0] * a02 + parent[1] * a12 + parent[2] * a22,
                    parent[0] * tx + parent[1] * ty + parent[2] * tz + parent[3],
                    parent[4] * a00 + parent[5] * a10 + parent[6] * a20,
                    parent[4] * a01 + parent[5] * a11 + parent[6] * a21,
                    parent[4] * a02 + parent[5] * a12 + parent[6] * a22,
                    parent[4] * tx + parent[5] * ty + parent[6] * tz + parent[7],
                    parent[8] * a00 + parent[9] * a10 + parent[10] * a20,
                    parent[8] * a01 + parent[9] * a11 + parent[10] * a21,
                    parent[8] * a02 + parent[9] * a12 + parent[10] * a22,
                    parent[8] * tx + parent[9] * ty + parent[10] * tz + parent[11]);
        }

        private void set(float a00, float a01, float a02, float tx, float a10, float a11, float a12, float ty,
                         float a20, float a21, float a22, float tz) {
            matrix[0] = a00;
            matrix[1] = a01;
            matrix[2] = a02;
            matrix[3] = tx;
            matrix[4] = a10;
            matrix[5] = a11;
            matrix[6] = a12;
            matrix[7] = ty;
            matrix[8] = a20;
            matrix[9] = a21;
            matrix[10] = a22;
            matrix[11] = tz;
        }

        private static float[] sample(float[][] keys, float seconds, float fallback) {
            if (keys.length == 0) {
                return new float[] {fallback, fallback, fallback};
            }
            if (seconds <= keys[0][0]) {
                return new float[] {keys[0][1], keys[0][2], keys[0][3]};
            }
            int last = keys.length - 1;
            if (seconds >= keys[last][0]) {
                return new float[] {keys[last][1], keys[last][2], keys[last][3]};
            }
            int low = 0;
            int high = last;
            while (high - low > 1) {
                int middle = (low + high) >>> 1;
                if (keys[middle][0] <= seconds) {
                    low = middle;
                } else {
                    high = middle;
                }
            }
            float span = keys[high][0] - keys[low][0];
            float blend = span <= 1.0E-6F ? 0.0F : (seconds - keys[low][0]) / span;
            return new float[] {
                    Mth.lerp(blend, keys[low][1], keys[high][1]),
                    Mth.lerp(blend, keys[low][2], keys[high][2]),
                    Mth.lerp(blend, keys[low][3], keys[high][3])
            };
        }
    }

    private static final class Quad {
        private final int slot;
        private final int[] vertices;
        private final float[] u;
        private final float[] v;

        private Quad(int slot, int[] vertices, float[] u, float[] v) {
            this.slot = slot;
            this.vertices = vertices;
            this.u = u;
            this.v = v;
        }
    }
}
