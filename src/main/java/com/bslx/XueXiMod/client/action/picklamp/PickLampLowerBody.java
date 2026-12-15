package com.bslx.XueXiMod.client.action.picklamp;

import com.bslx.XueXiMod.animation.runtime.ActionSampleContext;
import com.bslx.XueXiMod.client.action.ActionRenderQueries;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutScope;
import com.bslx.XueXiMod.shu.technique.effects.FirePickLampEffect;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 只在挑灯这一招期间用确认版衣裤蒙皮替换下盘。上身九骨仍走原路径。 */
public final class PickLampLowerBody {
    private static final float MODEL_SCALE = 1.0F / 16.0F;
    private static final int[] BASE_MESHES = {0, 2, 4};
    private static final int[] OUTER_MESHES = {1, 3, 5};
    private static volatile PickLampClothMesh mesh;
    private static volatile PickLampClothSkin skin;
    private static volatile boolean unavailable;

    private PickLampLowerBody() {
    }

    public static boolean replace(
            PlayerModel<?> model,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight) {
        SpaceCutFrame frame = SpaceCutScope.current();
        if (model == null || poseStack == null || buffers == null || frame == null
                || !FirePickLampEffect.RISE_ACTION_ID.equals(frame.actionId())
                || frame.renderedModel() != model) {
            return false;
        }
        Player wearer = wearer(frame);
        if (!(wearer instanceof AbstractClientPlayer player) || "slim".equals(player.getModelName())) {
            return false;
        }
        PickLampClothMesh loadedMesh = mesh();
        PickLampClothSkin loadedSkin = skin();
        if (loadedMesh == null || loadedSkin == null) {
            return false;
        }
        hideVanillaLower(model);
        float[] palette = new float[PickLampClothMesh.BONE_COUNT * 16];
        loadedSkin.sample(frame.elapsedSeconds(), palette);
        float[] deformed = deform(loadedMesh, palette);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
        draw(loadedMesh, deformed, BASE_MESHES, poseStack, consumer, packedLight);
        drawOuter(loadedMesh, deformed, player, poseStack, buffers, packedLight);
        return true;
    }

    public static boolean active(Player player, float partialTick) {
        ActionSampleContext sample = ActionRenderQueries.inspect(player, partialTick);
        return sample.active() && FirePickLampEffect.RISE_ACTION_ID.equals(sample.visualActionId());
    }

    private static void hideVanillaLower(PlayerModel<?> model) {
        hide(model.body);
        hide(model.jacket);
        hide(model.rightLeg);
        hide(model.leftLeg);
        hide(model.rightPants);
        hide(model.leftPants);
    }

    private static void hide(ModelPart part) {
        if (part != null) {
            part.visible = false;
        }
    }

    private static float[] deform(PickLampClothMesh loadedMesh, float[] palette) {
        float[] deformed = new float[loadedMesh.positionCount() * 3];
        int packedIndex = 0;
        for (int positionIndex = 0; positionIndex < loadedMesh.positionCount(); positionIndex++) {
            float sourceX = loadedMesh.position(positionIndex, 0);
            float sourceY = loadedMesh.position(positionIndex, 1);
            float sourceZ = loadedMesh.position(positionIndex, 2);
            float accumulatedX = 0.0F;
            float accumulatedY = 0.0F;
            float accumulatedZ = 0.0F;
            int influenceCount = loadedMesh.influenceCount(positionIndex);
            for (int influenceSlot = 0; influenceSlot < influenceCount; influenceSlot++) {
                int boneIndex = loadedMesh.boneAt(packedIndex);
                float weight = loadedMesh.weightAt(packedIndex);
                int matrix = boneIndex * 16;
                accumulatedX += weight * (palette[matrix] * sourceX + palette[matrix + 4] * sourceY
                        + palette[matrix + 8] * sourceZ + palette[matrix + 12]);
                accumulatedY += weight * (palette[matrix + 1] * sourceX + palette[matrix + 5] * sourceY
                        + palette[matrix + 9] * sourceZ + palette[matrix + 13]);
                accumulatedZ += weight * (palette[matrix + 2] * sourceX + palette[matrix + 6] * sourceY
                        + palette[matrix + 10] * sourceZ + palette[matrix + 14]);
                packedIndex++;
            }
            int destination = positionIndex * 3;
            deformed[destination] = accumulatedX * MODEL_SCALE;
            deformed[destination + 1] = (24.0F - accumulatedY) * MODEL_SCALE;
            deformed[destination + 2] = accumulatedZ * MODEL_SCALE;
        }
        return deformed;
    }

