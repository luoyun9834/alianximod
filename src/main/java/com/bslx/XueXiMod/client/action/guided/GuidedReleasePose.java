package com.bslx.XueXiMod.client.action.guided;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.animation.runtime.GuidedReleaseActionIds;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame;
import com.bslx.XueXiMod.network.GuidedReleaseVisualBridge;
import com.bslx.XueXiMod.network.GuidedReleaseVisualPacket;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 引导拳面的客户端状态。持续层按真实出手累计，瞬光单独计 2 tick。 */
public final class GuidedReleasePose {
    private static final ConcurrentHashMap<UUID, View> VIEWS = new ConcurrentHashMap<>();

    private GuidedReleasePose() {
    }

    public static void bind() {
        GuidedReleaseVisualBridge.bind(GuidedReleasePose::accept);
    }

    public static boolean current(SpaceCutFrame frame) {
        return frame != null && GuidedReleaseActionIds.matches(frame.actionId());
    }

    public static boolean activeFor(Player player) {
        return player != null && VIEWS.containsKey(player.getUUID());
    }

    public static View view(UUID playerId) {
        return playerId == null ? null : VIEWS.get(playerId);
    }

    public static int steadyLayers(UUID playerId) {
        View view = view(playerId);
        return view == null || view.lightsCleared ? 0 : layersFor(view.committedCount, view.memberCount);
    }

    public static boolean glintVisible(UUID playerId, float partialTick) {
        View view = view(playerId);
        if (view == null || view.lightsCleared || view.glintUntilTick < 0L) {
            return false;
        }
        long now = clientTick();
        float shown = now + (Float.isFinite(partialTick) ? partialTick : 0.0F);
        return shown < view.glintUntilTick;
    }

    public static float palmOpening(ResourceLocation actionId, float elapsedSeconds) {
        if (!GuidedReleaseActionIds.JOIN.equals(actionId)) {
            return 0.0F;
        }
        float time = Float.isFinite(elapsedSeconds) ? elapsedSeconds : 0.0F;
        if (time <= 0.10F) {
            return smooth(time / 0.10F) * 0.28F;
        }
        if (time <= 0.20F) {
            return 0.28F + smooth((time - 0.10F) / 0.10F) * 0.72F;
        }
        if (time <= 0.30F) {
            return 1.0F;
        }
        if (time <= 0.39F) {
            return 1.0F - smooth((time - 0.30F) / 0.09F) * 0.55F;
        }
        if (time <= 0.50F) {
            return 0.45F - smooth((time - 0.39F) / 0.11F) * 0.37F;
        }
        if (time <= 0.60F) {
            return 0.08F - smooth((time - 0.50F) / 0.10F) * 0.08F;
        }
        return 0.0F;
    }

    public static float[] eyeOffset(ResourceLocation actionId, float elapsedSeconds) {
        if (!GuidedReleaseActionIds.matches(actionId)) {
            return new float[] {0.0F, 0.0F, 0.0F};
        }
        float raised = 1.0F;
        if (GuidedReleaseActionIds.JOIN.equals(actionId)) {
            float time = clamp01(elapsedSeconds / 0.60F);
            raised = smooth(time);
        } else if (GuidedReleaseActionIds.COMPLETE.equals(actionId)) {
            raised = 1.0F - smooth(clamp01(elapsedSeconds / 0.25F));
        } else if (GuidedReleaseActionIds.CANCEL.equals(actionId)) {
            raised = 1.0F - smooth(clamp01(elapsedSeconds / 0.20F));
        }
        return new float[] {0.0F, (-0.85F - 3.05F * raised) * raised, -3.15F * raised};
    }

    private static void accept(GuidedReleaseVisualPacket packet) {
        if (packet == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        Player player = minecraft.level.getEntity(packet.entityId()) instanceof Player found ? found : null;
        if (player == null) {
            return;
        }
        UUID playerId = player.getUUID();
        long now = clientTick();
        if (packet.kind() == GuidedReleaseVisualPacket.BEGIN) {
            VIEWS.put(playerId, new View(packet.token(), packet.memberCount(), now + 4L));
            return;
        }
        View view = VIEWS.get(playerId);
        if (view == null || view.token != packet.token()) {
            return;
        }
        if (packet.kind() == GuidedReleaseVisualPacket.ATTACK) {
            view.committedCount = Math.max(view.committedCount, packet.committedCount());
            view.memberCount = Math.max(1, packet.memberCount());
            view.glintUntilTick = now + 2L;
            view.lightsCleared = false;
            return;
        }
        if (packet.kind() == GuidedReleaseVisualPacket.COMPLETE) {
            view.committedCount = Math.max(view.committedCount, packet.committedCount());
            view.settleUntilTick = now + 4L;
            view.glintUntilTick = Math.max(view.glintUntilTick, now);
            view.complete = true;
            return;
        }
        if (packet.kind() == GuidedReleaseVisualPacket.CANCEL) {
            view.lightsCleared = true;
            view.glintUntilTick = now;
            view.settleUntilTick = now + 4L;
            view.complete = false;
        }
    }

    private static void tick() {
        long now = clientTick();
        for (UUID playerId : java.util.List.copyOf(VIEWS.keySet())) {
            View view = VIEWS.get(playerId);
            if (view == null) {
                continue;
            }
            if (view.complete && now >= view.glintUntilTick) {
                view.lightsCleared = true;
            }
            Minecraft minecraft = Minecraft.getInstance();
            Player player = minecraft.level == null ? null : minecraft.level.getPlayerByUUID(playerId);
            boolean poseGone = player == null || !playing(player);
            if (poseGone && now >= view.settleUntilTick) {
                VIEWS.remove(playerId, view);
            }
        }
    }

    private static boolean playing(Player player) {
        if (player == null) {
            return false;
        }
        var context = com.bslx.XueXiMod.client.action.ActionRenderQueries.inspect(player, 0.0F);
        return context != null && context.active() && GuidedReleaseActionIds.matches(context.visualActionId());
    }

    private static int layersFor(int committedCount, int memberCount) {
        if (committedCount <= 0 || memberCount <= 0) {
            return 0;
        }
        float ratio = committedCount / (float) memberCount;
        int layers = 1;
        if (ratio >= 0.30F) {
            layers++;
        }
        if (ratio >= 0.50F) {
            layers++;
        }
        if (ratio >= 0.70F) {
            layers++;
        }
        if (ratio >= 0.90F) {
            layers++;
        }
        return layers;
    }

    private static long clientTick() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? 0L : minecraft.level.getGameTime();
    }

    private static float smooth(float value) {
        float clamped = clamp01(value);
        return clamped * clamped * (3.0F - 2.0F * clamped);
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    public static final class View {
        private final long token;
        private int memberCount;
        private int committedCount;
        private long glintUntilTick = -1L;
        private long settleUntilTick;
        private boolean lightsCleared;
        private boolean complete;

        private View(long token, int memberCount, long settleUntilTick) {
            this.token = token;
            this.memberCount = Math.max(1, memberCount);
            this.settleUntilTick = settleUntilTick;
        }
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        private Events() {
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                tick();
            }
        }

        @SubscribeEvent
        public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() != null) {
                VIEWS.remove(event.getEntity().getUUID());
            }
        }

        @SubscribeEvent
        public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.getEntity() != null) {
                VIEWS.remove(event.getEntity().getUUID());
            }
        }
    }
}
