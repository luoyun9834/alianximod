package com.bslx.XueXiMod.network;

/** 客户端在自己的 Dist 上接住架剑刃闪。这个类不引用客户端类型。 */
public final class SwordGuardContactBridge {
    public interface Sink {
        void accept(SwordGuardContactPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private SwordGuardContactBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(SwordGuardContactPacket packet) {
        sink.accept(packet);
    }
}
