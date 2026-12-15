package com.bslx.XueXiMod.playeranim;

/** 玩家动画三层。数值是网络包里的层编号，低层先画，高层盖住同部位。 */
public enum PlayerAnimLayer {
    STANCE(1),
    ACTION(2),
    IMPULSE(3);

    private final int wireCode;

    PlayerAnimLayer(int wireCode) {
        this.wireCode = wireCode;
    }

    public int wireCode() {
        return this.wireCode;
    }

    public static PlayerAnimLayer fromWire(int wireCode) {
        for (PlayerAnimLayer candidate : values()) {
            if (candidate.wireCode == wireCode) {
                return candidate;
            }
        }
        return null;
    }
}
