package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.RoseThornWhipVisualBridge;
import com.bslx.XueXiMod.network.RoseThornWhipVisualPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 一次棘鞭快照的临时藤。新增枝的同一截交给既有枝印，不另挂常驻模型。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class RoseThornWhipRenderer {
    private static final Vec3 TEMPLATE = new Vec3(73.47182d, -8.82562d, 0.0d);
    private static final double HAND_SIDE = 0.45d;
    private static final double HAND_DROP = 0.35d;
    private static final double HAND_FOLLOW = 3.0d;
    private static final Map<UUID, Cast> CASTS = new LinkedHashMap<>();

    private RoseThornWhipRenderer() {
    }

    public static void bind() {
        RoseThornWhipVisualBridge.bind(RoseThornWhipRenderer::accept);
    }

    public static void accept(RoseThornWhipVisualPacket packet) {
        if (packet == null || packet.castId() == null || CASTS.containsKey(packet.castId())) {
            return;
        }
        int outcome = packet.outcome();
        if (outcome < RoseThornWhipVisualPacket.MISS || outcome > RoseThornWhipVisualPacket.GROWTH) {
            return;
        }
        Vec3 aim = new Vec3(packet.aimX(), packet.aimY(), packet.aimZ());
        if (aim.lengthSqr() <= 1.0E-8d) {
            return;
        }
        Vec3 hand = new Vec3(packet.handX(), packet.handY(), packet.handZ());
        Vec3 limit = new Vec3(packet.limitX(), packet.limitY(), packet.limitZ());
        Vec3 ray = limit.subtract(hand);
        double rayReach = ray.length();
        if (!(rayReach > 1.0E-4d) || rayReach > 6.0001d) {
            return;
        }
        Vec3 unit = ray.scale(1.0d / rayReach);
        Vec3 tip = new Vec3(packet.surfaceX(), packet.surfaceY(), packet.surfaceZ());
        double along = tip.subtract(hand).dot(unit);
        if (!Double.isFinite(along) || along < 0.0d) {
            tip = hand;
            along = 0.0d;
        } else if (along > rayReach) {
            tip = limit;
            along = rayReach;
        } else {
            tip = hand.add(unit.scale(along));
        }
        int added = packet.addedBranch();
        if (outcome != RoseThornWhipVisualPacket.GROWTH || added < 1 || added > 3) {
            added = 0;
        }
        long started = Minecraft.getInstance().level == null ? 0L : Minecraft.getInstance().level.getGameTime();
        CASTS.put(packet.castId(), new Cast(packet.casterEntityId(), hand, unit, limit, tip, along,
                packet.targetEntityId(), packet.targetId(), outcome, added, started));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().isPaused()) {
            return;
        }
        CASTS.values().removeIf(cast -> cast.age() > RoseThornWhipMesh.CLIP_LENGTH);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || CASTS.isEmpty()
                || !RoseThornWhipMesh.available()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        RoseThornWhipMesh mesh = RoseThornWhipMesh.current();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        float partial = event.getPartialTick();
        float[] translation = new float[mesh.nodeCount() * 3];
        float[] rotation = new float[mesh.nodeCount() * 3];
        float[] scale = new float[mesh.nodeCount() * 3];
        Iterator<Cast> casts = CASTS.values().iterator();
        while (casts.hasNext()) {
            Cast cast = casts.next();
            double age = cast.age(partial);
            if (age > RoseThornWhipMesh.CLIP_LENGTH) {
                casts.remove();
                continue;
            }
            Entity caster = entity(cast.casterEntityId);
            if (caster == null || caster.level() != minecraft.level) {
                continue;
            }
            Vec3 hand = movingHand(caster, cast, partial);
            if (hand == null) {
                continue;
            }
            mesh.apply(cast.clip, Math.max(0.0d, age), translation, rotation, scale);
            if (cast.addedBranch > 0 && VineMarkRoseRenderer.sharedSegmentVisible(
                    caster.getUUID(), cast.targetId, cast.addedBranch, partial)) {
                mesh.hideHandoff(scale);
            }
            int light = LevelRenderer.getLightColor(minecraft.level, caster.blockPosition());
            pose.pushPose();
            pose.translate(hand.x - camera.x, hand.y - camera.y, hand.z - camera.z);
            aim(pose, cast.aim);
            fitReach(pose, cast.clip, cast.reach);
            drawSeparated(mesh, pose, buffers, light, translation, rotation, scale);
            pose.popPose();
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (entity != null) {
            CASTS.values().removeIf(cast -> cast.casterEntityId == entity.getId());
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CASTS.clear();
    }

    private static void drawSeparated(RoseThornWhipMesh mesh, PoseStack pose,
                                      MultiBufferSource.BufferSource buffers, int light,
                                      float[] translation, float[] rotation, float[] scale) {
        drawOne(mesh, pose, buffers, RoseThornWhipMaterial.MAIN, RoseThornWhipMesh.MAIN, light,
                translation, rotation, scale);
        drawOne(mesh, pose, buffers, RoseThornWhipMaterial.SHARED, RoseThornWhipMesh.SHARED, light,
                translation, rotation, scale);
        drawOne(mesh, pose, buffers, RoseThornWhipMaterial.DISTAL, RoseThornWhipMesh.DISTAL, light,
                translation, rotation, scale);
    }

    private static void drawOne(RoseThornWhipMesh mesh, PoseStack pose, MultiBufferSource.BufferSource buffers,
                                RenderType type, int material, int light, float[] translation,
                                float[] rotation, float[] scale) {
        mesh.drawMaterial(pose, buffers.getBuffer(type), light, translation, rotation, scale, material);
        buffers.endBatch(type);
    }

    private static String clipName(int outcome) {
        if (outcome == RoseThornWhipVisualPacket.BLOCK) {
            return RoseThornWhipMesh.BLOCK;
        }
        if (outcome == RoseThornWhipVisualPacket.MISS) {
            return RoseThornWhipMesh.MISS;
        }
        return RoseThornWhipMesh.HIT;
    }

    private static Vec3 movingHand(Entity caster, Cast cast, float partial) {
        Vec3 eye = caster.getEyePosition(partial);
        Vec3 side = new Vec3(-cast.aim.z, 0.0d, cast.aim.x);
        if (side.lengthSqr() <= 1.0E-8d) {
            side = new Vec3(1.0d, 0.0d, 0.0d);
        } else {
            side = side.normalize();
        }
        Vec3 current = eye.add(side.scale(HAND_SIDE)).add(0.0d, -HAND_DROP, 0.0d);
        if (current.distanceToSqr(cast.hand) > HAND_FOLLOW * HAND_FOLLOW) {
            return null;
        }
        return current;
    }

    /** 示范轴精确转到锁定射线，再把该片原终点收到真实截距。 */
    private static void aim(PoseStack pose, Vec3 aim) {
        Vector3f from = TEMPLATE.normalize().toVector3f();
        Vector3f to = aim.normalize().toVector3f();
        pose.mulPose(new Quaternionf().rotationTo(from, to));
    }

    private static void fitReach(PoseStack pose, String clip, double reachBlocks) {
        double template = RoseThornWhipMesh.BLOCK.equals(clip) ? RoseThornWhipMesh.BLOCK_REACH
                : RoseThornWhipMesh.MISS.equals(clip) ? RoseThornWhipMesh.MISS_REACH
                : RoseThornWhipMesh.HIT_REACH;
        double actual = Math.max(0.0d, Math.min(6.0d, reachBlocks)) * 16.0d;
        if (actual <= 1.0E-4d || Math.abs(actual - template) <= 0.001d) {
            return;
        }
        pose.scale((float) (actual / template), (float) (actual / template), (float) (actual / template));
    }

    private static Entity entity(int entityId) {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null || entityId < 0 ? null : minecraft.level.getEntity(entityId);
    }

    private static final class Cast {
        private final int casterEntityId;
        private final Vec3 hand;
        private final Vec3 aim;
        private final Vec3 limit;
        private final Vec3 tip;
        private final double reach;
        private final String clip;
        private final int targetEntityId;
        private final UUID targetId;
        private final int outcome;
        private final int addedBranch;
        private final long startedTick;

        private Cast(int casterEntityId, Vec3 hand, Vec3 aim, Vec3 limit, Vec3 tip, double reach,
                     int targetEntityId, UUID targetId, int outcome, int addedBranch, long startedTick) {
            this.casterEntityId = casterEntityId;
            this.hand = hand;
            this.aim = aim;
            this.limit = limit;
            this.tip = tip;
            this.reach = reach;
            this.clip = clipName(outcome);
            this.targetEntityId = targetEntityId;
            this.targetId = targetId;
            this.outcome = outcome;
            this.addedBranch = addedBranch;
            this.startedTick = startedTick;
        }

        private double age() {
            return age(0.0F);
        }

        private double age(float partial) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null) {
                return RoseThornWhipMesh.CLIP_LENGTH + 1.0d;
            }
            return Math.max(0.0d, minecraft.level.getGameTime() - this.startedTick + partial) / 20.0d
                    + RoseThornWhipMesh.CAST_TIME;
        }
    }
}
