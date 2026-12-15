package com.bslx.XueXiMod.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.bslx.XueXiMod.network.FireVisualPacket;
import com.bslx.XueXiMod.visual.fire.ScorchFieldV1Layout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 灼地确认版。地表和矮火跟已同步的场切片走，收星只接产种成功包。
 * 暖火与魂火按世界位置选择，不改其他 SPARK。
 */
final class ScorchFieldV1Visual {
    private static final List<Cinder> CINDERS = new ArrayList<>();

    private ScorchFieldV1Visual() {
    }

    static void forget() {
        CINDERS.clear();
    }

    static void acceptSpark(FireVisualPacket packet, long seenTick) {
        if (packet == null || packet.kind() != FireVisualPacket.SPARK) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        Entity target = level.getEntity(packet.entityId());
        if (target == null) {
            return;
        }
        Vec3 centre = target.getBoundingBox().getCenter();
        boolean soul = NetherBlueFlame.choose(level, packet.originX(), packet.originY(), packet.originZ(),
                ScorchFieldV1Material.CINDERS, ScorchFieldV1Material.CINDERS_SOUL)
                == ScorchFieldV1Material.CINDERS_SOUL;
        for (int cinderIndex = 0; cinderIndex < 3; cinderIndex++) {
            CINDERS.add(new Cinder(packet.entityId(), packet.originX(), packet.originY(), packet.originZ(),
                    centre.x, centre.y, centre.z, seenTick + ScorchFieldV1Layout.LAUNCH_DELAY[cinderIndex],
                    ScorchFieldV1Layout.FLIGHT_TICKS[cinderIndex], ScorchFieldV1Layout.ARCH[cinderIndex],
                    ScorchFieldV1Layout.CINDER_WIDTH[cinderIndex], ScorchFieldV1Layout.CINDER_SLOT[cinderIndex],
                    soul, cinderIndex));
        }
    }

    static void drawField(PoseStack pose, MultiBufferSource.BufferSource buffers, List<RenderType> drawn,
                          double[] slices, double originX, double originZ, double age, long lifeSpan) {
        int poseIndex = ScorchFieldV1Layout.pose(age, lifeSpan);
        if (poseIndex <= 0 || slices == null) {
            return;
        }
        double halfExtent = fieldHalf(slices, originX, originZ);
        if (!(halfExtent > 0.0D)) {
            return;
        }
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        float left = ScorchFieldV1Layout.fieldLeft(poseIndex);
        float top = ScorchFieldV1Layout.fieldTop(poseIndex);
        float cell = ScorchFieldV1Layout.FIELD_FRAME / 512.0F;
        float cellV = ScorchFieldV1Layout.FIELD_FRAME / 192.0F;
        int piece = 0;
        while (piece + 5 < slices.length) {
            double lowX = slices[piece];
            double lowY = slices[piece + 1];
            double lowZ = slices[piece + 2];
            double highX = slices[piece + 3];
            double highZ = slices[piece + 5];
            ResourceLocation fieldTexture = gloom(lowX, lowY, lowZ,
                    ScorchFieldV1Material.FIELD, ScorchFieldV1Material.FIELD_SOUL);
            VertexConsumer field = cutout(buffers, drawn, fieldTexture);
            float textureLeft = left + across(lowX, originX, halfExtent) * cell;
            float textureRight = left + across(highX, originX, halfExtent) * cell;
            float textureTop = top + across(lowZ, originZ, halfExtent) * cellV;
            float textureBottom = top + across(highZ, originZ, halfExtent) * cellV;
            float rise = (float) (lowY + ScorchFieldV1Layout.GROUND_LIFT);
            quad(field, matrix, normal,
                    (float) lowX, rise, (float) lowZ, textureLeft, textureTop,
                    (float) lowX, rise, (float) highZ, textureLeft, textureBottom,
                    (float) highX, rise, (float) highZ, textureRight, textureBottom,
                    (float) highX, rise, (float) lowZ, textureRight, textureTop,
                    light(lowX, lowY, lowZ));
            drawVents(buffers, drawn, matrix, normal, poseIndex, originX, originZ, halfExtent,
                    lowX, lowY, lowZ, highX, highZ);
            piece += 6;
        }
    }

