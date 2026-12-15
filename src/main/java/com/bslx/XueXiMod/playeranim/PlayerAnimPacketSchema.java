package com.bslx.XueXiMod.playeranim;

/** 协议或模式对不上时丢弃。旧负载不能被当成播放。 */
public final class PlayerAnimPacketSchema {
    public static final int SCHEMA = 21;
    public static final int PLAY = 1;
    public static final int STOP = 2;
    /** 停掉架势和主动作，不动瞬时层。 */
    public static final int BOTH_BODY = 0;

    public enum Decision {
        PLAY,
        STOP,
        IGNORE
    }

    private PlayerAnimPacketSchema() {
    }

    public static Decision decide(int schema, int mode) {
        if (schema != SCHEMA) {
            return Decision.IGNORE;
        }
        if (mode == PLAY) {
            return Decision.PLAY;
        }
        if (mode == STOP) {
            return Decision.STOP;
        }
        return Decision.IGNORE;
    }
}
