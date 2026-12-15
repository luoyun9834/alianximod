package com.bslx.XueXiMod.client.action.sequential;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;
import com.bslx.XueXiMod.client.WorldFxMaterial;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutMatrices;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutScope;
import com.bslx.XueXiMod.network.SequentialAmplifyVisualBridge;
import com.bslx.XueXiMod.network.SequentialAmplifyVisualPacket;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 递势 v1r1 的铜金短光。只贴实际出手手的皮肤末端，不改武器、不替换原光。
 * L1–L4 峰值 100ms、余光 50ms；L0、取消和未发布不进入这里。
 */
public final class SequentialAmplifyGrip {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/effect/sequential_amplify/grip_r1.png");
    private static final float BLOCK = 0.0625F;
    private static final float PAD = 0.035F;
    private static final float PEAK_TICKS = 2.0F;
    private static final float TAIL_TICKS = 1.0F;
    private static final ConcurrentHashMap<UUID, Flash> FLASHES = new ConcurrentHashMap<>();
    private static final ThreadLocal<Float> HAND_PARTIAL = new ThreadLocal<>();
    private static final ThreadLocal<Float> BODY_PARTIAL = new ThreadLocal<>();
    private static int drawnEntityId = Integer.MIN_VALUE;
    private static int drawnHand = Integer.MIN_VALUE;
    private static long drawnFrame = Long.MIN_VALUE;

    private SequentialAmplifyGrip() {
    }

    public static void bind() {
        SequentialAmplifyVisualBridge.bind(SequentialAmplifyGrip::accept);
    }

    public static void beginHandPass(float partialTick) {
        HAND_PARTIAL.set(Float.isFinite(partialTick) ? partialTick : 0.0F);
    }

    public static void noteBodyPartial(float partialTick) {
        BODY_PARTIAL.set(Float.isFinite(partialTick) ? partialTick : 0.0F);
    }

    public static Float bodyPartial() {
        return BODY_PARTIAL.get();
    }

    public static void drawFirstPerson(Player player, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                                       int packedLight, boolean mainHandLeft) {
        if (!canDraw(player, poseStack, buffer)) {
            return;
        }
        Flash flash = FLASHES.get(player.getUUID());
        if (flash == null || flash.mainHandLeft != mainHandLeft) {
            return;
        }
        int row = row(flash, partialTick);
        if (row < 0) {
            return;
        }
        if (!claimDraw(player, mainHandLeft)) {
            return;
        }
        SpaceCutFrame frame = SpaceCutScope.current();
        if (frame != null && player.getUUID().equals(frame.ownerId())) {
            SpaceCutFrame.SpaceCutBone wrist = flash.mainHandLeft ? frame.forearmLeft() : frame.forearmRight();
            drawOnBone(poseStack, buffer, packedLight, row, wrist, true, mainHandLeft);
            return;
        }
        drawVanillaShell(poseStack, buffer, packedLight, row, mainHandLeft);
    }

    private static void drawThirdPerson(Player player, HumanoidModel<?> model, float partialTick, PoseStack poseStack,
                                        MultiBufferSource buffer, int packedLight) {
        if (!canDraw(player, poseStack, buffer)) {
            return;
        }
        Flash flash = FLASHES.get(player.getUUID());
        if (flash == null) {
            return;
        }
        int row = row(flash, partialTick);
        if (row < 0) {
            return;
        }
        if (!claimDraw(player, flash.mainHandLeft)) {
            return;
        }
        SpaceCutFrame frame = SpaceCutScope.current();
        if (frame != null && player.getUUID().equals(frame.ownerId())) {
            SpaceCutFrame.SpaceCutBone wrist = flash.mainHandLeft ? frame.forearmLeft() : frame.forearmRight();
            drawOnBone(poseStack, buffer, packedLight, row, wrist, false, false);
            return;
        }
        drawVanillaThirdPerson(player, model, poseStack, buffer, packedLight, row, flash.mainHandLeft);
    }

    private static boolean canDraw(Player player, PoseStack poseStack, MultiBufferSource buffer) {
        return player != null && poseStack != null && buffer != null;
    }

