package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.peach.PeachGatheredPetalsMesh.Quad;
import com.bslx.XueXiMod.client.peach.PeachGatheredPetalsMesh.Variant;
import com.bslx.XueXiMod.network.PeachSnapVisualBridge;
import com.bslx.XueXiMod.network.PeachSnapVisualPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * 折芳 v3 的刀光和枝端落英。主动作直接换轨，不和灼灼持剑做淡入淡出。
 * 落英只在服务端已经入账后才画，落地前先让开地面份。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class PeachSnapBlossomVisual {
    private static final List<Slash> SLASHES = new ArrayList<>();
    private static final List<Fall> FALLS = new ArrayList<>();
    private static final List<Hidden> HIDDEN = new ArrayList<>();

    private PeachSnapBlossomVisual() {
    }

    public static void install() {
        PeachSnapVisualBridge.bind(PeachSnapBlossomVisual::scatter);
    }

    public static void slash(AbstractClientPlayer player) {
        if (player == null) {
            return;
        }
        long now = player.level().getGameTime();
        SLASHES.removeIf(slash -> slash.playerId.equals(player.getUUID()));
        SLASHES.add(new Slash(player.getUUID(), player.position(), player.yBodyRot, now));
    }

    public static boolean hides(UUID fragmentId) {
        if (fragmentId == null) {
            return false;
        }
        long now = gameTime();
        for (Hidden hidden : HIDDEN) {
            if (fragmentId.equals(hidden.fragmentId) && now <= hidden.untilTick) {
                return true;
            }
        }
        return false;
    }

    public static void scatter(PeachSnapVisualPacket packet) {
        if (packet == null || packet.fragments().isEmpty() || packet.startGameTime() <= 0L || !sameWorld(packet.dimensionId())) {
            return;
        }
        int lots = Math.min(PeachSnapVisualPacket.LOT_LIMIT, packet.fragments().size());
        Vec3[] tips = new Vec3[lots];
        int copied = PeachZhuozhuoRenderer.copyPeachTips(packet.casterId(), packet.targetId(), tips);
        for (int lot = copied; lot < lots; lot++) {
            tips[lot] = fallbackTip(packet.feet(), packet.bodyYaw(), lot);
        }
        FALLS.add(new Fall(packet.landing(), packet.bodyYaw(), packet.startGameTime(), tips));
        float duration = 0.0F;
        for (int petal = 0; petal < lots * 4; petal++) {
            duration = Math.max(duration, sampleTime(petal, PeachSnapBlossomMesh.SAMPLES - 1));
        }
        long until = packet.startGameTime() + (long) Math.ceil(duration);
        for (int index = 0; index < lots; index++) {
            HIDDEN.add(new Hidden(packet.fragments().get(index), until));
        }
    }

    @SubscribeEvent
    public static void onWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        Level level = level();
        if (level == null || (SLASHES.isEmpty() && FALLS.isEmpty())) {
            return;
        }
        float partial = event.getPartialTick();
        float now = level.getGameTime() + partial;
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        boolean firstPerson = firstPersonOf();
        boolean drewFall = false;
        Iterator<Slash> slashes = SLASHES.iterator();
        while (slashes.hasNext()) {
            Slash slash = slashes.next();
            float age = now - slash.startTick;
            if (age < 0.0F || age > PeachSnapBlossomMesh.silkEnd(PeachSnapBlossomMesh.SEGMENTS - 1) + 1.0F) {
                slashes.remove();
                continue;
            }
            drawSlash(pose, buffers, camera, slash, age, firstPerson);
        }
        Iterator<Fall> falls = FALLS.iterator();
        while (falls.hasNext()) {
            Fall fall = falls.next();
            float age = now - fall.startTick;
            if (age < 0.0F || age > 18.0F) {
                falls.remove();
                continue;
            }
            drawFall(pose, buffers, camera, fall, age);
            drewFall = true;
        }
        HIDDEN.removeIf(hidden -> gameTime() > hidden.untilTick);
        buffers.endBatch(PeachSnapBlossomMaterial.cutout());
        if (drewFall) {
            buffers.endBatch(PeachGatheredPetalsMaterial.cutout());
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        SLASHES.clear();
        FALLS.clear();
        HIDDEN.clear();
    }

    private static void drawSlash(PoseStack pose, MultiBufferSource buffers, Vec3 camera, Slash slash, float age,
                                  boolean firstPerson) {
        boolean close = firstPerson && slash.playerId.equals(cameraPlayer());
        float[] ribbon = close ? PeachSnapBlossomMesh.CLOSE : PeachSnapBlossomMesh.SILK;
        int light = lightAt(slash.feet);
        VertexConsumer consumer = buffers.getBuffer(PeachSnapBlossomMaterial.cutout());
        pose.pushPose();
        pose.translate(slash.feet.x - camera.x, slash.feet.y - camera.y, slash.feet.z - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - slash.yaw));
        pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        for (int segment = 0; segment < PeachSnapBlossomMesh.SEGMENTS; segment++) {
            if (age < PeachSnapBlossomMesh.silkStart(segment) || age >= PeachSnapBlossomMesh.silkEnd(segment)) {
                continue;
            }
            drawPixelQuad(pose, consumer, ribbon, segment * 20, light);
        }
        for (int spark = 0; spark < 9; spark++) {
            int base = spark * 10;
            float appear = PeachSnapBlossomMesh.GLINT[base];
            float drift = PeachSnapBlossomMesh.GLINT[base + 1];
            float vanish = PeachSnapBlossomMesh.GLINT[base + 2];
            if (age < appear || age >= vanish || drift <= appear) {
                continue;
            }
            float amount = Mth.clamp((age - appear) / (drift - appear), 0.0F, 1.0F);
            float x = Mth.lerp(amount, PeachSnapBlossomMesh.GLINT[base + 3], PeachSnapBlossomMesh.GLINT[base + 6]);
            float y = Mth.lerp(amount, PeachSnapBlossomMesh.GLINT[base + 4], PeachSnapBlossomMesh.GLINT[base + 7]);
            float z = Mth.lerp(amount, PeachSnapBlossomMesh.GLINT[base + 5], PeachSnapBlossomMesh.GLINT[base + 8]);
            pose.pushPose();
            pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(27.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(-PeachSnapBlossomMesh.GLINT[base + 9]));
            float[] quad = spark == 0 ? PeachSnapBlossomMesh.HIT : PeachSnapBlossomMesh.THREAD;
            drawPixelQuad(pose, consumer, shifted(quad, spark == 0 ? 0.0F : ((spark - 1) % 3) * 8.0F), 0, light);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void drawFall(PoseStack pose, MultiBufferSource buffers, Vec3 camera, Fall fall, float age) {
        PeachGatheredPetalsMesh mesh = PeachGatheredPetalsMesh.current();
        if (mesh == null) {
            return;
        }
        VertexConsumer consumer = buffers.getBuffer(PeachGatheredPetalsMaterial.cutout());
        for (int lot = 0; lot < fall.tips.length; lot++) {
            Vec3 tip = fall.tips[lot];
            if (tip == null) {
                continue;
            }
            for (int piece = 0; piece < 4; piece++) {
                int petal = lot * 4 + piece;
                float duration = sampleTime(petal, PeachSnapBlossomMesh.SAMPLES - 1);
                if (duration <= 0.0F || age > duration) {
                    continue;
                }
                float[] local = sample(petal, age);
                float progress = Mth.clamp(age / duration, 0.0F, 1.0F);
                Vec3 shaped = tip.add(rotate(fall.yaw, local[0] / 16.0F, local[1] / 16.0F, local[2] / 16.0F));
                float[] end = sample(petal, duration);
                Vec3 naturalEnd = tip.add(rotate(fall.yaw, end[0] / 16.0F, end[1] / 16.0F, end[2] / 16.0F));
                Vec3 desired = fall.landing.add(rotate(fall.yaw, spreadX(petal) / 16.0F, 0.02F, spreadZ(petal) / 16.0F));
                Vec3 point = shaped.add(desired.subtract(naturalEnd).scale(progress * progress));
                Variant variant = mesh.variant(PeachGatheredPetalsMotion.variant(lot, piece));
                if (variant == null) {
                    continue;
                }
                drawPetal(pose, consumer, camera, point, piece, age, lightAt(point), variant);
            }
        }
    }

    private static void drawPetal(PoseStack pose, VertexConsumer consumer, Vec3 camera, Vec3 point, int piece,
                                  float age, int light, Variant variant) {
        pose.pushPose();
        pose.translate(point.x - camera.x, point.y - camera.y, point.z - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(piece * 47.0F + age * 24.0F));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(Mth.clamp(age / 12.0F, 0.0F, 1.0F), -55.0F, 0.0F)));
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        for (Quad quad : variant.quads()) {
            for (int corner = 0; corner < 4; corner++) {
                int base = corner * 5;
                consumer.vertex(matrix, quad.corners()[base], quad.corners()[base + 1], quad.corners()[base + 2])
                        .color(255, 255, 255, 255)
                        .uv(quad.corners()[base + 3] / 96.0F, quad.corners()[base + 4] / 32.0F)
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light)
                        .normal(normal, quad.normal()[0], quad.normal()[1], quad.normal()[2])
                        .endVertex();
            }
        }
        pose.popPose();
    }

    private static void drawPixelQuad(PoseStack pose, VertexConsumer consumer, float[] data, int offset, int light) {
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        float[] normal = faceNormal(data, offset);
        for (int corner = 0; corner < 4; corner++) {
            int base = offset + corner * 5;
            consumer.vertex(matrix, data[base], data[base + 1], data[base + 2])
                    .color(255, 255, 255, 255)
                    .uv(data[base + 3] / 64.0F, data[base + 4] / 24.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light)
                    .normal(normalMatrix, normal[0], normal[1], normal[2])
                    .endVertex();
        }
    }

    private static float[] shifted(float[] quad, float uShift) {
        if (uShift == 0.0F) {
            return quad;
        }
        float[] copy = quad.clone();
        for (int corner = 0; corner < 4; corner++) {
            copy[corner * 5 + 3] += uShift;
        }
        return copy;
    }

    private static float[] faceNormal(float[] data, int offset) {
        float edgeX = data[offset + 5] - data[offset];
        float edgeY = data[offset + 6] - data[offset + 1];
        float edgeZ = data[offset + 7] - data[offset + 2];
        float otherX = data[offset + 10] - data[offset];
        float otherY = data[offset + 11] - data[offset + 1];
        float otherZ = data[offset + 12] - data[offset + 2];
        float x = edgeY * otherZ - edgeZ * otherY;
        float y = edgeZ * otherX - edgeX * otherZ;
        float z = edgeX * otherY - edgeY * otherX;
        float length = Mth.sqrt(x * x + y * y + z * z);
        if (length < 1.0E-4F) {
            return new float[] {0.0F, 1.0F, 0.0F};
        }
        return new float[] {x / length, y / length, z / length};
    }

    private static float[] sample(int petal, float age) {
        int samples = PeachSnapBlossomMesh.SAMPLES;
        float start = sampleTime(petal, 0);
        if (age <= start) {
            return samplePoint(petal, 0);
        }
        for (int index = 0; index < samples - 1; index++) {
            float left = sampleTime(petal, index);
            float right = sampleTime(petal, index + 1);
            if (age <= right) {
                float amount = right <= left ? 1.0F : (age - left) / (right - left);
                float[] from = samplePoint(petal, index);
                float[] to = samplePoint(petal, index + 1);
                return new float[] {
                        Mth.lerp(amount, from[0], to[0]),
                        Mth.lerp(amount, from[1], to[1]),
                        Mth.lerp(amount, from[2], to[2])
                };
            }
        }
        return samplePoint(petal, samples - 1);
    }

    private static float sampleTime(int petal, int sample) {
        return PeachSnapBlossomMesh.PETAL[(petal * PeachSnapBlossomMesh.SAMPLES + sample) * 4];
    }

    private static float[] samplePoint(int petal, int sample) {
        int base = (petal * PeachSnapBlossomMesh.SAMPLES + sample) * 4;
        return new float[] {
                PeachSnapBlossomMesh.PETAL[base + 1],
                PeachSnapBlossomMesh.PETAL[base + 2],
                PeachSnapBlossomMesh.PETAL[base + 3]
        };
    }

    private static float spreadX(int petal) {
        return PeachSnapBlossomMesh.PETAL[(petal * PeachSnapBlossomMesh.SAMPLES + 4) * 4 + 1] - mean(petal, 1);
    }

    private static float spreadZ(int petal) {
        return PeachSnapBlossomMesh.PETAL[(petal * PeachSnapBlossomMesh.SAMPLES + 4) * 4 + 3] - mean(petal, 3);
    }

    private static float mean(int petal, int component) {
        int branch = petal / 4;
        float total = 0.0F;
        for (int piece = 0; piece < 4; piece++) {
            int base = ((branch * 4 + piece) * PeachSnapBlossomMesh.SAMPLES + 4) * 4;
            total += PeachSnapBlossomMesh.PETAL[base + component];
        }
        return total / 4.0F;
    }

    private static Vec3 rotate(float yaw, double x, double y, double z) {
        float angle = (180.0F - yaw) * Mth.DEG_TO_RAD;
        float cosine = Mth.cos(angle);
        float sine = Mth.sin(angle);
        return new Vec3(-(x * cosine + z * sine), y, -x * sine + z * cosine);
    }

    private static Vec3 fallbackTip(Vec3 feet, float yaw, int lot) {
        float x = lot == 0 ? PeachSnapBlossomMesh.TIP_A_X : PeachSnapBlossomMesh.TIP_B_X;
        float y = lot == 0 ? PeachSnapBlossomMesh.TIP_A_Y : PeachSnapBlossomMesh.TIP_B_Y;
        float z = lot == 0 ? PeachSnapBlossomMesh.TIP_A_Z : PeachSnapBlossomMesh.TIP_B_Z;
        return feet.add(rotate(yaw, x / 16.0F, y / 16.0F, z / 16.0F));
    }

    private static int lightAt(Vec3 point) {
        Level level = level();
        if (level == null || point == null) {
            return 15728880;
        }
        return LevelRenderer.getLightColor(level, BlockPos.containing(point));
    }

    private static boolean firstPersonOf() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.options.getCameraType().isFirstPerson();
    }

    private static UUID cameraPlayer() {
        Entity camera = Minecraft.getInstance().getCameraEntity();
        return camera == null ? null : camera.getUUID();
    }

    private static boolean sameWorld(String dimensionId) {
        Level level = level();
        return level != null && dimensionId != null && dimensionId.equals(level.dimension().location().toString());
    }

    private static Level level() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft == null ? null : minecraft.level;
    }

    private static long gameTime() {
        Level level = level();
        return level == null ? 0L : level.getGameTime();
    }

    private static final class Slash {
        private final UUID playerId;
        private final Vec3 feet;
        private final float yaw;
        private final long startTick;

        private Slash(UUID playerId, Vec3 feet, float yaw, long startTick) {
            this.playerId = playerId;
            this.feet = feet;
            this.yaw = yaw;
            this.startTick = startTick;
        }
    }

    private static final class Fall {
        private final Vec3 landing;
        private final float yaw;
        private final long startTick;
        private final Vec3[] tips;

        private Fall(Vec3 landing, float yaw, long startTick, Vec3[] tips) {
            this.landing = landing;
            this.yaw = yaw;
            this.startTick = startTick;
            this.tips = tips;
        }
    }

    private static final class Hidden {
        private final UUID fragmentId;
        private final long untilTick;

        private Hidden(UUID fragmentId, long untilTick) {
            this.fragmentId = fragmentId;
            this.untilTick = untilTick;
        }
    }
}
