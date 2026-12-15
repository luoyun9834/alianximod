package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.RoseBriarBloomVisualBridge;
import com.bslx.XueXiMod.network.RoseBriarBloomVisualPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 三个真实落点各自播放确认版伏棘。自然结束当拍把活花交给共享落英。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class RoseBriarBloomRenderer {
    private static final double SUPPORT_LIFT = 0.0075d;
    private static final double PLANT_SECONDS = 0.40d;
    private static final double STRIKE_SECONDS = 0.35d;
    private static final double WILT_ENTRY_SECONDS = 0.05d;
    private static final double WILT_SECONDS = 0.25d;
    private static final Map<SiteKey, Site> SITES = new LinkedHashMap<>();

    private RoseBriarBloomRenderer() {
    }

    public static void bind() {
        RoseBriarBloomVisualBridge.bind(RoseBriarBloomRenderer::accept);
    }

    public static void accept(RoseBriarBloomVisualPacket packet) {
        if (packet == null || packet.windowId() == null || packet.seedIndex() < 0 || packet.seedIndex() > 2) {
            return;
        }
        SiteKey key = new SiteKey(packet.dimensionId(), packet.windowId(), packet.seedIndex());
        if (packet.kind() == RoseBriarBloomVisualPacket.REMOVE) {
            SITES.remove(key);
            return;
        }
        if (packet.kind() == RoseBriarBloomVisualPacket.PRESENT) {
            Site site = SITES.computeIfAbsent(key, ignored -> new Site(packet));
            site.present(packet);
            return;
        }
        Site site = SITES.get(key);
        if (site == null) {
            site = new Site(packet);
            SITES.put(key, site);
        }
        if (packet.kind() == RoseBriarBloomVisualPacket.STRIKE) {
            site.strike(packet.eventTick());
        } else if (packet.kind() == RoseBriarBloomVisualPacket.NATURAL_END) {
            site.finish(packet.eventTick());
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().isPaused()) {
            return;
        }
        long now = Minecraft.getInstance().level == null ? Long.MIN_VALUE : Minecraft.getInstance().level.getGameTime();
        SITES.values().removeIf(site -> site.finished(now));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES
                || SITES.isEmpty() || !RoseBriarBloomMesh.available()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        RoseBriarBloomMesh mesh = RoseBriarBloomMesh.current();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RoseBriarBloomMaterial.CUTOUT);
        float partial = event.getPartialTick();
        long now = minecraft.level.getGameTime();
        String dimension = minecraft.level.dimension().location().toString();
        float[] translation = new float[mesh.nodeCount() * 3];
        float[] rotation = new float[mesh.nodeCount() * 3];
        float[] scale = new float[mesh.nodeCount() * 3];
        Iterator<Map.Entry<SiteKey, Site>> sites = SITES.entrySet().iterator();
        while (sites.hasNext()) {
            Map.Entry<SiteKey, Site> entry = sites.next();
            Site site = entry.getValue();
            if (!dimension.equals(entry.getKey().dimensionId) || site.finished(now, partial)) {
                if (site.finished(now)) {
                    sites.remove();
                }
                continue;
            }
            if (!site.sample(mesh, now, partial, translation, rotation, scale)) {
                continue;
            }
            if (site.remnantConsumed(dimension)) {
                sites.remove();
                continue;
            }
            Vec3 anchor = site.anchor();
            pose.pushPose();
            pose.translate(anchor.x - camera.x, anchor.y + SUPPORT_LIFT - camera.y, anchor.z - camera.z);
            mesh.draw(pose, consumer, light(minecraft.level, anchor), translation, rotation, scale);
            pose.popPose();
        }
        buffers.endBatch(RoseBriarBloomMaterial.CUTOUT);
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        SITES.clear();
    }

    private static int light(Level level, Vec3 position) {
        return LevelRenderer.getLightColor(level, BlockPos.containing(position.x, position.y + 0.05d, position.z));
    }

    private static String suffix(int seedIndex) {
        return seedIndex == 1 ? "B" : seedIndex == 2 ? "C" : "A";
    }

    private record SiteKey(String dimensionId, UUID windowId, int seedIndex) {
    }

    private static final class Site {
        private final int seedIndex;
        private final double x;
        private final double y;
        private final double z;
        private final long plantedTick;
        private long strikeTick = Long.MIN_VALUE;
        private long naturalEndTick = Long.MIN_VALUE;

        private Site(RoseBriarBloomVisualPacket packet) {
            this.seedIndex = packet.seedIndex();
            this.x = packet.x();
            this.y = packet.y();
            this.z = packet.z();
            this.plantedTick = packet.eventTick();
        }

        private void present(RoseBriarBloomVisualPacket packet) {
            if (packet.naturalEndTick() > 0L && this.naturalEndTick == Long.MIN_VALUE) {
                Minecraft minecraft = Minecraft.getInstance();
                long now = minecraft.level == null ? Long.MIN_VALUE : minecraft.level.getGameTime();
                if (now >= packet.naturalEndTick()) {
                    this.naturalEndTick = packet.naturalEndTick();
                }
            }
        }

        private void strike(long tick) {
            if (this.strikeTick == Long.MIN_VALUE) {
                this.strikeTick = tick;
            }
        }

        private void finish(long tick) {
            this.naturalEndTick = tick;
        }

        private Vec3 anchor() {
            return new Vec3(this.x, this.y, this.z);
        }

        private boolean finished(long now) {
            return finished(now, 0.0F);
        }

        private boolean remnantConsumed(String dimension) {
            Vec3 anchor = anchor();
            return this.naturalEndTick != Long.MIN_VALUE
                    && VineMarkRoseRenderer.litterResolved(dimension, this.seedIndex, anchor)
                    && !VineMarkRoseRenderer.litterCovers(dimension, this.seedIndex, anchor);
        }

        private boolean finished(long now, float partial) {
            return this.naturalEndTick != Long.MIN_VALUE
                    && age(this.naturalEndTick, now, partial) >= WILT_SECONDS - WILT_ENTRY_SECONDS;
        }

        private boolean sample(RoseBriarBloomMesh mesh, long now, float partial,
                               float[] translation, float[] rotation, float[] scale) {
            String slot = suffix(this.seedIndex);
            double sinceEnd = this.naturalEndTick == Long.MIN_VALUE ? Double.NEGATIVE_INFINITY
                    : age(this.naturalEndTick, now, partial);
            if (sinceEnd >= 0.0d) {
                double wilt = WILT_ENTRY_SECONDS + sinceEnd;
                mesh.apply("wilt_" + slot, Math.min(WILT_SECONDS, wilt), translation, rotation, scale);
                return true;
            }
            if (this.strikeTick != Long.MIN_VALUE) {
                double strike = age(this.strikeTick, now, partial);
                if (strike < STRIKE_SECONDS) {
                    mesh.apply("strike_" + slot, Math.max(0.0d, strike), translation, rotation, scale);
                    return true;
                }
            }
            double planted = age(this.plantedTick, now, partial);
            if (planted < PLANT_SECONDS) {
                mesh.apply("plant_" + slot, Math.max(0.0d, planted), translation, rotation, scale);
            } else {
                mesh.apply("idle_" + slot, 0.0d, translation, rotation, scale);
            }
            return true;
        }

        private static double age(long eventTick, long now, float partial) {
            return Math.max(0.0d, now - eventTick + partial) / 20.0d;
        }
    }
}
