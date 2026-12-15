package com.bslx.XueXiMod.status.wood.peach;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 飞花盖线命中。起点已经在目标盒内时不能被端点裁剪丢掉。 */
public final class PeachAimClip {
    private PeachAimClip() {
    }

    public static boolean reachable(AABB bounds, Vec3 start, Vec3 end) {
        if (bounds == null || start == null || end == null) {
            return false;
        }
        return bounds.contains(start) || bounds.clip(start, end).isPresent();
    }
}
