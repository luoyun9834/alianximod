package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.network.PeachFlyingVisualPacket;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitSpec;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** 桃花命中体只负责占位表现和碰撞。木伤由调用方按片数另计。 */
final class PeachCastBodies {
    private PeachCastBodies() {
    }

    static TechniqueHitEntity shot(ServerLevel level, ServerPlayer player, Vec3 start, Vec3 direction,
                     double speed, double range, Vec3 side, PeachPetalTake.TakenFragment fragment) {
        TechniqueHitSpec spec = body(PeachCastBalance.FLYING, start, direction, 0.45d, 0.45d, 0.45d);
        spec.path = TechniqueHitSpec.Path.STRAIGHT;
        spec.speed = speed;
        spec.lifetime = Math.max(1, (int) Math.ceil(range / Math.max(0.05d, speed)));
        spec.burstOnImpact = true;
        spec.lockThisCast = PeachCastContext.current().entityLock();
        spec.visual = 0;
        long started = level.getGameTime();
        FlyingScatter listener = new FlyingScatter(level, player, fragment, direction, side, speed, started);
        spec.listenerFactory = () -> listener;
        TechniqueHitEntity[] published = new TechniqueHitEntity[1];
        spec.publishedHook = entity -> {
            published[0] = entity;
            listener.bind(entity);
        };
        TechniqueHitSpec.spawnFramed(level, player, spec);
        return published[0];
    }

    private static final class FlyingScatter implements TechniqueHitSpec.BlockHitListener {
        private final ServerLevel level;
        private final ServerPlayer player;
        private final PeachPetalTake.TakenFragment fragment;
        private final Vec3 direction;
        private final Vec3 side;
        private final double speed;
        private final long started;
        private TechniqueHitEntity body;
        private boolean settled;

        private FlyingScatter(ServerLevel level, ServerPlayer player, PeachPetalTake.TakenFragment fragment,
                              Vec3 direction, Vec3 side, double speed, long started) {
            this.level = level;
            this.player = player;
            this.fragment = fragment;
            this.direction = direction;
            this.side = side;
            this.speed = speed;
            this.started = started;
        }

        private void bind(TechniqueHitEntity body) {
            this.body = body;
        }

        @Override
        public void onHit(LivingEntity target) {
            if (this.body == null || target == null) {
                return;
            }
            Vec3 point = this.body.lastContactPoint();
            Vec3 normal = this.body.lastContactNormal();
            if (point == null) {
                point = contactOn(target, this.body.previousPosition(), this.body.position());
            }
            if (normal == null || normal.lengthSqr() < 1.0E-8d) {
                normal = surfaceNormal(target, point, this.direction);
            }
            finish(point == null ? this.body.position() : point, normal, true);
        }

        @Override
        public void onBlock(Vec3 point, Vec3 normal) {
            if (this.body == null) {
                return;
            }
            Vec3 face = normal == null || normal.lengthSqr() < 1.0E-8d ? this.direction.scale(-1.0d) : normal;
            finish(point == null ? this.body.position() : point, face, true);
        }

        @Override
        public void onExpire(Vec3 position) {
            if (this.body == null) {
                return;
            }
            Vec3 remembered = this.body.lastContactPoint();
            Vec3 rememberedNormal = this.body.lastContactNormal();
            boolean impact = remembered != null;
            Vec3 point = impact ? remembered : position == null ? this.body.position() : position;
            Vec3 face = rememberedNormal != null && rememberedNormal.lengthSqr() > 1.0E-8d
                    ? rememberedNormal : this.direction.scale(-1.0d);
            finish(point, face, impact);
        }

        private void finish(Vec3 point, Vec3 normal, boolean impact) {
            if (this.settled || this.body == null) {
                return;
            }
            this.settled = true;
            PeachFlyingVisualPacket.send(this.player, this.body, new PeachFlyingVisualPacket(
                    impact ? PeachFlyingVisualPacket.IMPACT : PeachFlyingVisualPacket.MISS,
                    this.body.getUUID(), this.body.getId(), this.fragment.fragmentId(), this.fragment.pieces(),
                    this.fragment.lotIndex(), this.fragment.intervalLow(), this.fragment.intervalHigh(),
                    this.fragment.capacityUnits(), this.fragment.layoutKnown(), this.fragment.position(),
                    this.fragment.normal(), this.fragment.supportHalfAcross(), this.fragment.supportHalfAlong(),
                    this.body.origin(), this.direction, this.side, this.speed, this.body.lifetime(), this.started,
                    point, normal, this.level.getGameTime(), this.fragment.layoutRootId()));
        }

        private static Vec3 contactOn(LivingEntity target, Vec3 from, Vec3 to) {
            AABB bounds = target.getBoundingBox();
            if (bounds == null) {
                return target.position();
            }
            if (from != null && to != null) {
                Optional<Vec3> clipped = bounds.clip(from, to);
                if (clipped.isPresent()) {
                    return clipped.get();
                }
                if (bounds.contains(from)) {
                    return from;
                }
            }
            return bounds.getCenter();
        }

