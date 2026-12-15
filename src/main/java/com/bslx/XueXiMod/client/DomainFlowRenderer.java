package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainSightStore;
import com.bslx.XueXiMod.shu.technique.release.domain.motion.DomainMotionPreview;
import com.bslx.XueXiMod.shu.technique.release.domain.motion.MotionFrame;
import com.bslx.XueXiMod.shu.technique.release.domain.motion.VolumeMotionKind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** 确认版水带、气泡膜和组合水龙卷。未抬升独立旋流仍是三层倾斜回旋；组合抬升只换 v7r1 外观和真实足沫。半径、高度和受控根只读同步快照。 */
public final class DomainFlowRenderer {
    private static final ResourceLocation FLOW = new ResourceLocation(XueXiMod.MOD_ID, "textures/domain/water_flow_v3_1.png");
    private static final ResourceLocation BUBBLE = new ResourceLocation(XueXiMod.MOD_ID, "textures/domain/water_bubble_v3_1.png");
    private static final ResourceLocation SURGE = new ResourceLocation(XueXiMod.MOD_ID, "textures/domain/surge_v7r1.png");
    private static final ResourceLocation SPRAY = new ResourceLocation(XueXiMod.MOD_ID, "textures/domain/spray_v7r1.png");
    private static final ResourceLocation FOOT = new ResourceLocation(XueXiMod.MOD_ID, "textures/domain/zuoxi_v7r1.png");
    private static final double FAR_REACH = 64.0D;

    private DomainFlowRenderer() {
    }

    public static boolean wants(DomainSightStore.Sight sight) {
        MotionFrame frame = DomainMotionPreview.frame(sight.instanceId());
        return frame.kind() == VolumeMotionKind.VORTEX_HOST || frame.kind() == VolumeMotionKind.UPDRAFT;
    }

    public static void draw(DomainSightStore.Sight sight, PoseStack pose, Vec3 camera, Vec3 look,
                            MultiBufferSource.BufferSource buffers, ClientLevel level, long gameTime) {
        MotionFrame frame = DomainMotionPreview.frame(sight.instanceId());
        AABB box = sight.bounds();
        Vec3 center = box.getCenter();
        if (center.subtract(camera).lengthSqr() > FAR_REACH * FAR_REACH) {
            return;
        }
        if (center.subtract(camera).dot(look) < -0.2D && center.subtract(camera).lengthSqr() > 144.0D) {
            return;
        }
        double axisX = (box.minX + box.maxX) * 0.5D;
        double axisZ = (box.minZ + box.maxZ) * 0.5D;
        double bottom = box.minY;
        double columnHeight = Math.max(0.5D, box.maxY - box.minY);
        double bodyRadius = frame.bodyRadius() > 0.0D ? frame.bodyRadius() : (box.maxX - box.minX) * 0.5D;
        pose.pushPose();
        pose.translate(axisX - camera.x, bottom - camera.y, axisZ - camera.z);
        Matrix4f matrix = pose.last().pose();
        if (frame.kind() == VolumeMotionKind.UPDRAFT) {
            if (DomainMotionPreview.mountedHost(sight.instanceId()) == null) {
                VertexConsumer film = buffers.getBuffer(WorldFxMaterial.lit(BUBBLE));
                double columnRadius = (box.maxX - box.minX) * 0.5D;
                SoloBubbleColumnVisual.draw(film, pose, level, axisX, axisZ, bottom, columnHeight,
                        columnRadius, gameTime);
            }
            pose.popPose();
            return;
        }
        if (frame.lifted()) {
            float elapsed = visualSeconds(gameTime, Minecraft.getInstance().getFrameTime(), sight);
            VortexTornadoV7r1Mesh.draw(buffers, matrix, pose.last().normal(),
                    bodyRadius, columnHeight, elapsed, level, axisX, bottom, axisZ, sight.instanceId());
        } else {
            VertexConsumer ribbon = buffers.getBuffer(WorldFxMaterial.lit(FLOW));
            float spin = (gameTime + sight.animSeed()) * 0.08F;
            double attraction = frame.attraction() > 0.0D ? frame.attraction() : 8.0D;
            drawStandalone(ribbon, matrix, level, axisX, axisZ, bottom, attraction, spin);
        }
        pose.popPose();
    }

    public static void end(MultiBufferSource.BufferSource buffers) {
        buffers.endBatch(WorldFxMaterial.lit(FLOW));
        buffers.endBatch(WorldFxMaterial.lit(BUBBLE));
        buffers.endBatch(WorldFxMaterial.lit(SURGE));
        buffers.endBatch(WorldFxMaterial.lit(SPRAY));
        buffers.endBatch(WorldFxMaterial.lit(FOOT));
    }

    private static float visualSeconds(long gameTime, float partialTick, DomainSightStore.Sight sight) {
        float age = gameTime - sight.visualOrigin() + partialTick;
        float duration = Math.max(1.0F, sight.visualEnd() - sight.visualOrigin());
        return Math.max(0.0F, Math.min(age, duration)) / 20.0F;
    }

    /** 未抬升独立旋流。三层各两条，48 段向中心收束；半径按吸引范围相对默认 8 格缩放。 */
    private static void drawStandalone(VertexConsumer consumer, Matrix4f matrix, ClientLevel level,
                                      double axisX, double axisZ, double bottom, double attraction, float spin) {
        double radialScale = attraction / 8.0D;
        float scroll = spin * 0.15F;
        for (int layerIndex = 0; layerIndex < 3; layerIndex++) {
            for (int bandIndex = 0; bandIndex < 2; bandIndex++) {
                float phase = spin + layerIndex * ((float) Math.PI / 3.0F) + bandIndex * (float) Math.PI;
                layStandaloneBand(consumer, matrix, level, axisX, axisZ, bottom, layerIndex, phase, radialScale, scroll);
            }
        }
    }

