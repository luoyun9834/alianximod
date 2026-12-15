package com.bslx.XueXiMod.client.action.oblique;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.WorldFxMaterial;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 普通斩击单放的第一人称。骨骼按正式 B 轨的枢轴、位移和缩放合成，物品只取玩家当前主手。
 */
public final class ObliqueSlashFirstPerson {
    private static final ResourceLocation SLEEVE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/entity/xueximod/oblique_slash_fp_v5b_sleeve.png");
    private static final ResourceLocation FOREHAND = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/entity/xueximod/oblique_slash_fp_v5b_forehand.png");
    private static final ResourceLocation EDGE = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/entity/xueximod/oblique_slash_fp_v5b_edge.png");

    private ObliqueSlashFirstPerson() {
    }

    public static void draw(
            AbstractClientPlayer player,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        ObliqueSlashFpTrack.Track track = ObliqueSlashFpTrack.track();
        float elapsedSeconds = ObliqueSlashFpViews.elapsedSeconds(player, partialTick);
        if (track == null || elapsedSeconds < 0.0F || poseStack == null || buffer == null) {
            return;
        }
        boolean mainOnRight = player.getMainArm() != HumanoidArm.LEFT;
        Map<String, SolvedBone> solved = solve(track, elapsedSeconds);
        poseStack.pushPose();
        try {
            boolean mirrorX = !mainOnRight;
            if (mirrorX) {
                poseStack.scale(-1.0F, 1.0F, 1.0F);
            }
            float[] columns = ObliqueSlashFpMath.cameraColumns();
            Matrix4f basis = new Matrix4f().set(
                    columns[0], columns[3], columns[6], 0.0F,
                    columns[1], columns[4], columns[7], 0.0F,
                    columns[2], columns[5], columns[8], 0.0F,
                    0.0F, 0.0F, 0.0F, 1.0F);
            Matrix3f basisNormal = new Matrix3f(
                    columns[0], columns[3], columns[6],
                    columns[1], columns[4], columns[7],
                    columns[2], columns[5], columns[8]);
            poseStack.mulPoseMatrix(basis);
            poseStack.last().normal().mul(basisNormal);
            float blockScale = 1.0F / ObliqueSlashFpMath.MODEL_UNITS_PER_BLOCK;
            poseStack.scale(blockScale, blockScale, blockScale);
            poseStack.translate(-ObliqueSlashFpMath.EYE_X, -ObliqueSlashFpMath.EYE_Y, -ObliqueSlashFpMath.EYE_Z);
            drawParts(track, solved, poseStack, buffer, packedLight);
            drawHeld(player, solved.get("FP_iron_sprite__grip_px_3_12"), mainOnRight, poseStack, buffer, packedLight);
        } finally {
            poseStack.popPose();
        }
    }

    public static Map<String, SolvedBone> solve(ObliqueSlashFpTrack.Track track, float elapsedSeconds) {
        int count = track.bones().size();
        float[][] pivots = new float[count][];
        int[] parents = new int[count];
        float[][][] rotations = new float[count][][];
        float[][][] positions = new float[count][][];
        float[][][] scales = new float[count][][];
        for (int boneIndex = 0; boneIndex < count; boneIndex++) {
            ObliqueSlashFpTrack.Bone bone = track.bones().get(boneIndex);
            pivots[boneIndex] = bone.localPivot();
            parents[boneIndex] = -1;
            if (bone.parent() != null) {
                for (int parentIndex = 0; parentIndex < count; parentIndex++) {
                    if (bone.parent().equals(track.bones().get(parentIndex).name())) {
                        parents[boneIndex] = parentIndex;
                        break;
                    }
                }
            }
            rotations[boneIndex] = bone.rotation();
            positions[boneIndex] = bone.position();
            scales[boneIndex] = bone.scale();
        }
        ObliqueSlashFpMath.BonePose[] poses = ObliqueSlashFpMath.poses(
                pivots, parents, rotations, positions, scales, elapsedSeconds);
        Map<String, SolvedBone> solved = new HashMap<>();
        for (int boneIndex = 0; boneIndex < count; boneIndex++) {
            ObliqueSlashFpMath.BonePose pose = poses[boneIndex];
            solved.put(track.bones().get(boneIndex).name(), new SolvedBone(
                    pose.worldX, pose.worldY, pose.worldZ, pose.rotation, pose.scale));
        }
        return solved;
    }

