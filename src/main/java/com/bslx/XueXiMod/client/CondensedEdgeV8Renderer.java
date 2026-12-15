package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.bslx.XueXiMod.shu.technique.release.sword.SwordLightProfile;
import com.bslx.XueXiMod.visual.sword.CondensedEdgeV8Layout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 凝锋 v8 只在床箱之后、水层开始前画一次。
 * 锋尖跟实体，尾从出手点展开，实体消失后不再留下残影。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class CondensedEdgeV8Renderer {
    private static final double VIEW_REACH = 96.0D;
    private static final RenderType[] COLOR = {
            CondensedEdgeV8Material.of(CondensedEdgeV8Mesh.GLINT),
            CondensedEdgeV8Material.of(CondensedEdgeV8Mesh.KEEL),
            CondensedEdgeV8Material.of(CondensedEdgeV8Mesh.BACK),
            CondensedEdgeV8Material.of(CondensedEdgeV8Mesh.UNDER)
    };
    private static final ResourceLocation[] COLOR_TEXTURES = {
            CondensedEdgeV8Mesh.GLINT, CondensedEdgeV8Mesh.KEEL, CondensedEdgeV8Mesh.BACK, CondensedEdgeV8Mesh.UNDER
    };

    private CondensedEdgeV8Renderer() {
    }

    static boolean matches(TechniqueHitEntity entity) {
        return entity != null
                && entity.getVisual() == CondensedEdgeV8Layout.VISUAL
                && SwordLightProfile.CONDENSED_EDGE_ID.equals(entity.getTechniqueId());
    }

    static boolean visible(TechniqueHitEntity entity, Frustum camera, double cameraX, double cameraY, double cameraZ) {
        if (entity.distanceToSqr(cameraX, cameraY, cameraZ) > VIEW_REACH * VIEW_REACH) {
            return false;
        }
        Vec3 tip = rendered(entity, 1.0F);
        Vec3 direction = direction(entity);
        Vec3 tail = tip.subtract(direction.scale(CondensedEdgeV8Layout.FULL_LENGTH_BLOCKS));
        AABB trail = new AABB(tip, tail).inflate(
                CondensedEdgeV8Layout.FULL_HALF_THICKNESS_BLOCKS,
                CondensedEdgeV8Layout.FULL_HALF_HEIGHT_BLOCKS,
                CondensedEdgeV8Layout.FULL_HALF_THICKNESS_BLOCKS);
        return camera.isVisible(trail);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !CondensedEdgeV8Mesh.available()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        CondensedEdgeV8Mesh mesh = CondensedEdgeV8Mesh.current();
        CondensedEdgeV8Mesh.PartConsumer parts =
                texture -> bufferFor(buffers, COLOR, COLOR_TEXTURES, texture);
        boolean drew = false;
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (!(entity instanceof TechniqueHitEntity hit) || !matches(hit) || !hit.isAlive() || hit.isRemoved()) {
                continue;
            }
            Vec3 tip = rendered(hit, event.getPartialTick());
            if (tip.distanceToSqr(camera) > VIEW_REACH * VIEW_REACH) {
                continue;
            }
            Vec3 direction = direction(hit);
            double traveled = traveled(hit, tip, direction);
            Vec3 visualTip = visualTip(hit, tip, direction);
            double seconds = CondensedEdgeV8Layout.flightSeconds(traveled, SwordLightProfile.SPEED_BLOCKS_PER_TICK);
            pose.pushPose();
            pose.translate(visualTip.x - camera.x, visualTip.y - camera.y, visualTip.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(yaw(direction)));
            pose.mulPose(Axis.XP.rotationDegrees(pitch(direction)));
            mesh.draw(pose, parts, seconds, traveled, hit.level(), camera);
            pose.popPose();
            drew = true;
        }
        if (drew) {
            for (RenderType part : COLOR) {
                buffers.endBatch(part);
            }
        }
    }

    private static VertexConsumer bufferFor(MultiBufferSource.BufferSource buffers, RenderType[] types,
                                           ResourceLocation[] textures, ResourceLocation texture) {
        for (int index = 0; index < textures.length; index++) {
            if (textures[index].equals(texture)) {
                return buffers.getBuffer(types[index]);
            }
        }
        return null;
    }

    private static Vec3 visualTip(TechniqueHitEntity entity, Vec3 tip, Vec3 direction) {
        if (entity.tickCount > 2 || entity.casterUuid() == null || entity.level() == null) {
            return tip;
        }
        var player = entity.level().getPlayerByUUID(entity.casterUuid());
        if (!(player instanceof net.minecraft.client.player.AbstractClientPlayer clientPlayer)
                || !com.bslx.XueXiMod.client.action.guided.FiveFingerHeartPose.activeFor(clientPlayer)) {
            return tip;
        }
        Vec3 suspended = com.bslx.XueXiMod.client.action.guided.FiveFingerHeartMount.worldTip(clientPlayer, 1.0F);
        if (suspended == null) {
            return tip;
        }
        return entity.tickCount >= 2 ? suspended.lerp(tip, 0.35D) : suspended;
    }

    private static Vec3 rendered(TechniqueHitEntity entity, float partialTick) {
        return new Vec3(
                Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()),
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
    }

    private static Vec3 direction(TechniqueHitEntity entity) {
        float yaw = entity.getYRot() * Mth.DEG_TO_RAD;
        float pitch = entity.getXRot() * Mth.DEG_TO_RAD;
        float horizontal = Mth.cos(-pitch);
        return new Vec3(-Mth.sin(yaw) * horizontal, -Mth.sin(pitch), Mth.cos(yaw) * horizontal);
    }

    private static double traveled(TechniqueHitEntity entity, Vec3 tip, Vec3 direction) {
        Vec3 start = entity.origin();
        if (start == null) {
            return 0.0D;
        }
        double observed = tip.subtract(start).dot(direction);
        return Double.isFinite(observed) ? Math.max(0.0D, observed) : 0.0D;
    }

    private static float yaw(Vec3 direction) {
        return (float) (Math.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90.0F;
    }

    private static float pitch(Vec3 direction) {
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        return (float) (-Math.atan2(direction.y, horizontal) * Mth.RAD_TO_DEG);
    }

    static Vec3 worldPoint(PoseStack pose, Vec3 camera, float modelX, float modelY, float modelZ) {
        Vector3f transformed = new Vector3f(modelX, modelY, modelZ);
        pose.last().pose().transformPosition(transformed);
        return new Vec3(camera.x + transformed.x(), camera.y + transformed.y(), camera.z + transformed.z());
    }

    static Vec3 worldNormal(PoseStack pose, float normalX, float normalY, float normalZ) {
        Vector3f transformed = new Vector3f(normalX, normalY, normalZ);
        pose.last().normal().transform(transformed);
        double length = transformed.length();
        if (length <= 0.000001D) {
            return new Vec3(0.0D, 1.0D, 0.0D);
        }
        return new Vec3(transformed.x() / length, transformed.y() / length, transformed.z() / length);
    }
}
