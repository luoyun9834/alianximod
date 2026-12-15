package com.bslx.XueXiMod.training;

import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.network.TrainingAimLockPacket;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

/** 只保存本人试炼准星锁。普通索敌标记不进这里。 */
public final class TrainingAimLock {
    public static final double MAXIMUM_DISTANCE = 16.0D;
    private static final String ROOT = "xueximod_training_aim";
    private static final String DIMENSION = "Dimension";
    private static final String TARGET = "Target";

    private TrainingAimLock() {
    }

    public record Lock(ResourceKey<Level> dimension, UUID targetId) {
        public boolean matches(ServerPlayer player) {
            return player != null && player.serverLevel().dimension().equals(this.dimension);
        }
    }

    @Nullable
    public static Lock stored(ServerPlayer player) {
        if (player == null) {
            return null;
        }
        CompoundTag root = player.getPersistentData().getCompound(ROOT);
        if (!root.hasUUID(TARGET) || !root.contains(DIMENSION)) {
            return null;
        }
        ResourceLocation location = ResourceLocation.tryParse(root.getString(DIMENSION));
        if (location == null) {
            return null;
        }
        return new Lock(ResourceKey.create(Registries.DIMENSION, location), root.getUUID(TARGET));
    }

    public static boolean bind(ServerPlayer player, TrainingDummyEntity target) {
        if (player == null || target == null || target.level() != player.serverLevel()
                || !target.isAlive() || target.isRemoved()) {
            return false;
        }
        CompoundTag root = new CompoundTag();
        root.putString(DIMENSION, player.serverLevel().dimension().location().toString());
        root.putUUID(TARGET, target.getUUID());
        player.getPersistentData().put(ROOT, root);
        send(player, true, target);
        return stored(player) != null;
    }

    public static void clear(ServerPlayer player) {
        if (player == null) {
            return;
        }
        player.getPersistentData().remove(ROOT);
        send(player, false, null);
    }

    public static void refresh(ServerPlayer player) {
        if (player == null || player.hasDisconnected()) {
            return;
        }
        TrainingDummyEntity target = currentTarget(player);
        if (target == null) {
            clear(player);
            return;
        }
        send(player, true, target);
    }

    public static void sweepLoaded(ServerLevel level) {
        if (level == null || level.getServer() == null) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            Lock lock = stored(player);
            if (lock != null && lock.dimension().equals(level.dimension()) && currentTarget(player) == null) {
                clear(player);
            }
        }
    }

    @Nullable
    public static TrainingDummyEntity currentTarget(ServerPlayer player) {
        Lock lock = stored(player);
        if (lock == null || !lock.matches(player) || player.server == null) {
            return null;
        }
        ServerLevel level = player.server.getLevel(lock.dimension());
        if (level == null) {
            return null;
        }
        Entity entity = level.getEntity(lock.targetId());
        if (!(entity instanceof TrainingDummyEntity target) || !target.isAlive() || target.isRemoved()) {
            return null;
        }
        if (player.distanceTo(target) > MAXIMUM_DISTANCE) {
            return null;
        }
        return target;
    }

    public static void maintain(ServerPlayer player) {
        TrainingDummyEntity target = currentTarget(player);
        if (target == null) {
            if (stored(player) != null) {
                clear(player);
            }
            return;
        }
        Vec3 center = target.getBoundingBox().getCenter();
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, center);
    }

    private static void send(ServerPlayer player, boolean active, @Nullable TrainingDummyEntity target) {
        if (player.server == null) {
            return;
        }
        ResourceKey<Level> dimension = active && target != null
                ? target.level().dimension() : player.serverLevel().dimension();
        UUID targetId = active && target != null ? target.getUUID() : new UUID(0L, 0L);
        int entityId = active && target != null ? target.getId() : -1;
        ModNetwork.sendToPlayer(player, new TrainingAimLockPacket(active, dimension, targetId, entityId));
    }
}
