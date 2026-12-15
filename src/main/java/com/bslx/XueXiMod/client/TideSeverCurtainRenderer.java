package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.animation.runtime.ActionSampleContext;
import com.bslx.XueXiMod.client.action.ActionRenderQueries;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary;
import com.bslx.XueXiMod.shu.technique.effects.TideSeverEffect;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 薄水切水幕留在释放时的角色位置。收剑后不跟着移动，低处先清。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class TideSeverCurtainRenderer {
    private TideSeverCurtainRenderer() {
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        TideSeverCurtainMesh mesh = TideSeverCurtainMesh.current();
        if (!resourcesReady(mesh)) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        boolean drew = false;
        for (Player player : level.players()) {
            ActionSampleContext sample = ActionRenderQueries.inspect(player, event.getPartialTick());
            if (!sample.active() || !TideSeverEffect.REVERSE_UPCUT_ID.equals(sample.visualActionId())) {
                continue;
            }
            int frameIndex = frameIndex(sample.elapsedSeconds());
            if (mesh.quadCount(frameIndex) <= 0) {
                continue;
            }
            float bodyYaw = Mth.rotLerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot);
            Vec3 anchor = new Vec3(player.getX(), player.getY(), player.getZ());
            int packedLight = LevelRenderer.getLightColor(level, BlockPos.containing(anchor));
            pose.pushPose();
            pose.translate(anchor.x - camera.x, anchor.y - camera.y, anchor.z - camera.z);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180.0F - bodyYaw));
            draw(mesh, frameIndex, pose, buffers, packedLight);
            pose.popPose();
            drew = true;
        }
        if (drew) {
            buffers.endBatch(TideSeverCurtainMaterial.mesh());
        }
    }

    static int frameIndex(float elapsedSeconds) {
        if (!Float.isFinite(elapsedSeconds) || elapsedSeconds <= 0.0F) {
            return 0;
        }
        return Mth.clamp(Math.round(elapsedSeconds / 0.02F), 0, 48);
    }

    static boolean replacesSheet(TechniqueHitEntity entity) {
        if (entity == null || !"tide_sever".equals(entity.getTechniqueId()) || !resourcesReady(TideSeverCurtainMesh.current())) {
            return false;
        }
        if (!(entity.level() instanceof ClientLevel level) || entity.casterUuid() == null) {
            return false;
        }
        Player caster = level.getPlayerByUUID(entity.casterUuid());
        ActionSampleContext sample = ActionRenderQueries.inspect(caster, 0.0F);
        return sample.active() && TideSeverEffect.REVERSE_UPCUT_ID.equals(sample.visualActionId());
    }

    private static boolean resourcesReady(TideSeverCurtainMesh mesh) {
        return mesh != null
                && mesh.quadCount(27) > 0
                && SkeletalPoseLibrary.bound(TideSeverEffect.REVERSE_UPCUT_ID);
    }

    private static void draw(
            TideSeverCurtainMesh mesh,
            int frameIndex,
            PoseStack pose,
            MultiBufferSource buffer,
            int packedLight) {
        int quadStart = mesh.quadOffset(frameIndex);
        int quadCount = mesh.quadCount(frameIndex);
        VertexConsumer consumer = buffer.getBuffer(TideSeverCurtainMaterial.mesh());
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        for (int quadIndex = quadStart; quadIndex < quadStart + quadCount; quadIndex++) {
            Vector3f facing = quadNormal(mesh, quadIndex);
            for (int cornerIndex = 0; cornerIndex < 4; cornerIndex++) {
                consumer.vertex(matrix,
                                mesh.component(quadIndex, cornerIndex, 0),
                                mesh.component(quadIndex, cornerIndex, 1),
                                mesh.component(quadIndex, cornerIndex, 2))
                        .color(255, 255, 255, 255)
                        .uv(mesh.component(quadIndex, cornerIndex, 3), mesh.component(quadIndex, cornerIndex, 4))
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(packedLight)
                        .normal(normalMatrix, facing.x, facing.y, facing.z)
                        .endVertex();
            }
        }
    }

    private static Vector3f quadNormal(TideSeverCurtainMesh mesh, int quadIndex) {
        float firstX = mesh.component(quadIndex, 0, 0);
        float firstY = mesh.component(quadIndex, 0, 1);
        float firstZ = mesh.component(quadIndex, 0, 2);
        float secondX = mesh.component(quadIndex, 1, 0);
        float secondY = mesh.component(quadIndex, 1, 1);
        float secondZ = mesh.component(quadIndex, 1, 2);
        float thirdX = mesh.component(quadIndex, 2, 0);
        float thirdY = mesh.component(quadIndex, 2, 1);
        float thirdZ = mesh.component(quadIndex, 2, 2);
        float edgeOneX = secondX - firstX;
        float edgeOneY = secondY - firstY;
        float edgeOneZ = secondZ - firstZ;
        float edgeTwoX = thirdX - firstX;
        float edgeTwoY = thirdY - firstY;
        float edgeTwoZ = thirdZ - firstZ;
        float normalX = edgeOneY * edgeTwoZ - edgeOneZ * edgeTwoY;
        float normalY = edgeOneZ * edgeTwoX - edgeOneX * edgeTwoZ;
        float normalZ = edgeOneX * edgeTwoY - edgeOneY * edgeTwoX;
        float length = Mth.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (length <= 0.000001F) {
            return new Vector3f(0.0F, 0.0F, 1.0F);
        }
        return new Vector3f(normalX / length, normalY / length, normalZ / length);
    }
}
