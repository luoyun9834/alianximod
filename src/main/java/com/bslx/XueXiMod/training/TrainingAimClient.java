package com.bslx.XueXiMod.training;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.UUID;

/** 只锁本机玩家。实体包晚到时保留一次短等待，失效后恢复原相机。 */
public final class TrainingAimClient {
    private static final int TRACKING_GRACE_TICKS = 10;
    private static boolean active;
    @Nullable
    private static ResourceKey<Level> dimension;
    @Nullable
    private static UUID targetId;
    private static int entityId = -1;
    private static int missingTicks;
    private static boolean cameraCaptured;
    @Nullable
    private static CameraType previousCamera;

    private TrainingAimClient() {
    }

    public static void accept(boolean nextActive, ResourceKey<Level> nextDimension,
                              UUID nextTargetId, int nextEntityId) {
        if (!nextActive) {
            release();
            return;
        }
        active = true;
        dimension = nextDimension;
        targetId = nextTargetId;
        entityId = nextEntityId;
        missingTicks = 0;
    }

    public static void clearLocal() {
        release();
    }

    private static void tick(boolean beforeRender) {
        if (!active) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null || dimension == null || targetId == null
                || !minecraft.level.dimension().equals(dimension)) {
            release();
            return;
        }
        Entity entity = entityId >= 0 ? minecraft.level.getEntity(entityId) : null;
        if (!(entity instanceof TrainingDummyEntity target) || !target.getUUID().equals(targetId)) {
            missingTicks++;
            if (missingTicks > TRACKING_GRACE_TICKS) {
                release();
            }
            return;
        }
        if (!target.isAlive() || player.distanceTo(target) > TrainingAimLock.MAXIMUM_DISTANCE) {
            release();
            return;
        }
        missingTicks = 0;
        if (!cameraCaptured && minecraft.options != null) {
            previousCamera = minecraft.options.getCameraType();
            cameraCaptured = true;
        }
        if (minecraft.options != null && !minecraft.options.getCameraType().isFirstPerson()) {
            minecraft.options.setCameraType(CameraType.FIRST_PERSON);
        }
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
            if (beforeRender) {
            player.yRotO = player.getYRot();
            player.xRotO = player.getXRot();
            player.yHeadRotO = player.yHeadRot;
        }
    }

    private static void release() {
        active = false;
        dimension = null;
        targetId = null;
        entityId = -1;
        missingTicks = 0;
        Minecraft minecraft = Minecraft.getInstance();
        if (cameraCaptured && minecraft.options != null && previousCamera != null) {
            minecraft.options.setCameraType(previousCamera);
        }
        cameraCaptured = false;
        previousCamera = null;
    }

    @Mod.EventBusSubscriber(modid = com.bslx.XueXiMod.XueXiMod.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        private Events() {
        }

        @SubscribeEvent
        public static void beforeClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.START) {
                tick(false);
            }
        }

        @SubscribeEvent
        public static void beforeLevelCamera(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
                tick(true);
            }
        }
    }
}
