package com.bslx.XueXiMod.client.action.oblique;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimClient;
import com.bslx.XueXiMod.network.ObliqueSlashFpS2CPacket;
import com.bslx.XueXiMod.playeranim.SwordCastAnim;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 本地玩家的单放第一人称。旧协同动作包不写入这里，第三人称和分身也不读取这里。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class ObliqueSlashFpViews {
    private static Playback playback;
    private static final ObliqueSlashFpHitBook hits = new ObliqueSlashFpHitBook();
    private static VisualClock clock = VisualClock.system();

    private ObliqueSlashFpViews() {
    }

    /** 离线核对注入同一份单调时钟。游戏里使用系统纳秒，暂停时不前进。 */
    public static void useClock(VisualClock visualClock) {
        clock = visualClock == null ? VisualClock.system() : visualClock;
    }

    public static double nowSeconds() {
        return clock.seconds();
    }

    public static void accept(ObliqueSlashFpS2CPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (packet == null || !packet.valid() || minecraft == null || minecraft.player == null || minecraft.level == null) {
            return;
        }
        if (!minecraft.player.getUUID().equals(packet.ownerId())
                || !minecraft.level.dimension().equals(packet.dimension())) {
            return;
        }
        if (packet.kind() == ObliqueSlashFpS2CPacket.START) {
            double now = nowSeconds();
            playback = new Playback(
                    packet.castId(), packet.dimension(), packet.ownerId(), packet.ownerEntityId(),
                    packet.sequence(), now, packet.serverStartTick());
            hits.start(packet.castId(), now, packet.retainTicks());
            return;
        }
        if (packet.kind() != ObliqueSlashFpS2CPacket.HIT) {
            return;
        }
        Entity target = minecraft.level.getEntity(packet.targetEntityId());
        boolean anchored = target != null && packet.targetId().equals(target.getUUID());
        hits.record(packet.castId(), packet.targetId(), packet.targetEntityId(),
                packet.hitX(), packet.hitY(), packet.hitZ(),
                packet.offsetX(), packet.offsetY(), packet.offsetZ(), anchored,
                nowSeconds());
    }

    /** 每次原版手部批次开始时清掉上一批次留下的去重。 */
    public static void beginHandBatch() {
        ObliqueSlashFpMath.resetDrawClaim();
    }

    public static boolean active(AbstractClientPlayer player) {
        return active(player, 0.0F);
    }

    public static boolean active(AbstractClientPlayer player, float partialTick) {
        return sample(player, partialTick) != null;
    }

    /** 同一帧的主手和副手共用这个标记，只让先到的那次提交手剑。 */
    public static boolean claimDraw(int playerId, long gameTime, float partialTick) {
        return ObliqueSlashFpMath.claimDraw(ObliqueSlashFpMath.drawToken(playerId, gameTime, partialTick));
    }

    public static Playback sample(AbstractClientPlayer player, float partialTick) {
        if (player == null || playback == null || !playback.ownerId.equals(player.getUUID())
                || playback.ownerEntityId != player.getId() || player.level() == null
                || !playback.dimension.equals(player.level().dimension())) {
            return null;
        }
        if (!ObliqueSlashFpMath.playingTick(
                elapsedSeconds(player, partialTick) * 20.0F,
                ObliqueSlashFpTrack.LENGTH_SECONDS)) {
            return null;
        }
        if (ObliqueSlashFpTrack.track() == null) {
            return null;
        }
        return playback;
    }

    public static float elapsedSeconds(AbstractClientPlayer player, float partialTick) {
        if (player == null || playback == null || !playback.ownerId.equals(player.getUUID())) {
            return -1.0F;
        }
        return PlayerAnimClient.swordElapsed(player, SwordCastAnim.OBLIQUE);
    }

    public static List<PlacedSpark> placedSparks(AbstractClientPlayer player, float partialTick) {
        List<PlacedSpark> placed = new ArrayList<>();
        if (player == null || player.level() == null) {
            return placed;
        }
        double now = nowSeconds();
        for (ObliqueSlashFpHitBook.Spark spark : hits.sparks()) {
            if (!ObliqueSlashFpHitBook.showing(spark, now)) {
                continue;
            }
            Entity target = player.level().getEntity(spark.entityId());
            boolean sameTarget = target != null && spark.targetId().equals(target.getUUID());
            if (target != null && !sameTarget) {
                continue;
            }
            placed.add(new PlacedSpark(
                    sameTarget
                            ? ObliqueSlashFpMath.follow(target.xOld, target.getX(), partialTick, spark.offsetX())
                            : spark.hitX(),
                    sameTarget
                            ? ObliqueSlashFpMath.follow(target.yOld, target.getY(), partialTick, spark.offsetY())
                            : spark.hitY(),
                    sameTarget
                            ? ObliqueSlashFpMath.follow(target.zOld, target.getZ(), partialTick, spark.offsetZ())
                            : spark.hitZ(),
                    ObliqueSlashFpHitBook.ageSeconds(spark, now)));
        }
        return placed;
    }

    public static void clear() {
        playback = null;
        hits.clear();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null || minecraft.player == null) {
            clear();
            return;
        }
        if (playback != null && (!playback.dimension.equals(minecraft.level.dimension())
                || !playback.ownerId.equals(minecraft.player.getUUID()))) {
            playback = null;
            hits.clear();
            return;
        }
        double now = nowSeconds();
        if (playback != null && ObliqueSlashFpMath.elapsedSeconds(playback.clientStartSeconds, now)
                > ObliqueSlashFpTrack.LENGTH_SECONDS) {
            playback = null;
        }
        hits.expire(now);
    }

    public record Playback(UUID castId, ResourceKey<Level> dimension, UUID ownerId, int ownerEntityId,
                           long sequence, double clientStartSeconds, long serverStartTick) {
    }

    public record PlacedSpark(double worldX, double worldY, double worldZ, float ageSeconds) {
    }

    public interface VisualClock {
        double seconds();

        static VisualClock system() {
            return () -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft != null && minecraft.isPaused()) {
                    return PausedClock.held();
                }
                double now = System.nanoTime() / 1_000_000_000.0D;
                PausedClock.hold(now);
                return now;
            };
        }
    }

    private static final class PausedClock {
        private static double held = System.nanoTime() / 1_000_000_000.0D;

        private static void hold(double seconds) {
            held = seconds;
        }

        private static double held() {
            return held;
        }
    }
}
