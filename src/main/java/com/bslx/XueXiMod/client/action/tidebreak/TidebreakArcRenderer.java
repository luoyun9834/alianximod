package com.bslx.XueXiMod.client.action.tidebreak;

import org.joml.Quaternionf;

import com.bslx.XueXiMod.client.WorldFxMaterial;
import com.bslx.XueXiMod.shu.technique.effects.WaterYieldingEffect;
import com.bslx.XueXiMod.shu.technique.release.entity.CohortLaneLayout;
import com.bslx.XueXiMod.shu.technique.release.entity.CohortVisual;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/** 把确认版浅弧放进断潮已经锁定的水道。旧短刀闪不从这里补画。 */
public final class TidebreakArcRenderer {
    private static final float REFERENCE_DEPTH = 7.0F;
    private static final float BAKED_SIDE = 2.125F;
    private static final float BAKED_LIFT = 3.0F;

    private TidebreakArcRenderer() {
    }

    public static void render(
            TechniqueHitEntity entity,
            float partialTicks,
            PoseStack pose,
            MultiBufferSource buffer,
            int packedLight) {
        TidebreakArcMesh mesh = TidebreakArcMesh.current();
        int frame = Mth.clamp(entity.tickCount, 0, Math.max(0, mesh.frameCount() - 1));
        if (!mesh.visible(frame) || !laneVisible(entity.cohortVisual())) {
            return;
        }
        float scale = finitePositive(entity.getModelScale(), 1.0F);
        float depthScale = finitePositive((float) entity.length(), REFERENCE_DEPTH) / REFERENCE_DEPTH * scale;
        float turn = Mth.rotLerp(partialTicks, entity.yRotO, entity.getYRot()) * ((float) Math.PI / 180.0F);
        float aheadX = -Mth.sin(turn);
        float aheadZ = Mth.cos(turn);
        float sideX = aheadZ;
        float sideZ = -aheadX;
        float originAhead = -(float) entity.length() * 0.5F;
        pose.pushPose();
        try {
            float localSide = (mesh.frameValue(frame, 0) - BAKED_SIDE) * scale;
            float localHeight = (mesh.frameValue(frame, 1) - BAKED_LIFT) * scale
                    - (float) WaterYieldingEffect.ANCHOR_LIFT;
            float localAhead = originAhead + mesh.frameValue(frame, 2) * depthScale;
            pose.translate(
                    sideX * localSide + aheadX * localAhead,
                    localHeight,
                    sideZ * localSide + aheadZ * localAhead);
            pose.mulPose(new Quaternionf(0.0F, Mth.sin(turn * 0.5F), 0.0F, Mth.cos(turn * 0.5F)));
            pose.mulPose(new Quaternionf(
                    mesh.frameValue(frame, 3), mesh.frameValue(frame, 4),
                    mesh.frameValue(frame, 5), mesh.frameValue(frame, 6)));
            pose.scale(
                    mesh.frameValue(frame, 7) * scale / 16.0F,
                    mesh.frameValue(frame, 8) * scale / 16.0F,
                    mesh.frameValue(frame, 9) * depthScale / 16.0F);
            VertexConsumer consumer = buffer.getBuffer(WorldFxMaterial.emissive(TidebreakArcMesh.TEXTURE));
            for (int voxel = 0; voxel < mesh.voxelCount(); voxel++) {
                writeVoxel(mesh, voxel, pose, consumer, packedLight);
            }
        } finally {
            pose.popPose();
        }
    }

    private static void writeVoxel(
            TidebreakArcMesh mesh,
            int voxel,
            PoseStack pose,
            VertexConsumer consumer,
            int packedLight) {
        float x0 = mesh.voxelValue(voxel, 0);
        float y0 = mesh.voxelValue(voxel, 1);
        float z0 = mesh.voxelValue(voxel, 2);
        float x1 = mesh.voxelValue(voxel, 3);
        float y1 = mesh.voxelValue(voxel, 4);
        float z1 = mesh.voxelValue(voxel, 5);
        float u0 = mesh.voxelValue(voxel, 6) / 24.0F;
        float v0 = mesh.voxelValue(voxel, 7) / 12.0F;
        float u1 = mesh.voxelValue(voxel, 8) / 24.0F;
        float v1 = mesh.voxelValue(voxel, 9) / 12.0F;
        write(pose, consumer, packedLight, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0, u0, v0, u1, v1, 0.0F, 0.0F, -1.0F);
        write(pose, consumer, packedLight, x1, y1, z1, x0, y1, z1, x0, y0, z1, x1, y0, z1, u0, v0, u1, v1, 0.0F, 0.0F, 1.0F);
        write(pose, consumer, packedLight, x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1, u0, v0, u1, v1, -1.0F, 0.0F, 0.0F);
        write(pose, consumer, packedLight, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, u0, v0, u1, v1, 1.0F, 0.0F, 0.0F);
        write(pose, consumer, packedLight, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, 0.0F, -1.0F, 0.0F);
        write(pose, consumer, packedLight, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, u0, v0, u1, v1, 0.0F, 1.0F, 0.0F);
    }

    private static void write(
            PoseStack pose, VertexConsumer consumer, int packedLight,
            float ax, float ay, float az, float bx, float by, float bz,
            float cx, float cy, float cz, float dx, float dy, float dz,
            float u0, float v0, float u1, float v1,
            float nx, float ny, float nz) {
        vertex(pose, consumer, packedLight, ax, ay, az, u0, v0, nx, ny, nz);
        vertex(pose, consumer, packedLight, bx, by, bz, u1, v0, nx, ny, nz);
        vertex(pose, consumer, packedLight, cx, cy, cz, u1, v1, nx, ny, nz);
        vertex(pose, consumer, packedLight, dx, dy, dz, u0, v1, nx, ny, nz);
    }

    private static void vertex(
            PoseStack pose, VertexConsumer consumer, int packedLight,
            float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        consumer.vertex(pose.last().pose(), x, y, z)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(pose.last().normal(), nx, ny, nz)
                .endVertex();
    }

    private static boolean laneVisible(CohortVisual visual) {
        CohortVisual drawing = visual == null ? CohortVisual.SINGLE : visual.forDrawing();
        if (!drawing.laneSplit()) {
            return true;
        }
        return CohortLaneLayout.separableAxis(0.7D, 3.2D) != CohortLaneLayout.SeparableAxis.RISE
                || Math.floorMod(drawing.laneIndex(), 2) == 0;
    }

    private static float finitePositive(float value, float fallback) {
        return Float.isFinite(value) && value > 0.001F ? value : fallback;
    }
}