    private static boolean claimDraw(Player player, boolean mainHandLeft) {
        long frame = clientTick();
        int hand = mainHandLeft ? 1 : 0;
        if (drawnEntityId == player.getId() && drawnHand == hand && drawnFrame == frame) {
            return false;
        }
        drawnEntityId = player.getId();
        drawnHand = hand;
        drawnFrame = frame;
        return true;
    }

    private static void drawOnBone(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int row,
                                   SpaceCutFrame.SpaceCutBone wrist, boolean cameraSpace, boolean mirrorAcross) {
        if (wrist == null) {
            return;
        }
        poseStack.pushPose();
        try {
            OpenMatrix4f placed = cameraSpace ? SpaceCutMatrices.placeCamera(wrist) : SpaceCutMatrices.placeModel(wrist);
            SpaceCutMatrices.apply(poseStack, placed);
            poseStack.translate(0.0F, 6.0F * BLOCK, 0.0F);
            emitShell(poseStack, buffer, packedLight, row, cameraSpace && mirrorAcross);
        } finally {
            poseStack.popPose();
        }
    }

    public static void drawVanillaFirstPerson(Player player, PoseStack poseStack, MultiBufferSource buffer,
                                              int packedLight, int row, boolean mainHandLeft) {
        int shownRow = row;
        if (shownRow < 0) {
            Flash flash = player == null ? null : FLASHES.get(player.getUUID());
            Float sampled = HAND_PARTIAL.get();
            shownRow = flash == null || flash.mainHandLeft != mainHandLeft
                    ? -1
                    : row(flash, sampled == null ? 0.0F : sampled);
        }
        if (shownRow < 0) {
            return;
        }
        drawVanillaShell(poseStack, buffer, packedLight, shownRow, mainHandLeft);
    }

    private static void drawVanillaShell(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int row,
                                         boolean mirrorAcross) {
        poseStack.pushPose();
        try {
            poseStack.translate(0.0F, 6.0F * BLOCK, 0.0F);
            emitShell(poseStack, buffer, packedLight, row, mirrorAcross);
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawVanillaThirdPerson(Player player, HumanoidModel<?> model, PoseStack poseStack,
                                               MultiBufferSource buffer, int packedLight, int row,
                                               boolean mainHandLeft) {
        if (model == null) {
            return;
        }
        HumanoidArm armSide = mainHandLeft ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
        ModelPart arm = armSide == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
        if (arm == null || !arm.visible) {
            return;
        }
        poseStack.pushPose();
        try {
            arm.translateAndRotate(poseStack);
            poseStack.translate(0.0F, 6.0F * BLOCK, 0.0F);
            emitShell(poseStack, buffer, packedLight, row, mainHandLeft);
        } finally {
            poseStack.popPose();
        }
    }

    private static void emitShell(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int row,
                                  boolean mirrorAcross) {
        float side = mirrorAcross ? -1.0F : 1.0F;
        float minX = (-2.0F - PAD) * side;
        float maxX = (2.0F + PAD) * side;
        if (maxX < minX) {
            float swap = minX;
            minX = maxX;
            maxX = swap;
        }
        float minY = (-3.0F - PAD) * BLOCK;
        float maxY = (3.0F + PAD) * BLOCK;
        float minZ = (-2.0F - PAD) * BLOCK;
        float maxZ = (2.0F + PAD) * BLOCK;
        minX *= BLOCK;
        maxX *= BLOCK;
        float v0 = row / 9.0F;
        float v1 = (row + 1) / 9.0F;
        VertexConsumer consumer = buffer.getBuffer(WorldFxMaterial.emissive(TEXTURE));
        face(poseStack, consumer, packedLight, maxX, minY, minZ, maxX, maxY, maxZ, 0.0F, v0, 1.0F / 6.0F, v1, 1.0F, 0.0F, 0.0F);
        face(poseStack, consumer, packedLight, minX, minY, maxZ, maxX, maxY, maxZ, 1.0F / 6.0F, v0, 2.0F / 6.0F, v1, 0.0F, 0.0F, 1.0F);
        face(poseStack, consumer, packedLight, minX, minY, minZ, minX, maxY, maxZ, 2.0F / 6.0F, v0, 3.0F / 6.0F, v1, -1.0F, 0.0F, 0.0F);
        face(poseStack, consumer, packedLight, minX, minY, minZ, maxX, maxY, minZ, 3.0F / 6.0F, v0, 4.0F / 6.0F, v1, 0.0F, 0.0F, -1.0F);
        face(poseStack, consumer, packedLight, minX, maxY, minZ, maxX, maxY, maxZ, 4.0F / 6.0F, v0, 5.0F / 6.0F, v1, 0.0F, 1.0F, 0.0F);
        face(poseStack, consumer, packedLight, minX, minY, minZ, maxX, minY, maxZ, 5.0F / 6.0F, v0, 1.0F, v1, 0.0F, -1.0F, 0.0F);
    }

    private static void face(PoseStack poseStack, VertexConsumer consumer, int packedLight,
                             float minX, float minY, float minZ, float maxX, float maxY, float maxZ,
                             float u0, float v0, float u1, float v1,
                             float normalX, float normalY, float normalZ) {
        var pose = poseStack.last().pose();
        var normal = poseStack.last().normal();
        boolean vertical = normalY != 0.0F;
        consumer.vertex(pose, minX, minY, minZ).color(255, 255, 255, 255).uv(u0, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, normalX, normalY, normalZ).endVertex();
        consumer.vertex(pose, minX, vertical ? minY : maxY, vertical ? maxZ : minZ).color(255, 255, 255, 255).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, normalX, normalY, normalZ).endVertex();
        consumer.vertex(pose, maxX, maxY, maxZ).color(255, 255, 255, 255).uv(u1, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, normalX, normalY, normalZ).endVertex();
        consumer.vertex(pose, maxX, vertical ? maxY : minY, vertical ? minZ : maxZ).color(255, 255, 255, 255).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, normalX, normalY, normalZ).endVertex();
    }

