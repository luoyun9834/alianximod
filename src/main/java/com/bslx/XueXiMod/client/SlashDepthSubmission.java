package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Optional;

/**
 * 普通斩击和协作斩击在世界实体阶段写入按材质连续分批的私有缓冲。
 * 方块实体结束后把这些批次交给世界透明队列，与其他术式一同分层。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class SlashDepthSubmission {
    private static final ArrayDeque<BufferBuilder> IDLE = new ArrayDeque<>();
    private static final ArrayDeque<WorldScope> SCOPES = new ArrayDeque<>();

    private SlashDepthSubmission() {
    }

    public static void openLevel(LevelRenderer renderer) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean accepted = renderer != null
                && renderer == minecraft.levelRenderer
                && minecraft.level != null;
        SCOPES.addLast(new WorldScope(renderer, accepted));
    }

    public static void enterEntity(
            LevelRenderer renderer,
            Entity entity,
            PoseStack pose,
            MultiBufferSource buffer) {
        WorldScope scope = current(renderer);
        if (scope != null && scope.recording) {
            scope.entities.addLast(new EntityPass(entity, pose, buffer));
        }
    }

    public static void leaveEntity(LevelRenderer renderer) {
        WorldScope scope = current(renderer);
        if (scope == null || !scope.recording || scope.entities.isEmpty()) {
            return;
        }
        scope.entities.removeLast();
        recoverOpen(scope);
    }

    public static void seal(LevelRenderer renderer) {
        WorldScope scope = current(renderer);
        if (scope == null || !scope.recording || !scope.entities.isEmpty()) {
            return;
        }
        scope.recording = false;
        recoverOpen(scope);
        if (!scope.accepted) {
            release(scope);
            return;
        }
    }

    public static void closeLevel(LevelRenderer renderer) {
        WorldScope scope = current(renderer);
        if (scope == null) {
            return;
        }
        release(scope);
    }

    public static VertexConsumer begin(
            Entity entity,
            PoseStack pose,
            MultiBufferSource source,
            ResourceLocation texture) {
        WorldScope scope = SCOPES.peekLast();
        EntityPass current = scope == null || scope.entities.isEmpty() ? null : scope.entities.peekLast();
        if (!recordable(entity, pose, texture)
                || scope == null
                || !scope.recording
                || !scope.accepted
                || current == null
                || current.entity != entity
                || current.pose != pose
                || current.buffer != source
                || scope.open != null) {
            return null;
        }
        RenderType output = WorldFxMaterial.lit(texture);
        if (source instanceof OutlineBufferSource) {
            Optional<RenderType> outline = output.outline();
            if (outline.isEmpty()) {
                return null;
            }
            source.getBuffer(outline.get());
            return null;
        }
        if (!(source instanceof MultiBufferSource.BufferSource)) {
            return null;
        }
        MaterialBatch batch = scope.lastBatch();
        if (batch == null || batch.output != output) {
            batch = new MaterialBatch(output, takeRecorder());
            batch.recorder.begin(output.mode(), output.format());
            scope.batches.add(batch);
        }
        scope.open = batch;
        return batch.recorder;
    }

    public static void finish() {
        WorldScope scope = SCOPES.peekLast();
        if (scope != null) {
            scope.open = null;
        }
    }

    public static void abandon() {
        WorldScope scope = SCOPES.peekLast();
        if (scope == null || scope.open == null) {
            return;
        }
        MaterialBatch open = scope.open;
        scope.open = null;
        scope.batches.remove(open);
        returnRecorder(open.recorder);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void queueWorldGeometry(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        WorldScope scope = current(event.getLevelRenderer());
        if (scope == null || scope.recording) {
            return;
        }
        submit(scope);
    }

    private static boolean recordable(Entity entity, PoseStack pose, ResourceLocation texture) {
        return entity != null && pose != null && texture != null && entity.level().isClientSide();
    }

    private static void submit(WorldScope scope) {
        if (!SCOPES.remove(scope)) {
            release(scope);
            return;
        }
        try {
            for (MaterialBatch batch : scope.batches) draw(batch);
        } finally {
            release(scope.batches);
        }
    }

    private static WorldScope current(LevelRenderer renderer) {
        WorldScope scope = SCOPES.peekLast();
        if (scope == null || scope.renderer != renderer) {
            return null;
        }
        return scope;
    }

    private static void recoverOpen(WorldScope scope) {
        if (scope.open == null) {
            return;
        }
        MaterialBatch open = scope.open;
        scope.open = null;
        scope.batches.remove(open);
        returnRecorder(open.recorder);
    }

    private static void draw(MaterialBatch batch) {
        BufferBuilder recorder = batch.recorder;
        if (recorder == null || !recorder.building()) {
            return;
        }
        boolean ended = false;
        try {
            batch.output.end(recorder, RenderSystem.getVertexSorting());
            ended = true;
        } catch (RuntimeException failure) {
            if (!ended) {
                batch.output.clearRenderState();
            }
            if (recorder.building()) {
                recorder.discard();
            }
            throw failure;
        } finally {
            batch.recorder = null;
            returnRecorder(recorder);
        }
    }

    private static BufferBuilder takeRecorder() {
        BufferBuilder recorder = IDLE.pollLast();
        if (recorder == null) {
            recorder = new BufferBuilder(256);
        }
        return recorder;
    }

    private static void returnRecorder(BufferBuilder recorder) {
        if (recorder == null) {
            return;
        }
        if (recorder.building()) {
            BufferBuilder.RenderedBuffer rendered = recorder.endOrDiscardIfEmpty();
            if (rendered != null) {
                rendered.release();
            }
        }
        IDLE.addLast(recorder);
    }

    private static void release(WorldScope scope) {
        SCOPES.remove(scope);
        release(scope.batches);
    }

    private static void release(ArrayList<MaterialBatch> batches) {
        for (int batchIndex = 0; batchIndex < batches.size(); batchIndex++) {
            returnRecorder(batches.get(batchIndex).recorder);
            batches.get(batchIndex).recorder = null;
        }
        batches.clear();
    }

    private static final class WorldScope {
        private final LevelRenderer renderer;
        private final boolean accepted;
        private final ArrayDeque<EntityPass> entities = new ArrayDeque<>();
        private final ArrayList<MaterialBatch> batches = new ArrayList<>();
        private MaterialBatch open;
        private boolean recording = true;

        private WorldScope(LevelRenderer renderer, boolean accepted) {
            this.renderer = renderer;
            this.accepted = accepted;
        }

        private MaterialBatch lastBatch() {
            if (this.batches.isEmpty()) {
                return null;
            }
            return this.batches.get(this.batches.size() - 1);
        }
    }

    private static final class EntityPass {
        private final Entity entity;
        private final PoseStack pose;
        private final MultiBufferSource buffer;

        private EntityPass(Entity entity, PoseStack pose, MultiBufferSource buffer) {
            this.entity = entity;
            this.pose = pose;
            this.buffer = buffer;
        }
    }

    private static final class MaterialBatch {
        private final RenderType output;
        private BufferBuilder recorder;

        private MaterialBatch(RenderType output, BufferBuilder recorder) {
            this.output = output;
            this.recorder = recorder;
        }
    }

}