    static void drawCinders(PoseStack pose, MultiBufferSource.BufferSource buffers, List<RenderType> drawn,
                            long gameTime, float partialTick) {
        if (CINDERS.isEmpty()) {
            return;
        }
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        Iterator<Cinder> cinders = CINDERS.iterator();
        while (cinders.hasNext()) {
            Cinder cinder = cinders.next();
            double age = gameTime + partialTick - cinder.launchTick;
            if (age > cinder.flightTicks) {
                cinders.remove();
                continue;
            }
            if (age < 0.0D) {
                continue;
            }
            double targetX = cinder.toX;
            double targetY = cinder.toY;
            double targetZ = cinder.toZ;
            ClientLevel level = Minecraft.getInstance().level;
            Entity target = level == null ? null : level.getEntity(cinder.entityId);
            if (target != null) {
                Vec3 centre = target.getBoundingBox().getCenter();
                targetX = centre.x;
                targetY = centre.y;
                targetZ = centre.z;
            }
            double progress = age / cinder.flightTicks;
            double side = cinder.index == 1 ? 1.0D : cinder.index == 0 ? -1.0D : -0.35D;
            double sway = Math.sin(Math.PI * progress) * side;
            double worldX = cinder.fromX + (targetX - cinder.fromX) * progress + sway * 1.3D / 16.0D;
            double worldY = cinder.fromY + (targetY - cinder.fromY) * progress
                    + Math.sin(progress * Math.PI) * cinder.arch / 16.0D;
            double worldZ = cinder.fromZ + (targetZ - cinder.fromZ) * progress
                    + sway * (2.1D + cinder.index * 0.35D) / 16.0D;
            ResourceLocation texture = cinder.soul ? ScorchFieldV1Material.CINDERS_SOUL : ScorchFieldV1Material.CINDERS;
            VertexConsumer consumer = cutout(buffers, drawn, texture);
            float left = cinder.slot * 4.0F / 8.0F;
            float right = left + 4.0F / 8.0F;
            float half = cinder.width * 0.5F;
            Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            double facing = Math.toRadians(camera.getYRot());
            float acrossX = (float) (Math.cos(facing) * half);
            float acrossZ = (float) (Math.sin(facing) * half);
            int packedLight = light(worldX, worldY, worldZ);
            quad(consumer, matrix, normal,
                    (float) worldX - acrossX, (float) (worldY - half), (float) worldZ - acrossZ, left, 1.0F,
                    (float) worldX + acrossX, (float) (worldY - half), (float) worldZ + acrossZ, right, 1.0F,
                    (float) worldX + acrossX, (float) (worldY + half), (float) worldZ + acrossZ, right, 0.0F,
                    (float) worldX - acrossX, (float) (worldY + half), (float) worldZ - acrossZ, left, 0.0F,
                    packedLight);
        }
    }

    private static void drawVents(MultiBufferSource.BufferSource buffers, List<RenderType> drawn,
                                  Matrix4f matrix, Matrix3f normal, int poseIndex,
                                  double originX, double originZ, double halfExtent,
                                  double lowX, double lowY, double lowZ, double highX, double highZ) {
        for (int rootIndex = 0; rootIndex < ScorchFieldV1Layout.ROOT_U.length; rootIndex++) {
            double rootX = place(ScorchFieldV1Layout.ROOT_U[rootIndex], originX, halfExtent);
            double rootZ = place(ScorchFieldV1Layout.ROOT_V[rootIndex], originZ, halfExtent);
            if (rootX < lowX || rootX > highX || rootZ < lowZ || rootZ > highZ) {
                continue;
            }
            ResourceLocation texture = gloom(rootX, lowY, rootZ,
                    ScorchFieldV1Material.VENTS, ScorchFieldV1Material.VENTS_SOUL);
            VertexConsumer consumer = cutout(buffers, drawn, texture);
            float left = ScorchFieldV1Layout.ventLeft(rootIndex);
            float right = left + ScorchFieldV1Layout.VENT_WIDTH / 64.0F;
            float top = ScorchFieldV1Layout.ventTop(poseIndex);
            float bottom = top + ScorchFieldV1Layout.VENT_HEIGHT / (float) ScorchFieldV1Layout.VENT_ATLAS_HEIGHT;
            int packedLight = light(rootX, lowY, rootZ);
            vent(consumer, matrix, normal, rootX, lowY + ScorchFieldV1Layout.GROUND_LIFT, rootZ,
                    ScorchFieldV1Layout.ROOT_YAW[rootIndex], ScorchFieldV1Layout.PRIMARY_WIDTH,
                    ScorchFieldV1Layout.PRIMARY_HEIGHT, 0.0F, left, right, top, bottom, packedLight);
            vent(consumer, matrix, normal, rootX, lowY + ScorchFieldV1Layout.GROUND_LIFT, rootZ,
                    ScorchFieldV1Layout.ROOT_YAW[rootIndex] + ScorchFieldV1Layout.SECONDARY_YAW,
                    ScorchFieldV1Layout.SECONDARY_WIDTH, ScorchFieldV1Layout.SECONDARY_HEIGHT,
                    ScorchFieldV1Layout.SECONDARY_LIFT, left, right, top, bottom, packedLight);
        }
    }

