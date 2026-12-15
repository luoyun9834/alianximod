package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.animation.core.Joint;
import com.bslx.XueXiMod.animation.core.JointTransform;
import com.bslx.XueXiMod.animation.core.Pose;
import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;
import com.bslx.XueXiMod.animation.core.model.Armature;
import com.bslx.XueXiMod.animation.runtime.ActionRegistry;

/**
 * 把桃花的五个绝对目标解成真实骨架的局部动画。
 * 公式是 inv(parent · jointLocalBind) · goal，先把源骨 bind 基校到 ModelPart 向下基。
 */
public final class PeachZhuozhuoRig {
    private PeachZhuozhuoRig() {
    }

    public static Armature armature() {
        return ActionRegistry.sourceArmature();
    }

    static boolean canPose(boolean leftHand) {
        Armature armature = armature();
        if (armature == null) {
            return false;
        }
        String carry = leftHand ? "L" : "R";
        String stroke = leftHand ? "R" : "L";
        return joint(armature, "Shoulder_" + carry) != null
                && joint(armature, "Arm_" + carry) != null
                && joint(armature, "Hand_" + carry) != null
                && joint(armature, "Tool_" + carry) != null
                && joint(armature, "Shoulder_" + stroke) != null
                && joint(armature, "Arm_" + stroke) != null
                && joint(armature, "Hand_" + stroke) != null;
    }

    static void pose(Pose pose, boolean leftHand, PeachZhuozhuoPackage.PoseFrame frame) {
        Armature armature = armature();
        if (pose == null || frame == null || !canPose(leftHand)) {
            return;
        }
        String carry = leftHand ? "L" : "R";
        String stroke = leftHand ? "R" : "L";
        put(pose, "Arm_" + carry, local(parentBind(armature, "Arm_" + carry), false, frame.arm()));
        put(pose, "Arm_" + stroke, local(parentBind(armature, "Arm_" + stroke), false, frame.offArm()));
        OpenMatrix4f[] globals = globals(armature, pose);
        OpenMatrix4f arm = named(armature, globals, "Arm_" + carry);
        OpenMatrix4f offArm = named(armature, globals, "Arm_" + stroke);
        if (arm == null || offArm == null) {
            return;
        }
        put(pose, "Hand_" + carry, local(OpenMatrix4f.mul(arm, jointBind(armature, "Hand_" + carry), null), false,
                frame.forearm()));
        put(pose, "Hand_" + stroke, local(OpenMatrix4f.mul(offArm, jointBind(armature, "Hand_" + stroke), null), false,
                frame.offForearm()));
        globals = globals(armature, pose);
        OpenMatrix4f hand = named(armature, globals, "Hand_" + carry);
        if (hand != null) {
            put(pose, "Tool_" + carry, local(OpenMatrix4f.mul(hand, jointBind(armature, "Tool_" + carry), null), false,
                    frame.hand()));
        }
    }

    static void poseFirstPerson(Pose pose, boolean leftHand, PeachZhuozhuoPackage.PoseFrame frame) {
        Armature armature = armature();
        if (pose == null || frame == null || !canPose(leftHand)) {
            return;
        }
        String carry = leftHand ? "L" : "R";
        String stroke = leftHand ? "R" : "L";
        put(pose, "Arm_" + carry, local(cameraParent(armature, "Arm_" + carry), true, frame.arm()));
        put(pose, "Arm_" + stroke, local(cameraParent(armature, "Arm_" + stroke), true, frame.offArm()));
        OpenMatrix4f[] globals = globals(armature, pose);
        OpenMatrix4f arm = named(armature, globals, "Arm_" + carry);
        OpenMatrix4f offArm = named(armature, globals, "Arm_" + stroke);
        if (arm == null || offArm == null) {
            return;
        }
        put(pose, "Hand_" + carry, local(OpenMatrix4f.mul(arm, jointBind(armature, "Hand_" + carry), null), true,
                frame.forearm()));
        put(pose, "Hand_" + stroke, local(OpenMatrix4f.mul(offArm, jointBind(armature, "Hand_" + stroke), null), true,
                frame.offForearm()));
        globals = globals(armature, pose);
        OpenMatrix4f hand = named(armature, globals, "Hand_" + carry);
        if (hand != null) {
            put(pose, "Tool_" + carry, local(OpenMatrix4f.mul(hand, jointBind(armature, "Tool_" + carry), null), true,
                    frame.hand()));
        }
    }

    private static OpenMatrix4f[] globals(Armature armature, Pose pose) {
        OpenMatrix4f[] globals = new OpenMatrix4f[armature.getJointNumber()];
        walk(armature.rootJoint, new OpenMatrix4f(), pose, globals, 0, globals.length);
        return globals;
    }

    private static void walk(Joint joint, OpenMatrix4f parent, Pose pose, OpenMatrix4f[] globals,
                             int depth, int limit) {
        if (joint == null || joint == Joint.EMPTY || depth > limit) {
            return;
        }
        OpenMatrix4f current = pose.orElseEmpty(joint.getName()).getAnimationBoundMatrix(joint, parent);
        int jointId = joint.getId();
        if (jointId >= 0 && jointId < globals.length) {
            globals[jointId] = current;
        }
        for (Joint child : joint.getSubJoints()) {
            walk(child, current, pose, globals, depth + 1, limit);
        }
    }

