package com.bslx.XueXiMod.shu.technique.effects;

import java.util.UUID;

import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.network.TidebreakFpS2CPacket;
import com.bslx.XueXiMod.playeranim.SwordCastAnim;
import com.bslx.XueXiMod.shu.technique.release.CastFrame;
import com.bslx.XueXiMod.shu.technique.release.ReleaseBatch;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitSpec;

import net.minecraft.server.level.ServerPlayer;

/** 断潮的水实体真正进世界后，只给施放者起一次第一人称。 */
public final class TidebreakFpCue {
    private TidebreakFpCue() {
    }

    public static void onPublished(ServerPlayer player, TechniqueHitSpec.SpawnReport report) {
        CastFrame frame = CastFrame.current();
        ReleaseBatch batch = ReleaseBatch.current();
        if (player == null || report == null || report.accepted() <= 0 || frame == null
                || frame.copyIndex != 0 || batch == null || batch.owner() != player
                || !batch.claimTidebreakHands() || player.level() != player.serverLevel()) {
            return;
        }
        SwordCastAnim.playTidebreak(player);
        ModNetwork.sendToPlayer(player, TidebreakFpS2CPacket.start(
                player.serverLevel().dimension(), player.getUUID(), batchId(batch),
                Math.max(1L, player.serverLevel().getGameTime() + 1L), player.getId()));
    }

    private static UUID batchId(ReleaseBatch batch) {
        long mixed = System.identityHashCode(batch) & 0xFFFFFFFFL;
        return new UUID(mixed ^ 0x6475616E6368616FL, mixed * 0x9E3779B97F4A7C15L);
    }
}
