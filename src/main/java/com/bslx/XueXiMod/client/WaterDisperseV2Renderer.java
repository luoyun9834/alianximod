package com.bslx.XueXiMod.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.WaterDisperseVisualBridge;
import com.bslx.XueXiMod.network.WaterDisperseVisualPacket;
import com.bslx.XueXiMod.visual.water.WaterDisperseV2Layout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 一次成功排澜。固定在施放当时的足底和水平朝向，不跟着判定体半高抬起。
 * 资源缺失时什么都不画，也不改其他术式。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class WaterDisperseV2Renderer {
    private static final List<Cast> CASTS = new ArrayList<>();

    private WaterDisperseV2Renderer() {
    }

    public static void bind() {
        WaterDisperseVisualBridge.bind(WaterDisperseV2Renderer::accept);
    }

    public static void accept(WaterDisperseVisualPacket packet) {
        if (packet == null) {
            return;
        }
        float forwardLength = Mth.sqrt(packet.forwardX() * packet.forwardX() + packet.forwardZ() * packet.forwardZ());
        if (!(forwardLength > 1.0E-4F)) {
            return;
        }
        for (Cast existing : CASTS) {
            if (existing.token == packet.castToken()) {
                return;
            }
        }
        CASTS.add(new Cast(packet.feetX(), packet.feetY(), packet.feetZ(),
                packet.forwardX() / forwardLength, packet.forwardZ() / forwardLength,
                packet.castToken(), System.currentTimeMillis()));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || CASTS.isEmpty()) {
            return;
        }
        if (!WaterDisperseV2Mesh.available()) {
            CASTS.clear();
            return;
        }
        long nowMillis = System.currentTimeMillis();
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            CASTS.clear();
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer bedConsumer = buffers.getBuffer(WaterDisperseV2Material.BED);
        VertexConsumer foldConsumer = buffers.getBuffer(WaterDisperseV2Material.FOLD);
        VertexConsumer sideConsumer = buffers.getBuffer(WaterDisperseV2Material.SIDES);
        Iterator<Cast> casts = CASTS.iterator();
        while (casts.hasNext()) {
            Cast cast = casts.next();
            int frame = WaterDisperseV2Layout.frame(nowMillis - cast.startedMillis);
            if (frame < 0) {
                casts.remove();
                continue;
            }
            int packedLight = LevelRenderer.getLightColor(level, BlockPos.containing(
                    cast.feetX + cast.forwardX * 4.0D, cast.feetY, cast.feetZ + cast.forwardZ * 4.0D));
            pose.pushPose();
            pose.translate(cast.feetX - camera.x, cast.feetY - camera.y, cast.feetZ - camera.z);
            float yaw = (float) (Mth.atan2(cast.forwardZ, cast.forwardX) * (180.0D / Math.PI)) - 90.0F;
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            WaterDisperseV2Mesh.current().draw(
                    pose, bedConsumer, foldConsumer, sideConsumer, frame, packedLight);
            pose.popPose();
        }
        buffers.endBatch(WaterDisperseV2Material.BED);
        buffers.endBatch(WaterDisperseV2Material.FOLD);
        buffers.endBatch(WaterDisperseV2Material.SIDES);
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CASTS.clear();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        CASTS.clear();
    }

    private record Cast(
            double feetX, double feetY, double feetZ, float forwardX, float forwardZ,
            long token, long startedMillis) {
    }
}