    private static OpenMatrix4f named(Armature armature, OpenMatrix4f[] globals, String jointName) {
        Joint joint = joint(armature, jointName);
        if (joint == null || joint.getId() < 0 || joint.getId() >= globals.length) {
            return null;
        }
        return globals[joint.getId()];
    }

    /** parent · jointLocalBind，且 bind 的局部轴已校到 ModelPart 基。 */
    private static OpenMatrix4f parentBind(Armature armature, String jointName) {
        Joint joint = joint(armature, jointName);
        Joint parentJoint = parent(armature, joint);
        if (joint == null || parentJoint == null) {
            return new OpenMatrix4f();
        }
        OpenMatrix4f parent = OpenMatrix4f.invert(parentJoint.getToOrigin(), null);
        if (parent == null) {
            parent = new OpenMatrix4f();
        }
        return OpenMatrix4f.mul(parent, jointBind(armature, jointName), null);
    }

    /** Joint 只保存子关节，从已校验的根往下找直接父骨。 */
    private static Joint parent(Armature armature, Joint target) {
        if (armature == null || target == null || target == armature.rootJoint) {
            return null;
        }
        return parent(armature.rootJoint, target, 0);
    }

    private static Joint parent(Joint current, Joint target, int depth) {
        if (current == null || current == Joint.EMPTY || depth > Joint.HIERARCHY_DEPTH_LIMIT) {
            return null;
        }
        for (Joint child : current.getSubJoints()) {
            if (child == target) {
                return current;
            }
            Joint found = parent(child, target, depth + 1);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** 第一人称肩父级换成确认表使用的眼点；子关节仍接当前已解出的父级。 */
    private static OpenMatrix4f cameraParent(Armature armature, String jointName) {
        OpenMatrix4f eye = new OpenMatrix4f();
        eye.m30 = 0.0F;
        eye.m31 = -1.92F / 16.0F;
        eye.m32 = -4.0F / 16.0F;
        return OpenMatrix4f.mul(eye, jointBind(armature, jointName), null);
    }

    private static OpenMatrix4f jointBind(Armature armature, String jointName) {
        Joint joint = joint(armature, jointName);
        OpenMatrix4f local = joint == null ? new OpenMatrix4f() : new OpenMatrix4f(joint.getLocalTransform());
        return OpenMatrix4f.mul(local, modelPartBasis(local), null);
    }

    /**
     * 发布骨的局部 +Y 已经指向 ModelPart 向下。
     * 这里只把该列旋到源骨的长轴，让 goal 的 ModelPart 基落回源 bind 基。
     */
    private static OpenMatrix4f modelPartBasis(OpenMatrix4f sourceBind) {
        OpenMatrix4f basis = new OpenMatrix4f();
        float axisX = sourceBind.m02;
        float axisY = sourceBind.m12;
        float axisZ = sourceBind.m22;
        float length = (float) Math.sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ);
        if (length > 1.0E-5F) {
            axisX /= length;
            axisY /= length;
            axisZ /= length;
        } else {
            axisX = 0.0F;
            axisY = 1.0F;
            axisZ = 0.0F;
        }
        float sideX = sourceBind.m00;
        float sideY = sourceBind.m10;
        float sideZ = sourceBind.m20;
        basis.m00 = sideX;
        basis.m10 = sideY;
        basis.m20 = sideZ;
        basis.m01 = axisX;
        basis.m11 = axisY;
        basis.m21 = axisZ;
        basis.m02 = sideY * axisZ - sideZ * axisY;
        basis.m12 = sideZ * axisX - sideX * axisZ;
        basis.m22 = sideX * axisY - sideY * axisX;
        basis.m30 = 0.0F;
        basis.m31 = 0.0F;
        basis.m32 = 0.0F;
        basis.m33 = 1.0F;
        return basis;
    }

    private static Joint joint(Armature armature, String jointName) {
        return armature == null || !armature.hasJoint(jointName) ? null : armature.searchJointByName(jointName);
    }

    private static void put(Pose pose, String jointName, OpenMatrix4f local) {
        if (local != null) {
            pose.putJointData(jointName, JointTransform.fromMatrixWithoutScale(local));
        }
    }

    private static OpenMatrix4f local(OpenMatrix4f parentBind, boolean firstPerson, float[] goal) {
        if (parentBind == null || goal == null || goal.length < 12) {
            return null;
        }
        OpenMatrix4f inverse = OpenMatrix4f.invert(parentBind, null);
        return inverse == null ? null : OpenMatrix4f.mul(inverse, rows(goal, firstPerson), null);
    }

    static OpenMatrix4f rows(float[] source) {
        return rows(source, false);
    }

    static OpenMatrix4f rows(float[] source, boolean firstPerson) {
        float basis = firstPerson ? -1.0F : 1.0F;
        return new OpenMatrix4f(
                basis * source[0], basis * source[4], basis * source[8], 0.0F,
                -basis * source[1], -basis * source[5], -basis * source[9], 0.0F,
                source[2], source[6], source[10], 0.0F,
                -source[3], firstPerson ? source[7] : 1.5F - source[7], source[11], 1.0F);
    }
}
