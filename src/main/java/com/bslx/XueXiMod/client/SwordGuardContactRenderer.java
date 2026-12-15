package com.bslx.XueXiMod.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.animation.runtime.ActionSampleContext;
import com.bslx.XueXiMod.client.action.ActionRenderQueries;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseBinding;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseSolver;
import com.bslx.XueXiMod.network.SwordGuardContactBridge;
import com.bslx.XueXiMod.network.SwordGuardContactPacket;
import com.bslx.XueXiMod.shu.technique.effects.SwordGuardEffect;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 确认版刃闪。只跟成功弹反的时刻亮一次，挂在当前右手掌的刃缘，不形成护罩。
 * 横架动作没绑上时这一闪也不画，避免它飘在别的术式上。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class SwordGuardContactRenderer {
    private static final ResourceLocation CONTACT_SHEET = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/sword_guard_contact_v1.png");
    private static final int SHEET_WIDTH = 144;
    private static final int SHEET_HEIGHT = 20;
    private static final int CELL_WIDTH = 24;
    private static final int CELL_HEIGHT = 20;
    /** 第 1 格和第 6 格是透明编辑余量，事件从第 2 格开始。 */
    private static final int FIRST_LIVE_CELL = 1;
    private static final int LAST_LIVE_CELL = 4;
    private static final long[] CELL_MILLIS = {20L, 40L, 40L, 20L};
    private static final long FLASH_MILLIS = 120L;
    private static final float UNIT_PER_TEXEL = 0.35F;
    private static final float MODEL_UNIT = 1.0F / 16.0F;
    private static final float PIVOT_X = 11.5F;
    private static final float PIVOT_Y = 10.5F;
    private static final float[] CONTACT_IN_PALM = {-1.50260191F, 9.91717261F, -0.425F};
    private static final float BLADE_CLEARANCE = 0.0525F;
    private static final float SHEET_ROLL_DEGREES = 78.0F;
    private static final float BODY_FOOT_LIFT = 1.501F;

    private static final Map<UUID, Long> CONTACTS = new HashMap<>();

    private SwordGuardContactRenderer() {
    }

    public static void bind() {
        SwordGuardContactBridge.bind(SwordGuardContactRenderer::accept);
    }

    public static void accept(SwordGuardContactPacket packet) {
        if (packet == null || packet.casterId() == null) {
            return;
        }
        CONTACTS.put(packet.casterId(), System.currentTimeMillis());
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || CONTACTS.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            CONTACTS.clear();
            return;
        }
        long nowMillis = System.currentTimeMillis();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        RenderType sheetType = WorldFxMaterial.emissive(CONTACT_SHEET);
        boolean drew = false;
        Iterator<Map.Entry<UUID, Long>> contacts = CONTACTS.entrySet().iterator();
        while (contacts.hasNext()) {
            Map.Entry<UUID, Long> contact = contacts.next();
            long ageMillis = nowMillis - contact.getValue();
            if (ageMillis < 0L || ageMillis >= FLASH_MILLIS) {
                contacts.remove();
                continue;
            }
            Player player = level.getPlayerByUUID(contact.getKey());
            if (player == null || !player.isAlive()) {
                contacts.remove();
                continue;
            }
            if (paint(player, event.getPartialTick(), ageMillis, pose, buffers.getBuffer(sheetType), camera)) {
                drew = true;
            }
        }
        if (drew) {
            buffers.endBatch(sheetType);
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CONTACTS.clear();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() != null && event.getLevel().isClientSide()) {
            CONTACTS.clear();
        }
    }

    private static boolean paint(
            Player player,
            float partialTick,
            long ageMillis,
            PoseStack pose,
            VertexConsumer consumer,
            Vec3 camera) {
        ActionSampleContext sample = ActionRenderQueries.inspect(player, partialTick);
        if (sample == null || !sample.active() || !SwordGuardEffect.CROSS_GUARD_ID.equals(sample.visualActionId())) {
            return false;
        }
        SkeletalPoseBinding binding = SkeletalPoseLibrary.binding(SwordGuardEffect.CROSS_GUARD_ID);
        if (binding == null) {
            return false;
        }
        SkeletalPoseSolver.SolvedBone palm = SkeletalPoseSolver.solve(binding, "SwordHand", sample.elapsedSeconds());
        float[] contact = SkeletalPoseSolver.palmPoint(palm, CONTACT_IN_PALM[0], CONTACT_IN_PALM[1], CONTACT_IN_PALM[2]);
        int cell = cellOf(ageMillis);
        float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        double anchorX = Mth.lerp(partialTick, player.xo, player.getX());
        double anchorY = Mth.lerp(partialTick, player.yo, player.getY());
        double anchorZ = Mth.lerp(partialTick, player.zo, player.getZ());
        pose.pushPose();
        pose.translate(anchorX - camera.x, anchorY - camera.y, anchorZ - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -BODY_FOOT_LIFT, 0.0F);
        pose.translate(contact[0] * MODEL_UNIT, contact[1] * MODEL_UNIT, contact[2] * MODEL_UNIT);
        pose.mulPose(palmRotation(palm));
        pose.translate(0.0F, 0.0F, -BLADE_CLEARANCE * MODEL_UNIT);
        pose.mulPose(Axis.ZP.rotationDegrees(SHEET_ROLL_DEGREES));
        drawCell(pose, consumer, cell);
        pose.popPose();
        return true;
    }

    private static int cellOf(long ageMillis) {
        long elapsed = 0L;
        for (int cellSlot = 0; cellSlot < CELL_MILLIS.length; cellSlot++) {
            elapsed += CELL_MILLIS[cellSlot];
            if (ageMillis < elapsed) {
                return FIRST_LIVE_CELL + cellSlot;
            }
        }
        return LAST_LIVE_CELL;
    }

    private static org.joml.Quaternionf palmRotation(SkeletalPoseSolver.SolvedBone palm) {
        org.joml.Quaternionf blockbench = palm.rotation();
        return new org.joml.Quaternionf(blockbench.x(), -blockbench.y(), blockbench.z(), blockbench.w());
    }

    private static void drawCell(PoseStack pose, VertexConsumer consumer, int cell) {
        float halfWidth = CELL_WIDTH * UNIT_PER_TEXEL * MODEL_UNIT * 0.5F;
        float halfHeight = CELL_HEIGHT * UNIT_PER_TEXEL * MODEL_UNIT * 0.5F;
        float pivotShiftX = (PIVOT_X - CELL_WIDTH * 0.5F) * UNIT_PER_TEXEL * MODEL_UNIT;
        float pivotShiftY = (CELL_HEIGHT * 0.5F - PIVOT_Y) * UNIT_PER_TEXEL * MODEL_UNIT;
        float left = -halfWidth - pivotShiftX;
        float right = halfWidth - pivotShiftX;
        float bottom = -halfHeight + pivotShiftY;
        float top = halfHeight + pivotShiftY;
        float uLeft = cell * CELL_WIDTH / (float) SHEET_WIDTH;
        float uRight = (cell + 1) * CELL_WIDTH / (float) SHEET_WIDTH;
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        face(consumer, matrix, normal, left, bottom, right, top, uLeft, uRight, 0.0F, 0.0F, -1.0F);
        face(consumer, matrix, normal, right, bottom, left, top, uRight, uLeft, 0.0F, 0.0F, 1.0F);
    }

    private static void face(
            VertexConsumer consumer,
            Matrix4f matrix,
            Matrix3f normal,
            float left,
            float bottom,
            float right,
            float top,
            float uLeft,
            float uRight,
            float normalX,
            float normalY,
            float normalZ) {
        corner(consumer, matrix, normal, left, bottom, uLeft, 1.0F, normalX, normalY, normalZ);
        corner(consumer, matrix, normal, right, bottom, uRight, 1.0F, normalX, normalY, normalZ);
        corner(consumer, matrix, normal, right, top, uRight, 0.0F, normalX, normalY, normalZ);
        corner(consumer, matrix, normal, left, top, uLeft, 0.0F, normalX, normalY, normalZ);
    }

    private static void corner(
            VertexConsumer consumer,
            Matrix4f matrix,
            Matrix3f normal,
            float cornerX,
            float cornerY,
            float textureU,
            float textureV,
            float normalX,
            float normalY,
            float normalZ) {
        consumer.vertex(matrix, cornerX, cornerY, 0.0F)
                .color(255, 255, 255, 255)
                .uv(textureU, textureV)
                .overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(normal, normalX, normalY, normalZ)
                .endVertex();
    }
}
