package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.VineMarkLitterBridge;
import com.bslx.XueXiMod.network.VineMarkLitterPacket;
import com.bslx.XueXiMod.network.VineMarkVisualBridge;
import com.bslx.XueXiMod.network.VineMarkVisualPacket;
import com.bslx.XueXiMod.status.wood.vine.RoseVineProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.joml.Vector3f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 按权威快照播放确认版缠枝，并让三截落英跟随账本。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class VineMarkRoseRenderer {
    private static final Map<Key, MarkVisual> MARKS = new LinkedHashMap<>();
    private static final Map<UUID, LitterVisual> LITTER = new LinkedHashMap<>();
    private static final ThreadLocal<ModelPart> RIGHT_ARM = new ThreadLocal<>();
    private static final ThreadLocal<ModelPart> LEFT_ARM = new ThreadLocal<>();

    private VineMarkRoseRenderer() {
    }

    public static void bind() {
        VineMarkVisualBridge.bind(VineMarkRoseRenderer::accept);
        VineMarkLitterBridge.bind(VineMarkRoseRenderer::acceptLitter);
    }

    public static void accept(VineMarkVisualPacket packet) {
        if (packet == null || packet.targetId() == null) {
            return;
        }
        Key key = new Key(packet.casterId(), packet.targetId());
        if (packet.branches() <= 0 && !packet.blooming() && !packet.woundVisible() && packet.bleedPulse() <= 0) {
            MARKS.remove(key);
            return;
        }
        MarkVisual visual = MARKS.computeIfAbsent(key, ignored -> new MarkVisual());
        visual.entityId = packet.entityId();
        visual.accept(packet);
    }

    /** 曳棘已经接管这一截的交接时，原共享淡出不再播第二次。 */
    public static void suppressSpend(UUID fragmentId, int slot) {
        LitterVisual visual = fragmentId == null ? null : LITTER.get(fragmentId);
        if (visual != null && slot >= 0 && slot < visual.spendAge.length) {
            visual.spendAge[slot] = Integer.MIN_VALUE;
            visual.present[slot] = false;
        }
    }

    public static Vec3 litterWorld(UUID fragmentId, int slot) {
        LitterVisual visual = fragmentId == null ? null : LITTER.get(fragmentId);
        if (visual == null || slot < 0 || slot > 2) {
            return null;
        }
        return visual.support == null ? new Vec3(visual.anchorX, visual.anchorY, visual.anchorZ) : visual.support;
    }

    /** 当前维度里、指定落点上已经可消费的共享落英。伏棘只用来撤掉自己的余瓣。 */
    public static boolean litterCovers(String dimensionId, int slot, Vec3 anchor) {
        if (dimensionId == null || anchor == null || slot < 0 || slot > 2) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !dimensionId.equals(minecraft.level.dimension().location().toString())) {
            return false;
        }
        long now = minecraft.level.getGameTime();
        for (LitterVisual visual : LITTER.values()) {
            if (!visual.present[slot] || visual.expired(now) || !dimensionId.equals(visual.dimensionId)) {
                continue;
            }
            if (anchor.distanceToSqr(visual.anchorX, visual.anchorY, visual.anchorZ) <= 0.25d * 0.25d) {
                return true;
            }
        }
        return false;
    }

    public static boolean litterResolved(String dimensionId, int slot, Vec3 anchor) {
        if (dimensionId == null || anchor == null || slot < 0 || slot > 2) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !dimensionId.equals(minecraft.level.dimension().location().toString())) {
            return false;
        }
        for (LitterVisual visual : LITTER.values()) {
            if (!dimensionId.equals(visual.dimensionId)) {
                continue;
            }
            if (anchor.distanceToSqr(visual.anchorX, visual.anchorY, visual.anchorZ) <= 0.25d * 0.25d) {
                return true;
            }
        }
        return false;
    }

    public static Vector3f litterLocal(UUID fragmentId, int slot) {
        return new Vector3f(slot == 1 ? 8.0F : slot == 2 ? -4.8F : -4.0F, 0.16F,
                slot == 1 ? -6.0F : slot == 2 ? -8.3F : 4.2F);
    }

    public static float litterYaw(UUID fragmentId) {
        LitterVisual visual = fragmentId == null ? null : LITTER.get(fragmentId);
        return visual == null ? 0.0F : visual.yaw;
    }

    public static void drawSpent(PoseStack pose, VertexConsumer consumer, int light, UUID fragmentId, int slot,
                                 float[] translation, float[] rotation, float[] scale, int[] ignoredRoots) {
        if (!RoseCaneMesh.available() || slot < 0 || slot > 2) {
            return;
        }
        RoseCaneMesh mesh = RoseCaneMesh.current();
        LitterVisual visual = fragmentId == null ? null : LITTER.get(fragmentId);
        if (visual != null) {
            mesh.drawDetached(pose, consumer, light, visual.translation, visual.rotation, visual.scale,
                    mesh.litter(slot));
            return;
        }
        mesh.drawDetached(pose, consumer, light, translation, rotation, scale, mesh.litter(slot));
    }

    public static void acceptLitter(VineMarkLitterPacket packet) {
        if (packet == null || packet.fragmentId() == null) {
            return;
        }
        if (!packet.present()) {
            LITTER.remove(packet.fragmentId());
            return;
        }
        LitterVisual visual = LITTER.computeIfAbsent(packet.fragmentId(), ignored -> new LitterVisual());
        visual.accept(packet);
    }

    public static void captureArms(HumanoidModel<?> model) {
        RIGHT_ARM.set(model == null ? null : model.rightArm);
        LEFT_ARM.set(model == null ? null : model.leftArm);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isPaused() || minecraft.level == null) {
            return;
        }
        long now = minecraft.level.getGameTime();
        MARKS.values().removeIf(visual -> !visual.advance(now));
        for (LitterVisual visual : LITTER.values()) {
            visual.advance(now);
        }
    }

    @SubscribeEvent
    public static void onLivingRender(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || !RoseCaneMesh.available()) {
            return;
        }
        List<MarkVisual> visuals = visualsFor(entity);
        if (visuals.isEmpty()) {
            return;
        }
        RoseCaneMesh mesh = RoseCaneMesh.current();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource bufferSource = event.getMultiBufferSource();
        VertexConsumer consumer = bufferSource.getBuffer(RoseCaneMaterial.CUTOUT);
        int packedLight = LevelRenderer.getLightColor(entity.level(), entity.blockPosition());
        float partialTick = event.getPartialTick();
        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float scale = entity.getBbHeight() / 1.8F;
        pose.pushPose();
        pose.translate(0.0F, entity.getBbHeight() + 0.001F, 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        pose.scale(-scale, -scale, scale);
        for (MarkVisual visual : visuals) {
            visual.sample(mesh, Mth.frac(partialTick));
            mesh.draw(pose, consumer, packedLight, visual.translation, visual.rotation, visual.scale,
                    mesh.targetRoot(), true);
            applyArm(RIGHT_ARM.get(), mesh.rightArm(), visual, pose, consumer, packedLight, mesh);
            applyArm(LEFT_ARM.get(), mesh.leftArm(), visual, pose, consumer, packedLight, mesh);
        }
        pose.popPose();
        if (bufferSource instanceof MultiBufferSource.BufferSource buffers) {
            buffers.endBatch(RoseCaneMaterial.CUTOUT);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES
                || LITTER.isEmpty() || !RoseCaneMesh.available()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        RoseCaneMesh mesh = RoseCaneMesh.current();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RoseCaneMaterial.CUTOUT);
        float partialTick = minecraft.getFrameTime();
        String dimension = minecraft.level.dimension().location().toString();
        Iterator<LitterVisual> visuals = LITTER.values().iterator();
        while (visuals.hasNext()) {
            LitterVisual visual = visuals.next();
            if (!dimension.equals(visual.dimensionId)) {
                continue;
            }
            if (visual.expired(minecraft.level.getGameTime())) {
                visual.expire();
            }
            visual.sample(mesh, partialTick);
            pose.pushPose();
            Vec3 support = visual.support(minecraft.level);
            pose.translate(support.x - camera.x, support.y - camera.y, support.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(-visual.yaw));
            for (int slot = 0; slot < 3; slot++) {
                if (!visual.visible(slot)) {
                    continue;
                }
                Vec3 projectile = projectilePosition(visual.fragmentId, slot, partialTick);
                if (projectile != null) {
                    pose.pushPose();
                    pose.translate(projectile.x - support.x, projectile.y - support.y, projectile.z - support.z);
                    mesh.drawDetached(pose, consumer, light(minecraft.level, projectile), visual.translation,
                            visual.rotation, visual.scale, mesh.litter(slot));
                    pose.popPose();
                } else {
                    mesh.drawDetached(pose, consumer, light(minecraft.level, support), visual.translation,
                            visual.rotation, visual.scale, mesh.litter(slot));
                }
            }
            pose.popPose();
            if (!visual.alive()) {
                visuals.remove();
            }
        }
        buffers.endBatch(RoseCaneMaterial.CUTOUT);
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (entity != null) {
            MARKS.entrySet().removeIf(entry -> entity.getUUID().equals(entry.getKey().targetId));
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        MARKS.clear();
        LITTER.clear();
    }

    private static void applyArm(ModelPart part, int armNode, MarkVisual visual, PoseStack pose,
                                 VertexConsumer consumer, int packedLight, RoseCaneMesh mesh) {
        if (part == null || armNode < 0) {
            return;
        }
        int offset = armNode * 3;
        part.xRot += (float) Math.toRadians(visual.rotation[offset]);
        part.yRot += (float) Math.toRadians(visual.rotation[offset + 1]);
        part.zRot += (float) Math.toRadians(visual.rotation[offset + 2]);
    }

    private static List<MarkVisual> visualsFor(LivingEntity entity) {
        List<MarkVisual> visuals = new ArrayList<>();
        for (Map.Entry<Key, MarkVisual> entry : MARKS.entrySet()) {
            if (entity.getUUID().equals(entry.getKey().targetId)
                    || (entry.getValue().entityId == entity.getId() && entry.getValue().entityId > 0)) {
                visuals.add(entry.getValue());
            }
        }
        return visuals;
    }

    /**
     * 同一施术者和目标的对应段已经长出可见几何。
     * 首枝看 A06–08，第二枝看袖印中段，第三枝看含苞枝中段；其他枝不挡这条棘鞭。
     */
    public static boolean sharedSegmentVisible(UUID casterId, UUID targetId, int addedBranch, float partialTick) {
        if (casterId == null || targetId == null || addedBranch < 1 || addedBranch > 3) {
            return false;
        }
        MarkVisual visual = MARKS.get(new Key(casterId, targetId));
        if (visual == null || !RoseCaneMesh.available()) {
            return false;
        }
        return visual.segmentVisible(RoseCaneMesh.current(), addedBranch, partialTick);
    }

    private static Vec3 projectilePosition(UUID fragmentId, int slot, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || fragmentId == null) {
            return null;
        }
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof RoseVineProjectile projectile && fragmentId.equals(projectile.litterId())
                    && projectile.litterSlot() == slot) {
                return projectile.getPosition(partialTick);
            }
        }
        return null;
    }

    private static int light(Level level, Vec3 position) {
        return LevelRenderer.getLightColor(level, BlockPos.containing(position));
    }

    private record Key(UUID casterId, UUID targetId) {
    }

    private static final class MarkVisual {
        private int entityId = -1;
        private int branches;
        private boolean bud;
        private boolean bound;
        private boolean blooming;
        private boolean woundVisible;
        private int bleedPulse;
        private boolean bleedFinishing;
        private long revision = -1L;
        private int bindAge;
        private int releaseAge = Integer.MAX_VALUE;
        private int secondAge = Integer.MAX_VALUE;
        private int thirdAge = Integer.MAX_VALUE;
        private int bloomAge = Integer.MAX_VALUE;
        private int woundAge = Integer.MAX_VALUE;
        private int pulseAge = Integer.MAX_VALUE;
        private int clearAge = Integer.MAX_VALUE;
        private boolean removing;
        private final float[] translation = new float[191 * 3];
        private final float[] rotation = new float[191 * 3];
        private final float[] scale = new float[191 * 3];

        private void accept(VineMarkVisualPacket packet) {
            if (packet.revision() == this.revision) {
                return;
            }
            boolean first = this.revision < 0L;
            if (packet.branches() >= 1 && this.branches < 1) {
                this.bindAge = 0;
                this.releaseAge = Integer.MAX_VALUE;
            }
            if (packet.branches() >= 2 && this.branches < 2) {
                this.secondAge = 0;
            }
            if (packet.bud() && !this.bud) {
                this.thirdAge = 0;
                this.bindAge = 0;
                this.releaseAge = Integer.MAX_VALUE;
            }
            if (!packet.bound() && this.bound) {
                this.releaseAge = 0;
            }
            if (packet.blooming() && !this.blooming) {
                this.bloomAge = 0;
                this.woundAge = 0;
            }
            if (packet.bleedPulse() > this.bleedPulse) {
                this.pulseAge = 0;
                if (packet.bleedFinishing()) {
                    this.clearAge = 3;
                }
            }
            if (!packet.woundVisible() && this.woundVisible && this.clearAge == Integer.MAX_VALUE) {
                this.clearAge = 0;
            }
            if (first && packet.branches() > 0) {
                this.bindAge = packet.bud() ? 11 : 5;
                this.secondAge = packet.branches() >= 2 ? 6 : Integer.MAX_VALUE;
                this.thirdAge = packet.bud() ? 11 : Integer.MAX_VALUE;
                this.releaseAge = packet.bound() ? Integer.MAX_VALUE : 5;
            }
            this.branches = packet.branches();
            this.bud = packet.bud();
            this.bound = packet.bound();
            this.blooming = packet.blooming();
            this.woundVisible = packet.woundVisible();
            this.bleedPulse = packet.bleedPulse();
            this.bleedFinishing = packet.bleedFinishing();
            this.revision = packet.revision();
        }

        private boolean advance(long ignoredNow) {
            this.bindAge = advance(this.bindAge);
            this.releaseAge = advance(this.releaseAge);
            this.secondAge = advance(this.secondAge);
            this.thirdAge = advance(this.thirdAge);
            this.bloomAge = advance(this.bloomAge);
            this.woundAge = advance(this.woundAge);
            this.pulseAge = advance(this.pulseAge);
            this.clearAge = advance(this.clearAge);
            if (this.bloomAge != Integer.MAX_VALUE && this.bloomAge > 22) {
                this.removing = true;
            }
            return !this.removing || this.bloomAge <= 22 || this.pulseAge <= 3 || this.clearAge <= 1;
        }

        private boolean segmentVisible(RoseCaneMesh mesh, int addedBranch, float partial) {
            this.sample(mesh, partial);
            int root = mesh.sharedSegment(addedBranch);
            if (root < 0) {
                return false;
            }
            int offset = root * 3;
            return Math.abs(this.scale[offset]) > RoseCaneMesh.HIDDEN
                    || Math.abs(this.scale[offset + 1]) > RoseCaneMesh.HIDDEN
                    || Math.abs(this.scale[offset + 2]) > RoseCaneMesh.HIDDEN;
        }

        private void sample(RoseCaneMesh mesh, float partial) {
            mesh.base(this.translation, this.rotation, this.scale);
            play(mesh, "first_bind", this.bindAge, partial);
            if (this.thirdAge != Integer.MAX_VALUE) {
                play(mesh, "third_closed", this.thirdAge, partial);
            }
            if (this.releaseAge != Integer.MAX_VALUE && this.bloomAge == Integer.MAX_VALUE) {
                play(mesh, "release_bind", this.releaseAge, partial);
            }
            play(mesh, "second_mark", this.secondAge, partial);
            play(mesh, "bloom_extract", this.bloomAge, partial);
            play(mesh, "wound_appear", this.woundAge, partial);
            play(mesh, "bleed_pulse", this.pulseAge, partial);
            play(mesh, "wound_clear", this.clearAge, partial);
        }

        private static int advance(int age) {
            return age == Integer.MAX_VALUE ? age : age + 1;
        }

        private void play(RoseCaneMesh mesh, String clip, int age, float partial) {
            if (age != Integer.MAX_VALUE) {
                mesh.apply(clip, Math.max(0.0F, age - 1.0F + partial), this.translation, this.rotation, this.scale);
            }
        }
    }

    private static final class LitterVisual {
        private int revision;
        private int lowInclusive;
        private int highExclusive;
        private long expireGameTime;
        private String dimensionId = "";
        private double anchorX;
        private double anchorY;
        private double anchorZ;
        private float yaw;
        private int bloomAge = Integer.MAX_VALUE;
        private final int[] spendAge = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
        private final int[] expireAge = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
        private final boolean[] present = new boolean[3];
        private boolean started;
        private Vec3 support;
        private UUID fragmentId;
        private final float[] translation = new float[191 * 3];
        private final float[] rotation = new float[191 * 3];
        private final float[] scale = new float[191 * 3];

        private void accept(VineMarkLitterPacket packet) {
            int root = packet.lowInclusive() - Math.floorMod(packet.lowInclusive(), 3);
            boolean[] next = new boolean[3];
            for (int unit = packet.lowInclusive(); unit < packet.highExclusive(); unit++) {
                int slot = unit - root;
                if (slot >= 0 && slot < 3) {
                    next[slot] = true;
                }
            }
            if (this.started) {
                for (int slot = 0; slot < 3; slot++) {
                    if (this.present[slot] && !next[slot] && this.spendAge[slot] == Integer.MAX_VALUE) {
                        this.spendAge[slot] = 0;
                    }
                }
            } else {
                this.bloomAge = 22;
            }
            System.arraycopy(next, 0, this.present, 0, 3);
            this.revision = packet.revision();
            this.lowInclusive = packet.lowInclusive();
            this.highExclusive = packet.highExclusive();
            this.expireGameTime = packet.expireGameTime();
            this.dimensionId = packet.dimensionId();
            this.anchorX = packet.anchorX();
            this.anchorY = packet.anchorY();
            this.anchorZ = packet.anchorZ();
            this.yaw = packet.yaw();
            this.fragmentId = packet.fragmentId();
            this.started = true;
            this.support = null;
        }

        private void advance(long ignoredNow) {
            this.bloomAge = this.bloomAge == Integer.MAX_VALUE ? Integer.MAX_VALUE : this.bloomAge + 1;
            for (int slot = 0; slot < 3; slot++) {
                this.spendAge[slot] = this.spendAge[slot] == Integer.MAX_VALUE ? Integer.MAX_VALUE : this.spendAge[slot] + 1;
                this.expireAge[slot] = this.expireAge[slot] == Integer.MAX_VALUE ? Integer.MAX_VALUE : this.expireAge[slot] + 1;
            }
        }

        private void expire() {
            for (int slot = 0; slot < 3; slot++) {
                if (this.present[slot] && this.expireAge[slot] == Integer.MAX_VALUE) {
                    this.expireAge[slot] = 0;
                    this.present[slot] = false;
                }
            }
        }

        private boolean expired(long now) {
            return this.expireGameTime > 0L && now >= this.expireGameTime;
        }

        private boolean visible(int slot) {
            return this.present[slot] || this.spendAge[slot] <= 10 || this.expireAge[slot] <= 1;
        }

        private boolean alive() {
            for (int slot = 0; slot < 3; slot++) {
                if (visible(slot)) {
                    return true;
                }
            }
            return false;
        }

        private void sample(RoseCaneMesh mesh, float partial) {
            mesh.base(this.translation, this.rotation, this.scale);
            if (this.bloomAge != Integer.MAX_VALUE) {
                mesh.apply("bloom_extract", Math.max(0.0F, this.bloomAge - 1.0F + partial),
                        this.translation, this.rotation, this.scale);
            }
            for (int slot = 0; slot < 3; slot++) {
                if (this.spendAge[slot] != Integer.MAX_VALUE) {
                    applyToLitter(mesh, "spend_one", this.spendAge[slot] - 1.0F + partial, slot);
                }
                if (this.expireAge[slot] != Integer.MAX_VALUE) {
                    applyToLitter(mesh, "expire_one", this.expireAge[slot] - 1.0F + partial, slot);
                }
            }
        }

        private void applyToLitter(RoseCaneMesh mesh, String clip, float tick, int slot) {
            float[] sourceTranslation = this.translation.clone();
            float[] sourceRotation = this.rotation.clone();
            float[] sourceScale = this.scale.clone();
            mesh.apply(clip, Math.max(0.0F, tick), sourceTranslation, sourceRotation, sourceScale);
            int source = mesh.litter(0) * 3;
            int destination = mesh.litter(slot) * 3;
            System.arraycopy(sourceTranslation, source, this.translation, destination, 3);
            System.arraycopy(sourceRotation, source, this.rotation, destination, 3);
            System.arraycopy(sourceScale, source, this.scale, destination, 3);
        }

        private Vec3 support(Level level) {
            if (this.support != null) {
                return this.support;
            }
            Vec3 from = new Vec3(this.anchorX, this.anchorY + 1.5d, this.anchorZ);
            Vec3 to = new Vec3(this.anchorX, this.anchorY - 8.0d, this.anchorZ);
            BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, Minecraft.getInstance().player));
            this.support = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation()
                    : new Vec3(this.anchorX, this.anchorY, this.anchorZ);
            return this.support;
        }
    }
}
