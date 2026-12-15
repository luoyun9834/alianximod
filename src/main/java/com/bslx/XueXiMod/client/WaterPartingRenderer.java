package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.shu.technique.effects.WaterYieldingEffect;
import com.bslx.XueXiMod.client.action.tidebreak.TidebreakArcRenderer;
import com.bslx.XueXiMod.shu.technique.release.entity.CohortLaneLayout;
import com.bslx.XueXiMod.shu.technique.release.entity.CohortVisual;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 断潮确认版：一次施放的 15 段水面、短刀和水花。配置只改整组大小，不改命中。 */
public final class WaterPartingRenderer {
    private static final float REFERENCE_DEPTH = 7.0F;
    private static final float BAKED_SIDE = 2.125F;
    private static final float BAKED_LIFT = 3.0F;
    private static final float NEGATIVE_SHORE = -34.0F / 16.0F;
    private static final float POSITIVE_SHORE = 33.0F / 16.0F;
    private static final float[] REST_BOUNDS = {NEGATIVE_SHORE, 0.0F, POSITIVE_SHORE};

    private WaterPartingRenderer() {}

    public static void render(
            TechniqueHitEntity entity,
            float partialTicks,
            PoseStack pose,
            MultiBufferSource buffer,
            int packedLight) {
        WaterYieldingRibbonMesh mesh = WaterYieldingRibbonMesh.current();
        int frameIndex = Mth.clamp(entity.tickCount, 0, mesh.frameCount() - 1);
        int quadCount = mesh.quadCount(frameIndex);
        if (quadCount <= 0) {
            return;
        }
        float scale = entity.getModelScale();
        if (!Float.isFinite(scale) || scale <= 0.001F) {
            scale = 1.0F;
        }
        float depth = (float) entity.length();
        if (!Float.isFinite(depth) || depth <= 0.05F) {
            depth = REFERENCE_DEPTH;
        }
        float depthScale = depth / REFERENCE_DEPTH * scale;
        float lateralScale = scale;
        float turn = Mth.rotLerp(partialTicks, entity.yRotO, entity.getYRot()) * ((float) Math.PI / 180.0F);
        float aheadX = -Mth.sin(turn);
        float aheadZ = Mth.cos(turn);
        float sideX = aheadZ;
        float sideZ = -aheadX;
        float originAhead = -depth * 0.5F;
        CohortVisual visual = entity.cohortVisual();
        float[] shoreBounds = shoreBounds(visual);
        VertexConsumer consumer = buffer.getBuffer(WaterYieldingRibbonMaterial.mesh());
        pose.pushPose();
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        int quadStart = mesh.quadOffset(frameIndex);
        for (int quadIndex = quadStart; quadIndex < quadStart + quadCount; quadIndex++) {
            if (!shoreVisible(mesh.shore(quadIndex), visual)) {
                continue;
            }
            if (legacyBlade(mesh, quadIndex)) {
                continue;
            }
            Vector3f facing = quadNormal(mesh, quadIndex, sideX, sideZ, lateralScale, depthScale);
            for (int cornerIndex = 0; cornerIndex < 4; cornerIndex++) {
                float side = placedSide(mesh, quadIndex, cornerIndex, shoreBounds) * lateralScale;
                float height = (mesh.component(quadIndex, cornerIndex, 1) - BAKED_LIFT) * scale
                        - (float) WaterYieldingEffect.ANCHOR_LIFT;
                float ahead = originAhead + mesh.component(quadIndex, cornerIndex, 2) * depthScale;
                consumer.vertex(matrix, sideX * side + aheadX * ahead, height, sideZ * side + aheadZ * ahead)
                        .color(255, 255, 255, 255)
                        .uv(mesh.component(quadIndex, cornerIndex, 3), mesh.component(quadIndex, cornerIndex, 4))
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(packedLight)
                        .normal(normalMatrix, facing.x, facing.y, facing.z)
                        .endVertex();
            }
        }
        pose.popPose();
        TidebreakArcRenderer.render(entity, partialTicks, pose, buffer, packedLight);
    }