    private static void vent(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                             double rootX, double rootY, double rootZ, float yawDegrees,
                             float width, float height, float lift,
                             float left, float right, float top, float bottom, int packedLight) {
        double radians = Math.toRadians(yawDegrees);
        float acrossX = (float) (Math.cos(radians) * width * 0.5D);
        float acrossZ = (float) (Math.sin(radians) * width * 0.5D);
        float base = (float) rootY + lift;
        float crown = base + height;
        float originX = (float) rootX;
        float originZ = (float) rootZ;
        quad(consumer, matrix, normal,
                originX - acrossX, base, originZ - acrossZ, left, bottom,
                originX + acrossX, base, originZ + acrossZ, right, bottom,
                originX + acrossX, crown, originZ + acrossZ, right, top,
                originX - acrossX, crown, originZ - acrossZ, left, top,
                packedLight);
    }

    private static float across(double world, double centre, double halfExtent) {
        float coordinate = (float) ((world - centre) / (2.0D * halfExtent) + 0.5D);
        if (coordinate < 0.0F) {
            return 0.0F;
        }
        if (coordinate > 1.0F) {
            return 1.0F;
        }
        return coordinate;
    }

    private static double fieldHalf(double[] slices, double originX, double originZ) {
        double half = 0.0D;
        int piece = 0;
        while (piece + 5 < slices.length) {
            half = Math.max(half, Math.abs(slices[piece] - originX));
            half = Math.max(half, Math.abs(slices[piece + 2] - originZ));
            half = Math.max(half, Math.abs(slices[piece + 3] - originX));
            half = Math.max(half, Math.abs(slices[piece + 5] - originZ));
            piece += 6;
        }
        return half;
    }

    private static double place(int pixel, double centre, double halfExtent) {
        return centre + (pixel / 64.0D - 0.5D) * 2.0D * halfExtent;
    }

    private static ResourceLocation gloom(double worldX, double worldY, double worldZ,
                                          ResourceLocation warm, ResourceLocation soul) {
        return NetherBlueFlame.choose(Minecraft.getInstance().level, worldX, worldY, worldZ, warm, soul);
    }

    private static int light(double worldX, double worldY, double worldZ) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return 0;
        }
        return LevelRenderer.getLightColor(level, BlockPos.containing(worldX, worldY, worldZ));
    }

    private static VertexConsumer cutout(MultiBufferSource.BufferSource buffers, List<RenderType> drawn,
                                         ResourceLocation texture) {
        RenderType renderType = ScorchFieldV1Material.of(texture);
        if (!drawn.contains(renderType)) {
            drawn.add(renderType);
        }
        return buffers.getBuffer(renderType);
    }

    private static void quad(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                             float firstX, float firstY, float firstZ, float firstU, float firstV,
                             float secondX, float secondY, float secondZ, float secondU, float secondV,
                             float thirdX, float thirdY, float thirdZ, float thirdU, float thirdV,
                             float fourthX, float fourthY, float fourthZ, float fourthU, float fourthV,
                             int packedLight) {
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
        if (length > 1.0E-4F) {
            normalX /= length;
            normalY /= length;
            normalZ /= length;
        } else {
            normalX = 0.0F;
            normalY = 1.0F;
            normalZ = 0.0F;
        }
        corner(consumer, matrix, normal, firstX, firstY, firstZ, firstU, firstV, normalX, normalY, normalZ, packedLight);
        corner(consumer, matrix, normal, secondX, secondY, secondZ, secondU, secondV, normalX, normalY, normalZ, packedLight);
        corner(consumer, matrix, normal, thirdX, thirdY, thirdZ, thirdU, thirdV, normalX, normalY, normalZ, packedLight);
        corner(consumer, matrix, normal, fourthX, fourthY, fourthZ, fourthU, fourthV, normalX, normalY, normalZ, packedLight);
    }

    private static void corner(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
                               float pointX, float pointY, float pointZ, float textureU, float textureV,
                               float normalX, float normalY, float normalZ, int packedLight) {
        consumer.vertex(matrix, pointX, pointY, pointZ)
                .color(255, 255, 255, 255)
                .uv(textureU, textureV)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(normal, normalX, normalY, normalZ)
                .endVertex();
    }

    private record Cinder(
            int entityId, double fromX, double fromY, double fromZ, double toX, double toY, double toZ,
            long launchTick, int flightTicks, float arch, float width, int slot, boolean soul, int index) {
    }
}
