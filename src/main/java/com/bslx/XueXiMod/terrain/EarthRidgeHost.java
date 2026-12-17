package com.bslx.XueXiMod.terrain;

import com.bslx.XueXiMod.worldinteraction.WorldRules;
import com.bslx.XueXiMod.worldinteraction.MetalEarthRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkHooks;

import java.util.List;
import java.util.UUID;

/**
 * 临时土垄只提供实体碰撞，不改世界方块，因此不会变成永久地形。
 */
public final class EarthRidgeHost extends Entity {
    private static final EntityDataAccessor<Boolean> COMPACTED =
            SynchedEntityData.defineId(EarthRidgeHost.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDimensions BODY = EntityDimensions.fixed(1.0F, 1.0F);
    private long expiresAt;
    private UUID owner = new UUID(0L, 0L);
    private UUID member = new UUID(0L, 0L);
    private final MetalEarthRules.RidgeLedger ledger = new MetalEarthRules.RidgeLedger();

    public EarthRidgeHost(EntityType<? extends EarthRidgeHost> type, Level level) {
        super(type, level);
        noPhysics = false;
        setNoGravity(true);
        setInvulnerable(true);
        setSilent(true);
    }

    public static Block ridgeBlock() {
        return Blocks.DIRT;
    }

    public static boolean canShape(ServerLevel level, ServerPlayer owner) {
        if (level == null || owner == null || owner.gameMode == null) {
            return MetalEarthRules.mayShapeEarth(false, false, false, false, false);
        }
        GameType mode = owner.gameMode.getGameModeForPlayer();
        boolean sameDimension = owner.serverLevel() == level;
        boolean alive = owner.isAlive() && !owner.isRemoved();
        boolean canBuild = owner.mayBuild();
        boolean openMode = mode != null && !owner.isSpectator()
                && mode != GameType.ADVENTURE && mode != GameType.SPECTATOR
                && !mode.isBlockPlacingRestricted();
        boolean realPlayer = !(owner instanceof FakePlayer) && owner.connection != null && !owner.hasDisconnected();
        return MetalEarthRules.mayShapeEarth(sameDimension, alive, canBuild, openMode, realPlayer);
    }

    public static void raise(ServerLevel level, ServerPlayer owner, UUID member,
                             List<BlockPos> supports, int lifeTicks) {
        EntityType<EarthRidgeHost> type = EarthRidgeTypes.ridge();
        if (level == null || owner == null || supports == null || type == null
                || !canShape(level, owner)
                || !WorldRules.allows(level, WorldRules.Flag.TEMP_TERRAIN)) {
            return;
        }
        long now = level.getGameTime();
        String ownerId = owner.getUUID().toString();
        String memberId = memberKey(member);
        for (BlockPos support : supports) {
            if (support == null || !canOccupy(level, owner, support)) {
                continue;
            }
            EarthRidgeHost existing = find(level, support);
            if (existing != null) {
                continue;
            }
            EarthRidgeHost ridge = new EarthRidgeHost(type, level);
            if (!ridge.ledger.create(ownerId, memberId, now, lifeTicks)) {
                continue;
            }
            ridge.owner = owner.getUUID();
            ridge.member = member == null ? new UUID(0L, 0L) : member;
            ridge.expiresAt = ridge.ledger.expiresAt();
            ridge.entityData.set(COMPACTED, ridge.ledger.compacted());
            ridge.moveTo(support.getX() + 0.5D, support.getY() + 1.0D, support.getZ() + 0.5D, 0.0F, 0.0F);
            level.addFreshEntity(ridge);
        }
    }

    public static void compact(ServerLevel level, ServerPlayer owner, UUID member,
                               List<BlockPos> supports, int lifeTicks) {
        if (level == null || owner == null || supports == null
                || !canShape(level, owner)
                || !WorldRules.allows(level, WorldRules.Flag.TEMP_TERRAIN)) {
            return;
        }
        long now = level.getGameTime();
        String ownerId = owner.getUUID().toString();
        String memberId = memberKey(member);
        for (BlockPos support : supports) {
            if (!WorldRules.allows(level, WorldRules.Flag.TEMP_TERRAIN)) {
                return;
            }
            RidgeSpace space = inspectSpace(level, support);
            if (MetalEarthRules.dropRidgeOnRenew(space.readable(), space.supportHolds(), space.solid(),
                    space.liquid(), space.livingNearby())) {
                EarthRidgeHost existing = find(level, support);
                if (existing != null) {
                    existing.discard();
                }
                continue;
            }
            if (!canRenew(level, owner, support, space)) {
                continue;
            }
            EarthRidgeHost existing = find(level, support);
            if (existing == null || !existing.ledger.compact(ownerId, memberId, now, lifeTicks, true, true)) {
                continue;
            }
            existing.expiresAt = existing.ledger.expiresAt();
            existing.member = member == null ? new UUID(0L, 0L) : member;
            existing.entityData.set(COMPACTED, existing.ledger.compacted());
        }
    }

    public UUID owner() {
        return owner;
    }

    public static boolean owns(ServerLevel level, ServerPlayer owner, BlockPos support) {
        EarthRidgeHost existing = find(level, support);
        return existing != null && owner != null && owner.getUUID().equals(existing.owner());
    }

    public boolean compacted() {
        return entityData.get(COMPACTED);
    }

    private static boolean canOccupy(ServerLevel level, ServerPlayer owner, BlockPos support) {
        BlockPos cell = support.above();
        boolean loaded = level.isInWorldBounds(cell) && level.isLoaded(cell) && level.isLoaded(support)
                && level.getWorldBorder().isWithinBounds(cell);
        if (!loaded) {
            return MetalEarthRules.mayPlaceRidge(false, false, false, false, false);
        }
        boolean permitted = !owner.blockActionRestricted(level, cell, owner.gameMode.getGameModeForPlayer())
                && level.mayInteract(owner, cell);
        BlockState ground = level.getBlockState(support);
        BlockState space = level.getBlockState(cell);
        boolean air = ground.isFaceSturdy(level, support, Direction.UP)
                && space.isAir()
                && space.getFluidState().isEmpty()
                && space.getCollisionShape(level, cell).isEmpty();
        boolean livingInside = !level.getEntitiesOfClass(LivingEntity.class, new AABB(cell),
                living -> living.isAlive() && !living.isSpectator()).isEmpty();
        return MetalEarthRules.mayPlaceRidge(true, permitted, air, livingInside, false);
    }

    private static boolean canRenew(ServerLevel level, ServerPlayer owner, BlockPos support, RidgeSpace space) {
        if (support == null || space == null) {
            return MetalEarthRules.renewRidge(false, false, false, false, false, false, false, false);
        }
        BlockPos cell = support.above();
        boolean bounds = level.isInWorldBounds(cell) && level.isInWorldBounds(support)
                && level.getWorldBorder().isWithinBounds(cell);
        boolean permitted = false;
        if (space.readable() && bounds && owner.gameMode != null) {
            GameType mode = owner.gameMode.getGameModeForPlayer();
            permitted = mode != null
                    && !owner.blockActionRestricted(level, cell, mode)
                    && level.mayInteract(owner, cell);
        }
        return MetalEarthRules.renewRidge(canShape(level, owner), space.readable(), bounds, permitted,
                space.supportHolds(), space.solid(), space.liquid(), space.livingNearby());
    }

    private static boolean supportHolds(ServerLevel level, BlockPos support) {
        if (support == null || !level.isLoaded(support)) {
            return MetalEarthRules.groundHolds(false);
        }
        return MetalEarthRules.groundHolds(level.getBlockState(support).isFaceSturdy(level, support, Direction.UP));
    }

    private static String memberKey(UUID member) {
        return member == null ? "00000000-0000-0000-0000-000000000000" : member.toString();
    }

    private static RidgeSpace inspectSpace(ServerLevel level, BlockPos support) {
        if (level == null || support == null) {
            return RidgeSpace.unread();
        }
        BlockPos cell = support.above();
        if (!level.isLoaded(cell) || !level.isLoaded(support)) {
            return RidgeSpace.unread();
        }
        BlockState space = level.getBlockState(cell);
        boolean livingNearby = !level.getEntitiesOfClass(LivingEntity.class, new AABB(cell).inflate(0.25D),
                EarthRidgeHost::livingTouches).isEmpty();
        boolean occupied = MetalEarthRules.collisionOccupied(space.getCollisionShape(level, cell).isEmpty());
        return new RidgeSpace(true, supportHolds(level, support), occupied,
                space.liquid() || !space.getFluidState().isEmpty(), livingNearby);
    }

    private static boolean livingTouches(LivingEntity living) {
        return living.isAlive() && !living.isSpectator();
    }

    private record RidgeSpace(boolean readable, boolean supportHolds, boolean solid, boolean liquid,
                              boolean livingNearby) {
        private static RidgeSpace unread() {
            return new RidgeSpace(false, false, false, false, false);
        }
    }

    private static EarthRidgeHost find(ServerLevel level, BlockPos support) {
        BlockPos cell = support.above();
        if (!level.isLoaded(cell)) {
            return null;
        }
        AABB box = new AABB(cell).inflate(-0.125D);
        List<EarthRidgeHost> found = level.getEntitiesOfClass(EarthRidgeHost.class, box, entity -> {
            BlockPos at = entity.blockPosition();
            return entity.isAlive() && MetalEarthRules.sameRidgeCell(
                    cell.getX(), cell.getY(), cell.getZ(), at.getX(), at.getY(), at.getZ());
        });
        return found.isEmpty() ? null : found.get(0);
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        if (MetalEarthRules.trackOnServer(!level().isClientSide())) {
            EarthRidgeBook.track(this);
        }
    }

    @Override
    public void onRemovedFromWorld() {
        if (MetalEarthRules.trackOnServer(!level().isClientSide())) {
            EarthRidgeBook.forget(this);
        }
        super.onRemovedFromWorld();
    }

    @Override
    public void tick() {
        if (level().isClientSide()) {
            return;
        }
        if (!(level() instanceof ServerLevel server)) {
            discard();
            return;
        }
        BlockPos cell = blockPosition();
        BlockPos support = cell.below();
        boolean loaded = server.isLoaded(cell) && server.isLoaded(support);
        boolean temporary = WorldRules.allows(server, WorldRules.Flag.TEMP_TERRAIN);
        boolean timeUp = !ledger.live(server.getGameTime());
        RidgeSpace space = loaded ? inspectSpace(server, support) : RidgeSpace.unread();
        if (!MetalEarthRules.retainRidge(isAlive(), temporary, loaded, timeUp,
                space.supportHolds(), space.solid(), space.liquid(), space.livingNearby())) {
            discard();
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return isAlive();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return isAlive();
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        return attacker instanceof Player;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return isAlive() && source != null && source.getDirectEntity() != null
                && !(source.getEntity() instanceof Player);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return BODY;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(COMPACTED, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        discard();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
