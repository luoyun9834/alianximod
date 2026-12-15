package com.bslx.XueXiMod.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.WaterWaveVisualBridge;
import com.bslx.XueXiMod.network.WaterWaveVisualPacket;
import com.bslx.XueXiMod.visual.water.WaterWaveV3Layout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 一次实扣的浪。固定在施放当时的足底和水平朝向，不跟着判定体半高抬起。
 * 资源缺失时什么都不画，也不改其他术式的命中体。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class WaterWaveV3Renderer {
    private static final List<Cast> CASTS = new ArrayList<>();

    private WaterWaveV3Renderer() {
    }

    public static void bind() {
        WaterWaveVisualBridge.bind(WaterWaveV3Renderer::accept);
    }

    public static void accept(WaterWaveVisualPacket packet) {
        if (packet == null || !(packet.spent() >= WaterWaveV3Layout.MINIMUM_SPENT)) {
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
                packet.spent(), packet.castToken(), System.currentTimeMillis()));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || CASTS.isEmpty()) {
            return;
        }
        if (!WaterWaveV3Mesh.available()) {
            CASTS.clear();
            return;
        }
        long nowMillis = System.currentTimeMillis();
        Minecraft minecraft = Minecraft.getInstance();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(WaterWaveV3Material.SHELL);
        Iterator<Cast> casts = CASTS.iterator();
        while (casts.hasNext()) {
            Cast cast = casts.next();
            int frame = WaterWaveV3Layout.frame(nowMillis - cast.startedMillis);
            if (frame < 0) {
                casts.remove();
                continue;
            }
            if (frame >= 17) {
                continue;
            }
            pose.pushPose();
            pose.translate(cast.feetX - camera.x, cast.feetY - camera.y, cast.feetZ - camera.z);
            float yaw = (float) (Mth.atan2(cast.forwardZ, cast.forwardX) * (180.0D / Math.PI)) - 90.0F;
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            WaterWaveV3Mesh mesh = WaterWaveV3Mesh.current();
            float blend = WaterWaveV3Layout.blend(cast.spent);
            if (blend < 0.999F) {
                pose.pushPose();
                pose.translate(0.0F, 0.0F, WaterWaveV3Layout.WATER_ROOT_BLOCKS);
                float small = 1.0F - blend;
                pose.scale(small, small, small);
                pose.translate(0.0F, 0.0F, -WaterWaveV3Layout.WATER_ROOT_BLOCKS);
                mesh.draw(pose, consumer, frame, false);
                pose.popPose();
            }
            if (blend > 0.001F) {
                pose.translate(0.0F, 0.0F, WaterWaveV3Layout.WATER_ROOT_BLOCKS);
                pose.scale(blend, blend, blend);
                pose.translate(0.0F, 0.0F, -WaterWaveV3Layout.WATER_ROOT_BLOCKS);
                mesh.draw(pose, consumer, frame, true);
            }
            pose.popPose();
        }
        buffers.endBatch(WaterWaveV3Material.SHELL);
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
            float spent, long token, long startedMillis) {
    }
}
