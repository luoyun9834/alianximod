package com.bslx.XueXiMod.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import com.bslx.XueXiMod.XueXiMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;

/** One queue per world view. Only opt-in alpha meshes use it. */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class WorldFxPass {
    public enum Layer { WATER, PARTICLES, CLOUDS }
    private static final ArrayDeque<Frame> FRAMES = new ArrayDeque<>();
    private static final ArrayDeque<Targets> POOL = new ArrayDeque<>();

    private WorldFxPass() {}

    public static void open(LevelRenderer renderer) {
        Minecraft minecraft = Minecraft.getInstance();
        Frame frame = new Frame();
        frame.accepting = renderer == minecraft.levelRenderer && minecraft.level != null;
        FRAMES.push(frame);
    }

    public static void close() {
        Frame frame = FRAMES.pop();
        frame.release();
        if (frame.targets != null) POOL.push(frame.targets);
    }

    public static void clearTargets() {
        while (!POOL.isEmpty()) POOL.pop().destroy();
    }

    static boolean record(WorldFxMaterial material, BufferBuilder builder) {
        Frame frame = FRAMES.peek();
        if (frame == null || !frame.accepting || !builder.building()) return false;
        BufferBuilder.RenderedBuffer data = builder.endOrDiscardIfEmpty();
        if (data != null) {
            frame.batches.add(new Batch(material, data, new Matrix4f(RenderSystem.getModelViewMatrix()),
                    new Matrix4f(RenderSystem.getProjectionMatrix())));
        }
        return true;
    }

    /** Called before vanilla binds the translucent terrain output. Opaque and cutout batches are complete. */
    public static void beforeWater(LevelRenderer renderer) {
        Frame frame = FRAMES.peek();
        if (frame == null || !frame.accepting) return;
        frame.accepting = false;
        if (frame.batches.isEmpty() || renderer != Minecraft.getInstance().levelRenderer) return;
        frame.targets = POOL.isEmpty() ? new Targets() : POOL.pop();
        frame.fabulous = renderer.getTranslucentTarget() != null && Minecraft.useShaderTransparency();
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        frame.targets.snapshotOpaque(main);
        if (!frame.fabulous) beginLayer(Layer.WATER);
    }

    public static void beginLayer(Layer which) {
        Frame frame = FRAMES.peek();
        if (frame == null || frame.targets == null || frame.fabulous || frame.finished) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        RenderTarget target = frame.targets.layer(which, main);
        target.setClearColor(0, 0, 0, 0);
        target.clear(Minecraft.ON_OSX);
        target.copyDepthFrom(main);
        target.bindWrite(false);
        frame.capturing = which;
        frame.used[which.ordinal()] = true;
    }

    /** The vanilla pass has its normal depth history. Copy that depth and blend the premultiplied color back. */
    public static void endLayer(Layer which) {
        Frame frame = FRAMES.peek();
        if (frame == null || frame.capturing != which) return;
        frame.capturing = null;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        RenderTarget layer = frame.targets.layers[which.ordinal()];
        main.copyDepthFrom(layer);
        main.bindWrite(false);
        ShaderInstance shader = WorldFxShaders.blit;
        shader.setSampler("LayerColor", layer);
        WorldFxShaders.fullScreen(shader, true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterParticles(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) endLayer(Layer.PARTICLES);
    }

    /** Core shader blend descriptors can replace a RenderType's separate alpha factors on apply. */
    public static void captureAlpha() {
        Frame frame = FRAMES.peek();
        if (frame == null || frame.capturing == null || !GL11.glIsEnabled(GL11.GL_BLEND)) return;
        int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        if (src == GL11.GL_SRC_ALPHA && dst == GL11.GL_ONE_MINUS_SRC_ALPHA) {
            RenderSystem.blendFuncSeparate(src, dst, GL11.GL_ONE, dst);
        }
    }

    /** Fast/Fancy submit before weather. Fabulous submit after its native transparency post. */
    public static void submit(LevelRenderer renderer, boolean afterPost) {
        Frame frame = FRAMES.peek();
        if (frame == null || frame.targets == null || frame.finished || frame.fabulous != afterPost) return;
        frame.finished = true;
        frame.draw(renderer);
    }

    private record Batch(WorldFxMaterial material, BufferBuilder.RenderedBuffer data, Matrix4f view, Matrix4f projection) {}
    private record Quad(Batch batch, ByteBuffer vertices, int start, int size, float eyeZ) {}

    private static class Frame {
        final ArrayList<Batch> batches = new ArrayList<>();
        final boolean[] used = new boolean[3];
        Targets targets;
        Layer capturing;
        boolean fabulous;
        boolean accepting;
        boolean finished;

        void release() {
            for (Batch batch : batches) batch.data.release();
            batches.clear();
        }

        void draw(LevelRenderer renderer) {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            RenderTarget water = fabulous ? renderer.getTranslucentTarget() : captured(Layer.WATER);
            RenderTarget particles = fabulous ? renderer.getParticlesTarget() : captured(Layer.PARTICLES);
            RenderTarget clouds = fabulous ? renderer.getCloudsTarget() : captured(Layer.CLOUDS);
            if (Minecraft.getInstance().options.getCloudsType() == CloudStatus.OFF) clouds = null;
            if (fabulous) targets.finishDepths(main, renderer);
            main.bindWrite(false);
            ArrayList<Quad> quads = new ArrayList<>();
            for (Batch batch : batches) {
                ByteBuffer vertices = batch.data.vertexBuffer();
                int stride = batch.material.format().getVertexSize();
                for (int i = 0; i + 4 * stride <= vertices.limit(); i += 4 * stride) {
                    float z = 0;
                    for (int p = i; p < i + 4 * stride; p += stride) {
                        z += batch.view.m02() * vertices.getFloat(p) + batch.view.m12() * vertices.getFloat(p + 4)
                                + batch.view.m22() * vertices.getFloat(p + 8) + batch.view.m32();
                    }
                    quads.add(new Quad(batch, vertices, i, 4 * stride, z));
                }
            }
            quads.sort(Comparator.comparingDouble(Quad::eyeZ));
            PoseStack model = RenderSystem.getModelViewStack();
            Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
            VertexSorting sorting = RenderSystem.getVertexSorting();
            boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            boolean write = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            int function = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
            model.pushPose();
            try {
                BufferBuilder out = Tesselator.getInstance().getBuilder();
                int i = 0;
                while (i < quads.size()) {
                    Batch batch = quads.get(i).batch;
                    out.begin(VertexFormat.Mode.QUADS, batch.material.format());
                    do {
                        Quad q = quads.get(i++);
                        out.putBulkData(q.vertices.slice(q.start, q.size));
                    } while (i < quads.size() && sameDraw(batch, quads.get(i).batch));
                    model.last().pose().set(batch.view);
                    RenderSystem.applyModelViewMatrix();
                    RenderSystem.setProjectionMatrix(batch.projection, sorting);
                    batch.material.setupRenderState();
                    try {
                        // Opaque depth is checked per fragment against the pre-water snapshot.
                        RenderSystem.enableDepthTest();
                        RenderSystem.depthFunc(GL11.GL_ALWAYS);
                        RenderSystem.depthMask(false);
                        ShaderInstance shader = WorldFxShaders.material(batch.material.kind);
                        shader.setSampler("SceneDepths", depthTexture());
                        bind(shader, "Water", water);
                        bind(shader, "Particles", particles);
                        bind(shader, "Clouds", clouds);
                        shader.setSampler("ItemsColor", fabulous ? renderer.getItemEntityTarget().getColorTextureId() : depthTexture());
                        shader.setSampler("WeatherColor", fabulous ? renderer.getWeatherTarget().getColorTextureId() : depthTexture());
                        shader.safeGetUniform("Layers").set(water != null ? 1 : 0, particles != null ? 1 : 0,
                                clouds != null ? 1 : 0, fabulous ? 1 : 0);
                        RenderSystem.setShader(() -> shader);
                        BufferUploader.drawWithShader(out.end());
                    } finally {
                        batch.material.clearRenderState();
                    }
                }
            } finally {
                model.popPose();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(projection, sorting);
                RenderSystem.depthFunc(function);
                RenderSystem.depthMask(write);
                if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
                release();
            }
        }

        private static boolean sameDraw(Batch a, Batch b) {
            return a == b || a.material == b.material && a.view.equals(b.view) && a.projection.equals(b.projection);
        }

        private RenderTarget captured(Layer layer) {
            return used[layer.ordinal()] ? targets.layers[layer.ordinal()] : null;
        }

        private void bind(ShaderInstance shader, String name, RenderTarget layer) {
            shader.setSampler(name + "Color", layer == null ? depthTexture() : layer.getColorTextureId());
            shader.setSampler(name + "Depth", layer == null ? depthTexture() : layer.getDepthTextureId());
        }

        private int depthTexture() {
            return fabulous ? targets.depths.getColorTextureId() : targets.opaque.getDepthTextureId();
        }
    }

    private static class Targets {
        final RenderTarget[] layers = new RenderTarget[3];
        RenderTarget depths;
        RenderTarget opaque;

        RenderTarget layer(Layer which, RenderTarget main) {
            int index = which.ordinal();
            layers[index] = sized(layers[index], main, true);
            return layers[index];
        }

        void snapshotOpaque(RenderTarget main) {
            opaque = sized(opaque, main, true);
            opaque.copyDepthFrom(main);
            main.bindWrite(false);
        }

        void finishDepths(RenderTarget main, LevelRenderer renderer) {
            if (depths == null || depths.width != main.width || depths.height != main.height) {
                depths = sized(depths, main, false);
                RenderSystem.bindTexture(depths.getColorTextureId());
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, main.width, main.height, 0,
                        GL11.GL_RGBA, GL11.GL_FLOAT, (ByteBuffer) null);
                RenderSystem.bindTexture(0);
            }
            depths.bindWrite(false);
            ShaderInstance pack = WorldFxShaders.pack;
            pack.setSampler("Opaque", opaque.getDepthTextureId());
            RenderTarget items = renderer.getItemEntityTarget();
            RenderTarget weather = renderer.getWeatherTarget();
            pack.setSampler("Items", items == null ? opaque.getDepthTextureId() : items.getDepthTextureId());
            pack.setSampler("Weather", weather == null ? opaque.getDepthTextureId() : weather.getDepthTextureId());
            WorldFxShaders.fullScreen(pack, false);
            main.bindWrite(false);
        }

        private static RenderTarget sized(RenderTarget target, RenderTarget main, boolean depth) {
            if (target == null) {
                target = new TextureTarget(main.width, main.height, depth, Minecraft.ON_OSX);
            } else if (target.width != main.width || target.height != main.height) {
                target.resize(main.width, main.height, Minecraft.ON_OSX);
            }
            if (depth && main.isStencilEnabled() && !target.isStencilEnabled()) target.enableStencil();
            return target;
        }

        void destroy() {
            for (RenderTarget layer : layers) if (layer != null) layer.destroyBuffers();
            if (depths != null) depths.destroyBuffers();
            if (opaque != null) opaque.destroyBuffers();
        }
    }
}
