package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.peach.PeachGatheredPetalsMesh.Quad;
import com.bslx.XueXiMod.client.peach.PeachGatheredPetalsMesh.Variant;
import com.bslx.XueXiMod.network.PeachGatheredVisualBridge;
import com.bslx.XueXiMod.network.PeachGatheredVisualPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 已取走的落英从各自实际落点旋向冻结的爆心，随后短促外翻。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class PeachGatheredPetalsRenderer {
    private static final double FRONT_CLEARANCE = 0.003d;
    private static final Map<UUID, GatherVisual> GATHERS = new ConcurrentHashMap<>();

    private PeachGatheredPetalsRenderer() {
    }

    public static void install() {
        PeachGatheredVisualBridge.bind(PeachGatheredPetalsRenderer::accept);
    }

    public static void accept(PeachGatheredVisualPacket packet) {
        if (packet == null || packet.kind() == 0) {
            return;
        }
        if (packet.kind() == PeachGatheredVisualPacket.CLEAR) {
            GATHERS.remove(packet.gatherId());
            return;
        }
        if (packet.kind() != PeachGatheredVisualPacket.BEGIN || packet.lots().isEmpty()) {
            return;
        }
        GATHERS.putIfAbsent(packet.gatherId(), new GatherVisual(packet));
    }

    public static boolean claimed(UUID fragmentId) {
        if (fragmentId == null) {
            return false;
        }
        for (GatherVisual gather : GATHERS.values()) {
            if (gather.owns(fragmentId)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() != null && event.getLevel().isClientSide()) {
            GATHERS.clear();
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        GATHERS.clear();
    }

    @SubscribeEvent
    public static void onWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || GATHERS.isEmpty()) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        PeachGatheredPetalsMesh mesh = PeachGatheredPetalsMesh.current();
        if (level == null || mesh == null) {
            return;
        }
        String dimensionId = level.dimension().location().toString();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        RenderType renderType = PeachGatheredPetalsMaterial.cutout();
        VertexConsumer consumer = buffers.getBuffer(renderType);
        boolean drew = false;
        for (GatherVisual gather : GATHERS.values()) {
            if (!dimensionId.equals(gather.dimensionId)) {
                continue;
            }
            if (gather.draw(mesh, pose, consumer, camera, level, event.getPartialTick())) {
                drew = true;
            }
        }
        GATHERS.entrySet().removeIf(entry -> entry.getValue().finished);
        if (drew) {
            buffers.endBatch(renderType);
        }
    }

    private static final class GatherVisual {
        private final String dimensionId;
        private final double[] center;
        private final double[] centerNormal;
        private final double[] centerBasis;
        private final long startGameTime;
        private final List<PetalState> petals = new ArrayList<>();
        private final List<UUID> fragments = new ArrayList<>();
        private boolean finished;

        private GatherVisual(PeachGatheredVisualPacket packet) {
            this.dimensionId = packet.dimensionId();
            this.center = array(packet.center());
            this.centerNormal = array(packet.centerNormal());
            this.centerBasis = basis(this.centerNormal);
            this.startGameTime = packet.startGameTime();
            int band = 0;
            for (PeachGatheredVisualPacket.LotFact lot : packet.lots()) {
                this.fragments.add(lot.fragmentId());
                addLot(lot, band++);
            }
        }

        private void addLot(PeachGatheredVisualPacket.LotFact lot, int band) {
            double[] lotPoint = array(lot.position());
            double[] normal = array(lot.normal());
            double[] support = basis(normal);
            for (int piece = 0; piece < lot.pieces(); piece++) {
                if (!PeachFlyingPetalsMath.ownsShape(piece, lot.pieces(), lot.intervalLow(), lot.intervalHigh(),
                        lot.capacityUnits())) {
                    continue;
                }
                double[] home = PeachGatheredPetalsMotion.localHome(band, piece);
                double across = home[0];
                double along = home[2];
                double limit = fit(across, lot.supportHalfAcross(), 1.0d);
                limit = fit(along, lot.supportHalfAlong(), limit);
                double[] placed = transform(support, across * limit, home[1], along * limit);
                double[] relative = {
                        lotPoint[0] + placed[0] - this.center[0],
                        lotPoint[1] + placed[1] - this.center[1],
                        lotPoint[2] + placed[2] - this.center[2]
                };
                double[] local = inverse(this.centerBasis, relative);
                this.petals.add(new PetalState(PeachGatheredPetalsMotion.variant(band, piece), band, piece,
                        local, local[1]));
            }
        }

        private boolean owns(UUID fragmentId) {
            return this.fragments.contains(fragmentId);
        }

        private boolean draw(PeachGatheredPetalsMesh mesh, PoseStack pose, VertexConsumer consumer, Vec3 camera,
                             ClientLevel level, float partial) {
            double elapsed = Math.max(0L, level.getGameTime() - this.startGameTime) + partial;
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(this.center[0], this.center[1], this.center[2]));
            boolean alive = false;
            for (PetalState petal : this.petals) {
                double[] local = PeachGatheredPetalsMotion.pose(petal.band, petal.piece, petal.home,
                        petal.homeHeight, elapsed);
                if (local == null || !finite(local)) {
                    continue;
                }
                double[] relative = transform(this.centerBasis, local[0], local[1], local[2]);
                double[] point = {
                        this.center[0] + relative[0],
                        this.center[1] + relative[1],
                        this.center[2] + relative[2]
                };
                point = lift(point, this.center, this.centerNormal);
                Variant variant = mesh.variant(petal.variant);
                if (variant == null) {
                    continue;
                }
                drawVariant(pose, consumer, camera, this.centerBasis, variant, point,
                        local[3], local[4], local[5], light);
                alive = true;
            }
            this.finished = !alive;
            return alive;
        }
    }

    private static void drawVariant(PoseStack pose, VertexConsumer consumer, Vec3 camera, double[] basis,
                                    Variant variant, double[] point, double rotationX, double rotationY,
                                    double rotationZ, int light) {
        pose.pushPose();
        pose.translate(point[0] - camera.x, point[1] - camera.y, point[2] - camera.z);
        pose.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(
                (float) basis[0], (float) basis[3], (float) basis[6],
                (float) basis[1], (float) basis[4], (float) basis[7],
                (float) basis[2], (float) basis[5], (float) basis[8])));
        pose.mulPose(new Quaternionf()
                .rotateZ((float) Math.toRadians(rotationZ))
                .rotateY((float) Math.toRadians(rotationY))
                .rotateX((float) Math.toRadians(rotationX)));
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        for (Quad quad : variant.quads()) {
            for (int corner = 0; corner < 4; corner++) {
                int base = corner * 5;
                consumer.vertex(matrix, quad.corners()[base], quad.corners()[base + 1], quad.corners()[base + 2])
                        .color(255, 255, 255, 255)
                        .uv(quad.corners()[base + 3] / 96.0F, quad.corners()[base + 4] / 32.0F)
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light)
                        .normal(normalMatrix, quad.normal()[0], quad.normal()[1], quad.normal()[2])
                        .endVertex();
            }
        }
        pose.popPose();
    }

    private static double[] basis(double[] normal) {
        double[] unit = normalize(normal);
        double[] source = Math.abs(unit[1]) > 0.9d ? new double[] {1.0d, 0.0d, 0.0d} : new double[] {0.0d, 1.0d, 0.0d};
        double[] tangent = normalize(cross(source, unit));
        double[] bitangent = cross(unit, tangent);
        return new double[] {
                tangent[0], unit[0], bitangent[0],
                tangent[1], unit[1], bitangent[1],
                tangent[2], unit[2], bitangent[2]
        };
    }

    private static double fit(double shift, double half, double limit) {
        double magnitude = Math.abs(shift);
        if (magnitude <= 1.0E-6d || half <= 0.0d) {
            return limit;
        }
        return Math.min(limit, half / magnitude);
    }

    private static double[] transform(double[] basis, double localX, double localY, double localZ) {
        return new double[] {
                basis[0] * localX + basis[1] * localY + basis[2] * localZ,
                basis[3] * localX + basis[4] * localY + basis[5] * localZ,
                basis[6] * localX + basis[7] * localY + basis[8] * localZ
        };
    }

    private static double[] inverse(double[] basis, double[] world) {
        return new double[] {
                basis[0] * world[0] + basis[3] * world[1] + basis[6] * world[2],
                basis[1] * world[0] + basis[4] * world[1] + basis[7] * world[2],
                basis[2] * world[0] + basis[5] * world[1] + basis[8] * world[2]
        };
    }

    private static double[] lift(double[] point, double[] center, double[] normal) {
        double depth = (point[0] - center[0]) * normal[0]
                + (point[1] - center[1]) * normal[1]
                + (point[2] - center[2]) * normal[2];
        if (depth >= FRONT_CLEARANCE) {
            return point;
        }
        double shift = FRONT_CLEARANCE - depth;
        return new double[] {
                point[0] + normal[0] * shift,
                point[1] + normal[1] * shift,
                point[2] + normal[2] * shift
        };
    }

    private static double[] cross(double[] left, double[] right) {
        return new double[] {
                left[1] * right[2] - left[2] * right[1],
                left[2] * right[0] - left[0] * right[2],
                left[0] * right[1] - left[1] * right[0]
        };
    }

    private static double[] normalize(double[] vector) {
        double length = Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
        if (length < 1.0E-8d) {
            return new double[] {0.0d, 1.0d, 0.0d};
        }
        return new double[] {vector[0] / length, vector[1] / length, vector[2] / length};
    }

    private static boolean finite(double[] values) {
        for (double value : values) {
            if (!Double.isFinite(value)) {
                return false;
            }
        }
        return true;
    }

    private static double[] array(Vec3 point) {
        return new double[] {point.x, point.y, point.z};
    }

    private static final class PetalState {
        private final int variant;
        private final int band;
        private final int piece;
        private final double[] home;
        private final double homeHeight;

        private PetalState(int variant, int band, int piece, double[] home, double homeHeight) {
            this.variant = variant;
            this.band = band;
            this.piece = piece;
            this.home = home;
            this.homeHeight = homeHeight;
        }
    }
}