    private static void drawOuter(
            PickLampClothMesh loadedMesh,
            float[] deformed,
            AbstractClientPlayer player,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight) {
        boolean jacketShown = player.isModelPartShown(PlayerModelPart.JACKET);
        boolean rightPantsShown = player.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG);
        boolean leftPantsShown = player.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG);
        if (!jacketShown && !rightPantsShown && !leftPantsShown) {
            return;
        }
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
        if (jacketShown) {
            drawRange(loadedMesh, deformed, 1, poseStack, consumer, packedLight);
        }
        if (rightPantsShown) {
            drawRange(loadedMesh, deformed, 3, poseStack, consumer, packedLight);
        }
        if (leftPantsShown) {
            drawRange(loadedMesh, deformed, 5, poseStack, consumer, packedLight);
        }
    }

    private static void draw(
            PickLampClothMesh loadedMesh,
            float[] deformed,
            int[] meshIndexes,
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight) {
        for (int meshIndex : meshIndexes) {
            drawRange(loadedMesh, deformed, meshIndex, poseStack, consumer, packedLight);
        }
    }

    private static void drawRange(
            PickLampClothMesh loadedMesh,
            float[] deformed,
            int meshIndex,
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight) {
        Matrix4f matrix = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();
        int start = loadedMesh.meshCornerStart(meshIndex);
        int count = loadedMesh.meshCornerCount(meshIndex);
        for (int cornerIndex = start; cornerIndex + 2 < start + count; cornerIndex += 3) {
            int first = loadedMesh.cornerPosition(cornerIndex);
            int second = loadedMesh.cornerPosition(cornerIndex + 1);
            int third = loadedMesh.cornerPosition(cornerIndex + 2);
            Vector3f normal = faceNormal(deformed, first, second, third);
            emit(consumer, matrix, normalMatrix, deformed, first, loadedMesh.cornerU(cornerIndex), loadedMesh.cornerV(cornerIndex), normal, packedLight);
            emit(consumer, matrix, normalMatrix, deformed, second, loadedMesh.cornerU(cornerIndex + 1), loadedMesh.cornerV(cornerIndex + 1), normal, packedLight);
            emit(consumer, matrix, normalMatrix, deformed, third, loadedMesh.cornerU(cornerIndex + 2), loadedMesh.cornerV(cornerIndex + 2), normal, packedLight);
        }
    }

    private static void emit(
            VertexConsumer consumer,
            Matrix4f matrix,
            Matrix3f normalMatrix,
            float[] deformed,
            int positionIndex,
            float textureU,
            float textureV,
            Vector3f normal,
            int packedLight) {
        int offset = positionIndex * 3;
        consumer.vertex(matrix, deformed[offset], deformed[offset + 1], deformed[offset + 2])
                .color(255, 255, 255, 255)
                .uv(textureU, textureV)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(normalMatrix, normal.x, normal.y, normal.z)
                .endVertex();
    }

    private static Vector3f faceNormal(float[] deformed, int first, int second, int third) {
        int firstOffset = first * 3;
        int secondOffset = second * 3;
        int thirdOffset = third * 3;
        float edgeOneX = deformed[secondOffset] - deformed[firstOffset];
        float edgeOneY = deformed[secondOffset + 1] - deformed[firstOffset + 1];
        float edgeOneZ = deformed[secondOffset + 2] - deformed[firstOffset + 2];
        float edgeTwoX = deformed[thirdOffset] - deformed[firstOffset];
        float edgeTwoY = deformed[thirdOffset + 1] - deformed[firstOffset + 1];
        float edgeTwoZ = deformed[thirdOffset + 2] - deformed[firstOffset + 2];
        float normalX = edgeOneY * edgeTwoZ - edgeOneZ * edgeTwoY;
        float normalY = edgeOneZ * edgeTwoX - edgeOneX * edgeTwoZ;
        float normalZ = edgeOneX * edgeTwoY - edgeOneY * edgeTwoX;
        float length = Mth.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (length <= 0.000001F) {
            return new Vector3f(0.0F, 1.0F, 0.0F);
        }
        return new Vector3f(normalX / length, normalY / length, normalZ / length);
    }

    private static Player wearer(SpaceCutFrame frame) {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null) {
            return null;
        }
        return minecraft.level.getPlayerByUUID(frame.ownerId());
    }

    private static PickLampClothMesh mesh() {
        PickLampClothMesh loaded = mesh;
        if (loaded != null || unavailable) {
            return loaded;
        }
        loaded = PickLampClothMesh.load();
        PickLampClothSkin loadedSkin = PickLampClothSkin.load();
        if (loaded == null || loadedSkin == null) {
            unavailable = true;
            return null;
        }
        mesh = loaded;
        skin = loadedSkin;
        return loaded;
    }

    private static PickLampClothSkin skin() {
        return skin;
    }
}
