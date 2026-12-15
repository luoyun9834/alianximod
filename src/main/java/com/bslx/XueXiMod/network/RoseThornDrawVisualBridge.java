package com.bslx.XueXiMod.network;

/** 客户端接住曳棘外观。公共包不引用客户端类型。 */
public final class RoseThornDrawVisualBridge {
    public interface Sink {
        void accept(RoseThornDrawVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private RoseThornDrawVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(RoseThornDrawVisualPacket packet) {
        sink.accept(packet);
    }
}
