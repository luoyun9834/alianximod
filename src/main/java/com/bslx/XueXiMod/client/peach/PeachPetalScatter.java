package com.bslx.XueXiMod.client.peach;

import java.util.UUID;

/** 同一 root 的落瓣朝向。拆分后不因剩余量改角。 */
public final class PeachPetalScatter {
    private PeachPetalScatter() {
    }

    public static float yaw(UUID rootId) {
        if (rootId == null) {
            return 0.0F;
        }
        long mixed = rootId.getMostSignificantBits() ^ Long.rotateLeft(rootId.getLeastSignificantBits(), 17);
        return (Math.floorMod(mixed, 4096L) / 4096.0F) * ((float) Math.PI * 2.0F);
    }

    public static float[] orient(float[] offset, float yaw) {
        if (offset == null || offset.length < 2 || Math.abs(yaw) <= 1.0E-6F) {
            return offset;
        }
        float cosine = (float) Math.cos(yaw);
        float sine = (float) Math.sin(yaw);
        float[] turned = offset.clone();
        turned[0] = offset[0] * cosine - offset[1] * sine;
        turned[1] = offset[0] * sine + offset[1] * cosine;
        return turned;
    }
}