        private static Vec3 surfaceNormal(LivingEntity target, Vec3 point, Vec3 direction) {
            AABB bounds = target.getBoundingBox();
            if (bounds != null && point != null) {
                double[] gaps = {
                        Math.abs(point.x - bounds.minX), Math.abs(bounds.maxX - point.x),
                        Math.abs(point.y - bounds.minY), Math.abs(bounds.maxY - point.y),
                        Math.abs(point.z - bounds.minZ), Math.abs(bounds.maxZ - point.z)
                };
                Vec3[] faces = {
                        new Vec3(-1.0d, 0.0d, 0.0d), new Vec3(1.0d, 0.0d, 0.0d),
                        new Vec3(0.0d, -1.0d, 0.0d), new Vec3(0.0d, 1.0d, 0.0d),
                        new Vec3(0.0d, 0.0d, -1.0d), new Vec3(0.0d, 0.0d, 1.0d)
                };
                int nearest = 0;
                for (int index = 1; index < gaps.length; index++) {
                    if (gaps[index] < gaps[nearest]) {
                        nearest = index;
                    }
                }
                if (gaps[nearest] <= 0.08d) {
                    return faces[nearest];
                }
            }
            return direction == null || direction.lengthSqr() < 1.0E-8d
                    ? new Vec3(0.0d, 0.0d, -1.0d) : direction.normalize().scale(-1.0d);
        }
    }

    static void wave(ServerLevel level, ServerPlayer player, Vec3 start, Vec3 direction,
                     double speed, double reach, double width, int petalPieces, int waveIndex) {
        wave(level, player, null, start, direction, speed, reach, width, petalPieces, waveIndex);
    }

    static void wave(ServerLevel level, ServerPlayer player, java.util.UUID waveId, Vec3 start, Vec3 direction,
                     double speed, double reach, double width, int petalPieces, int waveIndex) {
        TechniqueHitSpec spec = body(PeachCastBalance.CRIMSON, start, direction, 1.4d, width, 1.2d);
        spec.path = TechniqueHitSpec.Path.STRAIGHT;
        spec.speed = speed;
        spec.lifetime = Math.max(1, (int) Math.ceil(reach / Math.max(0.05d, speed)));
        spec.explicitObb = true;
        spec.retainAfterEntityHit = true;
        spec.listener = new TechniqueHitSpec.HitListener() {
            @Override
            public void onHit(LivingEntity target) {
                PeachCastRuntime.noteWaveHit(player, waveId, target, waveIndex, petalPieces);
            }

            @Override
            public void onExpire(Vec3 position) {
            }
        };
        TechniqueHitSpec.spawnFramed(level, player, spec);
    }

    static void returning(ServerLevel level, ServerPlayer player, Vec3 origin, Vec3 direction,
                          double reach, double width, int life) {
        TechniqueHitSpec spec = body(PeachCastBalance.RETURNING,
                origin.add(direction.scale(reach * 0.5d)), direction, reach, width, 1.6d);
        spec.path = TechniqueHitSpec.Path.STILL_AIM;
        spec.centered = true;
        spec.explicitObb = true;
        spec.lifetime = Math.max(1, life);
        spec.speed = 0.0d;
        spec.retainAfterEntityHit = true;
        TechniqueHitSpec.spawnFramed(level, player, spec);
    }

    static double speed() {
        return PeachCastBalance.size(PeachCastBalance.FLYING, BalanceKeys.MOTION_SPEED,
                PeachCastBalance.DEFAULT_FLYING_SPEED);
    }

    static void petals(ServerLevel level, Vec3 position, int count, double spread) {
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, position.x, position.y, position.z,
                count, spread, spread * 0.4d, spread, 0.01d);
    }

    private static TechniqueHitSpec body(String techniqueId, Vec3 start, Vec3 direction,
                                         double length, double width, double height) {
        TechniqueHitSpec spec = new TechniqueHitSpec();
        spec.techniqueId = techniqueId;
        spec.start = start;
        spec.anchor = start;
        spec.aim = direction;
        spec.length = length;
        spec.width = width;
        spec.height = height;
        spec.boxSize = new Vec3(length, height, width);
        spec.suppressRootSettle = true;
        spec.visual = 1;
        spec.listener = new TechniqueHitSpec.HitListener() {
            @Override
            public void onHit(LivingEntity target) {
                if (target.level() instanceof ServerLevel server
                        && !PeachCastBalance.FLYING.equals(techniqueId)) {
                    petals(server, target.getBoundingBox().getCenter(), 4, 0.15d);
                }
            }

            @Override
            public void onExpire(Vec3 position) {
            }
        };
        return spec;
    }
}
