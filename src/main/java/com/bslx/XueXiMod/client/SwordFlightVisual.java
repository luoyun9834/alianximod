package com.bslx.XueXiMod.client;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Matrix3f;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.effects.SwordFlightEffect;
import com.bslx.XueXiMod.shu.technique.sword.SwordEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderLivingEvent.Post;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 御剑确认版的平置真剑与短风。只画承载这名乘客的那一把剑，不复制物品。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class SwordFlightVisual {
    static final ResourceLocation SHEET = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/effect/sword_flight_air_v1.png");
    private static final float VANILLA_TOP_Z = 8.5F;
    private static final Map<TrailKey, Trail> TRAILS = new HashMap<>();
    private static final RandomSource QUAD_RANDOM = RandomSource.create();

    private SwordFlightVisual() {
    }

    public static boolean rendersMount(SwordEntity sword) {
        return sword != null && sword.flightPresentation() && passengerOf(sword) != null;
    }

    /** 同一份物品模型只绘制一次。短风挂在这套姿态之后。 */
    public static void render(SwordEntity sword, float partialTick, PoseStack pose,
                              MultiBufferSource buffer, int packedLight, ItemRenderer itemRenderer) {
        Player rider = passengerOf(sword);
        ItemStack shown = sword.swordItem();
        float forwardYaw = forwardYaw(sword, rider, partialTick);
        double sole = visibleSole(sword, rider, partialTick);
        float[] support = supportPoint(shown, itemRenderer, forwardYaw);
        pose.pushPose();
        float[] placed = SwordFlightMath.placement(support, sole, renderedY(sword, partialTick));
        pose.translate(placed[0], placed[1], placed[2]);
        apply(pose, SwordFlightMath.flatOrientation(forwardYaw, usesDiagonalSprite(shown)));
        itemRenderer.renderStatic(shown, ItemDisplayContext.FIXED, packedLight,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                pose, buffer, sword.level(), sword.getId());
        if (buffer instanceof MultiBufferSource.BufferSource buffers) {
            paintAir(sword, rider, forwardYaw, partialTick, pose, buffers);
        }
        pose.popPose();
    }

    /** 只压这名乘客这一帧的坐姿。事件结束不保留模型状态。 */
    @SubscribeEvent
    public static void beforePlayerRender(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity().getVehicle() instanceof SwordEntity sword) || !sword.flightPresentation()) {
            return;
        }
        event.getRenderer().getModel().riding = false;
        event.getPoseStack().pushPose();
        event.getPoseStack().translate(0.0D, soleCorrection(event.getEntity()), 0.0D);
    }

    /** 基础站姿写完后，只把这名乘客的两腿收到确认版前后脚。外套复制会跟着这两条腿。 */
    public static void poseLegs(PlayerModel<?> model, Player rider, float partialTick) {
        if (model == null || rider == null || !ridesFlight(rider)) {
            return;
        }
        model.body.xRot = 0.0F;
        model.body.yRot = 0.0F;
        model.body.zRot = 0.0F;
        model.body.y = 0.0F;
        model.body.z = 0.0F;
        SwordEntity sword = (SwordEntity) rider.getVehicle();
        float swordYaw = Mth.rotLerp(partialTick, sword.yRotO, sword.getYRot());
        float bodyYaw = Mth.rotLerp(partialTick, rider.yBodyRotO, rider.yBodyRot);
        float[] rear = SwordFlightMath.footModel(
                swordYaw, bodyYaw, SwordFlightMath.REAR_FOOT_X, SwordFlightMath.REAR_FOOT_Z);
        float[] front = SwordFlightMath.footModel(
                swordYaw, bodyYaw, SwordFlightMath.FRONT_FOOT_X, SwordFlightMath.FRONT_FOOT_Z);
        placeLeg(model.rightLeg, SwordFlightMath.RIGHT_HIP, rear[0], rear[1]);
        placeLeg(model.leftLeg, SwordFlightMath.LEFT_HIP, front[0], front[1]);
    }

    private static void placeLeg(ModelPart leg, float hipX, float contactX, float contactZ) {
        float[] pose = SwordFlightMath.legPose(hipX, contactX, contactZ);
        leg.xRot = pose[0];
        leg.yRot = pose[1];
        leg.zRot = pose[2];
        leg.y = pose[3];
        leg.z = 0.0F;
        leg.x = hipX;
    }

    private static boolean ridesFlight(Player rider) {
        return rider.getVehicle() instanceof SwordEntity sword && sword.flightPresentation();
    }

    @SubscribeEvent
    public static void afterPlayerRender(RenderPlayerEvent.Post event) {
        if (event.getEntity().getVehicle() instanceof SwordEntity sword && sword.flightPresentation()) {
            event.getPoseStack().popPose();
        }
    }

    @SubscribeEvent
    public static void beforeLivingRender(RenderLivingEvent.Pre<?, ?> event) {
        if (event.getEntity().getVehicle() instanceof SwordEntity sword && sword.flightPresentation()) {
            event.getRenderer().getModel().riding = false;
            if (event.getEntity().isFallFlying()) {
                event.getPoseStack().mulPose(Axis.XP.rotationDegrees(standingPitch(event.getEntity())));
            }
        }
    }

    @SubscribeEvent
    public static void afterLivingRender(Post<?, ?> event) {
        if (event.getEntity().getVehicle() instanceof SwordEntity sword
                && sword.flightPresentation()
                && event.getEntity().isFallFlying()) {
            event.getPoseStack().mulPose(Axis.XP.rotationDegrees(-standingPitch(event.getEntity())));
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel() != null && event.getLevel().isClientSide() && event.getEntity() instanceof SwordEntity sword) {
            TRAILS.remove(new TrailKey(event.getLevel(), sword.getUUID()));
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        TRAILS.clear();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() != null && event.getLevel().isClientSide()) {
            TRAILS.keySet().removeIf(key -> key.level == event.getLevel());
        }
    }

    static float[] supportPoint(ItemStack stack, ItemRenderer renderer) {
        return supportPoint(stack, renderer, 0.0F);
    }

    static float[] supportPoint(ItemStack stack, ItemRenderer renderer, float forwardYaw) {
        BakedModel model = bakedModel(stack, renderer);
        float[] geometry = model == null ? null : supportGeometry(model);
        ItemTransform transform = fixedTransform(model);
        if (transform == null) {
            return SwordFlightMath.vanillaSupportPoint(forwardYaw);
        }
        float modelX = geometry == null ? 8.0F : geometry[0];
        float modelY = geometry == null ? 8.0F : geometry[1];
        float modelZ = geometry == null ? VANILLA_TOP_Z : geometry[2];
        return SwordFlightMath.supportPoint(
                transform.rotation.x(), transform.rotation.y(), transform.rotation.z(),
                transform.translation.x(), transform.translation.y(), transform.translation.z(),
                transform.scale.x(), transform.scale.y(), transform.scale.z(),
                transform.rightRotation.x(), transform.rightRotation.y(), transform.rightRotation.z(),
                modelX, modelY, modelZ,
                usesDiagonalSprite(stack),
                forwardYaw);
    }

    private static void paintAir(
            SwordEntity sword,
            Player rider,
            float forwardYaw,
            float partialTick,
            PoseStack pose,
            MultiBufferSource.BufferSource buffers) {
        if (sword.level() == null) {
            return;
        }
        prune(sword.level());
        TrailKey key = new TrailKey(sword.level(), sword.getUUID());
        Trail trail = TRAILS.computeIfAbsent(key, ignored -> new Trail());
        if (!sword.flightSupported() || !sword.isAlive() || rider == null) {
            TRAILS.remove(key);
            return;
        }
        int mode = sword.flightAirMode();
        if (mode != SwordFlightEffect.AIR_LIFT && mode != SwordFlightEffect.AIR_DRIVE) {
            trail.startedMillis = -1L;
            return;
        }
        long now = nowMillis();
        if (trail.mode != mode || trail.startedMillis < 0L) {
            trail.mode = mode;
            trail.startedMillis = now;
        }
        int cell = SwordFlightMath.cell(now - trail.startedMillis);
        if (cell < 0) {
            return;
        }
        float[] socket = SwordFlightMath.socket(mode);
        float[] pivot = SwordFlightMath.pivot(mode);
        float[] placed = SwordFlightMath.horizontal(
                forwardYaw,
                socket[0] * SwordFlightMath.MODEL_UNIT,
                socket[1] * SwordFlightMath.MODEL_UNIT,
                socket[2] * SwordFlightMath.MODEL_UNIT);
        pose.pushPose();
        apply(pose, SwordFlightMath.flatOrientation(forwardYaw, usesDiagonalSprite(sword.swordItem())).invertAffine());
        pose.translate(placed[0], placed[1], placed[2]);
        apply(pose, SwordFlightMath.airFrame(forwardYaw));
        VertexConsumer consumer = buffers.getBuffer(WorldFxMaterial.emissive(SHEET));
        drawCell(pose, consumer, mode, cell, pivot);
        buffers.endBatch(WorldFxMaterial.emissive(SHEET));
        pose.popPose();
    }

    
    private static void apply(PoseStack pose, Matrix4f matrix) {
        PoseStack.Pose current = pose.last();
        current.pose().mul(matrix);
        current.normal().mul(new org.joml.Matrix3f(matrix).normal());
    }

    private static void drawCell(PoseStack pose, VertexConsumer consumer, int row, int cell, float[] pivot) {
        float texel = SwordFlightMath.UNIT_PER_PIXEL * SwordFlightMath.MODEL_UNIT;
        float left = -pivot[0] * texel;
        float right = left + SwordFlightMath.CELL_WIDTH * texel;
        float top = -pivot[1] * texel;
        float bottom = top + SwordFlightMath.CELL_HEIGHT * texel;
        float uLeft = cell / (float) SwordFlightMath.COLUMNS;
        float uRight = (cell + 1) / (float) SwordFlightMath.COLUMNS;
        float vTop = row / (float) SwordFlightMath.ROWS;
        float vBottom = (row + 1) / (float) SwordFlightMath.ROWS;
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        face(consumer, matrix, normal, left, bottom, right, top, uLeft, uRight, vTop, vBottom, 0.0F, 0.0F, 1.0F);
        face(consumer, matrix, normal, right, bottom, left, top, uRight, uLeft, vTop, vBottom, 0.0F, 0.0F, -1.0F);
    }

    private static float standingPitch(net.minecraft.world.entity.LivingEntity rider) {
        float elapsed = rider.getFallFlyingTicks();
        float blend = Mth.clamp(elapsed * elapsed / 100.0F, 0.0F, 1.0F);
        return blend * (-90.0F - rider.getXRot());
    }

    private static void face(
            VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
            float left, float bottom, float right, float top,
            float uLeft, float uRight, float vTop, float vBottom,
            float normalX, float normalY, float normalZ) {
        corner(consumer, matrix, normal, left, bottom, uLeft, vBottom, normalX, normalY, normalZ);
        corner(consumer, matrix, normal, right, bottom, uRight, vBottom, normalX, normalY, normalZ);
        corner(consumer, matrix, normal, right, top, uRight, vTop, normalX, normalY, normalZ);
        corner(consumer, matrix, normal, left, top, uLeft, vTop, normalX, normalY, normalZ);
    }

    private static void corner(
            VertexConsumer consumer, Matrix4f matrix, Matrix3f normal,
            float cornerX, float cornerY, float textureU, float textureV,
            float normalX, float normalY, float normalZ) {
        consumer.vertex(matrix, cornerX, cornerY, 0.0F)
                .color(255, 255, 255, 255)
                .uv(textureU, textureV)
                .overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(normal, normalX, normalY, normalZ)
                .endVertex();
    }

    /** 普通烘焙模型里朝上的最高面。自定义渲染器没有面时返回空。 */
    static float[] supportGeometry(BakedModel model) {
        if (model == null || model.isCustomRenderer()) {
            return null;
        }
        float[] best = null;
        float bestHeight = Float.NEGATIVE_INFINITY;
        QUAD_RANDOM.setSeed(42L);
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            best = higherFace(model.getQuads(null, direction, QUAD_RANDOM), best, bestHeight);
            if (best != null) {
                bestHeight = best[2];
            }
        }
        QUAD_RANDOM.setSeed(42L);
        best = higherFace(model.getQuads(null, null, QUAD_RANDOM), best, bestHeight);
        return best;
    }

    private static float[] higherFace(java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> quads,
                                      float[] current, float currentHeight) {
        float[] best = current;
        float bestHeight = currentHeight;
        if (quads == null) {
            return best;
        }
        for (net.minecraft.client.renderer.block.model.BakedQuad quad : quads) {
            float[] face = SwordFlightMath.faceSample(
                    quad.getVertices(), com.mojang.blaze3d.vertex.DefaultVertexFormat.BLOCK.getIntegerSize());
            if (face != null && face[2] > bestHeight + 0.001F) {
                best = face;
                bestHeight = face[2];
            }
        }
        return best;
    }

    static double visibleSole(SwordEntity sword, Player rider, float partialTick) {
        double entityY = renderedY(sword, partialTick);
        double passengerY = entityY + SwordFlightMath.PASSENGER_OFFSET;
        if (rider != null) {
            passengerY += rider.getMyRidingOffset();
            return SwordFlightMath.visibleSole(passengerY, playerScale(rider), rider.getEyeHeight());
        }
        return SwordFlightMath.visibleSole(
                passengerY + SwordFlightMath.PLAYER_RIDING_OFFSET, SwordFlightMath.PLAYER_SCALE, 1.62F);
    }

    private static double soleCorrection(Player rider) {
        if (!(rider.getVehicle() instanceof SwordEntity sword)) {
            return 0.0D;
        }
        double renderedPassenger = Mth.lerp(1.0F, rider.yo, rider.getY());
        return visibleSole(sword, rider, 1.0F) - renderedPassenger;
    }

    private static float playerScale(Player rider) {
        return rider instanceof AbstractClientPlayer ? SwordFlightMath.PLAYER_SCALE : 1.0F;
    }

    private static double renderedY(SwordEntity sword, float partialTick) {
        return Mth.lerp(partialTick, sword.yo, sword.getY());
    }

    private static float forwardYaw(SwordEntity sword, Player rider, float partialTick) {
        float swordYaw = Mth.rotLerp(partialTick, sword.yRotO, sword.getYRot());
        if (Math.abs(Mth.wrapDegrees(sword.getXRot())) > 20.0F && rider != null) {
            return Mth.rotLerp(partialTick, rider.yHeadRotO, rider.getYHeadRot());
        }
        return swordYaw;
    }

    private static Player passengerOf(SwordEntity sword) {
        if (sword == null) {
            return null;
        }
        for (Entity passenger : sword.getPassengers()) {
            if (passenger instanceof Player player && player.isAlive()) {
                return player;
            }
        }
        return null;
    }

    private static ItemTransform fixedTransform(ItemStack stack, ItemRenderer supplied) {
        return fixedTransform(bakedModel(stack, supplied));
    }

    private static ItemTransform fixedTransform(BakedModel model) {
        if (model == null || model.getTransforms() == null) {
            return null;
        }
        ItemTransform transform = model.getTransforms().getTransform(ItemDisplayContext.FIXED);
        return transform == null ? ItemTransform.NO_TRANSFORM : transform;
    }

    private static BakedModel bakedModel(ItemStack stack, ItemRenderer supplied) {
        Minecraft minecraft = Minecraft.getInstance();
        ItemRenderer renderer = supplied == null ? minecraft.getItemRenderer() : supplied;
        if (stack == null || stack.isEmpty() || renderer == null) {
            return null;
        }
        return renderer.getModel(stack, minecraft.level, null, 0);
    }

    private static boolean usesDiagonalSprite(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        var item = stack.getItem();
        return item instanceof SwordItem || item instanceof DiggerItem || item instanceof TridentItem;
    }

    private static void prune(net.minecraft.world.level.Level level) {
        if (!(level instanceof ClientLevel client)) {
            return;
        }
        java.util.Set<java.util.UUID> present = new java.util.HashSet<>();
        for (var entity : client.entitiesForRendering()) {
            if (entity instanceof SwordEntity sword && sword.isAlive() && !sword.isRemoved() && sword.flightPresentation()) {
                present.add(sword.getUUID());
            }
        }
        TRAILS.keySet().removeIf(key -> key.level == level && !present.contains(key.swordId));
    }

    private static long nowMillis() {
        return System.nanoTime() / 1_000_000L;
    }

    private record TrailKey(net.minecraft.world.level.Level level, java.util.UUID swordId) {
    }

    private static final class Trail {
        int mode = -1;
        long startedMillis = -1L;
    }
}
