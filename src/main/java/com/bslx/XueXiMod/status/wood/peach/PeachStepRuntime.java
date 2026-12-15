package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.shu.technique.effects.PeachStepMotion;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneCastGeometry;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitSpec;
import com.bslx.XueXiMod.playeranim.PeachSnapPlayerAnim;
import com.bslx.XueXiMod.status.wood.resource.ResourceOrigin;
import com.bslx.XueXiMod.training.TrainingDamage;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static com.bslx.XueXiMod.status.wood.peach.PeachCastBalance.*;

/** 位移在斩击或整批落英发布成功后执行，费用和冷却由条件段统一提交。 */
public final class PeachStepRuntime {
    public static final int SLASH_LIFETIME = 4;
    private static final double SURFACE_EPSILON = 1.0E-5d;

    private PeachStepRuntime() {
    }

    public static boolean castSnap(ServerPlayer caster, UUID operationId) {
        if (!PeachCastSupport.ready(caster, SNAP)) {
            return false;
        }
        ServerLevel level = caster.serverLevel();
        CloneCastGeometry geometry = CloneCastGeometry.frozenResponse();
        Vec3 facing = geometry == null ? PeachStepMotion.facing(caster) : flatLook(geometry.lookUnit());
        double step = caster.onGround() ? amount(SNAP, STEP_DISTANCE, DEFAULT_STEP_DISTANCE)
                : amount(SNAP, AIR_STEP_DISTANCE, DEFAULT_AIR_STEP_DISTANCE);
        Vec3 destination = geometry == null
                ? PeachStepMotion.destination(caster, facing, step) : geometry.feetPosition();
        PeachCastContext context = PeachCastContext.current();
        Vec3 origin = context.anchor() == null ? destination : context.anchor();
        float directDamage = SpecialBalance.contributed(SNAP, DEFAULT_SNAP_DAMAGE);
        float damage = directDamage + Math.max(0.0F, context.contactDamage());

        TechniqueHitSpec slash = new TechniqueHitSpec();
        slash.techniqueId = SNAP;
        slash.motion = TechniqueHitSpec.Motion.SWING;
        slash.path = TechniqueHitSpec.Path.STILL_AIM;
        slash.aim = facing;
        slash.anchor = origin.add(0.0d, 0.5d, 0.0d);
        slash.length = 3.0d;
        slash.width = context.scale(size(SNAP, SLASH_WIDTH, DEFAULT_SLASH_WIDTH));
        slash.height = 1.0d;
        slash.explicitObb = true;
        slash.speed = 0.0d;
        slash.lifetime = SLASH_LIFETIME;
        slash.fixedLifetime = true;
        slash.suppressRootSettle = true;
        slash.listener = new PeachSnapBlossom(caster, operationId, damage, directDamage,
                TrainingDamage.currentCastId());
        if (TechniqueHitSpec.spawnFramed(level, caster, slash).accepted() == 0) {
            return false;
        }
        if (geometry == null) {
            PeachStepMotion.move(caster, destination);
        }
        PeachSnapPlayerAnim.play(caster);
        Vec3 center = slash.anchor.add(facing.scale(slash.length * 0.5d));
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 1.0f, 1.0f);
        return true;
    }

    private static Vec3 flatLook(Vec3 look) {
        Vec3 flat = look == null ? Vec3.ZERO : new Vec3(look.x, 0.0D, look.z);
        if (flat.lengthSqr() < 1.0E-8D) {
            return new Vec3(0.0D, 0.0D, 1.0D);
        }
        return flat.normalize();
    }

    public static boolean castStartled(ServerPlayer caster) {
        if (!PeachCastSupport.ready(caster, STARTLED)) {
            return false;
        }
        ServerLevel level = caster.serverLevel();
        double tolerance = amount(STARTLED, GROUND_TOLERANCE, DEFAULT_GROUND_TOLERANCE);
        Vec3 ground = groundBelow(caster, tolerance);
        if (ground == null) {
            return false;
        }
        Vec3 direction = PeachStepMotion.slideDirection(caster);
        Vec3 destination = PeachStepMotion.destination(caster, direction,
                amount(STARTLED, SLIDE_DISTANCE, DEFAULT_SLIDE_DISTANCE));
        int lots = count(STARTLED, FALLEN_LOTS, DEFAULT_STARTLED_LOTS);
        int lower = count(STARTLED, LOWER_PETALS, DEFAULT_STARTLED_LOWER_PETALS);
        int upper = Math.max(lower, count(STARTLED, UPPER_PETALS, DEFAULT_STARTLED_UPPER_PETALS));
        int life = count(STARTLED, FALLEN_LIFE, DEFAULT_FALLEN_LIFE);
        List<Integer> pieces = new ArrayList<>(lots);
        for (int index = 0; index < lots; index++) {
            pieces.add(lower + level.random.nextInt(upper - lower + 1));
        }
        if (!PeachPetalPublish.publish(caster, level, Collections.nCopies(lots, ground),
                pieces, life, ResourceOrigin.ENHANCED, 0)) {
            return false;
        }
        PeachStepMotion.move(caster, destination);
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, ground.x, ground.y + 0.2d, ground.z,
                8, 0.3d, 0.1d, 0.3d, 0.02d);
        return true;
    }

    /** 只量脚下碰撞顶面的实际落差。查询盒外延包含两端，结算不吃显示偏移和查询余量。 */
    static Vec3 groundBelow(LivingEntity entity, double tolerance) {
        Vec3 feet = entity.position();
        AABB column = new AABB(feet, feet.subtract(0.0d, tolerance, 0.0d)).inflate(SURFACE_EPSILON);
        double surface = Double.NEGATIVE_INFINITY;
        for (VoxelShape collision : entity.level().getBlockCollisions(entity, column)) {
            for (AABB box : collision.toAabbs()) {
                if (feet.x < box.minX || feet.x > box.maxX || feet.z < box.minZ || feet.z > box.maxZ) {
                    continue;
                }
                double drop = feet.y - box.maxY;
                if (drop >= -1.0E-8d && drop <= tolerance + 1.0E-8d) {
                    surface = Math.max(surface, box.maxY);
                }
            }
        }
        return Double.isFinite(surface) ? new Vec3(feet.x, surface + 0.01d, feet.z) : null;
    }
}