    private static int row(Flash flash, float partialTick) {
        float age = clientTick() - flash.bornTick + (Float.isFinite(partialTick) ? partialTick : 0.0F);
        if (age < 0.0F || age >= PEAK_TICKS + TAIL_TICKS) {
            return -1;
        }
        int level = Mth.clamp(flash.sequence, 1, 4);
        return age < PEAK_TICKS ? level * 2 - 1 : level * 2;
    }

    private static void accept(SequentialAmplifyVisualPacket packet) {
        if (packet == null || packet.sequence() < 1 || packet.sequence() > 4) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !(minecraft.level.getEntity(packet.entityId()) instanceof Player player)) {
            return;
        }
        FLASHES.put(player.getUUID(), new Flash(packet.sequence(), packet.mainHandLeft(), clientTick()));
    }

    private static long clientTick() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? 0L : minecraft.level.getGameTime();
    }

    private record Flash(int sequence, boolean mainHandLeft, long bornTick) {
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
    public static final class Lifecycle {
        private Lifecycle() {
        }

        @SubscribeEvent
        public static void afterPlayer(RenderLivingEvent.Post<?, ?> event) {
            if (!(event.getEntity() instanceof Player player) || Minecraft.getInstance().player == player
                    && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                return;
            }
            if (!(event.getRenderer().getModel() instanceof HumanoidModel<?> model)) {
                return;
            }
            Float sampled = BODY_PARTIAL.get();
            float partialTick = sampled == null ? 0.0F : sampled;
            drawThirdPerson(player, model, partialTick, event.getPoseStack(), event.getMultiBufferSource(),
                    event.getPackedLight());
        }

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            long now = clientTick();
            FLASHES.entrySet().removeIf(entry -> now - entry.getValue().bornTick >= PEAK_TICKS + TAIL_TICKS);
        }

        @SubscribeEvent
        public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() != null) {
                FLASHES.remove(event.getEntity().getUUID());
            }
        }
    }
}
