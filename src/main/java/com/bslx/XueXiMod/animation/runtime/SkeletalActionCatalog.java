package com.bslx.XueXiMod.animation.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.bslx.XueXiMod.animation.core.AnimationClip;
import com.bslx.XueXiMod.animation.core.JointTransform;
import com.bslx.XueXiMod.animation.core.Keyframe;
import com.bslx.XueXiMod.animation.core.TransformSheet;

import net.minecraft.resources.ResourceLocation;

/** 把版本化索引变成可播放定义和单位姿态时钟。真实骨骼曲线仍由客户端轨道绑定提供。 */
public final class SkeletalActionCatalog {
    private SkeletalActionCatalog() {
    }

    public static List<SkeletalActionBinding> load(InputStream index, SkeletalActionIndex.TrackProbe tracks) throws IOException {
        return SkeletalActionIndex.read(index, tracks);
    }

    public static void register(List<SkeletalActionBinding> bindings, String sourceLabel) {
        if (bindings == null || bindings.isEmpty()) {
            throw new IllegalArgumentException("skeletal action catalog is empty");
        }
        for (SkeletalActionBinding binding : bindings) {
            ActionDefinition definition = binding.definition();
            AnimationClip clip = clock(definition.durationSeconds());
            ActionRegistry.registerPlayable(definition, clip, new ActionStatus(
                    definition.actionId(),
                    ActionStatus.Availability.ORIGINAL,
                    binding.originLabel() + " 骨骼曲线在 " + binding.trackLocation() + "。",
                    definition.armatureName(),
                    sourceLabel == null ? "" : sourceLabel,
                    "",
                    "skeletal",
                    "",
                    definition.durationSeconds(),
                    "clock",
                    binding.trackLocation().toString(),
                    true));
        }
    }

    public static SkeletalActionBinding binding(ResourceLocation actionId) {
        ActionStatus status = ActionRegistry.status(actionId);
        if (status == null || !"skeletal".equals(status.categoryText()) || status.auxiliaryText().isBlank()) {
            return null;
        }
        ActionDefinition definition = ActionRegistry.definition(actionId);
        ResourceLocation trackLocation = ResourceLocation.tryParse(status.auxiliaryText());
        if (definition == null || trackLocation == null) {
            return null;
        }
        return SkeletalActionBinding.read(Map.of(
                "action", definition.actionId().toString(),
                "armature", definition.armatureName(),
                "duration", definition.durationSeconds(),
                "loop", definition.loopingDefault(),
                "blend", definition.blendSeconds(),
                "hand", SkeletalActionBinding.HAND_RIGHT,
                "mount", SkeletalActionBinding.MOUNT_RIGHT_PALM,
                "origin", definition.originLabel(),
                "notices", notices(definition)), trackLocation);
    }

    public static boolean registered(ResourceLocation actionId) {
        return binding(actionId) != null && ActionRegistry.clip(actionId) != null;
    }

    private static List<Map<String, Object>> notices(ActionDefinition definition) {
        List<Map<String, Object>> notices = new ArrayList<>();
        for (ActionDefinition.TimeNotice notice : definition.notices()) {
            notices.add(Map.of("time", notice.seconds(), "id", notice.noticeId()));
        }
        return notices;
    }

    private static AnimationClip clock(float durationSeconds) {
        AnimationClip clip = new AnimationClip();
        TransformSheet held = new TransformSheet(List.of(
                new Keyframe(0.0F, JointTransform.empty()),
                new Keyframe(durationSeconds, JointTransform.empty())));
        clip.addJointTransform("Root", held);
        clip.addJointTransform("Body", held);
        clip.addJointTransform("Head", held);
        clip.addJointTransform("ArmRight", held);
        clip.addJointTransform("ArmLeft", held);
        clip.setClipTime(durationSeconds);
        return clip;
    }
}