    private static void layStandaloneBand(VertexConsumer consumer, Matrix4f matrix, ClientLevel level,
                                         double axisX, double axisZ, double bottom, int layerIndex,
                                         float phase, double radialScale, float scroll) {
        int segmentCount = 48;
        float[] innerX = new float[segmentCount + 1];
        float[] innerY = new float[segmentCount + 1];
        float[] innerZ = new float[segmentCount + 1];
        float[] outerX = new float[segmentCount + 1];
        float[] outerY = new float[segmentCount + 1];
        float[] outerZ = new float[segmentCount + 1];
        double innerCenter = 1.35D + layerIndex * 0.18D;
        for (int stepIndex = 0; stepIndex <= segmentCount; stepIndex++) {
            double fraction = stepIndex / (double) segmentCount;
            double centerRadius = (7.42D + (innerCenter - 7.42D) * fraction) * radialScale;
            double angle = phase + 6.15D * fraction;
            double centerHeight = 0.44D + layerIndex * 0.75D
                    + 0.12D * Math.sin(Math.PI * 2.0D * fraction + layerIndex * 0.6D);
            double halfWidth = 0.58D * (0.7D + 0.3D * Math.sin(Math.PI * fraction)) * radialScale;
            float cosine = (float) Math.cos(angle);
            float sine = (float) Math.sin(angle);
            float innerReach = (float) (centerRadius - halfWidth);
            float outerReach = (float) (centerRadius + halfWidth);
            innerX[stepIndex] = cosine * innerReach;
            innerY[stepIndex] = (float) (centerHeight - 0.19D);
            innerZ[stepIndex] = sine * innerReach;
            outerX[stepIndex] = cosine * outerReach;
            outerY[stepIndex] = (float) (centerHeight + 0.19D);
            outerZ[stepIndex] = sine * outerReach;
        }
        for (int stepIndex = 0; stepIndex < segmentCount; stepIndex++) {
            float sampleX = (innerX[stepIndex] + outerX[stepIndex] + innerX[stepIndex + 1] + outerX[stepIndex + 1]) * 0.25F;
            float sampleY = (innerY[stepIndex] + outerY[stepIndex] + innerY[stepIndex + 1] + outerY[stepIndex + 1]) * 0.25F;
            float sampleZ = (innerZ[stepIndex] + outerZ[stepIndex] + innerZ[stepIndex + 1] + outerZ[stepIndex + 1]) * 0.25F;
            if (solidBlocked(level, axisX + sampleX, bottom + sampleY, axisZ + sampleZ)) {
                continue;
            }
            float slice = (stepIndex % 8) / 8.0F;
            float textureStart = wrapUnit(scroll + slice);
            float textureEnd = textureStart + 0.125F;
            if (textureEnd > 1.0F) {
                textureStart = 0.0F;
                textureEnd = 0.125F;
            }
            bandQuad(consumer, matrix,
                    outerX[stepIndex], outerY[stepIndex], outerZ[stepIndex],
                    outerX[stepIndex + 1], outerY[stepIndex + 1], outerZ[stepIndex + 1],
                    innerX[stepIndex + 1], innerY[stepIndex + 1], innerZ[stepIndex + 1],
                    innerX[stepIndex], innerY[stepIndex], innerZ[stepIndex],
                    textureStart, textureEnd, 150);
        }
    }

    private static boolean solidBlocked(ClientLevel level, double worldX, double worldY, double worldZ) {
        BlockPos spot = BlockPos.containing(worldX, worldY, worldZ);
        return level.getBlockState(spot).isSolidRender(level, spot);
    }

    private static float wrapUnit(float unit) {
        return unit - (float) Math.floor(unit);
    }

    private static void bandQuad(VertexConsumer consumer, Matrix4f matrix,
                                 float firstX, float firstY, float firstZ,
                                 float secondX, float secondY, float secondZ,
                                 float thirdX, float thirdY, float thirdZ,
                                 float fourthX, float fourthY, float fourthZ,
                                 float textureStart, float textureEnd, int alpha) {
        vertex(consumer, matrix, firstX, firstY, firstZ, textureStart, 1F, alpha);
        vertex(consumer, matrix, secondX, secondY, secondZ, textureEnd, 1F, alpha);
        vertex(consumer, matrix, thirdX, thirdY, thirdZ, textureEnd, 0F, alpha);
        vertex(consumer, matrix, fourthX, fourthY, fourthZ, textureStart, 0F, alpha);
        vertex(consumer, matrix, fourthX, fourthY, fourthZ, textureStart, 0F, alpha);
        vertex(consumer, matrix, thirdX, thirdY, thirdZ, textureEnd, 0F, alpha);
        vertex(consumer, matrix, secondX, secondY, secondZ, textureEnd, 1F, alpha);
        vertex(consumer, matrix, firstX, firstY, firstZ, textureStart, 1F, alpha);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, float pointX, float pointY, float pointZ,
                               float textureU, float textureV, int alpha) {
        consumer.vertex(matrix, pointX, pointY, pointZ).color(170, 220, 255, alpha)
                .uv(textureU, textureV).overlayCoords(0).uv2(0x00F000F0).normal(0F, 1F, 0F).endVertex();
    }
}
