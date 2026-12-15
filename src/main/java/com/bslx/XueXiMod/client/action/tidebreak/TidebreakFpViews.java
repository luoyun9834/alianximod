package com.bslx.XueXiMod.client.action.tidebreak;

import java.util.UUID;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.action.oblique.ObliqueSlashFpMath;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimClient;
import com.bslx.XueXiMod.network.TidebreakFpS2CPacket;
import com.bslx.XueXiMod.playeranim.SwordCastAnim;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 只记录本地施法者这一次断潮的第一人称。其他玩家、分身和普通斩击不读这里。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class TidebreakFpViews {
    private static Playback playback;
    private static long claimedDraw = Long.MIN_VALUE;
    private static ObliqueSlashFpViewsClock clock = ObliqueSlashFpViewsClock.system();

    private TidebreakFpViews() {
    }

    public static void useClock(ObliqueSlashFpViewsClock visualClock) {
        clock = visualClock == null ? ObliqueSlashFpViewsClock.system() : visualClock;
    }

    public static double nowSeconds() {
        return clock.seconds();
    }

    public static void accept(TidebreakFpS2CPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (packet == null || !packet.valid() || minecraft == null
                || minecraft.player == null || minecraft.level == null) {
            return;
        }
        if (!minecraft.player.getUUID().equals(packet.ownerId())
                || !minecraft.level.dimension().equals(packet.dimension())) {
            return;
        }
        playback = new Playback(
                packet.castId(), packet.dimension(), packet.ownerId(), packet.ownerEntityId(),
                packet.sequence(), nowSeconds());
    }

    public static void beginHandBatch() {
        claimedDraw = Long.MIN_VALUE;
    }

    public static boolean active(AbstractClientPlayer player, float partialTick) {
        return sample(player, partialTick) != null;
    }

    public static boolean claimDraw(int playerId, long gameTime, float partialTick) {
        long token = ObliqueSlashFpMath.drawToken(playerId, gameTime, partialTick);
        if (claimedDraw == token) {
            return false;
        }
        claimedDraw = token;
        return true;
    }

    public static Playback sample(AbstractClientPlayer player, float partialTick) {
        if (player == null || playback == null || !playback.ownerId.equals(player.getUUID())
                || playback.ownerEntityId != player.getId() || player.level() == null
                || !playback.dimension.equals(player.level().dimension())) {
            return null;
        }
        float elapsed = elapsedSeconds(player, partialTick);
        if (TidebreakFpTrack.track() == null || elapsed < 0.0F || elapsed >= TidebreakFpTrack.RELEASE_SECONDS) {
            return null;
        }
        return playback;
    }

    public static float elapsedSeconds(AbstractClientPlayer player, float partialTick) {
        if (playback == null || player == null || !playback.ownerId.equals(player.getUUID())) {
            return -1.0F;
        }
        return PlayerAnimClient.swordElapsed(player, SwordCastAnim.TIDEBREAK);
    }

    public static void clear() {
        playback = null;
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || playback == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null || minecraft.player == null
                || !playback.dimension.equals(minecraft.level.dimension())
                || !playback.ownerId.equals(minecraft.player.getUUID())
                || ObliqueSlashFpMath.elapsedSeconds(playback.clientStartSeconds, nowSeconds())
                        > TidebreakFpTrack.LENGTH_SECONDS) {
            playback = null;
        }
    }

    public record Playback(UUID castId, ResourceKey<Level> dimension, UUID ownerId, int ownerEntityId,
                           long sequence, double clientStartSeconds) {
    }

    public interface ObliqueSlashFpViewsClock {
        double seconds();

        static ObliqueSlashFpViewsClock system() {
            return () -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft != null && minecraft.isPaused()) {
                    return Held.seconds;
                }
                Held.seconds = System.nanoTime() / 1_000_000_000.0D;
                return Held.seconds;
            };
        }
    }

    private static final class Held {
        private static double seconds = System.nanoTime() / 1_000_000_000.0D;
    }
}
