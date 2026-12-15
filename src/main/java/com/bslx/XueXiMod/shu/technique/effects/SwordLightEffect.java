package com.bslx.XueXiMod.shu.technique.effects;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.TechniqueCastContext;
import com.bslx.XueXiMod.shu.technique.TechniqueEffect;
import com.bslx.XueXiMod.shu.technique.release.chain.PiercingQuota;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitSpec;
import com.bslx.XueXiMod.shu.technique.release.sword.SwordLightPierce;
import com.bslx.XueXiMod.shu.technique.release.sword.PierceTrajectory;
import com.bslx.XueXiMod.shu.technique.release.sword.SwordLightProfile;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneCastGeometry;
import com.bslx.XueXiMod.animation.runtime.ActionRuntime;
import com.bslx.XueXiMod.shu.technique.release.castpose.DaojueCastPose;
import com.bslx.XueXiMod.shu.ModSounds;
import com.bslx.XueXiMod.visual.sword.FlyingEdgeV2Layout;
import com.bslx.XueXiMod.visual.sword.CondensedEdgeV8Layout;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 飞锋和凝锋共用的直线剑光。
 * 每次发布都重读当时主手和准星；宽高写入命中规格并交给尺寸扫掠。
 */
public final class SwordLightEffect implements TechniqueEffect {
    public static final ResourceLocation HAND_ID = ResourceLocation.fromNamespaceAndPath(
            "xueximod", "condensed_edge_v8_hand");

    /** 后续注册统一调用。飞锋和凝锋各自声明宽高，不新增全局键。 */
    public static void declareBalance() {
        SwordLightProfile.declareBalance();
    }

    @Override
    public void execute(ServerPlayer player, Technique technique, ItemStack weapon, TechniqueCastContext cast) {
        if (player == null || technique == null || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        SwordLightProfile profile = SwordLightProfile.of(technique.getId());
        if (profile == null || !swordReady(player, technique.getId())) {
            return;
        }
        Vec3 aim = SwordLightProfile.currentAim(player);
        TechniqueHitSpec spec = new TechniqueHitSpec();
        spec.techniqueId = technique.getId();
        spec.path = TechniqueHitSpec.Path.STRAIGHT;
        spec.motion = TechniqueHitSpec.Motion.PROJECTILE;
        spec.speed = SwordLightProfile.SPEED_BLOCKS_PER_TICK;
        spec.lifetime = SwordLightProfile.SWEEP_TICKS;
        spec.length = SwordLightProfile.RANGE_BLOCKS;
        spec.width = profile.widthBlocks();
        spec.height = profile.heightBlocks();
        spec.explicitObb = true;
        spec.clipsSolids = true;
        spec.earliestSweep = true;
        spec.respectLanding = true;
        spec.sizedSweep = true;
        spec.sweepPasses = SwordLightProfile.SWEEP_TICKS;
        PierceTrajectory trajectory = SwordLightPierce.trajectory();
        spec.pierceQuota = SwordLightPierce.current();
        if (spec.pierceQuota != null) {
            spec.retainAfterEntityHit = true;
            spec.pierceQuotaFactory = entityCopy -> SwordLightPierce.supplied(new PierceTrajectory(
                    trajectory == null ? 0 : trajectory.hostSlot(),
                    trajectory == null ? 0 : trajectory.parentCopy(),
                    trajectory == null ? 0 : trajectory.childCopy(),
                    entityCopy));
        }
        spec.lockThisCast = false;
        spec.dropThisCast = false;
        spec.start = player.getEyePosition();
        spec.aim = aim;
        boolean condensed = SwordLightProfile.CONDENSED_EDGE_ID.equals(technique.getId());
        spec.visual = condensed ? CondensedEdgeV8Layout.VISUAL
                : SwordLightProfile.FLYING_EDGE_ID.equals(technique.getId()) ? FlyingEdgeV2Layout.VISUAL : 1;
        if (condensed) {
            DaojueCastPose.keepSpecial();
            try {
                ActionRuntime.play(player, HAND_ID, 1.0F, false, player.getYRot(), null);
            } catch (RuntimeException ignored) {
                // 手势失败不取消已经准备的剑光
            }
            spec.publishedHook = spawned -> {
                Vec3 origin = spawned.origin();
                if (origin != null) {
                    level.playSound(null, origin.x, origin.y, origin.z,
                            ModSounds.CONDENSED_EDGE_RELEASE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
                }
                spawned.bindRemoval(removed -> {
                    if (removed.level() instanceof ServerLevel removedLevel && !removedLevel.isClientSide()) {
                        removedLevel.playSound(null, removed.getX(), removed.getY(), removed.getZ(),
                                ModSounds.CONDENSED_EDGE_CUTOFF.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
                    }
                });
            };
        }
        TechniqueHitSpec.spawn(level, player, spec);
    }

    private static boolean swordReady(ServerPlayer player, String techniqueId) {
        if (CloneCastGeometry.frozenResponse() != null) {
            return true;
        }
        return SwordLightProfile.heldSwordReady(player, techniqueId);
    }
}
