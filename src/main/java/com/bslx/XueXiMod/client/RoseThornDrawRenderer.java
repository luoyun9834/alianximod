package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.RoseThornDrawVisualBridge;
import com.bslx.XueXiMod.network.RoseThornDrawVisualPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/** 只播放服务端已经提交的曳棘段。失败和同次复制不建立画面。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class RoseThornDrawRenderer {
    private static final List<DrawVisual> DRAWS = new ArrayList<>();
    private static final List<ReleaseVisual> RELEASES = new ArrayList<>();

    private RoseThornDrawRenderer() {
    }

    public static void bind() {
        RoseThornDrawVisualBridge.bind(RoseThornDrawRenderer::accept);
    }

    public static void accept(RoseThornDrawVisualPacket packet) {
        if (packet == null || packet.eventId() == null) {
            return;
        }
        if (packet.kind() == RoseThornDrawVisualPacket.DISMISS) {
            DRAWS.removeIf(visual -> packet.targetId() != null && packet.targetId().equals(visual.targetId));
            RELEASES.removeIf(visual -> packet.targetId() != null && packet.targetId().equals(visual.targetId));
            return;
        }
        if (packet.kind() == RoseThornDrawVisualPacket.RELEASE) {
            DRAWS.removeIf(visual -> visual.stage > 1 && packet.targetId() != null
                    && packet.targetId().equals(visual.targetId) && packet.casterId() != null
                    && packet.casterId().equals(visual.casterId));
            RELEASES.add(new ReleaseVisual(packet));
            return;
        }
        if (packet.kind() != RoseThornDrawVisualPacket.COMMIT || packet.stage() < 1 || packet.stage() > 3) {
            return;
        }
        for (DrawVisual visual : DRAWS) {
            if (packet.eventId().equals(visual.eventId)) {
                return;
            }
        }
        if (packet.stage() == 3) {
            DRAWS.removeIf(visual -> visual.stage == 2 && packet.targetId() != null
                    && packet.targetId().equals(visual.targetId) && packet.casterId() != null
                    && packet.casterId().equals(visual.casterId));
        }
        DRAWS.add(new DrawVisual(packet));
        VineMarkRoseRenderer.suppressSpend(packet.fragmentId(), packet.slot());
    }

    @SubscribeEvent
    public static void onLivingRender(RenderLivingEvent.Post<?, ?> event) {
        if (!RoseThornDrawMesh.available() || event.getEntity() == null) {
            return;
        }
        RoseThornDrawMesh mesh = RoseThornDrawMesh.current();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource bufferSource = event.getMultiBufferSource();
        var consumer = bufferSource.getBuffer(RoseCaneMaterial.of(RoseThornDrawMesh.TEXTURE));
        int light = LevelRenderer.getLightColor(event.getEntity().level(), event.getEntity().blockPosition());
        float partial = event.getPartialTick();
        for (DrawVisual visual : DRAWS) {
            if (visual.stage > 1 && visual.matches(event.getEntity())) {
                visual.renderBody(mesh, pose, consumer, light, event.getEntity(), partial);
            }
        }
        for (ReleaseVisual visual : RELEASES) {
            if (visual.matches(event.getEntity())) {
                visual.render(mesh, pose, consumer, light, event.getEntity(), partial);
            }
        }
        if (bufferSource instanceof MultiBufferSource.BufferSource buffers) {
            buffers.endBatch(RoseCaneMaterial.of(RoseThornDrawMesh.TEXTURE));
        }
    }

    @SubscribeEvent
    public static void onWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || !RoseThornDrawMesh.available()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        long now = minecraft.level.getGameTime();
        DRAWS.removeIf(visual -> visual.expired(now));
        RELEASES.removeIf(ReleaseVisual::expired);
        RoseThornDrawMesh mesh = RoseThornDrawMesh.current();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        var consumer = buffers.getBuffer(RoseCaneMaterial.of(RoseThornDrawMesh.TEXTURE));
        float partial = minecraft.getFrameTime();
        Iterator<DrawVisual> visuals = DRAWS.iterator();
        while (visuals.hasNext()) {
            DrawVisual visual = visuals.next();
            visual.renderGround(mesh, pose, consumer, camera, minecraft.level, partial);
        }
        buffers.endBatch(RoseCaneMaterial.of(RoseThornDrawMesh.TEXTURE));
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (entity == null) {
            return;
        }
        DRAWS.removeIf(visual -> entity.getUUID().equals(visual.targetId));
        RELEASES.removeIf(visual -> entity.getUUID().equals(visual.targetId));
    }

    private static final class DrawVisual {
        private final UUID eventId;
        private final UUID casterId;
        private final UUID targetId;
        private final int stage;
        private final int outcome;
        private final UUID fragmentId;
        private final int slot;
        private final int bindAge;
        private final boolean crossed;
        private final Vec3 anchor;
        private final Vec3 from;
        private final Vec3 to;
        private final long started;
        private final float[] translation;
        private final float[] rotation;
        private final float[] scale;

        private DrawVisual(RoseThornDrawVisualPacket packet) {
            this.eventId = packet.eventId();
            this.casterId = packet.casterId();
            this.targetId = packet.targetId();
            this.stage = packet.stage();
            this.outcome = packet.outcome();
            this.fragmentId = packet.fragmentId();
            this.slot = packet.slot();
            this.bindAge = packet.bindAgeTicks();
            this.crossed = packet.crossed();
            this.anchor = new Vec3(packet.anchorX(), packet.anchorY(), packet.anchorZ());
            this.from = new Vec3(packet.fromX(), packet.fromY(), packet.fromZ());
            this.to = new Vec3(packet.toX(), packet.toY(), packet.toZ());
            Minecraft minecraft = Minecraft.getInstance();
            this.started = minecraft.level == null ? 0L : minecraft.level.getGameTime();
            RoseThornDrawMesh mesh = RoseThornDrawMesh.current();
            int count = mesh == null ? 0 : mesh.nodeCount();
            this.translation = new float[count * 3];
            this.rotation = new float[count * 3];
            this.scale = new float[count * 3];
        }

        private boolean matches(LivingEntity entity) {
            return entity.getUUID().equals(this.targetId) || (entity.getId() > 0 && entity.getUUID().equals(this.targetId));
        }

        private boolean expired(long now) {
            int age = (int) (now - this.started);
            return this.stage == 1 ? age > 12 : age > 80;
        }

        private void renderGround(RoseThornDrawMesh mesh, PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer consumer,
                                  Vec3 camera, Level level, float partial) {
            if (this.stage != 1) {
                renderHandoff(mesh, pose, consumer, camera, level, partial, null);
                return;
            }
            int age = age(partial);
            if (age > 10) {
                return;
            }
            String clip = this.outcome == RoseThornDrawVisualPacket.INSIDE ? "pull_inside"
                    : this.outcome == RoseThornDrawVisualPacket.WALL ? "pull_wall_stop" : "pull_outside";
            mesh.apply(clip, age / 20.0d, this.translation, this.rotation, this.scale);
            Vector3f pick = VineMarkRoseRenderer.litterLocal(this.fragmentId, this.slot);
            Vector3f foot = displayedFoot(level, partial, true);
            mesh.retarget(clip, Math.min(10, age), this.translation, this.rotation, this.scale, pick, foot, true);
            pose.pushPose();
            pose.translate(this.anchor.x - camera.x, this.anchor.y - camera.y, this.anchor.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(bearing()));
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(this.anchor));
            mesh.draw(pose, consumer, light, this.translation, this.rotation, this.scale, mesh.mask(clip));
            pose.popPose();
            renderHandoff(mesh, pose, consumer, camera, level, partial, null);
        }

        private void renderBody(RoseThornDrawMesh mesh, PoseStack pose,
                                com.mojang.blaze3d.vertex.VertexConsumer consumer, int light,
                                LivingEntity entity, float partial) {
            int age = age(partial);
            String clip = this.stage == 2
                    ? (age < 8 ? "bind_enter_B" : "bind_hold_B")
                    : (age < 8 ? crossClip(this.bindAge) : "bind_hold_BC");
            double sample = age < 8 ? age / 20.0d : 0.0d;
            mesh.apply(clip, sample, this.translation, this.rotation, this.scale);
            Vector3f pick = VineMarkRoseRenderer.litterLocal(this.fragmentId, this.slot);
            mesh.retarget(clip, Math.min(8, age), this.translation, this.rotation, this.scale, pick, null, false);
            float body = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
            pose.pushPose();
            pose.translate(0.0F, 0.02F, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(180.0F - body));
            mesh.draw(pose, consumer, light, this.translation, this.rotation, this.scale, mesh.mask(clip));
            pose.popPose();
        }

        private void renderHandoff(RoseThornDrawMesh mesh, PoseStack pose,
                                   com.mojang.blaze3d.vertex.VertexConsumer consumer, Vec3 camera, Level level,
                                   float partial, LivingEntity ignored) {
            int age = age(partial);
            if (age > 9 || this.slot < 0) {
                return;
            }
            String clip = this.stage == 1 ? "ground_handoff_A" : this.stage == 2 ? "ground_handoff_B" : "ground_handoff_C";
            mesh.apply(clip, age / 20.0d, this.translation, this.rotation, this.scale);
            Vec3 pivot = VineMarkRoseRenderer.litterWorld(this.fragmentId, this.slot);
            if (pivot == null) {
                pivot = this.anchor;
            }
            pose.pushPose();
            pose.translate(pivot.x - camera.x, pivot.y - camera.y, pivot.z - camera.z);
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(pivot));
            VineMarkRoseRenderer.drawSpent(pose, consumer, light, this.fragmentId, this.slot,
                    this.translation, this.rotation, this.scale, mesh.mask(clip));
            pose.popPose();
        }

        private int age(float partial) {
            Minecraft minecraft = Minecraft.getInstance();
            long now = minecraft.level == null ? this.started : minecraft.level.getGameTime();
            return Math.max(0, (int) (now - this.started) + (partial >= 0.5F ? 0 : 0));
        }

        private Vector3f displayedFoot(Level level, float partial, boolean anchorFrame) {
            float eased = Math.min(1.0F, age(partial) / 8.0F);
            Vec3 displayed = this.from.lerp(this.to, eased);
            double dx = displayed.x - this.anchor.x;
            double dz = displayed.z - this.anchor.z;
            double angle = Math.toRadians(bearing());
            double localX = dx * Math.cos(angle) - dz * Math.sin(angle);
            double localZ = dx * Math.sin(angle) + dz * Math.cos(angle);
            return new Vector3f((float) (localX * 16.0d), 0.0F, (float) (localZ * 16.0d));
        }

        private float bearing() {
            double dx = this.from.x - this.anchor.x;
            double dz = this.from.z - this.anchor.z;
            if (dx * dx + dz * dz <= 1.0E-8d) {
                return VineMarkRoseRenderer.litterYaw(this.fragmentId);
            }
            return (float) Math.toDegrees(Math.atan2(-dz, dx));
        }
    }

    private static String crossClip(int age) {
        int bounded = Mth.clamp(age, 1, 8);
        return bounded >= 8 ? "cross_enter_BC" : "cross_enter_BC_age_" + bounded;
    }

    private static final class ReleaseVisual {
        private final UUID casterId;
        private final UUID targetId;
        private final boolean crossed;
        private final long started;
        private final float[] translation;
        private final float[] rotation;
        private final float[] scale;

        private ReleaseVisual(RoseThornDrawVisualPacket packet) {
            this.casterId = packet.casterId();
            this.targetId = packet.targetId();
            this.crossed = packet.crossed();
            Minecraft minecraft = Minecraft.getInstance();
            this.started = minecraft.level == null ? 0L : minecraft.level.getGameTime();
            int count = RoseThornDrawMesh.available() ? RoseThornDrawMesh.current().nodeCount() : 0;
            this.translation = new float[count * 3];
            this.rotation = new float[count * 3];
            this.scale = new float[count * 3];
        }

        private boolean matches(LivingEntity entity) {
            return entity.getUUID().equals(this.targetId);
        }

        private boolean expired() {
            Minecraft minecraft = Minecraft.getInstance();
            long now = minecraft.level == null ? this.started : minecraft.level.getGameTime();
            return now - this.started > 5L;
        }

        private void render(RoseThornDrawMesh mesh, PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer consumer,
                            int light, LivingEntity entity, float partial) {
            Minecraft minecraft = Minecraft.getInstance();
            long now = minecraft.level == null ? this.started : minecraft.level.getGameTime();
            int age = (int) Math.max(0L, now - this.started);
            String clip = this.crossed ? "unbind_BC" : "unbind_B";
            mesh.apply(clip, age / 20.0d, this.translation, this.rotation, this.scale);
            float body = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180.0F - body));
            mesh.draw(pose, consumer, light, this.translation, this.rotation, this.scale, mesh.mask(clip));
            pose.popPose();
        }
    }
}