    private static void drawParts(
            ObliqueSlashFpTrack.Track track,
            Map<String, SolvedBone> solved,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        for (ObliqueSlashFpTrack.Part part : track.parts()) {
            SolvedBone bone = solved.get(part.bone());
            if (bone == null || hidden(bone)) {
                continue;
            }
            ResourceLocation texture = texture(part.texture());
            VertexConsumer consumer = buffer.getBuffer(part.emissive()
                    ? WorldFxMaterial.emissive(texture)
                    : WorldFxMaterial.lit(texture));
            Matrix4f matrix = poseStack.last().pose();
            Matrix3f normalMatrix = poseStack.last().normal();
            for (int[] face : part.faces()) {
                if (face.length < 3) {
                    continue;
                }
                float[] first = placed(bone, part.vertices()[face[0]]);
                float[] second = placed(bone, part.vertices()[face[1]]);
                float[] third = placed(bone, part.vertices()[face[2]]);
                float normalX = (second[1] - first[1]) * (third[2] - first[2])
                        - (second[2] - first[2]) * (third[1] - first[1]);
                float normalY = (second[2] - first[2]) * (third[0] - first[0])
                        - (second[0] - first[0]) * (third[2] - first[2]);
                float normalZ = (second[0] - first[0]) * (third[1] - first[1])
                        - (second[1] - first[1]) * (third[0] - first[0]);
                float length = (float) Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
                if (length > 1.0E-6F) {
                    normalX /= length;
                    normalY /= length;
                    normalZ /= length;
                }
                for (int corner : face) {
                    float[] vertex = part.vertices()[corner];
                    float[] point = placed(bone, vertex);
                    consumer.vertex(matrix, point[0], point[1], point[2])
                            .color(255, 255, 255, 255)
                            .uv(vertex[3], vertex[4])
                            .overlayCoords(OverlayTexture.NO_OVERLAY)
                            .uv2(packedLight)
                            .normal(normalMatrix, normalX, normalY, normalZ)
                            .endVertex();
                }
            }
        }
    }

    private static void drawHeld(
            AbstractClientPlayer player,
            SolvedBone grip,
            boolean mainOnRight,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        ItemStack stack = player.getMainHandItem();
        Minecraft minecraft = Minecraft.getInstance();
        if (grip == null || stack == null || stack.isEmpty() || minecraft == null) {
            return;
        }
        ItemRenderer itemRenderer = minecraft.getItemRenderer();
        poseStack.pushPose();
        try {
            poseStack.translate(grip.worldX, grip.worldY, grip.worldZ);
            poseStack.mulPose(new Quaternionf(grip.rotation[0], grip.rotation[1], grip.rotation[2], grip.rotation[3]));
            float unitScale = ObliqueSlashFpMath.itemUnitScale();
            poseStack.scale(unitScale, unitScale, unitScale);
            poseStack.translate(
                    ObliqueSlashFpMath.itemGripShift(ObliqueSlashFpMath.GRIP_PIXEL_X),
                    ObliqueSlashFpMath.itemGripShift(ObliqueSlashFpMath.GRIP_PIXEL_Y),
                    ObliqueSlashFpMath.itemGripShift(ObliqueSlashFpMath.GRIP_PIXEL_Z));
            itemRenderer.renderStatic(
                    stack,
                    ItemDisplayContext.NONE,
                    packedLight,
                    OverlayTexture.NO_OVERLAY,
                    poseStack,
                    buffer,
                    player.level(),
                    player.getId() + (mainOnRight ? 1 : 2));
        } finally {
            poseStack.popPose();
        }
    }

    private static boolean hidden(SolvedBone bone) {
        return Math.abs(bone.scale[0]) < 1.0E-4F
                || Math.abs(bone.scale[1]) < 1.0E-4F
                || Math.abs(bone.scale[2]) < 1.0E-4F;
    }

    private static float[] placed(SolvedBone bone, float[] vertex) {
        return ObliqueSlashFpMath.place(
                bone.worldX, bone.worldY, bone.worldZ, bone.rotation, bone.scale, vertex[0], vertex[1], vertex[2]);
    }

    private static ResourceLocation texture(String name) {
        if ("forehand".equals(name)) {
            return FOREHAND;
        }
        if ("edge".equals(name)) {
            return EDGE;
        }
        return SLEEVE;
    }

    public record SolvedBone(float worldX, float worldY, float worldZ, float[] rotation, float[] scale) {
    }
}
