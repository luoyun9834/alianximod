package com.bslx.XueXiMod.client.action.spacecut;

import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;

/** 左利手把已经合成的道诀整身沿身体中线镜像。旧剑轨不走这里。 */
final class DaojueHandMirror {
    private DaojueHandMirror() {
    }

    static SpaceCutFrame mirror(SpaceCutFrame frame) {
        if (frame == null) {
            return null;
        }
        return new SpaceCutFrame(
                frame.ownerId(),
                frame.actionId(),
                frame.elapsedSeconds(),
                mirrorBone(frame.body()),
                mirrorBone(frame.head()),
                mirrorBone(frame.armLeft()),
                mirrorBone(frame.forearmLeft()),
                mirrorBone(frame.swordHand()),
                mirrorBone(frame.armRight()),
                mirrorBone(frame.forearmRight()),
                mirrorBone(frame.legLeft()),
                mirrorBone(frame.legRight()),
                -frame.bladeX(),
                frame.bladeY(),
                frame.bladeZ());
    }

    private static SpaceCutFrame.SpaceCutBone mirrorBone(SpaceCutFrame.SpaceCutBone bone) {
        if (bone == null || bone.rotation() == null) {
            return bone;
        }
        OpenMatrix4f source = bone.rotation();
        OpenMatrix4f mirrored = new OpenMatrix4f(source);
        mirrored.m10 = -source.m10;
        mirrored.m20 = -source.m20;
        mirrored.m01 = -source.m01;
        mirrored.m02 = -source.m02;
        return new SpaceCutFrame.SpaceCutBone(-bone.pivotX(), bone.pivotY(), bone.pivotZ(), mirrored);
    }
}
