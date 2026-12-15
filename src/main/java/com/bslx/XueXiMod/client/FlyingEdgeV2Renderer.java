package com.bslx.XueXiMod.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.bslx.XueXiMod.shu.technique.release.sword.SwordLightProfile;
import com.bslx.XueXiMod.visual.sword.FlyingEdgeV2Layout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 飞锋 v2 只在床箱之后、水层开始前画一次。
 * 锋尖跟实体，尾迹按已经飞过的距离截短；实体消失后不再留下残影。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class FlyingEdgeV2Renderer {
    private static final double VIEW_REACH = 96.0D;
    private static final int PALM_TICKS = 6;
    private static final List<PalmLight> PALMS = new ArrayList<>();
    private static final RenderType[] PARTS = {
            FlyingEdgeV2Material.of(FlyingEdgeV2Mesh.HEAD),
            FlyingEdgeV2Material.of(FlyingEdgeV2Mesh.WAKE_UPPER),
            FlyingEdgeV2Material.of(FlyingEdgeV2Mesh.WAKE_LOWER),
            FlyingEdgeV2Material.of(FlyingEdgeV2Mesh.WAKE_THREAD)
    };
    private static final ResourceLocation[] PART_TEXTURES = {
            FlyingEdgeV2Mesh.HEAD,
            FlyingEdgeV2Mesh.WAKE_UPPER,
            FlyingEdgeV2Mesh.WAKE_LOWER,
            FlyingEdgeV2Mesh.WAKE_THREAD
    };
    private static final RenderType PALM = FlyingEdgeV2Material.of(FlyingEdgeV2Mesh.PALM);

    private FlyingEdgeV2Renderer() {
    }

    static boolean matches(TechniqueHitEntity entity) {
        return entity != null
                && entity.getVisual() == FlyingEdgeV2Layout.VISUAL
                && SwordLightProfile.FLYING_EDGE_ID.equals(entity.getTechniqueId());
    }

    static boolean visible(TechniqueHitEntity entity, Frustum camera, double cameraX, double cameraY, double cameraZ) {
        if (entity.distanceToSqr(cameraX, cameraY, cameraZ) > VIEW_REACH * VIEW_REACH) {
            return false;
        }
        Vec3 tip = rendered(entity, 1.0F);
        Vec3 direction = direction(entity);
        Vec3 tail = tip.subtract(direction.scale(FlyingEdgeV2Layout.FULL_LENGTH_BLOCKS));
        AABB trail = new AABB(tip, tail).inflate(
                FlyingEdgeV2Layout.FULL_HALF_THICKNESS_BLOCKS,
                FlyingEdgeV2Layout.FULL_HALF_HEIGHT_BLOCKS,
                FlyingEdgeV2Layout.FULL_HALF_THICKNESS_BLOCKS);
        return camera.isVisible(trail);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            PALMS.clear();
            return;
        }
        long gameTime = minecraft.level.getGameTime();
        Iterator<PalmLight> palms = PALMS.iterator();
        while (palms.hasNext()) {
            if (gameTime - palms.next().bornGameTime > PALM_TICKS) {
                palms.remove();
            }
        }
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (!(entity instanceof TechniqueHitEntity hit) || !matches(hit) || hit.tickCount > 1) {
                continue;
            }
            if (seen(hit.getId())) {
                continue;
            }
            Player caster = caster(hit);
            if (!(caster instanceof AbstractClientPlayer player)) {
                continue;
            }
            Vec3 hand = com.bslx.XueXiMod.client.action.guided.FiveFingerHeartPose.activeFor(player)
                    ? suspendedTip(player, direction(hit))
                    : freeHand(player, 1.0F);
            if (hand != null) {
                PALMS.add(new PalmLight(hit.getId(), hand.x, hand.y, hand.z, gameTime));
            }
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !FlyingEdgeV2Mesh.available()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        boolean drewEdge = false;
        FlyingEdgeV2Mesh mesh = FlyingEdgeV2Mesh.current();
        FlyingEdgeV2Mesh.PartConsumer parts = texture -> consumer(buffers, texture);
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (!(entity instanceof TechniqueHitEntity hit) || !matches(hit) || !hit.isAlive() || hit.isRemoved()) {
                continue;
            }
            Vec3 tip = rendered(hit, event.getPartialTick());
            if (tip.distanceToSqr(camera) > VIEW_REACH * VIEW_REACH) {
                continue;
            }
            Vec3 direction = direction(hit);
            double traveled = traveled(hit, tip, direction, event.getPartialTick());
            Vec3 visualTip = visualTip(hit, tip, direction);
            pose.pushPose();
            pose.translate(visualTip.x - camera.x, visualTip.y - camera.y, visualTip.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(yaw(direction)));
            pose.mulPose(Axis.XP.rotationDegrees(pitch(direction)));
            mesh.draw(pose, parts, FlyingEdgeV2Layout.lengthScale(traveled));
            pose.popPose();
            drewEdge = true;
        }
        boolean drewPalm = drawPalms(pose, buffers, camera, minecraft.level.getGameTime(), event.getPartialTick());
        if (drewEdge) {
            for (RenderType part : PARTS) {
                buffers.endBatch(part);
            }
        }
        if (drewPalm) {
            buffers.endBatch(PALM);
        }
    }

    private static boolean drawPalms(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 camera,
                                     long gameTime, float partialTick) {
        boolean drew = false;
        VertexConsumer consumer = null;
        for (PalmLight palm : PALMS) {
            double age = gameTime - palm.bornGameTime + partialTick;
            if (age < 0.0D || age > PALM_TICKS) {
                continue;
            }
            double life = 1.0D - age / PALM_TICKS;
            double rise = Math.sin(Math.min(1.0D, age / 4.4D) * Math.PI);
            double size = (0.10D + 0.46D * rise) * Math.max(0.0D, life);
            if (size <= 0.001D) {
                continue;
            }
            if (consumer == null) {
                consumer = buffers.getBuffer(PALM);
            }
            pose.pushPose();
            pose.translate(palm.x - camera.x, palm.y - camera.y, palm.z - camera.z);
            pose.scale((float) size, (float) size, (float) size);
            palmCube(consumer, pose);
            pose.popPose();
            drew = true;
        }
        return drew;
    }

    private static void palmCube(VertexConsumer consumer, PoseStack pose) {
        var matrix = pose.last().pose();
        var normal = pose.last().normal();
        float[][] faces = {
                { -0.5F, -0.5F, 0.5F, 0.5F, -0.5F, 0.5F, 0.5F, 0.5F, 0.5F, -0.5F, 0.5F, 0.5F },
                { 0.5F, -0.5F, -0.5F, -0.5F, -0.5F, -0.5F, -0.5F, 0.5F, -0.5F, 0.5F, 0.5F, -0.5F },
                { -0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, -0.5F, -0.5F, 0.5F, -0.5F },
                { -0.5F, -0.5F, -0.5F, 0.5F, -0.5F, -0.5F, 0.5F, -0.5F, 0.5F, -0.5F, -0.5F, 0.5F },
                { 0.5F, -0.5F, 0.5F, 0.5F, -0.5F, -0.5F, 0.5F, 0.5F, -0.5F, 0.5F, 0.5F, 0.5F },
                { -0.5F, -0.5F, -0.5F, -0.5F, -0.5F, 0.5F, -0.5F, 0.5F, 0.5F, -0.5F, 0.5F, -0.5F }
        };
        for (float[] face : faces) {
            for (int corner = 0; corner < 4; corner++) {
                int index = corner * 3;
                consumer.vertex(matrix, face[index], face[index + 1], face[index + 2])
                        .color(255, 255, 255, 255)
                        .uv(corner == 0 || corner == 3 ? 0.4F : 0.6F, corner < 2 ? 0.5F : 0.0F)
                        .overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                        .uv2(net.minecraft.client.renderer.LightTexture.FULL_BRIGHT)
                        .normal(normal, 0.0F, 1.0F, 0.0F)
                        .endVertex();
            }
        }
    }

    private static VertexConsumer consumer(MultiBufferSource.BufferSource buffers, ResourceLocation texture) {
        for (int partIndex = 0; partIndex < PART_TEXTURES.length; partIndex++) {
            if (PART_TEXTURES[partIndex].equals(texture)) {
                return buffers.getBuffer(PARTS[partIndex]);
            }
        }
        return null;
    }

    private static boolean seen(int entityId) {
        for (PalmLight palm : PALMS) {
            if (palm.entityId == entityId) {
                return true;
            }
        }
        return false;
    }

    private static Player caster(TechniqueHitEntity entity) {
        var casterId = entity.casterUuid();
        if (casterId == null || entity.level() == null) {
            return null;
        }
        var player = entity.level().getPlayerByUUID(casterId);
        return player == null || !player.isAlive() || player.isRemoved() ? null : player;
    }

    private static Vec3 visualTip(TechniqueHitEntity entity, Vec3 tip, Vec3 direction) {
        Player caster = caster(entity);
        if (!(caster instanceof AbstractClientPlayer player)
                || !com.bslx.XueXiMod.client.action.guided.FiveFingerHeartPose.activeFor(player)) {
            return tip;
        }
        Vec3 suspended = suspendedTip(player, direction);
        if (suspended == null || entity.tickCount > 2) {
            return tip;
        }
        double blend = entity.tickCount >= 2 ? 0.35D : 0.0D;
        return suspended.lerp(tip, blend);
    }

    private static Vec3 suspendedTip(AbstractClientPlayer player, Vec3 direction) {
        Vec3 tip = com.bslx.XueXiMod.client.action.guided.FiveFingerHeartMount.worldTip(player, 1.0F);
        if (tip != null) {
            return tip;
        }
        Vec3 travel = direction == null || direction.lengthSqr() < 1.0E-6D ? player.getLookAngle() : direction.normalize();
        return player.getEyePosition(1.0F).add(travel.scale(0.85D));
    }

    private static Vec3 freeHand(AbstractClientPlayer player, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) {
            return null;
        }
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        boolean mainRight = player.getMainArm() != HumanoidArm.LEFT;
        boolean freeRight = !mainRight;
        if (player.getMainHandItem().isEmpty() && !player.getOffhandItem().isEmpty()) {
            freeRight = mainRight;
        }
        var arm = freeRight ? model.rightArm : model.leftArm;
        if (arm == null) {
            return null;
        }
        float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        double yaw = Math.toRadians(bodyYaw);
        double pivotX = arm.x / 16.0D;
        double pivotY = (24.0D - arm.y) / 16.0D;
        double pivotZ = arm.z / 16.0D;
        double handX = (freeRight ? -1.0D : 1.0D) / 16.0D;
        double handY = -10.0D / 16.0D;
        double rotatedY = handY * Math.cos(arm.xRot);
        double rotatedZ = handY * Math.sin(arm.xRot);
        double localX = pivotX + handX;
        double localY = pivotY + rotatedY;
        double localZ = pivotZ + rotatedZ;
        double worldX = localX * Math.cos(yaw) + localZ * Math.sin(yaw);
        double worldZ = localZ * Math.cos(yaw) - localX * Math.sin(yaw);
        return new Vec3(player.getX() + worldX, player.getY() + localY, player.getZ() + worldZ);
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
        return new Vec3(-Mth.sin(yaw) * horizontal, -Mth.sin(-pitch), Mth.cos(yaw) * horizontal);
    }

    private static double traveled(TechniqueHitEntity entity, Vec3 tip, Vec3 direction, float partialTick) {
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

    private record PalmLight(int entityId, double x, double y, double z, long bornGameTime) {
    }
}
