package com.bslx.XueXiMod.client.action.tidebreak;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import com.bslx.XueXiMod.client.action.oblique.ObliqueSlashFpMath;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** 断潮的本地双手和当前主手剑。世界浅弧不从这条手部通道再画一次。 */
public final class TidebreakFirstPerson {
    private TidebreakFirstPerson() {
    }

    public static void draw(
            AbstractClientPlayer player,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        TidebreakFpTrack.Track track = TidebreakFpTrack.track();
        float elapsed = TidebreakFpViews.elapsedSeconds(player, partialTick);
        if (track == null || player == null || elapsed < 0.0F || elapsed >= TidebreakFpTrack.RELEASE_SECONDS
                || poseStack == null || buffer == null) {
            return;
        }
        boolean mainOnRight = player.getMainArm() != HumanoidArm.LEFT;
        Map<String, SolvedBone> solved = solve(track, elapsed);
        if (solved == null) {
            return;
        }
        poseStack.pushPose();
        try {
            poseStack.mulPoseMatrix(TidebreakFpMath.camera(mainOnRight));
            poseStack.last().normal().set(TidebreakFpMath.cameraNormal(mainOnRight));
            if (!player.isInvisible()) {
                drawSkin(player, track, solved, poseStack, buffer, packedLight);
            }
            drawHeld(player, solved.get("ITEM_arm_end"), mainOnRight, poseStack, buffer, packedLight);
        } finally {
            poseStack.popPose();
        }
    }

    public static Map<String, SolvedBone> solve(TidebreakFpTrack.Track track, float elapsedSeconds) {
        Map<String, Matrix4f> world = TidebreakFpMath.compose(track.bones(), elapsedSeconds);
        if (world == null) {
            return null;
        }
        Map<String, SolvedBone> solved = new HashMap<>();
        for (TidebreakFpTrack.Bone bone : track.bones()) {
            Matrix4f matrix = world.get(bone.name());
            if (matrix == null) {
                continue;
            }
            float[] scale = bone.scale() == null || bone.scale().length == 0
                    ? new float[] {1.0F, 1.0F, 1.0F}
                    : ObliqueSlashFpMath.sample(bone.scale(), elapsedSeconds);
            solved.put(bone.name(), new SolvedBone(
                    matrix, scale, bone.pivot()[0], bone.pivot()[1], bone.pivot()[2]));
        }
        return solved;
    }

    private static void drawSkin(
            AbstractClientPlayer player,
            TidebreakFpTrack.Track track,
            Map<String, SolvedBone> solved,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
        Matrix4f matrix = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();
        for (TidebreakFpTrack.Part part : track.parts()) {
            if (part.texture().endsWith("_sleeve") && !sleeveShown(player, part.texture())) {
                continue;
            }
            SolvedBone bone = solved.get(part.bone());
            if (bone == null || hidden(bone)) {
                continue;
            }
            for (TidebreakFpTrack.Face face : part.faces()) {
                Vector3f normal = TidebreakFpMath.normal(bone.world, face.normal()[0], face.normal()[1], face.normal()[2]);
                for (float[] corner : face.corners()) {
                    Vector3f point = placed(bone, corner);
                    consumer.vertex(matrix, point.x, point.y, point.z)
                            .color(255, 255, 255, 255)
                            .uv(corner[3] / 64.0F, corner[4] / 64.0F)
                            .overlayCoords(OverlayTexture.NO_OVERLAY)
                            .uv2(packedLight)
                            .normal(normalMatrix, normal.x, normal.y, normal.z)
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
            poseStack.mulPoseMatrix(TidebreakFpMath.item(grip.world));
            itemRenderer.renderStatic(
                    stack,
                    ItemDisplayContext.NONE,
                    packedLight,
                    OverlayTexture.NO_OVERLAY,
                    poseStack,
                    buffer,
                    player.level(),
                    player.getId() + (mainOnRight ? 17 : 19));
        } finally {
            poseStack.popPose();
        }
    }

    private static boolean sleeveShown(AbstractClientPlayer player, String texture) {
        return player.isModelPartShown("left_sleeve".equals(texture)
                ? PlayerModelPart.LEFT_SLEEVE
                : PlayerModelPart.RIGHT_SLEEVE);
    }

    private static boolean hidden(SolvedBone bone) {
        return Math.abs(bone.scale[0]) < 1.0E-4F
                || Math.abs(bone.scale[1]) < 1.0E-4F
                || Math.abs(bone.scale[2]) < 1.0E-4F;
    }

    private static Vector3f placed(SolvedBone bone, float[] corner) {
        return TidebreakFpMath.point(
                bone.world, corner[0] - bone.pivotX, corner[1] - bone.pivotY, corner[2] - bone.pivotZ);
    }

    public record SolvedBone(Matrix4f world, float[] scale,
                             float pivotX, float pivotY, float pivotZ) {
    }
}
