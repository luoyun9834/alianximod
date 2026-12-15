package com.bslx.XueXiMod.animation.runtime;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.resources.ResourceLocation;

/**
 * 一条随模组分发的骨骼动作。动作 ID、骨架、轨道和时钟都来自数据，播放器不按具体动作分支。
 */
public final class SkeletalActionBinding {
    public static final String HAND_RIGHT = "right";
    public static final String HAND_LEFT = "left";
    public static final String MOUNT_RIGHT_PALM = "right-palm";

    private final ResourceLocation actionId;
    private final String armatureName;
    private final ResourceLocation trackLocation;
    private final float durationSeconds;
    private final boolean loopingDefault;
    private final float blendSeconds;
    private final List<ActionDefinition.TimeNotice> notices;
    private final String handSide;
    private final String mountPoint;
    private final String originLabel;

    private SkeletalActionBinding(
            ResourceLocation actionId,
            String armatureName,
            ResourceLocation trackLocation,
            float durationSeconds,
            boolean loopingDefault,
            float blendSeconds,
            List<ActionDefinition.TimeNotice> notices,
            String handSide,
            String mountPoint,
            String originLabel) {
        this.actionId = actionId;
        this.armatureName = armatureName;
        this.trackLocation = trackLocation;
        this.durationSeconds = durationSeconds;
        this.loopingDefault = loopingDefault;
        this.blendSeconds = blendSeconds;
        this.notices = List.copyOf(notices);
        this.handSide = handSide;
        this.mountPoint = mountPoint;
        this.originLabel = originLabel;
    }

    public static SkeletalActionBinding read(Map<String, Object> fields, ResourceLocation trackLocation) {
        if (fields == null || trackLocation == null) {
            throw new IllegalArgumentException("skeletal action entry is missing");
        }
        ResourceLocation actionId = location(text(fields, "action"), "action");
        String armatureName = text(fields, "armature");
        if (armatureName.isBlank() || armatureName.length() > 96) {
            throw new IllegalArgumentException("armature name is missing");
        }
        float durationSeconds = finite(fields, "duration", true);
        boolean loopingDefault = flag(fields, "loop");
        if (loopingDefault && !DaojueActionIds.loops(actionId) && !GuidedReleaseActionIds.loops(actionId)) {
            throw new IllegalArgumentException("skeletal action cannot loop");
        }
        float blendSeconds = finite(fields, "blend", false);
        if (blendSeconds > 2.0F) {
            throw new IllegalArgumentException("blend duration is outside the supported range");
        }
        String handSide = text(fields, "hand");
        if (!HAND_RIGHT.equals(handSide) && !HAND_LEFT.equals(handSide)) {
            throw new IllegalArgumentException("hand side is unsupported");
        }
        String mountPoint = text(fields, "mount");
        if (!MOUNT_RIGHT_PALM.equals(mountPoint)) {
            throw new IllegalArgumentException("mount point is unsupported");
        }
        String originLabel = text(fields, "origin");
        if (originLabel.isBlank() || originLabel.length() > 160) {
            throw new IllegalArgumentException("action origin is missing");
        }
        return new SkeletalActionBinding(
                actionId,
                armatureName,
                trackLocation,
                durationSeconds,
                loopingDefault,
                blendSeconds,
                notices(fields.get("notices"), durationSeconds),
                handSide,
                mountPoint,
                originLabel);
    }

    public ResourceLocation actionId() {
        return this.actionId;
    }

    public String armatureName() {
        return this.armatureName;
    }

    public ResourceLocation trackLocation() {
        return this.trackLocation;
    }

    public float durationSeconds() {
        return this.durationSeconds;
    }

    public boolean loopingDefault() {
        return this.loopingDefault;
    }

    public float blendSeconds() {
        return this.blendSeconds;
    }

    public List<ActionDefinition.TimeNotice> notices() {
        return this.notices;
    }

    public String handSide() {
        return this.handSide;
    }

    public String mountPoint() {
        return this.mountPoint;
    }

    public String originLabel() {
        return this.originLabel;
    }

    public boolean rightPalmMount() {
        return HAND_RIGHT.equals(this.handSide) && MOUNT_RIGHT_PALM.equals(this.mountPoint);
    }

    public boolean supportedArmature() {
        return OriginalHumanoid.ARMATURE_NAME.equals(this.armatureName);
    }

    public ActionDefinition definition() {
        return new ActionDefinition(
                this.actionId,
                this.armatureName,
                this.durationSeconds,
                this.loopingDefault,
                this.blendSeconds,
                Set.of("Body", "Head", "ArmRight", "ArmLeft"),
                Set.of(ActionDefinition.Channel.ROTATION),
                this.notices,
                this.originLabel);
    }

    public static Map<String, Object> objectMap(Object value, String label) {
        if (!(value instanceof Map<?, ?> source)) {
            throw new IllegalArgumentException(label + " must be an object");
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            if (!(entry.getKey() instanceof String key) || key.isBlank()) {
                throw new IllegalArgumentException(label + " has an unnamed field");
            }
            fields.put(key, entry.getValue());
        }
        return fields;
    }

    private static List<ActionDefinition.TimeNotice> notices(Object value, float durationSeconds) {
        if (!(value instanceof List<?> source) || source.isEmpty()) {
            throw new IllegalArgumentException("visual notices are missing");
        }
        List<ActionDefinition.TimeNotice> notices = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Object entry : source) {
            Map<String, Object> fields = objectMap(entry, "notice");
            float seconds = finite(fields, "time", false);
            String noticeId = text(fields, "id");
            if (!seen.add(noticeId)) {
                throw new IllegalArgumentException("visual notice is repeated");
            }
            if (seconds > durationSeconds) {
                throw new IllegalArgumentException("notice time is past the action duration");
            }
            notices.add(new ActionDefinition.TimeNotice(seconds, noticeId));
        }
        return notices;
    }

    private static ResourceLocation location(String text, String label) {
        ResourceLocation parsed = ResourceLocation.tryParse(text);
        if (parsed == null) {
            throw new IllegalArgumentException(label + " is not a resource location");
        }
        return parsed;
    }

    private static String text(Map<String, Object> fields, String key) {
        Object value = fields.get(key);
        if (!(value instanceof String text)) {
            throw new IllegalArgumentException(key + " must be text");
        }
        return text.trim();
    }

    private static boolean flag(Map<String, Object> fields, String key) {
        Object value = fields.get(key);
        if (!(value instanceof Boolean flag)) {
            throw new IllegalArgumentException(key + " must be true or false");
        }
        return flag;
    }

    private static float finite(Map<String, Object> fields, String key, boolean positive) {
        Object value = fields.get(key);
        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException(key + " must be a number");
        }
        float parsed = number.floatValue();
        if (!Float.isFinite(parsed) || parsed < 0.0F || (positive && parsed <= 0.0F)) {
            throw new IllegalArgumentException(key + " is outside the supported range");
        }
        return parsed;
    }
}
