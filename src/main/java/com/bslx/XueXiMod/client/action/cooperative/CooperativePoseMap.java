package com.bslx.XueXiMod.client.action.cooperative;

/**
 * 协同本体、玩家姿态分身和第一人称手部共用这一份部件位置与欧拉角。
 * 根偏航只留给渲染栈，不写进身体部件。
 */
public final class CooperativePoseMap {
    public enum Part {
        TORSO,
        HEAD,
        RIGHT_ARM,
        LEFT_ARM,
        RIGHT_LEG,
        LEFT_LEG
    }

    private static final float ARM_OUTSET = 5.0F;
    private static final float ARM_DROP = 2.0F;
    private static final float LEG_OUTSET = 1.9F;
    private static final float LEG_DROP = 12.0F;

    private CooperativePoseMap() {
    }

    public static float rootSpinRadians(CooperativePose pose) {
        if (pose == null) {
            return 0.0F;
        }
        return (float) Math.toRadians(-pose.rootYawDegrees() + pose.facingYawDegrees());
    }

    public static Placement placement(Part part, CooperativePose pose) {
        float across = 0.0F;
        float upward = 0.0F;
        if (part == Part.RIGHT_ARM) {
            across = -ARM_OUTSET;
            upward = ARM_DROP;
        } else if (part == Part.LEFT_ARM) {
            across = ARM_OUTSET;
            upward = ARM_DROP;
        } else if (part == Part.RIGHT_LEG) {
            across = -LEG_OUTSET;
            upward = LEG_DROP;
        } else if (part == Part.LEFT_LEG) {
            across = LEG_OUTSET;
            upward = LEG_DROP;
        }
        float pitch = 0.0F;
        float yaw = 0.0F;
        float roll = 0.0F;
        if (pose != null) {
            pitch = (float) Math.toRadians(-sourceX(pose, part));
            yaw = (float) Math.toRadians(-sourceY(pose, part));
            roll = (float) Math.toRadians(-sourceZ(pose, part));
        }
        return new Placement(across, upward, 0.0F, pitch, yaw, roll);
    }

    private static float sourceX(CooperativePose pose, Part part) {
        return switch (part) {
            case TORSO -> pose.bodyX();
            case HEAD -> pose.headX();
            case RIGHT_ARM -> pose.armRightX();
            case LEFT_ARM -> pose.armLeftX();
            case RIGHT_LEG -> pose.legRightX();
            case LEFT_LEG -> pose.legLeftX();
        };
    }

    private static float sourceY(CooperativePose pose, Part part) {
        return switch (part) {
            case TORSO -> pose.bodyY();
            case HEAD -> pose.headY();
            case RIGHT_ARM -> pose.armRightY();
            case LEFT_ARM -> pose.armLeftY();
            case RIGHT_LEG -> pose.legRightY();
            case LEFT_LEG -> pose.legLeftY();
        };
    }

    private static float sourceZ(CooperativePose pose, Part part) {
        return switch (part) {
            case TORSO -> pose.bodyZ();
            case HEAD -> pose.headZ();
            case RIGHT_ARM -> pose.armRightZ();
            case LEFT_ARM -> pose.armLeftZ();
            case RIGHT_LEG -> pose.legRightZ();
            case LEFT_LEG -> pose.legLeftZ();
        };
    }

    public record Placement(float x, float y, float z, float pitch, float yaw, float roll) {
    }
}
