package com.bslx.XueXiMod.npc.daozhang;

/** 道长自己能抽的七种进攻。垂丝和水幕的生成留给水线。 */
public enum DaozhangArts {
    THRUST,
    HORIZONTAL,
    VERTICAL,
    WAVE,
    WEEPING,
    TALISMAN,
    FIRE;

    public boolean projectile() {
        return this == TALISMAN || this == FIRE;
    }

    public boolean volume() {
        return this == THRUST || this == HORIZONTAL || this == VERTICAL || this == WAVE;
    }
}
