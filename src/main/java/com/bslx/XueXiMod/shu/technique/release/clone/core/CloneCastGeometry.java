package com.bslx.XueXiMod.shu.technique.release.clone.core;

import net.minecraft.world.phys.Vec3;

/**
 * 水幻形触发时冻结的分身脚位、眼位和朝向。
 * 只有真正的分身回应作用域里才能读到，普通施法帧不能冒充。
 */
public final class CloneCastGeometry {
    private static final ThreadLocal<CloneCastGeometry> CURRENT = new ThreadLocal<>();

    private final Vec3 feetPosition;
    private final Vec3 eyeOrigin;
    private final Vec3 lookUnit;

    private CloneCastGeometry(Vec3 feetPosition, Vec3 eyeOrigin, Vec3 lookUnit) {
        this.feetPosition = feetPosition;
        this.eyeOrigin = eyeOrigin;
        this.lookUnit = lookUnit;
    }

    public static void open(Vec3 feetPosition, Vec3 eyeOrigin, Vec3 lookUnit) {
        CURRENT.set(new CloneCastGeometry(feetPosition, eyeOrigin, lookUnit));
    }

    public static void close() {
        CURRENT.remove();
    }

    /** 分身回应中已经冻结的完整几何。缺作用域、缺坐标或朝向不是单位向量时返回空。 */
    public static CloneCastGeometry frozenResponse() {
        if (CloneSourceScope.origin() != CloneSourceScope.Origin.CLONE_RESPONSE) {
            return null;
        }
        CloneCastGeometry geometry = CURRENT.get();
        if (geometry == null || !CaptureVectors.finite(geometry.feetPosition)
                || !CaptureVectors.finite(geometry.eyeOrigin) || !CaptureVectors.unit(geometry.lookUnit)) {
            return null;
        }
        return geometry;
    }

    public Vec3 feetPosition() {
        return feetPosition;
    }

    public Vec3 eyeOrigin() {
        return eyeOrigin;
    }

    public Vec3 lookUnit() {
        return lookUnit;
    }
}
