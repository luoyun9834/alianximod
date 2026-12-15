package com.bslx.XueXiMod.client.action.picklamp;

import com.bslx.XueXiMod.client.WorldFxMaterial;
import com.bslx.XueXiMod.animation.runtime.ActionSampleContext;
import com.bslx.XueXiMod.client.action.ActionRenderQueries;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseSolver;
import com.bslx.XueXiMod.shu.technique.effects.FirePickLampEffect;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** 按挑灯动作时钟把确认火图贴到当时掌点和历史刃位。不另画一把剑。 */
public final class PickLampFireTail {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "xueximod", "textures/effect/fire_pick_lamp_tail_v1r2.png");
    private static final float CELL_END_FIRST = 0.32F;
    private static final float CELL_END_SECOND = 0.36F;
    private static final float CELL_END_THIRD = 0.40F;
    private static final float CELL_END_FOURTH = 0.46F;
    private static final float CELL_END_FIFTH = 0.54F;
    private static final float CELL_END_SIXTH = 0.60F;
    private static final float CELL_END_SEVENTH = 0.66F;
    private static final float CORE_LOW_X = -7.6F;
    private static final float CORE_HIGH_X = 11.6F;
    private static final float CORE_LOW_Y = 1.2F;
    private static final float CORE_HIGH_Y = 14.0F;
    private static final float CORE_FACE_Z = 0.437F;
    private static final RenderType FIRE = WorldFxMaterial.lit(TEXTURE);

    private PickLampFireTail() {
    }

    /** 客户端启动时挂到现有关卡阶段事件。只认本动作时钟，不碰命中或伤害。 */
    public static void bind() {
        MinecraftForge.EVENT_BUS.addListener(PickLampFireTail::onRender);
    }

    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || !SkeletalPoseLibrary.bound(FirePickLampEffect.RISE_ACTION_ID)) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        boolean drew = false;
        for (Player player : level.players()) {
            ActionSampleContext sample = ActionRenderQueries.inspect(player, event.getPartialTick());
            if (!sample.active() || !FirePickLampEffect.RISE_ACTION_ID.equals(sample.visualActionId())) {
                continue;
            }
            int cell = cellIndex(sample.elapsedSeconds());
            if (cell < 1 || cell > 6) {
                continue;
            }
            float bodyYaw = Mth.rotLerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot);
            int packedLight = LevelRenderer.getLightColor(level, BlockPos.containing(player.position()));
            poseStack.pushPose();
            poseStack.translate(player.getX() - camera.x, player.getY() - camera.y, player.getZ() - camera.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
            draw(sample.elapsedSeconds(), cell, poseStack, buffers, packedLight);
            poseStack.popPose();
            drew = true;
        }
        if (drew) {
            buffers.endBatch(FIRE);
        }
    }

    static int cellIndex(float elapsedSeconds) {
        if (!Float.isFinite(elapsedSeconds) || elapsedSeconds < 0.0F) {
            return 0;
        }
        if (elapsedSeconds < CELL_END_FIRST) return 0;
        if (elapsedSeconds < CELL_END_SECOND) return 1;
        if (elapsedSeconds < CELL_END_THIRD) return 2;
        if (elapsedSeconds < CELL_END_FOURTH) return 3;
        if (elapsedSeconds < CELL_END_FIFTH) return 4;
        if (elapsedSeconds < CELL_END_SIXTH) return 5;
        if (elapsedSeconds < CELL_END_SEVENTH) return 6;
        return 7;
    }

    private static void draw(
            float elapsedSeconds,
            int cell,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight) {
        SkeletalPoseSolver.SolvedBone palm = palm(elapsedSeconds);
        if (palm == null) {
            return;
        }
        VertexConsumer consumer = buffers.getBuffer(FIRE);
        float cellStart = (cell * 64.0F) / 512.0F;
        float cellEnd = ((cell + 1) * 64.0F) / 512.0F;
        float[] lowNear = palmPoint(palm, CORE_LOW_X, CORE_LOW_Y, -CORE_FACE_Z);
        float[] lowFar = palmPoint(palm, CORE_LOW_X, CORE_HIGH_Y, -CORE_FACE_Z);
        float[] highFar = palmPoint(palm, CORE_HIGH_X, CORE_HIGH_Y, -CORE_FACE_Z);
        float[] highNear = palmPoint(palm, CORE_HIGH_X, CORE_LOW_Y, -CORE_FACE_Z);
        quad(poseStack, consumer, packedLight,
                lowNear, lowFar, highFar, highNear,
                cellStart, 32.0F / 52.0F, cellStart + 48.0F / 512.0F, 0.0F);
        if (cell < 2) {
            return;
        }
        int slice = PickLampWakeRails.sliceIndex(elapsedSeconds);
        if (slice < 0) {
            return;
        }
        float[] previousInner = palmPoint(palm,
                PickLampWakeRails.inner(slice, 0, 0),
                PickLampWakeRails.inner(slice, 0, 1),
                PickLampWakeRails.inner(slice, 0, 2));
        float[] previousOuter = palmPoint(palm,
                PickLampWakeRails.outer(slice, 0, 0),
                PickLampWakeRails.outer(slice, 0, 1),
                PickLampWakeRails.outer(slice, 0, 2));
        for (int station = 1; station < PickLampWakeRails.STATION_COUNT; station++) {
            float[] nextInner = palmPoint(palm,
                    PickLampWakeRails.inner(slice, station, 0),
                    PickLampWakeRails.inner(slice, station, 1),
                    PickLampWakeRails.inner(slice, station, 2));
            float[] nextOuter = palmPoint(palm,
                    PickLampWakeRails.outer(slice, station, 0),
                    PickLampWakeRails.outer(slice, station, 1),
                    PickLampWakeRails.outer(slice, station, 2));
            float textureStart = cellStart + ((station - 1) * 64.0F) / (512.0F * 16.0F);
            float textureEnd = cellStart + (station * 64.0F) / (512.0F * 16.0F);
            quad(poseStack, consumer, packedLight,
                    previousInner, nextInner, nextOuter, previousOuter,
                    textureStart, 50.0F / 52.0F, textureEnd, 34.0F / 52.0F);
            previousInner = nextInner;
            previousOuter = nextOuter;
        }
    }

    private static SkeletalPoseSolver.SolvedBone palm(float elapsedSeconds) {
        var binding = SkeletalPoseLibrary.binding(FirePickLampEffect.RISE_ACTION_ID);
        if (binding == null) {
            return null;
        }
        return SkeletalPoseSolver.solve(binding, "SwordHand", elapsedSeconds);
    }

    private static float[] palmPoint(SkeletalPoseSolver.SolvedBone palm, float localX, float localY, float localZ) {
        float[] blockbench = SkeletalPoseSolver.palmPoint(palm, localX, localY, localZ);
        return new float[] {
                blockbench[0] / 16.0F,
                (24.0F - blockbench[1]) / 16.0F,
                blockbench[2] / 16.0F
        };
    }

    private static void quad(
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            float[] first,
            float[] second,
            float[] third,
            float[] fourth,
            float textureUStart,
            float textureVStart,
            float textureUEnd,
            float textureVEnd) {
        Matrix4f matrix = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();
        float normalX = (second[1] - first[1]) * (third[2] - first[2]) - (second[2] - first[2]) * (third[1] - first[1]);
        float normalY = (second[2] - first[2]) * (third[0] - first[0]) - (second[0] - first[0]) * (third[2] - first[2]);
        float normalZ = (second[0] - first[0]) * (third[1] - first[1]) - (second[1] - first[1]) * (third[0] - first[0]);
        float length = Mth.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (length <= 0.000001F) {
            normalX = 0.0F;
            normalY = 0.0F;
            normalZ = 1.0F;
        } else {
            normalX /= length;
            normalY /= length;
            normalZ /= length;
        }
        corner(consumer, matrix, normalMatrix, first, textureUStart, textureVStart, normalX, normalY, normalZ, packedLight);
        corner(consumer, matrix, normalMatrix, second, textureUStart, textureVEnd, normalX, normalY, normalZ, packedLight);
        corner(consumer, matrix, normalMatrix, third, textureUEnd, textureVEnd, normalX, normalY, normalZ, packedLight);
        corner(consumer, matrix, normalMatrix, fourth, textureUEnd, textureVStart, normalX, normalY, normalZ, packedLight);
        corner(consumer, matrix, normalMatrix, fourth, textureUEnd, textureVStart, -normalX, -normalY, -normalZ, packedLight);
        corner(consumer, matrix, normalMatrix, third, textureUEnd, textureVEnd, -normalX, -normalY, -normalZ, packedLight);
        corner(consumer, matrix, normalMatrix, second, textureUStart, textureVEnd, -normalX, -normalY, -normalZ, packedLight);
        corner(consumer, matrix, normalMatrix, first, textureUStart, textureVStart, -normalX, -normalY, -normalZ, packedLight);
    }

    private static void corner(
            VertexConsumer consumer,
            Matrix4f matrix,
            Matrix3f normalMatrix,
            float[] point,
            float textureU,
            float textureV,
            float normalX,
            float normalY,
            float normalZ,
            int packedLight) {
        consumer.vertex(matrix, point[0], point[1], point[2])
                .color(255, 255, 255, 255)
                .uv(textureU, textureV)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(normalMatrix, normalX, normalY, normalZ)
                .endVertex();
    }
}
