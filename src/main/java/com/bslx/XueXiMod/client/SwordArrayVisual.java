package com.bslx.XueXiMod.client;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.sword.SwordEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 列剑确认版的客户端补偿与一次性反馈。
 * 只在同一把客户端剑从插地、在飞或悬停跨入停驻时启动一次。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class SwordArrayVisual {
    static final ResourceLocation SHEET = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/sword_array_lift_seat_v1.png");
    static final int COLUMNS = 6;
    static final int CELL = 24;
    static final int LIVE_CELLS = 5;
    static final int LIFT_ROW = SwordArrayMath.LIFT_ROW;
    static final int SEAT_ROW = SwordArrayMath.SEAT_ROW;
    static final int[] ROW_CELL_MILLIS = SwordArrayMath.ROW_CELL_MILLIS;
    static final int RISE_MILLIS = SwordArrayMath.RISE_MILLIS;
    static final int LIFT_DELAY_MILLIS = SwordArrayMath.LIFT_DELAY_MILLIS;
    private static final float UNIT_PER_TEXEL = 0.70F;
    private static final float MODEL_UNIT = 1.0F / 16.0F;

    private static final Map<CueKey, Cue> CUES = new HashMap<>();

    private SwordArrayVisual() {
    }

    /** 用客户端插值基点抵消已同步的两格升高。悬停和迟见剑不补偿。 */
    public static double renderedLift(SwordEntity sword, float partialTick) {
        Cue cue = cueOf(sword);
        if (cue == null || !cue.rising || cue.startedMillis < 0L) {
            return 0.0D;
        }
        double renderedY = Mth.lerp(partialTick, sword.yo, sword.getY());
        float progress = (nowMillis() - cue.startedMillis) / (float) RISE_MILLIS;
        return displayedY(cue, renderedY, progress) - renderedY;
    }

    /** 原剑姿态和短闪共用这一次变换。短闪随后只绕世界 Y 朝向观察者。 */
    public static void render(SwordEntity sword, float partialTick, PoseStack pose,
                              MultiBufferSource buffer, int packedLight, ItemRenderer itemRenderer) {
        Cue cue = observe(sword);
        ItemStack shown = sword.swordItem();
        pose.pushPose();
        pose.translate(0.0D, renderedLift(sword, partialTick), 0.0D);
        orientSword(sword, pose, partialTick, shown);
        itemRenderer.renderStatic(shown, ItemDisplayContext.FIXED, packedLight,
                OverlayTexture.NO_OVERLAY, pose, buffer, sword.level(), sword.getId());
        if (buffer instanceof MultiBufferSource.BufferSource buffers && cue != null) {
            paintCue(sword, cue, partialTick, pose, buffers);
        }
        pose.popPose();
    }

    static float[] transformedGuard(ItemTransform transform) {
        if (transform == null || transform == ItemTransform.NO_TRANSFORM) {
            return SwordArrayMath.transformedGuard(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F);
        }
        return SwordArrayMath.transformedGuard(
                transform.rotation.x(), transform.rotation.y(), transform.rotation.z(),
                transform.translation.x(), transform.translation.y(), transform.translation.z(),
                transform.scale.x(), transform.scale.y(), transform.scale.z(),
                transform.rightRotation.x(), transform.rightRotation.y(), transform.rightRotation.z());
    }

    static ItemTransform fixedTransform(ItemStack stack) {
        Minecraft minecraft = Minecraft.getInstance();
        ItemRenderer renderer = minecraft.getItemRenderer();
        if (stack == null || stack.isEmpty() || renderer == null) {
            return ItemTransform.NO_TRANSFORM;
        }
        BakedModel model = renderer.getModel(stack, minecraft.level, null, 0);
        if (model == null || model.getTransforms() == null) {
            return ItemTransform.NO_TRANSFORM;
        }
        ItemTransform transform = model.getTransforms().getTransform(ItemDisplayContext.FIXED);
        return transform == null ? ItemTransform.NO_TRANSFORM : transform;
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel() != null && event.getLevel().isClientSide() && event.getEntity() instanceof SwordEntity sword) {
            forget(sword);
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CUES.clear();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() == null || !event.getLevel().isClientSide()) {
            return;
        }
        CUES.keySet().removeIf(key -> key.level == event.getLevel());
    }

    private static Cue observe(SwordEntity sword) {
        if (sword == null || sword.level() == null || !sword.level().isClientSide()) {
            return null;
        }
        prune(sword.level());
        int state = sword.syncedState();
        CueKey key = new CueKey(sword.level(), sword.getUUID());
        Cue cue = CUES.get(key);
        if (state != SwordEntity.ARRAY_HOLD) {
            if (!selectable(state)) {
                CUES.remove(key);
                return null;
            }
            if (cue == null || cue.startedMillis >= 0L) {
                cue = new Cue();
                CUES.put(key, cue);
            }
            cue.priorState = state;
            cue.trusted = true;
            cue.anchorY = sword.getY();
            return null;
        }
        if (cue == null || !cue.trusted || !selectable(cue.priorState)) {
            return null;
        }
        if (cue.startedMillis < 0L) {
            boolean sameFrame = sword.hasClientArrayAnchor() && sword.clientArrayFromState() != SwordEntity.ARRAY_HOLD && selectable(sword.clientArrayFromState());
            int fromState = sameFrame ? sword.clientArrayFromState() : cue.priorState;
            double sourceY = sameFrame ? sword.clientArrayFromY() : cue.anchorY;
            if (!begin(cue, fromState, sourceY, sword.getY(), nowMillis())) {
                CUES.remove(key);
                return null;
            }
        }
        return cue;
    }


    static boolean begin(Cue cue, int fromState, double sourceY, double targetY, long now) {
        SwordArrayMath.Cue math = mathCue(cue);
        boolean started = SwordArrayMath.begin(math, fromState, sourceY, targetY, now);
        copyCue(math, cue);
        return started;
    }

    static double displayedY(Cue cue, double interpolatedY, float progress) {
        return SwordArrayMath.displayedY(mathCue(cue), interpolatedY, progress);
    }

    static int inkRow(Cue cue, long age) {
        return SwordArrayMath.inkRow(mathCue(cue), age);
    }

    private static SwordArrayMath.Cue mathCue(Cue cue) {
        SwordArrayMath.Cue math = new SwordArrayMath.Cue();
        if (cue != null) {
            math.rising = cue.rising;
            math.startedMillis = cue.startedMillis;
            math.sourceY = cue.sourceY;
            math.targetY = cue.targetY;
        }
        return math;
    }

    private static void copyCue(SwordArrayMath.Cue math, Cue cue) {
        if (cue == null || math == null) {
            return;
        }
        cue.rising = math.rising;
        cue.startedMillis = math.startedMillis;
        cue.sourceY = math.sourceY;
        cue.targetY = math.targetY;
    }
    private static void paintCue(
            SwordEntity sword,
            Cue cue,
            float partialTick,
            PoseStack pose,
            MultiBufferSource.BufferSource buffers) {
        if (cue.startedMillis < 0L) {
            return;
        }
        long age = nowMillis() - cue.startedMillis;
        int row;
        long rowAge;
        if (!cue.rising) {
            row = SEAT_ROW;
            rowAge = age;
        } else if (age < LIFT_DELAY_MILLIS) {
            row = LIFT_ROW;
            rowAge = age;
        } else {
            row = SEAT_ROW;
            rowAge = age - LIFT_DELAY_MILLIS;
        }
        int cellMillis = ROW_CELL_MILLIS[row];
        if (rowAge < 0L || rowAge >= (long) LIVE_CELLS * cellMillis) {
            return;
        }
        int cell = (int) (rowAge / cellMillis);
        float[] guard = transformedGuard(fixedTransform(sword.swordItem()));
        pose.pushPose();
        pose.translate(guard[0], guard[1], guard[2]);
        undoSwordOrientation(sword, pose, partialTick, sword.swordItem());
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - Minecraft.getInstance().gameRenderer.getMainCamera().getYRot()));
        VertexConsumer consumer = buffers.getBuffer(WorldFxMaterial.emissive(SHEET));
        drawCell(pose, consumer, row, cell);
        buffers.endBatch(WorldFxMaterial.emissive(SHEET));
        pose.popPose();
    }

    private static void orientSword(SwordEntity sword, PoseStack pose, float partialTick, ItemStack shown) {
        if (sword.uprightFace()) {
            Vec3 cameraPosition = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            CameraFacingClient.orientUprightCameraYaw(
                    pose, sword.uprightFacingEffect(), cameraPosition, sword.getX(), sword.getZ());
        } else {
            float yaw = Mth.rotLerp(partialTick, sword.yRotO, sword.getYRot());
            float pitch = Mth.lerp(partialTick, sword.xRotO, sword.getXRot());
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            pose.mulPose(Axis.XP.rotationDegrees(pitch + 90.0F));
            pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        }
        if (usesDiagonalSprite(shown)) {
            pose.mulPose(Axis.ZP.rotationDegrees(-45.0F));
        }
    }

    private static void undoSwordOrientation(SwordEntity sword, PoseStack pose, float partialTick, ItemStack shown) {
        if (usesDiagonalSprite(shown)) {
            pose.mulPose(Axis.ZP.rotationDegrees(45.0F));
        }
        if (sword.uprightFace()) {
            Vec3 cameraPosition = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            double deltaX = cameraPosition.x - sword.getX();
            double deltaZ = cameraPosition.z - sword.getZ();
            float faceYaw = (float) (Mth.atan2(deltaZ, deltaX) * (180.0D / Math.PI)) - 90.0F;
            pose.mulPose(Axis.YP.rotationDegrees(faceYaw - 180.0F));
            return;
        }
        float yaw = Mth.rotLerp(partialTick, sword.yRotO, sword.getYRot());
        float pitch = Mth.lerp(partialTick, sword.xRotO, sword.getXRot());
        pose.mulPose(Axis.YP.rotationDegrees(-180.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-(pitch + 90.0F)));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
    }


    private static boolean usesDiagonalSprite(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        var item = stack.getItem();
        return item instanceof SwordItem || item instanceof DiggerItem || item instanceof TridentItem;
    }

    private static void drawCell(PoseStack pose, VertexConsumer consumer, int row, int cell) {
        float half = CELL * UNIT_PER_TEXEL * MODEL_UNIT * 0.5F;
        float uLeft = cell / (float) COLUMNS;
        float uRight = (cell + 1) / (float) COLUMNS;
        float vTop = row / 2.0F;
        float vBottom = (row + 1) / 2.0F;
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        face(consumer, matrix, normal, -half, -half, half, half, uLeft, uRight, vTop, vBottom, 0.0F, 0.0F, 1.0F);
        face(consumer, matrix, normal, half, -half, -half, half, uRight, uLeft, vTop, vBottom, 0.0F, 0.0F, -1.0F);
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
            float vTop,
            float vBottom,
            float normalX,
            float normalY,
            float normalZ) {
        corner(consumer, matrix, normal, left, bottom, uLeft, vBottom, normalX, normalY, normalZ);
        corner(consumer, matrix, normal, right, bottom, uRight, vBottom, normalX, normalY, normalZ);
        corner(consumer, matrix, normal, right, top, uRight, vTop, normalX, normalY, normalZ);
        corner(consumer, matrix, normal, left, top, uLeft, vTop, normalX, normalY, normalZ);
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
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(normal, normalX, normalY, normalZ)
                .endVertex();
    }

    private static void prune(net.minecraft.world.level.Level level) {
        if (!(level instanceof ClientLevel client)) {
            return;
        }
        java.util.Set<java.util.UUID> present = new java.util.HashSet<>();
        for (var entity : client.entitiesForRendering()) {
            if (entity instanceof SwordEntity sword && sword.isAlive() && !sword.isRemoved()) {
                present.add(sword.getUUID());
            }
        }
        CUES.keySet().removeIf(key -> key.level == level && !present.contains(key.swordId));
    }

    private static void forget(SwordEntity sword) {
        CUES.remove(new CueKey(sword.level(), sword.getUUID()));
        sword.clearClientArrayAnchor();
    }

    private static boolean selectable(int state) {
        return state == SwordEntity.PLANTED || state == SwordEntity.HOVER || state == SwordEntity.FLY;
    }

    private static Cue cueOf(SwordEntity sword) {
        if (sword == null || sword.level() == null) {
            return null;
        }
        return CUES.get(new CueKey(sword.level(), sword.getUUID()));
    }

    private static long nowMillis() {
        return System.nanoTime() / 1_000_000L;
    }

    private record CueKey(net.minecraft.world.level.Level level, java.util.UUID swordId) {
    }

    static final class Cue {
        int priorState = -1;
        boolean trusted;
        boolean rising;
        long startedMillis = -1L;
        double anchorY;
        double sourceY;
        double targetY;
    }
}
