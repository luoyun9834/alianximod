package com.bslx.XueXiMod.client.action.spacecut;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;

import com.bslx.XueXiMod.animation.runtime.ActionRegistry;
import com.bslx.XueXiMod.animation.runtime.ActionStatus;
import com.bslx.XueXiMod.animation.runtime.OriginalHumanoid;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionBinding;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionCatalog;
import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

/**
 * 客户端重载后的骨骼绑定。坏掉的一条只停用自己，不撤掉同索引里的其他动作。
 */
public final class SkeletalPoseLibrary {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final float PALM_TOLERANCE = 0.05F;
    private static volatile Publication publication = Publication.empty();

    private SkeletalPoseLibrary() {
    }

    public static void publish(ResourceProvider resources) {
        if (resources == null) {
            publication = Publication.empty();
            return;
        }
        Map<ResourceLocation, SkeletalPoseBinding> accepted = new LinkedHashMap<>();
        Map<ResourceLocation, String> rejected = new LinkedHashMap<>();
        for (ActionStatus status : ActionRegistry.statuses()) {
            if (status == null || !"skeletal".equals(status.categoryText())) {
                continue;
            }
            SkeletalActionBinding action = SkeletalActionCatalog.binding(status.actionId());
            if (action == null) {
                rejected.put(status.actionId(), "registered skeletal action has no binding");
                continue;
            }
            try {
                SkeletalPoseBinding pose = SkeletalPoseBinding.read(action, resources);
                if (OriginalHumanoid.SPACE_CUT_ID.equals(action.actionId()) && !acceptsSpaceCutStart(pose)) {
                    throw new IllegalArgumentException("space cut start palm differs from the confirmed frame");
                }
                if (com.bslx.XueXiMod.animation.runtime.DaojueActionIds.matches(action.actionId())
                        && !acceptsDaojueRest(pose)) {
                    throw new IllegalArgumentException("daojue rest pose differs from the confirmed frame");
                }
                if (com.bslx.XueXiMod.animation.runtime.GuidedReleaseActionIds.matches(action.actionId())
                        && !acceptsGuidedRest(pose)) {
                    throw new IllegalArgumentException("guided release rest pose differs from the confirmed frame");
                }
                accepted.put(action.actionId(), pose);
            } catch (RuntimeException failure) {
                rejected.put(action.actionId(), failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage());
                LOGGER.info("骨骼动作没有绑定：{}，{}", action.actionId(), failure.toString());
            }
        }
        publication = new Publication(Map.copyOf(accepted), Map.copyOf(rejected));
    }

    public static SkeletalPoseBinding binding(ResourceLocation actionId) {
        return actionId == null ? null : publication.bindings.get(actionId);
    }

    public static boolean bound(ResourceLocation actionId) {
        return binding(actionId) != null;
    }

    public static String rejection(ResourceLocation actionId) {
        return actionId == null ? "" : publication.rejections.getOrDefault(actionId, "");
    }

    public static void clear() {
        publication = Publication.empty();
    }

    private static boolean acceptsSpaceCutStart(SkeletalPoseBinding binding) {
        SkeletalPoseSolver.SolvedBone palm = SkeletalPoseSolver.solve(binding, "SwordHand", 0.0F);
        float errorX = palm.worldX() - 5.3F;
        float errorY = palm.worldY() - 15.5F;
        float errorZ = palm.worldZ() - (-3.6F);
        float error = (float) Math.sqrt(errorX * errorX + errorY * errorY + errorZ * errorZ);
        return error <= PALM_TOLERANCE;
    }

    /** 道诀没有独立剑骨。前臂和手必须留在上臂局部原点，避免再转一次手臂。 */
    private static boolean acceptsDaojueRest(SkeletalPoseBinding binding) {
        return neutral(binding, "ForearmRight") && neutral(binding, "ForearmLeft") && neutral(binding, "SwordHand");
    }

    /** 引导前臂和手也留在上臂局部原点，避免玩家父骨再转一次。 */
    private static boolean acceptsGuidedRest(SkeletalPoseBinding binding) {
        return neutral(binding, "ForearmRight") && neutral(binding, "ForearmLeft") && neutral(binding, "SwordHand");
    }

    private static boolean neutral(SkeletalPoseBinding binding, String boneName) {
        SkeletalPoseBinding.BoneTrack track = binding.boneTrack(boneName);
        float[] rotation = track.sampleRotation(0.0F);
        float[] position = track.samplePosition(0.0F);
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(rotation[axis]) > PALM_TOLERANCE || Math.abs(position[axis]) > PALM_TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    private record Publication(
            Map<ResourceLocation, SkeletalPoseBinding> bindings,
            Map<ResourceLocation, String> rejections) {
        private static Publication empty() {
            return new Publication(Map.of(), Map.of());
        }
    }
}
