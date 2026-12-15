package com.bslx.XueXiMod.shu.technique.release.water;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.TechniqueCastContext;
import com.bslx.XueXiMod.shu.technique.TechniqueEffect;
import com.bslx.XueXiMod.shu.technique.release.CastFrame;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseBatch;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.ReleaseShape;
import com.bslx.XueXiMod.shu.technique.release.Trajectory;
import com.bslx.XueXiMod.shu.technique.release.entity.HostGroupContext;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitSpec;
import com.bslx.XueXiMod.shu.technique.release.payload.ObstacleBodies;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;
import java.util.UUID;

/** 水矢沿用通用水形规格，并给每一支单独记录穿水。 */
public final class WaterArrowEffect implements TechniqueEffect {
    @Override
    public void execute(ServerPlayer player, Technique technique, ItemStack weapon, TechniqueCastContext cast) {
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        if (definition == null || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (definition.barrier() != null || definition.domain() != null) {
            return;
        }
        if (definition.fieldRadius() > 0f) {
            if (definition.blocksMovement()) {
                Vec3 look = player.getLookAngle();
                Vec3 spot = player.getEyePosition().add(look.x * 2.0, -0.4, look.z * 2.0);
                ObstacleBodies.place(level, player, spot, 2.6, 2.2, definition.fieldLifetimeTicks());
            }
            return;
        }
        float thickness = definition.thickness() > 0.05f ? definition.thickness() : 0.45f;
        TechniqueHitSpec spec = new TechniqueHitSpec();
        spec.techniqueId = technique.getId();
        spec.lifetime = definition.lifetimeTicks();
        spec.speed = definition.speed();
        spec.visual = definition.bodyVisual();
        spec.functionId = definition.functionId();
        spec.lockThisCast = cast.lockThisCast();
        spec.dropThisCast = cast.dropThisCast() || definition.trajectory() == Trajectory.DROP;
        spec.length = thickness * definition.lengthScale();
        spec.width = thickness * definition.spanScale();
        spec.height = thickness;
        if (definition.shape() == ReleaseShape.SPHERE) {
            spec.length = thickness;
            spec.width = thickness;
            spec.height = thickness;
        }
        if (definition.liftStrength() > 0f && definition.speed() <= 0f) {
            Vec3 spot = aimedPoint(player);
            CastFrame frame = CastFrame.current();
            if (frame == null || !frame.overrideGeometry) {
                spec.anchor = spot;
                spec.start = spot;
            }
            spec.path = TechniqueHitSpec.Path.STILL_AIM;
            spec.centered = true;
        } else {
            spec.path = switch (definition.trajectory()) {
                case DROP -> TechniqueHitSpec.Path.DROP;
                case VORTEX -> TechniqueHitSpec.Path.VORTEX;
                case FUNCTION -> TechniqueHitSpec.Path.FUNCTION;
                case FOLLOW_LOOK -> TechniqueHitSpec.Path.FOLLOW;
                default -> TechniqueHitSpec.Path.STRAIGHT;
            };
        }
        if (definition.dedicatedInitialAim()) {
            Vec3 castLook = cast.getLook();
            if (castLook != null && castLook.lengthSqr() > 1.0E-8) {
                spec.aim = castLook.normalize();
            }
        }
        if (definition.usesArcBand()) {
            int beat = 0;
            if (definition.tracksBeatCycle()) {
                HostGroupContext group = HostGroupContext.current();
                if (group != null && group.hasBeatCandidate()) {
                    beat = group.beatCandidate();
                }
            }
            spec.arcDraft = ArcBandDraft.radialBlade(beat, definition.arcBandRadius(), definition.arcBandHalfWidth());
        }
        installWatch(spec, releaseIdentity(player));
        TechniqueHitSpec.spawn(level, player, spec);
    }

    private static UUID releaseIdentity(ServerPlayer player) {
        ReleaseBatch batch = ReleaseBatch.current();
        if (batch != null) {
            return batch.castId();
        }
        UUID openCast = com.bslx.XueXiMod.training.TrainingDamage.currentCastId();
        if (openCast != null) {
            return openCast;
        }
        return UUID.randomUUID();
    }

    private static void installWatch(TechniqueHitSpec spec, UUID releaseId) {
        TechniqueHitSpec.HitListenerFactory earlierFactory = spec.listenerFactory;
        TechniqueHitSpec.HitListener earlierListener = spec.listener;
        Consumer<TechniqueHitEntity> earlierHook = spec.publishedHook;
        PierceWatch[] staged = new PierceWatch[1];
        spec.listenerFactory = () -> {
            TechniqueHitSpec.HitListener earlier = earlierFactory == null ? earlierListener : earlierFactory.create();
            PierceWatch created = new PierceWatch(earlier);
            staged[0] = created;
            return created;
        };
        spec.publishedHook = spawned -> {
            PierceWatch created = staged[0];
            staged[0] = null;
            if (created != null) {
                created.attach(spawned);
                WaterArrowPierce.watch(spawned, releaseId);
            }
            if (earlierHook != null) {
                earlierHook.accept(spawned);
            }
        };
    }

    private static Vec3 aimedPoint(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 far = eye.add(player.getLookAngle().scale(24.0));
        BlockHitResult hit = player.level().clip(new ClipContext(
                eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.BLOCK) {
            return hit.getLocation();
        }
        return eye.add(player.getLookAngle().scale(6.0));
    }

    private static final class PierceWatch implements TechniqueHitSpec.HitListener,
            TechniqueHitSpec.BlockHitListener {
        private final TechniqueHitSpec.HitListener earlier;
        private TechniqueHitEntity arrow;

        private PierceWatch(TechniqueHitSpec.HitListener earlier) {
            this.earlier = earlier;
        }

        private void attach(TechniqueHitEntity arrow) {
            this.arrow = arrow;
        }

        @Override
        public void onHit(LivingEntity target) {
            if (this.earlier != null) {
                this.earlier.onHit(target);
            }
        }

        @Override
        public void onExpire(Vec3 position) {
            try {
                if (this.earlier != null) {
                    this.earlier.onExpire(position);
                }
            } finally {
                WaterArrowPierce.forget(this.arrow);
            }
        }

        @Override
        public void onBlock(Vec3 point, Vec3 normal) {
            if (this.earlier instanceof TechniqueHitSpec.BlockHitListener blockListener) {
                blockListener.onBlock(point, normal);
            }
        }
    }
}