    private static Vector3f quadNormal(
            WaterYieldingRibbonMesh mesh,
            int quadIndex,
            float sideX,
            float sideZ,
            float lateralScale,
            float depthScale) {
        float firstX = mesh.component(quadIndex, 0, 0);
        float firstY = mesh.component(quadIndex, 0, 1);
        float firstZ = mesh.component(quadIndex, 0, 2);
        float secondX = mesh.component(quadIndex, 1, 0);
        float secondY = mesh.component(quadIndex, 1, 1);
        float secondZ = mesh.component(quadIndex, 1, 2);
        float thirdX = mesh.component(quadIndex, 2, 0);
        float thirdY = mesh.component(quadIndex, 2, 1);
        float thirdZ = mesh.component(quadIndex, 2, 2);
        float edgeOneX = (secondX - firstX) * lateralScale;
        float edgeOneY = secondY - firstY;
        float edgeOneZ = (secondZ - firstZ) * depthScale;
        float edgeTwoX = (thirdX - firstX) * lateralScale;
        float edgeTwoY = thirdY - firstY;
        float edgeTwoZ = (thirdZ - firstZ) * depthScale;
        float normalX = edgeOneY * edgeTwoZ - edgeOneZ * edgeTwoY;
        float normalY = edgeOneZ * edgeTwoX - edgeOneX * edgeTwoZ;
        float normalZ = edgeOneX * edgeTwoY - edgeOneY * edgeTwoX;
        float length = Mth.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (length <= 0.000001F) {
            return new Vector3f(0.0F, 1.0F, 0.0F);
        }
        normalX /= length;
        normalY /= length;
        normalZ /= length;
        return new Vector3f(sideX * normalX + sideZ * normalZ, normalY, sideZ * normalX + sideX * normalZ);
    }

    private static boolean shoreVisible(int shore, CohortVisual visual) {
        CohortVisual drawing = visual == null ? CohortVisual.SINGLE : visual.forDrawing();
        if (!drawing.laneSplit()) {
            return true;
        }
        if (CohortLaneLayout.separableAxis(0.7D, 3.2D) == CohortLaneLayout.SeparableAxis.RISE) {
            int slot = Math.floorMod(drawing.laneIndex(), 2);
            return authoredShore(shore) == slot;
        }
        return true;
    }

    private static float[] shoreBounds(CohortVisual visual) {
        CohortVisual drawing = visual == null ? CohortVisual.SINGLE : visual.forDrawing();
        if (!drawing.laneSplit()
                || CohortLaneLayout.separableAxis(0.7D, 3.2D) == CohortLaneLayout.SeparableAxis.RISE) {
            return REST_BOUNDS;
        }
        CohortLaneLayout.LaneBand laneBand = CohortLaneLayout.LaneBand.of(
                drawing.laneIndex(), drawing.laneCount(), NEGATIVE_SHORE, POSITIVE_SHORE);
        float low = (float) laneBand.lowEdge();
        float high = (float) laneBand.highEdge();
        float middle = (low + high) * 0.5F;
        return new float[]{low, middle, high};
    }

    private static float placedSide(
            WaterYieldingRibbonMesh mesh,
            int quadIndex,
            int cornerIndex,
            float[] shoreBounds) {
        int shore = authoredShore(mesh.shore(quadIndex));
        float side = mesh.component(quadIndex, cornerIndex, 0) - BAKED_SIDE;
        float sourceLow = REST_BOUNDS[shore];
        float sourceHigh = REST_BOUNDS[shore + 1];
        float sourceSpan = sourceHigh - sourceLow;
        if (Math.abs(sourceSpan) <= 0.0001F || shoreBounds == REST_BOUNDS) {
            return side;
        }
        float weight = Mth.clamp((side - sourceLow) / sourceSpan, 0.0F, 1.0F);
        return Mth.lerp(weight, shoreBounds[shore], shoreBounds[shore + 1]);
    }

    /** 网格 0 在正侧，1 在负侧；绘制槽仍按负侧、中线、正侧排列。 */
    private static int authoredShore(int storedShore) {
        return storedShore == 0 ? 1 : 0;
    }

    /** A02 图集 V=64 前七格是旧短刀。末格水点仍留在原水路里。 */
    private static boolean legacyBlade(WaterYieldingRibbonMesh mesh, int quadIndex) {
        float lowestV = Float.POSITIVE_INFINITY;
        float highestV = Float.NEGATIVE_INFINITY;
        float highestU = Float.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 4; corner++) {
            float textureU = mesh.component(quadIndex, corner, 3) * 128.0F;
            float textureV = mesh.component(quadIndex, corner, 4) * 96.0F;
            lowestV = Math.min(lowestV, textureV);
            highestV = Math.max(highestV, textureV);
            highestU = Math.max(highestU, textureU);
        }
        return lowestV >= 63.9F && highestV <= 80.1F && highestU <= 112.1F;
    }
}
