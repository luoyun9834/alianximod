package com.bslx.XueXiMod.network;

/** 客户端接住飞花外观。公共包不引用客户端类型。 */
public final class PeachFlyingVisualBridge {
    public interface Sink {
        void accept(PeachFlyingVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private PeachFlyingVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(PeachFlyingVisualPacket packet) {
        sink.accept(packet);
    }
}
