package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.shu.technique.release.WeepingCurtain;
import com.bslx.XueXiMod.shu.technique.release.WaterSegment;
import com.bslx.XueXiMod.shu.technique.release.WeepingSettings;
import com.bslx.XueXiMod.status.WetnessState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 道长专用垂丝。不保存，客户端只同步几何、朝向和年龄。
 * 注册名约定为 {@code daozhang_water_curtain}，类型由主作者挂到 {@code DaozhangTypes.WATER_CURTAIN}。
 */
public class DaozhangWaterCurtainEntity extends Entity {
    private static final EntityDataAccessor<Float> ACROSS =
            SynchedEntityData.defineId(DaozhangWaterCurtainEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> THICK =
            SynchedEntityData.defineId(DaozhangWaterCurtainEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT =
            SynchedEntityData.defineId(DaozhangWaterCurtainEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> LIVED =
            SynchedEntityData.defineId(DaozhangWaterCurtainEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> FACING_X =
            SynchedEntityData.defineId(DaozhangWaterCurtainEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FACING_Z =
            SynchedEntityData.defineId(DaozhangWaterCurtainEntity.class, EntityDataSerializers.FLOAT);

    private UUID casterId;
    private Vec3 lip = Vec3.ZERO;
    private Vec3 facing = new Vec3(0.0D, 0.0D, 1.0D);
    private int reachLived;
    private int sagLived;
    private WaterSegment current = WaterSegment.EMPTY;
    private WaterSegment previous = WaterSegment.EMPTY;
    private WeepingSettings.FlowWindow flow = WeepingSettings.standard();
    private int lifeTicks = WeepingSettings.LIFETIME;
    private boolean stopped;
    private final Map<UUID, Integer> nextHit = new HashMap<>();
    private DaozhangCurtainDeflectionHost deflectionHost;

    public DaozhangWaterCurtainEntity(EntityType<? extends DaozhangWaterCurtainEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public DaozhangWaterCurtainEntity(ServerLevel level, DaozhangEntity caster, Vec3 mouth, Vec3 look) {
        this(DaozhangTypes.WATER_CURTAIN.get(), level);
        this.casterId = caster.getUUID();
        this.lip = finite(mouth) ? mouth : caster.getEyePosition();
        this.facing = horizontal(look);
        this.flow = DaozhangWaterConfig.curtainFlow();
        this.lifeTicks = DaozhangWaterConfig.curtainLifetime();
        this.setPos(this.lip.x, this.lip.y, this.lip.z);
        this.setYRot(yaw(this.facing));
        this.yRotO = this.getYRot();
        this.publishFacing(this.facing);
    }

    public UUID casterId() {
        return this.casterId;
    }

    public DaozhangEntity caster() {
        if (this.casterId == null || !(this.level() instanceof ServerLevel level)) {
            return null;
        }
        Entity found = level.getEntity(this.casterId);
        return found instanceof DaozhangEntity caster && caster.isAlive() ? caster : null;
    }

    public Vec3 lip() {
        return this.lip;
    }

    public Vec3 facing() {
        if (this.level().isClientSide()) {
            return this.syncedFacing();
        }
        return this.current.present() ? this.current.ahead() : this.facing;
    }

    public int livedTicks() {
        return this.entityData.get(LIVED);
    }

    public int lifetimeTicks() {
        return this.lifeTicks;
    }

    public double curtainAcross() {
        return this.entityData.get(ACROSS);
    }

    public double curtainHeight() {
        return this.entityData.get(HEIGHT);
    }

    public WaterSegment currentSegment() {
        return this.current;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(ACROSS, (float) DaozhangWaterConfig.CURTAIN_WIDTH);
        this.entityData.define(THICK, (float) DaozhangWaterConfig.CURTAIN_THICKNESS);
        this.entityData.define(HEIGHT, 0.0F);
        this.entityData.define(LIVED, 0);
        this.entityData.define(FACING_X, 0.0F);
        this.entityData.define(FACING_Z, 1.0F);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }
        int lived = this.livedTicks();
        if (lived >= this.lifetimeTicks() || this.stopped || this.caster() == null) {
            this.discard();
            return;
        }
        if (lived > 0) {
            this.advanceLip();
        }
        if (this.stopped) {
            this.discard();
            return;
        }
        this.refreshWater();
        this.touchTargets();
        this.syncDeflection();
        this.entityData.set(LIVED, lived + 1);
    }

    void refreshWater() {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        double across = DaozhangWaterConfig.curtainWidth();
        double thick = DaozhangWaterConfig.curtainThickness();
        if (this.current.present()) {
            across = this.current.across();
            thick = this.current.thick();
        }
        WeepingCurtain.FootClip clip = WeepingCurtain.probeTerrain(
                level, this.lip, this.facing, across, thick, this.flow.fallLimit());
        if (clip.sourceInside() || clip.overBudget()) {
            this.stopped = true;
            return;
        }
        this.previous = this.current;
        this.current = WeepingCurtain.segmentFor(clip, this.lip, this.facing, across, thick,
                this.livedTicks(), this.lifetimeTicks(), this.flow);
        Vec3 center = this.current.center();
        this.setPos(center.x, center.y, center.z);
        this.facing = this.current.ahead();
        this.setYRot(yaw(this.facing));
        this.publishFacing(this.facing);
        this.entityData.set(ACROSS, (float) this.current.across());
        this.entityData.set(THICK, (float) this.current.thick());
        this.entityData.set(HEIGHT, (float) this.current.activeHeight());
        this.resize(this.current);
        if (WeepingCurtain.splashes(this.livedTicks(), clip, this.current, this.flow.fillTicks())) {
            Vec3 splash = WeepingCurtain.footPoint(this.current);
            level.sendParticles(ParticleTypes.SPLASH, splash.x, splash.y, splash.z, 6, 0.15D, 0.05D, 0.15D, 0.02D);
        }
    }

    private void advanceLip() {
        int reachTicks = Math.max(DaozhangWaterConfig.curtainReachTicks(), 1);
        if (this.reachLived < reachTicks) {
            Vec3 step = this.facing.scale(DaozhangWaterConfig.curtainReach() / reachTicks);
            if (!this.lipCanMove(step)) {
                this.stopped = true;
                return;
            }
            this.lip = this.lip.add(step);
            this.reachLived++;
            return;
        }
        int sagTicks = Math.max(DaozhangWaterConfig.curtainSagTicks(), 1);
        if (this.sagLived < sagTicks) {
            Vec3 step = new Vec3(0.0D, -DaozhangWaterConfig.curtainSag() / sagTicks, 0.0D);
            if (!this.lipCanMove(step)) {
                this.stopped = true;
                return;
            }
            this.lip = this.lip.add(step);
            this.sagLived++;
        }
    }

    private boolean lipCanMove(Vec3 step) {
        if (!(this.level() instanceof ServerLevel level) || step == null) {
            return false;
        }
        Vec3 next = this.lip.add(step);
        BlockHitResult hit = level.clip(new ClipContext(this.lip, next, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        if (hit.getType() == HitResult.Type.BLOCK) {
            return false;
        }
        BlockPos cell = BlockPos.containing(next);
        BlockState state = level.getBlockState(cell);
        return state.getCollisionShape(level, cell).isEmpty();
    }

    private void touchTargets() {
        if (!this.current.present() || !(this.level() instanceof ServerLevel level)) {
            return;
        }
        DaozhangEntity caster = this.caster();
        if (caster == null) {
            return;
        }
        AABB query = bounds(this.current).inflate(1.0D);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, query, LivingEntity::isAlive)) {
            if (!caster.canHarmWithSpell(target) || !this.hits(target.getBoundingBox())) {
                continue;
            }
            if (DaozhangWaterCurtain.terrainBlocks(level, this.current, target.getBoundingBox(), target)) {
                continue;
            }
            int now = this.livedTicks();
            int ready = this.nextHit.getOrDefault(target.getUUID(), 0);
            if (now < ready) {
                continue;
            }
            this.nextHit.put(target.getUUID(), now + DaozhangWaterConfig.curtainHitInterval());
            if (DaozhangDamage.hit(level, this, caster, target, DaozhangWaterConfig.curtainDamage(), true)) {
                WetnessState.grant(target, DaozhangWaterConfig.curtainWetness());
            }
        }
    }

    private boolean hits(AABB body) {
        return DaozhangWaterCurtain.bodyHits(WeepingCurtain.FootClip.openAir(this.current.footDrop(), 0L),
                this.current, this.previous, body);
    }

    private void syncDeflection() {
        if (this.deflectionHost == null) {
            this.deflectionHost = new DaozhangCurtainDeflectionHost(this);
        }
        this.deflectionHost.sync();
    }

    private void resize(WaterSegment segment) {
        this.setBoundingBox(bounds(segment));
    }

    private static AABB bounds(WaterSegment segment) {
        Vec3 center = segment.center();
        double halfAcross = segment.across() * 0.5D;
        double halfThick = segment.thick() * 0.5D;
        double halfHeight = Math.max(segment.activeHeight(), 0.05D) * 0.5D;
        Vec3 ahead = segment.ahead();
        Vec3 right = new Vec3(ahead.z, 0.0D, -ahead.x);
        double reachX = Math.abs(ahead.x) * halfThick + Math.abs(right.x) * halfAcross;
        double reachZ = Math.abs(ahead.z) * halfThick + Math.abs(right.z) * halfAcross;
        return new AABB(
                center.x - reachX, center.y - halfHeight, center.z - reachZ,
                center.x + reachX, center.y + halfHeight, center.z + reachZ);
    }

    private void publishFacing(Vec3 ahead) {
        Vec3 flat = horizontal(ahead);
        this.entityData.set(FACING_X, (float) flat.x);
        this.entityData.set(FACING_Z, (float) flat.z);
    }

    private Vec3 syncedFacing() {
        Vec3 stored = horizontal(new Vec3(this.entityData.get(FACING_X), 0.0D, this.entityData.get(FACING_Z)));
        float turn = this.getYRot() * ((float) Math.PI / 180.0F);
        Vec3 fromYaw = new Vec3(-Mth.sin(turn), 0.0D, Mth.cos(turn));
        double storedLength = stored.x * stored.x + stored.z * stored.z;
        return storedLength > 1.0E-8 ? stored : fromYaw;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (this.deflectionHost != null) {
            this.deflectionHost.close();
            this.deflectionHost = null;
        }
        super.remove(reason);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.discard();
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

    @Override
    public boolean isPickable() {
        return false;
    }

    static float yaw(Vec3 ahead) {
        Vec3 flat = horizontal(ahead);
        return (float) (Mth.atan2(flat.z, flat.x) * (180.0D / Math.PI)) - 90.0F;
    }

    private static Vec3 horizontal(Vec3 look) {
        if (!finite(look)) {
            return new Vec3(0.0D, 0.0D, 1.0D);
        }
        double horizontal = look.x * look.x + look.z * look.z;
        if (horizontal < 1.0E-8) {
            return new Vec3(0.0D, 0.0D, 1.0D);
        }
        double inverse = 1.0D / Math.sqrt(horizontal);
        return new Vec3(look.x * inverse, 0.0D, look.z * inverse);
    }

    private static boolean finite(Vec3 point) {
        return point != null && Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }
}
