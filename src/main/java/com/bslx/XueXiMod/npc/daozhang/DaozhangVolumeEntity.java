package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.shu.technique.effects.WaterWaveEffect;
import com.bslx.XueXiMod.shu.technique.release.hitbox.SizedBoxHitbox;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 道长三剑和浪的独立范围。几何沿用玩家斩击，不进入玩家释放链，也不存档。 */
public class DaozhangVolumeEntity extends Entity {
    private static final EntityDataAccessor<Integer> DATA_ART =
            SynchedEntityData.defineId(DaozhangVolumeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_LENGTH =
            SynchedEntityData.defineId(DaozhangVolumeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_WIDTH =
            SynchedEntityData.defineId(DaozhangVolumeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_HEIGHT =
            SynchedEntityData.defineId(DaozhangVolumeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_YAW =
            SynchedEntityData.defineId(DaozhangVolumeEntity.class, EntityDataSerializers.FLOAT);

    private UUID casterId = new UUID(0L, 0L);
    private Vec3 forward = new Vec3(0.0D, 0.0D, 1.0D);
    private float damage;
    private double pushBlocks;
    private int lifeTicks = 4;
    private int lived;
    private final Set<UUID> struck = new HashSet<>();

    public DaozhangVolumeEntity(EntityType<? extends DaozhangVolumeEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public static boolean spawn(DaozhangEntity caster, ServerPlayer target, DaozhangArts art,
                                 DaozhangConfig.Snapshot snapshot) {
        if (!(caster.level() instanceof ServerLevel level) || target == null || art == null || !art.volume()) {
            return false;
        }
        Geometry geometry = geometry(caster, target, art, snapshot);
        if (!DaozhangCastSelection.volumeClear(level, geometry.center, geometry.forward,
                geometry.length, geometry.width, geometry.height)) {
            return false;
        }
        DaozhangVolumeEntity volume = new DaozhangVolumeEntity(DaozhangTypes.VOLUME.get(), level);
        volume.casterId = caster.getUUID();
        volume.forward = geometry.forward;
        volume.damage = geometry.damage;
        volume.pushBlocks = art == DaozhangArts.WAVE ? snapshot.wavePushBlocks() : 0.0D;
        volume.lifeTicks = snapshot.volumeLifeTicks();
        volume.setArt(art);
        volume.entityData.set(DATA_LENGTH, (float) geometry.length);
        volume.entityData.set(DATA_WIDTH, (float) geometry.width);
        volume.entityData.set(DATA_HEIGHT, (float) geometry.height);
        volume.entityData.set(DATA_YAW, yaw(geometry.forward));
        volume.setPos(geometry.center.x, geometry.center.y, geometry.center.z);
        volume.setYRot(yaw(geometry.forward));
        if (!level.addFreshEntity(volume)) {
            return false;
        }
        DaozhangDamage.bindTideMark(caster, volume);
        play(level, caster, art, geometry.center);
        return true;
    }

    public DaozhangArts art() {
        int ordinal = this.entityData.get(DATA_ART);
        DaozhangArts[] values = DaozhangArts.values();
        if (ordinal < 0 || ordinal >= values.length) {
            return DaozhangArts.THRUST;
        }
        return values[ordinal];
    }

    public float span() {
        return this.entityData.get(DATA_LENGTH);
    }

    public float breadth() {
        return this.entityData.get(DATA_WIDTH);
    }

    public float rise() {
        return this.entityData.get(DATA_HEIGHT);
    }

    public float facing() {
        return this.entityData.get(DATA_YAW);
    }

    public Vec3 facingVector() {
        float yaw = facing();
        double radians = Math.toRadians(yaw);
        return new Vec3(-Math.sin(radians), 0.0D, Math.cos(radians));
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_ART, DaozhangArts.THRUST.ordinal());
        this.entityData.define(DATA_LENGTH, 3.0F);
        this.entityData.define(DATA_WIDTH, 1.0F);
        this.entityData.define(DATA_HEIGHT, 1.0F);
        this.entityData.define(DATA_YAW, 0.0F);
    }

    @Override
    public void tick() {
        if (this.level().isClientSide) {
            if (this.art() == DaozhangArts.WAVE && (this.tickCount & 1) == 0) {
                this.level().addParticle(ParticleTypes.SPLASH, this.getX(), this.getY(), this.getZ(), 0.0D, 0.04D, 0.0D);
            }
            return;
        }
        this.lived++;
        if (!(this.level() instanceof ServerLevel level)) {
            this.discard();
            return;
        }
        Entity owner = level.getEntity(this.casterId);
        if (!(owner instanceof DaozhangEntity caster) || !caster.isAlive() || caster.isRemoved()) {
            this.discard();
            return;
        }
        sweep(level, caster);
        if (this.lived >= this.lifeTicks) {
            this.discard();
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.discard();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    private void sweep(ServerLevel level, DaozhangEntity caster) {
        double reach = Math.max(span(), breadth()) + 1.0D;
        AABB search = this.getBoundingBox().inflate(reach, Math.max(rise(), 1.0D), reach);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, search,
                living -> living != caster && living.isAlive() && !living.isSpectator());
        Vec3 center = this.position();
        for (LivingEntity target : targets) {
            if (this.struck.contains(target.getUUID())) {
                continue;
            }
            if (!SizedBoxHitbox.holdsBody(center, this.forward, span(), breadth(), rise(), target)) {
                continue;
            }
            if (!caster.canHarmWithSpell(target) || DaozhangCastSelection.blocked(level, caster, target)) {
                continue;
            }
            this.struck.add(target.getUUID());
            boolean waterBody = this.art() == DaozhangArts.WAVE;
            boolean accepted = DaozhangDamage.hit(level, this, caster, target, this.damage, waterBody);
            if (accepted && this.art() == DaozhangArts.WAVE) {
                WaterWaveEffect.shove(target, this.forward, this.pushBlocks);
            }
        }
    }

    private void setArt(DaozhangArts art) {
        this.entityData.set(DATA_ART, art.ordinal());
    }

    private static void play(ServerLevel level, DaozhangEntity caster, DaozhangArts art, Vec3 center) {
        if (art == DaozhangArts.WAVE) {
            level.playSound(null, center.x, center.y, center.z, SoundEvents.PLAYER_SPLASH, SoundSource.HOSTILE, 0.8F, 0.8F);
            level.sendParticles(ParticleTypes.SPLASH, center.x, center.y, center.z, 12, 0.6D, 0.15D, 0.6D, 0.02D);
            return;
        }
        if (art == DaozhangArts.VERTICAL) {
            level.playSound(null, caster.getX(), caster.getEyeY(), caster.getZ(),
                    SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 0.9F, 0.8F);
            for (int index = 0; index < 8; index++) {
                level.sendParticles(ParticleTypes.CRIT, center.x, center.y + (index - 4) * 0.15D, center.z,
                        1, 0.05D, 0.0D, 0.05D, 0.02D);
            }
            return;
        }
        level.playSound(null, caster.getX(), caster.getEyeY(), caster.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.9F, art == DaozhangArts.THRUST ? 1.2F : 1.0F);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    private static Vec3 look(DaozhangEntity caster, ServerPlayer target) {
        Vec3 toward = target.getEyePosition().subtract(caster.getEyePosition());
        if (toward.lengthSqr() < 1.0E-6D) {
            return caster.getLookAngle();
        }
        return toward.normalize();
    }

    static Geometry geometry(DaozhangEntity caster, ServerPlayer target, DaozhangArts art,
                             DaozhangConfig.Snapshot snapshot) {
        Vec3 flat = flat(look(caster, target));
        return switch (art) {
            case THRUST -> new Geometry(
                    caster.getEyePosition().add(flat.scale(snapshot.thrustLength() * 0.5D)),
                    flat, snapshot.thrustLength(), snapshot.thrustWidth(), snapshot.thrustHeight(), snapshot.thrustDamage());
            case HORIZONTAL -> new Geometry(
                    caster.getEyePosition().add(flat.scale(snapshot.horizontalLength() * 0.5D)),
                    flat, snapshot.horizontalLength(), snapshot.horizontalWidth(),
                    Math.max(snapshot.horizontalLength(), 1.0D), snapshot.horizontalDamage());
            case VERTICAL -> new Geometry(
                    caster.getEyePosition().add(flat.scale(snapshot.verticalLength() * 0.5D)),
                    flat, snapshot.verticalLength(), snapshot.verticalWidth(), snapshot.verticalHeight(), snapshot.verticalDamage());
            case WAVE -> new Geometry(
                    new Vec3(caster.getX(), caster.getY() + snapshot.waveHeight() * 0.5D, caster.getZ())
                            .add(flat.scale(snapshot.waveLength() * 0.5D)),
                    flat, snapshot.waveLength(), snapshot.waveWidth(), snapshot.waveHeight(), snapshot.waveDamage());
            default -> throw new IllegalArgumentException(art.name());
        };
    }

    private static Vec3 flat(Vec3 direction) {
        double span = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        if (span < 1.0E-4D) {
            return new Vec3(0.0D, 0.0D, 1.0D);
        }
        return new Vec3(direction.x / span, 0.0D, direction.z / span);
    }

    private static float yaw(Vec3 forward) {
        return (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
    }

    record Geometry(Vec3 center, Vec3 forward, double length, double width, double height, float damage) {
    }
}
