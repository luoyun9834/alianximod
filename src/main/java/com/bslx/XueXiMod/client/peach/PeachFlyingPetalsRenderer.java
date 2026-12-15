package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.peach.PeachFlyingPetalsPackage.Quad;
import com.bslx.XueXiMod.client.peach.PeachFlyingPetalsPackage.Slot;
import com.bslx.XueXiMod.network.PeachFlyingVisualBridge;
import com.bslx.XueXiMod.network.PeachFlyingVisualPacket;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 同一份落英从地面牵到飞行体，首个真实接触后沿面散开。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class PeachFlyingPetalsRenderer {
    private static final double GATHER_MILLIS = 160.0d;
    private static final double FLIGHT_SAMPLE_MILLIS = 240.0d;
    private static final double FRONT_CLEARANCE = 0.003d;
    private static final long RETAIN_TICKS = 80L;
    private static final Map<UUID, ShotVisual> SHOTS = new ConcurrentHashMap<>();

    private PeachFlyingPetalsRenderer() {
    }

    public static void install() {
        PeachFlyingVisualBridge.bind(PeachFlyingPetalsRenderer::accept);
    }

    public static void accept(PeachFlyingVisualPacket packet) {
        if (packet == null || packet.kind() == 0 || packet.pieceCount() <= 0) {
            return;
        }
        if (packet.kind() == PeachFlyingVisualPacket.BEGIN) {
            ShotVisual existing = SHOTS.get(packet.shotId());
            if (existing == null) {
                SHOTS.put(packet.shotId(), new ShotVisual(packet));
            }
            return;
        }
        ShotVisual shot = SHOTS.get(packet.shotId());
        if (shot == null) {
            if (packet.kind() == PeachFlyingVisualPacket.MISS) {
                return;
            }
            shot = new ShotVisual(packet);
            SHOTS.put(packet.shotId(), shot);
        }
        if (shot.impacted) {
            return;
        }
        shot.finished = false;
        if (packet.kind() == PeachFlyingVisualPacket.MISS) {
            shot.finished = true;
            shot.finishedAt = Math.max(gameTime(), packet.eventGameTime());
            return;
        }
        if (packet.kind() == PeachFlyingVisualPacket.IMPACT) {
            shot.beginImpact(packet);
        }
    }

    public static boolean claimed(UUID fragmentId) {
        if (fragmentId == null) {
            return false;
        }
        for (ShotVisual shot : SHOTS.values()) {
            if (!shot.finished && fragmentId.equals(shot.fragmentId)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        long now = gameTime();
        Iterator<ShotVisual> shots = SHOTS.values().iterator();
        while (shots.hasNext()) {
            ShotVisual shot = shots.next();
            if (shot.finished && now - shot.finishedAt > RETAIN_TICKS) {
                shots.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() != null && event.getLevel().isClientSide()) {
            SHOTS.clear();
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        SHOTS.clear();
    }

    @SubscribeEvent
    public static void onWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || SHOTS.isEmpty()) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        PeachFlyingPetalsPackage pack = PeachFlyingPetalsPackage.current();
        if (level == null || pack == null) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        RenderType renderType = PeachFlyingPetalsMaterial.cutout();
        VertexConsumer consumer = buffers.getBuffer(renderType);
        float partial = event.getPartialTick();
        boolean drew = false;
        for (ShotVisual shot : SHOTS.values()) {
            if (shot.finished) {
                continue;
            }
            shot.draw(pack, pose, consumer, camera, level, partial);
            drew = true;
        }
        if (drew) {
            buffers.endBatch(renderType);
        }
    }

    private static long gameTime() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0L : level.getGameTime();
    }

    private static final class ShotVisual {
        private final UUID shotId;
        private final int entityId;
        private final UUID fragmentId;
        private final int pieceCount;
        private final int lotIndex;
        private final int intervalLow;
        private final int intervalHigh;
        private final int capacityUnits;
        private final boolean layoutKnown;
        private final double[] lot;
        private final double[] supportNormal;
        private final double[] supportHalf;
        private final UUID layoutRootId;
        private final double[] spawn;
        private final double[] direction;
        private final double[] sideHint;
        private final double speed;
        private final int lifetimeTicks;
        private final long startGameTime;
        private final List<PetalState> petals = new ArrayList<>();
        private boolean impacted;
        private boolean finished;
        private long finishedAt;
        private double[] hit;
        private double[] hitNormal;
        private double[] contact;
        private long impactGameTime;

        private ShotVisual(PeachFlyingVisualPacket packet) {
            this.shotId = packet.shotId();
            this.entityId = packet.entityId();
            this.fragmentId = packet.fragmentId();
            this.pieceCount = packet.pieceCount();
            this.lotIndex = packet.lotIndex();
            this.intervalLow = packet.intervalLow();
            this.intervalHigh = packet.intervalHigh();
            this.capacityUnits = packet.capacityUnits();
            this.layoutKnown = packet.layoutKnown();
            this.lot = array(packet.lot());
            this.supportNormal = array(packet.normal());
            this.supportHalf = new double[] {packet.supportHalfAcross(), packet.supportHalfAlong()};
            this.layoutRootId = packet.layoutRootId();
            this.spawn = array(packet.spawn());
            this.direction = array(packet.direction());
            this.sideHint = array(packet.side());
            this.speed = packet.speed();
            this.lifetimeTicks = packet.lifetimeTicks();
            this.startGameTime = packet.startGameTime();
        }

        private void beginImpact(PeachFlyingVisualPacket packet) {
            freeze(gameTime(), 0.0f);
            this.hit = array(packet.hit());
            this.hitNormal = array(packet.hitNormal());
            this.contact = PeachFlyingPetalsMath.contactBasis(this.hitNormal, this.sideHint);
            this.impactGameTime = packet.eventGameTime();
            this.impacted = true;
        }

        private void draw(PeachFlyingPetalsPackage pack, PoseStack pose, VertexConsumer consumer, Vec3 camera,
                          ClientLevel level, float partial) {
            long now = gameTime();
            double elapsedMillis = Math.max(0L, now - this.startGameTime) * 50.0d + partial * 50.0d;
            Entity body = level.getEntity(this.entityId);
            boolean bodyMissing = body == null || !body.isAlive() || !(body instanceof TechniqueHitEntity hit)
                    || !"peach_flying_petals".equals(hit.getTechniqueId());
            if (!this.impacted && bodyMissing && now - this.startGameTime > 2L) {
                this.finished = true;
                this.finishedAt = now;
                return;
            }
            if (!this.impacted && now - this.startGameTime > this.lifetimeTicks + 2L) {
                this.finished = true;
                this.finishedAt = now;
                return;
            }
            ensurePetals(pack);
            double[] castBasis = PeachFlyingPetalsMath.basis(this.direction, this.sideHint);
            double[] center = this.impacted ? null : body == null ? this.spawn.clone() : bodyCenter(body, partial);
            int light = lightAt(level, center == null ? this.hit : center);
            boolean alive = false;
            for (PetalState petal : this.petals) {
                if (petal.hidden) {
                    continue;
                }
                double[] local = sampleLocal(petal, elapsedMillis);
                if (local == null) {
                    petal.hidden = true;
                    continue;
                }
                double[] point;
                double[] rotation;
                double scale;
                if (this.impacted) {
                    double impactMillis = Math.max(0L, now - this.impactGameTime) * 50.0d + partial * 50.0d;
                    double[] impact = PeachFlyingPetalsMath.sample(petal.slot.impact(), impactMillis);
                    point = PeachFlyingPetalsMath.impactPoint(impactMillis, this.hit, this.contact, impact,
                            petal.impactLocalStart, petal.frozenPoint);
                    point = PeachFlyingPetalsMath.liftInFront(point, this.hit, this.hitNormal, FRONT_CLEARANCE);
                    double[] artRotation = PeachFlyingPetalsMath.euler(impact[3], impact[4], impact[5]);
                    rotation = PeachFlyingPetalsMath.impactQuaternion(this.contact, artRotation,
                            petal.impactRotationStart, petal.frozenQuaternion);
                    scale = petal.frozenScale * PeachFlyingPetalsMath.sampleScale(petal.slot.impactScale(), impactMillis);
                    if (scale <= 0.001d) {
                        petal.hidden = true;
                        continue;
                    }
                } else if (elapsedMillis <= GATHER_MILLIS) {
                    double[] gather = PeachFlyingPetalsMath.sample(petal.slot.gather(), elapsedMillis);
                    point = PeachFlyingPetalsMath.gatherPoint(elapsedMillis, petal.ground, this.spawn, center,
                            gather, castBasis);
                    rotation = PeachFlyingPetalsMath.quaternion(PeachFlyingPetalsMath.multiply(castBasis,
                            PeachFlyingPetalsMath.euler(gather[3], gather[4], gather[5])));
                    scale = 1.0d;
                } else {
                    double flightMillis = Math.min(FLIGHT_SAMPLE_MILLIS, elapsedMillis - GATHER_MILLIS);
                    double[] flight = PeachFlyingPetalsMath.sample(petal.slot.flight(), flightMillis);
                    point = PeachFlyingPetalsMath.flightPoint(center, flight, castBasis);
                    rotation = blendGround(petal, castBasis, flight, elapsedMillis);
                    scale = 1.0d;
                }
                drawSlot(pose, consumer, camera, petal.slot, point, rotation, scale, light);
                alive = true;
            }
            if (!alive) {
                this.finished = true;
                this.finishedAt = now;
            }
        }

        private void ensurePetals(PeachFlyingPetalsPackage pack) {
            if (!this.petals.isEmpty()) {
                return;
            }
            double[] castBasis = PeachFlyingPetalsMath.basis(this.direction, this.sideHint);
            for (int shape = 0; shape < this.pieceCount; shape++) {
                if (!PeachFlyingPetalsMath.ownsShape(shape, this.pieceCount, this.intervalLow, this.intervalHigh,
                        this.capacityUnits)) {
                    continue;
                }
                int slotIndex = Math.floorMod(this.lotIndex * PeachFlyingPetalsPackage.SLOT_COUNT + shape,
                        PeachFlyingPetalsPackage.SLOT_COUNT);
                Slot slot = pack.slot(slotIndex);
                if (slot == null) {
                    continue;
                }
                double[] ground = groundPoint(slot, shape);
                this.petals.add(new PetalState(slot, ground, groundRotation(slot, castBasis)));
            }
        }

        private double[] groundPoint(Slot slot, int shape) {
            if (this.layoutKnown) {
                PeachZhuozhuoPackage zhuozhuo = PeachZhuozhuoPackage.current();
                int landingCount = zhuozhuo == null ? 0 : zhuozhuo.landingCount();
                int landingIndex = landingCount <= 0 ? -1
                        : Math.floorMod(this.lotIndex * PeachFlyingPetalsPackage.SLOT_COUNT + shape, landingCount);
                PeachZhuozhuoPackage.LandingData landing = zhuozhuo == null ? null : zhuozhuo.landing(landingIndex);
                float[] offset = landing == null ? null : landing.offset();
                float[] point = PeachZhuozhuoPetals.supportPoint(
                        new float[] {(float) this.lot[0], (float) this.lot[1], (float) this.lot[2]},
                        offset,
                        new float[] {(float) this.supportNormal[0], (float) this.supportNormal[1],
                                (float) this.supportNormal[2]},
                        new float[] {(float) this.supportHalf[0], (float) this.supportHalf[1]}, this.layoutRootId);
                if (point != null) {
                    return new double[] {point[0], point[1], point[2]};
                }
            }
            double[] local = slot.groundOffset();
            double[] basis = PeachFlyingPetalsMath.supportBasis(this.supportNormal, this.sideHint);
            return PeachFlyingPetalsMath.add(this.lot, PeachFlyingPetalsMath.transform(basis, local[0], local[1], local[2]));
        }

        private double[] groundRotation(Slot slot, double[] castBasis) {
            double[] local = PeachFlyingPetalsMath.sample(slot.gather(), 0.0d);
            return PeachFlyingPetalsMath.quaternion(PeachFlyingPetalsMath.multiply(castBasis,
                    PeachFlyingPetalsMath.euler(local[3], local[4], local[5])));
        }

        private double[] sampleLocal(PetalState petal, double elapsedMillis) {
            if (this.impacted) {
                return new double[] {0.0d, 0.0d, 0.0d, 0.0d, 0.0d, 0.0d};
            }
            if (elapsedMillis <= GATHER_MILLIS) {
                return PeachFlyingPetalsMath.sample(petal.slot.gather(), elapsedMillis);
            }
            return PeachFlyingPetalsMath.sample(petal.slot.flight(),
                    Math.min(FLIGHT_SAMPLE_MILLIS, elapsedMillis - GATHER_MILLIS));
        }

        private void freeze(long now, float partial) {
            PeachFlyingPetalsPackage pack = PeachFlyingPetalsPackage.current();
            if (pack == null) {
                return;
            }
            ensurePetals(pack);
            double elapsedMillis = Math.max(0L, now - this.startGameTime) * 50.0d + partial * 50.0d;
            double[] castBasis = PeachFlyingPetalsMath.basis(this.direction, this.sideHint);
            ClientLevel level = Minecraft.getInstance().level;
            Entity body = level == null ? null : level.getEntity(this.entityId);
            double[] center = body == null ? this.spawn : bodyCenter(body, partial);
            for (PetalState petal : this.petals) {
                double[] local = sampleLocal(petal, elapsedMillis);
                if (elapsedMillis <= GATHER_MILLIS) {
                    petal.frozenPoint = PeachFlyingPetalsMath.gatherPoint(elapsedMillis, petal.ground, this.spawn,
                            center, local, castBasis);
                } else {
                    petal.frozenPoint = PeachFlyingPetalsMath.flightPoint(center, local, castBasis);
                }
                petal.frozenQuaternion = blendGround(petal, castBasis, local, elapsedMillis);
                petal.frozenScale = 1.0d;
                double[] impactStart = PeachFlyingPetalsMath.sample(petal.slot.impact(), 0.0d);
                petal.impactLocalStart = impactStart;
                petal.impactRotationStart = PeachFlyingPetalsMath.euler(impactStart[3], impactStart[4], impactStart[5]);
            }
        }
    }

    private static double[] blendGround(PetalState petal, double[] castBasis, double[] local,
                                       double elapsedMillis) {
        double[] current = PeachFlyingPetalsMath.quaternion(PeachFlyingPetalsMath.multiply(castBasis,
                PeachFlyingPetalsMath.euler(local[3], local[4], local[5])));
        if (elapsedMillis <= GATHER_MILLIS) {
            return current;
        }
        double[] gatherLocal = PeachFlyingPetalsMath.sample(petal.slot.gather(), GATHER_MILLIS);
        double[] gatherEnd = PeachFlyingPetalsMath.quaternion(PeachFlyingPetalsMath.multiply(castBasis,
                PeachFlyingPetalsMath.euler(gatherLocal[3], gatherLocal[4], gatherLocal[5])));
        if (elapsedMillis >= GATHER_MILLIS + 80.0d) {
            return current;
        }
        double amount = (elapsedMillis - GATHER_MILLIS) / 80.0d;
        return PeachFlyingPetalsMath.blendQuaternion(gatherEnd, current, amount);
    }

    private static void drawSlot(PoseStack pose, VertexConsumer consumer, Vec3 camera, Slot slot,
                                 double[] point, double[] quaternion, double scale, int light) {
        pose.pushPose();
        pose.translate(point[0] - camera.x, point[1] - camera.y, point[2] - camera.z);
        pose.mulPose(new Quaternionf((float) quaternion[0], (float) quaternion[1],
                (float) quaternion[2], (float) quaternion[3]));
        pose.scale((float) scale, (float) scale, (float) scale);
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        for (Quad quad : slot.quads()) {
            for (int corner = 0; corner < 4; corner++) {
                int base = corner * 5;
                consumer.vertex(matrix, (float) quad.corners()[base], (float) quad.corners()[base + 1],
                                (float) quad.corners()[base + 2])
                        .color(255, 255, 255, 255)
                        .uv((float) (quad.corners()[base + 3] / 96.0d), (float) (quad.corners()[base + 4] / 32.0d))
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light)
                        .normal(normalMatrix, (float) quad.normal()[0], (float) quad.normal()[1],
                                (float) quad.normal()[2])
                        .endVertex();
            }
        }
        pose.popPose();
    }

    private static double[] bodyCenter(Entity body, float partial) {
        double worldX = body.xo + (body.getX() - body.xo) * partial;
        double worldY = body.yo + (body.getY() - body.yo) * partial;
        double worldZ = body.zo + (body.getZ() - body.zo) * partial;
        return new double[] {worldX, worldY, worldZ};
    }

    private static int lightAt(ClientLevel level, double[] point) {
        if (point == null) {
            return 0;
        }
        return LevelRenderer.getLightColor(level, BlockPos.containing(point[0], point[1], point[2]));
    }

    private static double[] array(Vec3 point) {
        return new double[] {point.x, point.y, point.z};
    }

    private static final class PetalState {
        private final Slot slot;
        private final double[] ground;
        private final double[] initialRotation;
        private double[] frozenPoint = new double[3];
        private double[] frozenQuaternion = new double[] {0.0d, 0.0d, 0.0d, 1.0d};
        private double[] impactLocalStart = new double[6];
        private double[] impactRotationStart = PeachFlyingPetalsMath.euler(0.0d, 0.0d, 0.0d);
        private double frozenScale = 1.0d;
        private boolean hidden;

        private PetalState(Slot slot, double[] ground, double[] initialRotation) {
            this.slot = slot;
            this.ground = ground;
            this.initialRotation = initialRotation.clone();
        }
    }
}
