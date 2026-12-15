package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.training.TrainingDummyEntity;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimClient;
import com.bslx.XueXiMod.playeranim.PeachZhuozhuoPlayerAnim;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoAttach.RawBox;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.LandingData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.NodeData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.PointData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.TrackData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPetals.NodeDraw;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPetals.PetalId;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPetals.PetalPose;
import com.bslx.XueXiMod.network.PeachZhuozhuoVisualBridge;
import com.bslx.XueXiMod.network.PeachZhuozhuoVisualPacket;
import com.bslx.XueXiMod.network.PeachZhuozhuoVisualPacket.BranchFact;
import com.bslx.XueXiMod.network.PeachZhuozhuoVisualPacket.LotFact;
import com.bslx.XueXiMod.mixin.client.PoseStackFramesAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 灼灼桃花 v3r2 的客户端画面。
 * 枝身挂在当前实体这次的模型上；离萼后的瓣进入世界坐标。真剑仍走 {@link PeachZhuozhuoStroke}。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class PeachZhuozhuoRenderer {
    private static final float[] SUPPORT_NORMAL = {0.0F, 1.0F, 0.0F};
    private static final float OPEN_LIMIT = 0.34F;
    private static final float CALYX_LIMIT = 0.37F;
    private static final long EVENT_MEMORY = 12_000L;

    private static final Map<GroupKey, GroupVisual> GROUPS = new ConcurrentHashMap<>();
    private static final Map<GroupKey, GroupTomb> GROUP_TOMBS = new ConcurrentHashMap<>();
    private static final Map<UUID, BloomVisual> BLOOMS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> BLOOM_EVENTS = new ConcurrentHashMap<>();
    private static final Map<UUID, LotVisual> LOTS = new ConcurrentHashMap<>();
    private static final Map<UUID, StrokeVisual> STROKES = new ConcurrentHashMap<>();
    private static final ThreadLocal<ModelFrame> MODEL_FRAME = new ThreadLocal<>();
    private static final ThreadLocal<ModelPart> BODY = new ThreadLocal<>();
    private static final ThreadLocal<ModelPart> LEFT_ARM = new ThreadLocal<>();
    private static final ThreadLocal<ModelPart> RIGHT_ARM = new ThreadLocal<>();
    private static final ThreadLocal<ModelPart> LEFT_LEG = new ThreadLocal<>();
    private static final ThreadLocal<ModelPart> RIGHT_LEG = new ThreadLocal<>();

    private PeachZhuozhuoRenderer() {
    }

    public static void bind() {
        PeachZhuozhuoVisualBridge.bind(PeachZhuozhuoRenderer::accept);
    }

    public static void accept(PeachZhuozhuoVisualPacket packet) {
        if (packet == null) {
            return;
        }
        if (packet.kind() == PeachZhuozhuoVisualPacket.PLANT) {
            return;
        }
        if (packet.kind() == PeachZhuozhuoVisualPacket.ACTIVATE) {
            rememberStroke(packet.casterId(), packet.dimensionId(), packet.roundId(), true, packet.startedGameTime());
            return;
        }
        if (packet.kind() == PeachZhuozhuoVisualPacket.CLEAR) {
            rememberStroke(packet.casterId(), packet.dimensionId(), packet.roundId(), false, packet.startedGameTime());
            return;
        }
        if (!sameWorld(packet.dimensionId())) {
            return;
        }
        if (packet.kind() == PeachZhuozhuoVisualPacket.GROUP) {
            acceptGroup(packet);
            return;
        }
        if (packet.kind() == PeachZhuozhuoVisualPacket.BLOOM) {
            acceptBloom(packet);
            return;
        }
        if (packet.kind() == PeachZhuozhuoVisualPacket.LOTS) {
            acceptLots(packet);
        }
    }

    public static boolean activeStroke(UUID playerId) {
        StrokeVisual stroke = playerId == null ? null : STROKES.get(playerId);
        return stroke != null && stroke.applied && stroke.active && currentTime() - stroke.started < 70L;
    }

    /** 兼容原版人形 setupAnim 的采样。枝的落点不再读这些线程值。 */
    public static void capture(HumanoidModel<?> model) {
        if (model == null) {
            return;
        }
        BODY.set(model.body);
        LEFT_ARM.set(model.leftArm);
        RIGHT_ARM.set(model.rightArm);
        LEFT_LEG.set(model.leftLeg);
        RIGHT_LEG.set(model.rightLeg);
    }

    public static ModelPart mainArm(boolean leftHand) {
        return leftHand ? LEFT_ARM.get() : RIGHT_ARM.get();
    }

    public static float strokeSeconds(UUID playerId) {
        StrokeVisual stroke = playerId == null ? null : STROKES.get(playerId);
        return stroke == null || !stroke.applied ? 0.0F : (currentTime() - stroke.started) / 20.0F;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || level() == null) {
            return;
        }
        long now = currentTime();
        GROUPS.entrySet().removeIf(entry -> entry.getValue().expired(now));
        BLOOM_EVENTS.entrySet().removeIf(entry -> now - entry.getValue() > EVENT_MEMORY);
        GROUP_TOMBS.entrySet().removeIf(entry -> now - entry.getValue().seen() > EVENT_MEMORY
                && !GROUPS.containsKey(entry.getKey()) && !hasBloom(entry.getKey()));
        GROUPS.entrySet().removeIf(entry -> {
            GroupVisual group = entry.getValue();
            group.retired = bloomHidesGroup(entry.getKey(), exactNow());
            return PeachZhuozhuoVisualLife.finishedGroup(group.retired);
        });
        retireFinished(now);
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ClientLevel client) || client != level() || event.getChunk() == null) {
            return;
        }
        int chunkX = event.getChunk().getPos().x;
        int chunkZ = event.getChunk().getPos().z;
        Set<UUID> flying = flyingFragments();
        LOTS.entrySet().removeIf(entry -> inChunk(entry.getValue(), chunkX, chunkZ)
                && !flying.contains(entry.getKey()));
    }

    @SubscribeEvent
    public static void beforeLiving(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || event.getRenderer() == null) {
            MODEL_FRAME.remove();
            return;
        }
        MODEL_FRAME.set(new ModelFrame(entity, event.getRenderer().getModel(), event.getPoseStack(),
                event.getMultiBufferSource(), event.getPackedLight(), event.getPartialTick()));
    }

    /** 身体绘制当时的模型矩阵。Post 事件已经把这一层弹掉，所以不在那里挂花。 */
    public static void afterBody() {
        ModelFrame frame = MODEL_FRAME.get();
        if (frame == null || frame.model == null || level() == null || !PeachZhuozhuoMesh.available()) {
            return;
        }
        boolean drew = false;
        for (BloomVisual bloom : BLOOMS.values()) {
            if (!bloom.targetId.equals(frame.entity.getUUID()) || !sameWorld(bloom.dimensionId)) {
                continue;
            }
            retireMatching(bloom, exactNow(frame.partial));
            float[][] remembered = new float[3][];
            float[] rememberedSecond = new float[3];
            boolean[] rememberedPresent = new boolean[3];
            for (int slot = 0; slot < 3; slot++) {
                remembered[slot] = bloom.previousSocket[slot] == null ? null : bloom.previousSocket[slot].clone();
                rememberedSecond[slot] = bloom.previousSecond[slot];
                rememberedPresent[slot] = bloom.hasPrevious[slot];
            }
            captureSockets(bloom, frame.entity, frame.model, frame.pose, frame.partial);
            for (int slot = 0; slot < 3; slot++) {
                bloom.previousSocket[slot] = remembered[slot];
                bloom.previousSecond[slot] = rememberedSecond[slot];
                bloom.hasPrevious[slot] = rememberedPresent[slot];
            }
            advance(bloom, frame.partial);
            captureSockets(bloom, frame.entity, frame.model, frame.pose, frame.partial);
            if (!bloom.detached && !bloom.entityGone
                    && drawBloomBody(bloom, frame.entity, frame.model, frame.pose, frame.buffers, frame.light,
                    frame.partial)) {
                drew = true;
            }
        }
        for (GroupVisual group : GROUPS.values()) {
            if (!group.targetId.equals(frame.entity.getUUID()) || !sameWorld(group.dimensionId)) {
                continue;
            }
            group.retired = bloomHidesGroup(group.key, exactNow(frame.partial));
            if (group.retired) {
                continue;
            }
            if (drawPlanted(group, frame.entity, frame.model, frame.pose, frame.buffers, frame.light, frame.partial)) {
                drew = true;
            }
        }
        if (drew) {
            flush(frame.buffers);
        }
    }

    @SubscribeEvent
    public static void afterLiving(RenderLivingEvent.Post<?, ?> event) {
        MODEL_FRAME.remove();
    }

    @SubscribeEvent
    public static void onWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || level() == null) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        int trailLight = LevelRenderer.getLightColor(level(), BlockPos.containing(camera));
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        PeachZhuozhuoStroke.drawWorld(pose, buffers, trailLight);
        pose.popPose();
        if (!PeachZhuozhuoMesh.available()) {
            flush(buffers);
            return;
        }
        PeachZhuozhuoMesh mesh = PeachZhuozhuoMesh.current();
        float partial = event.getPartialTick();
        drawDummies(pose, buffers, camera, partial);
        for (BloomVisual bloom : BLOOMS.values()) {
            if (!sameWorld(bloom.dimensionId)) {
                continue;
            }
            advance(bloom, partial);
            drawPetals(mesh, pose, buffers, camera, bloom);
            drawCuts(pose, buffers, camera, bloom, partial);
        }
        for (LotVisual lot : LOTS.values()) {
            if (lot.bloomed || !sameWorld(lot.dimensionId) || PeachFlyingPetalsRenderer.claimed(lot.fragmentId)) {
                continue;
            }
            if (PeachGatheredPetalsRenderer.claimed(lot.fragmentId)) {
                continue;
            }
            if (PeachSnapBlossomVisual.hides(lot.fragmentId)) {
                continue;
            }
            drawFallback(mesh, pose, buffers, camera, lot);
        }
        flush(buffers);
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    /** 重进世界后，已记下的附魔按当前客户端世界重新挂上。 */
    @SubscribeEvent
    public static void onClientLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        refreshStrokes();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() != null && event.getLevel().isClientSide()) {
            clearWorldVisuals();
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (!(event.getLevel() instanceof ClientLevel client) || client != level() || !(entity instanceof LivingEntity)) {
            return;
        }
        if (entity instanceof Player) {
            hideStroke(entity.getUUID());
        }
        Entity.RemovalReason reason = entity.getRemovalReason();
        if (reason == null || reason == Entity.RemovalReason.UNLOADED_TO_CHUNK
                || reason == Entity.RemovalReason.UNLOADED_WITH_PLAYER
                || reason == Entity.RemovalReason.CHANGED_DIMENSION) {
            return;
        }
        leaveTarget(entity.getUUID());
    }

    private static void acceptGroup(PeachZhuozhuoVisualPacket packet) {
        GroupKey key = key(packet);
        if (key == null) {
            return;
        }
        long tomb = tombNotice(key);
        GroupVisual existing = GROUPS.get(key);
        long seen = existing == null ? tomb : Math.max(tomb, existing.notice);
        if (packet.notice() <= seen) {
            return;
        }
        if (packet.stage() <= 0) {
            GROUPS.remove(key);
            GROUP_TOMBS.put(key, new GroupTomb(packet.notice(), currentTime()));
            return;
        }
        GroupVisual group = existing == null ? new GroupVisual(key) : existing;
        group.notice = packet.notice();
        group.entityId = packet.targetEntityId();
        group.stage = packet.stage();
        group.expireGameTime = packet.expireGameTime();
        group.retired = bloomHidesGroup(key, exactNow());
        group.budGameTime = packet.startedGameTime();
        group.wetFull = packet.active();
        group.replace(packet.branches(), exactNow(), gameNow());
        if (group.stage >= 3 && group.closeStarted == 0L) {
            group.closeStarted = group.budGameTime > 0L ? group.budGameTime : currentTime();
        }
        GROUPS.put(key, group);
    }

    private static void acceptBloom(PeachZhuozhuoVisualPacket packet) {
        long gameNow = gameNow();
        if (packet.eventId() == null
                || PeachZhuozhuoVisualLife.duplicateEvent(BLOOM_EVENTS.putIfAbsent(packet.eventId(), gameNow) != null)) {
            return;
        }
        GroupKey key = key(packet);
        if (key == null) {
            return;
        }
        if (!PeachZhuozhuoVisualLife.bloomAccepted(tombNotice(key), packet.notice())) {
            return;
        }
        GroupVisual group = GROUPS.get(key);
        BloomVisual bloom = new BloomVisual(packet.eventId(), key, packet.targetId(), packet.dimensionId(), gameNow);
        float delay = PlayerAnimClient.peachContactRemainingTicks(packet.casterId(), true);
        bloom.receivedTick = gameNow;
        bloom.visualStartTick = exactNow() + delay;
        retireMatching(bloom, exactNow());
        GROUP_TOMBS.put(key, new GroupTomb(
                PeachZhuozhuoVisualLife.tombNotice(tombNotice(key), packet.notice()), currentTime()));
        bloom.entityId = packet.targetEntityId();
        bloom.notice = packet.notice();
        bloom.readBranches(packet.branches());
        if (group != null) {
            bloom.carriedOpen = PeachChargeBloom.sourceSeconds(chargeProgress(group, 0.0F));
            for (int slot = 0; slot < 3; slot++) {
                if (group.lastSocket[slot] == null) {
                    continue;
                }
                bloom.previousSocket[slot] = group.lastSocket[slot].clone();
                bloom.previousSecond[slot] = 0.0F;
                bloom.hasPrevious[slot] = true;
            }
        }
        List<LotFact> fresh = new ArrayList<>();
        for (LotFact fact : packet.lots()) {
            if (acceptFact(fact, true)) {
                fresh.add(fact);
            }
        }
        fresh.sort(Comparator.comparingInt(LotFact::lotIndex));
        addPetals(bloom, fresh);
        BLOOMS.put(bloom.eventId, bloom);
    }

    /**
     * 花包可能比动作包先到。动作真正挂上后，只校准同一收包窗口里还没开播的同类特效；
     * 更早或另一类仍在等的延迟先清掉，避免快攻把上一击一直留在接触帧后面。
     */
    public static void alignRecentCasterVisuals(UUID casterId, ResourceLocation animationId, float delayTicks) {
        if (casterId == null || animationId == null) {
            return;
        }
        boolean bloom = PeachZhuozhuoPlayerAnim.bloomAttack(animationId);
        if (!bloom && !PeachZhuozhuoPlayerAnim.branchAttack(animationId)) {
            return;
        }
        ArrayList<PeachZhuozhuoPlayerAnim.VisualWait> waits = new ArrayList<>();
        for (GroupVisual group : GROUPS.values()) {
            if (casterId.equals(group.casterId())) {
                waits.add(group);
            }
        }
        for (BloomVisual visual : BLOOMS.values()) {
            if (casterId.equals(visual.casterId())) {
                waits.add(visual);
            }
        }
        PeachZhuozhuoPlayerAnim.alignWaits(waits, bloom, exactNow(), gameNow(), delayTicks);
    }

    private static void acceptLots(PeachZhuozhuoVisualPacket packet) {
        for (LotFact fact : packet.lots()) {
            boolean created = acceptFact(fact, false);
            if (!created || !fact.present() || !fact.groundOnly()) {
                continue;
            }
            LotVisual lot = LOTS.get(fact.fragmentId());
            if (lot != null && !lot.bloomed) {
                lot.fallback(fact.pieceCount());
            }
        }
    }

    /** @return 这次修订第一次被收下 */
    private static boolean acceptFact(LotFact fact, boolean fromBloom) {
        if (fact == null || fact.fragmentId() == null || fact.revision() < 1) {
            return false;
        }
        LotVisual lot = LOTS.get(fact.fragmentId());
        if (lot != null && fact.revision() < lot.revision) {
            return false;
        }
        if (lot != null && fact.revision() == lot.revision) {
            if (!fromBloom || lot.bloomed) {
                return false;
            }
            lot.bloomed = true;
            claimPetals(lot);
            return true;
        }
        if (fact.reason() == PeachZhuozhuoVisualPacket.REASON_UNWATCH) {
            if (lot == null) {
                lot = new LotVisual(fact.fragmentId());
                LOTS.put(fact.fragmentId(), lot);
            }
            copyFact(lot, fact);
            lot.unwatched = true;
            if (flying(fact.fragmentId())) {
                lot.present = true;
            } else {
                lot.present = false;
            }
            return false;
        }
        if (lot == null) {
            lot = new LotVisual(fact.fragmentId());
            LOTS.put(fact.fragmentId(), lot);
        }
        copyFact(lot, fact);
        lot.unwatched = false;
        claimPetals(lot);
        if (fromBloom) {
            lot.bloomed = true;
        } else if (matchesBloom(lot)) {
            lot.bloomed = true;
        }
        return true;
    }

    private static void copyFact(LotVisual lot, LotFact fact) {
        lot.revision = fact.revision();
        lot.present = fact.present();
        lot.remaining = fact.remainingUnits();
        lot.capacity = fact.capacityUnits();
        lot.pieceCount = fact.pieceCount();
        lot.lotIndex = fact.lotIndex();
        lot.intervalLow = fact.intervalLow();
        lot.intervalHigh = fact.intervalHigh();
        lot.rootId = fact.rootId();
        lot.normalX = (float) fact.normalX();
        lot.normalY = (float) fact.normalY();
        lot.normalZ = (float) fact.normalZ();
        lot.supportHalfX = (float) fact.supportHalfX();
        lot.supportHalfZ = (float) fact.supportHalfZ();
        lot.expireGameTime = fact.expireGameTime();
        lot.dimensionId = fact.dimensionId().isEmpty() ? currentDimension() : fact.dimensionId();
        lot.x = (float) fact.coordX();
        lot.y = (float) fact.coordY();
        lot.z = (float) fact.coordZ();
    }

    private static void rememberStroke(UUID playerId, String dimension, long version, boolean active, long started) {
        if (playerId == null) {
            return;
        }
        StrokeVisual seen = STROKES.get(playerId);
        if (seen != null && (version < seen.version || (version == seen.version && seen.applied))) {
            return;
        }
        StrokeVisual stroke = new StrokeVisual(dimension == null ? "" : dimension, version, active, started);
        stroke.applied = true;
        STROKES.put(playerId, stroke);
        PeachZhuozhuoStroke.setEnchantment(playerId, active && sameWorld(stroke.dimension), started);
        if (!active) {
            PeachFirstPersonAction.reset();
        }
    }

    private static void refreshStrokes() {
        for (Map.Entry<UUID, StrokeVisual> entry : STROKES.entrySet()) {
            StrokeVisual stroke = entry.getValue();
            PeachZhuozhuoStroke.setEnchantment(entry.getKey(),
                    stroke.applied && stroke.active && sameWorld(stroke.dimension), stroke.started);
        }
    }

    private static void hideStroke(UUID playerId) {
        StrokeVisual seen = playerId == null ? null : STROKES.get(playerId);
        if (seen == null) {
            return;
        }
        seen.applied = false;
        PeachZhuozhuoStroke.setEnchantment(playerId, false, seen.started);
        PeachFirstPersonAction.reset();
    }

    private static void reset() {
        clearWorldVisuals();
        STROKES.clear();
        PeachZhuozhuoStroke.reset();
        PeachFirstPersonAction.reset();
    }

    /** 切维度会先登录再卸载旧世界。附魔跨这次卸载保留，只清世界枝和落英。 */
    private static void clearWorldVisuals() {
        GROUPS.clear();
        GROUP_TOMBS.clear();
        BLOOMS.clear();
        BLOOM_EVENTS.clear();
        LOTS.clear();
    }

    private static void detachTarget(UUID targetId) {
        for (BloomVisual bloom : BLOOMS.values()) {
            if (bloom.targetId.equals(targetId)) {
                bloom.detached = true;
            }
        }
    }

    private static void dropTarget(UUID targetId) {
        GROUPS.entrySet().removeIf(entry -> entry.getKey().targetId.equals(targetId));
        detachTarget(targetId);
    }

    private static void leaveTarget(UUID targetId) {
        GROUPS.entrySet().removeIf(entry -> entry.getKey().targetId.equals(targetId));
        for (BloomVisual bloom : BLOOMS.values()) {
            if (bloom.targetId.equals(targetId)) {
                bloom.entityGone = true;
            }
        }
    }

    private static void detach(GroupKey key) {
        for (BloomVisual bloom : BLOOMS.values()) {
            if (bloom.key.equals(key)) {
                bloom.detached = true;
            }
        }
    }

    private static void captureSockets(BloomVisual bloom, LivingEntity entity, EntityModel<?> model, PoseStack pose,
                                       float partial) {
        if (!bloom.yawFrozen) {
            float bodyYaw = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
            bloom.catalogueYaw = PeachZhuozhuoMath.catalogueYaw(bodyYaw);
            bloom.yawFrozen = true;
        }
        if (bloom.detached) {
            return;
        }
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        for (int slot = 0; slot < 3; slot++) {
            PointData point = point(pack, bloom.points[slot]);
            if (point == null) {
                continue;
            }
            if (place(pose, entity, model, partial, point, slot, 1.0F)) {
                readSocket(pose, bloom, slot);
                pose.popPose();
            }
        }
        float seconds = bloom.started(exactNow(partial)) ? bloom.age(exactNow(partial)) : 0.0F;
        for (int slot = 0; slot < 3; slot++) {
            if (bloom.sockets[slot] == null) {
                continue;
            }
            bloom.previousSocket[slot] = bloom.sockets[slot].clone();
            bloom.previousSecond[slot] = seconds;
            bloom.hasPrevious[slot] = true;
        }
    }

    private static boolean drawPlanted(GroupVisual group, LivingEntity entity, EntityModel<?> model, PoseStack pose,
                                       MultiBufferSource buffers, int light, float partial) {
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        PeachZhuozhuoMesh mesh = PeachZhuozhuoMesh.current();
        if (pack == null || mesh == null) {
            return false;
        }
        boolean drew = false;
        for (int slot = 0; slot < 3; slot++) {
            if (!group.peach[slot]) {
                continue;
            }
            if (!group.visible(slot, exactNow(partial))) {
                continue;
            }
            float age = group.age(slot, exactNow(partial));
            List<NodeDraw> nodes = group.stage >= 3
                    ? PeachChargeBloom.nodes(pack, point(pack, group.points[slot]), slot, chargeProgress(group, partial))
                    : PeachZhuozhuoPetals.insert(slot, age);
            PointData point = point(pack, group.points[slot]);
            if (point != null && drawSprig(mesh, pack, pose, buffers, light, entity, model, partial, point, slot,
                    nodes, false, group.stage >= 3 ? chargeProgress(group, partial) : -1.0F)) {
                group.lastSocket[slot] = placedSocket(entity, model, pose, point, slot, partial);
                drew = true;
            }
        }
        return drew;
    }

    private static boolean drawBloomBody(BloomVisual bloom, LivingEntity entity, EntityModel<?> model, PoseStack pose,
                                         MultiBufferSource buffers, int light, float partial) {
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        PeachZhuozhuoMesh mesh = PeachZhuozhuoMesh.current();
        if (pack == null || mesh == null) {
            return false;
        }
        boolean drew = false;
        if (!bloom.started(exactNow(partial))) {
            return false;
        }
        float age = bloom.age(exactNow(partial));
        for (int slot = 0; slot < 3; slot++) {
            PointData point = point(pack, bloom.points[slot]);
            if (point == null) {
                continue;
            }
            float localAge = bloom.releasedAt[slot] == 0L ? age : secondsSince(bloom.releasedAt[slot], partial);
            if (bloom.releasedAt[slot] != 0L && localAge > CALYX_LIMIT) {
                continue;
            }
            List<NodeDraw> nodes = bloom.releasedAt[slot] == 0L
                    ? holdBud(PeachZhuozhuoPetals.open(slot, age), age, bloom.carriedOpen)
                    : PeachZhuozhuoVisualLife.calyxNodes(slot, localAge);
            if (drawSprig(mesh, pack, pose, buffers, light, entity, model, partial, point, slot, nodes, true, -1.0F)) {
                drew = true;
            }
        }
        return drew;
    }

    private static boolean drawSprig(PeachZhuozhuoMesh mesh, PeachZhuozhuoPackage pack, PoseStack pose,
                                     MultiBufferSource buffers, int light, LivingEntity entity, EntityModel<?> model,
                                     float partial, PointData point, int slot, List<NodeDraw> nodes, boolean calyx,
                                     float chargeProgress) {
        float sprigScale = nodeScale(nodes, "SPRIG_");
        if (sprigScale <= PeachZhuozhuoNodePose.HIDDEN_SCALE) {
            return false;
        }
        if (!place(pose, entity, model, partial, point, slot, sprigScale)) {
            return false;
        }
        String sprigId = named(pack, "SPRIG_" + letter(slot));
        if (sprigId != null) {
            mesh.drawNodeLocal(pose, buffers, light, sprigId, new ScalePose(budScales(pack, nodes), bloomIds(pack)));
            drawChargePetals(mesh, pack, pose, buffers, light, point, slot, nodes, chargeProgress);
            drawBackSprig(mesh, pack, pose, buffers, light, entity, model, partial, point, slot, sprigScale);
        }
        if (calyx) {
            drawCalyx(mesh, pack, pose, buffers, light, slot);
        }
        pose.popPose();
        return sprigId != null;
    }

    private static float[] placedSocket(LivingEntity entity, EntityModel<?> model, PoseStack pose, PointData point,
                                        int slot, float partial) {
        if (!place(pose, entity, model, partial, point, slot, 1.0F)) {
            return null;
        }
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        float[] local = PeachZhuozhuoPetals.socket(pack, slot);
        if (local != null) {
            pose.translate(local[0], local[1], local[2]);
        }
        float[] socket = worldSocket(pose);
        pose.popPose();
        return socket;
    }

    private static boolean place(PoseStack pose, LivingEntity entity, EntityModel<?> model, float partial,
                                 PointData point, int slot, float sprigScale) {
        ModelPart bone = PeachZhuozhuoAttach.resolve(model, entity, point.part());
        if (point.part() == null) {
            return false;
        }
        RawBox box = bone == null ? null : PeachZhuozhuoAttach.rawBox(bone);
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        float[] root = box == null || pack == null ? null
                : PeachZhuozhuoAttach.placedRoot(model, bone, point, slot, box, pack.template(slot));
        if (root == null) {
            return false;
        }
        pose.pushPose();
        PeachZhuozhuoAttach.applyBabyBody(pose, model);
        if (!PeachZhuozhuoAttach.applyChain(pose, model, bone)) {
            pose.popPose();
            return false;
        }
        applyRowMajor(pose, root);
        pose.scale(sprigScale, sprigScale, sprigScale);
        return true;
    }

    private static void drawCalyx(PeachZhuozhuoMesh mesh, PeachZhuozhuoPackage pack, PoseStack pose,
                                  MultiBufferSource buffers, int light, int slot) {
        String meshId = PeachZhuozhuoPetals.calyxMesh(pack, slot);
        float[] local = PeachZhuozhuoPetals.socket(pack, slot);
        float[] calyx = pack == null || pack.template(slot) == null ? null : pack.template(slot).calyxSocket();
        if (meshId == null || local == null || calyx == null) {
            return;
        }
        pose.pushPose();
        pose.translate(local[0], local[1], local[2]);
        applyRowMajor(pose, calyx);
        mesh.drawNodeLocal(pose, buffers, light, meshId);
        pose.popPose();
    }

    /** 正面矩阵已经套在栈顶。木端另用未缩放的部位空间，尺寸只乘在木端上。 */
    private static void drawBackSprig(PeachZhuozhuoMesh mesh, PeachZhuozhuoPackage pack, PoseStack pose,
                                      MultiBufferSource buffers, int light, LivingEntity entity, EntityModel<?> model,
                                      float partial, PointData point, int slot, float frontScale) {
        if (frontScale <= PeachZhuozhuoNodePose.HIDDEN_SCALE) {
            return;
        }
        ModelPart bone = PeachZhuozhuoAttach.resolve(model, entity, point.part());
        RawBox box = bone == null ? null : PeachZhuozhuoAttach.rawBox(bone);
        float[] front = box == null || pack == null ? null
                : PeachZhuozhuoAttach.placedRoot(model, bone, point, slot, box, pack.template(slot));
        float[] exit = PeachZhuozhuoAttach.shortRoot(point, slot, box, pack == null ? null : pack.template(slot));
        String shortId = pack == null || pack.template(slot) == null ? null : pack.template(slot).shortRootId();
        if (front == null || exit == null || shortId == null) {
            return;
        }
        pose.pushPose();
        pose.scale(1.0F / frontScale, 1.0F / frontScale, 1.0F / frontScale);
        invertRowMajor(pose, front);
        applyRowMajor(pose, exit);
        pose.scale(frontScale, frontScale, frontScale);
        mesh.drawNodeLocal(pose, buffers, light, shortId);
        pose.popPose();
    }

    private static void drawDummyBackSprig(PeachZhuozhuoMesh mesh, PeachZhuozhuoPackage pack, PoseStack pose,
                                           MultiBufferSource buffers, int light, PointData point, int slot,
                                           float frontScale) {
        RawBox box = PeachZhuozhuoAttach.dummyBox(point.part());
        float[] front = pack == null ? null : PeachZhuozhuoAttach.root(point, slot, box, pack.template(slot));
        float[] exit = PeachZhuozhuoAttach.shortRoot(point, slot, box, pack == null ? null : pack.template(slot));
        String shortId = pack == null || pack.template(slot) == null ? null : pack.template(slot).shortRootId();
        if (frontScale <= PeachZhuozhuoNodePose.HIDDEN_SCALE || front == null || exit == null || shortId == null) {
            return;
        }
        pose.pushPose();
        pose.scale(1.0F / frontScale, 1.0F / frontScale, 1.0F / frontScale);
        invertRowMajor(pose, front);
        applyRowMajor(pose, exit);
        pose.scale(frontScale, frontScale, frontScale);
        mesh.drawNodeLocal(pose, buffers, light, shortId);
        pose.popPose();
    }

    private static List<PeachZhuozhuoVisualLife.PetalWitness> branchWitnesses(BloomVisual bloom, int slot, long now) {
        List<PeachZhuozhuoVisualLife.PetalWitness> witnesses = new ArrayList<>();
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        for (PetalVisual petal : bloom.petals) {
            if (petal.id.branch() != slot) {
                continue;
            }
            LotVisual lot = ownerOf(petal, now);
            boolean present = lot != null && lot.visible(now) && owns(lot, petal);
            witnesses.add(new PeachZhuozhuoVisualLife.PetalWitness(petal.id, present,
                    petal.frozen || petal.grounded, releaseSecond(pack, bloom, petal)));
        }
        return witnesses;
    }

    private static TrackData releaseTrack(PeachZhuozhuoPackage pack, BloomVisual bloom, int slot) {
        String pointId = bloom.points[slot];
        if (pack == null || pointId == null) {
            return null;
        }
        TrackData earliest = null;
        for (int flowerSlot = 0; flowerSlot < 8; flowerSlot++) {
            TrackData track = pack.track(pointId + "/" + letter(slot) + "/" + flowerSlot);
            if (track != null && (earliest == null || track.release() < earliest.release())) {
                earliest = track;
            }
        }
        return earliest;
    }

    private static void readSocket(PoseStack pose, BloomVisual bloom, int slot) {
        float[] local = PeachZhuozhuoPetals.socket(PeachZhuozhuoPackage.current(), slot);
        if (local == null) {
            return;
        }
        pose.pushPose();
        pose.translate(local[0], local[1], local[2]);
        bloom.sockets[slot] = worldSocket(pose);
        pose.popPose();
    }

    private static void advance(BloomVisual bloom, float partial) {
        if (!bloom.started(exactNow(partial))) {
            return;
        }
        advanceBloom(bloom, partial);
    }

    private static void advanceBloom(BloomVisual bloom, float partial) {
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        if (pack == null) {
            return;
        }
        long now = currentTime();
        float seconds = bloom.age(exactNow(partial));
        for (PetalVisual petal : bloom.petals) {
            LotVisual lot = ownerOf(petal, now);
            petal.world = null;
            if (lot == null || !lot.visible(now) || !owns(lot, petal)) {
                continue;
            }
            if (petal.grounded && petal.frozenWorld == null) {
                petal.world = groundWorld(pack, petal.landingIndex, lot);
                petal.meshId = meshOf(pack, petal.landingIndex);
                continue;
            }
            int slot = petal.id.branch();
            float[] socket = petal.frozen ? petal.frozenWorld : socketAt(bloom, slot, pack, petal, seconds);
            String pointId = bloom.points[slot];
            if (socket == null || pointId == null) {
                if (socket == null && pointId != null && seconds >= landingSecond(pack, bloom, petal)) {
                    petal.grounded = true;
                    petal.world = groundWorld(pack, petal.landingIndex, lot);
                    petal.meshId = meshOf(pack, petal.landingIndex);
                }
                continue;
            }
            if (!petal.frozen && seconds > releaseSecond(pack, bloom, petal)) {
                petal.frozen = true;
                petal.frozenWorld = socket.clone();
                petal.cutDelta = cutDelta(pack, bloom, petal, socket);
            }
            PetalPose posed = PeachZhuozhuoPetals.pose(pack, petal.id, pointId, socket, null,
                    new float[] {lot.x, lot.y, lot.z}, supportNormal(lot), supportHalf(lot), 1.0F, seconds, true,
                    bloom.catalogueYaw, lot.rootId, bloom.carriedOpen);
            if (posed == null || posed.world() == null) {
                continue;
            }
            petal.world = petal.frozen ? shiftFlight(posed.world(), petal.cutDelta, posed.progress())
                    : posed.world().clone();
            petal.meshId = posed.meshId();
            if (posed.released() && posed.progress() >= 1.0F) {
                petal.grounded = true;
            }
        }
        for (int slot = 0; slot < 3; slot++) {
            if (bloom.releasedAt[slot] != 0L || bloom.points[slot] == null) {
                continue;
            }
            if (PeachZhuozhuoVisualLife.branchReleased(branchWitnesses(bloom, slot, now), seconds, OPEN_LIMIT,
                    releaseTrack(pack, bloom, slot))) {
                bloom.releasedAt[slot] = now;
            }
        }
    }

    private static void drawPetals(PeachZhuozhuoMesh mesh, PoseStack pose, MultiBufferSource buffers, Vec3 camera,
                                   BloomVisual bloom) {
        for (PetalVisual petal : bloom.petals) {
            drawWorldMesh(mesh, pose, buffers, camera, petal.meshId, petal.world);
        }
    }

    private static void drawFallback(PeachZhuozhuoMesh mesh, PoseStack pose, MultiBufferSource buffers, Vec3 camera,
                                     LotVisual lot) {
        if (!lot.visible(currentTime())) {
            return;
        }
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        int pieces = lot.pieceCount >= 4 && lot.pieceCount <= 6 ? lot.pieceCount : lot.fallbackPieces;
        int span = Math.max(1, lot.capacity);
        for (int shape = 0; shape < pieces; shape++) {
            if (!lot.ownsShape(shape, pieces, span)) {
                continue;
            }
            int landingIndex = lot.lotIndex * 6 + shape;
            drawWorldMesh(mesh, pose, buffers, camera, meshOf(pack, landingIndex),
                    groundWorld(pack, landingIndex, lot));
        }
    }

    private static void drawWorldMesh(PeachZhuozhuoMesh mesh, PoseStack pose, MultiBufferSource buffers, Vec3 camera,
                                      String meshId, float[] world) {
        if (mesh == null || meshId == null || world == null || world.length < 12 || level() == null) {
            return;
        }
        int light = LevelRenderer.getLightColor(level(), BlockPos.containing(world[3], world[7], world[11]));
        pose.pushPose();
        applyAffine(pose, world, camera);
        mesh.drawNodeLocal(pose, buffers, light, meshId);
        pose.popPose();
    }

    private static float[] groundWorld(PeachZhuozhuoPackage pack, int landingIndex, LotVisual lot) {
        LandingData landing = pack == null ? null : pack.landing(landingIndex);
        float[] normal = supportNormal(lot);
        float[] end = PeachZhuozhuoPetals.supportPoint(new float[] {lot.x, lot.y, lot.z},
                landing == null ? null : landing.offset(), normal, supportHalf(lot), lot.rootId);
        if (end == null) {
            return null;
        }
        float[] rotation = landing == null ? null : landing.end();
        return PeachZhuozhuoMath.affine(end[0], end[1], end[2], PeachZhuozhuoMath.alignUp(rotation, normal),
                PeachZhuozhuoMath.GROUND_SCALE);
    }

    private static void drawDummies(PoseStack pose, MultiBufferSource buffers, Vec3 camera, float partial) {
        if (level() == null || !PeachZhuozhuoMesh.available()) {
            return;
        }
        for (GroupVisual group : GROUPS.values()) {
            Entity entity = entity(group.entityId);
            if (!(entity instanceof TrainingDummyEntity dummy) || !dummy.isAlive()) {
                continue;
            }
            group.retired = bloomHidesGroup(group.key, exactNow(partial));
            if (group.retired) {
                continue;
            }
            drawDummyGroup(group, dummy, pose, buffers, camera, partial);
        }
        for (BloomVisual bloom : BLOOMS.values()) {
            Entity entity = entity(bloom.entityId);
            if (bloom.entityGone || !(entity instanceof TrainingDummyEntity dummy) || !dummy.isAlive()) {
                continue;
            }
            retireMatching(bloom, exactNow(partial));
            float[][] remembered = new float[3][];
            float[] rememberedSecond = new float[3];
            boolean[] rememberedPresent = new boolean[3];
            for (int slot = 0; slot < 3; slot++) {
                remembered[slot] = bloom.previousSocket[slot] == null ? null : bloom.previousSocket[slot].clone();
                rememberedSecond[slot] = bloom.previousSecond[slot];
                rememberedPresent[slot] = bloom.hasPrevious[slot];
            }
            captureDummy(bloom, dummy, pose, camera, partial);
            for (int slot = 0; slot < 3; slot++) {
                bloom.previousSocket[slot] = remembered[slot];
                bloom.previousSecond[slot] = rememberedSecond[slot];
                bloom.hasPrevious[slot] = rememberedPresent[slot];
            }
            advance(bloom, partial);
            captureDummy(bloom, dummy, pose, camera, partial);
            drawDummyBloom(bloom, dummy, pose, buffers, camera, partial);
        }
    }

    private static void drawDummyGroup(GroupVisual group, TrainingDummyEntity dummy, PoseStack pose,
                                       MultiBufferSource buffers, Vec3 camera, float partial) {
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        PeachZhuozhuoMesh mesh = PeachZhuozhuoMesh.current();
        if (pack == null || mesh == null) {
            return;
        }
        int light = LevelRenderer.getLightColor(level(), dummy.blockPosition());
        for (int slot = 0; slot < 3; slot++) {
            if (!group.peach[slot]) {
                continue;
            }
            if (!group.visible(slot, exactNow(partial))) {
                continue;
            }
            float age = group.age(slot, exactNow(partial));
            List<NodeDraw> nodes = group.stage >= 3
                    ? PeachChargeBloom.nodes(pack, point(pack, group.points[slot]), slot, chargeProgress(group, partial))
                    : PeachZhuozhuoPetals.insert(slot, age);
            PointData point = point(pack, group.points[slot]);
            if (point != null && placeDummy(pose, dummy, camera, point, slot, nodeScale(nodes, "SPRIG_"))) {
                drawDummySprig(mesh, pack, pose, buffers, light, point, slot, nodes, false,
                        group.stage >= 3 ? chargeProgress(group, partial) : -1.0F);
                pose.popPose();
            }
        }
    }

    private static void captureDummy(BloomVisual bloom, TrainingDummyEntity dummy, PoseStack pose, Vec3 camera,
                                     float partial) {
        if (!bloom.yawFrozen) {
            bloom.catalogueYaw = PeachZhuozhuoMath.catalogueYaw(
                    Mth.rotLerp(partial, dummy.yBodyRotO, dummy.yBodyRot));
            bloom.yawFrozen = true;
        }
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        for (int slot = 0; slot < 3; slot++) {
            PointData point = point(pack, bloom.points[slot]);
            if (point != null && placeDummy(pose, dummy, camera, point, slot, 1.0F)) {
                readSocket(pose, bloom, slot);
                pose.popPose();
            }
        }
        float seconds = bloom.started(exactNow(partial)) ? bloom.age(exactNow(partial)) : 0.0F;
        for (int slot = 0; slot < 3; slot++) {
            if (bloom.sockets[slot] == null) {
                continue;
            }
            bloom.previousSocket[slot] = bloom.sockets[slot].clone();
            bloom.previousSecond[slot] = seconds;
            bloom.hasPrevious[slot] = true;
        }
    }

    private static void drawDummyBloom(BloomVisual bloom, TrainingDummyEntity dummy, PoseStack pose,
                                       MultiBufferSource buffers, Vec3 camera, float partial) {
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        PeachZhuozhuoMesh mesh = PeachZhuozhuoMesh.current();
        if (pack == null || mesh == null) {
            return;
        }
        int light = LevelRenderer.getLightColor(level(), dummy.blockPosition());
        if (!bloom.started(exactNow(partial))) {
            return;
        }
        float age = bloom.age(exactNow(partial));
        for (int slot = 0; slot < 3; slot++) {
            PointData point = point(pack, bloom.points[slot]);
            if (point == null) {
                continue;
            }
            float localAge = bloom.releasedAt[slot] == 0L ? age : secondsSince(bloom.releasedAt[slot], partial);
            if (bloom.releasedAt[slot] != 0L && localAge > CALYX_LIMIT) {
                continue;
            }
            List<NodeDraw> nodes = bloom.releasedAt[slot] == 0L
                    ? holdBud(PeachZhuozhuoPetals.open(slot, age), age, bloom.carriedOpen)
                    : PeachZhuozhuoVisualLife.calyxNodes(slot, localAge);
            if (placeDummy(pose, dummy, camera, point, slot, nodeScale(nodes, "SPRIG_"))) {
                drawDummySprig(mesh, pack, pose, buffers, light, point, slot, nodes, true, -1.0F);
                pose.popPose();
            }
        }
    }

    private static boolean placeDummy(PoseStack pose, TrainingDummyEntity dummy, Vec3 camera, PointData point,
                                      int slot, float sprigScale) {
        if (sprigScale <= PeachZhuozhuoNodePose.HIDDEN_SCALE) {
            return false;
        }
        RawBox box = PeachZhuozhuoAttach.dummyBox(point.part());
        float[] pivot = PeachZhuozhuoAttach.dummyPivot(point.part());
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        float[] root = pack == null ? null : PeachZhuozhuoAttach.root(point, slot, box, pack.template(slot));
        if (pivot == null || root == null) {
            return false;
        }
        Vec3 feet = dummy.getPosition(1.0F);
        pose.pushPose();
        pose.translate(feet.x - camera.x, feet.y - camera.y, feet.z - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - dummy.getYRot()));
        pose.translate(-0.5F, 0.0F, -0.5F);
        pose.translate(pivot[0] / 16.0F, pivot[1] / 16.0F, pivot[2] / 16.0F);
        pose.scale(-1.0F, -1.0F, 1.0F);
        applyRowMajor(pose, root);
        pose.scale(sprigScale, sprigScale, sprigScale);
        return true;
    }

    private static void drawDummySprig(PeachZhuozhuoMesh mesh, PeachZhuozhuoPackage pack, PoseStack pose,
                                       MultiBufferSource buffers, int light, PointData point, int slot,
                                       List<NodeDraw> nodes, boolean calyx, float chargeProgress) {
        String sprigId = named(pack, "SPRIG_" + letter(slot));
        if (sprigId != null) {
            mesh.drawNodeLocal(pose, buffers, light, sprigId, new ScalePose(budScales(pack, nodes), bloomIds(pack)));
            drawChargePetals(mesh, pack, pose, buffers, light, point, slot, nodes, chargeProgress);
            drawDummyBackSprig(mesh, pack, pose, buffers, light, point, slot, nodeScale(nodes, "SPRIG_"));
        }
        if (calyx) {
            drawCalyx(mesh, pack, pose, buffers, light, slot);
        }
    }

    private static void addPetals(BloomVisual bloom, List<LotFact> facts) {
        int[] counts = new int[facts.size()];
        for (int index = 0; index < facts.size(); index++) {
            counts[index] = facts.get(index).pieceCount();
        }
        List<PetalId> petals = PeachZhuozhuoPetals.allocate(counts,
                java.util.Arrays.copyOf(bloom.peachSlots, bloom.peachCount));
        if (petals.size() != expectedPetals(counts)) {
            return;
        }
        int cursor = 0;
        for (LotFact fact : facts) {
            LotVisual lot = LOTS.get(fact.fragmentId());
            for (int shape = 0; shape < fact.pieceCount(); shape++) {
                PetalId petalId = petals.get(cursor++);
                if (lot == null || !lot.ownsShape(shape, fact.pieceCount(), Math.max(1, fact.capacityUnits()))) {
                    continue;
                }
                bloom.petals.add(new PetalVisual(petalId, fact.fragmentId(), petalId.lot() * 6 + petalId.shape()));
            }
        }
    }

    private static boolean matchesBloom(LotVisual lot) {
        for (BloomVisual bloom : BLOOMS.values()) {
            for (PetalVisual petal : bloom.petals) {
                if (covers(petal, lot)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void claimPetals(LotVisual lot) {
        if (matchesBloom(lot)) {
            lot.bloomed = true;
        }
    }

    private static boolean covers(PetalVisual petal, LotVisual lot) {
        if (petal.fragmentId.equals(lot.fragmentId)) {
            return true;
        }
        LotVisual existing = LOTS.get(petal.fragmentId);
        return existing != null && existing.rootId != null && lot.rootId != null
                && existing.rootId.equals(lot.rootId) && owns(lot, petal);
    }

    private static LotVisual ownerOf(PetalVisual petal, long now) {
        LotVisual direct = LOTS.get(petal.fragmentId);
        if (direct != null && direct.visible(now) && owns(direct, petal)) {
            return direct;
        }
        UUID rootId = direct == null ? null : direct.rootId;
        if (rootId == null) {
            return null;
        }
        for (LotVisual lot : LOTS.values()) {
            if (lot.visible(now) && rootId.equals(lot.rootId) && owns(lot, petal)) {
                return lot;
            }
        }
        return null;
    }

    private static boolean owns(LotVisual lot, PetalVisual petal) {
        int pieces = lot.pieceCount >= 4 && lot.pieceCount <= 6 ? lot.pieceCount : lot.fallbackPieces;
        if (pieces < 4 || pieces > 6 || petal.id.shape() < 0 || petal.id.shape() >= pieces) {
            return false;
        }
        return lot.ownsShape(petal.id.shape(), pieces, Math.max(1, lot.capacity));
    }

    private static boolean flying(UUID fragmentId) {
        for (BloomVisual bloom : BLOOMS.values()) {
            for (PetalVisual petal : bloom.petals) {
                if (petal.fragmentId.equals(fragmentId) && !petal.grounded) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Set<UUID> flyingFragments() {
        Set<UUID> flying = new HashSet<>();
        for (BloomVisual bloom : BLOOMS.values()) {
            for (PetalVisual petal : bloom.petals) {
                if (!petal.grounded) {
                    flying.add(petal.fragmentId);
                }
            }
        }
        return flying;
    }

    private static boolean inChunk(LotVisual lot, int chunkX, int chunkZ) {
        return ((int) Math.floor(lot.x) >> 4) == chunkX && ((int) Math.floor(lot.z) >> 4) == chunkZ;
    }

    private static void retireFinished(long now) {
        Set<UUID> used = new HashSet<>();
        for (BloomVisual bloom : BLOOMS.values()) {
            for (PetalVisual petal : bloom.petals) {
                used.add(petal.fragmentId);
            }
        }
        LOTS.entrySet().removeIf(entry -> !entry.getValue().visible(now) && !used.contains(entry.getKey()));
        BLOOMS.entrySet().removeIf(entry -> {
            BloomVisual bloom = entry.getValue();
            boolean alive = false;
            for (PetalVisual petal : bloom.petals) {
                LotVisual lot = LOTS.get(petal.fragmentId);
                if (lot != null && lot.visible(now)) {
                    alive = true;
                }
            }
            return !alive && now - bloom.started > EVENT_MEMORY;
        });
    }

    private static float[] socketAt(BloomVisual bloom, int slot, PeachZhuozhuoPackage pack, PetalVisual petal,
                                    float seconds) {
        String pointId = bloom.points[slot];
        TrackData track = pointId == null ? null : pack.track(pointId + "/" + petal.id.letter() + "/"
                + petal.id.flowerSlot());
        float[] current = bloom.sockets[slot];
        float[] previous = bloom.previousSocket[slot];
        if (current == null) {
            return bloom.hasPrevious[slot] ? previous : null;
        }
        if (track == null || previous == null || !bloom.hasPrevious[slot] || seconds <= track.release()) {
            return current;
        }
        float span = seconds - bloom.previousSecond[slot];
        float amount = span <= 1.0E-5F ? 1.0F : (track.release() - bloom.previousSecond[slot]) / span;
        return PeachZhuozhuoMath.blendAffine(previous, current, amount);
    }

    private static float releaseSecond(PeachZhuozhuoPackage pack, BloomVisual bloom, PetalVisual petal) {
        String pointId = bloom.points[petal.id.branch()];
        TrackData track = pointId == null ? null : pack.track(pointId + "/" + petal.id.letter() + "/"
                + petal.id.flowerSlot());
        return track == null ? Float.POSITIVE_INFINITY : track.release();
    }

    private static float[] cutDelta(PeachZhuozhuoPackage pack, BloomVisual bloom, PetalVisual petal, float[] socket) {
        String pointId = bloom.points[petal.id.branch()];
        return PeachZhuozhuoPetals.worldDelta(socket,
                pointId == null ? null : PeachZhuozhuoPetals.rotationOf(PeachZhuozhuoPetals.calyxCorrection(
                        pack, pack.point(pointId), petal.id.branch())),
                PeachZhuozhuoBloomDelta.releaseDelta(petal.id.letter(), petal.id.flowerSlot()));
    }

    /** 基线从原离萼点飞向承托点，切开位移只按一次 smoothstep 余量叠加。 */
    private static float[] shiftFlight(float[] world, float[] delta, float progress) {
        if (world == null || delta == null || delta.length < 3) {
            return world == null ? null : world.clone();
        }
        float amount = Math.max(0.0F, Math.min(1.0F, progress));
        float remain = 1.0F - amount * amount * (3.0F - 2.0F * amount);
        float[] shifted = world.clone();
        shifted[3] += delta[0] * remain;
        shifted[7] += delta[1] * remain;
        shifted[11] += delta[2] * remain;
        return shifted;
    }

    /** 没采到花托时，等这枚自己的离萼加落地时长，再显示同一地面终姿。 */
    private static float landingSecond(PeachZhuozhuoPackage pack, BloomVisual bloom, PetalVisual petal) {
        String pointId = bloom.points[petal.id.branch()];
        TrackData track = pointId == null ? null : pack.track(pointId + "/" + petal.id.letter() + "/"
                + petal.id.flowerSlot());
        LandingData landing = pack.landing(petal.landingIndex);
        if (track == null || landing == null || landing.duration() <= 0.0F) {
            return Float.POSITIVE_INFINITY;
        }
        return track.release() + landing.duration();
    }

    private static float[] worldSocket(PoseStack pose) {
        Deque<PoseStack.Pose> frames = ((PoseStackFramesAccessor) (Object) pose).xuexiFrames();
        PoseStack.Pose placed = pose.last();
        PoseStack.Pose view = frames == null || frames.isEmpty() ? null : frames.peekFirst();
        Matrix4f world = new Matrix4f(placed.pose());
        if (view != null) {
            world.mulLocal(new Matrix4f(view.pose()).invert());
        }
        Vector3f point = new Vector3f();
        world.transformPosition(point);
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Quaternionf rotation = world.getNormalizedRotation(new Quaternionf());
        float scale = new Vector3f(world.m00(), world.m10(), world.m20()).length();
        float determinant = world.determinant();
        if (determinant < 0.0F) {
            scale = -scale;
        }
        return PeachZhuozhuoMath.affine(point.x() + (float) camera.x, point.y() + (float) camera.y,
                point.z() + (float) camera.z,
                new float[] {rotation.x(), rotation.y(), rotation.z(), rotation.w()}, scale);
    }

    private static float[] supportNormal(LotVisual lot) {
        float length = lot.normalX * lot.normalX + lot.normalY * lot.normalY + lot.normalZ * lot.normalZ;
        if (length < 1.0E-6F) {
            return SUPPORT_NORMAL.clone();
        }
        return new float[] {lot.normalX, lot.normalY, lot.normalZ};
    }

    private static float[] supportHalf(LotVisual lot) {
        return new float[] {Math.max(0.0F, lot.supportHalfX), Math.max(0.0F, lot.supportHalfZ)};
    }

    private static void applyAffine(PoseStack pose, float[] affine, Vec3 camera) {
        Matrix4f matrix = new Matrix4f();
        matrix.m00(affine[0]).m10(affine[1]).m20(affine[2]).m30(affine[3] - (float) camera.x);
        matrix.m01(affine[4]).m11(affine[5]).m21(affine[6]).m31(affine[7] - (float) camera.y);
        matrix.m02(affine[8]).m12(affine[9]).m22(affine[10]).m32(affine[11] - (float) camera.z);
        matrix.m03(0.0F).m13(0.0F).m23(0.0F).m33(1.0F);
        Matrix3f linear = new Matrix3f(matrix);
        if (linear.determinant() < 0.0F) {
            linear.scale(-1.0F);
        }
        linear.invert().transpose();
        pose.mulPoseMatrix(matrix);
        pose.last().normal().set(linear);
    }

    private static boolean hasBloom(GroupKey key) {
        for (BloomVisual bloom : BLOOMS.values()) {
            if (bloom.key.equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static Entity entity(int entityId) {
        return level() == null || entityId < 0 ? null : level().getEntity(entityId);
    }

    private static void applyRowMajor(PoseStack pose, float[] row) {
        if (row == null || row.length < 16) {
            return;
        }
        Matrix4f matrix = new Matrix4f();
        matrix.m00(row[0]).m10(row[1]).m20(row[2]).m30(row[3]);
        matrix.m01(row[4]).m11(row[5]).m21(row[6]).m31(row[7]);
        matrix.m02(row[8]).m12(row[9]).m22(row[10]).m32(row[11]);
        matrix.m03(row[12]).m13(row[13]).m23(row[14]).m33(row[15]);
        pose.mulPoseMatrix(matrix);
        Matrix3f linear = new Matrix3f(matrix);
        if (linear.determinant() < 0.0F) {
            linear.scale(-1.0F);
        }
        linear.invert().transpose();
        pose.last().normal().mul(linear);
    }

    /** 刚体根的逆。调用时栈顶已是部位局部，不含枝身缩放。 */
    private static void invertRowMajor(PoseStack pose, float[] row) {
        if (row == null || row.length < 16) {
            return;
        }
        float[] inverse = PeachZhuozhuoMath.invertRigid(row);
        applyRowMajor(pose, inverse);
    }

    private static void flush(MultiBufferSource buffers) {
        if (!(buffers instanceof MultiBufferSource.BufferSource source)) {
            return;
        }
        source.endBatch(PeachZhuozhuoMaterial.cached(PeachZhuozhuoMesh.TAOZHI));
        source.endBatch(PeachZhuozhuoMaterial.cached(PeachZhuozhuoMesh.LIUBAN));
        source.endBatch(PeachZhuozhuoMaterial.cached(PeachZhuozhuoMesh.SANZHI));
        source.endBatch(PeachZhuozhuoMaterial.cached(PeachZhuozhuoMesh.FANGMU));
        source.endBatch(PeachZhuozhuoMaterial.cached(PeachZhuozhuoMesh.HUSHOU));
        source.endBatch(PeachZhuozhuoMaterial.cached(PeachZhuozhuoBloomDelta.TEXTURE));
    }

    /** 第四击去重事件已建成 BloomVisual 后才画刀。闭苞阶段没有这个事件。 */
    private static void drawCuts(PoseStack pose, MultiBufferSource buffers, Vec3 camera, BloomVisual bloom,
                                 float partial) {
        if (bloom.detached || bloom.entityGone) {
            return;
        }
        PeachZhuozhuoBloomDelta.draw(pose, buffers, camera, bloom.points, bloom.sockets,
                bloom.started(exactNow(partial)) ? bloom.age(exactNow(partial)) : -1.0F);
    }

    private static List<NodeDraw> holdBud(List<NodeDraw> nodes, float age, float carried) {
        if (nodes == null || carried <= age) {
            return nodes;
        }
        List<NodeDraw> held = new ArrayList<>();
        for (NodeDraw node : nodes) {
            if (node.nodeId().startsWith("BUD_")) {
                held.add(new NodeDraw(node.nodeId(), PeachChargeBloom.budScale(carried)));
            } else {
                held.add(node);
            }
        }
        return held;
    }

    private static float chargeProgress(GroupVisual group, float partial) {
        if (group == null || group.stage < 3) {
            return 0.0F;
        }
        if (group.wetFull) {
            return 1.0F;
        }
        long started = group.budGameTime > 0L ? group.budGameTime : group.closeStarted;
        return Math.max(0.0F, Math.min(1.0F, secondsSince(started, partial) / 3.0F));
    }

    private static void drawChargePetals(PeachZhuozhuoMesh mesh, PeachZhuozhuoPackage pack, PoseStack pose,
                                         MultiBufferSource buffers, int light, PointData point, int slot,
                                         List<NodeDraw> nodes, float progress) {
        if (mesh == null || nodes == null || progress < 0.0F) {
            return;
        }
        float[] socket = PeachZhuozhuoPetals.socket(pack, slot);
        if (socket == null) {
            return;
        }
        for (NodeDraw node : nodes) {
            int slash = node.nodeId().indexOf('/');
            if (slash <= 0 || node.scale() <= 0.0001F) {
                continue;
            }
            int flowerSlot;
            try {
                flowerSlot = Integer.parseInt(node.nodeId().substring(slash + 1));
            } catch (NumberFormatException ignored) {
                continue;
            }
            float[] local = PeachChargeBloom.local(pack, point, slot, flowerSlot, progress);
            if (local == null) {
                continue;
            }
            pose.pushPose();
            pose.translate(socket[0], socket[1], socket[2]);
            applyAffine(pose, PeachZhuozhuoMath.affine(local[0], local[1], local[2],
                    new float[] {local[3], local[4], local[5], local[6]}, local[7]), Vec3.ZERO);
            String meshId = chargeMesh(pack, slot, flowerSlot);
            if (meshId != null) {
                mesh.drawNodeLocal(pose, buffers, light, meshId);
            }
            pose.popPose();
        }
    }

    private static String chargeMesh(PeachZhuozhuoPackage pack, int slot, int flowerSlot) {
        return PeachZhuozhuoPetals.petalMesh(pack, slot, flowerSlot);
    }

    private static Map<String, float[]> budScales(PeachZhuozhuoPackage pack, List<NodeDraw> nodes) {
        Map<String, float[]> scales = new HashMap<>();
        for (NodeDraw node : nodes) {
            if (!node.nodeId().startsWith("BUD_")) {
                continue;
            }
            String nodeId = named(pack, node.nodeId());
            if (nodeId != null) {
                scales.put(nodeId, new float[] {node.scale(), node.scale(), node.scale()});
            }
        }
        return scales;
    }

    private static Set<String> bloomIds(PeachZhuozhuoPackage pack) {
        Set<String> hidden = new HashSet<>();
        for (NodeData node : pack.nodes().values()) {
            if (node.name().startsWith("BLOOM_")) {
                hidden.add(node.id());
            }
        }
        for (int slot = 0; slot < 3; slot++) {
            String calyx = PeachZhuozhuoPetals.calyxMesh(pack, slot);
            if (calyx != null) {
                hidden.add(calyx);
            }
        }
        return hidden;
    }

    private static float nodeScale(List<NodeDraw> nodes, String prefix) {
        for (NodeDraw node : nodes) {
            if (node.nodeId().startsWith(prefix)) {
                return node.scale();
            }
        }
        return 1.0F;
    }

    private static PointData point(PeachZhuozhuoPackage pack, String pointId) {
        return pack == null || pointId == null || pointId.isEmpty() ? null : pack.point(pointId);
    }

    private static String named(PeachZhuozhuoPackage pack, String name) {
        if (pack == null || name == null) {
            return null;
        }
        String[] ids = pack.idsNamed(name);
        return ids.length == 0 ? null : ids[0];
    }

    private static String meshOf(PeachZhuozhuoPackage pack, int landingIndex) {
        LandingData landing = pack == null ? null : pack.landing(landingIndex);
        return landing == null ? null : landing.mesh();
    }

    private static String letter(int slot) {
        return slot == 0 ? "A" : slot == 1 ? "B" : "C";
    }

    private static int expectedPetals(int[] counts) {
        int total = 0;
        for (int count : counts) {
            total += count;
        }
        return total;
    }

    private static double exactNow(float partial) {
        float fraction = Float.isFinite(partial) ? partial : 0.0F;
        return gameNow() + fraction;
    }

    private static double exactNow() {
        Minecraft minecraft = Minecraft.getInstance();
        return exactNow(minecraft == null ? 0.0F : minecraft.getPartialTick());
    }

    private static long gameNow() {
        return currentTime();
    }

    private static boolean bloomHidesGroup(GroupKey key) {
        return bloomHidesGroup(key, exactNow());
    }

    private static boolean bloomHidesGroup(GroupKey key, double renderNow) {
        if (!hasBloom(key)) {
            return false;
        }
        for (BloomVisual bloom : BLOOMS.values()) {
            if (key.equals(bloom.key) && PeachZhuozhuoVisualLife.showPlanted(false, renderNow, bloom.visualStartTick)) {
                return false;
            }
        }
        return PeachZhuozhuoVisualLife.groupRetired(true, renderNow, earliestBloom(key));
    }

    private static double earliestBloom(GroupKey key) {
        double start = Double.POSITIVE_INFINITY;
        for (BloomVisual bloom : BLOOMS.values()) {
            if (key.equals(bloom.key)) {
                start = Math.min(start, bloom.visualStartTick);
            }
        }
        return start;
    }

    private static void retireMatching(BloomVisual bloom, double renderNow) {
        GroupVisual group = GROUPS.get(bloom.key);
        if (group != null) {
            group.retired = PeachZhuozhuoVisualLife.groupRetired(true, renderNow, bloom.visualStartTick);
        }
    }

    private static float secondsSince(long started, float partial) {
        if (started <= 0L) {
            return 0.0F;
        }
        return Math.max(0.0F, (currentTime() - started + partial) / 20.0F);
    }

    private static GroupKey key(PeachZhuozhuoVisualPacket packet) {
        if (packet.casterId() == null || packet.targetId() == null || packet.dimensionId() == null
                || packet.dimensionId().isEmpty()) {
            return null;
        }
        return new GroupKey(packet.casterId(), packet.targetId(), packet.dimensionId(), packet.roundId());
    }

    private static boolean sameWorld(String dimensionId) {
        String current = currentDimension();
        return current != null && current.equals(dimensionId);
    }

    private static String currentDimension() {
        Level level = level();
        return level == null ? null : level.dimension().location().toString();
    }

    private static Level level() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft == null ? null : minecraft.level;
    }

    private static long currentTime() {
        Level level = level();
        return level == null ? 0L : level.getGameTime();
    }

    private record GroupKey(UUID casterId, UUID targetId, String dimensionId, long roundId) {
    }

    private record GroupTomb(long notice, long seen) {
    }

    private static long tombNotice(GroupKey key) {
        GroupTomb tomb = key == null ? null : GROUP_TOMBS.get(key);
        return tomb == null ? 0L : tomb.notice();
    }

    private record ModelFrame(LivingEntity entity, EntityModel<?> model, PoseStack pose, MultiBufferSource buffers,
                              int light, float partial) {
    }

    private static final class GroupVisual implements PeachZhuozhuoPlayerAnim.VisualWait {
        private final GroupKey key;
        private final UUID targetId;
        private final String dimensionId;
        private final String[] points = new String[3];
        private final boolean[] peach = new boolean[3];
        private final long[] born = new long[3];
        private final double[] revealTick = new double[3];
        private final long[] receivedTick = new long[3];
        private final float[][] lastSocket = new float[3][];
        private int entityId = -1;
        private long notice;
        private int stage;
        private long expireGameTime;
        private long closeStarted;
        private long budGameTime;
        private boolean wetFull;
        private boolean retired;

        private GroupVisual(GroupKey key) {
            this.key = key;
            this.targetId = key.targetId;
            this.dimensionId = key.dimensionId;
        }

        private void replace(List<BranchFact> facts, double now, long gameNow) {
            String[] previous = this.points.clone();
            for (int slot = 0; slot < 3; slot++) {
                this.points[slot] = null;
                this.peach[slot] = false;
            }
            int slot = 0;
            for (BranchFact fact : facts) {
                if (slot >= 3 || fact == null) {
                    break;
                }
                this.points[slot] = fact.pointId();
                this.peach[slot] = fact.peach();
                if (fact.peach() && (this.born[slot] == 0L || !fact.pointId().equals(previous[slot]))) {
                    float delay = PlayerAnimClient.peachContactRemainingTicks(this.key.casterId, false);
                    this.revealTick[slot] = now + delay;
                    this.receivedTick[slot] = gameNow;
                    this.born[slot] = gameNow;
                }
                slot++;
            }
        }

        private UUID casterId() {
            return this.key.casterId;
        }

        private boolean visible(int slot, double now) {
            return slot >= 0 && slot < 3 && (!this.peach[slot] || now >= this.revealTick[slot]);
        }

        private float age(int slot, double now) {
            double started = this.stage >= 3 ? this.closeStarted : this.revealTick[slot];
            return (float) Math.max(0.0D, (now - started) / 20.0D);
        }

        @Override
        public boolean sameCategory(boolean bloomCategory) {
            return !bloomCategory;
        }

        @Override
        public long receivedTick() {
            long oldest = Long.MAX_VALUE;
            boolean found = false;
            for (int slot = 0; slot < 3; slot++) {
                if (this.waitingSlot(slot)) {
                    oldest = Math.min(oldest, this.receivedTick[slot]);
                    found = true;
                }
            }
            return found ? oldest : 0L;
        }

        @Override
        public boolean waiting() {
            for (int slot = 0; slot < 3; slot++) {
                if (this.waitingSlot(slot)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void clearDelay(double now) {
            for (int slot = 0; slot < 3; slot++) {
                if (this.waitingSlot(slot)) {
                    this.revealTick[slot] = now;
                    this.receivedTick[slot] = 0L;
                }
            }
        }

        @Override
        public void schedule(double startTick) {
            for (int slot = 0; slot < 3; slot++) {
                if (this.waitingSlot(slot)) {
                    this.revealTick[slot] = startTick;
                }
            }
        }

        @Override
        public void retainCarrier() {
        }

        private boolean waitingSlot(int slot) {
            return this.peach[slot] && this.revealTick[slot] > exactNow();
        }

        private boolean expired(long now) {
            return this.expireGameTime > 0L && now >= this.expireGameTime;
        }
    }

    /** Latest unbloomed peach sockets drawn for this caster and target. */
    public static int copyPeachTips(UUID casterId, UUID targetId, Vec3[] output) {
        if (casterId == null || targetId == null || output == null || output.length == 0) {
            return 0;
        }
        int copied = 0;
        for (GroupVisual group : GROUPS.values()) {
            if (!casterId.equals(group.casterId()) || !targetId.equals(group.targetId)
                    || !sameWorld(group.dimensionId) || group.stage >= 3) {
                continue;
            }
            for (int slot = 0; slot < 3 && copied < output.length; slot++) {
                if (!group.peach[slot] || group.lastSocket[slot] == null || group.lastSocket[slot].length < 12) {
                    continue;
                }
                float[] socket = group.lastSocket[slot];
                output[copied++] = new Vec3(socket[3], socket[7], socket[11]);
            }
        }
        return copied;
    }

    private static final class BloomVisual implements PeachZhuozhuoPlayerAnim.VisualWait {
        private final UUID eventId;
        private final GroupKey key;
        private final UUID targetId;
        private final String dimensionId;
        private final long started;
        private double visualStartTick;
        private long receivedTick;
        private int entityId = -1;
        private long notice;
        private final String[] points = new String[3];
        private final int[] peachSlots = new int[3];
        private final float[][] sockets = new float[3][];
        private final float[][] previousSocket = new float[3][];
        private final float[] previousSecond = new float[3];
        private final boolean[] hasPrevious = new boolean[3];
        private final long[] releasedAt = new long[3];
        private final List<PetalVisual> petals = new ArrayList<>();
        private int peachCount;
        private float catalogueYaw;
        private boolean yawFrozen;
        private boolean detached;
        private boolean entityGone;
        private float carriedOpen;

        private BloomVisual(UUID eventId, GroupKey key, UUID targetId, String dimensionId, long started) {
            this.eventId = eventId;
            this.key = key;
            this.targetId = targetId;
            this.dimensionId = dimensionId;
            this.started = started;
            this.visualStartTick = started;
            this.receivedTick = started;
        }

        private UUID casterId() {
            return this.key.casterId;
        }

        private boolean started(double now) {
            return now >= this.visualStartTick;
        }

        private float age(double now) {
            return (float) Math.max(0.0D, (now - this.visualStartTick) / 20.0D);
        }

        @Override
        public boolean sameCategory(boolean bloomCategory) {
            return bloomCategory;
        }

        @Override
        public long receivedTick() {
            return this.waiting() ? this.receivedTick : 0L;
        }

        @Override
        public boolean waiting() {
            return this.visualStartTick > exactNow();
        }

        @Override
        public void clearDelay(double now) {
            if (this.waiting()) {
                this.visualStartTick = now;
                this.receivedTick = 0L;
                revealCarrier(now);
            }
        }

        @Override
        public void schedule(double startTick) {
            if (this.waiting()) {
                this.visualStartTick = startTick;
            }
        }

        @Override
        public void retainCarrier() {
            revealCarrier(exactNow());
        }

        private void revealCarrier(double now) {
            GroupVisual group = GROUPS.get(this.key);
            if (group != null) {
                group.retired = PeachZhuozhuoVisualLife.groupRetired(true, now, this.visualStartTick);
            }
        }

        private void readBranches(List<BranchFact> facts) {
            int count = 0;
            int slot = 0;
            for (BranchFact fact : facts) {
                if (slot >= 3 || fact == null) {
                    break;
                }
                if (fact.peach()) {
                    this.points[slot] = fact.pointId();
                    this.peachSlots[count++] = slot;
                }
                slot++;
            }
            this.peachCount = count;
        }
    }

    private static final class LotVisual {
        private final UUID fragmentId;
        private int revision;
        private boolean present;
        private boolean bloomed;
        private int remaining;
        private int capacity;
        private int pieceCount;
        private int lotIndex;
        private int intervalLow;
        private int intervalHigh = 1;
        private UUID rootId;
        private float normalX;
        private float normalY = 1.0F;
        private float normalZ;
        private float supportHalfX;
        private float supportHalfZ;
        private boolean unwatched;
        private int fallbackPieces;
        private long expireGameTime;
        private String dimensionId = "";
        private float x;
        private float y;
        private float z;

        private LotVisual(UUID fragmentId) {
            this.fragmentId = fragmentId;
        }

        private void fallback(int pieces) {
            if (pieces >= 4 && pieces <= 6) {
                this.fallbackPieces = pieces;
            }
        }

        /** 瓣号换算成账本单位后，只属于包含该单位的半开区间。相邻区间不共用同一枚。 */
        private boolean ownsShape(int shape, int pieces, int span) {
            if (shape < 0 || shape >= pieces || span <= 0) {
                return false;
            }
            int unit = Math.floorDiv(shape * span, pieces);
            return unit >= this.intervalLow && unit < this.intervalHigh;
        }

        private boolean visible(long now) {
            if (this.unwatched && !flying(this.fragmentId)) {
                return false;
            }
            return this.present && this.remaining > 0
                    && (this.expireGameTime <= 0L || now < this.expireGameTime);
        }
    }

    private static final class PetalVisual {
        private final PetalId id;
        private final UUID fragmentId;
        private final int landingIndex;
        private boolean frozen;
        private boolean grounded;
        private float[] frozenWorld;
        private float[] cutDelta;
        private float[] world;
        private String meshId;

        private PetalVisual(PetalId id, UUID fragmentId, int landingIndex) {
            this.id = id;
            this.fragmentId = fragmentId;
            this.landingIndex = landingIndex;
        }
    }

    private static final class ScalePose implements PeachZhuozhuoNodePose {
        private final Map<String, float[]> scales;
        private final Set<String> hidden;

        private ScalePose(Map<String, float[]> scales, Set<String> hidden) {
            this.scales = scales;
            this.hidden = hidden;
        }

        @Override
        public boolean visible(String nodeId) {
            if (this.hidden.contains(nodeId)) {
                return false;
            }
            float[] scale = this.scales.get(nodeId);
            return scale == null || Math.abs(scale[0]) > HIDDEN_SCALE || Math.abs(scale[1]) > HIDDEN_SCALE
                    || Math.abs(scale[2]) > HIDDEN_SCALE;
        }

        @Override
        public float[] rotationDegrees(String nodeId) {
            return null;
        }

        @Override
        public float[] scale(String nodeId) {
            float[] scale = this.scales.get(nodeId);
            return scale == null ? null : scale.clone();
        }
    }

    private static final class StrokeVisual {
        private final String dimension;
        private final long version;
        private final boolean active;
        private final long started;
        private boolean applied;

        private StrokeVisual(String dimension, long version, boolean active, long started) {
            this.dimension = dimension;
            this.version = version;
            this.active = active;
            this.started = started;
        }
    }
}
