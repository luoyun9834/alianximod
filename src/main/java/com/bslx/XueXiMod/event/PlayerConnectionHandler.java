package com.bslx.XueXiMod.event;

import com.bslx.XueXiMod.network.BoundSkillSyncPacket;
import com.bslx.XueXiMod.network.CastCooldown;
import com.bslx.XueXiMod.network.IndependentCooldownStore;
import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.network.ShuSyncPacket;
import com.bslx.XueXiMod.player.DomainLearning;
import com.bslx.XueXiMod.player.MagicPool;
import com.bslx.XueXiMod.player.PermanentGrowth;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.player.StarterLearning;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import com.bslx.XueXiMod.training.TrainingAimLock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;

public class PlayerConnectionHandler {

    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        StarterLearning.grantMissing(player);
        DomainLearning.onLogin(player);
        PlayerShuData data = PlayerShuData.get(player);
        PlayerShuData.save(player, data);

        if (player instanceof ServerPlayer serverPlayer) {
            MagicPool.interruptRest(serverPlayer);
            PermanentGrowth.reconcile(serverPlayer, data);
            if (serverPlayer.getServer() != null && serverPlayer.getServer().overworld() != null) {
                CastCooldown.rememberSessionClock(serverPlayer.getServer().overworld().getGameTime());
            }
            BoundSkillSyncPacket.send(serverPlayer);
            ModNetwork.sendToPlayer(serverPlayer, new ShuSyncPacket(data));
            WaterMomentum.syncBalance(serverPlayer);
            TrainingAimLock.clear(serverPlayer);
        }
    }

    public static void onPlayerClone(PlayerEvent.Clone event) {
        CompoundTag oldData = event.getOriginal().getPersistentData();
        CompoundTag newData = event.getEntity().getPersistentData();
        copyKey(oldData, newData, "xueximod_bound_skills");
        copyKey(oldData, newData, "xueximod_shu_data");
        copyKey(oldData, newData, "xueximod_spell_storage");
        copyKey(oldData, newData, "xueximod_peach_mixed_chain");
        copyIndependentCooldown(oldData, newData);
        if (event.getEntity() instanceof ServerPlayer player) {
            PermanentGrowth.reconcile(player, PlayerShuData.get(player));
        }
    }

    public static void copyIndependentCooldown(CompoundTag from, CompoundTag target) {
        copyKey(from, target, IndependentCooldownStore.ROOT);
    }

    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            TrainingAimLock.clear(serverPlayer);
            BoundSkillSyncPacket.send(serverPlayer);
            PlayerShuData data = PlayerShuData.get(serverPlayer);
            PermanentGrowth.reconcile(serverPlayer, data);
            if (!event.isEndConquered()) {
                MagicPool.interruptRest(serverPlayer);
                serverPlayer.setHealth(serverPlayer.getMaxHealth());
                data.setMagic(data.getMagicMax());
            }
            PlayerShuData.save(serverPlayer, data);
            ModNetwork.sendToPlayer(serverPlayer, new ShuSyncPacket(data));
            WaterMomentum.syncBalance(serverPlayer);
        }
    }

    private static void copyKey(CompoundTag from, CompoundTag target, String key) {
        if (from.contains(key)) {
            target.put(key, from.get(key).copy());
        }
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        if (player != null) {
            PlayerShuData.save(player, PlayerShuData.get(player));
        }
        if (player instanceof ServerPlayer serverPlayer) {
            TrainingAimLock.clear(serverPlayer);
        }
    }
}
